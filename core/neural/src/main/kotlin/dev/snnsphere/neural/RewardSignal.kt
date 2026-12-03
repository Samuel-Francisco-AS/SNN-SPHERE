package dev.snnsphere.neural

/**
 * Evaluative outcome signal in [-1, 1]. It is deliberately separate from
 * ExternalStimulus and is never injected into neuron current integration.
 */
data class RewardSignal(val value: Double) {
    init {
        require(value.isFinite() && value in -1.0..1.0) {
            "Reward value must be finite and within [-1, 1]."
        }
    }
}

/** Summary of one reward application; totalWeightChangeNanoAmps is signed. */
data class RewardApplicationResult(
    val rewardValue: Double,
    val modifiedSynapseCount: Int,
    val totalWeightChangeNanoAmps: Double,
)

/** Read-only eligibility inspection for one synapse. */
data class EligibilityTraceSnapshot(
    val synapseId: String,
    val eligibility: Double,
)
