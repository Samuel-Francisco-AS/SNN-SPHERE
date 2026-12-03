package dev.snnsphere.domain

/**
 * Immutable structural projection of one generated neural session.
 *
 * This contract contains anatomy only: it does not expose mutable neural objects,
 * scheduler commands, membrane state, spikes, or live synaptic weights.
 */
class NeuralStructureSnapshot private constructor(
    val topologyProfileId: String?,
    val populationLayoutId: String?,
    val neurons: List<NeuralNeuronDescriptor>,
    val synapses: List<NeuralSynapseDescriptor>,
) {
    val neuronCount: Int get() = neurons.size
    val synapseCount: Int get() = synapses.size

    companion object {
        fun create(
            topologyProfileId: String?,
            populationLayoutId: String?,
            neurons: List<NeuralNeuronDescriptor>,
            synapses: List<NeuralSynapseDescriptor>,
        ): NeuralStructureSnapshot {
            val stableNeurons = neurons.toList()
            val stableSynapses = synapses.toList()
            val neuronIds = stableNeurons.map { it.id }
            require(neuronIds.all(String::isNotBlank)) { "Neuron IDs must not be blank." }
            require(neuronIds.distinct().size == neuronIds.size) { "Neuron IDs must be unique." }
            val synapseIds = stableSynapses.map { it.id }
            require(synapseIds.all(String::isNotBlank)) { "Synapse IDs must not be blank." }
            require(synapseIds.distinct().size == synapseIds.size) { "Synapse IDs must be unique." }
            val knownNeurons = neuronIds.toHashSet()
            stableSynapses.forEach { synapse ->
                require(synapse.sourceNeuronId in knownNeurons) {
                    "Unknown source neuron '${synapse.sourceNeuronId}'."
                }
                require(synapse.targetNeuronId in knownNeurons) {
                    "Unknown target neuron '${synapse.targetNeuronId}'."
                }
            }
            return NeuralStructureSnapshot(
                topologyProfileId = topologyProfileId,
                populationLayoutId = populationLayoutId,
                neurons = stableNeurons,
                synapses = stableSynapses,
            )
        }
    }
}

/** Stable identity and structural role of one neuron. */
data class NeuralNeuronDescriptor(
    val id: String,
    val population: String?,
    val polarity: NeuralPolarity,
)

/** Directed anatomical connection. Weight is the factory-time magnitude, not a live value. */
data class NeuralSynapseDescriptor(
    val id: String,
    val sourceNeuronId: String,
    val targetNeuronId: String,
    val polarity: NeuralPolarity,
    val initialWeightNanoAmps: Double,
    val delaySteps: Int,
) {
    init {
        require(id.isNotBlank())
        require(sourceNeuronId.isNotBlank())
        require(targetNeuronId.isNotBlank())
        require(initialWeightNanoAmps.isFinite() && initialWeightNanoAmps >= 0.0)
        require(delaySteps >= 1)
    }
}

enum class NeuralPolarity { EXCITATORY, INHIBITORY }
