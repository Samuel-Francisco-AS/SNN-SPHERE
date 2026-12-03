package dev.snnsphere.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class NeuralStructureSnapshotTest {
    @Test
    fun snapshotCopiesInputCollectionsAndPreservesDirectedAnatomy() {
        val neurons = mutableListOf(
            NeuralNeuronDescriptor("n1", "SENSORY", NeuralPolarity.EXCITATORY),
            NeuralNeuronDescriptor("n2", "ASSOCIATIVE_LEFT", NeuralPolarity.INHIBITORY),
        )
        val synapses = mutableListOf(
            NeuralSynapseDescriptor(
                id = "s1",
                sourceNeuronId = "n1",
                targetNeuronId = "n2",
                polarity = NeuralPolarity.EXCITATORY,
                initialWeightNanoAmps = 1.25,
                delaySteps = 2,
            ),
        )

        val snapshot = NeuralStructureSnapshot.create(
            topologyProfileId = "topology-v3",
            populationLayoutId = "layout-v2",
            neurons = neurons,
            synapses = synapses,
        )
        neurons.clear()
        synapses.clear()

        assertEquals(2, snapshot.neuronCount)
        assertEquals(1, snapshot.synapseCount)
        assertEquals("n1", snapshot.synapses.single().sourceNeuronId)
        assertEquals("n2", snapshot.synapses.single().targetNeuronId)
        assertEquals("topology-v3", snapshot.topologyProfileId)
    }

    @Test
    fun snapshotRejectsSynapsesWithUnknownEndpoints() {
        assertFailsWith<IllegalArgumentException> {
            NeuralStructureSnapshot.create(
                topologyProfileId = null,
                populationLayoutId = null,
                neurons = listOf(
                    NeuralNeuronDescriptor("known", null, NeuralPolarity.EXCITATORY),
                ),
                synapses = listOf(
                    NeuralSynapseDescriptor(
                        id = "invalid",
                        sourceNeuronId = "known",
                        targetNeuronId = "missing",
                        polarity = NeuralPolarity.EXCITATORY,
                        initialWeightNanoAmps = 1.0,
                        delaySteps = 1,
                    ),
                ),
            )
        }
    }

    @Test
    fun snapshotRejectsDuplicateNeuronAndSynapseIdentities() {
        val neuron = NeuralNeuronDescriptor("n1", "SENSORY", NeuralPolarity.EXCITATORY)
        assertFailsWith<IllegalArgumentException> {
            NeuralStructureSnapshot.create(null, null, listOf(neuron, neuron), emptyList())
        }

        assertFailsWith<IllegalArgumentException> {
            NeuralStructureSnapshot.create(
                null,
                null,
                listOf(
                    neuron,
                    NeuralNeuronDescriptor("n2", "ASSOCIATIVE", NeuralPolarity.INHIBITORY),
                ),
                listOf(
                    NeuralSynapseDescriptor("s", "n1", "n2", NeuralPolarity.EXCITATORY, 1.0, 1),
                    NeuralSynapseDescriptor("s", "n2", "n1", NeuralPolarity.INHIBITORY, 1.0, 1),
                ),
            )
        }
    }
}
