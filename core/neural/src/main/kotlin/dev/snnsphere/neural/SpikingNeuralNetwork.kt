package dev.snnsphere.neural

import kotlin.math.exp
import kotlin.math.expm1
import kotlin.math.abs

/** Recording-only floor: smaller exponential tails are numerically negligible for observability. */
private const val MIN_RECORDED_SYNAPTIC_CURRENT_NANO_AMPS = 1e-12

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
    private val stdpConfig: StdpConfig? = null,
    private val homeostasisConfig: HomeostasisConfig? = null,
    private val rewardModulationConfig: RewardModulationConfig? = null,
) {
    private data class NeuronNode(
        val neuron: LifNeuron,
        val baselineCurrentNanoAmps: Double,
        val fullStepDecayFactor: Double,
        val outgoingSynapseIndices: MutableList<Int> = mutableListOf(),
        val incomingSynapseIndices: MutableList<Int> = mutableListOf(),
    )

    private data class PendingDelivery(val synapseIndex: Int)

    private data class IndexedStimulus(
        val targetNeuronIndices: IntArray,
        val currentNanoAmps: Double,
        val endTickExclusive: Long,
    )

    private val neurons = linkedMapOf<String, NeuronNode>()
    private val neuronIndicesById = mutableMapOf<String, Int>()
    private val neuronNodes = mutableListOf<NeuronNode>()
    private val neuronIdsInOrder = mutableListOf<String>()
    private var externalCurrentBuffer = DoubleArray(16)
    private var spontaneousCurrentBuffer = DoubleArray(16)
    private var scheduledCurrentBuffer = DoubleArray(16)
    private var postsynapticTraces = DoubleArray(16)
    private var firingRateTracesHz = DoubleArray(16)
    private var homeostasisStepsSinceUpdate = 0L
    private val homeostasisDecayFactor =
        homeostasisConfig?.let { exp(-deltaTimeMs / it.rateTimeConstantMs) } ?: 1.0
    private val presynapticTraceDecayFactor =
        stdpConfig?.let { exp(-deltaTimeMs / it.tauPlusMs) } ?: 1.0
    private val postsynapticTraceDecayFactor =
        stdpConfig?.let { exp(-deltaTimeMs / it.tauMinusMs) } ?: 1.0

    // String IDs remain at API boundaries; the simulation hot path uses stable integer indices.
    private val synapseIds = mutableSetOf<String>()
    private val synapseIndicesById = mutableMapOf<String, Int>()
    private val synapsesByIndex = mutableListOf<Synapse>()
    private var synapticWeights = DoubleArray(16)
    private var presynapticTraces = DoubleArray(16)
    private var lastPreSpikeTicks = LongArray(16) { -1L }
    private var lastPostSpikeTicks = LongArray(16) { -1L }
    private var pairedPreSpikeTicks = LongArray(16) { -1L }
    private var pairedPostSpikeTicks = LongArray(16) { -1L }
    private var rewardPresynapticTraces = DoubleArray(16)
    private var rewardPostsynapticTraces = DoubleArray(16)
    private var eligibilityTraces = DoubleArray(16)
    private var synapseTargetNeuronIndices = IntArray(16)
    private var synapticCurrents = DoubleArray(16)
    private var synapticDecayFactors = DoubleArray(16)
    private var sampledSynapseIndices = IntArray(16)
    private var sampledCurrentValues = DoubleArray(16)
    private var sampledWeightValues = DoubleArray(16)
    private var sampledPeakTicks = LongArray(16)
    private var sampledPeakTimesMs = DoubleArray(16)
    private var sampledSynapsePositionByIndex = IntArray(16) { -1 }
    private var sampledSynapseCount = 0
    private val pendingDeliveries = sortedMapOf<Long, MutableList<PendingDelivery>>()
    private var stdpPreArrivalsThisTick = IntArray(16)
    private var stdpPreArrivalCount = 0
    private val rewardPreArrivalsThisTick = mutableListOf<Int>()
    private val scheduledStimuli = sortedMapOf<Long, MutableList<IndexedStimulus>>()
    private val activeStimuli = mutableListOf<IndexedStimulus>()
    private val stimulusIds = mutableSetOf<String>()

    /**
     * Optional test-only event tap. Null in production; when absent, call sites
     * take only a branch and create no diagnostic event or callback.
     */
    internal var stdpEventObserver: StdpEventObserver? = null

    /** Optional primitive observer; null means no recording work on weight mutations. */
    internal var synapticPlasticityObserver: SynapticPlasticityObserver? = null

    var tick: Long = 0L
        private set

    private val minimumAllowedWeightNanoAmps = maxOf(
        homeostasisConfig?.minimumWeightNanoAmps ?: 0.0,
        rewardModulationConfig?.minimumWeightNanoAmps ?: 0.0,
    )
    private val maximumAllowedWeightNanoAmps = minOf(
        stdpConfig?.maximumWeightNanoAmps ?: Double.MAX_VALUE,
        homeostasisConfig?.maximumWeightNanoAmps ?: Double.MAX_VALUE,
        rewardModulationConfig?.maximumWeightNanoAmps ?: Double.MAX_VALUE,
    )

    init {
        require(deltaTimeMs.isFinite() && deltaTimeMs > 0.0) {
            "Network time step must be finite and greater than zero."
        }
        require(minimumAllowedWeightNanoAmps < maximumAllowedWeightNanoAmps) {
            "Homeostasis minimum weight must be below the effective maximum weight."
        }
    }

    val neuronCount: Int get() = neuronNodes.size
    val synapseCount: Int get() = synapsesByIndex.size

    /**
     * Starts an opt-in bounded plasticity capture. The returned baseline is the effective
     * weight state at this exact lifecycle boundary; capture remains single-thread confined.
     */
    fun beginSynapticPlasticityCapture(maxEvents: Int = 20_000): SynapticPlasticityCapture {
        require(synapticPlasticityObserver == null) { "Plasticity capture is already active." }
        val descriptors = synapsesByIndex.toList()
        val fingerprint = LearnedStateIntegrity.topologyFingerprint(neuronIdsInOrder, descriptors)
        val baseline = SynapticWeightBaseline(
            topologyFingerprint = fingerprint,
            simulationTimeMs = tick * deltaTimeMs,
            tick = tick,
            entries = descriptors.mapIndexed { index, synapse ->
                SynapticWeightBaselineEntry(
                    synapseId = synapse.id,
                    weightNanoAmps = synapticWeights[index],
                    polarity = synapse.type,
                )
            },
        )
        val buffer = SynapticPlasticityEventBuffer(maxEvents)
        synapticPlasticityObserver = buffer
        return SynapticPlasticityCapture(baseline, descriptors, buffer) {
            if (synapticPlasticityObserver === buffer) synapticPlasticityObserver = null
        }
    }

    /** Immutable topology metadata, requested only at recording lifecycle boundaries. */
    fun synapseDescriptors(): List<Synapse> = synapsesByIndex.toList()

    /** Immutable eligibility inspection; reward signals never enter neural current buffers. */
    fun eligibilityState(synapseId: String): EligibilityTraceSnapshot {
        val index = synapseIndicesById[synapseId]
            ?: throw IllegalArgumentException("Unknown synapse '$synapseId'.")
        return EligibilityTraceSnapshot(synapseId, eligibilityTraces[index])
    }

    /**
     * Materializes non-zero eligibility traces at a recording boundary.
     * This is intentionally called by the scheduler at observation cadence, never per synapse tick.
     */
    fun eligibilityWindowSnapshot(
        startTimeMs: Double,
        endTimeMs: Double = tick * deltaTimeMs,
    ): List<EligibilityWindowSnapshot> {
        require(startTimeMs.isFinite() && endTimeMs.isFinite() && endTimeMs >= startTimeMs)
        return synapsesByIndex.mapIndexedNotNull { index, synapse ->
            val value = eligibilityTraces[index]
            if (value == 0.0) null else EligibilityWindowSnapshot(
                startTimeMs = startTimeMs,
                endTimeMs = endTimeMs,
                synapseId = synapse.id,
                eligibility = value,
            )
        }
    }

    /** Applies an evaluative signal to accumulated synaptic eligibility. */
    fun applyReward(signal: RewardSignal): RewardApplicationResult {
        val config = rewardModulationConfig
            ?: throw IllegalStateException("Reward modulation is not enabled for this network.")
        var modified = 0
        var totalDelta = 0.0
        for (index in synapsesByIndex.indices) {
            val synapse = synapsesByIndex[index]
            val eligibility = eligibilityTraces[index]
            if (synapse.type != SynapseType.EXCITATORY || eligibility == 0.0 || signal.value == 0.0) continue
            val requestedDelta = (config.learningRateNanoAmps * signal.value * eligibility)
                .coerceIn(-config.maximumWeightChangePerRewardNanoAmps, config.maximumWeightChangePerRewardNanoAmps)
            val previous = synapticWeights[index]
            val updated = (previous + requestedDelta).coerceIn(
                minimumAllowedWeightNanoAmps,
                minOf(maximumAllowedWeightNanoAmps, config.maximumWeightNanoAmps),
            )
            val actualDelta = updated - previous
            if (actualDelta != 0.0) {
                writePlasticWeight(index, updated, PlasticityMechanism.REWARD_MODULATION)
                modified++
                totalDelta += actualDelta
            }
        }
        return RewardApplicationResult(signal.value, modified, totalDelta)
    }

    /**
     * Exports consolidated synaptic weights with a versioned topology fingerprint and checksum.
     * Transient simulation state and short-lived learning traces are deliberately omitted.
     */
    fun exportLearnedState(): LearnedNetworkState {
        val weights = synapsesByIndex.map { synapse ->
            LearnedSynapseWeight(synapse.id, synapticWeights[synapseIndicesById.getValue(synapse.id)])
        }.sortedBy { it.synapseId }
        val fingerprint = LearnedStateIntegrity.topologyFingerprint(neuronIdsInOrder, synapsesByIndex)
        val checksum = LearnedStateIntegrity.integrityHash(
            LearnedStateIntegrity.CURRENT_FORMAT_VERSION,
            fingerprint,
            weights,
        )
        return LearnedNetworkState(
            formatVersion = LearnedStateIntegrity.CURRENT_FORMAT_VERSION,
            topologyFingerprint = fingerprint,
            synapseWeights = weights,
            integritySha256 = checksum,
        )
    }

    /**
     * Restores learned weights atomically after validating format, topology, identity,
     * numeric bounds and SHA-256 integrity. No partial mutation occurs on invalid input.
     */
    fun restoreLearnedState(state: LearnedNetworkState) {
        require(state.formatVersion == LearnedStateIntegrity.CURRENT_FORMAT_VERSION) {
            "Unsupported learned-state format version: ${state.formatVersion}."
        }
        val expectedTopology = LearnedStateIntegrity.topologyFingerprint(neuronIdsInOrder, synapsesByIndex)
        require(state.topologyFingerprint == expectedTopology) {
            "Learned state belongs to a different neural topology."
        }
        require(state.synapseWeights.size == synapsesByIndex.size) {
            "Learned state synapse count does not match the current topology."
        }
        require(state.integritySha256 == LearnedStateIntegrity.integrityHash(
            state.formatVersion,
            state.topologyFingerprint,
            state.synapseWeights,
        )) {
            "Learned state integrity check failed."
        }

        val restoredWeights = synapticWeights.copyOf()
        val restoredIds = HashSet<String>(state.synapseWeights.size)
        state.synapseWeights.forEach { entry ->
            require(restoredIds.add(entry.synapseId)) {
                "Learned state contains duplicate synapse '${entry.synapseId}'."
            }
            val index = synapseIndicesById[entry.synapseId]
                ?: throw IllegalArgumentException("Learned state contains unknown synapse '${entry.synapseId}'.")
            require(
                entry.weightNanoAmps.isFinite() &&
                    entry.weightNanoAmps >= minimumAllowedWeightNanoAmps &&
                    entry.weightNanoAmps <= maximumAllowedWeightNanoAmps,
            ) {
                "Restored weight for '${entry.synapseId}' is outside the configured bounds."
            }
            restoredWeights[index] = entry.weightNanoAmps
        }
        require(restoredIds.size == synapsesByIndex.size) {
            "Learned state does not contain every synapse."
        }

        for (index in synapsesByIndex.indices) {
            synapticWeights[index] = restoredWeights[index]
        }
    }

    /**
     * Returns an immutable view of the current magnitude of a synaptic weight.
     * Mutable storage remains private to this network.
     */
    fun synapseState(synapseId: String): SynapseStateSnapshot {
        val synapseIndex = synapseIndicesById[synapseId]
            ?: throw IllegalArgumentException("Unknown synapse '$synapseId'.")
        val synapse = synapsesByIndex[synapseIndex]
        val weight = synapticWeights[synapseIndex]
        return SynapseStateSnapshot(
            synapseId = synapse.id,
            weightNanoAmps = weight,
            signedWeightNanoAmps = when (synapse.type) {
                SynapseType.EXCITATORY -> weight
                SynapseType.INHIBITORY -> -weight
            },
        )
    }

    /**
     * Updates one synaptic weight without exposing the mutable buffer.
     * Internal visibility reserves mutation for neural learning mechanisms.
     */
    internal fun updateSynapticWeight(synapseId: String, weightNanoAmps: Double) {
        require(
            weightNanoAmps.isFinite() &&
                weightNanoAmps >= minimumAllowedWeightNanoAmps &&
                weightNanoAmps <= maximumAllowedWeightNanoAmps,
        ) {
            "Synaptic weight must be finite and within the configured bounds."
        }
        val synapseIndex = synapseIndicesById[synapseId]
            ?: throw IllegalArgumentException("Unknown synapse '$synapseId'.")
        require(stdpConfig == null || weightNanoAmps <= stdpConfig.maximumWeightNanoAmps) {
            "Synaptic weight cannot exceed the configured STDP maximum."
        }
        synapticWeights[synapseIndex] = weightNanoAmps
    }

    private fun writePlasticWeight(index: Int, updated: Double, mechanism: PlasticityMechanism) {
        val previous = synapticWeights[index]
        if (previous == updated) return
        synapticWeights[index] = updated
        synapticPlasticityObserver?.onWeightChanged(
            tick = tick,
            simulationTimeMs = tick * deltaTimeMs,
            synapseIndex = index,
            previousWeightNanoAmps = previous,
            newWeightNanoAmps = updated,
            mechanismOrdinal = mechanism.ordinal,
        )
    }

    /** Returns whether this network contains the given neuron id. */
    fun containsNeuron(neuronId: String): Boolean = neurons.containsKey(neuronId)

    fun addNeuron(neuron: LifNeuron, baselineCurrentNanoAmps: Double = 0.0) {
        require(baselineCurrentNanoAmps.isFinite()) { "Baseline current must be finite." }
        require(!neurons.containsKey(neuron.id)) {
            "A neuron with id '${neuron.id}' already exists."
        }

        val neuronIndex = neuronNodes.size
        ensureNeuronCapacity(neuronIndex + 1)
        val node = NeuronNode(
            neuron = neuron,
            baselineCurrentNanoAmps = baselineCurrentNanoAmps,
            fullStepDecayFactor = exp(-deltaTimeMs / neuron.parameters.membraneTimeConstantMs),
        )
        neurons[neuron.id] = node
        neuronIndicesById[neuron.id] = neuronIndex
        neuronNodes += node
        neuronIdsInOrder += neuron.id
    }

    fun addSynapse(synapse: Synapse) {
        require(synapse.id !in synapseIds) {
            "A synapse with id '${synapse.id}' already exists."
        }
        require(neurons.containsKey(synapse.sourceNeuronId)) {
            "Unknown source neuron '${synapse.sourceNeuronId}'."
        }
        require(neurons.containsKey(synapse.targetNeuronId)) {
            "Unknown target neuron '${synapse.targetNeuronId}'."
        }

        require(
            synapse.weightNanoAmps >= minimumAllowedWeightNanoAmps &&
                synapse.weightNanoAmps <= maximumAllowedWeightNanoAmps,
        ) {
            "Initial synaptic weight must be within the configured learning bounds."
        }
        val synapseIndex = synapsesByIndex.size
        ensureSynapseCapacity(synapseIndex + 1)
        synapseIds += synapse.id
        synapseIndicesById[synapse.id] = synapseIndex
        synapsesByIndex += synapse
        neurons.getValue(synapse.sourceNeuronId).outgoingSynapseIndices += synapseIndex
        neurons.getValue(synapse.targetNeuronId).incomingSynapseIndices += synapseIndex
        synapticWeights[synapseIndex] = synapse.weightNanoAmps
        synapseTargetNeuronIndices[synapseIndex] = neuronIndicesById.getValue(synapse.targetNeuronId)
        synapticCurrents[synapseIndex] = 0.0
        synapticDecayFactors[synapseIndex] = exp(-deltaTimeMs / synapse.decayTimeConstantMs)
    }

    /** Schedules a stimulus. Its first active tick cannot be earlier than the current tick. */
    fun scheduleStimulus(stimulus: ExternalStimulus) {
        require(stimulus.startTick >= tick) {
            "Stimulus cannot be scheduled in the past (current tick: $tick)."
        }
        val targetIndices = IntArray(stimulus.targetNeuronIds.size)
        var targetPosition = 0
        stimulus.targetNeuronIds.forEach { neuronId ->
            val neuronIndex = neuronIndicesById[neuronId]
            require(neuronIndex != null) {
                "Unknown target neuron '$neuronId' in stimulus '${stimulus.id}'."
            }
            targetIndices[targetPosition++] = neuronIndex
        }
        require(stimulusIds.add(stimulus.id)) {
            "A stimulus with id '${stimulus.id}' has already been scheduled."
        }
        scheduledStimuli.getOrPut(stimulus.startTick) { mutableListOf() }.add(
            IndexedStimulus(
                targetNeuronIndices = targetIndices,
                currentNanoAmps = stimulus.currentNanoAmps,
                endTickExclusive = stimulus.endTickExclusive,
            ),
        )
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
        synapticCurrentObserver: SynapticCurrentObserver? = null,
        synapticCurrentSampleObserver: SynapticCurrentSampleObserver? = null,
        synapticCurrentSampleIntervalTicks: Int = 20,
        synapticWindowAccumulator: SynapticWindowAccumulator? = null,
    ): List<SpikeEvent> {
        require(synapticCurrentSampleIntervalTicks >= 1)
        val captureSynapticCurrentSample = synapticCurrentSampleObserver != null
        val neuronCount = neuronNodes.size
        externalCurrentBuffer.fill(0.0, 0, neuronCount)
        spontaneousCurrentBuffer.fill(0.0, 0, neuronCount)
        scheduledCurrentBuffer.fill(0.0, 0, neuronCount)

        externalCurrentsNanoAmps.forEach { (neuronId, current) ->
            val neuronIndex = neuronIndicesById[neuronId]
            require(neuronIndex != null) {
                "Unknown neuron '$neuronId' in external input."
            }
            require(current.isFinite()) {
                "External current for '$neuronId' must be finite."
            }
            externalCurrentBuffer[neuronIndex] = current
        }

        stdpPreArrivalCount = 0
        rewardPreArrivalsThisTick.clear()
        var phaseStartedAt = if (profile != null) System.nanoTime() else 0L
        deliverArrivalsForCurrentTick()
        activateStimuliForCurrentTick()
        if (profile != null) {
            profile.deliveryAndActivationNanos += System.nanoTime() - phaseStartedAt
            phaseStartedAt = System.nanoTime()
        }

        spontaneousActivityGenerator?.generateInto(
            neuronIds = neuronIdsInOrder,
            deltaTimeMs = deltaTimeMs,
            destination = spontaneousCurrentBuffer,
        )
        if (profile != null) {
            profile.spontaneousGenerationNanos += System.nanoTime() - phaseStartedAt
            phaseStartedAt = System.nanoTime()
        }
        aggregateStimulusCurrents()
        decayStdpTraces()
        decayRewardTraces()
        if (profile != null) {
            profile.stimulusAggregationNanos += System.nanoTime() - phaseStartedAt
            phaseStartedAt = System.nanoTime()
        }

        var spikes: MutableList<SpikeEvent>? = null
        val nextTick = tick + 1L
        val currentTimeMs = tick * deltaTimeMs

        for (nodeIndex in 0 until neuronCount) {
            val node = neuronNodes[nodeIndex]
            val neuron = node.neuron
            var synapticCurrent = 0.0
            for (incomingPosition in node.incomingSynapseIndices.indices) {
                val synapseIndex = node.incomingSynapseIndices[incomingPosition]
                val appliedCurrent = synapticCurrents[synapseIndex]
                synapticCurrent += appliedCurrent
                if (synapticWindowAccumulator != null && appliedCurrent != 0.0) {
                    synapticWindowAccumulator.record(
                        synapseIndex = synapseIndex,
                        signedCurrentNanoAmps = appliedCurrent,
                        polarity = synapsesByIndex[synapseIndex].type,
                    )
                }
                if (captureSynapticCurrentSample && abs(appliedCurrent) >= MIN_RECORDED_SYNAPTIC_CURRENT_NANO_AMPS) {
                    var samplePosition = sampledSynapsePositionByIndex[synapseIndex]
                    if (samplePosition < 0) {
                        samplePosition = sampledSynapseCount++
                        sampledSynapsePositionByIndex[synapseIndex] = samplePosition
                        sampledSynapseIndices[samplePosition] = synapseIndex
                        sampledCurrentValues[samplePosition] = appliedCurrent
                        sampledWeightValues[samplePosition] = synapticWeights[synapseIndex]
                        sampledPeakTicks[samplePosition] = tick
                        sampledPeakTimesMs[samplePosition] = currentTimeMs
                    } else if (kotlin.math.abs(appliedCurrent) >
                        kotlin.math.abs(sampledCurrentValues[samplePosition])
                    ) {
                        sampledCurrentValues[samplePosition] = appliedCurrent
                        sampledWeightValues[samplePosition] = synapticWeights[synapseIndex]
                        sampledPeakTicks[samplePosition] = tick
                        sampledPeakTimesMs[samplePosition] = currentTimeMs
                    }
                }
                if (synapticCurrentObserver != null && appliedCurrent != 0.0) {
                    val synapse = synapsesByIndex[synapseIndex]
                    synapticCurrentObserver.onCurrentApplied(
                        SynapticCurrentEvent(
                            tick = tick,
                            simulationTimeMs = currentTimeMs,
                            synapseId = synapse.id,
                            sourceNeuronId = synapse.sourceNeuronId,
                            targetNeuronId = synapse.targetNeuronId,
                            polarity = synapse.type,
                            appliedCurrentNanoAmps = appliedCurrent,
                            weightNanoAmps = synapticWeights[synapseIndex],
                            delaySteps = synapse.delaySteps,
                        ),
                    )
                }
            }
            val totalCurrent = node.baselineCurrentNanoAmps +
                externalCurrentBuffer[nodeIndex] +
                spontaneousCurrentBuffer[nodeIndex] +
                scheduledCurrentBuffer[nodeIndex] +
                synapticCurrent

            val spikeEmitted = neuron.advanceAndReportSpikeWithPrecomputedDecay(
                deltaTimeMs = deltaTimeMs,
                inputCurrentNanoAmps = totalCurrent,
                fullStepDecayFactor = node.fullStepDecayFactor,
            )
            if (spikeEmitted) {
                val spikeList = spikes ?: mutableListOf<SpikeEvent>().also { spikes = it }
                spikeList += SpikeEvent(
                    neuronId = neuron.id,
                    simulationTimeMs = currentTimeMs + deltaTimeMs,
                    tick = nextTick,
                )
                for (outgoingPosition in node.outgoingSynapseIndices.indices) {
                    val synapseIndex = node.outgoingSynapseIndices[outgoingPosition]
                    val synapse = synapsesByIndex[synapseIndex]
                    val deliveryTick = nextTick + synapse.delaySteps - 1L
                    pendingDeliveries.getOrPut(deliveryTick) { mutableListOf() }
                        .add(PendingDelivery(synapseIndex))
                }
            }
        }

        val emittedSpikes = spikes ?: emptyList()
        recordObservedPostsynapticEvents(emittedSpikes)
        applyStdp(emittedSpikes)
        applyEligibilityEvents(emittedSpikes)
        updateHomeostasis(emittedSpikes)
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
        if (captureSynapticCurrentSample && nextTick % synapticCurrentSampleIntervalTicks == 0L) {
            flushSynapticCurrentSample(synapticCurrentSampleObserver)
        }
        return spikes ?: emptyList()
    }

    /**
     * Flushes the current partial aggregation window when capture pauses or stops.
     * All event timestamps remain the exact ticks at which the peak was integrated.
     */
    internal fun flushSynapticCurrentSample(observer: SynapticCurrentSampleObserver?) {
        if (observer == null || sampledSynapseCount == 0) return
        observer.onCurrentSample(
            SynapticCurrentSample(
                tick = tick,
                simulationTimeMs = tick * deltaTimeMs,
                synapseIndices = sampledSynapseIndices,
                appliedCurrentNanoAmps = sampledCurrentValues,
                weightNanoAmps = sampledWeightValues,
                entryCount = sampledSynapseCount,
                eventTicks = sampledPeakTicks,
                eventTimesMs = sampledPeakTimesMs,
            ),
        )
        for (position in 0 until sampledSynapseCount) {
            sampledSynapsePositionByIndex[sampledSynapseIndices[position]] = -1
        }
        sampledSynapseCount = 0
    }

    fun snapshot(): NetworkSnapshot = snapshot(emptyList())

    /** Resets neural state, queues, stimuli and simulation time; RNG sequence is not rewound. */
    fun reset() {
        neuronNodes.forEach { it.neuron.reset() }
        synapticCurrents.fill(0.0, 0, synapsesByIndex.size)
        for (position in 0 until sampledSynapseCount) {
            sampledSynapsePositionByIndex[sampledSynapseIndices[position]] = -1
        }
        sampledSynapseCount = 0
        externalCurrentBuffer.fill(0.0, 0, neuronNodes.size)
        spontaneousCurrentBuffer.fill(0.0, 0, neuronNodes.size)
        scheduledCurrentBuffer.fill(0.0, 0, neuronNodes.size)
        presynapticTraces.fill(0.0, 0, synapsesByIndex.size)
        lastPreSpikeTicks.fill(-1L, 0, synapsesByIndex.size)
        lastPostSpikeTicks.fill(-1L, 0, synapsesByIndex.size)
        pairedPreSpikeTicks.fill(-1L, 0, synapsesByIndex.size)
        pairedPostSpikeTicks.fill(-1L, 0, synapsesByIndex.size)
        rewardPresynapticTraces.fill(0.0, 0, synapsesByIndex.size)
        rewardPostsynapticTraces.fill(0.0, 0, neuronNodes.size)
        eligibilityTraces.fill(0.0, 0, synapsesByIndex.size)
        postsynapticTraces.fill(0.0, 0, neuronNodes.size)
        firingRateTracesHz.fill(0.0, 0, neuronNodes.size)
        homeostasisStepsSinceUpdate = 0L
        stdpPreArrivalCount = 0
        rewardPreArrivalsThisTick.clear()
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
            val synapse = synapsesByIndex[synapseIndex]
            val weight = synapticWeights[synapseIndex]
            synapticCurrents[synapseIndex] += when (synapse.type) {
                SynapseType.EXCITATORY -> weight
                SynapseType.INHIBITORY -> -weight
            }
            if (synapse.type == SynapseType.EXCITATORY) {
                if (stdpConfig != null) recordStdpPreArrival(synapseIndex)
                if (stdpEventObserver != null) {
                    recordStdpObservedEvent(
                        synapseIndex = synapseIndex,
                        kind = StdpObservedEventKind.PRESYNAPTIC_ARRIVAL,
                        eventTick = tick,
                    )
                }
                if (rewardModulationConfig != null) rewardPreArrivalsThisTick.add(synapseIndex)
            }
        }
    }

    private fun activateStimuliForCurrentTick() {
        activeStimuli += scheduledStimuli.remove(tick).orEmpty()
    }

    private fun aggregateStimulusCurrents() {
        activeStimuli.forEach { stimulus ->
            stimulus.targetNeuronIndices.forEach { neuronIndex ->
                val combined = scheduledCurrentBuffer[neuronIndex] + stimulus.currentNanoAmps
                require(combined.isFinite()) {
                    "Combined scheduled stimulus current for '${neuronIdsInOrder[neuronIndex]}' is not finite."
                }
                scheduledCurrentBuffer[neuronIndex] = combined
            }
        }
    }

    private fun decaySynapticCurrents() {
        for (synapseIndex in synapsesByIndex.indices) {
            synapticCurrents[synapseIndex] *= synapticDecayFactors[synapseIndex]
        }
    }

    private fun recordStdpPreArrival(synapseIndex: Int) {
        if (stdpPreArrivalCount == stdpPreArrivalsThisTick.size) {
            stdpPreArrivalsThisTick = stdpPreArrivalsThisTick.copyOf(
                (stdpPreArrivalsThisTick.size * 2).coerceAtLeast(1),
            )
        }
        stdpPreArrivalsThisTick[stdpPreArrivalCount++] = synapseIndex
    }

    private fun recordObservedPostsynapticEvents(spikes: List<SpikeEvent>) {
        if (stdpEventObserver == null || spikes.isEmpty()) return
        for (spike in spikes) {
            val neuronIndex = neuronIndicesById[spike.neuronId] ?: continue
            val node = neuronNodes[neuronIndex]
            for (position in node.incomingSynapseIndices.indices) {
                val synapseIndex = node.incomingSynapseIndices[position]
                if (synapsesByIndex[synapseIndex].type != SynapseType.EXCITATORY) continue
                recordStdpObservedEvent(
                    synapseIndex = synapseIndex,
                    kind = StdpObservedEventKind.POSTSYNAPTIC_SPIKE,
                    eventTick = spike.tick,
                )
            }
        }
    }

    private fun recordStdpObservedEvent(
        synapseIndex: Int,
        kind: StdpObservedEventKind,
        eventTick: Long,
    ) {
        val observer = stdpEventObserver ?: return
        val synapseId = synapsesByIndex[synapseIndex].id
        if (!observer.observes(synapseId)) return
        observer.onEvent(
            StdpObservedEvent(
                synapseId = synapseId,
                kind = kind,
                tick = eventTick,
                simulationTimeMs = eventTick * deltaTimeMs,
            ),
        )
    }

    private fun decayRewardTraces() {
        val config = rewardModulationConfig ?: return
        val decay = exp(-deltaTimeMs / config.eligibilityTimeConstantMs)
        for (index in synapsesByIndex.indices) {
            rewardPresynapticTraces[index] *= decay
            eligibilityTraces[index] *= decay
        }
        for (index in neuronNodes.indices) rewardPostsynapticTraces[index] *= decay
    }

    /** Pair-based eligibility is accumulated independently from STDP weight updates. */
    private fun applyEligibilityEvents(spikes: List<SpikeEvent>) {
        val config = rewardModulationConfig ?: return
        for (synapseIndex in rewardPreArrivalsThisTick) {
            val targetIndex = synapseTargetNeuronIndices[synapseIndex]
            eligibilityTraces[synapseIndex] = (
                eligibilityTraces[synapseIndex] - rewardPostsynapticTraces[targetIndex]
            ).coerceIn(-config.maximumEligibility, config.maximumEligibility)
        }
        for (spike in spikes) {
            val neuronIndex = neuronIndicesById[spike.neuronId] ?: continue
            val node = neuronNodes[neuronIndex]
            for (position in node.incomingSynapseIndices.indices) {
                val synapseIndex = node.incomingSynapseIndices[position]
                if (synapsesByIndex[synapseIndex].type != SynapseType.EXCITATORY) continue
                eligibilityTraces[synapseIndex] = (
                    eligibilityTraces[synapseIndex] + rewardPresynapticTraces[synapseIndex]
                ).coerceIn(-config.maximumEligibility, config.maximumEligibility)
            }
        }
        for (synapseIndex in rewardPreArrivalsThisTick) {
            rewardPresynapticTraces[synapseIndex] =
                (rewardPresynapticTraces[synapseIndex] + 1.0).coerceAtMost(config.maximumEligibility)
        }
        for (spike in spikes) {
            val neuronIndex = neuronIndicesById[spike.neuronId] ?: continue
            rewardPostsynapticTraces[neuronIndex] =
                (rewardPostsynapticTraces[neuronIndex] + 1.0).coerceAtMost(config.maximumEligibility)
        }
    }

    private fun decayStdpTraces() {
        if (stdpConfig == null) return
        for (synapseIndex in synapsesByIndex.indices) {
            presynapticTraces[synapseIndex] *= presynapticTraceDecayFactor
        }
        for (neuronIndex in neuronNodes.indices) {
            postsynapticTraces[neuronIndex] *= postsynapticTraceDecayFactor
        }
    }

    /**
     * Applies pair-based STDP at synaptic arrival time, not source emission time.
     * All events in this tick are evaluated against prior traces, so zero-lag pairs
     * are neutral. The current rule is excitatory Hebbian STDP; inhibitory plasticity
     * requires a separate rule and is intentionally left unchanged.
     */
    private fun applyStdp(spikes: List<SpikeEvent>) {
        val config = stdpConfig ?: return
        if (spikes.isEmpty() && stdpPreArrivalCount == 0) return
        if (config.pairingMode == StdpPairingMode.NEAREST_NEIGHBOR) {
            applyNearestNeighborStdp(config, spikes)
            return
        }

        // A presynaptic event depresses a connection if its target fired previously.
        for (arrivalPosition in 0 until stdpPreArrivalCount) {
            val synapseIndex = stdpPreArrivalsThisTick[arrivalPosition]
            if (synapsesByIndex[synapseIndex].type != SynapseType.EXCITATORY) continue
            val targetIndex = synapseTargetNeuronIndices[synapseIndex]
            val depression = config.aMinusNanoAmps * postsynapticTraces[targetIndex]
            if (depression > 0.0) {
                writePlasticWeight(
                    synapseIndex,
                    (synapticWeights[synapseIndex] - depression)
                        .coerceAtLeast(minimumAllowedWeightNanoAmps),
                    PlasticityMechanism.STDP,
                )
            }
        }

        // A postsynaptic event potentiates each incoming connection with prior arrivals.
        for (spike in spikes) {
            val neuronIndex = neuronIndicesById[spike.neuronId] ?: continue
            val node = neuronNodes[neuronIndex]
            for (position in node.incomingSynapseIndices.indices) {
                val synapseIndex = node.incomingSynapseIndices[position]
                if (synapsesByIndex[synapseIndex].type != SynapseType.EXCITATORY) continue
                val potentiation = config.aPlusNanoAmps * presynapticTraces[synapseIndex]
                if (potentiation > 0.0) {
                    writePlasticWeight(
                        synapseIndex,
                        (synapticWeights[synapseIndex] + potentiation)
                            .coerceAtMost(maximumAllowedWeightNanoAmps),
                        PlasticityMechanism.STDP,
                    )
                }
            }
        }

        // Record this tick's arrivals and posts only after evaluating all prior pairs.
        for (arrivalPosition in 0 until stdpPreArrivalCount) {
            val synapseIndex = stdpPreArrivalsThisTick[arrivalPosition]
            presynapticTraces[synapseIndex] += 1.0
        }
        for (spike in spikes) {
            val neuronIndex = neuronIndicesById[spike.neuronId] ?: continue
            postsynapticTraces[neuronIndex] += 1.0
        }
    }

    /**
     * Symmetric nearest-neighbor STDP: each event can participate in at most one
     * pair per synapse. Event times are measured at synaptic arrival for presynaptic
     * events and at postsynaptic firing for postsynaptic events. Same-tick pairs
     * remain neutral and are marked consumed.
     */
    private fun applyNearestNeighborStdp(config: StdpConfig, spikes: List<SpikeEvent>) {
        val eventTick = tick

        for (arrivalPosition in 0 until stdpPreArrivalCount) {
            val synapseIndex = stdpPreArrivalsThisTick[arrivalPosition]
            if (synapsesByIndex[synapseIndex].type != SynapseType.EXCITATORY) continue
            val previousPostTick = lastPostSpikeTicks[synapseIndex]
            val previousPreTick = lastPreSpikeTicks[synapseIndex]
            if (
                previousPostTick >= 0L &&
                previousPostTick > previousPreTick &&
                previousPostTick != pairedPostSpikeTicks[synapseIndex]
            ) {
                val elapsedMs = (eventTick - previousPostTick) * deltaTimeMs
                val depression = config.aMinusNanoAmps * exp(-elapsedMs / config.tauMinusMs)
                writePlasticWeight(
                    synapseIndex,
                    (synapticWeights[synapseIndex] - depression)
                        .coerceAtLeast(minimumAllowedWeightNanoAmps),
                    PlasticityMechanism.STDP,
                )
                pairedPostSpikeTicks[synapseIndex] = previousPostTick
                pairedPreSpikeTicks[synapseIndex] = eventTick
            }
            lastPreSpikeTicks[synapseIndex] = eventTick
        }

        for (spike in spikes) {
            val neuronIndex = neuronIndicesById[spike.neuronId] ?: continue
            val node = neuronNodes[neuronIndex]
            for (position in node.incomingSynapseIndices.indices) {
                val synapseIndex = node.incomingSynapseIndices[position]
                if (synapsesByIndex[synapseIndex].type != SynapseType.EXCITATORY) continue
                val previousPreTick = lastPreSpikeTicks[synapseIndex]
                val previousPostTick = lastPostSpikeTicks[synapseIndex]
                if (previousPreTick == eventTick) {
                    // Simultaneous pre/post events are neutral and cannot be reused.
                    pairedPreSpikeTicks[synapseIndex] = eventTick
                    pairedPostSpikeTicks[synapseIndex] = eventTick
                } else if (
                    previousPreTick >= 0L &&
                    previousPreTick > previousPostTick &&
                    previousPreTick != pairedPreSpikeTicks[synapseIndex]
                ) {
                    val elapsedMs = (eventTick - previousPreTick) * deltaTimeMs
                    val potentiation = config.aPlusNanoAmps * exp(-elapsedMs / config.tauPlusMs)
                    writePlasticWeight(
                        synapseIndex,
                        (synapticWeights[synapseIndex] + potentiation)
                            .coerceAtMost(maximumAllowedWeightNanoAmps),
                        PlasticityMechanism.STDP,
                    )
                    pairedPreSpikeTicks[synapseIndex] = previousPreTick
                    pairedPostSpikeTicks[synapseIndex] = eventTick
                }
                lastPostSpikeTicks[synapseIndex] = eventTick
            }
        }
    }

    /**
     * Updates low-pass firing-rate estimates and periodically applies multiplicative
     * scaling to excitatory incoming weights. The normalized error is clamped to
     * [-1, 1], so the bounded exponential factor adjusts weights gradually without
     * driving every persistently quiet/active neuron directly toward a hard bound.
     */
    private fun updateHomeostasis(spikes: List<SpikeEvent>) {
        val config = homeostasisConfig ?: return
        val decay = homeostasisDecayFactor
        for (neuronIndex in neuronNodes.indices) {
            firingRateTracesHz[neuronIndex] *= decay
        }
        val spikeRateContribution =
            (-expm1(-deltaTimeMs / config.rateTimeConstantMs) / deltaTimeMs) * 1_000.0
        for (spike in spikes) {
            val neuronIndex = neuronIndicesById[spike.neuronId] ?: continue
            firingRateTracesHz[neuronIndex] += spikeRateContribution
        }

        homeostasisStepsSinceUpdate++
        if (homeostasisStepsSinceUpdate < config.updateIntervalSteps.toLong()) return
        val elapsedSeconds = homeostasisStepsSinceUpdate.toDouble() * deltaTimeMs / 1_000.0
        homeostasisStepsSinceUpdate = 0

        for (neuronIndex in neuronNodes.indices) {
            val rateHz = firingRateTracesHz[neuronIndex]
            val normalizedError = (
                (config.targetFiringRateHz - rateHz) /
                    maxOf(config.targetFiringRateHz, rateHz)
                ).coerceIn(-1.0, 1.0)
            if (normalizedError == 0.0) continue

            val scaleFactor = exp(
                config.learningRatePerSecond * normalizedError * elapsedSeconds,
            )
            val node = neuronNodes[neuronIndex]
            for (position in node.incomingSynapseIndices.indices) {
                val synapseIndex = node.incomingSynapseIndices[position]
                if (synapsesByIndex[synapseIndex].type != SynapseType.EXCITATORY) continue
                writePlasticWeight(
                    synapseIndex,
                    (synapticWeights[synapseIndex] * scaleFactor)
                        .coerceIn(minimumAllowedWeightNanoAmps, maximumAllowedWeightNanoAmps),
                    PlasticityMechanism.HOMEOSTASIS,
                )
            }
        }
    }

    /** Grows primitive neuron buffers geometrically; additions stay outside the tick hot path. */
    private fun ensureNeuronCapacity(requiredCapacity: Int) {
        if (requiredCapacity <= externalCurrentBuffer.size) return
        var newCapacity = externalCurrentBuffer.size.coerceAtLeast(1)
        while (newCapacity < requiredCapacity) newCapacity *= 2
        externalCurrentBuffer = externalCurrentBuffer.copyOf(newCapacity)
        spontaneousCurrentBuffer = spontaneousCurrentBuffer.copyOf(newCapacity)
        scheduledCurrentBuffer = scheduledCurrentBuffer.copyOf(newCapacity)
        postsynapticTraces = postsynapticTraces.copyOf(newCapacity)
        rewardPostsynapticTraces = rewardPostsynapticTraces.copyOf(newCapacity)
        firingRateTracesHz = firingRateTracesHz.copyOf(newCapacity)
    }

    /** Grows primitive synapse buffers geometrically; additions stay outside the tick hot path. */
    private fun ensureSynapseCapacity(requiredCapacity: Int) {
        if (requiredCapacity <= synapticCurrents.size) return
        var newCapacity = synapticCurrents.size.coerceAtLeast(1)
        while (newCapacity < requiredCapacity) newCapacity *= 2
        synapticWeights = synapticWeights.copyOf(newCapacity)
        presynapticTraces = presynapticTraces.copyOf(newCapacity)
        lastPreSpikeTicks = lastPreSpikeTicks.copyOf(newCapacity).also { it.fill(-1L, lastPreSpikeTicks.size) }
        lastPostSpikeTicks = lastPostSpikeTicks.copyOf(newCapacity).also { it.fill(-1L, lastPostSpikeTicks.size) }
        pairedPreSpikeTicks = pairedPreSpikeTicks.copyOf(newCapacity).also { it.fill(-1L, pairedPreSpikeTicks.size) }
        pairedPostSpikeTicks = pairedPostSpikeTicks.copyOf(newCapacity).also { it.fill(-1L, pairedPostSpikeTicks.size) }
        rewardPresynapticTraces = rewardPresynapticTraces.copyOf(newCapacity)
        eligibilityTraces = eligibilityTraces.copyOf(newCapacity)
        synapseTargetNeuronIndices = synapseTargetNeuronIndices.copyOf(newCapacity)
        synapticCurrents = synapticCurrents.copyOf(newCapacity)
        synapticDecayFactors = synapticDecayFactors.copyOf(newCapacity)
        sampledSynapseIndices = sampledSynapseIndices.copyOf(newCapacity)
        sampledCurrentValues = sampledCurrentValues.copyOf(newCapacity)
        sampledWeightValues = sampledWeightValues.copyOf(newCapacity)
        sampledPeakTicks = sampledPeakTicks.copyOf(newCapacity)
        sampledPeakTimesMs = sampledPeakTimesMs.copyOf(newCapacity)
        sampledSynapsePositionByIndex = sampledSynapsePositionByIndex.copyOf(newCapacity).also {
            it.fill(-1, sampledSynapsePositionByIndex.size)
        }
    }

    internal fun snapshot(spikes: List<SpikeEvent>) = NetworkSnapshot(
        tick = tick,
        simulationTimeMs = tick * deltaTimeMs,
        neurons = neuronNodes.map { it.neuron.snapshot() },
        spikesThisStep = spikes.toList(),
    )
}
