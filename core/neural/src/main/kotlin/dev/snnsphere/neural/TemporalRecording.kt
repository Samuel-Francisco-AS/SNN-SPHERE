package dev.snnsphere.neural

/**
 * Immutable, bounded observation window. All timestamps remain on the simulation clock.
 *
 * State samples are intentionally capped independently from discrete spike events. Any
 * capacity loss is explicit in the counters; events are never silently coalesced.
 */
data class TemporalRecording(
    val samples: List<NetworkSnapshot> = emptyList(),
    val spikeEvents: List<SpikeEvent> = emptyList(),
    val synapticCurrentEvents: List<SynapticCurrentEvent> = emptyList(),
    val synapticWindowStatistics: List<SynapticWindowStatistics> = emptyList(),
    val recordedThroughTimeMs: Double? = null,
    val isFrozen: Boolean = true,
    val droppedStateSamples: Long = 0L,
    val droppedSpikeEvents: Long = 0L,
    val droppedSynapticCurrentEvents: Long = 0L,
    val observedSynapticCurrentEntries: Long = 0L,
    val retainedSynapticCurrentEntries: Long = 0L,
    val capacityDroppedSynapticCurrentEntries: Long = 0L,
    val expiredSynapticCurrentEntries: Long = 0L,
    val observedSynapticCurrentBatches: Long = 0L,
    val synapticWeightBaseline: SynapticWeightBaseline? = null,
    val synapticWeightEvents: List<SynapticWeightChangeEvent> = emptyList(),
    val observedSynapticWeightEvents: Long = 0L,
    val retainedSynapticWeightEvents: Long = 0L,
    val droppedSynapticWeightEvents: Long = 0L,
    val eligibilitySnapshots: List<EligibilityWindowSnapshot> = emptyList(),
    val droppedEligibilitySnapshots: Long = 0L,
) {
    val startTimeMs: Double? get() = samples.firstOrNull()?.simulationTimeMs
    val endTimeMs: Double? get() = recordedThroughTimeMs ?: samples.lastOrNull()?.simulationTimeMs
    val durationMs: Double
        get() = if (startTimeMs != null && endTimeMs != null) endTimeMs!! - startTimeMs!! else 0.0
}

/**
 * Rolling in-memory recorder. It receives already-built immutable snapshots on the
 * scheduler actor, performs bounded bookkeeping only, and has no reference to the network.
 */
