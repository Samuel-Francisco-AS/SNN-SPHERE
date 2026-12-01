package dev.snnsphere.domain

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Synthetic contextual-bandit harness: reward is supplied by the environment, not the policy. */
class TdActorPolicyTest {
    private fun state(valence: Double) = SensorimotorCriticState(
        targetErrorX = 0.0,
        targetErrorY = 0.0,
        velocityX = 0.0,
        velocityY = 0.0,
        beaconBearingX = 1.0,
        beaconBearingY = 0.0,
        beaconDistance = 0.5,
        beaconValence = valence,
    )

    @Test
    fun tdErrorTrainsContextualActionPreferencesAndReverses() {
        val actor = TdActorPolicy(learningRate = 0.05, temperature = 2.0)
        val random = Random(741_209)
        val positive = state(1.0)
        val negative = state(-1.0)

        val initial = actor.actionProbabilities(positive)
        assertTrue(initial.values.all { kotlin.math.abs(it - 0.25) < 1e-9 })

        repeat(2_500) {
            trainOne(actor, positive, MotorAction.RIGHT, random)
            trainOne(actor, negative, MotorAction.LEFT, random)
        }
        val acquiredPositive = actor.actionProbabilities(positive)
        val acquiredNegative = actor.actionProbabilities(negative)
        assertTrue(acquiredPositive.getValue(MotorAction.RIGHT) > 0.75, acquiredPositive.toString())
        assertTrue(acquiredNegative.getValue(MotorAction.LEFT) > 0.75, acquiredNegative.toString())

        val snapshot = actor.weightsSnapshot()
        val restored = TdActorPolicy(learningRate = 0.05, temperature = 2.0)
        restored.restoreWeights(snapshot)
        assertEquals(acquiredPositive, restored.actionProbabilities(positive))
        assertEquals(acquiredNegative, restored.actionProbabilities(negative))

        actor.resetEligibility() // new contingency phase; retain learned parameters, clear transient traces
        repeat(5_000) {
            trainOne(actor, positive, MotorAction.LEFT, random)
            trainOne(actor, negative, MotorAction.RIGHT, random)
        }
        val reversedPositive = actor.actionProbabilities(positive)
        val reversedNegative = actor.actionProbabilities(negative)
        assertTrue(reversedPositive.getValue(MotorAction.LEFT) > 0.75, reversedPositive.toString())
        assertTrue(reversedNegative.getValue(MotorAction.RIGHT) > 0.75, reversedNegative.toString())
    }


    @Test
    fun neuralMotorEvidenceCanConditionLearnedActionPreferences() {
        val actor = TdActorPolicy(learningRate = 0.05, temperature = 0.25)
        val random = Random(741_210)
        val context = state(0.0)
        val rightEvidence = SensorimotorActorObservation(
            criticState = context,
            motorEvidence = MotorPopulationEvidence(rightRateHz = 120.0),
        )
        val leftEvidence = SensorimotorActorObservation(
            criticState = context,
            motorEvidence = MotorPopulationEvidence(leftRateHz = 120.0),
        )

        repeat(2_500) {
            trainOne(actor, rightEvidence, MotorAction.RIGHT, random)
            actor.resetEligibility() // each contextual-bandit trial is an independent terminal episode
            trainOne(actor, leftEvidence, MotorAction.LEFT, random)
            actor.resetEligibility()
        }

        val rightProbabilities = actor.actionProbabilities(rightEvidence)
        val leftProbabilities = actor.actionProbabilities(leftEvidence)
        assertTrue(
            rightProbabilities.getValue(MotorAction.RIGHT) > 0.75,
            rightProbabilities.toString(),
        )
        assertTrue(
            leftProbabilities.getValue(MotorAction.LEFT) > 0.75,
            leftProbabilities.toString(),
        )
    }


    @Test
    fun policyDiagnosticsExposeContextAndMotorFeatureScaleSeparately() {
        val actor = TdActorPolicy(learningRate = 0.05, temperature = 0.5)
        val context = state(0.0)
        val rates = MotorPopulationEvidence(
            leftRateHz = 4.0,
            rightRateHz = 2.0,
            upRateHz = 1.0,
            downRateHz = 3.0,
            referenceRateHz = 500.0,
        )
        val baseline = actor.policyDiagnostics(SensorimotorActorObservation(context, rates))
        val calibrated = actor.policyDiagnostics(
            SensorimotorActorObservation(
                context,
                rates.copy(referenceRateHz = 10.0),
            ),
        )

        assertEquals(baseline.contextFeatureL2Norm, calibrated.contextFeatureL2Norm)
        assertEquals(
            baseline.motorFeatureL2Norm * 50.0,
            calibrated.motorFeatureL2Norm,
            1e-9,
        )
        assertTrue(baseline.motorContributions.values.all { it == 0.0 })
        assertTrue(calibrated.motorContributions.values.all { it == 0.0 })

        repeat(20) {
            actor.observe(
                SensorimotorActorObservation(context, rates.copy(referenceRateHz = 10.0)),
                MotorAction.RIGHT,
                tdError = 1.0,
            )
        }
        val trained = actor.policyDiagnostics(
            SensorimotorActorObservation(context, rates.copy(referenceRateHz = 10.0)),
        )
        assertTrue(trained.motorContributions.values.any { kotlin.math.abs(it) > 0.0 })
        assertTrue(trained.contextContributions.values.any { kotlin.math.abs(it) > 0.0 })
        assertEquals(
            trained.logits.getValue(MotorAction.LEFT),
            (trained.contextContributions.getValue(MotorAction.LEFT) +
                trained.motorContributions.getValue(MotorAction.LEFT)) / 0.5,
        )
    }


