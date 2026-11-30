package dev.snnsphere.neural

import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Deterministic diagnostic experiment separating spontaneous drive from recurrent
 * propagation. Emits a machine-readable CSV under build/reports/experiments.
 *
 * This is an engineering experiment, not a biological validation or device benchmark.
 */
class SpontaneousRecurrentActivityExperimentTest {
    private data class Scenario(
        val id: String,
        val spontaneousEventRateHz: Double,
        val connectionProbability: Double,
        val description: String,
    )

    private data class WindowMetrics(
        val scenario: String,
        val window: Int,
        val tickStart: Int,
        val tickEnd: Int,
        val totalSpikes: Int,
        val excitatorySpikes: Int,
        val inhibitorySpikes: Int,
        val populationRateHz: Double,
        val excitatoryRateHz: Double,
        val inhibitoryRateHz: Double,
        val activeNeuronFraction: Double,
        val nearCeilingNeuronFraction: Double,
        val maximumNeuronRateHz: Double,
    )

    @Test
    fun comparesSpontaneousDriveAndRecurrentPropagationAndWritesCsvReport() {
        val scenarios = listOf(
            Scenario("recurrent_drive_2hz", 2.0, CONNECTION_PROBABILITY,
                "Recurrent topology with current 2 Hz spontaneous drive"),
            Scenario("recurrent_drive_0_5hz", 0.5, CONNECTION_PROBABILITY,
                "Same recurrent topology with reduced spontaneous drive"),
            Scenario("recurrent_drive_off", 0.0, CONNECTION_PROBABILITY,
                "Same recurrent topology with spontaneous drive disabled"),
            Scenario("disconnected_drive_2hz", 2.0, 0.0,
                "No recurrent synapses; spontaneous drive retained as external-drive control"),
        )

        val allWindows = scenarios.flatMap(::runScenario)
        assertTrue(allWindows.isNotEmpty(), "The experiment must produce observation windows.")
        assertTrue(
            allWindows.all {
                it.populationRateHz.isFinite() &&
                    it.excitatoryRateHz.isFinite() &&
                    it.inhibitoryRateHz.isFinite() &&
                    it.activeNeuronFraction in 0.0..1.0 &&
                    it.nearCeilingNeuronFraction in 0.0..1.0 &&
                    it.maximumNeuronRateHz.isFinite()
            },
            "All measured rates and fractions must remain finite and bounded.",
        )

        val report = buildString {
            appendLine(
                "scenario,window,tick_start,tick_end,total_spikes,excitatory_spikes," +
                    "inhibitory_spikes,population_rate_hz,excitatory_rate_hz," +
                    "inhibitory_rate_hz,active_neuron_fraction,near_ceiling_neuron_fraction," +
                    "maximum_neuron_rate_hz",
            )
            allWindows.forEach { row ->
                appendLine(
                    listOf(
                        row.scenario, row.window, row.tickStart, row.tickEnd, row.totalSpikes,
                        row.excitatorySpikes, row.inhibitorySpikes, row.populationRateHz,
                        row.excitatoryRateHz, row.inhibitoryRateHz, row.activeNeuronFraction,
                        row.nearCeilingNeuronFraction, row.maximumNeuronRateHz,
                    ).joinToString(","),
                )
            }
        }

        val outputDirectory = Path.of("build", "reports", "experiments")
        Files.createDirectories(outputDirectory)
        val reportPath = outputDirectory.resolve(REPORT_FILE_NAME)
        Files.writeString(reportPath, report)
        println("SNN_EXPERIMENT_REPORT=" + reportPath.toAbsolutePath())

        scenarios.forEach { scenario ->
            val rows = allWindows.filter { it.scenario == scenario.id }
            println(
                "SNN_EXPERIMENT_SUMMARY scenario=" + scenario.id +
                    " mean_population_rate_hz=" + rows.map { it.populationRateHz }.average() +
                    " peak_near_ceiling_fraction=" + rows.maxOf { it.nearCeilingNeuronFraction } +
                    " description=" + scenario.description,
            )
        }
    }

