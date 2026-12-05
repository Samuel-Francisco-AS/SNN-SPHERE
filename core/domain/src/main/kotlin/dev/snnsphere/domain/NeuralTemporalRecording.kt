package dev.snnsphere.domain

/**
 * Immutable, read-only temporal recording exposed to presentation layers.
 *
 * This domain projection deliberately avoids leaking core-neural implementation types
 * across the application boundary while preserving original simulation ticks and times.
 */
data class NeuralTemporalRecording(
    val samples: List<NeuralTemporalSample> = emptyList(),
    val spikeEvents: List<NeuralTemporalSpikeEvent> = emptyList(),
    val synapticCurrentEvents: List<NeuralTemporalSynapticCurrentEvent> = emptyList(),
    val synapticWindowStatistics: List<NeuralTemporalSynapseWindow> = emptyList(),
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
    val synapticWeightBaseline: NeuralSynapticWeightBaseline? = null,
    val synapticWeightEvents: List<NeuralSynapticWeightChangeEvent> = emptyList(),
    val observedSynapticWeightEvents: Long = 0L,
    val retainedSynapticWeightEvents: Long = 0L,
    val droppedSynapticWeightEvents: Long = 0L,
    val eligibilitySnapshots: List<NeuralEligibilityWindowSnapshot> = emptyList(),
    val droppedEligibilitySnapshots: Long = 0L,
) {
    val startTimeMs: Double? get() = samples.firstOrNull()?.simulationTimeMs
    val endTimeMs: Double? get() = recordedThroughTimeMs ?: samples.lastOrNull()?.simulationTimeMs
    val durationMs: Double
        get() = if (startTimeMs != null && endTimeMs != null) endTimeMs!! - startTimeMs!! else 0.0

    init {
        require(droppedStateSamples >= 0L && droppedSpikeEvents >= 0L && droppedSynapticCurrentEvents >= 0L)
        require(observedSynapticCurrentEntries >= 0L && retainedSynapticCurrentEntries >= 0L)
        require(capacityDroppedSynapticCurrentEntries >= 0L && expiredSynapticCurrentEntries >= 0L)
        require(observedSynapticCurrentBatches >= 0L)
        require(observedSynapticWeightEvents >= 0L && retainedSynapticWeightEvents >= 0L)
        require(droppedSynapticWeightEvents >= 0L && droppedEligibilitySnapshots >= 0L)
        require(recordedThroughTimeMs == null || recordedThroughTimeMs.isFinite())
        require(samples.zipWithNext().all { (a, b) ->
            b.tick > a.tick && b.simulationTimeMs >= a.simulationTimeMs
        }) { "Temporal samples must preserve strictly increasing ticks and monotonic time." }
        require(spikeEvents.zipWithNext().all { (a, b) ->
            b.tick >= a.tick && b.simulationTimeMs >= a.simulationTimeMs
        }) { "Temporal spike events must preserve chronological order." }
        require(synapticCurrentEvents.zipWithNext().all { (a, b) ->
            b.tick >= a.tick && b.simulationTimeMs >= a.simulationTimeMs
        }) { "Synaptic current events must preserve chronological order." }
        require(synapticWeightBaseline == null ||
            synapticWeightBaseline.entries.map { it.synapseId }.toSet().size == synapticWeightBaseline.entries.size
        ) { "Synaptic weight baseline IDs must be unique." }
        require(synapticWeightEvents.zipWithNext().all { (a, b) ->
            b.tick >= a.tick && b.simulationTimeMs >= a.simulationTimeMs
        }) { "Synaptic weight events must preserve chronological order." }
    }

    companion object {
        val EMPTY = NeuralTemporalRecording()
    }
}

/** One sampled neural state, retaining the exact scheduler tick and simulation time. */
data class NeuralTemporalSample(
    val tick: Long,
    val simulationTimeMs: Double,
    val neurons: List<NeuralNeuronState>,
    /** Spikes emitted on this exact network step, not inferred from nearby samples. */
    val spikesThisStep: List<NeuralTemporalSpikeEvent> = emptyList(),
) {
    init {
        require(tick >= 0L)
        require(simulationTimeMs.isFinite() && simulationTimeMs >= 0.0)
        require(neurons.map { it.neuronId }.toSet().size == neurons.size)
        require(spikesThisStep.all { it.tick == tick && it.simulationTimeMs <= simulationTimeMs })
    }
}

/** Membrane state captured at one temporal sample. */
data class NeuralNeuronState(
    val neuronId: String,
    val membranePotentialMv: Double,
    val refractoryRemainingMs: Double,
) {
    init {
        require(neuronId.isNotBlank())
        require(membranePotentialMv.isFinite())
        require(refractoryRemainingMs.isFinite() && refractoryRemainingMs >= 0.0)
    }

    val isRefractory: Boolean get() = refractoryRemainingMs > 0.0
}

