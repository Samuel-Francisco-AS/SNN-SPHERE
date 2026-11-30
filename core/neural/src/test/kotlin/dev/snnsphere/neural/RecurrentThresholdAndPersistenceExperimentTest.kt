package dev.snnsphere.neural

import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Maps the spontaneous-drive transition and tests whether a brief external pulse
 * can initiate activity that persists through recurrent propagation.
 *
 * This is a deterministic engineering experiment, not biological validation
 * or an Android performance benchmark.
 */
class RecurrentThresholdAndPersistenceExperimentTest {
    private data class WindowMetrics(
        val experiment: String,
        val scenario: String,
        val spontaneousDriveHz: Double,
        val connectionProbability: Double,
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
        val pulseTargetCount: Int,
        val pulseInitialSpikes: Int,
    )

    private data class RunResult(
        val windows: List<WindowMetrics>,
        val pulseTargetCount: Int,
        val pulseInitialSpikes: Int,
    )

    @Test
    fun mapsDriveTransitionWithPairedRecurrentAndDisconnectedControls() {
        val driveLevelsHz = listOf(0.5, 0.75, 1.0, 1.25, 1.5, 1.75, 2.0)
        val results = buildList {
            driveLevelsHz.forEach { driveHz ->
                add(
                    runScenario(
                        experiment = "drive_sweep",
                        scenario = "recurrent_${driveLabel(driveHz)}hz",
                        spontaneousDriveHz = driveHz,
                        connectionProbability = RECURRENT_CONNECTION_PROBABILITY,
                        windowSteps = DRIVE_WINDOW_STEPS,
                        windowCount = DRIVE_WINDOW_COUNT,
                    ),
                )
                add(
                    runScenario(
                        experiment = "drive_sweep",
                        scenario = "disconnected_${driveLabel(driveHz)}hz",
                        spontaneousDriveHz = driveHz,
                        connectionProbability = 0.0,
                        windowSteps = DRIVE_WINDOW_STEPS,
                        windowCount = DRIVE_WINDOW_COUNT,
                    ),
                )
            }
        }

        val allWindows = results.flatMap { it.windows }
        assertExperimentMetricsAreValid(allWindows)
        assertEquals(driveLevelsHz.size * 2 * DRIVE_WINDOW_COUNT, allWindows.size)

        val reportPath = writeReport(allWindows, DRIVE_REPORT_FILE_NAME)
        println("SNN_THRESHOLD_EXPERIMENT_REPORT=" + reportPath.toAbsolutePath())
        results.forEach { result ->
            val rows = result.windows
            println(
                "SNN_THRESHOLD_SUMMARY scenario=${rows.first().scenario}" +
                    " drive_hz=${rows.first().spontaneousDriveHz}" +
                    " mean_population_rate_hz=${rows.map { it.populationRateHz }.average()}" +
                    " mean_near_ceiling_fraction=${rows.map { it.nearCeilingNeuronFraction }.average()}",
            )
        }
    }

    @Test
    fun measuresActivityAfterBriefPulseWithSpontaneousDriveDisabled() {
        val recurrent = runScenario(
            experiment = "pulse_persistence",
            scenario = "recurrent_after_brief_pulse",
            spontaneousDriveHz = 0.0,
            connectionProbability = RECURRENT_CONNECTION_PROBABILITY,
            windowSteps = PULSE_WINDOW_STEPS,
            windowCount = PULSE_WINDOW_COUNT,
            pulseExcitatoryFraction = PULSE_EXCITATORY_FRACTION,
        )
        val disconnected = runScenario(
            experiment = "pulse_persistence",
            scenario = "disconnected_after_brief_pulse",
            spontaneousDriveHz = 0.0,
            connectionProbability = 0.0,
            windowSteps = PULSE_WINDOW_STEPS,
            windowCount = PULSE_WINDOW_COUNT,
            pulseExcitatoryFraction = PULSE_EXCITATORY_FRACTION,
        )

        val allWindows = recurrent.windows + disconnected.windows
        assertExperimentMetricsAreValid(allWindows)
        assertEquals(EXPECTED_PULSE_TARGET_COUNT, recurrent.pulseTargetCount)
        assertEquals(EXPECTED_PULSE_TARGET_COUNT, disconnected.pulseTargetCount)
        assertEquals(
            EXPECTED_PULSE_TARGET_COUNT,
            recurrent.pulseInitialSpikes,
            "The brief pulse must activate every selected excitatory target.",
        )
        assertEquals(
            EXPECTED_PULSE_TARGET_COUNT,
            disconnected.pulseInitialSpikes,
            "The disconnected control must receive the same initial perturbation.",
        )

        assertEquals(
            EXPECTED_PULSE_TARGET_COUNT,
            disconnected.windows.first().totalSpikes,
            "The disconnected control must show only the initial pulse spikes in its first window.",
        )
        val disconnectedPostPulse = disconnected.windows.drop(1)
        assertTrue(
            disconnectedPostPulse.all { it.totalSpikes == 0 },
            "Without recurrent synapses or spontaneous drive, activity must end after the one-step pulse.",
        )

        val reportPath = writeReport(allWindows, PULSE_REPORT_FILE_NAME)
        println("SNN_PERSISTENCE_EXPERIMENT_REPORT=" + reportPath.toAbsolutePath())
        listOf(recurrent, disconnected).forEach { result ->
            val rows = result.windows
            println(
                "SNN_PERSISTENCE_SUMMARY scenario=${rows.first().scenario}" +
                    " pulse_targets=${result.pulseTargetCount}" +
                    " initial_pulse_spikes=${result.pulseInitialSpikes}" +
                    " post_pulse_spikes=${rows.drop(1).sumOf { it.totalSpikes }}" +
                    " peak_population_rate_hz=${rows.maxOf { it.populationRateHz }}",
            )
        }
    }

