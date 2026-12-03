package dev.snnsphere.neural

import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * First-round audit of neural participation using the Android Runtime's 500-neuron
 * directional topology and dynamics profile.
 *
 * This is a deterministic engineering experiment, not a biological model validation
 * or an Android-device benchmark. It does not alter production parameters.
 */
class Sphere500RuntimeActivityAuditExperimentTest {
    private data class Scenario(
        val id: String,
        val spontaneousEventRateHz: Double,
        val externalCurrentsNanoAmps: Map<String, Double> = emptyMap(),
    )

    private data class WindowMetrics(
        val scenario: String,
        val window: Int,
        val totalSpikes: Int,
        val populationRateHz: Double,
        val uniqueActiveNeurons: Int,
        val activeFraction: Double,
        val maxSimultaneousSpikesPerTick: Int,
        val spikesByPopulation: Map<NetworkNeuronPopulation, Int>,
        val uniqueActiveByPopulation: Map<NetworkNeuronPopulation, Int>,
    )

    @Test
    fun auditsRuntimeBaselineAndPositiveNegativeSensoryRecruitment() {
        val scenarios = listOf(
            Scenario(
                id = "runtime_no_beacon_background_2hz",
                spontaneousEventRateHz = RUNTIME_SPONTANEOUS_EVENT_RATE_HZ,
            ),
            Scenario(
                id = "runtime_no_input_background_off",
                spontaneousEventRateHz = 0.0,
            ),
            Scenario(
                id = "positive_beacon_sensor_drive",
                spontaneousEventRateHz = RUNTIME_SPONTANEOUS_EVENT_RATE_HZ,
                externalCurrentsNanoAmps = positiveBeaconSensorDrive(),
            ),
            Scenario(
                id = "negative_beacon_sensor_drive",
                spontaneousEventRateHz = RUNTIME_SPONTANEOUS_EVENT_RATE_HZ,
                externalCurrentsNanoAmps = negativeBeaconSensorDrive(),
            ),
        )

        val rows = scenarios.flatMap(::runScenario)
        assertEquals(scenarios.size * WINDOW_COUNT, rows.size)
        assertTrue(rows.all {
            it.populationRateHz.isFinite() &&
                it.uniqueActiveNeurons in 0..NEURON_COUNT &&
                it.activeFraction in 0.0..1.0 &&
                it.maxSimultaneousSpikesPerTick >= 0
        }, "All activity measurements must remain finite and bounded.")

        val baseline = rows.filter { it.scenario == "runtime_no_beacon_background_2hz" }
        assertTrue(baseline.sumOf { it.totalSpikes } > 0,
            "The production background-drive configuration should produce measurable activity.")

        val silentControl = rows.filter { it.scenario == "runtime_no_input_background_off" }
        assertEquals(0, silentControl.sumOf { it.totalSpikes },
            "With no background or external input, the zero-current network should remain silent.")

        val positive = rows.filter { it.scenario == "positive_beacon_sensor_drive" }
        val negative = rows.filter { it.scenario == "negative_beacon_sensor_drive" }
        assertTrue(positive.sumOf { it.spikesByPopulation.getValue(NetworkNeuronPopulation.SENSORY) } > 0,
            "Positive Beacon sensory input must evoke sensory spikes.")
        assertTrue(negative.sumOf { it.spikesByPopulation.getValue(NetworkNeuronPopulation.SENSORY) } > 0,
            "Negative Beacon sensory input must evoke sensory spikes.")

        val bundle = createRuntimeNetwork(RUNTIME_SPONTANEOUS_EVENT_RATE_HZ)
        val positiveValenceIds = listOf("neuron-076", "neuron-077")
        val negativeValenceIds = listOf("neuron-078", "neuron-079")
        assertEquals(96, bundle.neuronIdsFor(NetworkNeuronPopulation.SENSORY).size)
        assertTrue(NetworkPopulationLayout.MOTOR_POPULATIONS.all {
            bundle.neuronIdsFor(it).size == NetworkPopulationLayout.MOTOR_NEURONS_PER_POPULATION
        })
        assertTrue((positiveValenceIds + negativeValenceIds).all {
            bundle.neuronPolarities.getValue(it) == NeuronPolarity.EXCITATORY
        }, "Both valence-coded sensory groups are excitatory in the current Runtime layout.")

        writeReport(rows)
        scenarios.forEach { scenario ->
            val scenarioRows = rows.filter { it.scenario == scenario.id }
            println(
                "SNN_RUNTIME_ACTIVITY_AUDIT scenario=${scenario.id}" +
                    " mean_population_rate_hz=${scenarioRows.map { it.populationRateHz }.average()}" +
                    " unique_active_per_window=${scenarioRows.joinToString(";") { it.uniqueActiveNeurons.toString() }}" +
                    " peak_simultaneous_spikes=${scenarioRows.maxOf { it.maxSimultaneousSpikesPerTick }}",
            )
        }
    }

