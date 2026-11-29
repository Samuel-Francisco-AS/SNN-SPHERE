package dev.snnsphere.neural

import kotlin.math.exp

/**
 * A single Leaky Integrate-and-Fire neuron.
 * Platform-independent: it owns no thread, clock, UI or persistence.
 *
 * For constant input current during a step, integration uses the exact exponential solution:
 * V(t + dt) = V∞ + (V(t) - V∞) × exp(-dt / τ)
 * V∞ = Eₗ + Rₘ × I
 *
 * Units: dt and τ in ms, resistance in MΩ, current in nA, potential in mV.
 */
class LifNeuron(
    val id: String,
    val parameters: NeuronParameters = NeuronParameters(),
    initialPotentialMv: Double = parameters.restingPotentialMv,
) {
    var membranePotentialMv: Double = initialPotentialMv
        private set
    var refractoryRemainingMs: Double = 0.0
        private set
    var hasFired: Boolean = false
        private set

    init {
        require(id.isNotBlank()) { "Neuron id must not be blank." }
        require(initialPotentialMv.isFinite()) { "Initial potential must be finite." }
    }

    /**
     * Advances by deltaTimeMs under a constant inputCurrentNanoAmps.
     * Absolute simulation timestamps are assigned by the network engine.
     */
    fun step(
        deltaTimeMs: Double,
        inputCurrentNanoAmps: Double,
    ): NeuronStepResult {
        require(deltaTimeMs.isFinite() && deltaTimeMs > 0.0) {
            "Simulation step must be finite and greater than zero."
        }
        require(inputCurrentNanoAmps.isFinite()) { "Input current must be finite." }

        hasFired = false

        val activeDurationMs = if (refractoryRemainingMs > 0.0) {
            if (deltaTimeMs <= refractoryRemainingMs) {
                refractoryRemainingMs -= deltaTimeMs
                membranePotentialMv = parameters.resetPotentialMv
                return result(spikeEmitted = false)
            }
            val remainingRefractoryMs = refractoryRemainingMs
            refractoryRemainingMs = 0.0
            membranePotentialMv = parameters.resetPotentialMv
            deltaTimeMs - remainingRefractoryMs
        } else {
            deltaTimeMs
        }

        val equilibriumPotentialMv =
            parameters.restingPotentialMv +
                parameters.membraneResistanceMegaOhms * inputCurrentNanoAmps
        val decay = exp(-activeDurationMs / parameters.membraneTimeConstantMs)
        membranePotentialMv =
            equilibriumPotentialMv +
                (membranePotentialMv - equilibriumPotentialMv) * decay

        if (membranePotentialMv >= parameters.thresholdPotentialMv) {
            membranePotentialMv = parameters.resetPotentialMv
            refractoryRemainingMs = parameters.refractoryPeriodMs
            hasFired = true
        }

        return result(spikeEmitted = hasFired)
    }

    fun reset() {
        membranePotentialMv = parameters.restingPotentialMv
        refractoryRemainingMs = 0.0
        hasFired = false
    }

    fun snapshot() = NeuronSnapshot(
        neuronId = id,
        membranePotentialMv = membranePotentialMv,
        refractoryRemainingMs = refractoryRemainingMs,
        hasFired = hasFired,
    )

    private fun result(spikeEmitted: Boolean) =
        NeuronStepResult(snapshot = snapshot(), spikeEmitted = spikeEmitted)
}