    @Test
    fun associativeOpponentEvidenceCanConditionLearnedActionPreferences() {
        val actor = TdActorPolicy(learningRate = 0.05, temperature = 0.25)
        val random = Random(741_211)
        val context = state(0.0)
        val rightEvidence = SensorimotorActorObservation(
            criticState = context,
            associativeEvidence = AssociativePopulationEvidence(rightRateHz = 50.0),
        )
        val leftEvidence = SensorimotorActorObservation(
            criticState = context,
            associativeEvidence = AssociativePopulationEvidence(leftRateHz = 50.0),
        )

        repeat(2_500) {
            trainOne(actor, rightEvidence, MotorAction.RIGHT, random)
            actor.resetEligibility()
            trainOne(actor, leftEvidence, MotorAction.LEFT, random)
            actor.resetEligibility()
        }

        val rightProbabilities = actor.actionProbabilities(rightEvidence)
        val leftProbabilities = actor.actionProbabilities(leftEvidence)
        assertTrue(rightProbabilities.getValue(MotorAction.RIGHT) > 0.75, rightProbabilities.toString())
        assertTrue(leftProbabilities.getValue(MotorAction.LEFT) > 0.75, leftProbabilities.toString())
    }

    @Test
    fun policyDiagnosticsSeparateAssociativeAndMotorNeuralContributions() {
        val actor = TdActorPolicy(learningRate = 0.05, temperature = 0.5)
        val observation = SensorimotorActorObservation(
            criticState = state(0.0),
            motorEvidence = MotorPopulationEvidence(rightRateHz = 5.0, referenceRateHz = 10.0),
            associativeEvidence = AssociativePopulationEvidence(
                leftRateHz = 10.0,
                rightRateHz = 30.0,
                referenceRateHz = 50.0,
            ),
        )
        repeat(30) {
            actor.observe(observation, MotorAction.RIGHT, tdError = 1.0)
        }
        val diagnostics = actor.policyDiagnostics(observation)
        assertTrue(diagnostics.associativeContributions.values.any { kotlin.math.abs(it) > 0.0 })
        assertTrue(diagnostics.motorContributions.values.any { kotlin.math.abs(it) > 0.0 })
        diagnostics.logits.forEach { (action, logit) ->
            assertEquals(
                logit,
                (diagnostics.contextContributions.getValue(action) +
                    diagnostics.neuralContributions.getValue(action)) / 0.5,
                1e-12,
            )
        }
        assertTrue(diagnostics.neuralFeatureL2Norm > 0.0)
        assertTrue(diagnostics.contextFeatureL2Norm > 0.0)
    }

    @Test
    fun negativeTdErrorReducesSelectedActionPreference() {
        val actor = TdActorPolicy(learningRate = 0.05, temperature = 0.5)
        val context = state(1.0)
        val before = actor.actionProbabilities(context).getValue(MotorAction.RIGHT)
        repeat(20) { actor.observe(context, MotorAction.RIGHT, tdError = -1.0) }
        val after = actor.actionProbabilities(context).getValue(MotorAction.RIGHT)
        assertTrue(after < before, "Expected negative TD error to reduce selected action probability.")
    }


    private fun trainOne(
        actor: TdActorPolicy,
        observation: SensorimotorActorObservation,
        rewardedAction: MotorAction,
        random: Random,
    ) {
        val selected = actor.selectAction(observation, random)
        val reward = if (selected == rewardedAction) 1.0 else -1.0
        actor.observe(observation, selected, tdError = reward)
    }

    private fun trainOne(
        actor: TdActorPolicy,
        state: SensorimotorCriticState,
        rewardedAction: MotorAction,
        random: Random,
    ) {
        val selected = actor.selectAction(state, random)
        val reward = if (selected == rewardedAction) 1.0 else -1.0
        actor.observe(state, selected, tdError = reward)
    }
}
