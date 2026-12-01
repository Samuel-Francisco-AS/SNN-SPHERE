package dev.snnsphere.domain

import kotlin.math.exp
import kotlin.random.Random

/**
 * Experimental linear Actor trained by TD-error-weighted policy gradients.
 *
 * The policy receives the same sensory state as the value Critic. It does not
 * contain a valence-to-action rule: actions are sampled from learned preferences.
 * The caller supplies the TD error after observing the selected action's outcome.
 *
 * This component is intentionally not wired into the Android runtime yet.
 */
class TdActorPolicy(
    private val learningRate: Double = 0.02,
    private val discountFactor: Double = 0.97,
    private val traceDecay: Double = 0.8,
    private val temperature: Double = 0.35,
    private val maximumAbsoluteWeight: Double = 4.0,
) {
    private val actions = MotorAction.entries
    private val weights = Array(actions.size) { DoubleArray(FEATURE_COUNT) }
    private val eligibility = Array(actions.size) { DoubleArray(FEATURE_COUNT) }
    private val weightCount = actions.size * FEATURE_COUNT

    init {
        require(learningRate.isFinite() && learningRate > 0.0 && learningRate <= 1.0)
        require(discountFactor.isFinite() && discountFactor in 0.0..1.0)
        require(traceDecay.isFinite() && traceDecay in 0.0..1.0)
        require(temperature.isFinite() && temperature > 0.0)
        require(maximumAbsoluteWeight.isFinite() && maximumAbsoluteWeight > 0.0)
    }

    @Synchronized
    fun actionProbabilities(state: SensorimotorCriticState): Map<MotorAction, Double> =
        actionProbabilities(SensorimotorActorObservation(state))

    @Synchronized
    fun actionProbabilities(observation: SensorimotorActorObservation): Map<MotorAction, Double> {
        val features = observation.features()
        val logits = DoubleArray(actions.size) { index ->
            dot(weights[index], features) / temperature
        }
        val maximum = logits.maxOrNull() ?: 0.0
        val exponentials = logits.map { exp((it - maximum).coerceIn(-60.0, 0.0)) }
        val denominator = exponentials.sum().coerceAtLeast(1e-12)
        return actions.indices.associate { actions[it] to exponentials[it] / denominator }
    }

    /** Sample one action from the current learned categorical policy. */
    @Synchronized
    fun selectAction(state: SensorimotorCriticState, random: Random): MotorAction =
        selectAction(SensorimotorActorObservation(state), random)

    @Synchronized
    fun selectAction(observation: SensorimotorActorObservation, random: Random): MotorAction {
        val probabilities = actionProbabilities(observation)
        val sample = random.nextDouble()
        var cumulative = 0.0
        for (action in actions) {
            cumulative += probabilities.getValue(action)
            if (sample <= cumulative) return action
        }
        return actions.last()
    }

    /**
     * Update the selected policy using the observed TD error.
     * Eligibility is the accumulating score-function gradient (REINFORCE trace).
     */
    @Synchronized
    fun observe(
        state: SensorimotorCriticState,
        selectedAction: MotorAction,
        tdError: Double,
    ) = observe(SensorimotorActorObservation(state), selectedAction, tdError)

    @Synchronized
    fun observe(
        observation: SensorimotorActorObservation,
        selectedAction: MotorAction,
        tdError: Double,
    ) {
        require(tdError.isFinite() && tdError in -1.0..1.0)
        val features = observation.features()
        val probabilities = actionProbabilities(observation)
        val selectedIndex = actions.indexOf(selectedAction)
        require(selectedIndex >= 0)

        for (actionIndex in actions.indices) {
            val indicator = if (actionIndex == selectedIndex) 1.0 else 0.0
            val probability = probabilities.getValue(actions[actionIndex])
            for (featureIndex in features.indices) {
                eligibility[actionIndex][featureIndex] =
                    discountFactor * traceDecay * eligibility[actionIndex][featureIndex] +
                    (indicator - probability) * features[featureIndex]
                weights[actionIndex][featureIndex] = (
                    weights[actionIndex][featureIndex] +
                        learningRate * tdError * eligibility[actionIndex][featureIndex]
                    ).coerceIn(-maximumAbsoluteWeight, maximumAbsoluteWeight)
            }
        }
    }

    /** Clear only short-lived eligibility; learned policy parameters remain intact. */
    @Synchronized
    fun resetEligibility() {
        eligibility.forEach { it.fill(0.0) }
    }

    @Synchronized
    fun weightsSnapshot(): List<Double> = weights.flatMap { it.toList() }

    @Synchronized
    fun restoreWeights(snapshot: List<Double>) {
        require(snapshot.size == weightCount) {
            "Actor snapshot must contain exactly $weightCount weights."
        }
        require(snapshot.all { it.isFinite() && kotlin.math.abs(it) <= maximumAbsoluteWeight }) {
            "Actor snapshot contains a non-finite or out-of-range weight."
        }
        snapshot.forEachIndexed { index, value ->
            weights[index / FEATURE_COUNT][index % FEATURE_COUNT] = value
        }
        resetEligibility()
    }

    private fun dot(left: DoubleArray, right: DoubleArray): Double =
        left.indices.sumOf { left[it] * right[it] }

    private companion object {
        const val FEATURE_COUNT = 17
    }
}
