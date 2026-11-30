package dev.snnsphere.neural

import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Final diagnostic battery before implementation work: tests whether recurrent
 * activity can remain measurable without collapsing into population-wide saturation.
 *
 * All scenarios are written to one CSV so the maintainer only needs to share one file.
 * This is a deterministic engineering experiment, not biological validation.
 */
class FinalRecurrentDynamicsExperimentTest {
    private data class Variant(
        val id: String,
        val excitatoryFraction: Double = 0.8,
        val excitatoryConnectionProbability: Double = 0.08,
        val inhibitoryConnectionProbability: Double = 0.08,
        val excitatoryWeightNanoAmps: Double = 1.5,
        val inhibitoryWeightNanoAmps: Double = 1.5,
        val decayTimeConstantMs: Double = 5.0,
        val delaySteps: Int = 1,
    )

    private data class WindowRow(
        val seed: Long,
        val variant: Variant,
        val protocol: String,
        val spontaneousDriveHz: Double,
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
        val pulseTargetSpikes: Int,
    )

    @Test
    fun comparesStabilizationParametersAcrossSeedsAndWritesOneConsolidatedCsv() {
        val variants = listOf(
            Variant("baseline"),
            Variant("lower_excitatory_fraction", excitatoryFraction = 0.7),
            Variant(
                "lower_excitatory_connectivity",
                excitatoryConnectionProbability = 0.06,
                inhibitoryConnectionProbability = 0.08,
            ),
            Variant(
                "higher_inhibitory_connectivity",
                excitatoryConnectionProbability = 0.08,
                inhibitoryConnectionProbability = 0.12,
            ),
            Variant(
                "lower_excitatory_weight",
                excitatoryWeightNanoAmps = 1.0,
                inhibitoryWeightNanoAmps = 1.5,
            ),
            Variant(
                "higher_inhibitory_weight",
                excitatoryWeightNanoAmps = 1.5,
                inhibitoryWeightNanoAmps = 2.0,
            ),
            Variant("faster_synaptic_decay", decayTimeConstantMs = 3.0),
            Variant("longer_synaptic_delay", delaySteps = 3),
            Variant(
                "combined_damping",
                excitatoryFraction = 0.7,
                excitatoryConnectionProbability = 0.06,
                inhibitoryConnectionProbability = 0.12,
                excitatoryWeightNanoAmps = 1.0,
                inhibitoryWeightNanoAmps = 2.0,
                decayTimeConstantMs = 3.0,
                delaySteps = 2,
            ),
        )
        val seeds = listOf(91_106L, 91_107L)
        val rows = buildList {
            seeds.forEach { seed ->
                variants.forEach { variant ->
                    addAll(runScenario(seed, variant, "drive_0_5hz", 0.5, 1_000, 3))
                    addAll(runScenario(seed, variant, "drive_1_25hz", 1.25, 1_000, 3))
                    addAll(runScenario(seed, variant, "pulse_zero_drive", 0.0, 250, 12, applyPulse = true))
                }
            }
        }

        assertTrue(rows.isNotEmpty(), "The final experiment must produce observations.")
        assertTrue(
            rows.all {
                it.populationRateHz.isFinite() &&
                    it.excitatoryRateHz.isFinite() &&
                    it.inhibitoryRateHz.isFinite() &&
                    it.activeNeuronFraction in 0.0..1.0 &&
                    it.nearCeilingNeuronFraction in 0.0..1.0 &&
                    it.maximumNeuronRateHz.isFinite()
            },
            "All measured rates and fractions must be finite and bounded.",
        )

        val expectedRows = seeds.size * variants.size * (3 + 3 + 12)
        assertTrue(rows.size == expectedRows, "Expected $expectedRows CSV data rows, got ${rows.size}.")
        val reportPath = writeConsolidatedReport(rows)
        println("SNN_FINAL_DYNAMICS_EXPERIMENT_REPORT=" + reportPath.toAbsolutePath())
        println("SNN_FINAL_DYNAMICS_EXPERIMENT_ROWS=" + rows.size)

        seeds.forEach { seed ->
            variants.forEach { variant ->
                listOf("drive_0_5hz", "drive_1_25hz", "pulse_zero_drive").forEach { protocol ->
                    val selected = rows.filter {
                        it.seed == seed && it.variant.id == variant.id && it.protocol == protocol
                    }
                    println(
                        "SNN_FINAL_DYNAMICS_SUMMARY seed=$seed variant=${variant.id} protocol=$protocol" +
                            " mean_rate_hz=${selected.map { it.populationRateHz }.average()}" +
                            " peak_near_ceiling=${selected.maxOf { it.nearCeilingNeuronFraction }}" +
                            " mean_active_fraction=${selected.map { it.activeNeuronFraction }.average()}",
                    )
                }
            }
        }
    }

