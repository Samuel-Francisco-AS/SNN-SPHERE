package dev.snnsphere.neural

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class SynapseTest {
    @Test
    fun excitatoryWeightIsPositive() {
        val synapse = Synapse("s1", "a", "b", SynapseType.EXCITATORY, 3.5)
        assertEquals(3.5, synapse.signedWeightNanoAmps)
    }

    @Test
    fun inhibitoryWeightIsNegative() {
        val synapse = Synapse("s2", "a", "b", SynapseType.INHIBITORY, 3.5)
        assertEquals(-3.5, synapse.signedWeightNanoAmps)
    }

    @Test
    fun negativeMagnitudeIsRejected() {
        assertFailsWith<IllegalArgumentException> {
            Synapse("s3", "a", "b", SynapseType.INHIBITORY, -1.0)
        }
    }

    @Test
    fun zeroDelayIsRejected() {
        assertFailsWith<IllegalArgumentException> {
            Synapse("s4", "a", "b", SynapseType.EXCITATORY, 1.0, delaySteps = 0)
        }
    }
}
