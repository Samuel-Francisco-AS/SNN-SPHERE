package dev.snnsphere.domain

import kotlin.math.exp
import kotlin.math.sqrt
import kotlin.random.Random

/** Per-action decomposition of contextual and neural feature groups before softmax. */
data class ActorPolicyDiagnostics(
    val logits: Map<MotorAction, Double>,
    val probabilities: Map<MotorAction, Double>,
    val contextContributions: Map<MotorAction, Double>,
    val associativeContributions: Map<MotorAction, Double>,
    val motorContributions: Map<MotorAction, Double>,
    val neuralContributions: Map<MotorAction, Double>,
    val contextFeatureL2Norm: Double,
    val associativeFeatureL2Norm: Double,
    val motorFeatureL2Norm: Double,
    val neuralFeatureL2Norm: Double,
)

/**
 * Experimental linear Actor trained by TD-error-weighted policy gradients.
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
    fun actionProbabilities(observation: SensorimotorActorObservation): Map<MotorAction, Double> =
        policyDiagnostics(observation).probabilities

    /**
     * Exposes contextual, associative, and motor evidence contributions to each action logit.
     * This is instrumentation only; it does not mutate weights or eligibility.
     */
    @Synchronized
    fun policyDiagnostics(observation: SensorimotorActorObservation): ActorPolicyDiagnostics {
        val features = observation.features()
        val contextContributions = actions.indices.associate { actionIndex ->
            actions[actionIndex] to dotRange(weights[actionIndex], features, 0, CONTEXT_FEATURE_COUNT)
        }
        val associativeContributions = actions.indices.associate { actionIndex ->
            actions[actionIndex] to dotRange(
                weights[actionIndex], features, CONTEXT_FEATURE_COUNT, ASSOCIATIVE_END,
            )
        }
        val motorContributions = actions.indices.associate { actionIndex ->
            actions[actionIndex] to dotRange(
                weights[actionIndex], features, ASSOCIATIVE_END, FEATURE_COUNT,
            )
        }
        val neuralContributions = actions.associate { action ->
            action to (associativeContributions.getValue(action) + motorContributions.getValue(action))
        }
        val logits = actions.associate { action ->
            action to (contextContributions.getValue(action) + neuralContributions.getValue(action)) / temperature
        }
        val maximum = logits.values.maxOrNull() ?: 0.0
        val exponentials = actions.map { action ->
            exp((logits.getValue(action) - maximum).coerceIn(-60.0, 0.0))
        }
        val denominator = exponentials.sum().coerceAtLeast(1e-12)
        val probabilities = actions.indices.associate { index ->
            actions[index] to exponentials[index] / denominator
        }
        return ActorPolicyDiagnostics(
            logits = logits,
            probabilities = probabilities,
            contextContributions = contextContributions,
            associativeContributions = associativeContributions,
            motorContributions = motorContributions,
            neuralContributions = neuralContributions,
            contextFeatureL2Norm = sqrt(features.take(CONTEXT_FEATURE_COUNT).sumOf { it * it }),
            associativeFeatureL2Norm = sqrt(features.slice(ASSOCIATIVE_START until ASSOCIATIVE_END).sumOf { it * it }),
            motorFeatureL2Norm = sqrt(features.drop(ASSOCIATIVE_END).sumOf { it * it }),
            neuralFeatureL2Norm = sqrt(features.drop(CONTEXT_FEATURE_COUNT).sumOf { it * it }),
        )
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

    private fun dotRange(
        left: DoubleArray,
        right: DoubleArray,
        start: Int,
        endExclusive: Int,
    ): Double = (start until endExclusive).sumOf { left[it] * right[it] }

    private companion object {
        const val CONTEXT_FEATURE_COUNT = 13
        const val ASSOCIATIVE_START = CONTEXT_FEATURE_COUNT
        const val ASSOCIATIVE_END = ASSOCIATIVE_START + 6
        const val FEATURE_COUNT = ASSOCIATIVE_END + 6
    }
}
