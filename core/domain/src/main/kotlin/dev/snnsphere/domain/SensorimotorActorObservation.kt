package dev.snnsphere.domain

/**
 * Firing rates from the four direction-selective associative populations.
 * The two opponent features expose signed horizontal and vertical population
 * differences without mapping valence directly to an action.
 */
data class AssociativePopulationEvidence(
    val leftRateHz: Double = 0.0,
    val rightRateHz: Double = 0.0,
    val upRateHz: Double = 0.0,
    val downRateHz: Double = 0.0,
    val referenceRateHz: Double = 50.0,
) {
    init {
        require(listOf(leftRateHz, rightRateHz, upRateHz, downRateHz).all {
            it.isFinite() && it >= 0.0
        }) { "Associative population rates must be finite and non-negative." }
        require(referenceRateHz.isFinite() && referenceRateHz > 0.0) {
            "Associative evidence reference rate must be finite and positive."
        }
    }

    internal fun normalizedFeatures(): DoubleArray {
        val left = leftRateHz / referenceRateHz
        val right = rightRateHz / referenceRateHz
        val up = upRateHz / referenceRateHz
        val down = downRateHz / referenceRateHz
        return doubleArrayOf(left, right, up, down, left - right, up - down)
    }
}

/**
 * Motor population rates plus opponent contrasts. Rates are in spikes/second;
 * referenceRateHz is an explicit experimental scale, not an implicit clamp.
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

    internal fun normalizedFeatures(): DoubleArray {
        val left = leftRateHz / referenceRateHz
        val right = rightRateHz / referenceRateHz
        val up = upRateHz / referenceRateHz
        val down = downRateHz / referenceRateHz
        return doubleArrayOf(left, right, up, down, left - right, up - down)
    }
}

/** Actor input separates privileged environmental context from measured SNN activity. */
data class SensorimotorActorObservation(
    val criticState: SensorimotorCriticState,
    val motorEvidence: MotorPopulationEvidence = MotorPopulationEvidence(),
    val associativeEvidence: AssociativePopulationEvidence = AssociativePopulationEvidence(),
) {
    internal fun features(): DoubleArray =
        criticState.features() + associativeEvidence.normalizedFeatures() + motorEvidence.normalizedFeatures()
}
