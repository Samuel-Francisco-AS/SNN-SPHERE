package dev.snnsphere.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class NeuralTemporalRecordingTest {
    @Test
    fun emptyRecordingHasNoTimelineBounds() {
        val recording = NeuralTemporalRecording.EMPTY

        assertEquals(null, recording.startTimeMs)
        assertEquals(null, recording.endTimeMs)
        assertEquals(0.0, recording.durationMs)
        assertEquals(true, recording.isFrozen)
    }

    @Test
    fun recordingPreservesOriginalSampleAndSpikeTimes() {
        val firstSpike = NeuralTemporalSpikeEvent("n-1", 20.0, 20L)
        val secondSpike = NeuralTemporalSpikeEvent("n-2", 40.0, 40L)
        val recording = NeuralTemporalRecording(
            samples = listOf(
                NeuralTemporalSample(
                    tick = 20L,
                    simulationTimeMs = 20.0,
                    neurons = listOf(NeuralNeuronState("n-1", -61.0, 0.0)),
                    spikesThisStep = listOf(firstSpike),
                ),
                NeuralTemporalSample(
                    tick = 40L,
                    simulationTimeMs = 40.0,
                    neurons = listOf(NeuralNeuronState("n-1", -58.0, 0.0)),
                    spikesThisStep = listOf(secondSpike),
                ),
            ),
            spikeEvents = listOf(firstSpike, secondSpike),
            recordedThroughTimeMs = 50.0,
            isFrozen = true,
        )

        assertEquals(20.0, recording.startTimeMs)
        assertEquals(50.0, recording.endTimeMs)
        assertEquals(30.0, recording.durationMs)
        assertEquals(listOf(20L, 40L), recording.samples.map { it.tick })
        assertEquals(listOf(20.0, 40.0), recording.spikeEvents.map { it.simulationTimeMs })
    }

    @Test
    fun samplesMustRemainChronological() {
        assertFailsWith<IllegalArgumentException> {
            NeuralTemporalRecording(
                samples = listOf(
                    NeuralTemporalSample(40L, 40.0, emptyList()),
                    NeuralTemporalSample(20L, 20.0, emptyList()),
                ),
            )
        }
    }

    @Test
    fun spikeEventsMustRemainChronological() {
        assertFailsWith<IllegalArgumentException> {
            NeuralTemporalRecording(
                spikeEvents = listOf(
                    NeuralTemporalSpikeEvent("n-1", 40.0, 40L),
                    NeuralTemporalSpikeEvent("n-2", 20.0, 20L),
                ),
            )
        }
    }
}
