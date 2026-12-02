package dev.snnsphere.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BeaconInteractionTaskTest {
    @Test
    fun `interaction records valence location and simulation time once on entry`() {
        val task = BeaconInteractionTask()
        val beacon = StimulusBeacon(
            id = "positive-upper",
            position = HabitatPoint(0.5, 0.3),
            valence = BeaconValence.POSITIVE,
            intensity = 0.8,
            interactionRadius = 0.1,
        )
        val encounterPosition = HabitatPoint(0.52, 0.31)

        val first = task.observe(encounterPosition, listOf(beacon), simulationTimeMs = 12_500.0)
        val continued = task.observe(encounterPosition, listOf(beacon), simulationTimeMs = 18_000.0)

        assertEquals(1, first.size)
        assertEquals(0.8, first.single().reward, 1e-12)
        assertEquals(BeaconValence.POSITIVE, first.single().valence)
        assertEquals(encounterPosition, first.single().position)
        assertEquals(12_500.0, first.single().simulationTimeMs, 1e-12)
        assertTrue(continued.isEmpty(), "Continuous occupancy must not farm repeated experiences.")
    }

    @Test
    fun `leaving and reentering creates a new experience at the new location`() {
        val task = BeaconInteractionTask()
        val beacon = StimulusBeacon(
            id = "negative-lower",
            position = HabitatPoint(0.5, 0.7),
            valence = BeaconValence.NEGATIVE,
            intensity = 0.6,
            interactionRadius = 0.1,
        )

        val entry = task.observe(HabitatPoint(0.5, 0.7), listOf(beacon), simulationTimeMs = 1_000.0)
        task.observe(HabitatPoint(0.2, 0.2), listOf(beacon), simulationTimeMs = 2_000.0)
        val reentryPosition = HabitatPoint(0.49, 0.69)
        val reentry = task.observe(reentryPosition, listOf(beacon), simulationTimeMs = 3_000.0)

        assertEquals(-0.6, entry.single().reward, 1e-12)
        assertEquals(1, reentry.size)
        assertEquals(reentryPosition, reentry.single().position)
        assertEquals(3_000.0, reentry.single().simulationTimeMs, 1e-12)
    }

    @Test
    fun `inactive beacon clears occupancy without generating an experience`() {
        val task = BeaconInteractionTask()
        val beacon = StimulusBeacon(
            id = "beacon",
            position = HabitatPoint(0.5, 0.5),
            valence = BeaconValence.POSITIVE,
            interactionRadius = 0.1,
        )
        task.observe(HabitatPoint(0.5, 0.5), listOf(beacon))
        val inactive = beacon.copy(isActive = false)

        assertTrue(task.observe(HabitatPoint(0.5, 0.5), listOf(inactive)).isEmpty())
        assertEquals(1, task.observe(HabitatPoint(0.5, 0.5), listOf(beacon)).size)
    }
}
