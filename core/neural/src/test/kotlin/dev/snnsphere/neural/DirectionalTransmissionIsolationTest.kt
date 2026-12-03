package dev.snnsphere.neural

import dev.snnsphere.domain.HabitatPoint
import dev.snnsphere.domain.MotorNeuronPopulations
import dev.snnsphere.domain.NeuralMotorDecoder
import dev.snnsphere.domain.NeuralMotorDecoderConfig
import dev.snnsphere.domain.TargetDirectionEncoder
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Isolates target-direction transmission through the fixed Sphere-500 circuit.
 *
 * Each seed/direction pair gets a fresh network with no spontaneous drive and no
 * plasticity. A constant target-relative sensory pattern is applied for the full
 * recording window; there is no motor/environment feedback. This distinguishes
 * directional transmission from the closed-loop Target Reaching task.
 */
class DirectionalTransmissionIsolationTest {
    private enum class Direction(val target: HabitatPoint) {
        RIGHT(HabitatPoint(0.75, 0.5)),
        LEFT(HabitatPoint(0.25, 0.5)),
        DOWN(HabitatPoint(0.5, 0.75)),
        UP(HabitatPoint(0.5, 0.25)),
    }

    private data class Result(
        val seed: Long,
        val direction: Direction,
        val sensoryRateHz: Double,
        val associativeExcitatoryRateHz: Double,
        val associativeInhibitoryRateHz: Double,
        val motorLeftRateHz: Double,
        val motorRightRateHz: Double,
        val motorUpRateHz: Double,
        val motorDownRateHz: Double,
        val horizontalBalanceHz: Double,
        val verticalBalanceHz: Double,
        val meanHorizontalCommand: Double,
        val meanVerticalCommand: Double,
        val totalMotorSpikes: Int,
    )

    @Test
    fun isolatedCardinalInputsMeasureDirectionalTransmissionWithoutFeedback() {
        val results = SEEDS.flatMap { seed ->
            Direction.entries.map { direction -> runCondition(seed, direction) }
        }

        assertEquals(SEEDS.size * Direction.entries.size, results.size)
        assertTrue(results.all {
            listOf(
                it.sensoryRateHz, it.associativeExcitatoryRateHz, it.associativeInhibitoryRateHz,
                it.motorLeftRateHz, it.motorRightRateHz, it.motorUpRateHz, it.motorDownRateHz,
                it.horizontalBalanceHz, it.verticalBalanceHz,
                it.meanHorizontalCommand, it.meanVerticalCommand,
            ).all { value -> value.isFinite() } && it.totalMotorSpikes >= 0
        })

        val report = writeReport(results)
        println("SNN_DIRECTIONAL_TRANSMISSION_REPORT=${report.toAbsolutePath()}")
        println("SNN_DIRECTIONAL_TRANSMISSION_ROWS=${results.size}")
        println("SNN_DIRECTIONAL_TRANSMISSION_SEEDS=${SEEDS.size}")
        println("SNN_DIRECTIONAL_TRANSMISSION_DIRECTIONS=${Direction.entries.joinToString { it.name }}")
    }