class TemporalRecordingBuffer(
    private val windowDurationMs: Double = 10_000.0,
    private val stateSampleIntervalMs: Double = 20.0,
    private val maxStateSamples: Int = 512,
    private val maxSpikeEvents: Int = 50_000,
    private val maxSynapticCurrentEvents: Int = 50_000,
    private val maxSynapticCurrentSamples: Int = 512,
    private val maxEligibilitySnapshots: Int = 20_000,
) : SynapticCurrentObserver, SynapticCurrentSampleObserver {
    init {
        require(windowDurationMs.isFinite() && windowDurationMs > 0.0)
        require(stateSampleIntervalMs.isFinite() && stateSampleIntervalMs > 0.0)
        require(maxStateSamples >= 2)
        require(maxSpikeEvents >= 1)
        require(maxSynapticCurrentEvents >= 1)
        require(maxSynapticCurrentSamples >= 1)
        require(maxEligibilitySnapshots >= 1)
    }

    private val samples = ArrayDeque<NetworkSnapshot>()
    private val spikes = ArrayDeque<SpikeEvent>()
    private val synapticCurrents = ArrayDeque<SynapticCurrentEvent>()
    private val sampledSynapticCurrents = ArrayDeque<SynapticCurrentSample>()
    private val synapticWindows = ArrayDeque<SynapticWindowStatistics>()
    private var synapticWindowAccumulator: SynapticWindowAccumulator? = null
    private var synapseDescriptors: List<Synapse> = emptyList()
    private var sampledCurrentEntryCount = 0
    private var capturing = false
    private var droppedSamples = 0L
    private var droppedSpikes = 0L
    private var droppedSynapticCurrents = 0L
    private var observedSynapticCurrentEntries = 0L
    private var expiredSynapticCurrentEntries = 0L
    private var observedSynapticCurrentBatches = 0L
    private var lastSynapticCurrentTick: Long? = null
    private var lastSynapticCurrentTimeMs: Double? = null
    private var lastObservedTick: Long? = null
    private var lastObservedTimeMs: Double? = null
    private var plasticityCapture: SynapticPlasticityCapture? = null
    private val eligibility = ArrayDeque<EligibilityWindowSnapshot>()
    private var droppedEligibility = 0L

    val isCapturing: Boolean
        @Synchronized get() = capturing

    /** Configured once before simulation starts; metadata conversion happens only on snapshot(). */
    @Synchronized
    fun configureSynapses(descriptors: List<Synapse>) {
        require(!capturing) { "Synapse metadata cannot change during capture." }
        require(synapseDescriptors.isEmpty() || synapseDescriptors == descriptors) {
            "Synapse metadata is already configured for another topology."
        }
        synapseDescriptors = descriptors.toList()
        synapticWindowAccumulator = SynapticWindowAccumulator(descriptors.size)
    }

    /** Primitive accumulator passed directly into the neural integration hot path. */
    internal fun currentSynapticWindowAccumulator(): SynapticWindowAccumulator? =
        if (capturing) synapticWindowAccumulator else null

    /** Materializes one completed window outside the per-contribution hot path. */
    @Synchronized
    fun completeSynapticWindow(startTimeMs: Double, endTimeMs: Double) {
        if (!capturing) return
        val accumulator = synapticWindowAccumulator ?: return
        val batch = accumulator.drain(startTimeMs, endTimeMs)
        if (batch.synapses.isNotEmpty()) synapticWindows.addLast(batch)
        val cutoff = endTimeMs - windowDurationMs
        while (synapticWindows.isNotEmpty() && synapticWindows.first().endTimeMs <= cutoff) {
            synapticWindows.removeFirst()
        }
    }

    /** Attaches one motor-owned capture to this temporal session; called on the scheduler actor. */
    @Synchronized
    fun attachPlasticityCapture(capture: SynapticPlasticityCapture) {
        check(plasticityCapture == null) { "A plasticity capture is already attached." }
        plasticityCapture = capture
    }

    /** Records only non-zero eligibility values at observation boundaries, never per synapse tick. */
    @Synchronized
    fun recordEligibility(snapshots: List<EligibilityWindowSnapshot>) {
        if (!capturing) return
        snapshots.forEach { snapshot ->
            if (snapshot.eligibility == 0.0) return@forEach
            if (eligibility.size == maxEligibilitySnapshots) {
                eligibility.removeFirst()
                droppedEligibility++
            }
            eligibility.addLast(snapshot)
        }
        val cutoff = (lastObservedTimeMs ?: 0.0) - windowDurationMs
        while (eligibility.isNotEmpty() && eligibility.first().endTimeMs < cutoff) {
            eligibility.removeFirst()
        }
    }

    @Synchronized
    fun resumeCapture() {
        capturing = true
    }

    @Synchronized
    fun freezeCapture() {
        capturing = false
    }

    /** Creates an immutable copy on demand; the scheduler never copies the rolling history per frame. */
    @Synchronized
    fun snapshot(): TemporalRecording = TemporalRecording(
        samples = samples.toList(),
        spikeEvents = spikes.toList(),
        synapticWindowStatistics = synapticWindows.toList(),
        synapticCurrentEvents = buildList {
            addAll(synapticCurrents)
            sampledSynapticCurrents.forEach { sample ->
                for (entry in 0 until sample.size) {
                    val synapseIndex = sample.synapseIndices[entry]
                    val synapse = synapseDescriptors.getOrNull(synapseIndex)
                        ?: continue
                    val signedCurrent = sample.appliedCurrentNanoAmps[entry]
                    add(
                        SynapticCurrentEvent(
                            tick = sample.eventTicks[entry],
                            simulationTimeMs = sample.eventTimesMs[entry],
                            synapseId = synapse.id,
                            sourceNeuronId = synapse.sourceNeuronId,
                            targetNeuronId = synapse.targetNeuronId,
                            polarity = synapse.type,
                            appliedCurrentNanoAmps = signedCurrent,
                            weightNanoAmps = sample.weightNanoAmps[entry],
                            delaySteps = synapse.delaySteps,
                            aggregationWindowEndTimeMs = sample.simulationTimeMs,
                        ),
                    )
                }
            }
        }.sortedWith(compareBy<SynapticCurrentEvent> { it.tick }.thenBy { it.synapseId }),
        recordedThroughTimeMs = lastObservedTimeMs,
        isFrozen = !capturing,
        droppedStateSamples = droppedSamples,
        droppedSpikeEvents = droppedSpikes,
        droppedSynapticCurrentEvents = droppedSynapticCurrents,
        observedSynapticCurrentEntries = observedSynapticCurrentEntries,
        retainedSynapticCurrentEntries = synapticCurrents.size.toLong() + sampledCurrentEntryCount,
        capacityDroppedSynapticCurrentEntries = droppedSynapticCurrents,
        expiredSynapticCurrentEntries = expiredSynapticCurrentEntries,
        observedSynapticCurrentBatches = observedSynapticCurrentBatches,
        synapticWeightBaseline = plasticityCapture?.baseline,
        synapticWeightEvents = plasticityCapture?.snapshotEvents().orEmpty(),
        observedSynapticWeightEvents = plasticityCapture?.observedEventCount() ?: 0L,
        retainedSynapticWeightEvents = plasticityCapture?.retainedEventCount() ?: 0L,
        droppedSynapticWeightEvents = plasticityCapture?.droppedEventCount() ?: 0L,
        eligibilitySnapshots = eligibility.toList(),
        droppedEligibilitySnapshots = droppedEligibility,
    )

    /** Receives one compact peak batch per configured interval or explicit partial-window flush. */
    @Synchronized
    override fun onCurrentSample(sample: SynapticCurrentSample) {
        recordSynapticCurrentSample(sample)
    }

    @Synchronized
    fun recordSynapticCurrentSample(sample: SynapticCurrentSample) {
        if (!capturing || sample.size == 0) return
        observedSynapticCurrentBatches++
        observedSynapticCurrentEntries += sample.size.toLong()
        for (entry in 0 until sample.size) {
            require(sample.synapseIndices[entry] in synapseDescriptors.indices) {
                "Sample contains a synapse index outside the configured topology."
            }
        }
        val previousTick = lastSynapticCurrentTick
        require(previousTick == null || sample.tick > previousTick) {
            "Synaptic current samples must preserve strictly increasing ticks."
        }
        val previousTime = lastSynapticCurrentTimeMs
        require(previousTime == null || sample.simulationTimeMs > previousTime) {
            "Synaptic current sample time must be strictly monotonic."
        }
        lastSynapticCurrentTick = sample.tick
        lastSynapticCurrentTimeMs = sample.simulationTimeMs

        val copied = SynapticCurrentSample(
            tick = sample.tick,
            simulationTimeMs = sample.simulationTimeMs,
            synapseIndices = sample.synapseIndices.copyOf(sample.size),
            appliedCurrentNanoAmps = sample.appliedCurrentNanoAmps.copyOf(sample.size),
            weightNanoAmps = sample.weightNanoAmps.copyOf(sample.size),
            eventTicks = sample.eventTicks.copyOf(sample.size),
            eventTimesMs = sample.eventTimesMs.copyOf(sample.size),
        )
        sampledSynapticCurrents.addLast(copied)
        sampledCurrentEntryCount += copied.size

        while (
            sampledSynapticCurrents.isNotEmpty() &&
            (sampledSynapticCurrents.size > maxSynapticCurrentSamples ||
                sampledCurrentEntryCount > maxSynapticCurrentEvents)
        ) {
            val removed = sampledSynapticCurrents.removeFirst()
            sampledCurrentEntryCount -= removed.size
            droppedSynapticCurrents += removed.size
        }
        val cutoff = (lastObservedTimeMs ?: sample.simulationTimeMs) - windowDurationMs
        while (sampledSynapticCurrents.isNotEmpty() &&
            sampledSynapticCurrents.first().simulationTimeMs < cutoff
        ) {
            val removed = sampledSynapticCurrents.removeFirst()
            sampledCurrentEntryCount -= removed.size
            expiredSynapticCurrentEntries += removed.size.toLong()
        }
    }

    /** Receives the exact signed contribution consumed by postsynaptic integration. */
    @Synchronized
    override fun onCurrentApplied(event: SynapticCurrentEvent) {
        if (!capturing) return
        val previousTick = lastSynapticCurrentTick
        require(previousTick == null || event.tick >= previousTick) {
            "Synaptic current events must preserve non-decreasing ticks."
        }
        val previousTime = lastSynapticCurrentTimeMs
        require(previousTime == null || event.simulationTimeMs >= previousTime) {
            "Synaptic current event time must be monotonic."
        }
        lastSynapticCurrentTick = event.tick
        lastSynapticCurrentTimeMs = event.simulationTimeMs
        observedSynapticCurrentEntries++
        if (synapticCurrents.size == maxSynapticCurrentEvents) {
            synapticCurrents.removeFirst()
            droppedSynapticCurrents++
        }
        synapticCurrents.addLast(event)
        val cutoff = (lastObservedTimeMs ?: event.simulationTimeMs) - windowDurationMs
        while (synapticCurrents.isNotEmpty() && synapticCurrents.first().simulationTimeMs < cutoff) {
            synapticCurrents.removeFirst()
            expiredSynapticCurrentEntries++
        }
        while (synapticWindows.isNotEmpty() && synapticWindows.first().endTimeMs <= cutoff) {
            synapticWindows.removeFirst()
        }
        while (sampledSynapticCurrents.isNotEmpty() && sampledSynapticCurrents.first().simulationTimeMs < cutoff) {
            val removed = sampledSynapticCurrents.removeFirst()
            sampledCurrentEntryCount -= removed.size
            expiredSynapticCurrentEntries += removed.size.toLong()
        }
    }

    /** Called only by the scheduler after a completed observation window. */
    @Synchronized
    fun record(snapshot: NetworkSnapshot, spikeEvents: List<SpikeEvent>) {
        if (!capturing) return
        val previousTick = lastObservedTick
        require(previousTick == null || snapshot.tick > previousTick) {
            "Observed snapshots must have strictly increasing ticks."
        }
        require(snapshot.simulationTimeMs.isFinite())
        val previousTime = lastObservedTimeMs
        require(previousTime == null || snapshot.simulationTimeMs >= previousTime) {
            "Observed simulation time must be monotonic."
        }
        lastObservedTick = snapshot.tick
        lastObservedTimeMs = snapshot.simulationTimeMs
        require(spikeEvents.all { it.tick <= snapshot.tick && it.simulationTimeMs <= snapshot.simulationTimeMs }) {
            "A recorded event cannot be later than its observation snapshot."
        }

        val previousSample = samples.lastOrNull()
        if (previousSample == null ||
            snapshot.simulationTimeMs - previousSample.simulationTimeMs >= stateSampleIntervalMs
        ) {
            samples.addLast(snapshot)
        }
        spikeEvents.forEach { event ->
            if (spikes.size == maxSpikeEvents) {
                spikes.removeFirst()
                droppedSpikes++
            }
            spikes.addLast(event)
        }

        val cutoff = snapshot.simulationTimeMs - windowDurationMs
        while (samples.size > 1 && samples.first().simulationTimeMs < cutoff) {
            samples.removeFirst()
        }
        while (spikes.isNotEmpty() && spikes.first().simulationTimeMs < cutoff) {
            spikes.removeFirst()
        }
        while (synapticCurrents.isNotEmpty() && synapticCurrents.first().simulationTimeMs < cutoff) {
            synapticCurrents.removeFirst()
            expiredSynapticCurrentEntries++
        }
        while (sampledSynapticCurrents.isNotEmpty() &&
            sampledSynapticCurrents.first().simulationTimeMs < cutoff
        ) {
            val removed = sampledSynapticCurrents.removeFirst()
            sampledCurrentEntryCount -= removed.size
            expiredSynapticCurrentEntries += removed.size.toLong()
        }
        while (samples.size > maxStateSamples) {
            samples.removeFirst()
            droppedSamples++
        }
    }
}

