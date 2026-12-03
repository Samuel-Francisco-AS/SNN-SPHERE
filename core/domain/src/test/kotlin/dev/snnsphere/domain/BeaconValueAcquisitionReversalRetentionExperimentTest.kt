package dev.snnsphere.domain

import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Round 3 controlled experiment for the existing Beacon-conditioned TD value
 * critic. It tests value acquisition, simultaneous discrimination, reversal,
 * reward-free retention, and parameter snapshot restoration.
 *
 * This is deliberately not described as policy learning: the Critic estimates
 * state value and is not an action selector. Snapshot restoration is in-memory;
 * it does not validate Android disk persistence.
 */
class BeaconValueAcquisitionReversalRetentionExperimentTest {
    @Test
    fun acquiresDiscriminatesReversesAndRetainsBeaconValuesAcrossSnapshotRestore() {
        val critic = SensorimotorTdCritic(learningRate = LEARNING_RATE, discountFactor = DISCOUNT)
        val positiveBeacon = beaconState(valence = 1.0)
        val negativeBeacon = beaconState(valence = -1.0)
        val rows = mutableListOf<ExperimentRow>()

        rows += row("BASELINE", critic, positiveBeacon, negativeBeacon)

        // Both contingencies are experienced in each acquisition block.
        repeat(ACQUISITION_EPISODES) {
            critic.update(positiveBeacon, reward = 1.0, nextState = null, terminal = true)
            critic.update(negativeBeacon, reward = -1.0, nextState = null, terminal = true)
        }
        rows += row("ACQUISITION_DISCRIMINATION", critic, positiveBeacon, negativeBeacon)
        assertTrue(critic.evaluate(positiveBeacon) > MINIMUM_ACQUIRED_VALUE)
        assertTrue(critic.evaluate(negativeBeacon) < -MINIMUM_ACQUIRED_VALUE)

        // Reward removal means no parameter updates: values should remain stable.
        val acquiredSnapshot = critic.weightsSnapshot()
        val acquiredPositive = critic.evaluate(positiveBeacon)
        val acquiredNegative = critic.evaluate(negativeBeacon)
        repeat(REWARD_FREE_OBSERVATIONS) {
            critic.evaluate(positiveBeacon)
            critic.evaluate(negativeBeacon)
        }
        assertEquals(acquiredSnapshot, critic.weightsSnapshot())
        assertEquals(acquiredPositive, critic.evaluate(positiveBeacon), VALUE_TOLERANCE)
        assertEquals(acquiredNegative, critic.evaluate(negativeBeacon), VALUE_TOLERANCE)
        rows += row("REWARD_FREE_RETENTION", critic, positiveBeacon, negativeBeacon)

        // Restore the consolidated parameter snapshot into a fresh Critic instance.
        val restored = SensorimotorTdCritic(learningRate = LEARNING_RATE, discountFactor = DISCOUNT)
        restored.restoreWeights(acquiredSnapshot)
        assertEquals(acquiredSnapshot, restored.weightsSnapshot())
        assertEquals(acquiredPositive, restored.evaluate(positiveBeacon), VALUE_TOLERANCE)
        assertEquals(acquiredNegative, restored.evaluate(negativeBeacon), VALUE_TOLERANCE)
        rows += row("IN_MEMORY_SNAPSHOT_RESTORE", restored, positiveBeacon, negativeBeacon)

        // Reverse the reward contingencies without changing either state/Beacon.
        repeat(REVERSAL_EPISODES) {
            restored.update(positiveBeacon, reward = -1.0, nextState = null, terminal = true)
            restored.update(negativeBeacon, reward = 1.0, nextState = null, terminal = true)
        }
        rows += row("VALENCE_CONTINGENCY_REVERSAL", restored, positiveBeacon, negativeBeacon)
        assertTrue(restored.evaluate(positiveBeacon) < -MINIMUM_ACQUIRED_VALUE)
        assertTrue(restored.evaluate(negativeBeacon) > MINIMUM_ACQUIRED_VALUE)

        val report = writeCsv(rows)
        println("SNN_BEACON_VALUE_EXPERIMENT_REPORT=${report.toAbsolutePath()}")
        rows.forEach {
            println("SNN_BEACON_VALUE_STAGE stage=${it.stage} positive=${it.positiveValue} negative=${it.negativeValue}")
        }
    }

    private fun beaconState(valence: Double) = SensorimotorCriticState(
        targetErrorX = 0.0,
        targetErrorY = 0.0,
        velocityX = 0.0,
        velocityY = 0.0,
        beaconBearingX = 1.0,
        beaconBearingY = 0.0,
        beaconDistance = 0.5,
        beaconValence = valence,
    )

    private fun row(
        stage: String,
        critic: SensorimotorTdCritic,
        positive: SensorimotorCriticState,
        negative: SensorimotorCriticState,
    ) = ExperimentRow(stage, critic.evaluate(positive), critic.evaluate(negative))

    private fun writeCsv(rows: List<ExperimentRow>): Path {
        val csv = buildString {
            appendLine("stage,positive_beacon_value,negative_beacon_value,value_gap")
            rows.forEach {
                appendLine("${it.stage},${it.positiveValue},${it.negativeValue},${it.positiveValue - it.negativeValue}")
            }
        }
        val directory = Path.of("build", "reports", "experiments")
        Files.createDirectories(directory)
        return directory.resolve(REPORT_FILE).also { Files.writeString(it, csv) }
    }

    private data class ExperimentRow(
        val stage: String,
        val positiveValue: Double,
        val negativeValue: Double,
    )

    private companion object {
        const val LEARNING_RATE = 0.05
        const val DISCOUNT = 0.95
        const val ACQUISITION_EPISODES = 100
        const val REWARD_FREE_OBSERVATIONS = 50
        const val REVERSAL_EPISODES = 300
        const val MINIMUM_ACQUIRED_VALUE = 0.8
        const val VALUE_TOLERANCE = 1e-12
        const val REPORT_FILE = "beacon-value-acquisition-reversal-retention.csv"
    }
}
