package dev.snnsphere.neural

import kotlin.math.exp
import kotlin.test.Test
import kotlin.test.assertEquals

class StdpPairingModeSemanticsTest {
    @Test
    fun historicalAllToAllRemainsTheDefault() {
        assertEquals(StdpPairingMode.ALL_TO_ALL, StdpConfig().pairingMode)
    }

    @Test
    fun nearestNeighborDoesNotReuseAnAlreadyPairedPreSpike() {
        val network = network(StdpPairingMode.NEAREST_NEIGHBOR, delaySteps = 1)

        network.step(mapOf("pre" to 100.0))
        network.step()
        network.step(mapOf("post" to 100.0))
        val afterFirstPair = network.synapseState("projection").weightNanoAmps
        assertEquals(1.5 + 0.01 * exp(-1.0 / 20.0), afterFirstPair, 1e-12)

        network.step(mapOf("post" to 100.0))
        assertEquals(afterFirstPair, network.synapseState("projection").weightNanoAmps, 1e-12)
    }

    @Test
    fun nearestNeighborMeasuresPreTimingAtSynapticArrival() {
        val network = network(StdpPairingMode.NEAREST_NEIGHBOR, delaySteps = 3)

        network.step(mapOf("pre" to 100.0)) // Emitted at tick 1; arrives at tick 3.
        network.step(mapOf("post" to 100.0)) // Postsynaptic spike at tick 2.
        network.step()
        network.step() // Arrival at tick 3 is anti-causal relative to the post spike.

        val expected = 1.5 - 0.012 * exp(-2.0 / 20.0)
        assertEquals(expected, network.synapseState("projection").weightNanoAmps, 1e-12)
    }

    private fun network(pairingMode: StdpPairingMode, delaySteps: Int): SpikingNeuralNetwork {
        val parameters = NeuronParameters(
            restingPotentialMv = -70.0,
            resetPotentialMv = -70.0,
            thresholdPotentialMv = -69.0,
            membraneTimeConstantMs = 20.0,
            membraneResistanceMegaOhms = 10.0,
            refractoryPeriodMs = 0.0,
        )
        return SpikingNeuralNetwork(
            deltaTimeMs = 1.0,
            stdpConfig = StdpConfig(
                aPlusNanoAmps = 0.01,
                aMinusNanoAmps = 0.012,
                tauPlusMs = 20.0,
                tauMinusMs = 20.0,
                pairingMode = pairingMode,
            ),
        ).apply {
            addNeuron(LifNeuron("pre", parameters))
            addNeuron(LifNeuron("post", parameters))
            addSynapse(
                Synapse(
                    id = "projection",
                    sourceNeuronId = "pre",
                    targetNeuronId = "post",
                    type = SynapseType.EXCITATORY,
                    weightNanoAmps = 1.5,
                    delaySteps = delaySteps,
                ),
            )
        }
    }
}
