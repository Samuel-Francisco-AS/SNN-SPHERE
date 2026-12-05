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
        assertEquals(0L, recording.observedSynapticCurrentEntries)
        assertEquals(0L, recording.observedSynapticWeightEvents)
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

    @Test
    fun playbackClockAdvancesOnlyItsOwnPositionAndClampsAtRecordingBounds() {
        val recording = NeuralTemporalRecording(
            samples = listOf(
                NeuralTemporalSample(0L, 0.0, emptyList()),
                NeuralTemporalSample(100L, 100.0, emptyList()),
            ),
            recordedThroughTimeMs = 150.0,
            isFrozen = true,
        )
        val clock = NeuralTemporalPlaybackClock(recording)

        clock.setSpeed(0.25)
        assertEquals(25.0, clock.advance(100.0))
        clock.setDirection(-1)
        assertEquals(0.0, clock.advance(100.0))
        clock.seek(60.0)
        clock.setSpeed(0.1)
        assertEquals(50.0, clock.advance(100.0))
        assertEquals(0L, recording.samples.first().tick)
    }

    @Test
    fun playbackClockSupportsVerySlowInspectionRates() {
        val recording = NeuralTemporalRecording(
            samples = listOf(NeuralTemporalSample(0L, 0.0, emptyList())),
            recordedThroughTimeMs = 1_000.0,
            isFrozen = true,
        )
        val clock = NeuralTemporalPlaybackClock(recording)

        clock.setSpeed(0.025)
        assertEquals(2.5, clock.advance(100.0))
        clock.setSpeed(0.05)
        assertEquals(7.5, clock.advance(100.0))
    }

    @Test
    fun playbackClockStepsAcrossRecordedSamplesWithoutInterpolation() {
        val recording = NeuralTemporalRecording(
            samples = listOf(
                NeuralTemporalSample(0L, 0.0, emptyList()),
                NeuralTemporalSample(20L, 20.0, emptyList()),
                NeuralTemporalSample(40L, 40.0, emptyList()),
            ),
            recordedThroughTimeMs = 50.0,
            isFrozen = true,
        )
        val clock = NeuralTemporalPlaybackClock(recording)

        assertEquals(20.0, clock.stepSample(1))
        assertEquals(40.0, clock.stepSample(1))
        assertEquals(40.0, clock.stepSample(1))
        assertEquals(20.0, clock.stepSample(-1))

        clock.seek(35.0)
        assertEquals(20.0, clock.stepSample(-1))
        assertEquals(40.0, clock.stepSample(1))
        assertEquals(0L, recording.samples.first().tick)
    }

    @Test
    fun playbackClockRejectsUnfrozenRecordingAndUnsupportedSpeed() {
        val unfrozen = NeuralTemporalRecording(
            samples = listOf(NeuralTemporalSample(1L, 1.0, emptyList())),
            isFrozen = false,
        )
        assertFailsWith<IllegalArgumentException> {
            NeuralTemporalPlaybackClock(unfrozen)
        }

        val frozen = unfrozen.copy(isFrozen = true)
        val clock = NeuralTemporalPlaybackClock(frozen)
        assertFailsWith<IllegalArgumentException> { clock.setSpeed(2.0) }
    }

    @Test
    fun synapticWeightsReconstructAtCursorWithoutChangingBaseline() {
        val recording = NeuralTemporalRecording(
            synapticWeightBaseline = NeuralSynapticWeightBaseline(
                topologyFingerprint = "topology-v1",
                simulationTimeMs = 0.0,
                tick = 0L,
                entries = listOf(
                    NeuralSynapticWeightBaselineEntry("s-1", 0.5, NeuralPolarity.EXCITATORY),
                    NeuralSynapticWeightBaselineEntry("s-2", 0.8, NeuralPolarity.INHIBITORY),
                ),
            ),
            synapticWeightEvents = listOf(
                NeuralSynapticWeightChangeEvent(
                    tick = 10L, simulationTimeMs = 10.0, synapseId = "s-1",
                    previousWeightNanoAmps = 0.5, newWeightNanoAmps = 0.7,
                    deltaNanoAmps = 0.2, mechanism = NeuralPlasticityMechanism.STDP,
                ),
                NeuralSynapticWeightChangeEvent(
                    tick = 20L, simulationTimeMs = 20.0, synapseId = "s-1",
                    previousWeightNanoAmps = 0.7, newWeightNanoAmps = 0.6,
                    deltaNanoAmps = -0.1, mechanism = NeuralPlasticityMechanism.REWARD_MODULATION,
                ),
            ),
        )

        assertEquals(mapOf("s-1" to 0.5, "s-2" to 0.8), recording.synapticWeightsAt(0.0))
        assertEquals(mapOf("s-1" to 0.7, "s-2" to 0.8), recording.synapticWeightsAt(15.0))
        assertEquals(mapOf("s-1" to 0.6, "s-2" to 0.8), recording.synapticWeightsAt(20.0))
        assertEquals(0.5, recording.synapticWeightBaseline?.entries?.first()?.weightNanoAmps)
        assertEquals(
            NeuralPlasticityMechanism.STDP,
            recording.latestSynapticWeightEventsAt(15.0)["s-1"]?.mechanism,
        )
    }


    @Test
    fun droppedWeightEventsDoNotPresentUnverifiableBaselineOnlyWeights() {
        val recording = NeuralTemporalRecording(
            synapticWeightBaseline = NeuralSynapticWeightBaseline(
                topologyFingerprint = "topology-v1",
                simulationTimeMs = 0.0,
                tick = 0L,
                entries = listOf(
                    NeuralSynapticWeightBaselineEntry("changed", 0.5, NeuralPolarity.EXCITATORY),
                    NeuralSynapticWeightBaselineEntry("unknown", 0.8, NeuralPolarity.INHIBITORY),
                ),
            ),
            synapticWeightEvents = listOf(
                NeuralSynapticWeightChangeEvent(
                    tick = 10L, simulationTimeMs = 10.0, synapseId = "changed",
                    previousWeightNanoAmps = 0.5, newWeightNanoAmps = 0.6,
                    deltaNanoAmps = 0.1, mechanism = NeuralPlasticityMechanism.STDP,
                ),
            ),
            droppedSynapticWeightEvents = 1L,
        )

        assertEquals(emptyMap(), recording.synapticWeightsAt(20.0))
    }


    @Test
    fun synapticWeightReconstructionOmitsDiscontinuousRetainedHistory() {
        val recording = NeuralTemporalRecording(
            synapticWeightBaseline = NeuralSynapticWeightBaseline(
                topologyFingerprint = "topology-v1",
                simulationTimeMs = 0.0,
                tick = 0L,
                entries = listOf(
                    NeuralSynapticWeightBaselineEntry("s-1", 0.5, NeuralPolarity.EXCITATORY),
                    NeuralSynapticWeightBaselineEntry("s-2", 0.8, NeuralPolarity.INHIBITORY),
                ),
            ),
            synapticWeightEvents = listOf(
                NeuralSynapticWeightChangeEvent(
                    tick = 20L, simulationTimeMs = 20.0, synapseId = "s-1",
                    previousWeightNanoAmps = 0.7, newWeightNanoAmps = 0.6,
                    deltaNanoAmps = -0.1, mechanism = NeuralPlasticityMechanism.STDP,
                ),
            ),
        )

        assertEquals(mapOf("s-2" to 0.8), recording.synapticWeightsAt(30.0))
    }


    @Test
    fun synapticCurrentEventsMustRemainChronological() {
        val first = NeuralTemporalSynapticCurrentEvent(
            tick = 10L,
            simulationTimeMs = 10.0,
            synapseId = "s-1",
            sourceNeuronId = "n-1",
            targetNeuronId = "n-2",
            polarity = NeuralPolarity.EXCITATORY,
            appliedCurrentNanoAmps = 0.4,
            weightNanoAmps = 0.5,
            delaySteps = 1,
        )
        val second = first.copy(tick = 9L, simulationTimeMs = 9.0)

        assertFailsWith<IllegalArgumentException> {
            NeuralTemporalRecording(
                synapticCurrentEvents = listOf(first, second),
            )
        }
    }

    @Test
    fun synapticCurrentEventRequiresPolarityConsistentWithAppliedCurrent() {
        assertFailsWith<IllegalArgumentException> {
            NeuralTemporalSynapticCurrentEvent(
                tick = 1L,
                simulationTimeMs = 1.0,
                synapseId = "s-1",
                sourceNeuronId = "n-1",
                targetNeuronId = "n-2",
                polarity = NeuralPolarity.INHIBITORY,
                appliedCurrentNanoAmps = 0.4,
                weightNanoAmps = 0.5,
                delaySteps = 1,
            )
        }
    }

}
