package dev.snnsphere.domain

/**
 * Neural motor-population evidence observed after one SNN integration step.
 * Rates are supplied by the caller in spikes/second and normalized only when
 * constructing the Actor feature vector.
 */
data class MotorPopulationEvidence(
    val leftRateHz: Double = 0.0,
    val rightRateHz: Double = 0.0,
    val upRateHz: Double = 0.0,
    val downRateHz: Double = 0.0,
) {
    init {
        require(listOf(leftRateHz, rightRateHz, upRateHz, downRateHz).all {
            it.isFinite() && it >= 0.0
        }) { "Motor population rates must be finite and non-negative." }
    }

    internal fun normalizedFeatures(): DoubleArray = doubleArrayOf(
        leftRateHz.coerceAtMost(MAX_EXPECTED_RATE_HZ) / MAX_EXPECTED_RATE_HZ,
        rightRateHz.coerceAtMost(MAX_EXPECTED_RATE_HZ) / MAX_EXPECTED_RATE_HZ,
        upRateHz.coerceAtMost(MAX_EXPECTED_RATE_HZ) / MAX_EXPECTED_RATE_HZ,
        downRateHz.coerceAtMost(MAX_EXPECTED_RATE_HZ) / MAX_EXPECTED_RATE_HZ,
    )

    private companion object {
        const val MAX_EXPECTED_RATE_HZ = 500.0
    }
}

/**
 * Complete Actor observation: the Critic's contextual state plus motor-population
 * firing rates actually measured from the SNN. The Actor can therefore learn from
 * neural output rather than selecting actions from habitat state alone.
 */
data class SensorimotorActorObservation(
    val criticState: SensorimotorCriticState,
    val motorEvidence: MotorPopulationEvidence = MotorPopulationEvidence(),
) {
    internal fun features(): DoubleArray =
        criticState.features() + motorEvidence.normalizedFeatures()
}
