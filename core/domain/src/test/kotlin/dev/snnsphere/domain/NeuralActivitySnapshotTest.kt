package dev.snnsphere.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class NeuralActivitySnapshotTest {
    @Test
    fun snapshotDistinguishesSpikeEventsFromUniqueSpikingNeurons() {
        val activity = NeuralActivitySnapshot(
            tick = 120L,
            simulationTimeMs = 12.0,
            status = SessionStatus.RUNNING,
            neurons = listOf(
                NeuralNeuronActivity("n1", -54.0, 0.0, 3),
                NeuralNeuronActivity("n2", -68.0, 1.5, 0),
            ),
            spikeEventsInWindow = 3,
            uniqueSpikingNeuronCount = 1,
            spikesPerSecond = 25.0,
        )

        assertEquals(2, activity.neuronCount)
        assertEquals(3, activity.spikeEventsInWindow)
        assertEquals(1, activity.uniqueSpikingNeuronCount)
        assertTrue(activity.neurons.first().emittedSpikeInWindow)
        assertFalse(activity.neurons.last().emittedSpikeInWindow)
        assertTrue(activity.neurons.last().isRefractory)
    }

    @Test
    fun snapshotRejectsInconsistentSpikeAggregates() {
        assertFailsWith<IllegalArgumentException> {
            NeuralActivitySnapshot(
                tick = 1L,
                simulationTimeMs = 1.0,
                status = SessionStatus.RUNNING,
                neurons = listOf(NeuralNeuronActivity("n1", -70.0, 0.0, 2)),
                spikeEventsInWindow = 1,
                uniqueSpikingNeuronCount = 1,
                spikesPerSecond = 1.0,
            )
        }
    }

    @Test
    fun snapshotRejectsDuplicateNeuronIdsAndNonFiniteValues() {
        assertFailsWith<IllegalArgumentException> {
            NeuralActivitySnapshot(
                tick = 1L,
                simulationTimeMs = 1.0,
                status = SessionStatus.IDLE,
                neurons = listOf(
                    NeuralNeuronActivity("n1", -70.0, 0.0, 0),
                    NeuralNeuronActivity("n1", -69.0, 0.0, 0),
                ),
                spikeEventsInWindow = 0,
                uniqueSpikingNeuronCount = 0,
                spikesPerSecond = 0.0,
            )
        }
        assertFailsWith<IllegalArgumentException> {
            NeuralNeuronActivity("n1", Double.NaN, 0.0, 0)
        }
    }

    @Test
    fun emptySnapshotRepresentsIdleWithoutInventingNeuralActivity() {
        assertEquals(SessionStatus.IDLE, NeuralActivitySnapshot.EMPTY.status)
        assertEquals(0, NeuralActivitySnapshot.EMPTY.neuronCount)
        assertEquals(0, NeuralActivitySnapshot.EMPTY.spikeEventsInWindow)
    }
}