    private fun runScenario(scenario: Scenario): List<WindowMetrics> {
        val bundle = createRuntimeNetwork(scenario.spontaneousEventRateHz)
        val populationByNeuronId = buildMap {
            NetworkNeuronPopulation.entries.forEach { population ->
                bundle.neuronIdsFor(population).forEach { neuronId ->
                    put(neuronId, population)
                }
            }
        }
        return buildList {
            repeat(WINDOW_COUNT) { windowIndex ->
                val activeByPopulation = NetworkNeuronPopulation.entries.associateWith {
                    mutableSetOf<String>()
                }
                val spikesByPopulation = NetworkNeuronPopulation.entries.associateWith { 0 }.toMutableMap()
                var totalSpikes = 0
                var maxSimultaneousSpikes = 0

                repeat(WINDOW_STEPS) {
                    val spikes = bundle.network.advanceStep(scenario.externalCurrentsNanoAmps)
                    totalSpikes += spikes.size
                    maxSimultaneousSpikes = maxOf(maxSimultaneousSpikes, spikes.size)
                    spikes.forEach { spike ->
                        val population = populationByNeuronId[spike.neuronId]
                            ?: error("Spike emitted by neuron outside the Runtime population layout: ${spike.neuronId}")
                        activeByPopulation.getValue(population).add(spike.neuronId)
                        spikesByPopulation[population] = spikesByPopulation.getValue(population) + 1
                    }
                }

                val uniqueActiveByPopulation = activeByPopulation.mapValues { it.value.size }
                val uniqueActiveNeurons = uniqueActiveByPopulation.values.sum()
                val windowSeconds = WINDOW_STEPS * bundle.network.deltaTimeMs / 1_000.0
                add(
                    WindowMetrics(
                        scenario = scenario.id,
                        window = windowIndex + 1,
                        totalSpikes = totalSpikes,
                        populationRateHz = totalSpikes / (NEURON_COUNT * windowSeconds),
                        uniqueActiveNeurons = uniqueActiveNeurons,
                        activeFraction = uniqueActiveNeurons.toDouble() / NEURON_COUNT,
                        maxSimultaneousSpikesPerTick = maxSimultaneousSpikes,
                        spikesByPopulation = spikesByPopulation.toMap(),
                        uniqueActiveByPopulation = uniqueActiveByPopulation,
                    ),
                )
            }
        }
    }