    private fun runScenario(
        seed: Long,
        variant: Variant,
        protocol: String,
        spontaneousDriveHz: Double,
        windowSteps: Int,
        windowCount: Int,
        applyPulse: Boolean = false,
    ): List<WindowRow> {
        val reference = Network200Factory.create(
            seed = seed,
            neuronCount = NEURON_COUNT,
            excitatoryFraction = variant.excitatoryFraction,
            connectionProbability = BASE_CONNECTION_PROBABILITY,
            excitatoryConnectionProbability = variant.excitatoryConnectionProbability,
            inhibitoryConnectionProbability = variant.inhibitoryConnectionProbability,
            synapseWeightNanoAmps = BASE_SYNAPSE_WEIGHT_NANO_AMPS,
            excitatorySynapseWeightNanoAmps = variant.excitatoryWeightNanoAmps,
            inhibitorySynapseWeightNanoAmps = variant.inhibitoryWeightNanoAmps,
            synapseDelaySteps = variant.delaySteps,
            synapseDecayTimeConstantMs = variant.decayTimeConstantMs,
            spontaneousEventRateHz = spontaneousDriveHz,
            spontaneousPulseCurrentNanoAmps = SPONTANEOUS_PULSE_CURRENT_NANO_AMPS,
        )
        val neuronIds = (0 until NEURON_COUNT).map(::neuronId)
        val indexById = neuronIds.withIndex().associate { it.value to it.index }
        val excitatoryIds = reference.neuronPolarities
            .filterValues { it == NeuronPolarity.EXCITATORY }.keys
        val inhibitoryIds = reference.neuronPolarities
            .filterValues { it == NeuronPolarity.INHIBITORY }.keys
        val excitatoryLookup = BooleanArray(NEURON_COUNT)
        excitatoryIds.forEach { excitatoryLookup[indexById.getValue(it)] = true }
        val pulseTargets = if (applyPulse) {
            excitatoryIds.sorted().take((excitatoryIds.size * PULSE_EXCITATORY_FRACTION).toInt())
        } else {
            emptyList()
        }
        if (pulseTargets.isNotEmpty()) {
            reference.network.scheduleStimulus(
                ExternalStimulus(
                    id = "final-battery-pulse",
                    targetNeuronIds = pulseTargets.toSet(),
                    currentNanoAmps = PULSE_CURRENT_NANO_AMPS,
                    startTick = 0L,
                    durationSteps = 1,
                ),
            )
        }

        val firstStepSpikes = reference.network.advanceStep()
        val pulseTargetSpikes = if (applyPulse) {
            firstStepSpikes.count { it.neuronId in pulseTargets }
        } else {
            0
        }
        if (applyPulse) {
            assertTrue(
                pulseTargetSpikes == pulseTargets.size,
                "The one-step pulse must activate every selected target (seed=$seed, variant=${variant.id}).",
            )
        }
        val spikesPerNeuron = IntArray(NEURON_COUNT)
        val ceilingHz = 1_000.0 /
            (reference.network.deltaTimeMs + NeuronParameters().refractoryPeriodMs)
        val nearCeilingThresholdHz = ceilingHz * NEAR_CEILING_FRACTION
        val rows = ArrayList<WindowRow>(windowCount)

        repeat(windowCount) { windowIndex ->
            spikesPerNeuron.fill(0)
            var totalSpikes = 0
            var excitatorySpikes = 0
            var inhibitorySpikes = 0

            fun accumulate(spikes: List<SpikeEvent>) {
                spikes.forEach { spike ->
                    val index = indexById.getValue(spike.neuronId)
                    spikesPerNeuron[index]++
                    totalSpikes++
                    if (excitatoryLookup[index]) excitatorySpikes++ else inhibitorySpikes++
                }
            }

            if (windowIndex == 0) accumulate(firstStepSpikes)
            repeat(windowSteps - if (windowIndex == 0) 1 else 0) {
                accumulate(reference.network.advanceStep())
            }

            val durationSeconds = windowSteps * reference.network.deltaTimeMs / 1_000.0
            val rates = spikesPerNeuron.map { it / durationSeconds }
            val activeCount = spikesPerNeuron.count { it > 0 }
            val nearCeilingCount = rates.count { it >= nearCeilingThresholdHz }
            rows += WindowRow(
                seed = seed,
                variant = variant,
                protocol = protocol,
                spontaneousDriveHz = spontaneousDriveHz,
                window = windowIndex + 1,
                tickStart = windowIndex * windowSteps,
                tickEnd = (windowIndex + 1) * windowSteps,
                totalSpikes = totalSpikes,
                excitatorySpikes = excitatorySpikes,
                inhibitorySpikes = inhibitorySpikes,
                populationRateHz = totalSpikes / (NEURON_COUNT * durationSeconds),
                excitatoryRateHz = excitatorySpikes / (excitatoryIds.size * durationSeconds),
                inhibitoryRateHz = inhibitorySpikes / (inhibitoryIds.size * durationSeconds),
                activeNeuronFraction = activeCount.toDouble() / NEURON_COUNT,
                nearCeilingNeuronFraction = nearCeilingCount.toDouble() / NEURON_COUNT,
                maximumNeuronRateHz = rates.maxOrNull() ?: 0.0,
                pulseTargetCount = pulseTargets.size,
                pulseTargetSpikes = if (windowIndex == 0) pulseTargetSpikes else 0,
            )
        }
        return rows
    }

