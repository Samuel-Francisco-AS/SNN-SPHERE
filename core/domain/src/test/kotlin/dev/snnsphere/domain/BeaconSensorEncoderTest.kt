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
        val beacon = StimulusBeacon("beacon", HabitatPoint(0.75, 0.5), BeaconValence.POSITIVE)
        val positive = encodeForFrames(encoder, agent, beacon, frames = 4)
        encoder.reset()
        val negative = encodeForFrames(encoder, agent, beacon.copy(valence = BeaconValence.NEGATIVE), frames = 4)

        val bearing = setOf("sensory-3", "sensory-4", "sensory-5")
        assertEquals(bearing + setOf("sensory-12", "sensory-13"), positive)
        assertEquals(bearing + setOf("sensory-14", "sensory-15"), negative)
        assertTrue(positive.intersect(negative).containsAll(bearing))
        assertTrue(positive.intersect(negative).none { it in sensoryIds.subList(12, 16) })
    }

    @Test
    fun proximityGradientRecruitmentIncreasesAsSphereApproaches() {
        val agent = MotorState(positionX = 0.5, positionY = 0.5)
        val nearEncoder = BeaconSensorEncoder(sensoryIds)
        val farEncoder = BeaconSensorEncoder(sensoryIds)
        val nearBeacon = StimulusBeacon("near", HabitatPoint(0.7, 0.5), BeaconValence.POSITIVE)
        val farBeacon = StimulusBeacon("far", HabitatPoint(0.5, 0.5 + 0.7), BeaconValence.POSITIVE)

        val near = encodeForFrames(nearEncoder, agent, nearBeacon, frames = 10)
        val far = encodeForFrames(farEncoder, agent, farBeacon, frames = 10)

        val directionalIds = sensoryIds.take(12).toSet()
        val valenceIds = sensoryIds.subList(12, 16).toSet()
        assertTrue(near.intersect(directionalIds).size > far.intersect(directionalIds).size)
        assertTrue(near.intersect(valenceIds).size > far.intersect(valenceIds).size)
    }

    @Test
    fun beaconOutsideInfluenceRadiusProducesNoSensoryRecruitment() {
        val encoder = BeaconSensorEncoder(sensoryIds)
        val beacon = StimulusBeacon(
            id = "distant",
            position = HabitatPoint(1.0, 0.5),
            valence = BeaconValence.POSITIVE,
            influenceRadius = 0.2,
        )
        assertTrue(encoder.encode(MotorState(positionX = 0.5, positionY = 0.5), listOf(beacon)).isEmpty())
    }

    private fun assertBearing(target: HabitatPoint, expectedDirectionIds: Set<String>) {
        val encoder = BeaconSensorEncoder(sensoryIds)
        val recruited = encodeForFrames(
            encoder,
            MotorState(positionX = 0.5, positionY = 0.5),
            StimulusBeacon("beacon", target, BeaconValence.POSITIVE),
            frames = 4,
        )
        assertEquals(
            expectedDirectionIds,
            recruited.intersect(sensoryIds.take(12).toSet()),
        )
    }

    private fun encodeForFrames(
        encoder: BeaconSensorEncoder,
        agent: MotorState,
        beacon: StimulusBeacon,
        frames: Int,
    ): Set<String> = buildSet {
        repeat(frames) { addAll(encoder.encode(agent, listOf(beacon))) }
    }
}
