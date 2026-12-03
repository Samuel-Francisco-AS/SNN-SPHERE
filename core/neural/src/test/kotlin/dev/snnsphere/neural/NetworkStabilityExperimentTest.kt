package dev.snnsphere.neural

import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Deterministic, test-only stress screen for the interaction between STDP and
 * firing-rate homeostasis. This is not a biological validation or a benchmark.
 */
class NetworkStabilityExperimentTest {
    private data class ActivityMetrics(
        val meanPopulationRateHz: Double,
        val maximumNeuronRateHz: Double,
        val activeNeuronCount: Int,
        val windowPopulationRatesHz: List<Double>,
        val minimumWeightNanoAmps: Double,
        val maximumWeightNanoAmps: Double,
        val meanWeightNanoAmps: Double,
    )

    @Test
    fun plasticityRemainsFiniteAndBoundedAcrossBackgroundActivityLevels() {
        val eventRatesHz = listOf(0.5, 2.0, 8.0)
        val neuronCount = Network200Factory.DEFAULT_NEURON_COUNT
        val steps = 3_000

        eventRatesHz.forEachIndexed { scenarioIndex, eventRateHz ->
            val seed = 7_301L + scenarioIndex
            val baseline = runScenario(
                seed = seed,
                eventRateHz = eventRateHz,
                steps = steps,
                neuronCount = neuronCount,
                plasticityEnabled = false,
            )
            val adaptive = runScenario(
                seed = seed,
                eventRateHz = eventRateHz,
                steps = steps,
                neuronCount = neuronCount,
                plasticityEnabled = true,
            )

            assertTrue(
                baseline.meanPopulationRateHz.isFinite() &&
                    adaptive.meanPopulationRateHz.isFinite(),
                "Population firing rate must remain finite at $eventRateHz Hz input.",
            )
            assertTrue(
                adaptive.windowPopulationRatesHz.all { it.isFinite() && it > 0.0 },
                "Every observation window must retain measurable population activity: $adaptive",
            )
            assertTrue(
                kotlin.math.abs(baseline.meanWeightNanoAmps - INITIAL_WEIGHT_NANO_AMPS) <= WEIGHT_EPSILON,
                "The baseline condition must preserve its initial weights: $baseline",
            )
            assertTrue(
                adaptive.activeNeuronCount > 0,
                "The adaptive network became completely silent at $eventRateHz Hz input.",
            )
            assertTrue(
                adaptive.maximumNeuronRateHz <= 500.0,
                "A neuron exceeded the 2 ms refractory-period ceiling: $adaptive",
            )
            assertTrue(
                adaptive.minimumWeightNanoAmps >= MIN_WEIGHT_NANO_AMPS - WEIGHT_EPSILON &&
                    adaptive.maximumWeightNanoAmps <= MAX_WEIGHT_NANO_AMPS + WEIGHT_EPSILON,
                "Plasticity escaped its configured weight bounds: $adaptive",
            )
            assertTrue(
                adaptive.meanWeightNanoAmps.isFinite(),
                "Mean synaptic weight must remain finite: $adaptive",
            )
            assertTrue(
                kotlin.math.abs(adaptive.meanWeightNanoAmps - baseline.meanWeightNanoAmps) > WEIGHT_EPSILON,
                "The adaptive condition did not change any population-level weight statistic: $adaptive",
            )
            assertTrue(adaptive.windowPopulationRatesHz.size == steps / WINDOW_STEPS)
        }
    }

    private fun runScenario(
        seed: Long,
        eventRateHz: Double,
        steps: Int,
        neuronCount: Int,
        plasticityEnabled: Boolean,
    ): ActivityMetrics {
        val network = Network200Factory.create(
            seed = seed,
            neuronCount = neuronCount,
            connectionProbability = 0.08,
            synapseWeightNanoAmps = 1.5,
            spontaneousEventRateHz = eventRateHz,
            spontaneousPulseCurrentNanoAmps = 32.0,
            stdpConfig = if (plasticityEnabled) {
                StdpConfig(maximumWeightNanoAmps = MAX_WEIGHT_NANO_AMPS)
            } else {
                null
            },
            homeostasisConfig = if (plasticityEnabled) {
                HomeostasisConfig(
                    targetFiringRateHz = 5.0,
                    rateTimeConstantMs = 1_000.0,
                    learningRatePerSecond = 1.0,
                    updateIntervalSteps = 100,
                    minimumWeightNanoAmps = MIN_WEIGHT_NANO_AMPS,
                    maximumWeightNanoAmps = MAX_WEIGHT_NANO_AMPS,
                )
            } else {
                null
            },
        )

        val neuronIndexById = (0 until neuronCount).associate { index ->
            neuronId(index) to index
        }
        val spikesPerNeuron = IntArray(neuronCount)
        val spikesPerWindow = IntArray(steps / WINDOW_STEPS)

        repeat(steps) { stepIndex ->
            network.network.advanceStep().forEach { spike ->
                spikesPerNeuron[neuronIndexById.getValue(spike.neuronId)]++
                spikesPerWindow[stepIndex / WINDOW_STEPS]++
            }
        }

        val weights = network.synapseIds.map { network.network.synapseState(it).weightNanoAmps }
        val totalSpikes = spikesPerNeuron.sum()
        val durationSeconds = steps / 1_000.0

        return ActivityMetrics(
            meanPopulationRateHz = totalSpikes / (neuronCount * durationSeconds),
            maximumNeuronRateHz = (spikesPerNeuron.maxOrNull() ?: 0) / durationSeconds,
            activeNeuronCount = spikesPerNeuron.count { it > 0 },
            windowPopulationRatesHz = spikesPerWindow.map { it / (neuronCount * (WINDOW_STEPS / 1_000.0)) },
            minimumWeightNanoAmps = weights.minOrNull() ?: 0.0,
            maximumWeightNanoAmps = weights.maxOrNull() ?: 0.0,
            meanWeightNanoAmps = weights.average(),
        )
    }

    private fun neuronId(index: Int): String = "neuron-" + index.toString().padStart(3, '0')

    private companion object {
        const val WINDOW_STEPS = 1_000
        const val INITIAL_WEIGHT_NANO_AMPS = 1.5
        const val MIN_WEIGHT_NANO_AMPS = 0.25
        const val MAX_WEIGHT_NANO_AMPS = 4.0
        const val WEIGHT_EPSILON = 1e-9
    }
}
