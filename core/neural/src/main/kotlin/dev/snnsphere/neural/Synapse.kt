package dev.snnsphere.neural

/**
 * Directed current-based connection from sourceNeuronId to targetNeuronId.
 * Weight is a non-negative magnitude in nA; type determines its sign.
 * A spike arrival adds the signed weight to this synapse's current, which decays exponentially.
 */
data class Synapse(
    val id: String,
    val sourceNeuronId: String,
    val targetNeuronId: String,
    val type: SynapseType,
    val weightNanoAmps: Double,
    val delaySteps: Int = 1,
    val decayTimeConstantMs: Double = 5.0,
) {
    init {
        require(id.isNotBlank()) { "Synapse id must not be blank." }
        require(sourceNeuronId.isNotBlank()) { "Source neuron id must not be blank." }
        require(targetNeuronId.isNotBlank()) { "Target neuron id must not be blank." }
        require(sourceNeuronId != targetNeuronId) { "Self-connections are not supported in this version." }
        require(weightNanoAmps.isFinite() && weightNanoAmps >= 0.0) {
            "Synaptic weight must be finite and non-negative; type defines its sign."
        }
        require(delaySteps >= 1) { "Synaptic delay must be at least one simulation step." }
        require(decayTimeConstantMs.isFinite() && decayTimeConstantMs > 0.0) {
            "Synaptic decay time constant must be finite and greater than zero."
        }
    }

    val signedWeightNanoAmps: Double
        get() = when (type) {
            SynapseType.EXCITATORY -> weightNanoAmps
            SynapseType.INHIBITORY -> -weightNanoAmps
        }
}
