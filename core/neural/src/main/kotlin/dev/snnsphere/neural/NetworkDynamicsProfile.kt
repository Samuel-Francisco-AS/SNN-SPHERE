package dev.snnsphere.neural

/**
 * Reproducible parameter sets for the reference network's recurrent dynamics.
 *
 * These are engineering configurations, not biologically validated circuit models.
 * BASELINE preserves the historical factory defaults. COMBINED_DAMPING is an
 * experimental candidate selected from the 2026-11-30 recurrent-dynamics battery.
 */
enum class NetworkDynamicsProfile(
    val excitatoryFraction: Double,
    val excitatoryConnectionProbability: Double,
    val inhibitoryConnectionProbability: Double,
    val excitatorySynapseWeightNanoAmps: Double,
    val inhibitorySynapseWeightNanoAmps: Double,
    val synapseDecayTimeConstantMs: Double,
    val synapseDelaySteps: Int,
) {
    /** Historical reference configuration; remains the default for existing callers. */
    BASELINE(
        excitatoryFraction = 0.8,
        excitatoryConnectionProbability = 0.08,
        inhibitoryConnectionProbability = 0.08,
        excitatorySynapseWeightNanoAmps = 1.5,
        inhibitorySynapseWeightNanoAmps = 1.5,
        synapseDecayTimeConstantMs = 5.0,
        synapseDelaySteps = 1,
    ),

    /**
     * Candidate damping profile: reduced excitatory fraction/connectivity/weight,
     * stronger inhibitory connectivity/weight, faster decay and a two-step delay.
     *
     * It prevented post-pulse self-sustained saturation in two fixed-seed experiments,
     * but also reduced spontaneous-drive rates. It is not the Android runtime default.
     */
    COMBINED_DAMPING(
        excitatoryFraction = 0.7,
        excitatoryConnectionProbability = 0.06,
        inhibitoryConnectionProbability = 0.12,
        excitatorySynapseWeightNanoAmps = 1.0,
        inhibitorySynapseWeightNanoAmps = 2.0,
        synapseDecayTimeConstantMs = 3.0,
        synapseDelaySteps = 2,
    ),
}
