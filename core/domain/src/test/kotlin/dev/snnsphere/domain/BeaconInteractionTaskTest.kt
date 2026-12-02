package dev.snnsphere.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BeaconInteractionTaskTest {
    @Test
    fun `body edge contact starts one experience without center overlap`() {
        val task = BeaconInteractionTask(sphereBodyRadius = 0.17)
        val beacon = StimulusBeacon(
            id = "positive-upper",
            position = HabitatPoint(0.5, 0.3),
            valence = BeaconValence.POSITIVE,
            intensity = 0.8,
            interactionRadius = 0.055,
        )
        val edgeContactPosition = HabitatPoint(0.5, 0.47)

        val first = task.observe(edgeContactPosition, listOf(beacon), simulationTimeMs = 12_500.0)
        val continued = task.observe(edgeContactPosition, listOf(beacon), simulationTimeMs = 18_000.0)

        assertEquals(1, first.size)
        assertEquals(0.8, first.single().reward, 1e-12)
        assertEquals(0.17, first.single().bodyRadius, 1e-12)
        assertEquals(0.17, first.single().distance, 1e-12)
        assertEquals(0.0, first.single().surfaceDistance, 1e-12)
        assertEquals(edgeContactPosition, first.single().position)
        assertEquals(12_500.0, first.single().simulationTimeMs, 1e-12)
        assertTrue(continued.isEmpty(), "Continuous body contact must not farm repeated experiences.")
    }

    @Test
    fun `contact uses body radius plus Beacon clearance`() {
        val task = BeaconInteractionTask(sphereBodyRadius = 0.17)
        val beacon = StimulusBeacon(
            id = "negative",
            position = HabitatPoint(0.5, 0.5),
            valence = BeaconValence.NEGATIVE,
            intensity = 0.6,
            interactionRadius = 0.05,
        )

        val outside = task.observe(HabitatPoint(0.5, 0.721), listOf(beacon))
        val inside = task.observe(HabitatPoint(0.5, 0.719), listOf(beacon))

        assertTrue(outside.isEmpty())
        assertEquals(-0.6, inside.single().reward, 1e-12)
        assertEquals(0.219, inside.single().distance, 1e-12)
        assertEquals(0.049, inside.single().surfaceDistance, 1e-12)
    }

    @Test
    fun `leaving and reentering creates a new experience and an exit transition`() {
        val task = BeaconInteractionTask()
        val beacon = StimulusBeacon(
            id = "negative-lower",
            position = HabitatPoint(0.5, 0.7),
            valence = BeaconValence.NEGATIVE,
            intensity = 0.6,
            interactionRadius = 0.1,
        )

        val entry = task.observeTransitions(HabitatPoint(0.5, 0.7), listOf(beacon), 1_000.0)
        val exit = task.observeTransitions(HabitatPoint(0.2, 0.2), listOf(beacon), 2_000.0)
        val reentryPosition = HabitatPoint(0.49, 0.69)
        val reentry = task.observeTransitions(reentryPosition, listOf(beacon), 3_000.0)

        assertEquals(-0.6, entry.entries.single().reward, 1e-12)
        assertEquals(BeaconContactExitReason.LEFT_CONTACT, exit.exits.single().reason)
        assertEquals(2_000.0, exit.exits.single().simulationTimeMs, 1e-12)
        assertEquals(1, reentry.entries.size)
        assertEquals(reentryPosition, reentry.entries.single().position)
    }

    @Test
    fun `exit reports minimum center and surface distance during contact`() {
        val task = BeaconInteractionTask(sphereBodyRadius = 0.17)
        val beacon = StimulusBeacon(
            id = "tracked-contact",
            position = HabitatPoint(0.5, 0.5),
            valence = BeaconValence.NEGATIVE,
            interactionRadius = 0.1,
        )

        task.observeTransitions(HabitatPoint(0.75, 0.5), listOf(beacon), 1_000.0)
        task.observeTransitions(HabitatPoint(0.68, 0.5), listOf(beacon), 2_000.0)
        val exit = task.observeTransitions(HabitatPoint(0.9, 0.5), listOf(beacon), 3_000.0)

        assertEquals(0.18, exit.exits.single().minimumCenterDistance!!, 1e-12)
        assertEquals(0.01, exit.exits.single().minimumSurfaceDistance!!, 1e-12)
        assertEquals(0.4, exit.exits.single().distance!!, 1e-12)
    }

    @Test
    fun `deactivation clears occupancy and emits unavailable exit without experience`() {
        val task = BeaconInteractionTask()
        val beacon = StimulusBeacon(
            id = "beacon",
            position = HabitatPoint(0.5, 0.5),
            valence = BeaconValence.POSITIVE,
            interactionRadius = 0.1,
        )
        task.observe(HabitatPoint(0.5, 0.5), listOf(beacon))
        val inactive = beacon.copy(isActive = false)

        val deactivated = task.observeTransitions(HabitatPoint(0.5, 0.5), listOf(inactive))
        val reactivated = task.observeTransitions(HabitatPoint(0.5, 0.5), listOf(beacon))

        assertTrue(deactivated.entries.isEmpty())
        assertEquals(BeaconContactExitReason.BEACON_UNAVAILABLE, deactivated.exits.single().reason)
        assertEquals(1, reactivated.entries.size)
    }
}
