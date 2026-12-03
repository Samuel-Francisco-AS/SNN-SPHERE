package dev.snnsphere.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class SensorimotorTdCriticTest {
    private val neutral = SensorimotorCriticState(
        targetErrorX = 0.0,
        targetErrorY = 0.0,
        velocityX = 0.0,
        velocityY = 0.0,
    )

    @Test
    fun missingBeaconUsesNeutralZeroDistanceFeature() {
        assertEquals(0.0, neutral.beaconDistance, 1e-12)
        assertEquals(0.0, SensorimotorTdCritic().evaluate(neutral), 1e-12)
    }

    @Test
    fun startsWithZeroValueAndZeroWeights() {
        val critic = SensorimotorTdCritic()

        assertEquals(0.0, critic.evaluate(neutral), 1e-12)
        assertTrue(critic.weightsSnapshot().all { it == 0.0 })
    }

    @Test
    fun terminalTransitionUsesRewardWithoutBootstrap() {
        val critic = SensorimotorTdCritic(learningRate = 0.1, discountFactor = 0.9)

        val update = critic.update(
            state = neutral,
            reward = 0.5,
            nextState = null,
            terminal = true,
        )

        assertEquals(0.0, update.currentValue, 1e-12)
        assertEquals(0.0, update.nextValue, 1e-12)
        assertEquals(0.5, update.tdTarget, 1e-12)
        assertEquals(0.5, update.tdError, 1e-12)
        assertEquals(0.05, critic.evaluate(neutral), 1e-12)
    }

    @Test
    fun nonTerminalTransitionBootstrapsDiscountedNextValue() {
        val critic = SensorimotorTdCritic(learningRate = 1.0, discountFactor = 0.5)
        critic.update(state = neutral, reward = 0.4, nextState = null, terminal = true)

        val update = critic.update(
            state = neutral,
            reward = 0.0,
            nextState = neutral,
            terminal = false,
        )

        assertEquals(0.4, update.currentValue, 1e-12)
        assertEquals(0.4, update.nextValue, 1e-12)
        assertEquals(0.2, update.tdTarget, 1e-12)
        assertEquals(-0.2, update.tdError, 1e-12)
        assertEquals(0.2, critic.evaluate(neutral), 1e-12)
    }

    @Test
    fun positiveAndNegativePredictionErrorsMoveValueInExpectedDirection() {
        val critic = SensorimotorTdCritic(learningRate = 0.1)
        val fartherState = SensorimotorCriticState(0.8, 0.0, 0.0, 0.0)
        val initial = critic.evaluate(fartherState)

        critic.update(fartherState, reward = 0.6, nextState = null, terminal = true)
        val afterPositive = critic.evaluate(fartherState)
        assertTrue(afterPositive > initial)

        critic.update(fartherState, reward = -0.6, nextState = null, terminal = true)
        val afterNegative = critic.evaluate(fartherState)
        assertTrue(afterNegative < afterPositive)
    }

    @Test
    fun repeatedConsistentTerminalReturnsAreLearned() {
        val critic = SensorimotorTdCritic(learningRate = 0.1)
        repeat(100) {
            critic.update(neutral, reward = 0.7, nextState = null, terminal = true)
        }

        assertTrue(critic.evaluate(neutral) > 0.65)
        assertTrue(critic.evaluate(neutral) <= 1.0)
    }

    @Test
    fun resetRestoresZeroValueAndWeightsSnapshotIsDefensive() {
        val critic = SensorimotorTdCritic()
        critic.update(neutral, reward = 0.5, nextState = null, terminal = true)
        val snapshot = critic.weightsSnapshot()

        critic.reset()

        assertTrue(snapshot.any { it != 0.0 })
        assertEquals(0.0, critic.evaluate(neutral), 1e-12)
        assertTrue(critic.weightsSnapshot().all { it == 0.0 })
    }

    @Test
    fun rejectsMissingBootstrapStateAndInvalidInputs() {
        val critic = SensorimotorTdCritic()

        assertFailsWith<IllegalArgumentException> {
            critic.update(neutral, reward = 0.0, nextState = null, terminal = false)
        }
        assertFailsWith<IllegalArgumentException> {
            critic.update(neutral, reward = 1.1, nextState = neutral, terminal = false)
        }
        assertFailsWith<IllegalArgumentException> {
            SensorimotorTdCritic(learningRate = 0.0)
        }
        assertFailsWith<IllegalArgumentException> {
            SensorimotorTdCritic(discountFactor = 1.1)
        }
        assertFailsWith<IllegalArgumentException> {
            SensorimotorCriticState(1.1, 0.0, 0.0, 0.0)
        }
    }

    @Test
    fun criticWeightsCanBeRestoredAndRejectInvalidSnapshotsAtomically() {
        val source = SensorimotorTdCritic(learningRate = 0.1)
        source.update(neutral, reward = 0.5, nextState = null, terminal = true)
        val snapshot = source.weightsSnapshot()

        val restored = SensorimotorTdCritic(learningRate = 0.1)
        restored.restoreWeights(snapshot)
        assertEquals(source.evaluate(neutral), restored.evaluate(neutral), 1e-12)
        assertEquals(snapshot, restored.weightsSnapshot())

        val beforeInvalidRestore = restored.weightsSnapshot()
        assertFailsWith<IllegalArgumentException> {
            restored.restoreWeights(listOf(0.0))
        }
        assertFailsWith<IllegalArgumentException> {
            restored.restoreWeights(List(snapshot.size) { Double.NaN })
        }
        assertEquals(beforeInvalidRestore, restored.weightsSnapshot())
    }
    @Test
    fun criticSeparatesOtherwiseIdenticalPositiveAndNegativeBeaconStates() {
        val critic = SensorimotorTdCritic(learningRate = 0.1)
        val positive = neutral.copy(
            beaconBearingX = 1.0,
            beaconDistance = 0.5,
            beaconValence = 1.0,
        )
        val negative = positive.copy(beaconValence = -1.0)

        critic.update(positive, reward = 0.8, nextState = null, terminal = true)

        assertTrue(critic.evaluate(positive) > critic.evaluate(negative))
    }

}