    private fun writeConsolidatedReport(rows: List<WindowRow>): Path {
        val report = buildString {
            appendLine(
                "seed,variant,protocol,excitatory_fraction,excitatory_connection_probability," +
                    "inhibitory_connection_probability,excitatory_weight_nA,inhibitory_weight_nA," +
                    "synaptic_decay_tau_ms,synaptic_delay_steps,spontaneous_drive_hz,window," +
                    "tick_start,tick_end,total_spikes,excitatory_spikes,inhibitory_spikes," +
                    "population_rate_hz,excitatory_rate_hz,inhibitory_rate_hz,active_neuron_fraction," +
                    "near_ceiling_neuron_fraction,maximum_neuron_rate_hz,pulse_target_count,pulse_target_spikes",
            )
            rows.forEach { row ->
                val v = row.variant
                appendLine(
                    listOf(
                        row.seed, v.id, row.protocol, v.excitatoryFraction,
                        v.excitatoryConnectionProbability, v.inhibitoryConnectionProbability,
                        v.excitatoryWeightNanoAmps, v.inhibitoryWeightNanoAmps,
                        v.decayTimeConstantMs, v.delaySteps, row.spontaneousDriveHz,
                        row.window, row.tickStart, row.tickEnd, row.totalSpikes,
                        row.excitatorySpikes, row.inhibitorySpikes, row.populationRateHz,
                        row.excitatoryRateHz, row.inhibitoryRateHz, row.activeNeuronFraction,
                        row.nearCeilingNeuronFraction, row.maximumNeuronRateHz,
                        row.pulseTargetCount, row.pulseTargetSpikes,
                    ).joinToString(","),
                )
            }
        }
        val directory = Path.of("build", "reports", "experiments")
        Files.createDirectories(directory)
        return directory.resolve(REPORT_FILE_NAME).also { Files.writeString(it, report) }
    }

    private fun neuronId(index: Int): String = "neuron-" + index.toString().padStart(3, '0')

    private companion object {
        const val NEURON_COUNT = Network200Factory.LARGE_NETWORK_NEURON_COUNT
        const val BASE_CONNECTION_PROBABILITY = 0.08
        const val BASE_SYNAPSE_WEIGHT_NANO_AMPS = 1.5
        const val SPONTANEOUS_PULSE_CURRENT_NANO_AMPS = 32.0
        const val PULSE_CURRENT_NANO_AMPS = 32.0
        const val PULSE_EXCITATORY_FRACTION = 0.25
        const val NEAR_CEILING_FRACTION = 0.90
        const val REPORT_FILE_NAME = "final-recurrent-dynamics.csv"
    }
}
