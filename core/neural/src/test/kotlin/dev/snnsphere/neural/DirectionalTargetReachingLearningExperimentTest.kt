package dev.snnsphere.neural

import dev.snnsphere.domain.HabitatPoint
import dev.snnsphere.domain.NeuralMotorDecoder
import dev.snnsphere.domain.NeuralMotorDecoderConfig
import dev.snnsphere.domain.MotorNeuronPopulations
import dev.snnsphere.domain.SphereMotor
import dev.snnsphere.domain.TargetDirectionEncoder
import dev.snnsphere.domain.TargetReachingTask
import dev.snnsphere.domain.TargetReachingTaskConfig
import dev.snnsphere.domain.TargetReachingStep
import java.nio.file.Files
import java.nio.file.Path
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Controlled closed-loop learning experiment on directional V2 with the accepted
 * 1/8 sensory floor. Training and evaluation use separate networks; evaluation
 * restores learned weights into a fresh network with plasticity disabled.
 * This experiment measures learning and does not assume it succeeds.
 */
class DirectionalTargetReachingLearningExperimentTest {
    private enum class Mode { CONTROL, STDP_ONLY, STDP_REWARD }

    private data class Episode(
        val seed: Long,
        val mode: Mode,
        val phase: String,
        val direction: String,
        val success: Boolean,
        val steps: Int,
        val finalDistance: Double,
        val pathLength: Double,
        val cumulativeReward: Double,
        val motorLeftSpikes: Int,
        val motorRightSpikes: Int,
        val motorUpSpikes: Int,
        val motorDownSpikes: Int,
        val meanHorizontalCommand: Double,
        val meanVerticalCommand: Double,
        val meanAbsoluteHorizontalCommand: Double,
        val meanAbsoluteVerticalCommand: Double,
        val peakAbsoluteHorizontalCommand: Double,
        val peakAbsoluteVerticalCommand: Double,
    )

    private data class WeightSummary(
        val seed: Long,
        val mode: Mode,
        val synapseType: SynapseType,
        val changedFraction: Double,
        val meanDeltaNanoAmps: Double,
        val maxAbsoluteDeltaNanoAmps: Double,
    )

    private data class TaskCase(
        val direction: String,
        val start: HabitatPoint,
        val target: HabitatPoint,
    )

