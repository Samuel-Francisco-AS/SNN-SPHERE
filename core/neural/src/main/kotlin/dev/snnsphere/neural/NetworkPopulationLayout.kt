package dev.snnsphere.neural

/**
 * Structural role assigned to each neuron by an explicit network population layout.
 * Directional associative roles are an opt-in experimental circuit; the legacy
 * ASSOCIATIVE role remains unchanged for the original Sphere-500 topology.
 */
enum class NetworkNeuronPopulation {
    SENSORY,
    ASSOCIATIVE,
    ASSOCIATIVE_LEFT,
    ASSOCIATIVE_RIGHT,
    ASSOCIATIVE_UP,
    ASSOCIATIVE_DOWN,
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

/** Deterministic neuron-role layout, indexed in neuron-000..neuron-N order. */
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
        require(populationCounts.getValue(NetworkNeuronPopulation.SENSORY) > 0) {
            "Population layout must include sensory neurons."
        }
        require(populationCounts.getValue(NetworkNeuronPopulation.ASSOCIATIVE) +
            DIRECTIONAL_ASSOCIATIVE_POPULATIONS.sumOf { populationCounts.getValue(it) } > 0) {
            "Population layout must include an associative population."
        }
        require(MOTOR_POPULATIONS.all { populationCounts.getValue(it) > 0 }) {
            "Population layout must include all four motor outputs."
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
        const val SPHERE_500_DIRECTIONAL_LAYOUT_ID: String = "sphere-500-directional-role-layout-v2"

        val DIRECTIONAL_ASSOCIATIVE_POPULATIONS = listOf(
            NetworkNeuronPopulation.ASSOCIATIVE_LEFT,
            NetworkNeuronPopulation.ASSOCIATIVE_RIGHT,
            NetworkNeuronPopulation.ASSOCIATIVE_UP,
            NetworkNeuronPopulation.ASSOCIATIVE_DOWN,
        )
        val MOTOR_POPULATIONS = listOf(
            NetworkNeuronPopulation.MOTOR_LEFT,
            NetworkNeuronPopulation.MOTOR_RIGHT,
            NetworkNeuronPopulation.MOTOR_UP,
            NetworkNeuronPopulation.MOTOR_DOWN,
        )

        /** Original undivided associative core; retained as the experimental baseline. */
        fun sphere500(): NetworkPopulationLayout {
            val assignments = buildList(SPHERE_500_NEURON_COUNT) {
                repeat(SENSORY_NEURON_COUNT) {
                    add(NetworkNeuronAssignment(NetworkNeuronPopulation.SENSORY, NeuronPolarity.EXCITATORY))
                }
                MOTOR_POPULATIONS.forEach { population ->
                    repeat(MOTOR_NEURONS_PER_POPULATION) {
                        add(NetworkNeuronAssignment(population, NeuronPolarity.EXCITATORY))
                    }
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

        /**
         * Experimental directional layout. The first four sensory groups of eight
         * are routed LEFT/RIGHT/UP/DOWN respectively. The remaining sensory groups
         * project broadly to all four associative channels. The 292 associative
         * neurons are partitioned evenly (to within one cell) by polarity and channel.
         */
        fun sphere500Directional(): NetworkPopulationLayout {
            val excitatoryPerChannel = listOf(36, 36, 35, 35)
            val inhibitoryPerChannel = listOf(38, 38, 37, 37)
            val assignments = buildList(SPHERE_500_NEURON_COUNT) {
                repeat(SENSORY_NEURON_COUNT) {
                    add(NetworkNeuronAssignment(NetworkNeuronPopulation.SENSORY, NeuronPolarity.EXCITATORY))
                }
                MOTOR_POPULATIONS.forEach { population ->
                    repeat(MOTOR_NEURONS_PER_POPULATION) {
                        add(NetworkNeuronAssignment(population, NeuronPolarity.EXCITATORY))
                    }
                }
                DIRECTIONAL_ASSOCIATIVE_POPULATIONS.forEachIndexed { index, population ->
                    repeat(excitatoryPerChannel[index]) {
                        add(NetworkNeuronAssignment(population, NeuronPolarity.EXCITATORY))
                    }
                    repeat(inhibitoryPerChannel[index]) {
                        add(NetworkNeuronAssignment(population, NeuronPolarity.INHIBITORY))
                    }
                }
            }
            check(assignments.size == SPHERE_500_NEURON_COUNT)
            return NetworkPopulationLayout(SPHERE_500_DIRECTIONAL_LAYOUT_ID, assignments)
        }
    }
}
