package dev.snnsphere.neural

import kotlin.math.exp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SynapticCurrentObservationTest {
    @Test
    fun observerCapturesTheExactCurrentConsumedBeforeDecay() {
        val network = SpikingNeuralNetwork(deltaTimeMs = 5.0)
        network.addNeuron(LifNeuron("source"), baselineCurrentNanoAmps = 10.0)
        network.addNeuron(LifNeuron("target"))
        network.addSynapse(
            Synapse(
                id = "exc",
                sourceNeuronId = "source",
                targetNeuronId = "target",
                type = SynapseType.EXCITATORY,
                weightNanoAmps = 10.0,
                delaySteps = 1,
                decayTimeConstantMs = 5.0,
            ),
        )
        val observed = mutableListOf<SynapticCurrentEvent>()
        val observer = SynapticCurrentObserver(observed::add)

        network.advanceStep(synapticCurrentObserver = observer)
        assertTrue(observed.isEmpty(), "A presynaptic spike is not itself an applied-current event.")

        network.advanceStep(synapticCurrentObserver = observer)
        val arrival = observed.single()
        assertEquals(1L, arrival.tick)
        assertEquals(5.0, arrival.simulationTimeMs)
        assertEquals("exc", arrival.synapseId)
        assertEquals("source", arrival.sourceNeuronId)
        assertEquals("target", arrival.targetNeuronId)
        assertEquals(SynapseType.EXCITATORY, arrival.polarity)
        assertEquals(10.0, arrival.appliedCurrentNanoAmps)
        assertEquals(10.0, arrival.weightNanoAmps)
        assertEquals(1, arrival.delaySteps)

        network.advanceStep(synapticCurrentObserver = observer)
        assertEquals(2L, observed.last().tick)
        assertEquals(10.0 * exp(-1.0), observed.last().appliedCurrentNanoAmps, 1e-12)
    }

    @Test
    fun delayedInhibitoryCurrentIsCapturedAtItsActualApplicationTick() {
        val network = SpikingNeuralNetwork(deltaTimeMs = 5.0)
        network.addNeuron(LifNeuron("source"), baselineCurrentNanoAmps = 10.0)
        network.addNeuron(LifNeuron("target"))
        network.addSynapse(
            Synapse(
                id = "inh-delayed",
                sourceNeuronId = "source",
                targetNeuronId = "target",
                type = SynapseType.INHIBITORY,
                weightNanoAmps = 4.0,
                delaySteps = 2,
            ),
        )
        val observed = mutableListOf<SynapticCurrentEvent>()
        val observer = SynapticCurrentObserver(observed::add)

        network.advanceStep(synapticCurrentObserver = observer)
        network.advanceStep(synapticCurrentObserver = observer)
        assertTrue(observed.isEmpty())

        network.advanceStep(synapticCurrentObserver = observer)
        val event = observed.single()
        assertEquals(2L, event.tick)
        assertEquals(10.0, event.simulationTimeMs)
        assertEquals(SynapseType.INHIBITORY, event.polarity)
        assertEquals(-4.0, event.appliedCurrentNanoAmps)
        assertEquals(2, event.delaySteps)
    }

    @Test
    fun observingCurrentDoesNotChangeNetworkDynamics() {
        fun createNetwork() = SpikingNeuralNetwork(deltaTimeMs = 1.0).apply {
            addNeuron(LifNeuron("source"), baselineCurrentNanoAmps = 10.0)
            addNeuron(LifNeuron("target"))
            addSynapse(
                Synapse(
                    id = "edge",
                    sourceNeuronId = "source",
                    targetNeuronId = "target",
                    type = SynapseType.EXCITATORY,
                    weightNanoAmps = 3.0,
                    delaySteps = 2,
                ),
            )
        }

        val plain = createNetwork()
        val observed = createNetwork()
        val events = mutableListOf<SynapticCurrentEvent>()
        val observer = SynapticCurrentObserver(events::add)

        repeat(20) {
            plain.advanceStep()
            observed.advanceStep(synapticCurrentObserver = observer)
            assertEquals(plain.snapshot(), observed.snapshot())
        }
        assertTrue(events.isNotEmpty())
    }

    @Test
    fun temporalBufferBoundsSynapticEventsAndCountsEveryDiscard() {
        val buffer = TemporalRecordingBuffer(maxSynapticCurrentEvents = 2)
        buffer.resumeCapture()
        repeat(3) { index ->
            buffer.onCurrentApplied(
                SynapticCurrentEvent(
                    tick = index.toLong(),
                    simulationTimeMs = index.toDouble(),
                    synapseId = "edge-$index",
                    sourceNeuronId = "source",
                    targetNeuronId = "target",
                    polarity = SynapseType.EXCITATORY,
                    appliedCurrentNanoAmps = 1.0,
                    weightNanoAmps = 1.0,
                    delaySteps = 1,
                ),
            )
        }

        val recording = buffer.snapshot()
        assertEquals(listOf("edge-1", "edge-2"), recording.synapticCurrentEvents.map { it.synapseId })
        assertEquals(1L, recording.droppedSynapticCurrentEvents)
    }

    @Test
    fun compactSamplingCapturesActualAppliedCurrentsAtConfiguredTicks() {
        val network = SpikingNeuralNetwork(deltaTimeMs = 5.0)
        network.addNeuron(LifNeuron("source"), baselineCurrentNanoAmps = 10.0)
        network.addNeuron(LifNeuron("target"))
        network.addSynapse(
            Synapse(
                id = "edge",
                sourceNeuronId = "source",
                targetNeuronId = "target",
                type = SynapseType.EXCITATORY,
                weightNanoAmps = 10.0,
                delaySteps = 1,
            ),
        )
        val buffer = TemporalRecordingBuffer()
        buffer.configureSynapses(network.synapseDescriptors())
        buffer.resumeCapture()

        repeat(6) {
            network.advanceStep(
                synapticCurrentSampleObserver = buffer,
                synapticCurrentSampleIntervalTicks = 2,
            )
        }

        val events = buffer.snapshot().synapticCurrentEvents
        assertTrue(events.isNotEmpty())
        assertTrue(events.all { it.synapseId == "edge" })
        assertTrue(events.all { it.appliedCurrentNanoAmps > 0.0 })
        assertEquals(listOf(1L, 2L, 4L), events.map { it.tick }.distinct())
    }

    @Test
    fun windowAggregationRetainsTransientPeakBetweenSamplingBoundaries() {
        val network = SpikingNeuralNetwork(deltaTimeMs = 1.0)
        network.addNeuron(LifNeuron("source"), baselineCurrentNanoAmps = 10.0)
        network.addNeuron(LifNeuron("target"))
        network.addSynapse(
            Synapse(
                id = "transient",
                sourceNeuronId = "source",
                targetNeuronId = "target",
                type = SynapseType.EXCITATORY,
                weightNanoAmps = 10.0,
                delaySteps = 1,
                decayTimeConstantMs = 0.1,
            ),
        )
        val buffer = TemporalRecordingBuffer()
        buffer.configureSynapses(network.synapseDescriptors())
        buffer.resumeCapture()

        repeat(5) {
            network.advanceStep(
                synapticCurrentSampleObserver = buffer,
                synapticCurrentSampleIntervalTicks = 5,
            )
        }

        val event = buffer.snapshot().synapticCurrentEvents.single()
        assertEquals("transient", event.synapseId)
        assertEquals(1L, event.tick, "The timestamp must identify the actual peak tick, not the window boundary.")
        assertEquals(1.0, event.simulationTimeMs)
        assertEquals(5.0, event.aggregationWindowEndTimeMs)
        assertEquals(10.0, event.appliedCurrentNanoAmps, 1e-9)
    }

    @Test
    fun compactSampleBufferBoundsFramesAndCountsDiscardedContributions() {
        val buffer = TemporalRecordingBuffer(
            maxSynapticCurrentEvents = 4,
            maxSynapticCurrentSamples = 2,
        )
        buffer.configureSynapses(
            listOf(
                Synapse("e1", "s", "t", SynapseType.EXCITATORY, 1.0, 1),
                Synapse("e2", "s", "t", SynapseType.EXCITATORY, 1.0, 1),
            ),
        )
        buffer.resumeCapture()
        repeat(3) { tick ->
            val indices = intArrayOf(0, 1)
            val values = doubleArrayOf(1.0, 2.0)
            buffer.recordSynapticCurrentSample(
                SynapticCurrentSample(
                    tick = tick.toLong(),
                    simulationTimeMs = tick.toDouble(),
                    synapseIndices = indices,
                    appliedCurrentNanoAmps = values,
                    weightNanoAmps = values,
                ),
            )
        }

        val recording = buffer.snapshot()
        assertEquals(listOf(1L, 2L), recording.synapticCurrentEvents.map { it.tick }.distinct())
        assertEquals(2L, recording.droppedSynapticCurrentEvents)
    }


    @Test
    fun compactSamplingDoesNotChangeNeuralDynamics() {
        fun createNetwork() = SpikingNeuralNetwork(deltaTimeMs = 1.0).apply {
            addNeuron(LifNeuron("source"), baselineCurrentNanoAmps = 10.0)
            addNeuron(LifNeuron("target"))
            addSynapse(
                Synapse(
                    id = "edge",
                    sourceNeuronId = "source",
                    targetNeuronId = "target",
                    type = SynapseType.EXCITATORY,
                    weightNanoAmps = 3.0,
                    delaySteps = 2,
                ),
            )
        }

        val plain = createNetwork()
        val sampled = createNetwork()
        val buffer = TemporalRecordingBuffer()
        buffer.configureSynapses(sampled.synapseDescriptors())
        buffer.resumeCapture()

        repeat(40) {
            plain.advanceStep()
            sampled.advanceStep(
                synapticCurrentSampleObserver = buffer,
                synapticCurrentSampleIntervalTicks = 5,
            )
            assertEquals(plain.snapshot(), sampled.snapshot())
        }
        assertTrue(buffer.snapshot().synapticCurrentEvents.isNotEmpty())
    }

}
