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
 * and the factory also returns stable IDs grouped by role. Without a layout, the legacy
 * shuffled polarity assignment is preserved.
 * This is an engineering baseline, not a biologically validated microcircuit.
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

        require(populationLayout == null || populationLayout.neuronCount == neuronCount) {
            "Population layout has ${populationLayout?.neuronCount} assignments but the network requests $neuronCount neurons."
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
                    val synapseId = "syn-${synapseIndex++}"
                    synapseIds += synapseId
                    val synapse = Synapse(
                        id = synapseId,
                        sourceNeuronId = sourceId,
                        targetNeuronId = targetId,
                        type = if (sourceIsExcitatory) {
                            SynapseType.EXCITATORY
                        } else {
                            SynapseType.INHIBITORY
                        },
                        weightNanoAmps = if (sourceIsExcitatory) {
                            excitatorySynapseWeightNanoAmps
                        } else {
                            inhibitorySynapseWeightNanoAmps
                        },
                        delaySteps = synapseDelaySteps,
                        decayTimeConstantMs = synapseDecayTimeConstantMs,
                    )
                    synapses += synapse
                    network.addSynapse(synapse)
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
        )
    }

    private fun neuronId(index: Int): String = "neuron-" + index.toString().padStart(3, '0')
}
