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
 * Paired, isolated comparison of the original shared associative core (V1) and
 * the channel-preserving associative circuit (V2). No plasticity, spontaneous
 * drive, motor body, reward, or environmental feedback is involved.
 */
class DirectionalPathwayArchitectureExperimentTest {
    private enum class Direction(val target: HabitatPoint) {
        RIGHT(HabitatPoint(0.75, 0.5)),
        LEFT(HabitatPoint(0.25, 0.5)),
        DOWN(HabitatPoint(0.5, 0.75)),
        UP(HabitatPoint(0.5, 0.25)),
    }

    private enum class Topology { SHARED_V1, DIRECTIONAL_V2 }

    private data class Result(
        val seed: Long,
        val topology: Topology,
        val direction: Direction,
        val associativeChannelActivityHz: Double,
        val associativeOtherActivityHz: Double,
        val motorLeftRateHz: Double,
        val motorRightRateHz: Double,
        val motorUpRateHz: Double,
        val motorDownRateHz: Double,
        val expectedAxisBalanceHz: Double,
        val expectedMotorRateHz: Double,
        val opponentMotorRateHz: Double,
        val meanHorizontalCommand: Double,
        val meanVerticalCommand: Double,
        val totalMotorSpikes: Int,
    )

    @Test
    fun pairedDirectionalPathwaysAreComparedAgainstTheSharedAssociativeBaseline() {
        val results = SEEDS.flatMap { seed ->
            Direction.entries.flatMap { direction ->
                Topology.entries.map { topology -> runCondition(seed, direction, topology) }
            }
        }

        assertEquals(SEEDS.size * Direction.entries.size * Topology.entries.size, results.size)
        assertTrue(results.all { row ->
            listOf(
                row.associativeChannelActivityHz, row.associativeOtherActivityHz,
                row.motorLeftRateHz, row.motorRightRateHz, row.motorUpRateHz, row.motorDownRateHz,
                row.expectedAxisBalanceHz, row.expectedMotorRateHz, row.opponentMotorRateHz,
                row.meanHorizontalCommand, row.meanVerticalCommand,
            ).all(Double::isFinite) && row.totalMotorSpikes >= 0
        })

        val report = writeReport(results)
        println("SNN_DIRECTIONAL_PATHWAY_REPORT=${report.toAbsolutePath()}")
        println("SNN_DIRECTIONAL_PATHWAY_ROWS=${results.size}")
        println("SNN_DIRECTIONAL_PATHWAY_SEEDS=${SEEDS.size}")
        println("SNN_DIRECTIONAL_PATHWAY_TOPOLOGIES=${Topology.entries.joinToString()}")
    }

