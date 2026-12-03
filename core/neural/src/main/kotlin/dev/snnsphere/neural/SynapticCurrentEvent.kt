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
) {
    init {
        require(tick >= 0L)
        require(simulationTimeMs.isFinite() && simulationTimeMs >= 0.0)
        require(synapseId.isNotBlank() && sourceNeuronId.isNotBlank() && targetNeuronId.isNotBlank())
        require(appliedCurrentNanoAmps.isFinite() && appliedCurrentNanoAmps != 0.0)
        require(weightNanoAmps.isFinite() && weightNanoAmps >= 0.0)
        require(delaySteps >= 1)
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
 * Compact sample of all non-zero synaptic contributions observed at one integration tick.
 * Arrays are parallel and indexed by stable network synapse index; no per-contribution
 * objects or callbacks are created in the integration loop.
 */
data class SynapticCurrentSample(
    val tick: Long,
    val simulationTimeMs: Double,
    val synapseIndices: IntArray,
    val appliedCurrentNanoAmps: DoubleArray,
    val weightNanoAmps: DoubleArray,
    val entryCount: Int = synapseIndices.size,
) {
    init {
        require(tick >= 0L && simulationTimeMs.isFinite() && simulationTimeMs >= 0.0)
        require(entryCount in 0..synapseIndices.size)
        require(synapseIndices.size == appliedCurrentNanoAmps.size)
        require(synapseIndices.size == weightNanoAmps.size)
    }

    val size: Int get() = entryCount
}

/** One callback per sampled tick, rather than one callback per active synapse. */
fun interface SynapticCurrentSampleObserver {
    fun onCurrentSample(sample: SynapticCurrentSample)
}