    @Test
    fun directionalV2TargetReachingComparesControlStdpAndStdpRewardWithFrozenEvaluation() {
        val episodes = mutableListOf<Episode>()
        val weights = mutableListOf<WeightSummary>()

        SEEDS.forEach { seed ->
            Mode.entries.forEach { mode ->
                val training = createNetwork(seed, mode)
                val initialWeights = training.synapses.associate { it.id to it.weightNanoAmps }

                TASKS.forEach { task ->
                    episodes += runEpisode(
                        seed = seed,
                        mode = mode,
                        phase = "TRAIN",
                        task = task,
                        bundle = training,
                        applyReward = mode == Mode.STDP_REWARD,
                    )
                }

                weights += summarizeWeights(seed, mode, training, initialWeights)
                val learnedState = training.network.exportLearnedState()

                // A fresh network with no plasticity receives only the learned snapshot.
                val evaluation = createNetwork(seed, Mode.CONTROL)
                evaluation.network.restoreLearnedState(learnedState)
                val frozenBefore = evaluation.network.exportLearnedState()

                TASKS.forEach { task ->
                    episodes += runEpisode(
                        seed = seed,
                        mode = mode,
                        phase = "EVALUATION",
                        task = task,
                        bundle = evaluation,
                        applyReward = false,
                    )
                }

                assertEquals(
                    frozenBefore.synapseWeights,
                    evaluation.network.exportLearnedState().synapseWeights,
                    "Evaluation must not modify learned weights for seed=$seed mode=$mode.",
                )
            }
        }

        assertEquals(SEEDS.size * Mode.entries.size * TASKS.size * 2, episodes.size)
        assertTrue(episodes.all {
            it.finalDistance.isFinite() && it.pathLength.isFinite() &&
                it.cumulativeReward.isFinite() && it.finalDistance >= 0.0 &&
                it.meanHorizontalCommand.isFinite() && it.meanVerticalCommand.isFinite() &&
                it.meanAbsoluteHorizontalCommand.isFinite() && it.meanAbsoluteVerticalCommand.isFinite() &&
                it.peakAbsoluteHorizontalCommand.isFinite() && it.peakAbsoluteVerticalCommand.isFinite() &&
                it.motorLeftSpikes >= 0 && it.motorRightSpikes >= 0 &&
                it.motorUpSpikes >= 0 && it.motorDownSpikes >= 0
        })
        assertTrue(weights.all {
            it.changedFraction in 0.0..1.0 &&
                it.meanDeltaNanoAmps.isFinite() &&
                it.maxAbsoluteDeltaNanoAmps.isFinite()
        })
        assertTrue(weights.filter { it.mode == Mode.CONTROL }.all {
            it.changedFraction == 0.0 && it.meanDeltaNanoAmps == 0.0
        }, "The control condition must preserve initial weights.")

        val episodeReport = writeEpisodes(episodes)
        val weightReport = writeWeights(weights)
        println("SNN_TARGET_REACHING_EPISODES=" + episodeReport.toAbsolutePath())
        println("SNN_TARGET_REACHING_WEIGHTS=" + weightReport.toAbsolutePath())
        println("SNN_TARGET_REACHING_EPISODE_COUNT=" + episodes.size)
        println("SNN_TARGET_REACHING_SEEDS=" + SEEDS.size)
        println("SNN_TARGET_REACHING_MODES=" + Mode.entries.joinToString { it.name })
        println("SNN_TARGET_REACHING_TRAINING_SUCCESS_RATE=" +
            successRate(episodes.filter { it.phase == "TRAIN" }))
        println("SNN_TARGET_REACHING_EVALUATION_SUCCESS_RATE=" +
            successRate(episodes.filter { it.phase == "EVALUATION" }))
    }

    private fun createNetwork(seed: Long, mode: Mode): Network200 {
        return Network200Factory.create(
            seed = seed,
            profile = NetworkDynamicsProfile.COMBINED_DAMPING,
            neuronCount = NetworkPopulationLayout.SPHERE_500_NEURON_COUNT,
            spontaneousEventRateHz = SPONTANEOUS_DRIVE_HZ,
            populationLayout = NetworkPopulationLayout.sphere500Directional(),
            topologyProfile = NetworkTopologyProfile.SPHERE_SENSORIMOTOR_DIRECTIONAL_V2,
            stdpConfig = if (mode == Mode.CONTROL) null else StdpConfig(),
            rewardModulationConfig = if (mode == Mode.STDP_REWARD) RewardModulationConfig() else null,
        )
    }