    private fun runCondition(seed: Long, direction: Direction): Result {
        val bundle = Network200Factory.create(
            seed = seed,
            profile = NetworkDynamicsProfile.COMBINED_DAMPING,
            neuronCount = NetworkPopulationLayout.SPHERE_500_NEURON_COUNT,
            spontaneousEventRateHz = 0.0,
            populationLayout = NetworkPopulationLayout.sphere500(),
            topologyProfile = NetworkTopologyProfile.SPHERE_SENSORIMOTOR_V1,
        )

        // A separate network instance is already created for this exact seed/input pair.
        // The factory network is used directly: no plasticity is configured and its
        // spontaneous generator is disabled.
        val indexById = bundle.neuronIds.withIndex().associate { it.value to it.index }
        val encoder = TargetDirectionEncoder(bundle.neuronIds)
        val motorDecoder = NeuralMotorDecoder(
            MotorNeuronPopulations(
                left = bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_LEFT),
                right = bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_RIGHT),
                up = bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_UP),
                down = bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_DOWN),
            ),
            NeuralMotorDecoderConfig(
                smoothingTimeConstantSeconds = SMOOTHING_SECONDS,
                outputGain = OUTPUT_GAIN,
            ),
        )

        repeat(WARMUP_STEPS) { bundle.network.advanceStep() }

        val populationSpikes = IntArray(bundle.neuronCount)
        var horizontalCommandSum = 0.0
        var verticalCommandSum = 0.0

        repeat(RECORDING_STEPS) { sample ->
            val recruited = encoder.encode(CENTER, direction.target)
            if (recruited.isNotEmpty()) {
                bundle.network.scheduleStimulus(
                    ExternalStimulus(
                        id = "directional-isolation-$seed-${direction.name}-$sample",
                        targetNeuronIds = recruited,
                        currentNanoAmps = SENSORY_CURRENT_NANO_AMPS,
                        startTick = bundle.network.tick,
                        durationSteps = 1,
                    ),
                )
            }
            val spikes = bundle.network.advanceStep().map { it.neuronId }
            spikes.forEach { neuronId -> populationSpikes[indexById.getValue(neuronId)]++ }
            val command = motorDecoder.update(spikes, DELTA_TIME_SECONDS)
            horizontalCommandSum += command.horizontal
            verticalCommandSum += command.vertical
        }

        fun rate(range: IntRange): Double =
            range.sumOf { populationSpikes[it] }.toDouble() /
                (range.count() * RECORDING_STEPS * DELTA_TIME_SECONDS)

        val left = rate(MOTOR_LEFT_RANGE)
        val right = rate(MOTOR_RIGHT_RANGE)
        val up = rate(MOTOR_UP_RANGE)
        val down = rate(MOTOR_DOWN_RANGE)

        return Result(
            seed = seed,
            direction = direction,
            sensoryRateHz = rate(SENSORY_RANGE),
            associativeExcitatoryRateHz = rate(ASSOCIATIVE_EXCITATORY_RANGE),
            associativeInhibitoryRateHz = rate(ASSOCIATIVE_INHIBITORY_RANGE),
            motorLeftRateHz = left,
            motorRightRateHz = right,
            motorUpRateHz = up,
            motorDownRateHz = down,
            horizontalBalanceHz = right - left,
            verticalBalanceHz = down - up,
            meanHorizontalCommand = horizontalCommandSum / RECORDING_STEPS,
            meanVerticalCommand = verticalCommandSum / RECORDING_STEPS,
            totalMotorSpikes = MOTOR_RANGE.sumOf { populationSpikes[it] },
        )
    }

    private fun writeReport(rows: List<Result>): Path {
        val csv = buildString {
            appendLine("seed,direction,sensory_rate_hz,associative_excitatory_rate_hz,associative_inhibitory_rate_hz,motor_left_rate_hz,motor_right_rate_hz,motor_up_rate_hz,motor_down_rate_hz,horizontal_balance_hz,vertical_balance_hz,mean_horizontal_command,mean_vertical_command,total_motor_spikes")
            rows.forEach { row ->
                appendLine(listOf(
                    row.seed, row.direction.name, row.sensoryRateHz,
                    row.associativeExcitatoryRateHz, row.associativeInhibitoryRateHz,
                    row.motorLeftRateHz, row.motorRightRateHz, row.motorUpRateHz, row.motorDownRateHz,
                    row.horizontalBalanceHz, row.verticalBalanceHz,
                    row.meanHorizontalCommand, row.meanVerticalCommand, row.totalMotorSpikes,
                ).joinToString(","))
            }
        }
        val directory = Path.of("build", "reports", "experiments")
        Files.createDirectories(directory)
        return directory.resolve(REPORT_FILE).also { Files.writeString(it, csv) }
    }

    private companion object {
        const val DELTA_TIME_SECONDS = 0.001
        const val WARMUP_STEPS = 250
        const val RECORDING_STEPS = 1_000
        const val SENSORY_CURRENT_NANO_AMPS = 32.0
        const val SMOOTHING_SECONDS = 0.05
        const val OUTPUT_GAIN = 0.01
        const val REPORT_FILE = "directional-transmission-isolation.csv"
        val SEEDS = listOf(93_101L, 93_102L, 93_103L, 93_104L, 93_105L, 93_106L)
        val CENTER = HabitatPoint(0.5, 0.5)
        val SENSORY_RANGE = 0 until 96
        val ASSOCIATIVE_EXCITATORY_RANGE = 208 until 350
        val ASSOCIATIVE_INHIBITORY_RANGE = 350 until 500
        val MOTOR_LEFT_RANGE = 96 until 124
        val MOTOR_RIGHT_RANGE = 124 until 152
        val MOTOR_UP_RANGE = 152 until 180
        val MOTOR_DOWN_RANGE = 180 until 208
        val MOTOR_RANGE = 96 until 208
    }
}
