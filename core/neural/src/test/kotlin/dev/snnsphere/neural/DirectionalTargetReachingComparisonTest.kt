package dev.snnsphere.neural

import dev.snnsphere.domain.HabitatPoint
import dev.snnsphere.domain.MotorNeuronPopulations
import dev.snnsphere.domain.NeuralMotorDecoder
import dev.snnsphere.domain.NeuralMotorDecoderConfig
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
 * Closed-loop, no-plasticity comparison of shared V1 and channel-preserving V2.
 * Uses identical seeds, target tasks, dynamics, decoder, motor and step budget.
 * This tests whether isolated directional transmission translates into useful
 * target-directed movement; it does not test learning.
 */
class DirectionalTargetReachingComparisonTest {
    private enum class Topology { SHARED_V1, DIRECTIONAL_V2 }

    private data class TaskCase(
        val direction: String,
        val start: HabitatPoint,
        val target: HabitatPoint,
    )

    private data class Episode(
        val seed: Long,
        val topology: Topology,
        val direction: String,
        val success: Boolean,
        val steps: Int,
        val finalDistance: Double,
        val pathLength: Double,
        val motorLeftSpikes: Int,
        val motorRightSpikes: Int,
        val motorUpSpikes: Int,
        val motorDownSpikes: Int,
        val meanHorizontalCommand: Double,
        val meanVerticalCommand: Double,
        val meanAbsoluteCommand: Double,
        val meanExpectedAxisCommand: Double,
    )

    @Test
    fun pairedClosedLoopTargetReachingComparesV1AndV2WithoutPlasticity() {
        val episodes = SEEDS.flatMap { seed ->
            TASKS.flatMap { task ->
                Topology.entries.map { topology -> runEpisode(seed, task, topology) }
            }
        }

        assertEquals(SEEDS.size * TASKS.size * Topology.entries.size, episodes.size)
        assertTrue(episodes.all { row ->
            row.finalDistance.isFinite() && row.finalDistance >= 0.0 &&
                row.pathLength.isFinite() && row.meanHorizontalCommand.isFinite() &&
                row.meanVerticalCommand.isFinite() && row.meanAbsoluteCommand.isFinite() &&
                row.meanExpectedAxisCommand.isFinite() &&
                row.motorLeftSpikes >= 0 && row.motorRightSpikes >= 0 &&
                row.motorUpSpikes >= 0 && row.motorDownSpikes >= 0
        })

        val report = writeReport(episodes)
        Topology.entries.forEach { topology ->
            val rows = episodes.filter { it.topology == topology }
            println("SNN_DIRECTIONAL_TARGET_REACHING_${topology.name}_SUCCESS=" +
                rows.count { it.success } + "/${rows.size}")
            println("SNN_DIRECTIONAL_TARGET_REACHING_${topology.name}_MEAN_FINAL_DISTANCE=" +
                rows.map { it.finalDistance }.average())
            println("SNN_DIRECTIONAL_TARGET_REACHING_${topology.name}_MEAN_PATH_LENGTH=" +
                rows.map { it.pathLength }.average())
        }
        println("SNN_DIRECTIONAL_TARGET_REACHING_REPORT=${report.toAbsolutePath()}")
        println("SNN_DIRECTIONAL_TARGET_REACHING_ROWS=${episodes.size}")
    }