    /** Mirrors the app's fresh-network parameters; persisted device weights are not loaded. */
    private fun createRuntimeNetwork(spontaneousEventRateHz: Double): Network200 =
        Network200Factory.create(
            seed = RUNTIME_TOPOLOGY_SEED,
            profile = NetworkDynamicsProfile.COMBINED_DAMPING,
            neuronCount = Network200Factory.LARGE_NETWORK_NEURON_COUNT,
            spontaneousEventRateHz = spontaneousEventRateHz,
            spontaneousPulseCurrentNanoAmps = RUNTIME_SPONTANEOUS_PULSE_NANO_AMPS,
            populationLayout = NetworkPopulationLayout.sphere500Directional(),
            topologyProfile = NetworkTopologyProfile.SPHERE_SENSORIMOTOR_DIRECTIONAL_V3,
            stdpConfig = StdpConfig(
                aPlusNanoAmps = 0.002,
                aMinusNanoAmps = 0.0024,
                tauPlusMs = 20.0,
                tauMinusMs = 20.0,
                maximumWeightNanoAmps = 4.0,
            ),
            rewardModulationConfig = RewardModulationConfig(
                eligibilityTimeConstantMs = 1_000.0,
                learningRateNanoAmps = 0.0002,
                maximumEligibility = 2.0,
                maximumWeightChangePerRewardNanoAmps = 0.002,
                minimumWeightNanoAmps = 0.0,
                maximumWeightNanoAmps = 4.0,
            ),
        )

    /**
     * One rightward Beacon bearing plus its two positive-valence context neurons.
     * The same 32 nA drive is applied during each 1 ms step, matching the Runtime's
     * repeated scheduled-current semantics for a stable sensory target set.
     */
    private fun positiveBeaconSensorDrive(): Map<String, Double> = buildMap {
        listOf("neuron-067", "neuron-068", "neuron-069", "neuron-076", "neuron-077")
            .forEach { put(it, RUNTIME_SENSORY_CURRENT_NANO_AMPS) }
    }

    /** Same bearing/current magnitude, but uses the two negative-valence context neurons. */
    private fun negativeBeaconSensorDrive(): Map<String, Double> = buildMap {
        listOf("neuron-067", "neuron-068", "neuron-069", "neuron-078", "neuron-079")
            .forEach { put(it, RUNTIME_SENSORY_CURRENT_NANO_AMPS) }
    }

    private fun writeReport(rows: List<WindowMetrics>) {
        val populationColumns = NetworkNeuronPopulation.entries.flatMap { population ->
            listOf(
                "${population.name.lowercase()}_spikes",
                "${population.name.lowercase()}_unique_active",
            )
        }
        val report = buildString {
            appendLine(
                (listOf(
                    "scenario", "window", "total_spikes", "population_rate_hz",
                    "unique_active_neurons", "active_fraction", "max_simultaneous_spikes_per_tick",
                ) + populationColumns).joinToString(","),
            )
            rows.forEach { row ->
                val populationValues = NetworkNeuronPopulation.entries.flatMap { population ->
                    listOf(
                        row.spikesByPopulation.getValue(population),
                        row.uniqueActiveByPopulation.getValue(population),
                    )
                }
                appendLine(
                    (listOf(
                        row.scenario,
                        row.window.toString(),
                        row.totalSpikes.toString(),
                        row.populationRateHz.toString(),
                        row.uniqueActiveNeurons.toString(),
                        row.activeFraction.toString(),
                        row.maxSimultaneousSpikesPerTick.toString(),
                    ) + populationValues.map { it.toString() }).joinToString(","),
                )
            }
        }
        val outputDirectory = Path.of("build", "reports", "experiments")
        Files.createDirectories(outputDirectory)
        val reportPath = outputDirectory.resolve(REPORT_FILE_NAME)
        Files.writeString(reportPath, report)
        println("SNN_EXPERIMENT_REPORT=" + reportPath.toAbsolutePath())
    }

    private companion object {
        const val RUNTIME_TOPOLOGY_SEED = 20261129L
        const val RUNTIME_SPONTANEOUS_EVENT_RATE_HZ = 2.0
        const val RUNTIME_SPONTANEOUS_PULSE_NANO_AMPS = 32.0
        const val RUNTIME_SENSORY_CURRENT_NANO_AMPS = 32.0
        const val NEURON_COUNT = Network200Factory.LARGE_NETWORK_NEURON_COUNT
        const val WINDOW_STEPS = 1_000
        const val WINDOW_COUNT = 3
        const val REPORT_FILE_NAME = "sphere500-runtime-activity-audit.csv"
    }
}