    private fun runEpisode(
        seed: Long,
        mode: Mode,
        phase: String,
        task: TaskCase,
        bundle: Network200,
        applyReward: Boolean,
    ): Episode {
        val environment = TargetReachingTask(
            TargetReachingTaskConfig(maximumSteps = MAX_STEPS),
        )
        environment.reset(task.start, task.target)
        val motor = SphereMotor(initialState = dev.snnsphere.domain.MotorState(
            positionX = task.start.x,
            positionY = task.start.y,
        ))
        val sensory = TargetDirectionEncoder(
            sensoryNeuronIds = bundle.neuronIdsFor(NetworkNeuronPopulation.SENSORY),
            minimumActiveIntensity = MINIMUM_ACTIVE_SENSORY_INTENSITY,
        )
        val decoder = NeuralMotorDecoder(
            MotorNeuronPopulations(
                left = bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_LEFT),
                right = bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_RIGHT),
                up = bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_UP),
                down = bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_DOWN),
            ),
            NeuralMotorDecoderConfig(
                smoothingTimeConstantSeconds = MOTOR_SMOOTHING_SECONDS,
                outputGain = MOTOR_OUTPUT_GAIN,
                collectPopulationActivity = true,
            ),
        )

        var pathLength = 0.0
        var cumulativeReward = 0.0
        var motorLeftSpikes = 0
        var motorRightSpikes = 0
        var motorUpSpikes = 0
        var motorDownSpikes = 0
        var horizontalCommandSum = 0.0
        var verticalCommandSum = 0.0
        var absoluteHorizontalCommandSum = 0.0
        var absoluteVerticalCommandSum = 0.0
        var peakAbsoluteHorizontalCommand = 0.0
        var peakAbsoluteVerticalCommand = 0.0
        var observedSteps = 0
        var last: TargetReachingStep? = null

        for (step in 0 until MAX_STEPS) {
            val position = HabitatPoint(motor.state.positionX, motor.state.positionY)
            val recruited = sensory.encode(position, task.target)
            if (recruited.isNotEmpty()) {
                bundle.network.scheduleStimulus(
                    ExternalStimulus(
                        id = "target-$seed-$mode-$phase-${task.direction}-$step",
                        targetNeuronIds = recruited,
                        currentNanoAmps = SENSORY_CURRENT_NANO_AMPS,
                        startTick = bundle.network.tick,
                        durationSteps = 1,
                    ),
                )
            }
            val spikes = bundle.network.advanceStep().map { it.neuronId }
            val command = decoder.update(spikes, DELTA_TIME_SECONDS)
            val activity = decoder.lastActivity
            motorLeftSpikes += activity.leftSpikeCount
            motorRightSpikes += activity.rightSpikeCount
            motorUpSpikes += activity.upSpikeCount
            motorDownSpikes += activity.downSpikeCount
            horizontalCommandSum += command.horizontal
            verticalCommandSum += command.vertical
            absoluteHorizontalCommandSum += kotlin.math.abs(command.horizontal)
            absoluteVerticalCommandSum += kotlin.math.abs(command.vertical)
            peakAbsoluteHorizontalCommand = maxOf(peakAbsoluteHorizontalCommand, kotlin.math.abs(command.horizontal))
            peakAbsoluteVerticalCommand = maxOf(peakAbsoluteVerticalCommand, kotlin.math.abs(command.vertical))
            observedSteps++
            val previousX = motor.state.positionX
            val previousY = motor.state.positionY
            motor.advance(command, DELTA_TIME_SECONDS)
            pathLength += hypot(motor.state.positionX - previousX, motor.state.positionY - previousY)

            val result = environment.observe(HabitatPoint(motor.state.positionX, motor.state.positionY))
            last = result
            cumulativeReward += result.reward
            if (applyReward) bundle.network.applyReward(RewardSignal(result.reward))
            if (result.isTerminal) break
        }

        val outcome = checkNotNull(last)
        return Episode(
            seed = seed,
            mode = mode,
            phase = phase,
            direction = task.direction,
            success = outcome.reachedTarget,
            steps = outcome.step,
            finalDistance = outcome.distance,
            pathLength = pathLength,
            cumulativeReward = cumulativeReward,
            motorLeftSpikes = motorLeftSpikes,
            motorRightSpikes = motorRightSpikes,
            motorUpSpikes = motorUpSpikes,
            motorDownSpikes = motorDownSpikes,
            meanHorizontalCommand = horizontalCommandSum / observedSteps,
            meanVerticalCommand = verticalCommandSum / observedSteps,
            meanAbsoluteHorizontalCommand = absoluteHorizontalCommandSum / observedSteps,
            meanAbsoluteVerticalCommand = absoluteVerticalCommandSum / observedSteps,
            peakAbsoluteHorizontalCommand = peakAbsoluteHorizontalCommand,
            peakAbsoluteVerticalCommand = peakAbsoluteVerticalCommand,
        )
    }

    private fun summarizeWeights(
        seed: Long,
        mode: Mode,
        bundle: Network200,
        initialWeights: Map<String, Double>,
    ): List<WeightSummary> = bundle.synapses.groupBy { it.type }.map { (type, synapses) ->
        val deltas = synapses.map { synapse ->
            bundle.network.synapseState(synapse.id).weightNanoAmps - initialWeights.getValue(synapse.id)
        }
        WeightSummary(
            seed = seed,
            mode = mode,
            synapseType = type,
            changedFraction = deltas.count { it != 0.0 }.toDouble() / deltas.size,
            meanDeltaNanoAmps = deltas.average(),
            maxAbsoluteDeltaNanoAmps = deltas.maxOfOrNull { kotlin.math.abs(it) } ?: 0.0,
        )
    }

    private fun writeEpisodes(rows: List<Episode>): Path {
        val csv = buildString {
            appendLine("seed,mode,phase,direction,success,steps,final_distance,path_length,cumulative_reward,motor_left_spikes,motor_right_spikes,motor_up_spikes,motor_down_spikes,mean_horizontal_command,mean_vertical_command,mean_absolute_horizontal_command,mean_absolute_vertical_command,peak_absolute_horizontal_command,peak_absolute_vertical_command")
            rows.forEach { row ->
                appendLine(listOf(
                    row.seed, row.mode.name, row.phase, row.direction, row.success,
                    row.steps, row.finalDistance, row.pathLength, row.cumulativeReward,
                    row.motorLeftSpikes, row.motorRightSpikes, row.motorUpSpikes, row.motorDownSpikes,
                    row.meanHorizontalCommand, row.meanVerticalCommand,
                    row.meanAbsoluteHorizontalCommand, row.meanAbsoluteVerticalCommand,
                    row.peakAbsoluteHorizontalCommand, row.peakAbsoluteVerticalCommand,
                ).joinToString(","))
            }
        }
        return reportDirectory().resolve(EPISODE_FILE).also { Files.writeString(it, csv) }
    }

    private fun writeWeights(rows: List<WeightSummary>): Path {
        val csv = buildString {
            appendLine("seed,mode,synapse_type,changed_fraction,mean_delta_nA,max_absolute_delta_nA")
            rows.forEach { row ->
                appendLine(listOf(
                    row.seed, row.mode.name, row.synapseType.name, row.changedFraction,
                    row.meanDeltaNanoAmps, row.maxAbsoluteDeltaNanoAmps,
                ).joinToString(","))
            }
        }
        return reportDirectory().resolve(WEIGHT_FILE).also { Files.writeString(it, csv) }
    }

    private fun reportDirectory(): Path {
        val directory = Path.of("build", "reports", "experiments")
        Files.createDirectories(directory)
        return directory
    }

    private fun successRate(rows: List<Episode>): Double =
        if (rows.isEmpty()) 0.0 else rows.count { it.success }.toDouble() / rows.size

    private companion object {
        const val SPONTANEOUS_DRIVE_HZ = 0.0
        const val SENSORY_CURRENT_NANO_AMPS = 32.0
        const val DELTA_TIME_SECONDS = 0.001
        const val MOTOR_SMOOTHING_SECONDS = 0.05
        const val MOTOR_OUTPUT_GAIN = 0.01
        const val MAX_STEPS = 10_000
        const val EPISODE_FILE = "directional-target-reaching-learning-episodes.csv"
        const val WEIGHT_FILE = "directional-target-reaching-learning-weights.csv"
        const val MINIMUM_ACTIVE_SENSORY_INTENSITY = 1.0 / 8.0
        val SEEDS = listOf(93_101L, 93_102L, 93_103L, 93_104L, 93_105L, 93_106L)
        val TASKS = listOf(
            TaskCase("RIGHT", HabitatPoint(0.25, 0.5), HabitatPoint(0.75, 0.5)),
            TaskCase("LEFT", HabitatPoint(0.75, 0.5), HabitatPoint(0.25, 0.5)),
            TaskCase("DOWN", HabitatPoint(0.5, 0.25), HabitatPoint(0.5, 0.75)),
            TaskCase("UP", HabitatPoint(0.5, 0.75), HabitatPoint(0.5, 0.25)),
        )
    }
}
