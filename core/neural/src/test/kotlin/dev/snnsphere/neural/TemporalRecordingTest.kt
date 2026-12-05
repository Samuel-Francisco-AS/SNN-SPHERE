package dev.snnsphere.neural

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TemporalRecordingTest {
    private fun snapshot(tick: Long, timeMs: Double) = NetworkSnapshot(
        tick = tick,
        simulationTimeMs = timeMs,
        neurons = listOf(NeuronSnapshot("n1", -65.0 + tick, 0.0, false)),
        spikesThisStep = emptyList(),
    )

    @Test
    fun rollingWindowRetainsOnlyRecentSamplesAndEvents() {
        val buffer = TemporalRecordingBuffer(windowDurationMs = 10.0, stateSampleIntervalMs = 1.0)
        buffer.resumeCapture()
        buffer.record(snapshot(1, 0.0), listOf(SpikeEvent("n1", 0.0, 1)))
        buffer.record(snapshot(2, 5.0), listOf(SpikeEvent("n1", 5.0, 2)))
        buffer.record(snapshot(3, 11.0), listOf(SpikeEvent("n1", 11.0, 3)))

        val recording = buffer.snapshot()
        assertEquals(listOf(2L, 3L), recording.samples.map { it.tick })
        assertEquals(listOf(2L, 3L), recording.spikeEvents.map { it.tick })
        assertEquals(6.0, recording.durationMs)
        assertFalse(recording.isFrozen)
    }

    @Test
    fun sampleAndEventCapacityLossIsExplicit() {
        val buffer = TemporalRecordingBuffer(
            windowDurationMs = 100.0,
            stateSampleIntervalMs = 1.0,
            maxStateSamples = 2,
            maxSpikeEvents = 2,
        )
        buffer.resumeCapture()
        for (tick in 1L..3L) {
            buffer.record(
                snapshot(tick, tick.toDouble()),
                listOf(SpikeEvent("n1", tick.toDouble(), tick)),
            )
        }

        val recording = buffer.snapshot()
        assertEquals(listOf(2L, 3L), recording.samples.map { it.tick })
        assertEquals(listOf(2L, 3L), recording.spikeEvents.map { it.tick })
        assertEquals(1L, recording.droppedStateSamples)
        assertEquals(1L, recording.droppedSpikeEvents)
    }

    @Test
    fun currentCaptureSeparatesObservedRetainedCapacityDroppedAndExpiredEntries() {
        val buffer = TemporalRecordingBuffer(
            windowDurationMs = 2.0,
            stateSampleIntervalMs = 1.0,
            maxSynapticCurrentEvents = 2,
        )
        fun event(tick: Long, time: Double) = SynapticCurrentEvent(
            tick = tick,
            simulationTimeMs = time,
            synapseId = "edge",
            sourceNeuronId = "source",
            targetNeuronId = "target",
            polarity = SynapseType.EXCITATORY,
            appliedCurrentNanoAmps = 0.5,
            weightNanoAmps = 1.0,
            delaySteps = 1,
        )

        buffer.resumeCapture()
        buffer.onCurrentApplied(event(1, 1.0))
        buffer.onCurrentApplied(event(2, 2.0))
        buffer.onCurrentApplied(event(3, 3.0))

        val afterCapacityEviction = buffer.snapshot()
        assertEquals(3L, afterCapacityEviction.observedSynapticCurrentEntries)
        assertEquals(2L, afterCapacityEviction.retainedSynapticCurrentEntries)
        assertEquals(1L, afterCapacityEviction.capacityDroppedSynapticCurrentEntries)
        assertEquals(0L, afterCapacityEviction.expiredSynapticCurrentEntries)

        buffer.record(snapshot(4, 5.0), emptyList())
        val afterHorizonExpiry = buffer.snapshot()
        assertEquals(3L, afterHorizonExpiry.observedSynapticCurrentEntries)
        assertEquals(1L, afterHorizonExpiry.retainedSynapticCurrentEntries)
        assertEquals(1L, afterHorizonExpiry.capacityDroppedSynapticCurrentEntries)
        assertEquals(1L, afterHorizonExpiry.expiredSynapticCurrentEntries)
        assertEquals(1L, afterHorizonExpiry.droppedSynapticCurrentEvents)
    }

    @Test
    fun sampledCurrentCountersDescribeValidCompactBatches() {
        val synapse = Synapse(
            id = "edge",
            sourceNeuronId = "source",
            targetNeuronId = "target",
            type = SynapseType.EXCITATORY,
            weightNanoAmps = 1.0,
            delaySteps = 1,
        )
        val buffer = TemporalRecordingBuffer()
        buffer.configureSynapses(listOf(synapse))
        buffer.resumeCapture()
        buffer.recordSynapticCurrentSample(
            SynapticCurrentSample(
                tick = 20L,
                simulationTimeMs = 20.0,
                synapseIndices = intArrayOf(0),
                appliedCurrentNanoAmps = doubleArrayOf(0.5),
                weightNanoAmps = doubleArrayOf(1.0),
            ),
        )

        val recording = buffer.snapshot()
        assertEquals(1L, recording.observedSynapticCurrentBatches)
        assertEquals(1L, recording.observedSynapticCurrentEntries)
        assertEquals(1L, recording.retainedSynapticCurrentEntries)
        assertEquals(0L, recording.capacityDroppedSynapticCurrentEntries)
        assertEquals(0L, recording.expiredSynapticCurrentEntries)
    }

    @Test
    fun frozenBufferIgnoresFurtherSamplesUntilCaptureResumes() {
        val buffer = TemporalRecordingBuffer(stateSampleIntervalMs = 1.0)
        buffer.resumeCapture()
        buffer.record(snapshot(1, 1.0), emptyList())
        buffer.freezeCapture()
        buffer.record(snapshot(2, 2.0), emptyList())

        assertEquals(listOf(1L), buffer.snapshot().samples.map { it.tick })
        assertTrue(buffer.snapshot().isFrozen)

        buffer.resumeCapture()
        buffer.record(snapshot(2, 2.0), emptyList())
        assertEquals(listOf(1L, 2L), buffer.snapshot().samples.map { it.tick })
    }

    @Test
    fun samplesMustHaveStrictlyIncreasingTicks() {
        val buffer = TemporalRecordingBuffer()
        buffer.resumeCapture()
        buffer.record(snapshot(2, 2.0), emptyList())
        assertFailsWith<IllegalArgumentException> {
            buffer.record(snapshot(2, 3.0), emptyList())
        }
    }

    @Test
    fun playbackSpeedAndDirectionChangeOnlyTheIndependentPlayerClock() {
        val buffer = TemporalRecordingBuffer(stateSampleIntervalMs = 100.0)
        buffer.resumeCapture()
        buffer.record(snapshot(1, 0.0), emptyList())
        buffer.record(snapshot(2, 100.0), emptyList())
        buffer.record(snapshot(3, 150.0), listOf(SpikeEvent("n1", 150.0, 3)))
        buffer.freezeCapture()
        val recording = buffer.snapshot()
        assertEquals(2, recording.samples.size)
        assertEquals(150.0, recording.endTimeMs)
        assertEquals(listOf(3L), recording.spikeEvents.map { it.tick })
        val clock = TemporalPlaybackClock(recording)

        clock.setSpeed(0.25)
        assertEquals(25.0, clock.advance(100.0))
        clock.setDirection(-1)
        assertEquals(0.0, clock.advance(100.0))
        clock.seek(60.0)
        clock.setSpeed(0.1)
        assertEquals(50.0, clock.advance(100.0))
        clock.seek(150.0)
        assertEquals(150.0, clock.positionMs)
        assertFailsWith<IllegalArgumentException> { clock.setSpeed(2.0) }
    }

    @Test
    fun schedulerFreezesCaptureOnPauseAndResumesItWithoutResettingTicks() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val scheduler = SimulationScheduler(
            network = SpikingNeuralNetwork().apply { addNeuron(LifNeuron("n1")) },
            scope = scope,
            config = SimulationSchedulerConfig(stepIntervalMs = 2, observationIntervalSteps = 1),
        )
        try {
            scheduler.start()
            withTimeout(2_000) {
                scheduler.frames.first { it.snapshot.simulationTimeMs >= 70.0 }
            }
            scheduler.pause()
            val frozen = scheduler.temporalRecordingBuffer.snapshot()
            assertTrue(frozen.isFrozen)
            assertEquals(0L, frozen.samples.first().tick)
            assertTrue(frozen.samples.size >= 3)
            val frozenTick = scheduler.frames.value.snapshot.tick
            val frozenSampleTime = frozen.samples.last().simulationTimeMs

            kotlinx.coroutines.delay(30)
            assertEquals(frozenTick, scheduler.frames.value.snapshot.tick)

            scheduler.resume()
            withTimeout(2_000) {
                scheduler.frames.first {
                    it.snapshot.simulationTimeMs >= frozenSampleTime + 20.0
                }
            }
            scheduler.pause()
            assertTrue(
                scheduler.temporalRecordingBuffer.snapshot().samples.last().simulationTimeMs >
                    frozenSampleTime,
            )
        } finally {
            scheduler.close()
            scope.cancel()
        }
    }

    @Test
    fun schedulerCanDisableSynapticCurrentCaptureWithoutDisablingTemporalStateRecording() = runBlocking {
        val network = SpikingNeuralNetwork(deltaTimeMs = 1.0).apply {
            addNeuron(LifNeuron("source"), baselineCurrentNanoAmps = 10.0)
            addNeuron(LifNeuron("target"))
            addSynapse(
                Synapse(
                    id = "edge",
                    sourceNeuronId = "source",
                    targetNeuronId = "target",
                    type = SynapseType.EXCITATORY,
                    weightNanoAmps = 10.0,
                    delaySteps = 1,
                ),
            )
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val scheduler = SimulationScheduler(
            network = network,
            scope = scope,
            config = SimulationSchedulerConfig(
                stepIntervalMs = 2,
                observationIntervalSteps = 1,
                captureSynapticCurrents = false,
            ),
        )
        try {
            scheduler.start()
            withTimeout(2_000) {
                scheduler.frames.first { it.snapshot.tick >= 20L }
            }
            scheduler.pause()

            val recording = scheduler.temporalRecordingBuffer.snapshot()
            assertTrue(recording.samples.isNotEmpty(), "Neural state samples must remain recorded.")
            assertTrue(recording.spikeEvents.isNotEmpty(), "Spike recording must remain enabled.")
            assertTrue(
                recording.synapticCurrentEvents.isEmpty(),
                "The diagnostic switch must bypass only synaptic-current capture.",
            )
            assertEquals(0L, recording.droppedSynapticCurrentEvents)
        } finally {
            scheduler.close()
            scope.cancel()
        }
    }

}
