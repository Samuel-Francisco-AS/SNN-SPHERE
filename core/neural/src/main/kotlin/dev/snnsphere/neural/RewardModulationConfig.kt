package dev.snnsphere.neural

/** Optional reward-modulated eligibility parameters. Reward is evaluative, never a current. */
data class RewardModulationConfig(
    val eligibilityTimeConstantMs: Double = 1_000.0,
    val learningRateNanoAmps: Double = 0.01,
    val maximumEligibility: Double = 10.0,
    val maximumWeightChangePerRewardNanoAmps: Double = 0.1,
    val minimumWeightNanoAmps: Double = 0.0,
    val maximumWeightNanoAmps: Double = 100.0,
) {
    init {
        require(eligibilityTimeConstantMs.isFinite() && eligibilityTimeConstantMs > 0.0)
        require(learningRateNanoAmps.isFinite() && learningRateNanoAmps >= 0.0)
        require(maximumEligibility.isFinite() && maximumEligibility > 0.0)
        require(maximumWeightChangePerRewardNanoAmps.isFinite() && maximumWeightChangePerRewardNanoAmps > 0.0)
        require(minimumWeightNanoAmps.isFinite() && minimumWeightNanoAmps >= 0.0)
        require(maximumWeightNanoAmps.isFinite() && maximumWeightNanoAmps > minimumWeightNanoAmps)
    }
}
