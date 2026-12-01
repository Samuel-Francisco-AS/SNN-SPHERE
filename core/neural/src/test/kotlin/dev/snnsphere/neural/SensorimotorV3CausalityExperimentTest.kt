package dev.snnsphere.neural

import dev.snnsphere.domain.HabitatPoint
import dev.snnsphere.domain.MotorNeuronPopulations
import dev.snnsphere.domain.NeuralMotorDecoder
import dev.snnsphere.domain.NeuralMotorDecoderConfig
import dev.snnsphere.domain.TargetDirectionEncoder
import java.nio.file.Files
import java.nio.file.Path
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * V3 paired causal experiment. Every seed is evaluated under a neutral control
 * and four matched directional sensory conditions using a fresh, identically
 * seeded Sphere-500 network. Plasticity is disabled: this isolates transmission
 * and readout from learning.
 */
class SensorimotorV3CausalityExperimentTest {
    private enum class Direction(val target: HabitatPoint, val axis: Axis, val sign: Double) {
        CONTROL(CENTER, Axis.NONE, 0.0),
        RIGHT(HabitatPoint(0.75, 0.5), Axis.HORIZONTAL, 1.0),
        LEFT(HabitatPoint(0.25, 0.5), Axis.HORIZONTAL, -1.0),
        DOWN(HabitatPoint(0.5, 0.75), Axis.VERTICAL, 1.0),
        UP(HabitatPoint(0.5, 0.25), Axis.VERTICAL, -1.0),
    }

    private enum class Axis { NONE, HORIZONTAL, VERTICAL }

    private data class Observation(
        val seed: Long,
        val direction: Direction,
        val sensorySpikes: Int,
        val sensoryActiveNeurons: Int,
        val associativeLeftHz: Double,
        val associativeRightHz: Double,
        val associativeUpHz: Double,
        val associativeDownHz: Double,
        val motorLeftHz: Double,
        val motorRightHz: Double,
        val motorUpHz: Double,
        val motorDownHz: Double,
        val motorActiveNeurons: Int,
        val horizontalCommand: Double,
        val verticalCommand: Double,
        val networkRateHz: Double,
        val saturatedNeuronFraction: Double,
    ) {
        val horizontalBalanceHz get() = motorRightHz - motorLeftHz
        val verticalBalanceHz get() = motorDownHz - motorUpHz
        val expectedAxisBalanceHz get() = when (direction.axis) {
            Axis.HORIZONTAL -> horizontalBalanceHz * direction.sign
            Axis.VERTICAL -> verticalBalanceHz * direction.sign
            Axis.NONE -> 0.0
        }
    }

    private data class Contrast(val name: String, val values: List<Double>) {
        val mean = values.average()
        val sd = if (values.size < 2) 0.0 else
            sqrt(values.sumOf { (it - mean) * (it - mean) } / (values.size - 1))
        val margin95 = if (values.size < 2) 0.0 else 2.093 * sd / sqrt(values.size.toDouble())
        val lower95 = mean - margin95
        val upper95 = mean + margin95
    }

