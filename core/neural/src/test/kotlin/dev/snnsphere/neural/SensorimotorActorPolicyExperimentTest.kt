package dev.snnsphere.neural

import dev.snnsphere.domain.CompetitiveMotorDecoder
import dev.snnsphere.domain.CompetitiveMotorDecoderConfig
import dev.snnsphere.domain.HabitatPoint
import dev.snnsphere.domain.MotorNeuronPopulations
import dev.snnsphere.domain.NeuralMotorDecoder
import dev.snnsphere.domain.NeuralMotorDecoderConfig
import dev.snnsphere.domain.SensorimotorStateEncoder
import dev.snnsphere.domain.SphereMotor
import dev.snnsphere.domain.TargetDirectionEncoder
import dev.snnsphere.domain.TargetReachingTask
import dev.snnsphere.domain.TargetReachingTaskConfig
import java.nio.file.Files
import java.nio.file.Path
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Bounded, no-plasticity comparison of the legacy opponent decoder and the new
 * velocity-conditioned competitive actor readout on the same V2 network/tasks.
 * This validates the policy interface, not learned behavior.
 */
class SensorimotorActorPolicyExperimentTest {
    private enum class Policy { LEGACY_OPPONENT, COMPETITIVE_VELOCITY }

    private data class TaskCase(
        val direction: String,
        val start: HabitatPoint,
        val target: HabitatPoint,
    )

    private data class Result(
        val seed: Long,
        val policy: Policy,
        val direction: String,
        val success: Boolean,
        val steps: Int,
        val finalDistance: Double,
        val pathLength: Double,
        val actionSelections: Int,
        val neutralSteps: Int,
        val motorSpikes: Int,
    )

    @Test
    fun comparesCompetitiveVelocityActorAgainstLegacyDecoder() {
        val results = SEEDS.flatMap { seed ->
            TASKS.flatMap { task ->
                Policy.entries.map { policy -> runEpisode(seed, task, policy) }
            }
        }
        assertEquals(SEEDS.size * TASKS.size * Policy.entries.size, results.size)
        assertTrue(results.all {
            it.finalDistance.isFinite() && it.finalDistance >= 0.0 &&
                it.pathLength.isFinite() && it.pathLength >= 0.0 &&
                it.actionSelections >= 0 && it.neutralSteps >= 0 && it.motorSpikes >= 0
        })

        Policy.entries.forEach { policy ->
            val rows = results.filter { it.policy == policy }
            println("SNN_ACTOR_POLICY_${policy.name}_SUCCESS=" +
                "${rows.count { it.success }}/${rows.size}")
            println("SNN_ACTOR_POLICY_${policy.name}_MEAN_FINAL_DISTANCE=" +
                rows.map { it.finalDistance }.average())
            println("SNN_ACTOR_POLICY_${policy.name}_MEAN_PATH_LENGTH=" +
                rows.map { it.pathLength }.average())
        }
        val report = writeReport(results)
        println("SNN_ACTOR_POLICY_REPORT=${report.toAbsolutePath()}")
        println("SNN_ACTOR_POLICY_ROWS=${results.size}")
    }

