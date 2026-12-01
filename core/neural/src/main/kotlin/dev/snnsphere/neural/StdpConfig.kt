package dev.snnsphere.neural

/**
 * Pair-based, additive STDP parameters.
 *
 * A prior presynaptic spike potentiates an excitatory connection when the
 * postsynaptic neuron fires; a prior postsynaptic spike depresses it when the
 * presynaptic neuron fires. Weights are clipped to [0, maximumWeightNanoAmps].
 */
data class StdpConfig(
    val aPlusNanoAmps: Double = 0.01,
    val aMinusNanoAmps: Double = 0.012,
    val tauPlusMs: Double = 20.0,
    val tauMinusMs: Double = 20.0,
    val maximumWeightNanoAmps: Double = 100.0,
    val pairingMode: StdpPairingMode = StdpPairingMode.ALL_TO_ALL,
) {
    init {
        require(aPlusNanoAmps.isFinite() && aPlusNanoAmps >= 0.0) {
            "STDP potentiation rate must be finite and non-negative."
        }
        require(aMinusNanoAmps.isFinite() && aMinusNanoAmps >= 0.0) {
            "STDP depression rate must be finite and non-negative."
        }
        require(tauPlusMs.isFinite() && tauPlusMs > 0.0) {
            "STDP potentiation time constant must be finite and greater than zero."
        }
        require(tauMinusMs.isFinite() && tauMinusMs > 0.0) {
            "STDP depression time constant must be finite and greater than zero."
        }
        require(maximumWeightNanoAmps.isFinite() && maximumWeightNanoAmps > 0.0) {
            "STDP maximum weight must be finite and greater than zero."
        }
    }
}
