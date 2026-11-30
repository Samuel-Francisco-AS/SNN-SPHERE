package dev.snnsphere.neural

/**
 * Structural role assigned to each neuron by an explicit network population layout.
 *
 * Roles describe membership only. They do not prescribe synaptic projections or
 * behavioral mappings; those belong to separately validated topology decisions.
 */
enum class NetworkNeuronPopulation {
    SENSORY,
    ASSOCIATIVE,
    MOTOR_LEFT,
    MOTOR_RIGHT,
    MOTOR_UP,
    MOTOR_DOWN,
}

/** Immutable role/polarity assignment for one neuron index. */
data class NetworkNeuronAssignment(
    val population: NetworkNeuronPopulation,
    val polarity: NeuronPolarity,
)

/**
 * Deterministic neuron-role layout, indexed in the same order as neuron-000..neuron-N.
 *
 * The current Sphere layout reserves 500 cells. Its first 96 IDs are sensory cells
 * ordered in twelve consecutive groups of eight, matching SpatialSensoryChannel's
 * declared order in :core:domain. Four motor output groups follow, then the
 * associative population. This class deliberately does not define synaptic wiring.
 */
class NetworkPopulationLayout(
    val id: String,
    assignments: List<NetworkNeuronAssignment>,
) {
    val assignments: List<NetworkNeuronAssignment> = assignments.toList()

    val neuronCount: Int get() = assignments.size

    val populationCounts: Map<NetworkNeuronPopulation, Int> =
        NetworkNeuronPopulation.entries.associateWith { population ->
            assignments.count { it.population == population }
        }

    init {
        require(id.isNotBlank()) { "Population layout ID must not be blank." }
        require(assignments.isNotEmpty()) { "Population layout must assign at least one neuron." }
        val missing = NetworkNeuronPopulation.entries.filter { populationCounts.getValue(it) == 0 }
        require(missing.isEmpty()) {
            "Population layout must include every role; missing: ${missing.joinToString()}."
        }
    }

    companion object {
        const val SPHERE_500_NEURON_COUNT: Int = 500
        const val SENSORY_NEURON_COUNT: Int = 96
        const val SENSORY_NEURONS_PER_CHANNEL: Int = 8
        const val MOTOR_NEURONS_PER_POPULATION: Int = 28
        const val ASSOCIATIVE_EXCITATORY_NEURONS: Int = 142
        const val ASSOCIATIVE_INHIBITORY_NEURONS: Int = 150

        const val SPHERE_500_LAYOUT_ID: String = "sphere-500-role-layout-v1"

        /**
         * 96 sensory E + 112 motor-output E + 142 associative E + 150 associative I.
         * The resulting 350/150 E/I ratio matches COMBINED_DAMPING's 70% E fraction.
         */
        fun sphere500(): NetworkPopulationLayout {
            val assignments = buildList(SPHERE_500_NEURON_COUNT) {
                repeat(SENSORY_NEURON_COUNT) {
                    add(NetworkNeuronAssignment(NetworkNeuronPopulation.SENSORY, NeuronPolarity.EXCITATORY))
                }
                repeat(MOTOR_NEURONS_PER_POPULATION) {
                    add(NetworkNeuronAssignment(NetworkNeuronPopulation.MOTOR_LEFT, NeuronPolarity.EXCITATORY))
                }
                repeat(MOTOR_NEURONS_PER_POPULATION) {
                    add(NetworkNeuronAssignment(NetworkNeuronPopulation.MOTOR_RIGHT, NeuronPolarity.EXCITATORY))
                }
                repeat(MOTOR_NEURONS_PER_POPULATION) {
                    add(NetworkNeuronAssignment(NetworkNeuronPopulation.MOTOR_UP, NeuronPolarity.EXCITATORY))
                }
                repeat(MOTOR_NEURONS_PER_POPULATION) {
                    add(NetworkNeuronAssignment(NetworkNeuronPopulation.MOTOR_DOWN, NeuronPolarity.EXCITATORY))
                }
                repeat(ASSOCIATIVE_EXCITATORY_NEURONS) {
                    add(NetworkNeuronAssignment(NetworkNeuronPopulation.ASSOCIATIVE, NeuronPolarity.EXCITATORY))
                }
                repeat(ASSOCIATIVE_INHIBITORY_NEURONS) {
                    add(NetworkNeuronAssignment(NetworkNeuronPopulation.ASSOCIATIVE, NeuronPolarity.INHIBITORY))
                }
            }
            check(assignments.size == SPHERE_500_NEURON_COUNT)
            return NetworkPopulationLayout(SPHERE_500_LAYOUT_ID, assignments)
        }
    }
}
