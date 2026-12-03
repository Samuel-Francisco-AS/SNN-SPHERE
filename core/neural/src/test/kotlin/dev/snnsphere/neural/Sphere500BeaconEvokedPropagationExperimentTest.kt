package dev.snnsphere.neural

import dev.snnsphere.domain.BeaconSensorEncoder
import dev.snnsphere.domain.BeaconValence
import dev.snnsphere.domain.HabitatPoint
import dev.snnsphere.domain.MotorState
import dev.snnsphere.domain.StimulusBeacon
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Round 2 audit: time-resolved, matched no-Beacon vs Beacon sensory drive.
 * Measures sensory, directional associative and motor activity in 100 ms bins,
 * with spontaneous drive disabled or at the Runtime's nominal 2 Hz.
 * Observational only: it does not prove causal motor selection, learning or movement.
 */
class Sphere500BeaconEvokedPropagationExperimentTest {
    private enum class Condition(val valence: BeaconValence?) {
        CONTROL(null), POSITIVE(BeaconValence.POSITIVE), NEGATIVE(BeaconValence.NEGATIVE)
    }

    private data class Row(
        val seed: Long, val backgroundHz: Double, val condition: Condition,
        val phase: String, val bin: Int, val counts: Map<NetworkNeuronPopulation, Int>,
    )

    @Test
    fun comparesMatchedBaselineValenceAndPostStimulusPopulationDynamics() {
        val rows = buildList {
            SEEDS.forEach { seed ->
                BACKGROUND_RATES.forEach { background ->
                    Condition.entries.forEach { condition ->
                        addAll(runCondition(seed, background, condition))
                    }
                }
            }
        }
        assertEquals(SEEDS.size * BACKGROUND_RATES.size * Condition.entries.size * 15, rows.size)
        assertTrue(rows.all { row -> row.counts.values.all { it >= 0 } })

        val directory = Path.of("build", "reports", "experiments")
        Files.createDirectories(directory)
        val report = directory.resolve(REPORT_FILE)
        val populations = NetworkNeuronPopulation.entries
        Files.writeString(report, buildString {
            appendLine((listOf("seed", "background_hz", "condition", "phase", "bin") +
                populations.map { it.name.lowercase() + "_spikes" }).joinToString(","))
            rows.forEach { row ->
                appendLine((listOf(
                    row.seed.toString(), row.backgroundHz.toString(), row.condition.name,
                    row.phase, row.bin.toString(),
                ) + populations.map { row.counts.getOrDefault(it, 0).toString() }).joinToString(","))
            }
        })

        BACKGROUND_RATES.forEach { background ->
            Condition.entries.forEach { condition ->
                val active = rows.filter {
                    it.backgroundHz == background && it.condition == condition && it.phase == "active"
                }
                val withdrawal = rows.filter {
                    it.backgroundHz == background && it.condition == condition && it.phase == "withdrawal"
                }
                println(
                    "SNN_BEACON_EVoked background_hz=" + background +
                        " condition=" + condition.name +
                        " sensory_active=" + active.sumOf { it.counts.getOrDefault(NetworkNeuronPopulation.SENSORY, 0) } +
                        " associative_active=" + active.sumOf { row -> ASSOCIATIVE.sumOf { row.counts.getOrDefault(it, 0) } } +
                        " motor_active=" + active.sumOf { row -> MOTOR.sumOf { row.counts.getOrDefault(it, 0) } } +
                        " associative_withdrawal=" + withdrawal.sumOf { row -> ASSOCIATIVE.sumOf { row.counts.getOrDefault(it, 0) } } +
                        " motor_withdrawal=" + withdrawal.sumOf { row -> MOTOR.sumOf { row.counts.getOrDefault(it, 0) } },
                )
            }
        }
        println("SNN_BEACON_EVoked_REPORT=" + report.toAbsolutePath())
        assertTrue(Files.size(report) > 0)
    }

