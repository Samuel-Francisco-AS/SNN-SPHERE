package dev.snnsphere.neural

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class NetworkTopologyProfileTest {
    private fun build(seed: Long = 81_503L) = Network200Factory.create(
        seed = seed,
        profile = NetworkDynamicsProfile.COMBINED_DAMPING,
        neuronCount = NetworkPopulationLayout.SPHERE_500_NEURON_COUNT,
        populationLayout = NetworkPopulationLayout.sphere500(),
        topologyProfile = NetworkTopologyProfile.SPHERE_SENSORIMOTOR_V1,
    )

    @Test
    fun sensorimotorTopologyContainsOnlyTheDeclaredProjectionFamilies() {
        val bundle = build()
        val populationById = NetworkNeuronPopulation.entries.flatMap { population ->
            bundle.neuronIdsFor(population).map { it to population }
        }.toMap()

        assertEquals(NetworkTopologyProfile.SPHERE_SENSORIMOTOR_V1.id, bundle.topologyProfileId)
        assertTrue(bundle.synapses.isNotEmpty())
        assertTrue(bundle.synapses.all { synapse ->
            val source = populationById.getValue(synapse.sourceNeuronId)
            val target = populationById.getValue(synapse.targetNeuronId)
            when (source) {
                NetworkNeuronPopulation.SENSORY ->
                    target == NetworkNeuronPopulation.ASSOCIATIVE
                NetworkNeuronPopulation.ASSOCIATIVE ->
                    target == NetworkNeuronPopulation.ASSOCIATIVE ||
                        target in MOTOR_POPULATIONS
                NetworkNeuronPopulation.MOTOR_LEFT,
                NetworkNeuronPopulation.MOTOR_RIGHT,
                NetworkNeuronPopulation.MOTOR_UP,
                NetworkNeuronPopulation.MOTOR_DOWN,
                NetworkNeuronPopulation.ASSOCIATIVE_LEFT,
                NetworkNeuronPopulation.ASSOCIATIVE_RIGHT,
                NetworkNeuronPopulation.ASSOCIATIVE_UP,
                NetworkNeuronPopulation.ASSOCIATIVE_DOWN -> false
            }
        })
        assertTrue(bundle.synapses.none { synapse ->
            populationById.getValue(synapse.sourceNeuronId) == NetworkNeuronPopulation.SENSORY &&
                populationById.getValue(synapse.targetNeuronId) in MOTOR_POPULATIONS
        })
    }

    @Test
    fun everySensorySourceEntersTheAssociativeCoreAndTheCoreProjectsToAllOutputs() {
        val bundle = build()
        val outgoing = bundle.synapses.groupBy { it.sourceNeuronId }

        bundle.neuronIdsFor(NetworkNeuronPopulation.SENSORY).forEach { sensoryId ->
            assertTrue(
                outgoing[sensoryId].orEmpty().any { synapse ->
                    synapse.targetNeuronId in bundle.neuronIdsFor(NetworkNeuronPopulation.ASSOCIATIVE)
                },
                "Sensory neuron $sensoryId must reach the associative population.",
            )
        }

        MOTOR_POPULATIONS.forEach { motorPopulation ->
            val motorIds = bundle.neuronIdsFor(motorPopulation).toSet()
            val motorTargets = bundle.synapses.map { it.targetNeuronId }.toSet()
            assertTrue(bundle.synapses.any { it.targetNeuronId in motorIds })
            assertTrue(motorIds.all { it in motorTargets }, "Every motor output neuron must receive associative input.")
            assertTrue(bundle.synapses.any { synapse ->
                synapse.sourceNeuronId in bundle.neuronIdsFor(NetworkNeuronPopulation.ASSOCIATIVE) &&
                    synapse.targetNeuronId in motorIds
            })
        }

        assertTrue(bundle.synapses.any { synapse ->
            synapse.sourceNeuronId in bundle.neuronIdsFor(NetworkNeuronPopulation.ASSOCIATIVE) &&
                synapse.targetNeuronId in bundle.neuronIdsFor(NetworkNeuronPopulation.ASSOCIATIVE) &&
                synapse.type == SynapseType.EXCITATORY
        })
        assertTrue(bundle.synapses.any { synapse ->
            synapse.sourceNeuronId in bundle.neuronIdsFor(NetworkNeuronPopulation.ASSOCIATIVE) &&
                synapse.targetNeuronId in bundle.neuronIdsFor(NetworkNeuronPopulation.ASSOCIATIVE) &&
                synapse.type == SynapseType.INHIBITORY
        })
    }

    @Test
    fun motorPopulationsReceiveExactlyMatchedInitialFanOutAndSignedWeight() {
        val bundle = build()
        val motorGroups = MOTOR_POPULATIONS.map { population ->
            bundle.neuronIdsFor(population).toSet()
        }
        val incoming = motorGroups.map { group ->
            bundle.synapses.filter { it.targetNeuronId in group }
        }
        val edgeCounts = incoming.map { it.size }
        val signedWeights = incoming.map { edges -> edges.sumOf { it.signedWeightNanoAmps } }

        assertEquals(1, edgeCounts.toSet().size, "All four outputs must receive the same edge count.")
        assertTrue(
            signedWeights.maxOrNull()!! - signedWeights.minOrNull()!! < 1e-9,
            "All four outputs must start with the same aggregate signed input weight.",
        )
        assertTrue(incoming.all { edges -> edges.any { it.type == SynapseType.EXCITATORY } })
        assertTrue(incoming.all { edges -> edges.any { it.type == SynapseType.INHIBITORY } })
    }

    @Test
    fun directionalTopologyPreservesEachSensoryChannelThroughItsMatchingAssociativeAndMotorPath() {
        val bundle = Network200Factory.create(
            seed = 81_503L,
            profile = NetworkDynamicsProfile.COMBINED_DAMPING,
            neuronCount = NetworkPopulationLayout.SPHERE_500_NEURON_COUNT,
            populationLayout = NetworkPopulationLayout.sphere500Directional(),
            topologyProfile = NetworkTopologyProfile.SPHERE_SENSORIMOTOR_DIRECTIONAL_V3,
        )
        val populationById = NetworkNeuronPopulation.entries.flatMap { population ->
            bundle.neuronIdsFor(population).map { it to population }
        }.toMap()
        val outgoing = bundle.synapses.groupBy { it.sourceNeuronId }
        val assocByChannel = NetworkPopulationLayout.DIRECTIONAL_ASSOCIATIVE_POPULATIONS
        val motorByChannel = NetworkPopulationLayout.MOTOR_POPULATIONS

        assertEquals(
            NetworkTopologyProfile.SPHERE_SENSORIMOTOR_DIRECTIONAL_V3.id,
            bundle.topologyProfileId,
        )
        assertEquals(500, bundle.neuronCount)

        // The four benchmark direction groups are the first four groups of eight.
        repeat(4) { channel ->
            val sensoryIds = bundle.neuronIdsFor(NetworkNeuronPopulation.SENSORY)
                .drop(channel * NetworkPopulationLayout.SENSORY_NEURONS_PER_CHANNEL)
                .take(NetworkPopulationLayout.SENSORY_NEURONS_PER_CHANNEL)
            val expectedAssociative = bundle.neuronIdsFor(assocByChannel[channel]).toSet()
            sensoryIds.forEach { sensoryId ->
                val targets = outgoing.getValue(sensoryId).map { it.targetNeuronId }.toSet()
                assertTrue(targets.isNotEmpty())
                assertTrue(targets.all { it in expectedAssociative },
                    "Sensory channel $channel leaked into a different associative channel.")
            }
        }

        // V3 reserves 16 neurons per Beacon: four 3-neuron bearing channels
        // followed by four valence-context neurons routed broadly to all channels.
        repeat(2) { beaconIndex ->
            repeat(4) { direction ->
                val sensoryIds = bundle.neuronIdsFor(NetworkNeuronPopulation.SENSORY)
                    .drop(64 + beaconIndex * 16 + direction * 3)
                    .take(3)
                val expectedAssociative = bundle.neuronIdsFor(assocByChannel[direction]).toSet()
                sensoryIds.forEach { sensoryId ->
                    val targets = outgoing.getValue(sensoryId).map { it.targetNeuronId }.toSet()
                    assertTrue(targets.isNotEmpty())
                    assertTrue(
                        targets.all { it in expectedAssociative },
                        "Beacon bearing must route only to its matching directional pathway.",
                    )
                }
            }
            val valenceContextIds = bundle.neuronIdsFor(NetworkNeuronPopulation.SENSORY)
                .drop(64 + beaconIndex * 16 + 12)
                .take(4)
            val allAssociativeIds = assocByChannel.flatMap(bundle::neuronIdsFor).toSet()
            valenceContextIds.forEach { sensoryId ->
                val targets = outgoing.getValue(sensoryId).map { it.targetNeuronId }.toSet()
                assertTrue(targets.isNotEmpty())
                assertTrue(
                    targets.all { it in allAssociativeIds },
                    "Beacon valence context must remain broad and must not prescribe a motor output.",
                )
            }
        }

        assocByChannel.forEachIndexed { channel, associativePopulation ->
            val associativeIds = bundle.neuronIdsFor(associativePopulation).toSet()
            val expectedMotor = bundle.neuronIdsFor(motorByChannel[channel]).toSet()
            associativeIds.forEach { sourceId ->
                val targets = outgoing[sourceId].orEmpty().map { it.targetNeuronId }
                val recurrentTargets = targets.filter { it in assocByChannel.flatMap(bundle::neuronIdsFor) }
                assertTrue(recurrentTargets.all { it in associativeIds },
                    "Associative recurrence crossed directional channels.")
                val motorTargets = targets.filter { it in MOTOR_POPULATIONS.flatMap(bundle::neuronIdsFor) }
                assertTrue(motorTargets.isNotEmpty())
                val expectedDegree = if (bundle.neuronPolarities.getValue(sourceId) == NeuronPolarity.EXCITATORY) 16 else 8
                assertEquals(expectedDegree, motorTargets.size,
                    "Directional V2 must preserve the source's original total motor fan-out.")
                assertTrue(motorTargets.all { it in expectedMotor },
                    "Associative channel $channel projected to a non-matching motor output.")
            }
        }

        assertTrue(bundle.synapses.none { synapse ->
            populationById.getValue(synapse.sourceNeuronId) == NetworkNeuronPopulation.SENSORY &&
                populationById.getValue(synapse.targetNeuronId) in MOTOR_POPULATIONS
        })
    }

    @Test
    fun sameSeedAndProfilesProduceIdenticalSensorimotorTopology() {
        val first = build(91_226L)
        val second = build(91_226L)

        assertEquals(
            first.synapses.map { Triple(it.sourceNeuronId, it.targetNeuronId, it.type) },
            second.synapses.map { Triple(it.sourceNeuronId, it.targetNeuronId, it.type) },
        )
    }

    @Test
    fun directionalTopologyRejectsTheSharedAssociativeLayout() {
        assertFailsWith<IllegalArgumentException> {
            Network200Factory.create(
                seed = 19L,
                profile = NetworkDynamicsProfile.COMBINED_DAMPING,
                neuronCount = NetworkPopulationLayout.SPHERE_500_NEURON_COUNT,
                populationLayout = NetworkPopulationLayout.sphere500(),
                topologyProfile = NetworkTopologyProfile.SPHERE_SENSORIMOTOR_DIRECTIONAL_V3,
            )
        }
    }

    @Test
    fun explicitTopologyRequiresAnExplicitPopulationLayout() {
        assertFailsWith<IllegalArgumentException> {
            Network200Factory.create(
                seed = 17L,
                profile = NetworkDynamicsProfile.COMBINED_DAMPING,
                neuronCount = Network200Factory.LARGE_NETWORK_NEURON_COUNT,
                topologyProfile = NetworkTopologyProfile.SPHERE_SENSORIMOTOR_V1,
            )
        }
    }


    @Test
    fun explicitTopologyRejectsUnequalMotorPopulationSizes() {
        val assignments = buildList {
            add(NetworkNeuronAssignment(NetworkNeuronPopulation.SENSORY, NeuronPolarity.EXCITATORY))
            add(NetworkNeuronAssignment(NetworkNeuronPopulation.ASSOCIATIVE, NeuronPolarity.EXCITATORY))
            add(NetworkNeuronAssignment(NetworkNeuronPopulation.MOTOR_LEFT, NeuronPolarity.EXCITATORY))
            add(NetworkNeuronAssignment(NetworkNeuronPopulation.MOTOR_LEFT, NeuronPolarity.EXCITATORY))
            add(NetworkNeuronAssignment(NetworkNeuronPopulation.MOTOR_RIGHT, NeuronPolarity.EXCITATORY))
            add(NetworkNeuronAssignment(NetworkNeuronPopulation.MOTOR_UP, NeuronPolarity.EXCITATORY))
            add(NetworkNeuronAssignment(NetworkNeuronPopulation.MOTOR_DOWN, NeuronPolarity.EXCITATORY))
        }
        val layout = NetworkPopulationLayout("unequal-motors", assignments)

        assertFailsWith<IllegalArgumentException> {
            Network200Factory.create(
                seed = 18L,
                neuronCount = layout.neuronCount,
                populationLayout = layout,
                topologyProfile = NetworkTopologyProfile.SPHERE_SENSORIMOTOR_V1,
            )
        }
    }

    private companion object {
        val MOTOR_POPULATIONS = setOf(
            NetworkNeuronPopulation.MOTOR_LEFT,
            NetworkNeuronPopulation.MOTOR_RIGHT,
            NetworkNeuronPopulation.MOTOR_UP,
            NetworkNeuronPopulation.MOTOR_DOWN,
        )
    }
}