    private fun runCondition(seed: Long, direction: Direction, topology: Topology): Result {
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
        val indexById = bundle.neuronIds.withIndex().associate { it.value to it.index }
        val encoder = TargetDirectionEncoder(bundle.neuronIdsFor(NetworkNeuronPopulation.SENSORY))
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
                        id = "directional-pathway-$seed-${topology.name}-${direction.name}-$sample",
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

        fun rate(ids: List<String>): Double =
            ids.sumOf { populationSpikes[indexById.getValue(it)] }.toDouble() /
                (ids.size * RECORDING_STEPS * DELTA_TIME_SECONDS)

        val motorRates = mapOf(
            NetworkNeuronPopulation.MOTOR_LEFT to rate(bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_LEFT)),
            NetworkNeuronPopulation.MOTOR_RIGHT to rate(bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_RIGHT)),
            NetworkNeuronPopulation.MOTOR_UP to rate(bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_UP)),
            NetworkNeuronPopulation.MOTOR_DOWN to rate(bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_DOWN)),
        )
        val (matchedAssoc, otherAssoc) = if (directional) {
            val matchedPopulation = when (direction) {
                Direction.LEFT -> NetworkNeuronPopulation.ASSOCIATIVE_LEFT
                Direction.RIGHT -> NetworkNeuronPopulation.ASSOCIATIVE_RIGHT
                Direction.UP -> NetworkNeuronPopulation.ASSOCIATIVE_UP
                Direction.DOWN -> NetworkNeuronPopulation.ASSOCIATIVE_DOWN
            }
            val matchedIds = bundle.neuronIdsFor(matchedPopulation)
            val otherIds = NetworkPopulationLayout.DIRECTIONAL_ASSOCIATIVE_POPULATIONS
                .filter { it != matchedPopulation }
                .flatMap(bundle::neuronIdsFor)
            rate(matchedIds) to rate(otherIds)
        } else {
            // V1 has one shared associative pool; its aggregate rate is reported in
            // the same column but is not a direction-matched channel measurement.
            val allAssociative = bundle.neuronIdsFor(NetworkNeuronPopulation.ASSOCIATIVE)
            rate(allAssociative) to 0.0
        }

        val (expectedMotor, opponentMotor, balance) = when (direction) {
            Direction.RIGHT -> Triple(motorRates.getValue(NetworkNeuronPopulation.MOTOR_RIGHT),
                motorRates.getValue(NetworkNeuronPopulation.MOTOR_LEFT),
                motorRates.getValue(NetworkNeuronPopulation.MOTOR_RIGHT) - motorRates.getValue(NetworkNeuronPopulation.MOTOR_LEFT))
            Direction.LEFT -> Triple(motorRates.getValue(NetworkNeuronPopulation.MOTOR_LEFT),
                motorRates.getValue(NetworkNeuronPopulation.MOTOR_RIGHT),
                motorRates.getValue(NetworkNeuronPopulation.MOTOR_LEFT) - motorRates.getValue(NetworkNeuronPopulation.MOTOR_RIGHT))
            Direction.DOWN -> Triple(motorRates.getValue(NetworkNeuronPopulation.MOTOR_DOWN),
                motorRates.getValue(NetworkNeuronPopulation.MOTOR_UP),
                motorRates.getValue(NetworkNeuronPopulation.MOTOR_DOWN) - motorRates.getValue(NetworkNeuronPopulation.MOTOR_UP))
            Direction.UP -> Triple(motorRates.getValue(NetworkNeuronPopulation.MOTOR_UP),
                motorRates.getValue(NetworkNeuronPopulation.MOTOR_DOWN),
                motorRates.getValue(NetworkNeuronPopulation.MOTOR_UP) - motorRates.getValue(NetworkNeuronPopulation.MOTOR_DOWN))
        }

        return Result(
            seed = seed,
            topology = topology,
            direction = direction,
            associativeChannelActivityHz = matchedAssoc,
            associativeOtherActivityHz = otherAssoc,
            motorLeftRateHz = motorRates.getValue(NetworkNeuronPopulation.MOTOR_LEFT),
            motorRightRateHz = motorRates.getValue(NetworkNeuronPopulation.MOTOR_RIGHT),
            motorUpRateHz = motorRates.getValue(NetworkNeuronPopulation.MOTOR_UP),
            motorDownRateHz = motorRates.getValue(NetworkNeuronPopulation.MOTOR_DOWN),
            expectedAxisBalanceHz = balance,
            expectedMotorRateHz = expectedMotor,
            opponentMotorRateHz = opponentMotor,
            meanHorizontalCommand = horizontalCommandSum / RECORDING_STEPS,
            meanVerticalCommand = verticalCommandSum / RECORDING_STEPS,
            totalMotorSpikes = NetworkPopulationLayout.MOTOR_POPULATIONS.sumOf { population ->
                bundle.neuronIdsFor(population).sumOf { populationSpikes[indexById.getValue(it)] }
            },
        )
    }

    private fun writeReport(rows: List<Result>): Path {
        val csv = buildString {
            appendLine("seed,topology,direction,associative_channel_activity_hz,associative_other_activity_hz,motor_left_rate_hz,motor_right_rate_hz,motor_up_rate_hz,motor_down_rate_hz,expected_axis_balance_hz,expected_motor_rate_hz,opponent_motor_rate_hz,mean_horizontal_command,mean_vertical_command,total_motor_spikes")
            rows.forEach { row ->
                appendLine(listOf(
                    row.seed, row.topology.name, row.direction.name,
                    row.associativeChannelActivityHz, row.associativeOtherActivityHz,
                    row.motorLeftRateHz, row.motorRightRateHz, row.motorUpRateHz, row.motorDownRateHz,
                    row.expectedAxisBalanceHz, row.expectedMotorRateHz, row.opponentMotorRateHz,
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
        const val REPORT_FILE = "directional-pathway-architecture.csv"
        val SEEDS = listOf(93_101L, 93_102L, 93_103L, 93_104L, 93_105L, 93_106L)
        val CENTER = HabitatPoint(0.5, 0.5)
    }
}