    private fun runScenario(
        experiment: String,
        scenario: String,
        spontaneousDriveHz: Double,
        connectionProbability: Double,
        windowSteps: Int,
        windowCount: Int,
        pulseExcitatoryFraction: Double = 0.0,
    ): RunResult {
        val reference = Network200Factory.create(
            seed = TOPOLOGY_SEED,
            neuronCount = NEURON_COUNT,
            connectionProbability = connectionProbability,
            synapseWeightNanoAmps = INITIAL_WEIGHT_NANO_AMPS,
            spontaneousEventRateHz = spontaneousDriveHz,
            spontaneousPulseCurrentNanoAmps = SPONTANEOUS_PULSE_CURRENT_NANO_AMPS,
        )
        val neuronIds = (0 until NEURON_COUNT).map(::neuronId)
        val neuronIndexById = neuronIds.withIndex().associate { it.value to it.index }
        val excitatoryIds = reference.neuronPolarities
            .filterValues { it == NeuronPolarity.EXCITATORY }
            .keys
        val inhibitoryIds = reference.neuronPolarities
            .filterValues { it == NeuronPolarity.INHIBITORY }
            .keys
        val excitatoryIndices = excitatoryIds.map { neuronIndexById.getValue(it) }
        val inhibitoryIndices = inhibitoryIds.map { neuronIndexById.getValue(it) }
        val excitatoryLookup = BooleanArray(NEURON_COUNT)
        excitatoryIndices.forEach { excitatoryLookup[it] = true }

        val pulseTargets = if (pulseExcitatoryFraction > 0.0) {
            excitatoryIds.sorted().take((excitatoryIds.size * pulseExcitatoryFraction).toInt())
        } else {
            emptyList()
        }
        if (pulseTargets.isNotEmpty()) {
            reference.network.scheduleStimulus(
                ExternalStimulus(
                    id = "initial-perturbation",
                    targetNeuronIds = pulseTargets.toSet(),
                    currentNanoAmps = PULSE_CURRENT_NANO_AMPS,
                    startTick = 0L,
                    durationSteps = PULSE_DURATION_STEPS,
                ),
            )
        }

        val firstStepSpikes = reference.network.advanceStep()
        val pulseInitialSpikes = if (pulseTargets.isNotEmpty()) firstStepSpikes.size else 0
        val spikesPerNeuron = IntArray(NEURON_COUNT)
        val windows = ArrayList<WindowMetrics>(windowCount)
        val ceilingHz = 1_000.0 /
            (reference.network.deltaTimeMs + NeuronParameters().refractoryPeriodMs)
        val nearCeilingThresholdHz = ceilingHz * NEAR_CEILING_FRACTION

        repeat(windowCount) { windowIndex ->
            spikesPerNeuron.fill(0)
            var totalSpikes = 0
            var excitatorySpikes = 0
            var inhibitorySpikes = 0

            fun accumulate(spikes: List<SpikeEvent>) {
                spikes.forEach { spike ->
                    val index = neuronIndexById.getValue(spike.neuronId)
                    spikesPerNeuron[index]++
                    totalSpikes++
                    if (excitatoryLookup[index]) excitatorySpikes++ else inhibitorySpikes++
                }
            }

            if (windowIndex == 0) accumulate(firstStepSpikes)
            repeat(windowSteps - if (windowIndex == 0) 1 else 0) {
                accumulate(reference.network.advanceStep())
            }

            val windowSeconds = windowSteps * reference.network.deltaTimeMs / 1_000.0
            val ratesHz = spikesPerNeuron.map { it / windowSeconds }
            val activeCount = spikesPerNeuron.count { it > 0 }
            val nearCeilingCount = ratesHz.count { it >= nearCeilingThresholdHz }

            windows += WindowMetrics(
                experiment = experiment,
                scenario = scenario,
                spontaneousDriveHz = spontaneousDriveHz,
                connectionProbability = connectionProbability,
                window = windowIndex + 1,
                tickStart = windowIndex * windowSteps,
                tickEnd = (windowIndex + 1) * windowSteps,
                totalSpikes = totalSpikes,
                excitatorySpikes = excitatorySpikes,
                inhibitorySpikes = inhibitorySpikes,
                populationRateHz = totalSpikes / (NEURON_COUNT * windowSeconds),
                excitatoryRateHz = excitatorySpikes / (excitatoryIndices.size * windowSeconds),
                inhibitoryRateHz = inhibitorySpikes / (inhibitoryIndices.size * windowSeconds),
                activeNeuronFraction = activeCount.toDouble() / NEURON_COUNT,
                nearCeilingNeuronFraction = nearCeilingCount.toDouble() / NEURON_COUNT,
                maximumNeuronRateHz = ratesHz.maxOrNull() ?: 0.0,
                pulseTargetCount = pulseTargets.size,
                pulseInitialSpikes = if (windowIndex == 0) pulseInitialSpikes else 0,
            )
        }

        return RunResult(
            windows = windows,
            pulseTargetCount = pulseTargets.size,
            pulseInitialSpikes = pulseInitialSpikes,
        )
    }

