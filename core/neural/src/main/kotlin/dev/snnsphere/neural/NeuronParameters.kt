package dev.snnsphere.neural

/**
 * Parameters for a Leaky Integrate-and-Fire neuron.
 * Units: potential mV, time ms, resistance MΩ, current nA.
 * With these units, MΩ × nA = mV.
 */
data class NeuronParameters(
    val restingPotentialMv: Double = -70.0,
    val resetPotentialMv: Double = -70.0,
    val thresholdPotentialMv: Double = -55.0,
    val membraneTimeConstantMs: Double = 20.0,
    val membraneResistanceMegaOhms: Double = 10.0,
    val refractoryPeriodMs: Double = 2.0,
) {
    init {
        require(restingPotentialMv.isFinite()) { "Resting potential must be finite." }
        require(resetPotentialMv.isFinite()) { "Reset potential must be finite." }
        require(thresholdPotentialMv.isFinite()) { "Threshold potential must be finite." }
        require(membraneTimeConstantMs.isFinite() && membraneTimeConstantMs > 0.0) {
            "Membrane time constant must be finite and greater than zero."
        }
        require(membraneResistanceMegaOhms.isFinite() && membraneResistanceMegaOhms >= 0.0) {
            "Membrane resistance must be finite and non-negative."
        }
        require(refractoryPeriodMs.isFinite() && refractoryPeriodMs >= 0.0) {
            "Refractory period must be finite and non-negative."
        }
        require(thresholdPotentialMv > resetPotentialMv) {
            "Threshold potential must be greater than reset potential."
        }
    }
}
