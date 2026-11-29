package dev.snnsphere.neural

/** Immutable, read-only view of a neuron's externally observable state. */
data class NeuronSnapshot(
    val neuronId: String,
    val membranePotentialMv: Double,
    val refractoryRemainingMs: Double,
    val hasFired: Boolean,
) {
    val isRefractory: Boolean
        get() = refractoryRemainingMs > 0.0
}

/** Result of advancing one neuron by one simulation step. */
data class NeuronStepResult(
    val snapshot: NeuronSnapshot,
    val spikeEmitted: Boolean,
)
