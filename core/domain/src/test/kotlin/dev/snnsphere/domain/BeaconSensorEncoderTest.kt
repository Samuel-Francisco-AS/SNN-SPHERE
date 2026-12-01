package dev.snnsphere.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BeaconSensorEncoderTest {
    private val sensoryIds = (0 until 32).map { "sensory-$it" }

    @Test
    fun bearingUsesConsistentLeftRightUpDownChannels() {
        assertBearing(
            target = HabitatPoint(0.25, 0.5),
            expectedDirectionIds = setOf("sensory-0", "sensory-1", "sensory-2"),
        )
        assertBearing(
            target = HabitatPoint(0.75, 0.5),
            expectedDirectionIds = setOf("sensory-3", "sensory-4", "sensory-5"),
        )
        assertBearing(
            target = HabitatPoint(0.5, 0.25),
            expectedDirectionIds = setOf("sensory-6", "sensory-7", "sensory-8"),
        )
        assertBearing(
            target = HabitatPoint(0.5, 0.75),
            expectedDirectionIds = setOf("sensory-9", "sensory-10", "sensory-11"),
        )
    }

    @Test
    fun valenceUsesDisjointContextNeuronsAndDoesNotChangeBearingChannel() {
        val encoder = BeaconSensorEncoder(sensoryIds)
        val agent = MotorState(positionX = 0.5, positionY = 0.5)
        val positive = encoder.encode(
            agent,
            listOf(StimulusBeacon("beacon", HabitatPoint(0.75, 0.5), BeaconValence.POSITIVE)),
        )
        encoder.reset()
        val negative = encoder.encode(
            agent,
            listOf(StimulusBeacon("beacon", HabitatPoint(0.75, 0.5), BeaconValence.NEGATIVE)),
        )

        val bearing = setOf("sensory-3", "sensory-4", "sensory-5")
        assertEquals(bearing + setOf("sensory-12", "sensory-13"), positive)
        assertEquals(bearing + setOf("sensory-14", "sensory-15"), negative)
        assertTrue(positive.intersect(negative).containsAll(bearing))
        assertTrue(positive.intersect(negative).none { it in sensoryIds.subList(12, 16) })
    }

    @Test
    fun normalizedBearingRecruitmentDoesNotDependOnBeaconDistance() {
        val encoder = BeaconSensorEncoder(sensoryIds)
        val agent = MotorState(positionX = 0.5, positionY = 0.5)
        val near = encoder.encode(
            agent,
            listOf(StimulusBeacon("near", HabitatPoint(0.6, 0.5), BeaconValence.POSITIVE)),
        )
        encoder.reset()
        val far = encoder.encode(
            agent,
            listOf(StimulusBeacon("far", HabitatPoint(0.9, 0.5), BeaconValence.POSITIVE)),
        )

        assertEquals(near, far)
    }

    private fun assertBearing(target: HabitatPoint, expectedDirectionIds: Set<String>) {
        val encoder = BeaconSensorEncoder(sensoryIds)
        val recruited = encoder.encode(
            MotorState(positionX = 0.5, positionY = 0.5),
            listOf(StimulusBeacon("beacon", target, BeaconValence.POSITIVE)),
        )
        assertEquals(
            expectedDirectionIds,
            recruited.intersect(sensoryIds.take(12).toSet()),
        )
    }
}