/** Discrete spike event with its original network identity and timestamp. */
data class NeuralTemporalSpikeEvent(
    val neuronId: String,
    val simulationTimeMs: Double,
    val tick: Long,
) {
    init {
        require(neuronId.isNotBlank())
        require(simulationTimeMs.isFinite() && simulationTimeMs >= 0.0)
        require(tick >= 0L)
    }
}

/**
 * Independent playback clock for a frozen domain recording.
 * Advancing this clock changes only the observer position, never simulation state.
 */
class NeuralTemporalPlaybackClock(
    private val recording: NeuralTemporalRecording,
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
        seek(initialPositionMs)
    }

    fun setSpeed(value: Double) {
        require(value in SPEED_VALUES) { "Unsupported playback speed." }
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

    /**
     * Move to the adjacent recorded state sample without synthesizing/interpolating time.
     * If the cursor is between samples, reverse stepping selects the currently displayed
     * sample; forward stepping selects the next sample.
     */
    fun stepSample(stepDirection: Int): Double {
        require(stepDirection == -1 || stepDirection == 1)
        if (recording.samples.isEmpty()) return positionMs

        val currentIndex = recording.samples.indexOfLast {
            it.simulationTimeMs <= positionMs
        }
        val targetIndex = if (stepDirection > 0) {
            currentIndex + 1
        } else if (
            currentIndex >= 0 &&
            recording.samples[currentIndex].simulationTimeMs < positionMs
        ) {
            currentIndex
        } else {
            currentIndex - 1
        }

        if (targetIndex in recording.samples.indices) {
            seek(recording.samples[targetIndex].simulationTimeMs)
        }
        return positionMs
    }

    fun advance(elapsedWallTimeMs: Double): Double {
        require(elapsedWallTimeMs.isFinite() && elapsedWallTimeMs >= 0.0)
        seek(positionMs + elapsedWallTimeMs * speed * direction)
        return positionMs
    }

    companion object {
        val SPEED_VALUES = setOf(0.025, 0.05, 0.1, 0.25, 0.5, 1.0)
    }
}


/** One real synaptic-current contribution consumed during a simulation integration step. */
/** One completed simulated-time window with aggregated statistics per active synapse. */
data class NeuralTemporalSynapseWindow(
    val startTimeMs: Double,
    val endTimeMs: Double,
    val synapses: List<NeuralTemporalSynapseStatistic>,
) {
    init {
        require(startTimeMs.isFinite() && endTimeMs.isFinite() && endTimeMs > startTimeMs)
        require(synapses.map { it.synapseId }.toSet().size == synapses.size)
    }
}

/** Actual effective current applications consumed by one postsynaptic integrator. */
data class NeuralTemporalSynapseStatistic(
    val synapseId: String,
    val contributionCount: Long,
    val excitatoryCount: Long,
    val inhibitoryCount: Long,
    val meanAbsoluteCurrentNanoAmps: Double,
    val minimumAbsoluteCurrentNanoAmps: Double,
    val maximumAbsoluteCurrentNanoAmps: Double,
) {
    init {
        require(synapseId.isNotBlank())
        require(contributionCount > 0L && excitatoryCount >= 0L && inhibitoryCount >= 0L)
        require(excitatoryCount + inhibitoryCount == contributionCount)
        require(meanAbsoluteCurrentNanoAmps.isFinite() && meanAbsoluteCurrentNanoAmps >= 0.0)
        require(minimumAbsoluteCurrentNanoAmps.isFinite() && minimumAbsoluteCurrentNanoAmps >= 0.0)
        require(maximumAbsoluteCurrentNanoAmps.isFinite() && maximumAbsoluteCurrentNanoAmps >= minimumAbsoluteCurrentNanoAmps)
    }
}

data class NeuralTemporalSynapticCurrentEvent(
    val tick: Long,
    val simulationTimeMs: Double,
    val synapseId: String,
    val sourceNeuronId: String,
    val targetNeuronId: String,
    val polarity: NeuralPolarity,
    val appliedCurrentNanoAmps: Double,
    val weightNanoAmps: Double,
    val delaySteps: Int,
    /** Non-null when this value is the peak retained over a temporal aggregation window. */
    val aggregationWindowEndTimeMs: Double? = null,
) {
    init {
        require(tick >= 0L)
        require(simulationTimeMs.isFinite() && simulationTimeMs >= 0.0)
        require(synapseId.isNotBlank() && sourceNeuronId.isNotBlank() && targetNeuronId.isNotBlank())
        require(appliedCurrentNanoAmps.isFinite() && appliedCurrentNanoAmps != 0.0)
        require(weightNanoAmps.isFinite() && weightNanoAmps >= 0.0)
        require(delaySteps >= 1)
        require(aggregationWindowEndTimeMs == null ||
            (aggregationWindowEndTimeMs.isFinite() && aggregationWindowEndTimeMs >= simulationTimeMs)
        )
        require(
            (polarity == NeuralPolarity.EXCITATORY && appliedCurrentNanoAmps > 0.0) ||
                (polarity == NeuralPolarity.INHIBITORY && appliedCurrentNanoAmps < 0.0),
        )
    }
}