    private fun assertExperimentMetricsAreValid(rows: List<WindowMetrics>) {
        assertTrue(rows.isNotEmpty(), "The experiment must produce observation windows.")
        assertTrue(
            rows.all {
                it.populationRateHz.isFinite() &&
                    it.excitatoryRateHz.isFinite() &&
                    it.inhibitoryRateHz.isFinite() &&
                    it.activeNeuronFraction in 0.0..1.0 &&
                    it.nearCeilingNeuronFraction in 0.0..1.0 &&
                    it.maximumNeuronRateHz.isFinite()
            },
            "All measured rates and fractions must remain finite and bounded.",
        )
    }

    private fun writeReport(rows: List<WindowMetrics>, fileName: String): Path {
        val report = buildString {
            appendLine(
                "experiment,scenario,spontaneous_drive_hz,connection_probability,window," +
                    "tick_start,tick_end,total_spikes,excitatory_spikes,inhibitory_spikes," +
                    "population_rate_hz,excitatory_rate_hz,inhibitory_rate_hz," +
                    "active_neuron_fraction,near_ceiling_neuron_fraction,maximum_neuron_rate_hz," +
                    "pulse_target_count,pulse_initial_spikes",
            )
            rows.forEach { row ->
                appendLine(
                    listOf(
                        row.experiment, row.scenario, row.spontaneousDriveHz,
                        row.connectionProbability, row.window, row.tickStart, row.tickEnd,
                        row.totalSpikes, row.excitatorySpikes, row.inhibitorySpikes,
                        row.populationRateHz, row.excitatoryRateHz, row.inhibitoryRateHz,
                        row.activeNeuronFraction, row.nearCeilingNeuronFraction,
                        row.maximumNeuronRateHz, row.pulseTargetCount, row.pulseInitialSpikes,
                    ).joinToString(","),
                )
            }
        }
        val outputDirectory = Path.of("build", "reports", "experiments")
        Files.createDirectories(outputDirectory)
        return outputDirectory.resolve(fileName).also { Files.writeString(it, report) }
    }

    private fun driveLabel(rateHz: Double): String =
        rateHz.toString().replace('.', '_')

    private fun neuronId(index: Int): String = "neuron-" + index.toString().padStart(3, '0')

    private companion object {
        const val TOPOLOGY_SEED = 91_105L
        const val NEURON_COUNT = Network200Factory.LARGE_NETWORK_NEURON_COUNT
        const val RECURRENT_CONNECTION_PROBABILITY = 0.08
        const val INITIAL_SYNAPSE_WEIGHT_NANO_AMPS = 1.5
        const val INITIAL_WEIGHT_NANO_AMPS = INITIAL_SYNAPSE_WEIGHT_NANO_AMPS
        const val SPONTANEOUS_PULSE_CURRENT_NANO_AMPS = 32.0
        const val PULSE_CURRENT_NANO_AMPS = 32.0
        const val PULSE_DURATION_STEPS = 1
        const val PULSE_EXCITATORY_FRACTION = 0.25
        const val EXPECTED_PULSE_TARGET_COUNT = 100
        const val DRIVE_WINDOW_STEPS = 1_000
        const val DRIVE_WINDOW_COUNT = 3
        const val PULSE_WINDOW_STEPS = 250
        const val PULSE_WINDOW_COUNT = 12
        const val NEAR_CEILING_FRACTION = 0.90
        const val DRIVE_REPORT_FILE_NAME = "recurrent-drive-threshold-sweep.csv"
        const val PULSE_REPORT_FILE_NAME = "recurrent-pulse-persistence.csv"
    }
}
