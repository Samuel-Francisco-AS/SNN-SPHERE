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

/** Optional tap invoked only when a non-zero synaptic contribution is consumed. */
fun interface SynapticCurrentObserver {
    fun onCurrentApplied(event: SynapticCurrentEvent)
}
