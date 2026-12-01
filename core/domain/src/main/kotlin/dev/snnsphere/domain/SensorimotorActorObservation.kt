package dev.snnsphere.domain

/**
 * Neural motor-population evidence observed after one SNN integration step.
 * Rates are supplied in spikes/second. referenceRateHz controls the experimental
 * feature scale and is explicit so calibration does not silently alter the Actor.
 */
data class MotorPopulationEvidence(
    val leftRateHz: Double = 0.0,
    val rightRateHz: Double = 0.0,
    val upRateHz: Double = 0.0,
    val downRateHz: Double = 0.0,
    val referenceRateHz: Double = 500.0,
) {
    init {
        require(listOf(leftRateHz, rightRateHz, upRateHz, downRateHz).all {
            it.isFinite() && it >= 0.0
        }) { "Motor population rates must be finite and non-negative." }
        require(referenceRateHz.isFinite() && referenceRateHz > 0.0) {
            "Motor evidence reference rate must be finite and positive."
        }
    }

    internal fun normalizedFeatures(): DoubleArray = doubleArrayOf(
        leftRateHz / referenceRateHz,
        rightRateHz / referenceRateHz,
        upRateHz / referenceRateHz,
        downRateHz / referenceRateHz,
    )
}

/**
 * Complete Actor observation: the Critic's contextual state plus motor-population
 * firing rates actually measured from the SNN.
 */
data class SensorimotorActorObservation(
    val criticState: SensorimotorCriticState,
    val motorEvidence: MotorPopulationEvidence = MotorPopulationEvidence(),
) {
    internal fun features(): DoubleArray =
        criticState.features() + motorEvidence.normalizedFeatures()
}
