package dev.snnsphere.neural

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class NetworkPopulationLayoutTest {
    @Test
    fun sphere500LayoutAssignsEveryNeuronToOneExplicitRole() {
        val layout = NetworkPopulationLayout.sphere500()

        assertEquals(NetworkPopulationLayout.SPHERE_500_LAYOUT_ID, layout.id)
        assertEquals(500, layout.neuronCount)
        assertEquals(96, layout.populationCounts.getValue(NetworkNeuronPopulation.SENSORY))
        assertEquals(292, layout.populationCounts.getValue(NetworkNeuronPopulation.ASSOCIATIVE))
        assertEquals(28, layout.populationCounts.getValue(NetworkNeuronPopulation.MOTOR_LEFT))
        assertEquals(28, layout.populationCounts.getValue(NetworkNeuronPopulation.MOTOR_RIGHT))
        assertEquals(28, layout.populationCounts.getValue(NetworkNeuronPopulation.MOTOR_UP))
        assertEquals(28, layout.populationCounts.getValue(NetworkNeuronPopulation.MOTOR_DOWN))
        assertEquals(
            350,
            layout.assignments.count { it.polarity == NeuronPolarity.EXCITATORY },
        )
        assertEquals(
            150,
            layout.assignments.count { it.polarity == NeuronPolarity.INHIBITORY },
        )
    }

    @Test
    fun directionalSphere500SplitsAssociativeExcitatoryAndInhibitoryCellsAcrossFourChannels() {
        val layout = NetworkPopulationLayout.sphere500Directional()

        assertEquals(NetworkPopulationLayout.SPHERE_500_DIRECTIONAL_LAYOUT_ID, layout.id)
        assertEquals(500, layout.neuronCount)
        assertEquals(96, layout.populationCounts.getValue(NetworkNeuronPopulation.SENSORY))
        assertEquals(28, layout.populationCounts.getValue(NetworkNeuronPopulation.MOTOR_LEFT))
        assertEquals(28, layout.populationCounts.getValue(NetworkNeuronPopulation.MOTOR_RIGHT))
        assertEquals(28, layout.populationCounts.getValue(NetworkNeuronPopulation.MOTOR_UP))
        assertEquals(28, layout.populationCounts.getValue(NetworkNeuronPopulation.MOTOR_DOWN))
        assertEquals(
            142,
            NetworkPopulationLayout.DIRECTIONAL_ASSOCIATIVE_POPULATIONS.sumOf { population ->
                layout.assignments.count {
                    it.population == population && it.polarity == NeuronPolarity.EXCITATORY
                }
            },
        )
        assertEquals(
            150,
            NetworkPopulationLayout.DIRECTIONAL_ASSOCIATIVE_POPULATIONS.sumOf { population ->
                layout.assignments.count {
                    it.population == population && it.polarity == NeuronPolarity.INHIBITORY
                }
            },
        )
        assertTrue(NetworkPopulationLayout.DIRECTIONAL_ASSOCIATIVE_POPULATIONS.all { population ->
            layout.populationCounts.getValue(population) >= 70 &&
                layout.assignments.any { it.population == population && it.polarity == NeuronPolarity.EXCITATORY } &&
                layout.assignments.any { it.population == population && it.polarity == NeuronPolarity.INHIBITORY }
        })
    }

    @Test
    fun factoryExposesDeterministicIdsAndExpectedPolaritiesForEachPopulation() {
        val bundle = Network200Factory.create(
            seed = 50_017L,
            profile = NetworkDynamicsProfile.COMBINED_DAMPING,
            neuronCount = NetworkPopulationLayout.SPHERE_500_NEURON_COUNT,
            populationLayout = NetworkPopulationLayout.sphere500(),
        )

        assertEquals(NetworkPopulationLayout.SPHERE_500_LAYOUT_ID, bundle.populationLayoutId)
        assertEquals(500, bundle.neuronIds.size)
        assertEquals(bundle.neuronIds.indices.map { "neuron-" + it.toString().padStart(3, '0') }, bundle.neuronIds)

        val groupedIds = NetworkNeuronPopulation.entries.flatMap { population ->
            bundle.neuronIdsFor(population)
        }
        assertEquals(500, groupedIds.size)
        assertEquals(500, groupedIds.toSet().size)
        assertEquals(bundle.neuronIds.toSet(), groupedIds.toSet())

        val sensoryIds = bundle.neuronIdsFor(NetworkNeuronPopulation.SENSORY)
        assertEquals(bundle.neuronIds.take(NetworkPopulationLayout.SENSORY_NEURON_COUNT), sensoryIds)

        val sensoryAndMotor = listOf(
            NetworkNeuronPopulation.SENSORY,
            NetworkNeuronPopulation.MOTOR_LEFT,
            NetworkNeuronPopulation.MOTOR_RIGHT,
            NetworkNeuronPopulation.MOTOR_UP,
            NetworkNeuronPopulation.MOTOR_DOWN,
        ).flatMap { population -> bundle.neuronIdsFor(population) }
        assertTrue(sensoryAndMotor.all {
            bundle.neuronPolarities.getValue(it) == NeuronPolarity.EXCITATORY
        })

        assertTrue(bundle.synapses.all { synapse ->
            val sourceIsExcitatory =
                bundle.neuronPolarities.getValue(synapse.sourceNeuronId) == NeuronPolarity.EXCITATORY
            (synapse.type == SynapseType.EXCITATORY) == sourceIsExcitatory
        })

        val motorIds = listOf(
            NetworkNeuronPopulation.MOTOR_LEFT,
            NetworkNeuronPopulation.MOTOR_RIGHT,
            NetworkNeuronPopulation.MOTOR_UP,
            NetworkNeuronPopulation.MOTOR_DOWN,
        ).flatMap { population -> bundle.neuronIdsFor(population) }
        assertTrue(motorIds.all { it in bundle.neuronIds && it !in sensoryIds })

        val associativeIds = bundle.neuronIdsFor(NetworkNeuronPopulation.ASSOCIATIVE)
        assertEquals(142, associativeIds.count {
            bundle.neuronPolarities.getValue(it) == NeuronPolarity.EXCITATORY
        })
        assertEquals(150, associativeIds.count {
            bundle.neuronPolarities.getValue(it) == NeuronPolarity.INHIBITORY
        })
    }

    @Test
    fun sameSeedAndLayoutProduceTheSamePopulationAssignmentAndTopology() {
        fun build() = Network200Factory.create(
            seed = 91_226L,
            profile = NetworkDynamicsProfile.COMBINED_DAMPING,
            neuronCount = NetworkPopulationLayout.SPHERE_500_NEURON_COUNT,
            populationLayout = NetworkPopulationLayout.sphere500(),
        )

        val first = build()
        val second = build()

        assertEquals(first.neuronPolarities, second.neuronPolarities)
        assertEquals(first.neuronIdsByPopulation, second.neuronIdsByPopulation)
        assertEquals(
            first.synapses.map { it.sourceNeuronId to it.targetNeuronId },
            second.synapses.map { it.sourceNeuronId to it.targetNeuronId },
        )
    }

    @Test
    fun layoutNeuronCountMustMatchRequestedNetworkSize() {
        assertFailsWith<IllegalArgumentException> {
            Network200Factory.create(
                seed = 7L,
                profile = NetworkDynamicsProfile.COMBINED_DAMPING,
                neuronCount = 200,
                populationLayout = NetworkPopulationLayout.sphere500(),
            )
        }
    }
}
