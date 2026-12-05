package dev.snnsphere.neural

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SynapticWindowAccumulatorTest {
    @Test
    fun aggregatesActualContributionsPerSynapseAndPolarity() {
        val accumulator = SynapticWindowAccumulator(3)
        accumulator.record(1, 0.2, SynapseType.EXCITATORY)
        accumulator.record(1, 0.6, SynapseType.EXCITATORY)
        accumulator.record(2, -0.3, SynapseType.INHIBITORY)

        val window = accumulator.drain(0.0, 1_000.0)
        assertEquals(2, window.synapses.size)
        val excitatory = window.synapses.single { it.synapseIndex == 1 }
        assertEquals(2L, excitatory.contributionCount)
        assertEquals(2L, excitatory.excitatoryCount)
        assertEquals(0L, excitatory.inhibitoryCount)
        assertEquals(0.4, excitatory.meanAbsoluteCurrentNanoAmps, 1e-12)
        assertEquals(0.2, excitatory.minimumAbsoluteCurrentNanoAmps, 1e-12)
        assertEquals(0.6, excitatory.maximumAbsoluteCurrentNanoAmps, 1e-12)

        val inhibitory = window.synapses.single { it.synapseIndex == 2 }
        assertEquals(1L, inhibitory.inhibitoryCount)
        assertEquals(0.3, inhibitory.meanAbsoluteCurrentNanoAmps, 1e-12)
    }

    @Test
    fun ignoresZeroAndNumericalTailWithoutChangingRecordedValues() {
        val accumulator = SynapticWindowAccumulator(1, minimumRecordedCurrentNanoAmps = 1e-12)
        accumulator.record(0, 0.0, SynapseType.EXCITATORY)
        accumulator.record(0, 1e-15, SynapseType.EXCITATORY)
        accumulator.record(0, -0.25, SynapseType.INHIBITORY)
        val window = accumulator.drain(0.0, 1_000.0)
        assertEquals(1, window.synapses.size)
        assertEquals(1L, window.synapses.single().contributionCount)
        assertEquals(1L, window.synapses.single().inhibitoryCount)
        assertEquals(0.25, window.synapses.single().maximumAbsoluteCurrentNanoAmps, 1e-12)
    }

    @Test
    fun drainResetsWindowAndRetainsNoStaleCounts() {
        val accumulator = SynapticWindowAccumulator(1)
        accumulator.record(0, 0.4, SynapseType.EXCITATORY)
        assertEquals(1, accumulator.drain(0.0, 1_000.0).synapses.size)
        assertTrue(accumulator.drain(1_000.0, 2_000.0).synapses.isEmpty())
        assertEquals(0, accumulator.activeSynapseCount)
    }
}
