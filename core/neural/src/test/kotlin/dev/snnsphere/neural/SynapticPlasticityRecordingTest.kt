package dev.snnsphere.neural

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertFailsWith

class SynapticPlasticityRecordingTest {
    private fun synapse(id: String = "s1") = Synapse(
        id = id,
        sourceNeuronId = "pre",
        targetNeuronId = "post",
        type = SynapseType.EXCITATORY,
        weightNanoAmps = 1.0,
    )

    @Test
    fun boundedBufferPreservesOrderAndCountsDroppedEvents() {
        val buffer = SynapticPlasticityEventBuffer(2)
        buffer.onWeightChanged(1, 1.0, 0, 1.0, 1.2, PlasticityMechanism.STDP.ordinal)
        buffer.onWeightChanged(2, 2.0, 0, 1.2, 1.1, PlasticityMechanism.HOMEOSTASIS.ordinal)
        buffer.onWeightChanged(3, 3.0, 0, 1.1, 1.4, PlasticityMechanism.REWARD_MODULATION.ordinal)

        val events = buffer.snapshot(listOf(synapse()))
        assertEquals(3L, buffer.observedEvents())
        assertEquals(2L, buffer.retainedEvents())
        assertEquals(1L, buffer.droppedEvents())
        assertEquals(listOf(2L, 3L), events.map { it.tick })
        assertEquals(-0.1, events.first().deltaNanoAmps, 1e-12)
        assertEquals(PlasticityMechanism.REWARD_MODULATION, events.last().mechanism)
    }

    @Test
    fun reconstructionAppliesOnlyEventsAtOrBeforeCursor() {
        val baseline = SynapticWeightBaseline(
            topologyFingerprint = "topology",
            simulationTimeMs = 0.0,
            tick = 0,
            entries = listOf(SynapticWeightBaselineEntry("s1", 1.0, SynapseType.EXCITATORY)),
        )
        val events = listOf(
            SynapticWeightChangeEvent(1, 10.0, "s1", 1.0, 1.5, 0.5, PlasticityMechanism.STDP),
            SynapticWeightChangeEvent(2, 20.0, "s1", 1.5, 1.25, -0.25, PlasticityMechanism.REWARD_MODULATION),
        )
        assertEquals(1.0, reconstructSynapticWeight(baseline, events, "s1", 9.0))
        assertEquals(1.5, reconstructSynapticWeight(baseline, events, "s1", 15.0))
        assertEquals(1.25, reconstructSynapticWeight(baseline, events, "s1", 20.0))
        assertNull(reconstructSynapticWeight(baseline, events, "unknown", 20.0))
    }

    @Test
    fun reconstructionRejectsDiscontinuousHistory() {
        val baseline = SynapticWeightBaseline(
            "topology", 0.0, 0L,
            listOf(SynapticWeightBaselineEntry("s1", 1.0, SynapseType.EXCITATORY)),
        )
        val event = SynapticWeightChangeEvent(
            1, 1.0, "s1", 1.1, 1.2, 0.1, PlasticityMechanism.STDP,
        )
        assertFailsWith<IllegalArgumentException> {
            reconstructSynapticWeight(baseline, listOf(event), "s1", 2.0)
        }
    }
}