    private fun runScenario(scenario: Scenario): List<WindowMetrics> {
        val network = Network200Factory.create(
            seed = TOPOLOGY_SEED,
            neuronCount = NEURON_COUNT,
            connectionProbability = scenario.connectionProbability,
            synapseWeightNanoAmps = INITIAL_WEIGHT_NANO_AMPS,
            spontaneousEventRateHz = scenario.spontaneousEventRateHz,
            spontaneousPulseCurrentNanoAmps = SPONTANEOUS_PULSE_CURRENT_NANO_AMPS,
        )
        val neuronIds = (0 until NEURON_COUNT).map(::neuronId)
        val neuronIndexById = neuronIds.withIndex().associate { it.value to it.index }
        val excitatoryIndices = network.neuronPolarities
            .filterValues { it == NeuronPolarity.EXCITATORY }
            .keys.map { neuronIndexById.getValue(it) }
        val inhibitoryIndices = network.neuronPolarities
            .filterValues { it == NeuronPolarity.INHIBITORY }
            .keys.map { neuronIndexById.getValue(it) }

        val totalWindows = SIMULATION_STEPS / WINDOW_STEPS
        val result = ArrayList<WindowMetrics>(totalWindows)
        val spikesPerNeuron = IntArray(NEURON_COUNT)
        val excitatoryLookup = BooleanArray(NEURON_COUNT)
        excitatoryIndices.forEach { excitatoryLookup[it] = true }

        repeat(totalWindows) { windowIndex ->
            spikesPerNeuron.fill(0)
            var totalSpikes = 0
            var excitatorySpikes = 0
            var inhibitorySpikes = 0

            repeat(WINDOW_STEPS) {
                network.network.advanceStep().forEach { spike ->
                    val index = neuronIndexById.getValue(spike.neuronId)
                    spikesPerNeuron[index]++
                    totalSpikes++
                    if (excitatoryLookup[index]) excitatorySpikes++ else inhibitorySpikes++
                }
            }

            val windowSeconds = WINDOW_STEPS * network.network.deltaTimeMs / 1_000.0
            val ceilingHz = 1_000.0 /
                (network.network.deltaTimeMs + NeuronParameters().refractoryPeriodMs)
            val nearCeilingThresholdHz = ceilingHz * NEAR_CEILING_FRACTION
            val ratesHz = spikesPerNeuron.map { it / windowSeconds }
            val activeCount = spikesPerNeuron.count { it > 0 }
            val nearCeilingCount = ratesHz.count { it >= nearCeilingThresholdHz }

            result += WindowMetrics(
                scenario = scenario.id,
                window = windowIndex + 1,
                tickStart = windowIndex * WINDOW_STEPS,
                tickEnd = (windowIndex + 1) * WINDOW_STEPS,
                totalSpikes = totalSpikes,
                excitatorySpikes = excitatorySpikes,
                inhibitorySpikes = inhibitorySpikes,
                populationRateHz = totalSpikes / (NEURON_COUNT * windowSeconds),
                excitatoryRateHz = excitatorySpikes / (excitatoryIndices.size * windowSeconds),
                inhibitoryRateHz = inhibitorySpikes / (inhibitoryIndices.size * windowSeconds),
                activeNeuronFraction = activeCount.toDouble() / NEURON_COUNT,
                nearCeilingNeuronFraction = nearCeilingCount.toDouble() / NEURON_COUNT,
                maximumNeuronRateHz = ratesHz.maxOrNull() ?: 0.0,
            )
        }
        return result
    }

    private fun neuronId(index: Int): String = "neuron-" + index.toString().padStart(3, '0')

    private companion object {
        const val TOPOLOGY_SEED = 91_104L
        const val NEURON_COUNT = Network200Factory.LARGE_NETWORK_NEURON_COUNT
        const val CONNECTION_PROBABILITY = 0.08
        const val INITIAL_WEIGHT_NANO_AMPS = 1.5
        const val SPONTANEOUS_PULSE_CURRENT_NANO_AMPS = 32.0
        const val SIMULATION_STEPS = 4_000
        const val WINDOW_STEPS = 1_000
        const val NEAR_CEILING_FRACTION = 0.90
        const val REPORT_FILE_NAME = "spontaneous-recurrent-activity.csv"
    }
}
