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

    private data class PendingDelivery(val synapseIndex: Int)

    private val neurons = linkedMapOf<String, NeuronNode>()
    // String IDs remain at API boundaries; the simulation hot path uses stable integer indices.
    private val synapses = linkedMapOf<String, Synapse>()
    private val synapsesByIndex = mutableListOf<Synapse>()
    private val outgoingSynapseIndices = mutableMapOf<String, MutableList<Int>>()
    private val incomingSynapseIndices = mutableMapOf<String, MutableList<Int>>()
    private var synapticCurrents = DoubleArray(16)
    private var synapticDecayFactors = DoubleArray(16)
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
    val synapseCount: Int get() = synapsesByIndex.size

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

        val synapseIndex = synapsesByIndex.size
        ensureSynapseCapacity(synapseIndex + 1)
        synapses[synapse.id] = synapse
        synapsesByIndex += synapse
        outgoingSynapseIndices.getOrPut(synapse.sourceNeuronId) { mutableListOf() }.add(synapseIndex)
        incomingSynapseIndices.getOrPut(synapse.targetNeuronId) { mutableListOf() }.add(synapseIndex)
        synapticCurrents[synapseIndex] = 0.0
        synapticDecayFactors[synapseIndex] = exp(-deltaTimeMs / synapse.decayTimeConstantMs)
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
            var synapticCurrent = 0.0
            incomingSynapseIndices[neuron.id].orEmpty().forEach { synapseIndex ->
                synapticCurrent += synapticCurrents[synapseIndex]
            }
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
                outgoingSynapseIndices[neuron.id].orEmpty().forEach { synapseIndex ->
                    val synapse = synapsesByIndex[synapseIndex]
                    val deliveryTick = nextTick + synapse.delaySteps - 1L
                    pendingDeliveries.getOrPut(deliveryTick) { mutableListOf() }
                        .add(PendingDelivery(synapseIndex))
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
        synapticCurrents.fill(0.0, 0, synapsesByIndex.size)
        pendingDeliveries.clear()
        scheduledStimuli.clear()
        activeStimuli.clear()
        stimulusIds.clear()
        tick = 0L
    }

    private fun deliverArrivalsForCurrentTick() {
        val arrivals = pendingDeliveries.remove(tick).orEmpty()
        arrivals.forEach { delivery ->
            val synapseIndex = delivery.synapseIndex
            synapticCurrents[synapseIndex] +=
                synapsesByIndex[synapseIndex].signedWeightNanoAmps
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
        for (synapseIndex in synapsesByIndex.indices) {
            synapticCurrents[synapseIndex] *= synapticDecayFactors[synapseIndex]
        }
    }

    /** Grows primitive synapse buffers geometrically; additions stay outside the tick hot path. */
    private fun ensureSynapseCapacity(requiredCapacity: Int) {
        if (requiredCapacity <= synapticCurrents.size) return
        var newCapacity = synapticCurrents.size.coerceAtLeast(1)
        while (newCapacity < requiredCapacity) newCapacity *= 2
        synapticCurrents = synapticCurrents.copyOf(newCapacity)
        synapticDecayFactors = synapticDecayFactors.copyOf(newCapacity)
    }

    internal fun snapshot(spikes: List<SpikeEvent>) = NetworkSnapshot(
        tick = tick,
        simulationTimeMs = tick * deltaTimeMs,
        neurons = neurons.values.map { it.neuron.snapshot() },
        spikesThisStep = spikes.toList(),
    )
}
