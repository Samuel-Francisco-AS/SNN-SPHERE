package dev.snnsphere.neural

import kotlin.math.exp

/**
 * Fixed-step, current-based spiking neural network.
 *
 * Each synapse keeps an exponentially decaying current trace. A presynaptic spike adds
 * a signed current pulse after the configured integer-step delay. Excitatory synapses
 * add depolarizing current; inhibitory synapses subtract current.
 *
 * New spikes are scheduled no earlier than the next tick, avoiding order-dependent
 * same-step propagation. Results are deterministic for fixed topology and inputs.
 *
 * This class is single-thread confined. A scheduler/dispatcher belongs outside it.
 */
class SpikingNeuralNetwork(
    val deltaTimeMs: Double = 1.0,
) {
    private data class NeuronNode(
        val neuron: LifNeuron,
        val baselineCurrentNanoAmps: Double,
    )

    private data class PendingDelivery(val synapseId: String)

    private val neurons = linkedMapOf<String, NeuronNode>()
    private val synapses = linkedMapOf<String, Synapse>()
    private val outgoingSynapses = mutableMapOf<String, MutableList<Synapse>>()
    private val incomingSynapses = mutableMapOf<String, MutableList<Synapse>>()
    private val synapticCurrents = mutableMapOf<String, Double>()
    private val pendingDeliveries = sortedMapOf<Long, MutableList<PendingDelivery>>()

    var tick: Long = 0L
        private set

    init {
        require(deltaTimeMs.isFinite() && deltaTimeMs > 0.0) {
            "Network time step must be finite and greater than zero."
        }
    }

    val neuronCount: Int get() = neurons.size
    val synapseCount: Int get() = synapses.size

    fun addNeuron(neuron: LifNeuron, baselineCurrentNanoAmps: Double = 0.0) {
        require(baselineCurrentNanoAmps.isFinite()) { "Baseline current must be finite." }
        require(!neurons.containsKey(neuron.id)) {
            "A neuron with id '" + neuron.id + "' already exists."
        }
        neurons[neuron.id] = NeuronNode(neuron, baselineCurrentNanoAmps)
    }

    fun addSynapse(synapse: Synapse) {
        require(!synapses.containsKey(synapse.id)) {
            "A synapse with id '" + synapse.id + "' already exists."
        }
        require(neurons.containsKey(synapse.sourceNeuronId)) {
            "Unknown source neuron '" + synapse.sourceNeuronId + "'."
        }
        require(neurons.containsKey(synapse.targetNeuronId)) {
            "Unknown target neuron '" + synapse.targetNeuronId + "'."
        }

        synapses[synapse.id] = synapse
        outgoingSynapses.getOrPut(synapse.sourceNeuronId) { mutableListOf() }.add(synapse)
        incomingSynapses.getOrPut(synapse.targetNeuronId) { mutableListOf() }.add(synapse)
        synapticCurrents[synapse.id] = 0.0
    }

    /**
     * Advances exactly one fixed simulation step.
     * externalCurrentsNanoAmps maps neuron ids to input current for this step.
     */
    fun step(
        externalCurrentsNanoAmps: Map<String, Double> = emptyMap(),
    ): NetworkSnapshot {
        externalCurrentsNanoAmps.forEach { (neuronId, current) ->
            require(neurons.containsKey(neuronId)) {
                "Unknown neuron '" + neuronId + "' in external input."
            }
            require(current.isFinite()) {
                "External current for '" + neuronId + "' must be finite."
            }
        }

        deliverArrivalsForCurrentTick()

        val spikes = mutableListOf<SpikeEvent>()
        val nextTick = tick + 1L
        val currentTimeMs = tick * deltaTimeMs

        neurons.values.forEach { node ->
            val neuron = node.neuron
            val synapticCurrent = incomingSynapses[neuron.id].orEmpty()
                .sumOf { synapticCurrents.getValue(it.id) }
            val externalCurrent = externalCurrentsNanoAmps[neuron.id] ?: 0.0
            val totalCurrent =
                node.baselineCurrentNanoAmps + externalCurrent + synapticCurrent

            val result = neuron.step(deltaTimeMs, totalCurrent)
            if (result.spikeEmitted) {
                spikes += SpikeEvent(
                    neuronId = neuron.id,
                    simulationTimeMs = currentTimeMs + deltaTimeMs,
                    tick = nextTick,
                )
                outgoingSynapses[neuron.id].orEmpty().forEach { synapse ->
                    val deliveryTick = nextTick + synapse.delaySteps - 1L
                    pendingDeliveries.getOrPut(deliveryTick) { mutableListOf() }
                        .add(PendingDelivery(synapse.id))
                }
            }
        }

        decaySynapticCurrents()
        tick = nextTick
        return snapshot(spikes)
    }

    fun snapshot(): NetworkSnapshot = snapshot(emptyList())

    /** Resets neurons, synaptic traces, pending deliveries and simulation time. */
    fun reset() {
        neurons.values.forEach { it.neuron.reset() }
        synapses.keys.forEach { synapticCurrents[it] = 0.0 }
        pendingDeliveries.clear()
        tick = 0L
    }

    private fun deliverArrivalsForCurrentTick() {
        val arrivals = pendingDeliveries.remove(tick).orEmpty()
        arrivals.forEach { delivery ->
            val synapse = synapses.getValue(delivery.synapseId)
            synapticCurrents[synapse.id] =
                synapticCurrents.getValue(synapse.id) + synapse.signedWeightNanoAmps
        }
    }

    private fun decaySynapticCurrents() {
        synapses.values.forEach { synapse ->
            val decay = exp(-deltaTimeMs / synapse.decayTimeConstantMs)
            synapticCurrents[synapse.id] = synapticCurrents.getValue(synapse.id) * decay
        }
    }

    private fun snapshot(spikes: List<SpikeEvent>) = NetworkSnapshot(
        tick = tick,
        simulationTimeMs = tick * deltaTimeMs,
        neurons = neurons.values.map { it.neuron.snapshot() },
        spikesThisStep = spikes.toList(),
    )
}
