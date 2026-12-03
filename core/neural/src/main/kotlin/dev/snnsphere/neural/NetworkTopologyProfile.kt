package dev.snnsphere.neural

import kotlin.math.roundToInt

/**
 * Explicit projection policy, kept separate from neuronal dynamics profiles.
 *
 * V1 uses a shared associative core and matched fan-out to all motor outputs. V2
 * confines directional channels to dedicated pathways; V3 adds broad Beacon-valence
 * context channels while preserving directional bearing pathways.
 */
data class NetworkTopologyProfile(
    val id: String,
    val sensoryToAssociativeProbability: Double,
    val associativeExcitatoryRecurrentProbability: Double,
    val associativeInhibitoryRecurrentProbability: Double,
    val associativeExcitatoryToMotorProbability: Double,
    val associativeInhibitoryToMotorProbability: Double,
    /** Route each of the four directional sensory groups through its matching associative/motor path. */
    val preserveDirectionalChannels: Boolean = false,
    /** Route Beacon valence-context neurons broadly instead of into directional pathways. */
    val beaconValenceContext: Boolean = false,
    /** Experimental-only structural ablation of selected directional associative-to-motor channels. */
    val disabledAssociativeMotorChannels: Set<NetworkNeuronPopulation> = emptySet(),
) {
    init {
        require(id.isNotBlank()) { "Topology profile ID must not be blank." }
        require(disabledAssociativeMotorChannels.all {
            it in NetworkPopulationLayout.DIRECTIONAL_ASSOCIATIVE_POPULATIONS
        }) { "Only directional associative populations can be selectively ablated." }
        require(disabledAssociativeMotorChannels.isEmpty() || preserveDirectionalChannels) {
            "Selective associative-to-motor ablation requires directional channels."
        }
        listOf(
            sensoryToAssociativeProbability,
            associativeExcitatoryRecurrentProbability,
            associativeInhibitoryRecurrentProbability,
            associativeExcitatoryToMotorProbability,
            associativeInhibitoryToMotorProbability,
        ).forEach { probability ->
            require(probability.isFinite() && probability in 0.0..1.0) {
                "Topology connection probabilities must be finite and between zero and one."
            }
        }
    }

    internal fun motorFanOutPerSource(
        sourcePolarity: NeuronPolarity,
        motorPopulationSize: Int,
    ): Int {
        require(motorPopulationSize > 0) { "Motor population must not be empty." }
        val probability = when (sourcePolarity) {
            NeuronPolarity.EXCITATORY -> associativeExcitatoryToMotorProbability
            NeuronPolarity.INHIBITORY -> associativeInhibitoryToMotorProbability
        }
        return (probability * motorPopulationSize).roundToInt().coerceIn(0, motorPopulationSize)
    }

    companion object {
        /**
         * Initial balanced sensorimotor circuit:
         * sensory E -> associative E/I; local associative recurrence; associative
         * E/I -> each motor output with matched per-source fan-out. No sensory-to-
         * motor, motor-to-motor, or motor feedback projections are created.
         *
         * E/I output fan-out (4 E vs 2 I targets per output) approximately balances
         * the 1 nA / 2 nA COMBINED_DAMPING source magnitudes at initialization.
         */
        val SPHERE_SENSORIMOTOR_V1 = NetworkTopologyProfile(
            id = "sphere-500-sensorimotor-topology-v1",
            sensoryToAssociativeProbability = 0.12,
            associativeExcitatoryRecurrentProbability = 0.06,
            associativeInhibitoryRecurrentProbability = 0.03,
            associativeExcitatoryToMotorProbability = 0.15,
            associativeInhibitoryToMotorProbability = 0.08,
        )

        /** Experimental channel-preserving alternative; V1 remains the baseline. */
        val SPHERE_SENSORIMOTOR_DIRECTIONAL_V2 = NetworkTopologyProfile(
            id = "sphere-500-directional-sensorimotor-topology-v2",
            sensoryToAssociativeProbability = 0.12,
            associativeExcitatoryRecurrentProbability = 0.06,
            associativeInhibitoryRecurrentProbability = 0.03,
            associativeExcitatoryToMotorProbability = 0.15,
            associativeInhibitoryToMotorProbability = 0.08,
            preserveDirectionalChannels = true,
        )

        /** V3 adds broad sensory context channels for Beacon valence discrimination. */
        val SPHERE_SENSORIMOTOR_DIRECTIONAL_V3 = NetworkTopologyProfile(
            id = "sphere-500-directional-sensorimotor-topology-v3",
            sensoryToAssociativeProbability = 0.12,
            associativeExcitatoryRecurrentProbability = 0.06,
            associativeInhibitoryRecurrentProbability = 0.03,
            associativeExcitatoryToMotorProbability = 0.15,
            associativeInhibitoryToMotorProbability = 0.08,
            preserveDirectionalChannels = true,
            beaconValenceContext = true,
        )
    }
}
