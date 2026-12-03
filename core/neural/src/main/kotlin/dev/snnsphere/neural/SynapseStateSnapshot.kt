package dev.snnsphere.neural

/**
 * Immutable, read-only view of a synapse's current effective weight.
 *
 * The magnitude is always non-negative; synapse polarity determines the signed value.
 * Updating a weight is intentionally owned by [SpikingNeuralNetwork].
 */
data class SynapseStateSnapshot(
    val synapseId: String,
    val weightNanoAmps: Double,
    val signedWeightNanoAmps: Double,
)
