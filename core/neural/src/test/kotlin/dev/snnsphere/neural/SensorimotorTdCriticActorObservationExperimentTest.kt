package dev.snnsphere.neural

import dev.snnsphere.domain.CompetitiveMotorDecoder
import dev.snnsphere.domain.CompetitiveMotorDecoderConfig
import dev.snnsphere.domain.HabitatPoint
import dev.snnsphere.domain.MotorNeuronPopulations
import dev.snnsphere.domain.SensorimotorCriticState
import dev.snnsphere.domain.SensorimotorStateEncoder
import dev.snnsphere.domain.SensorimotorTdCritic
import dev.snnsphere.domain.SphereMotor
import dev.snnsphere.domain.TargetReachingTask
import dev.snnsphere.domain.TargetReachingTaskConfig
import java.nio.file.Files
import java.nio.file.Path
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Observes the frozen competitive Actor on real Target Reaching episodes while a
 * separate TD(0) Critic learns online. Critic values are never read by the Actor.
 * The network has no plasticity or spontaneous drive, and synaptic weights are
 * checked before/after every episode.
 */
class SensorimotorTdCriticActorObservationExperimentTest {
    private data class TaskCase(
        val direction: String,
        val start: HabitatPoint,
        val target: HabitatPoint,
    )

    private data class TransitionRow(
        val seed: Long,
        val direction: String,
        val step: Int,
        val distance: Double,
        val reward: Double,
        val currentValue: Double,
        val nextValue: Double,
        val tdTarget: Double,
        val tdError: Double,
        val terminal: Boolean,
        val discountedReturn: Double,
    )

    private data class EpisodeSummary(
        val seed: Long,
        val direction: String,
        val success: Boolean,
        val steps: Int,
        val finalDistance: Double,
        val pathLength: Double,
        val actionSelections: Int,
        val neutralSteps: Int,
        val meanAbsoluteTdError: Double,
    )

    @Test
    fun observesFrozenActorWhileCriticLearnsFromRealEpisodes() {
        val transitions = mutableListOf<TransitionRow>()
        val episodes = mutableListOf<EpisodeSummary>()
        val criticWeightsBefore = mutableMapOf<Long, List<Double>>()

        SEEDS.forEach { seed ->
            val critic = SensorimotorTdCritic()
            criticWeightsBefore[seed] = critic.weightsSnapshot()

            TASKS.forEach { task ->
                val episode = runEpisode(seed, task, critic)
                transitions += episode.first
                episodes += episode.second
            }

            assertTrue(
                critic.weightsSnapshot().any { it != 0.0 } ||
                    transitions.none { it.seed == seed },
                "The Critic should receive real transition updates for seed=$seed.",
            )
        }

        assertEquals(SEEDS.size * TASKS.size, episodes.size)
        assertTrue(transitions.isNotEmpty())
        assertTrue(transitions.all {
            it.distance.isFinite() && it.reward.isFinite() &&
                it.currentValue.isFinite() && it.nextValue.isFinite() &&
                it.tdTarget.isFinite() && it.tdError.isFinite() &&
                it.discountedReturn.isFinite()
        })
        assertTrue(episodes.all {
            it.finalDistance.isFinite() && it.pathLength.isFinite() &&
                it.meanAbsoluteTdError.isFinite()
        })

        val transitionReport = writeTransitions(transitions)
        val episodeReport = writeEpisodes(episodes)
        println("SNN_TD_ACTOR_OBSERVATION_EPISODES=${episodes.size}")
        println("SNN_TD_ACTOR_OBSERVATION_TRANSITIONS=${transitions.size}")
        println("SNN_TD_ACTOR_OBSERVATION_SUCCESS=${episodes.count { it.success }}/${episodes.size}")
        println("SNN_TD_ACTOR_OBSERVATION_MEAN_ABS_TD_ERROR=${transitions.map { kotlin.math.abs(it.tdError) }.average()}")
        println("SNN_TD_ACTOR_OBSERVATION_MEAN_ABS_RETURN_ERROR=${transitions.map { kotlin.math.abs(it.discountedReturn - it.currentValue) }.average()}")
        println("SNN_TD_ACTOR_OBSERVATION_TRANSITIONS_REPORT=${transitionReport.toAbsolutePath()}")
        println("SNN_TD_ACTOR_OBSERVATION_EPISODES_REPORT=${episodeReport.toAbsolutePath()}")
    }

