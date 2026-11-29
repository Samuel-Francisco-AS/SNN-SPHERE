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
     * Advances by [deltaTimeMs] and returns a snapshot for public callers.
     * The network hot path uses [advanceAndReportSpikeWithPrecomputedDecay] to avoid
     * recalculating the fixed-step exponential for every neuron on every tick.
     */
    fun step(
        deltaTimeMs: Double,
        inputCurrentNanoAmps: Double,
    ): NeuronStepResult {
        val spikeEmitted = advanceAndReportSpike(deltaTimeMs, inputCurrentNanoAmps)
        return NeuronStepResult(snapshot = snapshot(), spikeEmitted = spikeEmitted)
    }

    /**
     * Internal general-duration path. It retains support for arbitrary step durations
     * and computes the exact exponential for the active portion of the step.
     */
    internal fun advanceAndReportSpike(
        deltaTimeMs: Double,
        inputCurrentNanoAmps: Double,
    ): Boolean = advance(
        deltaTimeMs = deltaTimeMs,
        inputCurrentNanoAmps = inputCurrentNanoAmps,
        fullStepDecayFactor = 0.0,
        usePrecomputedFullStepDecay = false,
    )

    /**
     * Network-only fixed-step path. The factor was calculated once when the neuron
     * entered a network with an immutable deltaTimeMs. If refractoriness ends partway
     * through this tick, the partial active duration still uses the exact exponential.
     */
    internal fun advanceAndReportSpikeWithPrecomputedDecay(
        deltaTimeMs: Double,
        inputCurrentNanoAmps: Double,
        fullStepDecayFactor: Double,
    ): Boolean = advance(
        deltaTimeMs = deltaTimeMs,
        inputCurrentNanoAmps = inputCurrentNanoAmps,
        fullStepDecayFactor = fullStepDecayFactor,
        usePrecomputedFullStepDecay = true,
    )

    private fun advance(
        deltaTimeMs: Double,
        inputCurrentNanoAmps: Double,
        fullStepDecayFactor: Double,
        usePrecomputedFullStepDecay: Boolean,
    ): Boolean {
        require(deltaTimeMs.isFinite() && deltaTimeMs > 0.0) {
            "Simulation step must be finite and greater than zero."
        }
        require(inputCurrentNanoAmps.isFinite()) { "Input current must be finite." }

        hasFired = false

        val activeDurationMs = if (refractoryRemainingMs > 0.0) {
            if (deltaTimeMs <= refractoryRemainingMs) {
                refractoryRemainingMs -= deltaTimeMs
                membranePotentialMv = parameters.resetPotentialMv
                return false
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
        val decay = if (usePrecomputedFullStepDecay && activeDurationMs == deltaTimeMs) {
            fullStepDecayFactor
        } else {
            exp(-activeDurationMs / parameters.membraneTimeConstantMs)
        }
        membranePotentialMv =
            equilibriumPotentialMv +
                (membranePotentialMv - equilibriumPotentialMv) * decay

        if (membranePotentialMv >= parameters.thresholdPotentialMv) {
            membranePotentialMv = parameters.resetPotentialMv
            refractoryRemainingMs = parameters.refractoryPeriodMs
            hasFired = true
        }

        return hasFired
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
}