    private fun runEpisode(seed: Long, task: TaskCase, policy: Policy): Result {
        val bundle = Network200Factory.create(
            seed = seed,
            profile = NetworkDynamicsProfile.COMBINED_DAMPING,
            neuronCount = NetworkPopulationLayout.SPHERE_500_NEURON_COUNT,
            spontaneousEventRateHz = 0.0,
            populationLayout = NetworkPopulationLayout.sphere500Directional(),
            topologyProfile = NetworkTopologyProfile.SPHERE_SENSORIMOTOR_DIRECTIONAL_V2,
        )
        val environment = TargetReachingTask(TargetReachingTaskConfig(maximumSteps = MAX_STEPS))
        environment.reset(task.start, task.target)
        val motor = SphereMotor(
            initialState = dev.snnsphere.domain.MotorState(
                positionX = task.start.x,
                positionY = task.start.y,
            ),
        )
        val sensoryIds = bundle.neuronIdsFor(NetworkNeuronPopulation.SENSORY)
        val targetEncoder = if (policy == Policy.LEGACY_OPPONENT) {
            TargetDirectionEncoder(sensoryIds, minimumActiveIntensity = MINIMUM_ACTIVE_INTENSITY)
        } else null
        val stateEncoder = if (policy == Policy.COMPETITIVE_VELOCITY) {
            SensorimotorStateEncoder(sensoryIds, minimumActiveTargetIntensity = MINIMUM_ACTIVE_INTENSITY)
        } else null
        val motorPopulations = MotorNeuronPopulations(
            left = bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_LEFT),
            right = bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_RIGHT),
            up = bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_UP),
            down = bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_DOWN),
        )
        val legacyDecoder = if (policy == Policy.LEGACY_OPPONENT) {
            NeuralMotorDecoder(
                motorPopulations,
                NeuralMotorDecoderConfig(
                    smoothingTimeConstantSeconds = SMOOTHING_SECONDS,
                    outputGain = OUTPUT_GAIN,
                    collectPopulationActivity = true,
                ),
            )
        } else null
        val actorDecoder = if (policy == Policy.COMPETITIVE_VELOCITY) {
            CompetitiveMotorDecoder(
                motorPopulations,
                CompetitiveMotorDecoderConfig(
                    smoothingTimeConstantSeconds = SMOOTHING_SECONDS,
                ),
            )
        } else null

        var pathLength = 0.0
        var actionSelections = 0
        var neutralSteps = 0
        var motorSpikes = 0
        var outcome: dev.snnsphere.domain.TargetReachingStep? = null
        repeat(MAX_STEPS) { step ->
            val state = motor.state
            val recruited = when (policy) {
                Policy.LEGACY_OPPONENT -> checkNotNull(targetEncoder).encode(
                    HabitatPoint(state.positionX, state.positionY), task.target,
                )
                Policy.COMPETITIVE_VELOCITY -> checkNotNull(stateEncoder).encode(
                    state, task.target,
                ).recruitedNeuronIds
            }
            if (recruited.isNotEmpty()) {
                bundle.network.scheduleStimulus(
                    ExternalStimulus(
                        id = "actor-policy-$seed-${policy.name}-${task.direction}-$step",
                        targetNeuronIds = recruited,
                        currentNanoAmps = SENSORY_CURRENT_NANO_AMPS,
                        startTick = bundle.network.tick,
                        durationSteps = 1,
                    ),
                )
            }
            val spikes = bundle.network.advanceStep().map { it.neuronId }
            val command = when (policy) {
                Policy.LEGACY_OPPONENT -> {
                    val decoder = checkNotNull(legacyDecoder)
                    val value = decoder.update(spikes, DELTA_TIME_SECONDS)
                    motorSpikes += decoder.lastActivity.let {
                        it.leftSpikeCount + it.rightSpikeCount + it.upSpikeCount + it.downSpikeCount
                    }
                    value
                }
                Policy.COMPETITIVE_VELOCITY -> {
                    val output = checkNotNull(actorDecoder).update(
                        spikingNeuronIds = spikes,
                        elapsedSimulationSeconds = DELTA_TIME_SECONDS,
                        bodyVelocityX = state.velocityX,
                        bodyVelocityY = state.velocityY,
                    )
                    motorSpikes += output.populationActivity.let {
                        it.leftSpikeCount + it.rightSpikeCount + it.upSpikeCount + it.downSpikeCount
                    }
                    if (output.selectedAction == null) neutralSteps++ else actionSelections++
                    output.command
                }
            }
            val previous = motor.state
            motor.advance(command, DELTA_TIME_SECONDS)
            pathLength += hypot(
                motor.state.positionX - previous.positionX,
                motor.state.positionY - previous.positionY,
            )
            outcome = environment.observe(HabitatPoint(motor.state.positionX, motor.state.positionY))
            if (outcome!!.isTerminal) return@repeat
        }
        val finalOutcome = checkNotNull(outcome)
        return Result(
            seed = seed,
            policy = policy,
            direction = task.direction,
            success = finalOutcome.reachedTarget,
            steps = finalOutcome.step,
            finalDistance = finalOutcome.distance,
            pathLength = pathLength,
            actionSelections = actionSelections,
            neutralSteps = neutralSteps,
            motorSpikes = motorSpikes,
        )
    }

    private fun writeReport(rows: List<Result>): Path {
        val csv = buildString {
            appendLine("seed,policy,direction,success,steps,final_distance,path_length,action_selections,neutral_steps,motor_spikes")
            rows.forEach { row ->
                appendLine(listOf(
                    row.seed, row.policy.name, row.direction, row.success, row.steps,
                    row.finalDistance, row.pathLength, row.actionSelections,
                    row.neutralSteps, row.motorSpikes,
                ).joinToString(","))
            }
        }
        val directory = Path.of("build", "reports", "experiments")
        Files.createDirectories(directory)
        return directory.resolve(REPORT_FILE).also { Files.writeString(it, csv) }
    }

    private companion object {
        const val DELTA_TIME_SECONDS = 0.001
        const val SENSORY_CURRENT_NANO_AMPS = 32.0
        const val SMOOTHING_SECONDS = 0.05
        const val OUTPUT_GAIN = 0.01
        const val MINIMUM_ACTIVE_INTENSITY = 1.0 / 8.0
        const val MAX_STEPS = 10_000
        const val REPORT_FILE = "sensorimotor-actor-policy.csv"
        val SEEDS = listOf(93_101L, 93_103L, 93_105L, 93_106L)
        val TASKS = listOf(
            TaskCase("RIGHT", HabitatPoint(0.25, 0.5), HabitatPoint(0.75, 0.5)),
            TaskCase("LEFT", HabitatPoint(0.75, 0.5), HabitatPoint(0.25, 0.5)),
            TaskCase("DOWN", HabitatPoint(0.5, 0.25), HabitatPoint(0.5, 0.75)),
            TaskCase("UP", HabitatPoint(0.5, 0.75), HabitatPoint(0.5, 0.25)),
        )
    }
}
