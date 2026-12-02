package dev.snnsphere.domain

import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Deterministic behavioral probes for contextual acquisition, concurrent
 * preferences and reversal. These test the memory model only; no motor policy
 * or SNN learning is claimed by this experiment.
 */
class SpatialExperienceMemoryExperimentTest {
    private val upper = HabitatPoint(0.5, 0.3)
    private val lower = HabitatPoint(0.5, 0.7)

    private fun recordSeries(
        memory: SpatialExperienceMemory,
        session: String,
        startSequence: Long,
        startTimeMs: Double,
        position: HabitatPoint,
        valence: BeaconValence,
        count: Int,
        spacingMs: Double = 1_000.0,
    ): Long {
        var sequence = startSequence
        repeat(count) { index ->
            val reward = if (valence == BeaconValence.POSITIVE) 1.0 else -1.0
            memory.record(
                SpatialExperience(
                    sessionId = session,
                    sequence = sequence++,
                    beaconId = "${session}-${position.y}-${index}",
                    valence = valence,
                    reward = reward,
                    position = position,
                    simulationTimeMs = startTimeMs + index * spacingMs,
                ),
            )
        }
        return sequence
    }

    @Test
    fun `repeated positive experience creates no Beacon probe preference`() {
        val memory = SpatialExperienceMemory(
            SpatialExperienceMemoryConfig(spatialSigma = 0.12, temporalHalfLifeMs = 1_000_000.0),
        )
        recordSeries(memory, "acquisition", 1, 0.0, upper, BeaconValence.POSITIVE, 5)

        val upperProbe = memory.evaluate("acquisition", upper, 10_000.0)
        val lowerProbe = memory.evaluate("acquisition", lower, 10_000.0)

        assertTrue(upperProbe.preference > 0.0)
        assertTrue(upperProbe.preference > lowerProbe.preference)
        assertTrue(upperProbe.positiveExperienceCount == 5)
    }

    @Test
    fun `positive and negative contextual histories coexist without global collapse`() {
        val memory = SpatialExperienceMemory(
            SpatialExperienceMemoryConfig(spatialSigma = 0.12, temporalHalfLifeMs = 1_000_000.0),
        )
        var sequence = recordSeries(memory, "contexts", 1, 0.0, upper, BeaconValence.POSITIVE, 4)
        sequence = recordSeries(memory, "contexts", sequence, 10_000.0, lower, BeaconValence.NEGATIVE, 4)

        val upperEstimate = memory.evaluate("contexts", upper, 20_000.0)
        val lowerEstimate = memory.evaluate("contexts", lower, 20_000.0)

        assertTrue(upperEstimate.preference > 0.0)
        assertTrue(lowerEstimate.preference < 0.0)
        assertTrue(upperEstimate.positiveExperienceCount == 4)
        assertTrue(lowerEstimate.negativeExperienceCount == 4)
    }

    @Test
    fun `consistent recent contingency gradually reverses current tendency`() {
        val memory = SpatialExperienceMemory(
            SpatialExperienceMemoryConfig(spatialSigma = 0.12, temporalHalfLifeMs = 60_000.0),
        )
        var sequence = recordSeries(memory, "reversal", 1, 0.0, upper, BeaconValence.POSITIVE, 5, 1_000.0)
        val before = memory.evaluate("reversal", upper, 4_000.0)
        val nextSequence = recordSeries(memory, "reversal", sequence, 5_000.0, upper, BeaconValence.NEGATIVE, 1, 1_000.0)
        val duringTransition = memory.evaluate("reversal", upper, 5_000.0)
        recordSeries(memory, "reversal", nextSequence, 6_000.0, upper, BeaconValence.NEGATIVE, 7, 1_000.0)
        val after = memory.evaluate("reversal", upper, 12_000.0)

        assertTrue(before.preference > 0.0)
        assertTrue(duringTransition.preference > 0.0, "A single recent event should not abruptly reverse accumulated history.")
        assertTrue(after.preference < 0.0)
        assertTrue(after.negativeEvidence > after.positiveEvidence)
        assertTrue(memory.history("reversal").size == 13)
        assertTrue(memory.history("reversal").first().position == upper)
        assertTrue(memory.history("reversal").last().position == upper)
        assertTrue(after.positiveExperienceCount == 5)
        assertTrue(after.negativeExperienceCount == 8)
    }
}