    private fun runEpisode(seed: Long, task: TaskCase, topology: Topology): Episode {
        val directional = topology == Topology.DIRECTIONAL_V2
        val bundle = Network200Factory.create(
            seed = seed,
            profile = NetworkDynamicsProfile.COMBINED_DAMPING,
            neuronCount = NetworkPopulationLayout.SPHERE_500_NEURON_COUNT,
            spontaneousEventRateHz = 0.0,
            populationLayout = if (directional) {
                NetworkPopulationLayout.sphere500Directional()
            } else {
                NetworkPopulationLayout.sphere500()
            },
            topologyProfile = if (directional) {
                NetworkTopologyProfile.SPHERE_SENSORIMOTOR_DIRECTIONAL_V2
            } else {
                NetworkTopologyProfile.SPHERE_SENSORIMOTOR_V1
            },
        )
        val environment = TargetReachingTask(
            TargetReachingTaskConfig(maximumSteps = MAX_STEPS),
        )
        environment.reset(task.start, task.target)
        val motor = SphereMotor(initialState = dev.snnsphere.domain.MotorState(
            positionX = task.start.x,
            positionY = task.start.y,
        ))
        val sensory = TargetDirectionEncoder(
            bundle.neuronIdsFor(NetworkNeuronPopulation.SENSORY),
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
        var motorLeftSpikes = 0
        var motorRightSpikes = 0
        var motorUpSpikes = 0
        var motorDownSpikes = 0
        var horizontalSum = 0.0
        var verticalSum = 0.0
        var absoluteCommandSum = 0.0
        var expectedAxisCommandSum = 0.0
        var observedSteps = 0
        var lastStep: dev.snnsphere.domain.TargetReachingStep? = null

        for (step in 0 until MAX_STEPS) {
            val position = HabitatPoint(motor.state.positionX, motor.state.positionY)
            val recruited = sensory.encode(position, task.target)
            if (recruited.isNotEmpty()) {
                bundle.network.scheduleStimulus(
                    ExternalStimulus(
                        id = "closed-loop-$seed-${topology.name}-${task.direction}-$step",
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
            horizontalSum += command.horizontal
            verticalSum += command.vertical
            absoluteCommandSum += hypot(command.horizontal, command.vertical)
            expectedAxisCommandSum += when (task.direction) {
                "RIGHT" -> command.horizontal
                "LEFT" -> -command.horizontal
                "DOWN" -> command.vertical
                "UP" -> -command.vertical
                else -> error("Unknown direction: ${task.direction}")
            }
            observedSteps++

            val previousX = motor.state.positionX
            val previousY = motor.state.positionY
            motor.advance(command, DELTA_TIME_SECONDS)
            pathLength += hypot(motor.state.positionX - previousX, motor.state.positionY - previousY)
            lastStep = environment.observe(HabitatPoint(motor.state.positionX, motor.state.positionY))
            if (lastStep.isTerminal) break
        }

        val outcome = checkNotNull(lastStep)
        return Episode(
            seed = seed,
            topology = topology,
            direction = task.direction,
            success = outcome.reachedTarget,
            steps = outcome.step,
            finalDistance = outcome.distance,
            pathLength = pathLength,
            motorLeftSpikes = motorLeftSpikes,
            motorRightSpikes = motorRightSpikes,
            motorUpSpikes = motorUpSpikes,
            motorDownSpikes = motorDownSpikes,
            meanHorizontalCommand = horizontalSum / observedSteps,
            meanVerticalCommand = verticalSum / observedSteps,
            meanAbsoluteCommand = absoluteCommandSum / observedSteps,
            meanExpectedAxisCommand = expectedAxisCommandSum / observedSteps,
        )
    }

    private fun writeReport(rows: List<Episode>): Path {
        val csv = buildString {
            appendLine("seed,topology,direction,success,steps,final_distance,path_length,motor_left_spikes,motor_right_spikes,motor_up_spikes,motor_down_spikes,mean_horizontal_command,mean_vertical_command,mean_absolute_command,mean_expected_axis_command")
            rows.forEach { row ->
                appendLine(listOf(
                    row.seed, row.topology.name, row.direction, row.success, row.steps,
                    row.finalDistance, row.pathLength, row.motorLeftSpikes, row.motorRightSpikes,
                    row.motorUpSpikes, row.motorDownSpikes, row.meanHorizontalCommand,
                    row.meanVerticalCommand, row.meanAbsoluteCommand, row.meanExpectedAxisCommand,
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
        const val MOTOR_SMOOTHING_SECONDS = 0.05
        const val MOTOR_OUTPUT_GAIN = 0.01
        const val MAX_STEPS = 2_000
        const val REPORT_FILE = "directional-target-reaching-comparison.csv"
        val SEEDS = listOf(93_101L, 93_102L, 93_103L, 93_104L, 93_105L, 93_106L)
        val TASKS = listOf(
            TaskCase("RIGHT", HabitatPoint(0.25, 0.5), HabitatPoint(0.75, 0.5)),
            TaskCase("LEFT", HabitatPoint(0.75, 0.5), HabitatPoint(0.25, 0.5)),
            TaskCase("DOWN", HabitatPoint(0.5, 0.25), HabitatPoint(0.5, 0.75)),
            TaskCase("UP", HabitatPoint(0.5, 0.75), HabitatPoint(0.5, 0.25)),
        )
    }
}
