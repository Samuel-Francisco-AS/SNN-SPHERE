package dev.snnsphere.domain

import kotlin.math.abs
import kotlin.math.hypot

/**
 * Compact normalized state consumed by the experimental sensorimotor value critic.
 *
 * Target errors, velocities and Beacon bearing/valence are normalized to [-1, 1].
 * Beacon distance is normalized to [0, 1]. The caller owns normalization and must
 * keep the same convention between training and evaluation.
 */
data class SensorimotorCriticState(
    val targetErrorX: Double,
    val targetErrorY: Double,
    val velocityX: Double,
    val velocityY: Double,
    val beaconBearingX: Double = 0.0,
    val beaconBearingY: Double = 0.0,
    val beaconDistance: Double = 0.0,
    val beaconValence: Double = 0.0,
) {
    init {
        require(targetErrorX.isFinite() && targetErrorX in -1.0..1.0)
        require(targetErrorY.isFinite() && targetErrorY in -1.0..1.0)
        require(velocityX.isFinite() && velocityX in -1.0..1.0)
        require(velocityY.isFinite() && velocityY in -1.0..1.0)
        require(beaconBearingX.isFinite() && beaconBearingX in -1.0..1.0)
        require(beaconBearingY.isFinite() && beaconBearingY in -1.0..1.0)
        require(beaconDistance.isFinite() && beaconDistance in 0.0..1.0)
        require(beaconValence.isFinite() && beaconValence in -1.0..1.0)
    }

    internal fun features(): DoubleArray {
        val distance = (hypot(targetErrorX, targetErrorY) / SQRT_TWO).coerceIn(0.0, 1.0)
        val directionalAlignment = ((targetErrorX * velocityX + targetErrorY * velocityY) / 2.0)
            .coerceIn(-1.0, 1.0)
        return doubleArrayOf(
            1.0,
            targetErrorX,
            targetErrorY,
            abs(targetErrorX),
            abs(targetErrorY),
            velocityX,
            velocityY,
            distance,
            directionalAlignment,
            beaconBearingX,
            beaconBearingY,
            beaconDistance,
            beaconValence,
        )
    }

    private companion object {
        const val SQRT_TWO = 1.4142135623730951
    }
}

/** Result of one semi-gradient TD(0) update. Values are measured before the update. */
data class SensorimotorTdUpdate(
    val currentValue: Double,
    val nextValue: Double,
    val tdTarget: Double,
    val tdError: Double,
    val terminal: Boolean,
)

/**
 * Linear state-value critic trained with one-step temporal-difference learning.
 *
 * This class is deliberately independent of the SNN, Actor, reward delivery and
 * synaptic plasticity. A single owner should serialize calls to evaluate/update/reset.
 * Terminal transitions never bootstrap from a next-state estimate.
 */
class SensorimotorTdCritic(
    private val learningRate: Double = 0.05,
    private val discountFactor: Double = 0.95,
    private val maximumAbsoluteWeight: Double = 4.0,
) {
    private val weights = DoubleArray(FEATURE_COUNT)

    init {
        require(learningRate.isFinite() && learningRate > 0.0 && learningRate <= 1.0)
        require(discountFactor.isFinite() && discountFactor in 0.0..1.0)
        require(maximumAbsoluteWeight.isFinite() && maximumAbsoluteWeight > 0.0)
    }

    /** Estimate the bounded discounted return from [state]. */
    @Synchronized
    fun evaluate(state: SensorimotorCriticState): Double =
        dot(weights, state.features()).coerceIn(-1.0, 1.0)

    /**
     * Apply one semi-gradient TD(0) update:
     * target = reward + gamma * V(nextState), except terminal transitions bootstrap 0.
     */
    @Synchronized
    fun update(
        state: SensorimotorCriticState,
        reward: Double,
        nextState: SensorimotorCriticState?,
        terminal: Boolean,
    ): SensorimotorTdUpdate {
        require(reward.isFinite() && reward in -1.0..1.0)
        require(terminal || nextState != null) {
            "A non-terminal transition requires nextState for TD bootstrap."
        }

        val currentFeatures = state.features()
        val nextValue = if (terminal) 0.0 else evaluate(checkNotNull(nextState))
        val currentValue = evaluate(state)
        val tdTarget = (reward + if (terminal) 0.0 else discountFactor * nextValue)
            .coerceIn(-1.0, 1.0)
        val tdError = tdTarget - currentValue

        for (index in weights.indices) {
            weights[index] = (weights[index] + learningRate * tdError * currentFeatures[index])
                .coerceIn(-maximumAbsoluteWeight, maximumAbsoluteWeight)
        }

        return SensorimotorTdUpdate(
            currentValue = currentValue,
            nextValue = nextValue,
            tdTarget = tdTarget,
            tdError = tdError,
            terminal = terminal,
        )
    }

    /** Return a defensive snapshot for diagnostics and deterministic tests. */
    @Synchronized
    fun weightsSnapshot(): List<Double> = weights.toList()

    /**
     * Restores a previously captured value-function snapshot atomically.
     * Every entry is validated before any model parameter is mutated.
     */
    @Synchronized
    fun restoreWeights(snapshot: List<Double>) {
        require(snapshot.size == weights.size) {
            "Critic snapshot must contain exactly ${weights.size} weights."
        }
        require(snapshot.all { it.isFinite() && kotlin.math.abs(it) <= maximumAbsoluteWeight }) {
            "Critic snapshot contains a non-finite or out-of-range weight."
        }
        snapshot.forEachIndexed { index, value -> weights[index] = value }
    }

    /** Reset learned value parameters to the zero-value baseline. */
    @Synchronized
    fun reset() {
        weights.fill(0.0)
    }

    private fun dot(left: DoubleArray, right: DoubleArray): Double {
        var sum = 0.0
        for (index in left.indices) sum += left[index] * right[index]
        return sum
    }

    private companion object {
        const val FEATURE_COUNT = 13
    }
}
