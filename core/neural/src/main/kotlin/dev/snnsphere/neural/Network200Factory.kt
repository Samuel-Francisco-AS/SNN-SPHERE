package dev.snnsphere.neural

import kotlin.random.Random

enum class NeuronPolarity { EXCITATORY, INHIBITORY }

/** Reproducible reference network and its presynaptic cell classes. */
data class Network200(
    val network: SpikingNeuralNetwork,
    val neuronPolarities: Map<String, NeuronPolarity>,
    val topologySeed: Long,
    val spontaneousActivitySeed: Long,
    val synapseIds: List<String>,
    /** Immutable directed topology used by reproducible structural audits. */
    val synapses: List<Synapse>,
    /** Stable neuron-000..neuron-N order, independent of map iteration order. */
    val neuronIds: List<String>,
    /** Empty for legacy untyped factory calls; populated when an explicit layout is supplied. */
    val neuronIdsByPopulation: Map<NetworkNeuronPopulation, List<String>>,
    val populationLayoutId: String?,
    val topologyProfileId: String?,
) {
    val neuronCount: Int get() = network.neuronCount
    val synapseCount: Int get() = network.synapseCount

    fun neuronIdsFor(population: NetworkNeuronPopulation): List<String> =
        neuronIdsByPopulation[population].orEmpty()
}

/**
 * Builds a sparse directed random network with a configurable population size. The default population is 80% excitatory
 * and 20% inhibitory; outgoing synapse polarity follows the source neuron's class.
 * Connectivity and background activity use separate reproducible random streams.
 * When `populationLayout` is supplied, its per-neuron polarity assignment is authoritative
 * and the factory also returns stable IDs grouped by role. An optional `topologyProfile`
 * then selects explicit population-to-population projections; without it, the legacy
 * random graph is preserved. This is an engineering baseline, not a validated microcircuit.
 */
object Network200Factory {
    const val DEFAULT_NEURON_COUNT: Int = 200
    const val LARGE_NETWORK_NEURON_COUNT: Int = 500
    private const val ACTIVITY_SEED_SALT: Long = -7046029254386353131L

    /**
     * Creates a network from a named, reproducible dynamics profile.
     *
     * BASELINE is the default for legacy calls. COMBINED_DAMPING is opt-in and
     * intended for controlled experiments; Android runtime selection remains explicit.
     */
    fun create(
        seed: Long,
        profile: NetworkDynamicsProfile,
        deltaTimeMs: Double = 1.0,
        neuronCount: Int = DEFAULT_NEURON_COUNT,
        spontaneousEventRateHz: Double = 2.0,
        spontaneousPulseCurrentNanoAmps: Double = 32.0,
        stdpConfig: StdpConfig? = null,
        homeostasisConfig: HomeostasisConfig? = null,
        rewardModulationConfig: RewardModulationConfig? = null,
        populationLayout: NetworkPopulationLayout? = null,
        topologyProfile: NetworkTopologyProfile? = null,
    ): Network200 = create(
        seed = seed,
        deltaTimeMs = deltaTimeMs,
        neuronCount = neuronCount,
        excitatoryFraction = profile.excitatoryFraction,
        connectionProbability = profile.excitatoryConnectionProbability,
        excitatoryConnectionProbability = profile.excitatoryConnectionProbability,
        inhibitoryConnectionProbability = profile.inhibitoryConnectionProbability,
        synapseWeightNanoAmps = profile.excitatorySynapseWeightNanoAmps,
        excitatorySynapseWeightNanoAmps = profile.excitatorySynapseWeightNanoAmps,
        inhibitorySynapseWeightNanoAmps = profile.inhibitorySynapseWeightNanoAmps,
        synapseDelaySteps = profile.synapseDelaySteps,
        synapseDecayTimeConstantMs = profile.synapseDecayTimeConstantMs,
        spontaneousEventRateHz = spontaneousEventRateHz,
        spontaneousPulseCurrentNanoAmps = spontaneousPulseCurrentNanoAmps,
        stdpConfig = stdpConfig,
        homeostasisConfig = homeostasisConfig,
        rewardModulationConfig = rewardModulationConfig,
        populationLayout = populationLayout,
        topologyProfile = topologyProfile,
    )

