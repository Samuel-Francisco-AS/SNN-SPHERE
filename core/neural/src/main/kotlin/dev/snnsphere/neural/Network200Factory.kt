package dev.snnsphere.neural

import kotlin.random.Random

enum class NeuronPolarity { EXCITATORY, INHIBITORY }

/** Reproducible 200-neuron reference network and its presynaptic cell classes. */
data class Network200(
    val network: SpikingNeuralNetwork,
    val neuronPolarities: Map<String, NeuronPolarity>,
    val topologySeed: Long,
) {
    val neuronCount: Int get() = network.neuronCount
    val synapseCount: Int get() = network.synapseCount
}

/**
 * Builds a sparse directed random network. The default population is 80% excitatory
 * and 20% inhibitory; outgoing synapse polarity follows the source neuron's class.
 * This is an engineering baseline, not a biologically validated microcircuit.
 */
object Network200Factory {
    const val DEFAULT_NEURON_COUNT: Int = 200

    fun create(
        seed: Long,
        deltaTimeMs: Double = 1.0,
        neuronCount: Int = DEFAULT_NEURON_COUNT,
        excitatoryFraction: Double = 0.8,
        connectionProbability: Double = 0.08,
        synapseWeightNanoAmps: Double = 1.5,
        synapseDelaySteps: Int = 1,
        synapseDecayTimeConstantMs: Double = 5.0,
    ): Network200 {
        require(neuronCount >= 2) { "At least two neurons are required." }
        require(excitatoryFraction.isFinite() && excitatoryFraction in 0.0..1.0) {
            "Excitatory fraction must be between zero and one."
        }
        require(connectionProbability.isFinite() && connectionProbability in 0.0..1.0) {
            "Connection probability must be between zero and one."
        }
        require(synapseWeightNanoAmps.isFinite() && synapseWeightNanoAmps >= 0.0) {
            "Synapse weight must be finite and non-negative."
        }

        val random = Random(seed)
        val excitatoryCount = (neuronCount * excitatoryFraction).toInt()
        val polarities = (0 until neuronCount).associate { index ->
            neuronId(index) to if (index < excitatoryCount) {
                NeuronPolarity.EXCITATORY
            } else {
                NeuronPolarity.INHIBITORY
            }
        }.entries.shuffled(random).associate { it.toPair() }

        val network = SpikingNeuralNetwork(deltaTimeMs = deltaTimeMs)
        repeat(neuronCount) { index -> network.addNeuron(LifNeuron(neuronId(index))) }

        var synapseIndex = 0
        polarities.forEach { (sourceId, polarity) ->
            repeat(neuronCount) { targetIndex ->
                val targetId = neuronId(targetIndex)
                if (sourceId != targetId && random.nextDouble() < connectionProbability) {
                    network.addSynapse(
                        Synapse(
                            id = "syn-${synapseIndex++}",
                            sourceNeuronId = sourceId,
                            targetNeuronId = targetId,
                            type = if (polarity == NeuronPolarity.EXCITATORY) {
                                SynapseType.EXCITATORY
                            } else {
                                SynapseType.INHIBITORY
                            },
                            weightNanoAmps = synapseWeightNanoAmps,
                            delaySteps = synapseDelaySteps,
                            decayTimeConstantMs = synapseDecayTimeConstantMs,
                        ),
                    )
                }
            }
        }

        return Network200(network, polarities, seed)
    }

    private fun neuronId(index: Int): String = "neuron-%03d".format(index)
}