/** Playback clock for a frozen recording; it has no dependency on the simulation scheduler. */
class TemporalPlaybackClock(
    private val recording: TemporalRecording,
    initialPositionMs: Double = recording.startTimeMs ?: 0.0,
) {
    var positionMs: Double = initialPositionMs
        private set

    var speed: Double = 1.0
        private set

    var direction: Int = 1
        private set

    init {
        require(recording.isFrozen) { "Playback requires a frozen recording." }
        require(speedValues.all { it > 0.0 })
        seek(initialPositionMs)
    }

    fun setSpeed(value: Double) {
        require(value in speedValues) { "Unsupported playback speed." }
        speed = value
    }

    fun setDirection(value: Int) {
        require(value == -1 || value == 1)
        direction = value
    }

    fun seek(simulationTimeMs: Double) {
        require(simulationTimeMs.isFinite())
        val start = recording.startTimeMs ?: 0.0
        val end = recording.endTimeMs ?: start
        positionMs = simulationTimeMs.coerceIn(start, end)
    }

    /** Advances only the player position using elapsed wall-clock milliseconds. */
    fun advance(elapsedWallTimeMs: Double): Double {
        require(elapsedWallTimeMs.isFinite() && elapsedWallTimeMs >= 0.0)
        seek(positionMs + elapsedWallTimeMs * speed * direction)
        return positionMs
    }

    companion object {
        val speedValues = setOf(0.1, 0.25, 0.5, 1.0)
    }
}
