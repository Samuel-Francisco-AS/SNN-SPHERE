package dev.snnsphere.neural

/**
 * Reusable per-step phase accumulator. The scheduler owns and resets one instance;
 * null is passed on the normal path so no timing calls are made when profiling is off.
 */
internal class NeuralStepProfile {
    var deliveryAndActivationNanos = 0L
    var spontaneousGenerationNanos = 0L
    var stimulusAggregationNanos = 0L
    var neuronIntegrationNanos = 0L
    var synapseDecayNanos = 0L
    var cleanupNanos = 0L

    fun reset() {
        deliveryAndActivationNanos = 0L
        spontaneousGenerationNanos = 0L
        stimulusAggregationNanos = 0L
        neuronIntegrationNanos = 0L
        synapseDecayNanos = 0L
        cleanupNanos = 0L
    }
}
