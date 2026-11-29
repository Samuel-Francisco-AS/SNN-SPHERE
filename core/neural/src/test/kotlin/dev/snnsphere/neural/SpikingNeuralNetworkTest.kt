package dev.snnsphere.neural

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class SpikingNeuralNetworkTest {
    @Test
    fun excitatorySpikePropagatesToTargetAfterOneStepDelay() {
        val network = SpikingNeuralNetwork(deltaTimeMs = 5.0)
        network.addNeuron(LifNeuron("source"), baselineCurrentNanoAmps = 10.0)
        network.addNeuron(LifNeuron("target"))
        network.addSynapse(
            Synapse(
                id = "exc-1",
                sourceNeuronId = "source",
                targetNeuronId = "target",
                type = SynapseType.EXCITATORY,
                weightNanoAmps = 10.0,
                delaySteps = 1,
                decayTimeConstantMs = 5.0,
            ),
        )

        val sourceStep = network.step()
        assertEquals(listOf("source"), sourceStep.spikesThisStep.map { it.neuronId })

        val targetStep = network.step()
        assertTrue(targetStep.spikesThisStep.any { it.neuronId == "target" })
    }

    @Test
    fun inhibitoryInputHyperpolarizesTarget() {
        val network = SpikingNeuralNetwork(deltaTimeMs = 5.0)
        network.addNeuron(LifNeuron("source"), baselineCurrentNanoAmps = 10.0)
        network.addNeuron(LifNeuron("target"))
        network.addSynapse(
            Synapse(
                id = "inh-1",
                sourceNeuronId = "source",
                targetNeuronId = "target",
                type = SynapseType.INHIBITORY,
                weightNanoAmps = 10.0,
                delaySteps = 1,
                decayTimeConstantMs = 5.0,
            ),
        )

        network.step()
        val afterDelivery = network.step()
        val targetPotential = afterDelivery.neurons
            .single { it.neuronId == "target" }
            .membranePotentialMv

        assertTrue(targetPotential < -70.0)
        assertTrue(afterDelivery.spikesThisStep.none { it.neuronId == "target" })
    }

    @Test
    fun delayedSynapseDoesNotArriveBeforeConfiguredTick() {
        val network = SpikingNeuralNetwork(deltaTimeMs = 5.0)
        network.addNeuron(LifNeuron("source"), baselineCurrentNanoAmps = 10.0)
        network.addNeuron(LifNeuron("target"))
        network.addSynapse(
            Synapse(
                id = "exc-delayed",
                sourceNeuronId = "source",
                targetNeuronId = "target",
                type = SynapseType.EXCITATORY,
                weightNanoAmps = 10.0,
                delaySteps = 2,
                decayTimeConstantMs = 5.0,
            ),
        )

        network.step()
        val beforeArrival = network.step()
        assertEquals(-70.0, beforeArrival.neurons.single { it.neuronId == "target" }.membranePotentialMv)

        val atArrival = network.step()
        assertTrue(atArrival.spikesThisStep.any { it.neuronId == "target" })
    }

    @Test
    fun resetClearsTimeAndPendingSynapticActivity() {
        val network = SpikingNeuralNetwork(deltaTimeMs = 5.0)
        network.addNeuron(LifNeuron("source"), baselineCurrentNanoAmps = 10.0)
        network.addNeuron(LifNeuron("target"))
        network.addSynapse(
            Synapse(
                id = "exc-reset",
                sourceNeuronId = "source",
                targetNeuronId = "target",
                type = SynapseType.EXCITATORY,
                weightNanoAmps = 10.0,
                delaySteps = 3,
            ),
        )

        network.step()
        network.reset()

        assertEquals(0L, network.tick)
        assertEquals(0, network.snapshot().firingNeuronCount)
        assertEquals(-70.0, network.snapshot().neurons.single { it.neuronId == "target" }.membranePotentialMv)
        val next = network.step()
        assertTrue(next.spikesThisStep.any { it.neuronId == "source" })
        assertTrue(next.spikesThisStep.none { it.neuronId == "target" })
    }

    @Test
    fun duplicateNeuronIdsAreRejected() {
        val network = SpikingNeuralNetwork()
        network.addNeuron(LifNeuron("same"))
        assertFailsWith<IllegalArgumentException> {
            network.addNeuron(LifNeuron("same"))
        }
    }

    @Test
    fun synapseWithUnknownEndpointIsRejected() {
        val network = SpikingNeuralNetwork()
        network.addNeuron(LifNeuron("source"))
        assertFailsWith<IllegalArgumentException> {
            network.addSynapse(
                Synapse("bad", "source", "missing", SynapseType.EXCITATORY, 1.0),
            )
        }
    }
}
