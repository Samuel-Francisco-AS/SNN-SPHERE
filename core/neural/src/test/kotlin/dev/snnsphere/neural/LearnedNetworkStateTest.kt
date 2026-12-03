package dev.snnsphere.neural

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class LearnedNetworkStateTest {
    private fun network(
        initialWeight: Double = 1.0,
        synapseId: String = "connection",
        delaySteps: Int = 1,
        maximumWeight: Double = 10.0,
    ) = SpikingNeuralNetwork(
        deltaTimeMs = 1.0,
        stdpConfig = StdpConfig(maximumWeightNanoAmps = maximumWeight),
    ).apply {
        addNeuron(LifNeuron("source"))
        addNeuron(LifNeuron("target"))
        addSynapse(
            Synapse(
                id = synapseId,
                sourceNeuronId = "source",
                targetNeuronId = "target",
                type = SynapseType.EXCITATORY,
                weightNanoAmps = initialWeight,
                delaySteps = delaySteps,
            ),
        )
    }

    @Test
    fun learnedWeightsRoundTripAcrossEquivalentNetworkInstances() {
        val source = network()
        source.updateSynapticWeight("connection", 4.25)
        val state = source.exportLearnedState()

        val restored = network(initialWeight = 2.0)
        restored.restoreLearnedState(state)

        assertEquals(4.25, restored.synapseState("connection").weightNanoAmps)
        assertEquals(state, restored.exportLearnedState())
    }

    @Test
    fun topologyMismatchIsRejectedWithoutPartialMutation() {
        val state = network().apply {
            updateSynapticWeight("connection", 4.0)
        }.exportLearnedState()
        val target = network(initialWeight = 2.0, delaySteps = 2)

        assertFailsWith<IllegalArgumentException> {
            target.restoreLearnedState(state)
        }
        assertEquals(2.0, target.synapseState("connection").weightNanoAmps)
    }

    @Test
    fun corruptedPayloadAndUnsupportedVersionAreRejectedWithoutMutation() {
        val state = network().apply {
            updateSynapticWeight("connection", 4.0)
        }.exportLearnedState()
        val target = network(initialWeight = 2.0)

        val corrupted = state.copy(
            synapseWeights = listOf(LearnedSynapseWeight("connection", 5.0)),
        )
        assertFailsWith<IllegalArgumentException> { target.restoreLearnedState(corrupted) }
        assertEquals(2.0, target.synapseState("connection").weightNanoAmps)

        val unsupported = state.copy(formatVersion = state.formatVersion + 1)
        assertFailsWith<IllegalArgumentException> { target.restoreLearnedState(unsupported) }
        assertEquals(2.0, target.synapseState("connection").weightNanoAmps)
    }

    @Test
    fun incompatibleWeightBoundsAreRejectedWithoutPartialMutation() {
        val state = network(maximumWeight = 10.0).apply {
            updateSynapticWeight("connection", 8.0)
        }.exportLearnedState()
        val target = network(initialWeight = 2.0, maximumWeight = 5.0)

        assertFailsWith<IllegalArgumentException> { target.restoreLearnedState(state) }
        assertEquals(2.0, target.synapseState("connection").weightNanoAmps)
    }

    @Test
    fun resetDoesNotEraseExportableLearnedWeights() {
        val network = network()
        network.updateSynapticWeight("connection", 3.5)
        network.reset()

        val restored = network(initialWeight = 1.0)
        restored.restoreLearnedState(network.exportLearnedState())

        assertEquals(3.5, restored.synapseState("connection").weightNanoAmps)
    }
}
