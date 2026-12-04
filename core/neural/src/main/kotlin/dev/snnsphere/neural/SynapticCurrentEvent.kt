package dev.snnsphere.neural

/**
 * One synapse's signed current contribution at the exact integration step where
 * the postsynaptic neuron consumes it. This is not a presynaptic spike event.
 */
data class SynapticCurrentEvent(
    val tick: Long,
    val simulationTimeMs: Double,
    val synapseId: String,
    val sourceNeuronId: String,
    val targetNeuronId: String,
    val polarity: SynapseType,
    val appliedCurrentNanoAmps: Double,
    val weightNanoAmps: Double,
    val delaySteps: Int,
    /** End of the aggregation window when this event represents a retained peak; null for exact single-step events. */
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
            (polarity == SynapseType.EXCITATORY && appliedCurrentNanoAmps > 0.0) ||
                (polarity == SynapseType.INHIBITORY && appliedCurrentNanoAmps < 0.0),
        ) { "Applied current sign must match synapse polarity." }
    }
}

/** Legacy per-contribution test hook; production scheduling uses [SynapticCurrentSampleObserver]. */
fun interface SynapticCurrentObserver {
    fun onCurrentApplied(event: SynapticCurrentEvent)
}


/**
 * Compact per-window peak of each synapse's actual applied current.
 *
 * The parallel arrays are indexed by stable network synapse index. eventTicks/eventTimesMs
 * identify when each retained peak was actually consumed by postsynaptic integration;
 * tick/simulationTimeMs identify the end of the aggregation window. The network reuses
 * primitive arrays and emits one callback per window, never one object/callback per synapse.
 */
data class SynapticCurrentSample(
    val tick: Long,
    val simulationTimeMs: Double,
    val synapseIndices: IntArray,
    val appliedCurrentNanoAmps: DoubleArray,
    val weightNanoAmps: DoubleArray,
    val entryCount: Int = synapseIndices.size,
    val eventTicks: LongArray = LongArray(synapseIndices.size) { tick },
    val eventTimesMs: DoubleArray = DoubleArray(synapseIndices.size) { simulationTimeMs },
) {
    init {
        require(tick >= 0L && simulationTimeMs.isFinite() && simulationTimeMs >= 0.0)
        require(entryCount in 0..synapseIndices.size)
        require(synapseIndices.size == appliedCurrentNanoAmps.size)
        require(synapseIndices.size == weightNanoAmps.size)
        require(synapseIndices.size == eventTicks.size)
        require(synapseIndices.size == eventTimesMs.size)
        require((0 until entryCount).all { eventTicks[it] >= 0L && eventTimesMs[it].isFinite() && eventTimesMs[it] >= 0.0 })
    }

    val size: Int get() = entryCount
}

/** One callback per aggregation window, rather than one callback per active synapse. */
fun interface SynapticCurrentSampleObserver {
    fun onCurrentSample(sample: SynapticCurrentSample)
}