    fun create(
        seed: Long,
        deltaTimeMs: Double = 1.0,
        neuronCount: Int = DEFAULT_NEURON_COUNT,
        excitatoryFraction: Double = 0.8,
        connectionProbability: Double = 0.08,
        excitatoryConnectionProbability: Double = connectionProbability,
        inhibitoryConnectionProbability: Double = connectionProbability,
        synapseWeightNanoAmps: Double = 1.5,
        excitatorySynapseWeightNanoAmps: Double = synapseWeightNanoAmps,
        inhibitorySynapseWeightNanoAmps: Double = synapseWeightNanoAmps,
        synapseDelaySteps: Int = 1,
        synapseDecayTimeConstantMs: Double = 5.0,
        spontaneousEventRateHz: Double = 2.0,
        spontaneousPulseCurrentNanoAmps: Double = 32.0,
        stdpConfig: StdpConfig? = null,
        homeostasisConfig: HomeostasisConfig? = null,
        rewardModulationConfig: RewardModulationConfig? = null,
        populationLayout: NetworkPopulationLayout? = null,
        topologyProfile: NetworkTopologyProfile? = null,
    ): Network200 {
        require(neuronCount >= 2) { "At least two neurons are required." }
        require(excitatoryFraction.isFinite() && excitatoryFraction in 0.0..1.0) {
            "Excitatory fraction must be between zero and one."
        }
        require(connectionProbability.isFinite() && connectionProbability in 0.0..1.0) {
            "Connection probability must be between zero and one."
        }
        require(
            excitatoryConnectionProbability.isFinite() &&
                excitatoryConnectionProbability in 0.0..1.0,
        ) { "Excitatory connection probability must be between zero and one." }
        require(
            inhibitoryConnectionProbability.isFinite() &&
                inhibitoryConnectionProbability in 0.0..1.0,
        ) { "Inhibitory connection probability must be between zero and one." }
        require(
            excitatorySynapseWeightNanoAmps.isFinite() && excitatorySynapseWeightNanoAmps >= 0.0,
        ) { "Excitatory synapse weight must be finite and non-negative." }
        require(
            inhibitorySynapseWeightNanoAmps.isFinite() && inhibitorySynapseWeightNanoAmps >= 0.0,
        ) { "Inhibitory synapse weight must be finite and non-negative." }
        require(synapseDelaySteps >= 1) { "Synapse delay must be at least one step." }
        require(synapseDecayTimeConstantMs.isFinite() && synapseDecayTimeConstantMs > 0.0) {
            "Synapse decay time constant must be finite and greater than zero."
        }
        require(synapseWeightNanoAmps.isFinite() && synapseWeightNanoAmps >= 0.0) {
            "Synapse weight must be finite and non-negative."
        }

        require(topologyProfile == null || populationLayout != null) {
            "An explicit topology profile requires an explicit population layout."
        }
        require(populationLayout == null || populationLayout.neuronCount == neuronCount) {
            "Population layout has ${populationLayout?.neuronCount} assignments but the network requests $neuronCount neurons."
        }
        if (topologyProfile != null) {
            val layout = requireNotNull(populationLayout)
            val motorPopulationCounts = NetworkPopulationLayout.MOTOR_POPULATIONS
                .map { layout.populationCounts.getValue(it) }
            require(motorPopulationCounts.distinct().size == 1) {
                "The selected topology requires four equally sized motor populations."
            }
            if (topologyProfile.preserveDirectionalChannels) {
                require(
                    neuronCount == NetworkPopulationLayout.SPHERE_500_NEURON_COUNT &&
                        layout.id == NetworkPopulationLayout.SPHERE_500_DIRECTIONAL_LAYOUT_ID,
                ) {
                    "The directional topology requires the canonical Sphere-500 directional layout."
                }
                require(NetworkPopulationLayout.DIRECTIONAL_ASSOCIATIVE_POPULATIONS.all {
                    layout.populationCounts.getValue(it) > 0
                } && layout.populationCounts.getValue(NetworkNeuronPopulation.ASSOCIATIVE) == 0) {
                    "The directional topology requires four dedicated associative populations and no shared associative core."
                }
            }
        }

        val random = Random(seed)
        val orderedNeuronIds = (0 until neuronCount).map(::neuronId)
        val excitatoryCount = (neuronCount * excitatoryFraction).toInt()
        val polarities = populationLayout?.let { layout ->
            LinkedHashMap<String, NeuronPolarity>(neuronCount).apply {
                orderedNeuronIds.forEachIndexed { index, id ->
                    put(id, layout.assignments[index].polarity)
                }
            }
        } ?: (0 until neuronCount).associate { index ->
            neuronId(index) to if (index < excitatoryCount) {
                NeuronPolarity.EXCITATORY
            } else {
                NeuronPolarity.INHIBITORY
            }
        }.entries.shuffled(random).associate { it.toPair() }

        val neuronIdsByPopulation = populationLayout?.let { layout ->
            NetworkNeuronPopulation.entries.associateWith { population ->
                layout.assignments.mapIndexedNotNull { index, assignment ->
                    orderedNeuronIds[index].takeIf { assignment.population == population }
                }
            }
        }.orEmpty()

        val activitySeed = seed xor ACTIVITY_SEED_SALT
        val activityGenerator = SpontaneousActivityGenerator(
            seed = activitySeed,
            eventRateHz = spontaneousEventRateHz,
            pulseCurrentNanoAmps = spontaneousPulseCurrentNanoAmps,
        )
        val network = SpikingNeuralNetwork(
            deltaTimeMs = deltaTimeMs,
            spontaneousActivityGenerator = activityGenerator,
            stdpConfig = stdpConfig,
            homeostasisConfig = homeostasisConfig,
            rewardModulationConfig = rewardModulationConfig,
        )
        repeat(neuronCount) { index -> network.addNeuron(LifNeuron(neuronId(index))) }

        var synapseIndex = 0
        val synapseIds = mutableListOf<String>()
        val synapses = mutableListOf<Synapse>()

        fun addSynapse(sourceId: String, targetId: String, sourcePolarity: NeuronPolarity) {
            val excitatory = sourcePolarity == NeuronPolarity.EXCITATORY
            val synapse = Synapse(
                id = "syn-${synapseIndex++}",
                sourceNeuronId = sourceId,
                targetNeuronId = targetId,
                type = if (excitatory) SynapseType.EXCITATORY else SynapseType.INHIBITORY,
                weightNanoAmps = if (excitatory) {
                    excitatorySynapseWeightNanoAmps
                } else {
                    inhibitorySynapseWeightNanoAmps
                },
                delaySteps = synapseDelaySteps,
                decayTimeConstantMs = synapseDecayTimeConstantMs,
            )
            synapseIds += synapse.id
            synapses += synapse
            network.addSynapse(synapse)
        }

        if (topologyProfile == null) {
            // Preserve the legacy global random graph exactly for callers that do not
            // opt into a semantic population layout and topology.
            polarities.forEach { (sourceId, polarity) ->
                repeat(neuronCount) { targetIndex ->
                    val targetId = neuronId(targetIndex)
                    val sourceIsExcitatory = polarity == NeuronPolarity.EXCITATORY
                    val sourceConnectionProbability = if (sourceIsExcitatory) {
                        excitatoryConnectionProbability
                    } else {
                        inhibitoryConnectionProbability
                    }
                    if (sourceId != targetId && random.nextDouble() < sourceConnectionProbability) {
                        addSynapse(sourceId, targetId, polarity)
                    }
                }
            }
        } else {
            val layout = requireNotNull(populationLayout)
            val populationByNeuronId = orderedNeuronIds.indices.associate { index ->
                orderedNeuronIds[index] to layout.assignments[index].population
            }
            val directionalAssociativePopulations =
                NetworkPopulationLayout.DIRECTIONAL_ASSOCIATIVE_POPULATIONS
            val associativePopulations = listOf(NetworkNeuronPopulation.ASSOCIATIVE) +
                directionalAssociativePopulations
            val associativeIdsByPopulation = associativePopulations.associateWith { population ->
                orderedNeuronIds.filter { populationByNeuronId.getValue(it) == population }
            }.filterValues { it.isNotEmpty() }
            val associativeIds = associativeIdsByPopulation.values.flatten()
            val motorPopulations = NetworkPopulationLayout.MOTOR_POPULATIONS
            val motorIdsByPopulation = motorPopulations.associateWith { population ->
                orderedNeuronIds.filter { populationByNeuronId.getValue(it) == population }
            }
            val directionalMotorByAssociative = mapOf(
                NetworkNeuronPopulation.ASSOCIATIVE_LEFT to NetworkNeuronPopulation.MOTOR_LEFT,
                NetworkNeuronPopulation.ASSOCIATIVE_RIGHT to NetworkNeuronPopulation.MOTOR_RIGHT,
                NetworkNeuronPopulation.ASSOCIATIVE_UP to NetworkNeuronPopulation.MOTOR_UP,
                NetworkNeuronPopulation.ASSOCIATIVE_DOWN to NetworkNeuronPopulation.MOTOR_DOWN,
            )
            val directionalPopulationBySensoryChannel = directionalAssociativePopulations

            orderedNeuronIds.forEachIndexed { sourceIndex, sourceId ->
                val sourcePopulation = populationByNeuronId.getValue(sourceId)
                val sourcePolarity = polarities.getValue(sourceId)
                when (sourcePopulation) {
                    NetworkNeuronPopulation.SENSORY -> {
                        val directionalChannel = if (topologyProfile.preserveDirectionalChannels) {
                            when {
                                // The first four 8-neuron groups encode the legacy target
                                // bearing. Velocity context (32..63) remains broadly routed.
                                sourceIndex < NetworkPopulationLayout.SENSORY_NEURONS_PER_CHANNEL * 4 ->
                                    sourceIndex / NetworkPopulationLayout.SENSORY_NEURONS_PER_CHANNEL

                                // V3 reserves 16 neurons per Beacon: four 3-neuron bearing
                                // groups and four broad valence-context neurons. V2 retains
                                // its original eight groups of four for checkpoint compatibility.
                                sourceIndex in 64 until NetworkPopulationLayout.SENSORY_NEURON_COUNT ->
                                    if (topologyProfile.beaconValenceContext) {
                                        val beaconOffset = (sourceIndex - 64) % 16
                                        if (beaconOffset < 12) beaconOffset / 3 else null
                                    } else {
                                        ((sourceIndex - 64) / 4) % directionalPopulationBySensoryChannel.size
                                    }

                                else -> null
                            }
                        } else {
                            null
                        }
                        val targetAssociativeIds = directionalChannel?.let { channel ->
                            associativeIdsByPopulation.getValue(directionalPopulationBySensoryChannel[channel])
                        } ?: associativeIds
                        // V2 restricts this source to one quarter of the associative
                        // targets. Scale probability by four to preserve expected fan-in.
                        val sensoryProbability = if (topologyProfile.preserveDirectionalChannels &&
                            targetAssociativeIds.size < associativeIds.size
                        ) {
                            (topologyProfile.sensoryToAssociativeProbability * 4.0).coerceAtMost(1.0)
                        } else {
                            topologyProfile.sensoryToAssociativeProbability
                        }
                        var connected = false
                        targetAssociativeIds.forEach { targetId ->
                            if (random.nextDouble() < sensoryProbability) {
                                addSynapse(sourceId, targetId, sourcePolarity)
                                connected = true
                            }
                        }
                        // Guarantee at least one outgoing route for every sensory neuron.
                        if (!connected) addSynapse(sourceId, targetAssociativeIds.random(random), sourcePolarity)
                    }

                    NetworkNeuronPopulation.ASSOCIATIVE,
                    NetworkNeuronPopulation.ASSOCIATIVE_LEFT,
                    NetworkNeuronPopulation.ASSOCIATIVE_RIGHT,
                    NetworkNeuronPopulation.ASSOCIATIVE_UP,
                    NetworkNeuronPopulation.ASSOCIATIVE_DOWN -> {
                        val sourceAssociativeIds = associativeIdsByPopulation.getValue(sourcePopulation)
                        val baseRecurrentProbability = if (sourcePolarity == NeuronPolarity.EXCITATORY) {
                            topologyProfile.associativeExcitatoryRecurrentProbability
                        } else {
                            topologyProfile.associativeInhibitoryRecurrentProbability
                        }
                        // Restricting recurrence to one quarter of the original pool
                        // would otherwise reduce expected recurrent degree fourfold.
                        val recurrentProbability = if (topologyProfile.preserveDirectionalChannels) {
                            (baseRecurrentProbability * 4.0).coerceAtMost(1.0)
                        } else {
                            baseRecurrentProbability
                        }
                        // V2 confines recurrence to the same directional channel. V1
                        // retains its original shared recurrent core.
                        val recurrentTargets = if (topologyProfile.preserveDirectionalChannels) {
                            sourceAssociativeIds
                        } else {
                            associativeIds
                        }
                        recurrentTargets.forEach { targetId ->
                            if (sourceId != targetId && random.nextDouble() < recurrentProbability) {
                                addSynapse(sourceId, targetId, sourcePolarity)
                            }
                        }

                        val baseFanOut = topologyProfile.motorFanOutPerSource(
                            sourcePolarity = sourcePolarity,
                            motorPopulationSize = motorIdsByPopulation.getValue(motorPopulations.first()).size,
                        )
                        val outputPopulations = if (topologyProfile.preserveDirectionalChannels) {
                            listOfNotNull(directionalMotorByAssociative[sourcePopulation])
                        } else {
                            motorPopulations
                        }
                        // V1 distributes baseFanOut targets to each of four outputs.
                        // V2 sends the same total degree exclusively to its matched output.
                        val fanOut = if (topologyProfile.preserveDirectionalChannels) {
                            (baseFanOut * motorPopulations.size).coerceAtMost(
                                motorIdsByPopulation.getValue(outputPopulations.first()).size,
                            )
                        } else {
                            baseFanOut
                        }
                        outputPopulations.forEach { motorPopulation ->
                            // Preserve the seeded topology draw sequence during ablation:
                            // select the same targets, but omit the selected channel's edges.
                            val selectedTargets = motorIdsByPopulation.getValue(motorPopulation)
                                .shuffled(random)
                                .take(fanOut)
                            if (sourcePopulation !in topologyProfile.disabledAssociativeMotorChannels) {
                                selectedTargets.forEach { targetId ->
                                    addSynapse(sourceId, targetId, sourcePolarity)
                                }
                            }
                        }
                    }

                    NetworkNeuronPopulation.MOTOR_LEFT,
                    NetworkNeuronPopulation.MOTOR_RIGHT,
                    NetworkNeuronPopulation.MOTOR_UP,
                    NetworkNeuronPopulation.MOTOR_DOWN -> Unit
                }
            }
        }

        return Network200(
            network = network,
            neuronPolarities = polarities,
            topologySeed = seed,
            spontaneousActivitySeed = activitySeed,
            synapseIds = synapseIds.toList(),
            synapses = synapses.toList(),
            neuronIds = orderedNeuronIds,
            neuronIdsByPopulation = neuronIdsByPopulation,
            populationLayoutId = populationLayout?.id,
            topologyProfileId = topologyProfile?.id,
        )
    }

    private fun neuronId(index: Int): String = "neuron-" + index.toString().padStart(3, '0')
}