    private fun runCondition(seed: Long, backgroundHz: Double, condition: Condition): List<Row> {
        val bundle = Network200Factory.create(
            seed = seed,
            profile = NetworkDynamicsProfile.COMBINED_DAMPING,
            neuronCount = NetworkPopulationLayout.SPHERE_500_NEURON_COUNT,
            spontaneousEventRateHz = backgroundHz,
            populationLayout = NetworkPopulationLayout.sphere500Directional(),
            topologyProfile = NetworkTopologyProfile.SPHERE_SENSORIMOTOR_DIRECTIONAL_V3,
        )
        val network = bundle.network
        val sensoryIds = bundle.neuronIdsFor(NetworkNeuronPopulation.SENSORY)
        val beaconStart = NetworkPopulationLayout.SENSORY_NEURONS_PER_CHANNEL * 8
        val encoder = BeaconSensorEncoder(
            sensoryIds.subList(beaconStart, NetworkPopulationLayout.SENSORY_NEURON_COUNT),
        )
        val indexById = bundle.neuronIds.withIndex().associate { it.value to it.index }
        val populationByIndex = IntArray(bundle.neuronCount) { -1 }
        NetworkNeuronPopulation.entries.forEachIndexed { populationIndex, population ->
            bundle.neuronIdsFor(population).forEach { id ->
                populationByIndex[indexById.getValue(id)] = populationIndex
            }
        }
        val beacon = condition.valence?.let {
            listOf(StimulusBeacon("round2-beacon", RIGHT, it))
        } ?: emptyList()

        repeat(WARMUP_STEPS) { network.advanceStep() }
        val rows = mutableListOf<Row>()
        repeat(ACTIVE_BINS) { bin ->
            val counts = IntArray(NetworkNeuronPopulation.entries.size)
            repeat(STEPS_PER_BIN) { sample ->
                val targets = encoder.encode(AGENT, beacon)
                if (targets.isNotEmpty()) {
                    network.scheduleStimulus(
                        ExternalStimulus(
                            id = "round2-" + seed + "-" + backgroundHz + "-" + condition.name + "-" + bin + "-" + sample,
                            targetNeuronIds = targets,
                            currentNanoAmps = STIMULUS_CURRENT_NANO_AMPS,
                            startTick = network.tick,
                            durationSteps = 1,
                        ),
                    )
                }
                network.advanceStep().forEach { spike ->
                    val index = indexById.getValue(spike.neuronId)
                    val population = populationByIndex[index]
                    if (population >= 0) counts[population]++
                }
            }
            rows += Row(seed, backgroundHz, condition, "active", bin + 1,
                NetworkNeuronPopulation.entries.mapIndexed { i, p -> p to counts[i] }.toMap())
        }

        // No new Beacon stimuli during the withdrawal phase.
        repeat(WITHDRAWAL_BINS) { bin ->
            val counts = IntArray(NetworkNeuronPopulation.entries.size)
            repeat(STEPS_PER_BIN) {
                network.advanceStep().forEach { spike ->
                    val index = indexById.getValue(spike.neuronId)
                    val population = populationByIndex[index]
                    if (population >= 0) counts[population]++
                }
            }
            rows += Row(seed, backgroundHz, condition, "withdrawal", bin + 1,
                NetworkNeuronPopulation.entries.mapIndexed { i, p -> p to counts[i] }.toMap())
        }
        return rows
    }

    private companion object {
        const val STIMULUS_CURRENT_NANO_AMPS = 32.0
        const val WARMUP_STEPS = 250
        const val STEPS_PER_BIN = 100
        const val ACTIVE_BINS = 10
        const val WITHDRAWAL_BINS = 5
        const val REPORT_FILE = "sphere500-beacon-evoked-propagation.csv"
        val SEEDS = (98201L..98208L).toList()
        val BACKGROUND_RATES = listOf(0.0, 2.0)
        val AGENT = MotorState(positionX = 0.5, positionY = 0.5)
        val RIGHT = HabitatPoint(0.75, 0.5)
        val ASSOCIATIVE = listOf(
            NetworkNeuronPopulation.ASSOCIATIVE_LEFT,
            NetworkNeuronPopulation.ASSOCIATIVE_RIGHT,
            NetworkNeuronPopulation.ASSOCIATIVE_UP,
            NetworkNeuronPopulation.ASSOCIATIVE_DOWN,
        )
        val MOTOR = listOf(
            NetworkNeuronPopulation.MOTOR_LEFT,
            NetworkNeuronPopulation.MOTOR_RIGHT,
            NetworkNeuronPopulation.MOTOR_UP,
            NetworkNeuronPopulation.MOTOR_DOWN,
        )
    }
}