    private fun runEpisode(
        seed: Long,
        task: TaskCase,
        critic: SensorimotorTdCritic,
    ): Pair<List<TransitionRow>, EpisodeSummary> {
        val bundle = Network200Factory.create(
            seed = seed,
            profile = NetworkDynamicsProfile.COMBINED_DAMPING,
            neuronCount = NetworkPopulationLayout.SPHERE_500_NEURON_COUNT,
            spontaneousEventRateHz = 0.0,
            populationLayout = NetworkPopulationLayout.sphere500Directional(),
            topologyProfile = NetworkTopologyProfile.SPHERE_SENSORIMOTOR_DIRECTIONAL_V2,
        )
        val weightsBefore = bundle.network.exportLearnedState().synapseWeights
        val environment = TargetReachingTask(TargetReachingTaskConfig(maximumSteps = MAX_STEPS))
        environment.reset(task.start, task.target)
        val motor = SphereMotor(
            initialState = dev.snnsphere.domain.MotorState(
                positionX = task.start.x,
                positionY = task.start.y,
            ),
        )
        val sensoryIds = bundle.neuronIdsFor(NetworkNeuronPopulation.SENSORY)
        val stateEncoder = SensorimotorStateEncoder(
            sensoryIds,
            minimumActiveTargetIntensity = MINIMUM_ACTIVE_INTENSITY,
        )
        val actor = CompetitiveMotorDecoder(
            MotorNeuronPopulations(
                left = bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_LEFT),
                right = bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_RIGHT),
                up = bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_UP),
                down = bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_DOWN),
            ),
            CompetitiveMotorDecoderConfig(smoothingTimeConstantSeconds = SMOOTHING_SECONDS),
        )

        val episodeTransitions = mutableListOf<RawTransition>()
        var pathLength = 0.0
        var actionSelections = 0
        var neutralSteps = 0
        var outcome: dev.snnsphere.domain.TargetReachingStep? = null

        for (step in 0 until MAX_STEPS) {
            val before = motor.state
            val currentCriticState = criticState(before, task.target)
            val encoding = stateEncoder.encode(before, task.target)
            if (encoding.recruitedNeuronIds.isNotEmpty()) {
                bundle.network.scheduleStimulus(
                    ExternalStimulus(
                        id = "td-observer-$seed-${task.direction}-$step",
                        targetNeuronIds = encoding.recruitedNeuronIds,
                        currentNanoAmps = SENSORY_CURRENT_NANO_AMPS,
                        startTick = bundle.network.tick,
                        durationSteps = 1,
                    ),
                )
            }

            val spikes = bundle.network.advanceStep().map { it.neuronId }
            // The Actor selects and applies its action without receiving Critic data.
            val actorOutput = actor.update(
                spikingNeuronIds = spikes,
                elapsedSimulationSeconds = DELTA_TIME_SECONDS,
                bodyVelocityX = before.velocityX,
                bodyVelocityY = before.velocityY,
            )
            if (actorOutput.selectedAction == null) neutralSteps++ else actionSelections++

            val previousPosition = HabitatPoint(before.positionX, before.positionY)
            motor.advance(actorOutput.command, DELTA_TIME_SECONDS)
            val currentPosition = HabitatPoint(motor.state.positionX, motor.state.positionY)
            pathLength += hypot(currentPosition.x - previousPosition.x, currentPosition.y - previousPosition.y)
            outcome = environment.observe(currentPosition)

            val terminal = outcome!!.isTerminal
            val nextCriticState = if (terminal) null else criticState(motor.state, task.target)
            // Critic update occurs only after the Actor action and environment transition.
            val update = critic.update(
                state = currentCriticState,
                reward = outcome!!.reward,
                nextState = nextCriticState,
                terminal = terminal,
            )
            episodeTransitions += RawTransition(
                step = outcome!!.step,
                distance = outcome!!.distance,
                reward = outcome!!.reward,
                update = update,
            )
            if (terminal) break
        }

        val finalOutcome = checkNotNull(outcome)
        val rows = discountedRows(seed, task.direction, episodeTransitions)
        val afterWeights = bundle.network.exportLearnedState().synapseWeights
        assertEquals(
            weightsBefore,
            afterWeights,
            "Observational Critic must not change synaptic weights for seed=$seed direction=${task.direction}.",
        )
        return rows to EpisodeSummary(
            seed = seed,
            direction = task.direction,
            success = finalOutcome.reachedTarget,
            steps = finalOutcome.step,
            finalDistance = finalOutcome.distance,
            pathLength = pathLength,
            actionSelections = actionSelections,
            neutralSteps = neutralSteps,
            meanAbsoluteTdError = episodeTransitions.map { kotlin.math.abs(it.update.tdError) }.average(),
        )
    }

    private data class RawTransition(
        val step: Int,
        val distance: Double,
        val reward: Double,
        val update: dev.snnsphere.domain.SensorimotorTdUpdate,
    )

    private fun discountedRows(
        seed: Long,
        direction: String,
        rows: List<RawTransition>,
    ): List<TransitionRow> {
        var discountedReturn = 0.0
        return rows.asReversed().map { row ->
            discountedReturn = row.reward + DISCOUNT_FACTOR * discountedReturn
            TransitionRow(
                seed = seed,
                direction = direction,
                step = row.step,
                distance = row.distance,
                reward = row.reward,
                currentValue = row.update.currentValue,
                nextValue = row.update.nextValue,
                tdTarget = row.update.tdTarget,
                tdError = row.update.tdError,
                terminal = row.update.terminal,
                discountedReturn = discountedReturn.coerceIn(-1.0, 1.0),
            )
        }.asReversed()
    }

    private fun criticState(
        state: dev.snnsphere.domain.MotorState,
        target: HabitatPoint,
    ) = SensorimotorCriticState(
        targetErrorX = ((target.x - state.positionX) / MAX_TARGET_OFFSET).coerceIn(-1.0, 1.0),
        targetErrorY = ((target.y - state.positionY) / MAX_TARGET_OFFSET).coerceIn(-1.0, 1.0),
        velocityX = (state.velocityX / MAXIMUM_SPEED).coerceIn(-1.0, 1.0),
        velocityY = (state.velocityY / MAXIMUM_SPEED).coerceIn(-1.0, 1.0),
    )

    private fun writeTransitions(rows: List<TransitionRow>): Path {
        val csv = buildString {
            appendLine("seed,direction,step,distance,reward,current_value,next_value,td_target,td_error,terminal,discounted_return")
            rows.forEach { row ->
                appendLine(listOf(
                    row.seed, row.direction, row.step, row.distance, row.reward,
                    row.currentValue, row.nextValue, row.tdTarget, row.tdError,
                    row.terminal, row.discountedReturn,
                ).joinToString(","))
            }
        }
        return reportDirectory().resolve(TRANSITION_REPORT).also { Files.writeString(it, csv) }
    }

    private fun writeEpisodes(rows: List<EpisodeSummary>): Path {
        val csv = buildString {
            appendLine("seed,direction,success,steps,final_distance,path_length,action_selections,neutral_steps,mean_absolute_td_error")
            rows.forEach { row ->
                appendLine(listOf(
                    row.seed, row.direction, row.success, row.steps, row.finalDistance,
                    row.pathLength, row.actionSelections, row.neutralSteps, row.meanAbsoluteTdError,
                ).joinToString(","))
            }
        }
        return reportDirectory().resolve(EPISODE_REPORT).also { Files.writeString(it, csv) }
    }

    private fun reportDirectory(): Path {
        val directory = Path.of("build", "reports", "experiments")
        Files.createDirectories(directory)
        return directory
    }

    private companion object {
        const val DELTA_TIME_SECONDS = 0.001
        const val SENSORY_CURRENT_NANO_AMPS = 32.0
        const val SMOOTHING_SECONDS = 0.05
        const val MINIMUM_ACTIVE_INTENSITY = 1.0 / 8.0
        const val MAX_STEPS = 10_000
        const val DISCOUNT_FACTOR = 0.95
        const val MAX_TARGET_OFFSET = 1.0 - 2.0 * 0.205
        const val MAXIMUM_SPEED = 0.42
        const val TRANSITION_REPORT = "sensorimotor-td-critic-actor-observation.csv"
        const val EPISODE_REPORT = "sensorimotor-td-critic-actor-observation-episodes.csv"
        val SEEDS = listOf(93_101L, 93_103L, 93_105L, 93_106L)
        val TASKS = listOf(
            TaskCase("RIGHT", HabitatPoint(0.25, 0.5), HabitatPoint(0.75, 0.5)),
            TaskCase("LEFT", HabitatPoint(0.75, 0.5), HabitatPoint(0.25, 0.5)),
            TaskCase("DOWN", HabitatPoint(0.5, 0.25), HabitatPoint(0.5, 0.75)),
            TaskCase("UP", HabitatPoint(0.5, 0.75), HabitatPoint(0.5, 0.25)),
        )
    }
}
