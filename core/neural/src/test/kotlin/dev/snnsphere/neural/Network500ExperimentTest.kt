package dev.snnsphere.neural

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Configuration and bounded-execution gate for the 500-neuron reference scale.
 * This test is not a device benchmark; sustained runtime and memory must be measured
 * on the target Android hardware separately.
 */
class Network500ExperimentTest {
    @Test
    fun fiveHundredNeuronNetworkBuildsAndRunsWithPlasticityEnabled() {
        val network = Network200Factory.create(
            seed = 50_017L,
            neuronCount = Network200Factory.LARGE_NETWORK_NEURON_COUNT,
            connectionProbability = 0.08,
            synapseWeightNanoAmps = INITIAL_WEIGHT_NANO_AMPS,
            spontaneousEventRateHz = 2.0,
            spontaneousPulseCurrentNanoAmps = 32.0,
            stdpConfig = StdpConfig(maximumWeightNanoAmps = MAX_WEIGHT_NANO_AMPS),
            homeostasisConfig = HomeostasisConfig(
                targetFiringRateHz = 5.0,
                rateTimeConstantMs = 1_000.0,
                learningRatePerSecond = 1.0,
                updateIntervalSteps = 100,
                minimumWeightNanoAmps = MIN_WEIGHT_NANO_AMPS,
                maximumWeightNanoAmps = MAX_WEIGHT_NANO_AMPS,
            ),
        )

        assertEquals(500, network.neuronCount)
        assertEquals(400, network.neuronPolarities.values.count { it == NeuronPolarity.EXCITATORY })
        assertEquals(100, network.neuronPolarities.values.count { it == NeuronPolarity.INHIBITORY })
        assertEquals(network.synapseCount, network.synapseIds.size)
        assertTrue(network.synapseIds.toSet().size == network.synapseCount)
        assertTrue(
            network.synapseCount in MIN_EXPECTED_SYNAPSES..MAX_EXPECTED_SYNAPSES,
            "Unexpected connection count for 8% directed connectivity: ${network.synapseCount}",
        )

        var totalSpikes = 0
        repeat(SIMULATION_STEPS) {
            totalSpikes += network.network.advanceStep().size
        }

        assertEquals(SIMULATION_STEPS.toLong(), network.network.tick)
        assertTrue(totalSpikes > 0, "The 500-neuron network did not produce any spikes.")
        assertTrue(network.synapseIds.all { synapseId ->
            val weight = network.network.synapseState(synapseId).weightNanoAmps
            weight.isFinite() && weight in MIN_WEIGHT_NANO_AMPS..MAX_WEIGHT_NANO_AMPS
        })
    }

    private companion object {
        const val SIMULATION_STEPS = 300
        const val INITIAL_WEIGHT_NANO_AMPS = 1.5
        const val MIN_WEIGHT_NANO_AMPS = 0.25
        const val MAX_WEIGHT_NANO_AMPS = 4.0
        const val MIN_EXPECTED_SYNAPSES = 19_500
        const val MAX_EXPECTED_SYNAPSES = 20_420
    }
}
