package dev.snnsphere.neural

/**
 * Slow, rate-based homeostatic scaling for excitatory incoming synapses.
 *
 * Firing-rate estimates use an exponential moving average. At each configured
 * interval, incoming weights move gently toward their lower or upper bound
 * according to the target neuron's deviation from its target firing rate.
 */
data class HomeostasisConfig(
    val targetFiringRateHz: Double = 5.0,
    val rateTimeConstantMs: Double = 1_000.0,
    val learningRatePerSecond: Double = 0.1,
    val updateIntervalSteps: Int = 100,
    val minimumWeightNanoAmps: Double = 0.0,
    val maximumWeightNanoAmps: Double = 100.0,
) {
    init {
        require(targetFiringRateHz.isFinite() && targetFiringRateHz > 0.0) {
            "Homeostatic target firing rate must be finite and greater than zero."
        }
        require(rateTimeConstantMs.isFinite() && rateTimeConstantMs > 0.0) {
            "Firing-rate time constant must be finite and greater than zero."
        }
        require(learningRatePerSecond.isFinite() && learningRatePerSecond > 0.0) {
            "Homeostatic learning rate must be finite and greater than zero."
        }
        require(updateIntervalSteps >= 1) {
            "Homeostatic update interval must be at least one step."
        }
        require(minimumWeightNanoAmps.isFinite() && minimumWeightNanoAmps >= 0.0) {
            "Minimum synaptic weight must be finite and non-negative."
        }
        require(maximumWeightNanoAmps.isFinite() && maximumWeightNanoAmps > minimumWeightNanoAmps) {
            "Maximum synaptic weight must be finite and greater than the minimum."
        }
    }
}