/**
 * Reconstructs effective consolidated weights at a simulation-time cursor.
 *
 * Only synapses whose retained event chain is continuous from the session baseline
 * are returned. A rolling-buffer gap therefore produces an absent value rather than
 * a plausible-looking but incorrect weight. Eligibility is deliberately not included.
 */
fun NeuralTemporalRecording.synapticWeightsAt(
    simulationTimeMs: Double,
): Map<String, Double> {
    require(simulationTimeMs.isFinite()) { "Playback cursor must be finite." }
    val baseline = synapticWeightBaseline ?: return emptyMap()
    // The buffer does not retain IDs for evicted events. Even a retained chain
    // that appears continuous could hide an evicted round-trip back to baseline.
    if (droppedSynapticWeightEvents > 0L) return emptyMap()
    val weights = LinkedHashMap<String, Double>(baseline.entries.size)
    baseline.entries.forEach { entry -> weights[entry.synapseId] = entry.weightNanoAmps }

    val invalid = HashSet<String>()
    synapticWeightEvents.asSequence()
        .takeWhile { it.simulationTimeMs <= simulationTimeMs }
        .forEach { event ->
            val current = weights[event.synapseId] ?: return@forEach
            if (event.synapseId in invalid) return@forEach
            val expectedDelta = event.newWeightNanoAmps - event.previousWeightNanoAmps
            val tolerance = maxOf(1e-9, kotlin.math.abs(event.previousWeightNanoAmps) * 1e-9)
            if (kotlin.math.abs(current - event.previousWeightNanoAmps) > tolerance ||
                kotlin.math.abs(event.deltaNanoAmps - expectedDelta) > tolerance
            ) {
                invalid += event.synapseId
                weights.remove(event.synapseId)
            } else {
                weights[event.synapseId] = event.newWeightNanoAmps
            }
        }
    return weights
}

/** Latest retained event for each synapse at or before the playback cursor. */
fun NeuralTemporalRecording.latestSynapticWeightEventsAt(
    simulationTimeMs: Double,
): Map<String, NeuralSynapticWeightChangeEvent> {
    require(simulationTimeMs.isFinite()) { "Playback cursor must be finite." }
    val latest = LinkedHashMap<String, NeuralSynapticWeightChangeEvent>()
    synapticWeightEvents.takeWhile { it.simulationTimeMs <= simulationTimeMs }
        .forEach { latest[it.synapseId] = it }
    return latest
}

/** Domain-owned plasticity origin; distinct from synapse polarity. */
enum class NeuralPlasticityMechanism { STDP, HOMEOSTASIS, REWARD_MODULATION }

data class NeuralSynapticWeightBaselineEntry(
    val synapseId: String,
    val weightNanoAmps: Double,
    val polarity: NeuralPolarity,
) {
    init {
        require(synapseId.isNotBlank())
        require(weightNanoAmps.isFinite() && weightNanoAmps >= 0.0)
    }
}

data class NeuralSynapticWeightBaseline(
    val topologyFingerprint: String,
    val simulationTimeMs: Double,
    val tick: Long,
    val entries: List<NeuralSynapticWeightBaselineEntry>,
) {
    init {
        require(topologyFingerprint.isNotBlank())
        require(simulationTimeMs.isFinite() && simulationTimeMs >= 0.0)
        require(tick >= 0L)
        require(entries.map { it.synapseId }.toSet().size == entries.size)
    }
}

data class NeuralSynapticWeightChangeEvent(
    val tick: Long,
    val simulationTimeMs: Double,
    val synapseId: String,
    val previousWeightNanoAmps: Double,
    val newWeightNanoAmps: Double,
    val deltaNanoAmps: Double,
    val mechanism: NeuralPlasticityMechanism,
) {
    init {
        require(tick >= 0L && simulationTimeMs.isFinite() && simulationTimeMs >= 0.0)
        require(synapseId.isNotBlank())
        require(previousWeightNanoAmps.isFinite() && previousWeightNanoAmps >= 0.0)
        require(newWeightNanoAmps.isFinite() && newWeightNanoAmps >= 0.0)
        require(deltaNanoAmps.isFinite())
        require(kotlin.math.abs(deltaNanoAmps - (newWeightNanoAmps - previousWeightNanoAmps)) <=
            maxOf(1e-9, kotlin.math.abs(previousWeightNanoAmps) * 1e-9)
        ) { "Synaptic weight event delta must equal new weight minus previous weight." }
    }
}

data class NeuralEligibilityWindowSnapshot(
    val startTimeMs: Double,
    val endTimeMs: Double,
    val synapseId: String,
    val eligibility: Double,
) {
    init {
        require(startTimeMs.isFinite() && endTimeMs.isFinite() && endTimeMs > startTimeMs)
        require(synapseId.isNotBlank() && eligibility.isFinite())
    }
}