    @Test
    fun v3DirectionalInputsAreComparedWithPairedSpontaneousControl() {
        val rows = SEEDS.flatMap { seed -> Direction.entries.map { runCondition(seed, it) } }
        assertEquals(SEEDS.size * Direction.entries.size, rows.size)
        assertTrue(rows.all { row ->
            listOf(
                row.associativeLeftHz, row.associativeRightHz, row.associativeUpHz,
                row.associativeDownHz, row.motorLeftHz, row.motorRightHz,
                row.motorUpHz, row.motorDownHz, row.horizontalCommand,
                row.verticalCommand, row.networkRateHz, row.saturatedNeuronFraction,
            ).all(Double::isFinite)
        })
        assertTrue(rows.all { it.sensorySpikes >= 0 && it.motorActiveNeurons in 0..MOTOR_NEURON_COUNT })

        val bySeed = rows.groupBy { it.seed }.mapValues { (_, values) ->
            values.associateBy { it.direction }
        }
        val contrasts = buildList {
            add(paired("RIGHT_MINUS_CONTROL_HORIZONTAL", bySeed) { r ->
                r.getValue(Direction.RIGHT).horizontalBalanceHz -
                    r.getValue(Direction.CONTROL).horizontalBalanceHz
            })
            add(paired("LEFT_MINUS_CONTROL_HORIZONTAL", bySeed) { r ->
                r.getValue(Direction.LEFT).horizontalBalanceHz -
                    r.getValue(Direction.CONTROL).horizontalBalanceHz
            })
            add(paired("DOWN_MINUS_CONTROL_VERTICAL", bySeed) { r ->
                r.getValue(Direction.DOWN).verticalBalanceHz -
                    r.getValue(Direction.CONTROL).verticalBalanceHz
            })
            add(paired("UP_MINUS_CONTROL_VERTICAL", bySeed) { r ->
                r.getValue(Direction.UP).verticalBalanceHz -
                    r.getValue(Direction.CONTROL).verticalBalanceHz
            })
            add(paired("RIGHT_MINUS_LEFT_HORIZONTAL", bySeed) { r ->
                r.getValue(Direction.RIGHT).horizontalBalanceHz -
                    r.getValue(Direction.LEFT).horizontalBalanceHz
            })
            add(paired("DOWN_MINUS_UP_VERTICAL", bySeed) { r ->
                r.getValue(Direction.DOWN).verticalBalanceHz -
                    r.getValue(Direction.UP).verticalBalanceHz
            })
        }

        val report = writeReport(rows, contrasts)
        println("SNN_SENSORIMOTOR_V3_REPORT=" + report.toAbsolutePath())
        println("SNN_SENSORIMOTOR_V3_SEEDS=" + SEEDS.size)
        contrasts.forEach { c ->
            println("SNN_SENSORIMOTOR_V3_CONTRAST name=${c.name} n=${c.values.size} " +
                "mean_hz=${c.mean} ci95=[${c.lower95},${c.upper95}]")
        }
    }

