package dev.snnsphere.neural

/** A spike emitted by a neuron at an integer simulation tick. */
data class SpikeEvent(
    val neuronId: String,
    val simulationTimeMs: Double,
    val tick: Long,
)

/** Immutable view of the network after one completed simulation step. */
data class NetworkSnapshot(
    val tick: Long,
    val simulationTimeMs: Double,
    val neurons: List<NeuronSnapshot>,
    val spikesThisStep: List<SpikeEvent>,
) {
    val totalNeuronCount: Int
        get() = neurons.size

    val firingNeuronCount: Int
        get() = spikesThisStep.size
}
