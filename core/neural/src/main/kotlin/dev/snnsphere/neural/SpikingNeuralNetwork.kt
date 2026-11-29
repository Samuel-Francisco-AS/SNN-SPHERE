package dev.snnsphere.neural

import kotlin.math.exp

/**
 * Fixed-step, current-based spiking neural network.
 *
 * Each synapse keeps an exponentially decaying current trace. New spikes are
 * scheduled no earlier than the next tick, avoiding order-dependent propagation.
 * Optional seeded background activity and scheduled external stimuli are combined
 * with per-step external currents and synaptic currents.
 *
 * This class is single-thread confined. A scheduler/dispatcher belongs outside it.
 */
class SpikingNeuralNetwork(
    val deltaTimeMs: Double = 1.0,
    private val spontaneousActivityGenerator: SpontaneousActivityGenerator? = null,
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
    private val synapticDecayFactors = mutableMapOf<String, Double>()
    private val pendingDeliveries = sortedMapOf<Long, MutableList<PendingDelivery>>()
    private val scheduledStimuli = sortedMapOf<Long, MutableList<ExternalStimulus>>()
    private val activeStimuli = mutableListOf<ExternalStimulus>()
    private val stimulusIds = mutableSetOf<String>()

    var tick: Long = 0L
        private set

    init {
        require(deltaTimeMs.isFinite() && deltaTimeMs > 0.0) {
            "Network time step must be finite and greater than zero."
        }
    }

    val neuronCount: Int get() = neurons.size
    val synapseCount: Int get() = synapses.size

    /** Returns whether this network contains the given neuron id. */
    fun containsNeuron(neuronId: String): Boolean = neurons.containsKey(neuronId)

    fun addNeuron(neuron: LifNeuron, baselineCurrentNanoAmps: Double = 0.0) {
        require(baselineCurrentNanoAmps.isFinite()) { "Baseline current must be finite." }
        require(!neurons.containsKey(neuron.id)) {
            "A neuron with id '${neuron.id}' already exists."
        }
        neurons[neuron.id] = NeuronNode(neuron, baselineCurrentNanoAmps)
    }

    fun addSynapse(synapse: Synapse) {
        require(!synapses.containsKey(synapse.id)) {
            "A synapse with id '${synapse.id}' already exists."
        }
        require(neurons.containsKey(synapse.sourceNeuronId)) {
            "Unknown source neuron '${synapse.sourceNeuronId}'."
        }
        require(neurons.containsKey(synapse.targetNeuronId)) {
            "Unknown target neuron '${synapse.targetNeuronId}'."
        }

        synapses[synapse.id] = synapse
        outgoingSynapses.getOrPut(synapse.sourceNeuronId) { mutableListOf() }.add(synapse)
        incomingSynapses.getOrPut(synapse.targetNeuronId) { mutableListOf() }.add(synapse)
        synapticCurrents[synapse.id] = 0.0
        synapticDecayFactors[synapse.id] = exp(-deltaTimeMs / synapse.decayTimeConstantMs)
    }

    /** Schedules a stimulus. Its first active tick cannot be earlier than the current tick. */
    fun scheduleStimulus(stimulus: ExternalStimulus) {
        require(stimulus.startTick >= tick) {
            "Stimulus cannot be scheduled in the past (current tick: $tick)."
        }
        stimulus.targetNeuronIds.forEach { neuronId ->
            require(neurons.containsKey(neuronId)) {
                "Unknown target neuron '$neuronId' in stimulus '${stimulus.id}'."
            }
        }
        require(stimulusIds.add(stimulus.id)) {
            "A stimulus with id '${stimulus.id}' has already been scheduled."
        }
        scheduledStimuli.getOrPut(stimulus.startTick) { mutableListOf() }.add(stimulus)
    }

    /**
     * Advances exactly one fixed simulation step.
     * externalCurrentsNanoAmps supplies immediate one-step currents by neuron id.
     */
    fun step(
        externalCurrentsNanoAmps: Map<String, Double> = emptyMap(),
    ): NetworkSnapshot {
        val spikes = advanceStep(externalCurrentsNanoAmps)
        return snapshot(spikes)
    }

    /**
     * Advances the network without materializing a full neuron snapshot.
     * The scheduler uses this hot-path API and publishes snapshots only at observation
     * boundaries. The public [step] method retains its complete snapshot contract.
     */
    internal fun advanceStep(
        externalCurrentsNanoAmps: Map<String, Double> = emptyMap(),
        profile: NeuralStepProfile? = null,
    ): List<SpikeEvent> {
        externalCurrentsNanoAmps.forEach { (neuronId, current) ->
            require(neurons.containsKey(neuronId)) {
                "Unknown neuron '$neuronId' in external input."
            }
            require(current.isFinite()) {
                "External current for '$neuronId' must be finite."
            }
        }

        var phaseStartedAt = if (profile != null) System.nanoTime() else 0L
        deliverArrivalsForCurrentTick()
        activateStimuliForCurrentTick()
        if (profile != null) {
            profile.deliveryAndActivationNanos += System.nanoTime() - phaseStartedAt
            phaseStartedAt = System.nanoTime()
        }

        val spontaneousCurrents = spontaneousActivityGenerator?.generate(
            neuronIds = neurons.keys,
            deltaTimeMs = deltaTimeMs,
        ).orEmpty()
        if (profile != null) {
            profile.spontaneousGenerationNanos += System.nanoTime() - phaseStartedAt
            phaseStartedAt = System.nanoTime()
        }
        val scheduledCurrents = aggregateStimulusCurrents()
        if (profile != null) {
            profile.stimulusAggregationNanos += System.nanoTime() - phaseStartedAt
            phaseStartedAt = System.nanoTime()
        }
        val spikes = mutableListOf<SpikeEvent>()
        val nextTick = tick + 1L
        val currentTimeMs = tick * deltaTimeMs

        neurons.values.forEach { node ->
            val neuron = node.neuron
            val synapticCurrent = incomingSynapses[neuron.id].orEmpty()
                .sumOf { synapticCurrents.getValue(it.id) }
            val totalCurrent = node.baselineCurrentNanoAmps +
                (externalCurrentsNanoAmps[neuron.id] ?: 0.0) +
                (spontaneousCurrents[neuron.id] ?: 0.0) +
                (scheduledCurrents[neuron.id] ?: 0.0) +
                synapticCurrent

            val spikeEmitted = neuron.advanceAndReportSpike(deltaTimeMs, totalCurrent)
            if (spikeEmitted) {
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

        if (profile != null) {
            profile.neuronIntegrationNanos += System.nanoTime() - phaseStartedAt
            phaseStartedAt = System.nanoTime()
        }
        decaySynapticCurrents()
        if (profile != null) {
            profile.synapseDecayNanos += System.nanoTime() - phaseStartedAt
            phaseStartedAt = System.nanoTime()
        }
        activeStimuli.removeAll { it.endTickExclusive <= nextTick }
        if (profile != null) profile.cleanupNanos += System.nanoTime() - phaseStartedAt
        tick = nextTick
        return spikes
    }

    fun snapshot(): NetworkSnapshot = snapshot(emptyList())

    /** Resets neural state, queues, stimuli and simulation time; RNG sequence is not rewound. */
    fun reset() {
        neurons.values.forEach { it.neuron.reset() }
        synapses.keys.forEach { synapticCurrents[it] = 0.0 }
        pendingDeliveries.clear()
        scheduledStimuli.clear()
        activeStimuli.clear()
        stimulusIds.clear()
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

    private fun activateStimuliForCurrentTick() {
        activeStimuli += scheduledStimuli.remove(tick).orEmpty()
    }

    private fun aggregateStimulusCurrents(): Map<String, Double> = buildMap {
        activeStimuli.forEach { stimulus ->
            stimulus.targetNeuronIds.forEach { neuronId ->
                val combined = (get(neuronId) ?: 0.0) + stimulus.currentNanoAmps
                require(combined.isFinite()) {
                    "Combined scheduled stimulus current for '$neuronId' is not finite."
                }
                put(neuronId, combined)
            }
        }
    }

    private fun decaySynapticCurrents() {
        synapticDecayFactors.forEach { (synapseId, decayFactor) ->
            synapticCurrents[synapseId] = synapticCurrents.getValue(synapseId) * decayFactor
        }
    }

    internal fun snapshot(spikes: List<SpikeEvent>) = NetworkSnapshot(
        tick = tick,
        simulationTimeMs = tick * deltaTimeMs,
        neurons = neurons.values.map { it.neuron.snapshot() },
        spikesThisStep = spikes.toList(),
    )
}
