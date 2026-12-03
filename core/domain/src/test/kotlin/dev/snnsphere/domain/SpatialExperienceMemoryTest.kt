package dev.snnsphere.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class SpatialExperienceMemoryTest {
    private fun experience(
        session: String = "session-a",
        sequence: Long,
        beacon: String = "beacon",
        valence: BeaconValence,
        reward: Double,
        x: Double = 0.25,
        y: Double = 0.5,
        timeMs: Double,
    ) = SpatialExperience(
        sessionId = session,
        sequence = sequence,
        beaconId = beacon,
        valence = valence,
        reward = reward,
        position = HabitatPoint(x, y),
        simulationTimeMs = timeMs,
    )

    @Test
    fun `empty memory has no preference`() {
        val memory = SpatialExperienceMemory()
        val estimate = memory.evaluate("session-a", HabitatPoint(0.5, 0.5), 0.0)

        assertFalse(estimate.hasExperience)
        assertEquals(0.0, estimate.totalEvidence)
        assertEquals(0.0, estimate.preference)
    }

    @Test
    fun `positive and negative histories remain separately inspectable`() {
        val memory = SpatialExperienceMemory()
        memory.record(experience(sequence = 1, valence = BeaconValence.POSITIVE, reward = 0.8, timeMs = 1_000.0))
        memory.record(experience(sequence = 2, valence = BeaconValence.NEGATIVE, reward = -0.4, timeMs = 2_000.0))

        val estimate = memory.evaluate("session-a", HabitatPoint(0.25, 0.5), 2_000.0)

        assertEquals(2, memory.history("session-a").size)
        assertEquals(2, estimate.positiveExperienceCount + estimate.negativeExperienceCount)
        assertTrue(estimate.positiveEvidence > estimate.negativeEvidence)
        assertTrue(estimate.preference > 0.0)
        assertEquals(1, estimate.positiveExperienceCount)
        assertEquals(1, estimate.negativeExperienceCount)
    }

    @Test
    fun `spatial influence is continuous and localized rather than quadrant based`() {
        val memory = SpatialExperienceMemory(
            SpatialExperienceMemoryConfig(spatialSigma = 0.12, temporalHalfLifeMs = 1_000_000.0),
        )
        memory.record(experience(sequence = 1, valence = BeaconValence.POSITIVE, reward = 1.0, x = 0.25, y = 0.5, timeMs = 0.0))

        val nearby = memory.evaluate("session-a", HabitatPoint(0.27, 0.5), 0.0)
        val distant = memory.evaluate("session-a", HabitatPoint(0.85, 0.5), 0.0)

        assertTrue(nearby.positiveEvidence > distant.positiveEvidence)
        assertTrue(distant.positiveEvidence > 0.0, "Gaussian context should remain continuous, not hard-partitioned.")
    }

    @Test
    fun `recent experience gains influence without deleting older history`() {
        val memory = SpatialExperienceMemory(
            SpatialExperienceMemoryConfig(spatialSigma = 0.2, temporalHalfLifeMs = 100_000.0),
        )
        memory.record(experience(sequence = 1, valence = BeaconValence.POSITIVE, reward = 1.0, timeMs = 0.0))
        memory.record(experience(sequence = 2, valence = BeaconValence.NEGATIVE, reward = -1.0, timeMs = 90_000.0))

        val estimate = memory.evaluate("session-a", HabitatPoint(0.25, 0.5), 100_000.0)

        assertTrue(estimate.negativeEvidence > estimate.positiveEvidence)
        assertEquals(2, memory.history("session-a").size)
        assertEquals(1, estimate.positiveExperienceCount)
        assertEquals(1, estimate.negativeExperienceCount)
    }

    @Test
    fun `duplicate event key is ignored and sequence must be monotonic`() {
        val memory = SpatialExperienceMemory()
        val first = experience(sequence = 1, valence = BeaconValence.POSITIVE, reward = 0.5, timeMs = 10.0)

        assertTrue(memory.record(first))
        assertFalse(memory.record(first))
        assertFailsWith<IllegalArgumentException> {
            memory.record(experience(sequence = 3, valence = BeaconValence.POSITIVE, reward = 0.5, timeMs = 12.0))
            memory.record(experience(sequence = 2, valence = BeaconValence.NEGATIVE, reward = -0.5, timeMs = 11.0))
        }
        assertEquals(2, memory.history("session-a").size)
    }

    @Test
    fun `sessions have independent clocks and histories`() {
        val memory = SpatialExperienceMemory()
        memory.record(experience(session = "one", sequence = 1, valence = BeaconValence.POSITIVE, reward = 1.0, timeMs = 5_000.0))
        memory.record(experience(session = "two", sequence = 1, valence = BeaconValence.NEGATIVE, reward = -1.0, timeMs = 0.0))

        val first = memory.evaluate("one", HabitatPoint(0.25, 0.5), 5_000.0)
        val second = memory.evaluate("two", HabitatPoint(0.25, 0.5), 0.0)

        assertTrue(first.preference > 0.0)
        assertTrue(second.preference < 0.0)
        assertEquals(1, memory.history("one").size)
        assertEquals(1, memory.history("two").size)
    }

    @Test
    fun `time cannot move backwards within a session`() {
        val memory = SpatialExperienceMemory()
        memory.record(experience(sequence = 1, valence = BeaconValence.POSITIVE, reward = 0.5, timeMs = 20.0))

        assertFailsWith<IllegalArgumentException> {
            memory.record(experience(sequence = 2, valence = BeaconValence.NEGATIVE, reward = -0.5, timeMs = 19.0))
        }
        assertFailsWith<IllegalArgumentException> {
            memory.evaluate("session-a", HabitatPoint(0.25, 0.5), 19.0)
        }
    }

    @Test
    fun `zero intensity contact is recorded without creating value evidence`() {
        val memory = SpatialExperienceMemory()
        memory.record(experience(sequence = 1, valence = BeaconValence.POSITIVE, reward = 0.0, timeMs = 10.0))

        val estimate = memory.evaluate("session-a", HabitatPoint(0.25, 0.5), 10.0)

        assertTrue(estimate.hasExperience)
        assertEquals(1, estimate.positiveExperienceCount)
        assertEquals(0.0, estimate.totalEvidence)
        assertEquals(0.0, estimate.preference)
    }

    @Test
    fun `clear removes history and sequence bookkeeping`() {
        val memory = SpatialExperienceMemory()
        memory.record(experience(sequence = 1, valence = BeaconValence.POSITIVE, reward = 0.5, timeMs = 10.0))
        memory.clear()

        assertTrue(memory.history("session-a").isEmpty())
        assertTrue(memory.record(experience(sequence = 1, valence = BeaconValence.NEGATIVE, reward = -0.5, timeMs = 0.0)))
    }
}