    private fun runCondition(seed: Long, direction: Direction): Observation {
        val bundle = Network200Factory.create(
            seed = seed,
            profile = NetworkDynamicsProfile.COMBINED_DAMPING,
            neuronCount = NetworkPopulationLayout.SPHERE_500_NEURON_COUNT,
            spontaneousEventRateHz = SPONTANEOUS_DRIVE_HZ,
            populationLayout = NetworkPopulationLayout.sphere500Directional(),
            topologyProfile = NetworkTopologyProfile.SPHERE_SENSORIMOTOR_DIRECTIONAL_V3,
        )
        val network = bundle.network
        val indexById = bundle.neuronIds.withIndex().associate { it.value to it.index }
        val encoder = TargetDirectionEncoder(bundle.neuronIdsFor(NetworkNeuronPopulation.SENSORY))
        val decoder = NeuralMotorDecoder(
            MotorNeuronPopulations(
                left = bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_LEFT),
                right = bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_RIGHT),
                up = bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_UP),
                down = bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_DOWN),
            ),
            NeuralMotorDecoderConfig(
                smoothingTimeConstantSeconds = DECODER_SMOOTHING_SECONDS,
                outputGain = DECODER_OUTPUT_GAIN,
            ),
        )
        val counts = IntArray(bundle.neuronCount)
        val active = BooleanArray(bundle.neuronCount)
        var sensorySpikes = 0
        var horizontalCommand = 0.0
        var verticalCommand = 0.0

        repeat(WARMUP_STEPS) { network.advanceStep() }
        val targets = if (direction == Direction.CONTROL) emptySet()
            else encoder.encode(CENTER, direction.target).toSet()

        repeat(RECORDING_STEPS) { sample ->
            if (targets.isNotEmpty()) network.scheduleStimulus(
                ExternalStimulus(
                    id = "v3-causality-$seed-${direction.name}-$sample",
                    targetNeuronIds = targets,
                    currentNanoAmps = STIMULUS_CURRENT_NANO_AMPS,
                    startTick = network.tick,
                    durationSteps = 1,
                ),
            )
            val spikes = network.advanceStep().map { it.neuronId }
            spikes.forEach { id ->
                val index = indexById.getValue(id)
                counts[index]++
                active[index] = true
                if (id in bundle.neuronIdsFor(NetworkNeuronPopulation.SENSORY)) sensorySpikes++
            }
            val command = decoder.update(spikes, DELTA_TIME_SECONDS)
            horizontalCommand += command.horizontal
            verticalCommand += command.vertical
        }

        fun rate(population: NetworkNeuronPopulation): Double {
            val ids = bundle.neuronIdsFor(population)
            return ids.sumOf { counts[indexById.getValue(it)] }.toDouble() /
                (ids.size * RECORDING_SECONDS)
        }
        val motorPopulations = NetworkPopulationLayout.MOTOR_POPULATIONS
        val motorActive = motorPopulations.sumOf { population ->
            bundle.neuronIdsFor(population).count { active[indexById.getValue(it)] }
        }
        val saturated = counts.count { it / RECORDING_SECONDS >= SATURATION_RATE_HZ }

        return Observation(
            seed = seed,
            direction = direction,
            sensorySpikes = sensorySpikes,
            sensoryActiveNeurons = bundle.neuronIdsFor(NetworkNeuronPopulation.SENSORY)
                .count { active[indexById.getValue(it)] },
            associativeLeftHz = rate(NetworkNeuronPopulation.ASSOCIATIVE_LEFT),
            associativeRightHz = rate(NetworkNeuronPopulation.ASSOCIATIVE_RIGHT),
            associativeUpHz = rate(NetworkNeuronPopulation.ASSOCIATIVE_UP),
            associativeDownHz = rate(NetworkNeuronPopulation.ASSOCIATIVE_DOWN),
            motorLeftHz = rate(NetworkNeuronPopulation.MOTOR_LEFT),
            motorRightHz = rate(NetworkNeuronPopulation.MOTOR_RIGHT),
            motorUpHz = rate(NetworkNeuronPopulation.MOTOR_UP),
            motorDownHz = rate(NetworkNeuronPopulation.MOTOR_DOWN),
            motorActiveNeurons = motorActive,
            horizontalCommand = horizontalCommand / RECORDING_STEPS,
            verticalCommand = verticalCommand / RECORDING_STEPS,
            networkRateHz = counts.sum().toDouble() / (bundle.neuronCount * RECORDING_SECONDS),
            saturatedNeuronFraction = saturated.toDouble() / bundle.neuronCount,
        )
    }

    private fun paired(
        name: String,
        rows: Map<Long, Map<Direction, Observation>>,
        value: (Map<Direction, Observation>) -> Double,
    ) = Contrast(name, rows.values.map(value))

    private fun writeReport(rows: List<Observation>, contrasts: List<Contrast>): Path {
        val csv = buildString {
            appendLine("row_type,seed,direction,sensory_spikes,sensory_active_neurons,assoc_left_hz,assoc_right_hz,assoc_up_hz,assoc_down_hz,motor_left_hz,motor_right_hz,motor_up_hz,motor_down_hz,horizontal_balance_hz,vertical_balance_hz,motor_active_neurons,horizontal_command,vertical_command,network_rate_hz,saturated_neuron_fraction,contrast,mean_hz,ci95_lower_hz,ci95_upper_hz,n")
            rows.forEach { r ->
                appendLine(listOf(
                    "OBSERVATION", r.seed, r.direction.name, r.sensorySpikes, r.sensoryActiveNeurons,
                    r.associativeLeftHz, r.associativeRightHz, r.associativeUpHz, r.associativeDownHz,
                    r.motorLeftHz, r.motorRightHz, r.motorUpHz, r.motorDownHz,
                    r.horizontalBalanceHz, r.verticalBalanceHz, r.motorActiveNeurons,
                    r.horizontalCommand, r.verticalCommand, r.networkRateHz,
                    r.saturatedNeuronFraction, "", "", "", "", "",
                ).joinToString(","))
            }
            contrasts.forEach { c ->
                appendLine(listOf(
                    "PAIRED_CONTRAST", "", "", "", "", "", "", "", "", "", "", "", "", "", "", "",
                    "", "", "", "", c.name, c.mean, c.lower95, c.upper95, c.values.size,
                ).joinToString(","))
            }
        }
        val directory = Path.of("build", "reports", "experiments")
        Files.createDirectories(directory)
        return directory.resolve(REPORT_FILE).also { Files.writeString(it, csv) }
    }

    private companion object {
        const val SPONTANEOUS_DRIVE_HZ = 2.0
        const val STIMULUS_CURRENT_NANO_AMPS = 32.0
        const val DELTA_TIME_SECONDS = 0.001
        const val WARMUP_STEPS = 250
        const val RECORDING_STEPS = 500
        const val RECORDING_SECONDS = RECORDING_STEPS * DELTA_TIME_SECONDS
        const val SATURATION_RATE_HZ = 450.0
        const val DECODER_SMOOTHING_SECONDS = 0.05
        const val DECODER_OUTPUT_GAIN = 0.01
        const val MOTOR_NEURON_COUNT = 112
        const val REPORT_FILE = "sensorimotor-v3-causality.csv"
        val CENTER = HabitatPoint(0.5, 0.5)
        val SEEDS = (94_001L..94_020L).toList()
    }
}
