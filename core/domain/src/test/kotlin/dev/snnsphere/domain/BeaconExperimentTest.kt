package dev.snnsphere.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BeaconExperimentTest {
    @Test
    fun interactionEmitsRewardOnlyOnEntryAndCanEmitPenalty() {
        val task = BeaconInteractionTask()
        val beacon = StimulusBeacon(
            id = "b1",
            position = HabitatPoint(0.5, 0.5),
            valence = BeaconValence.NEGATIVE,
            intensity = 0.7,
            interactionRadius = 0.1,
        )

        val first = task.observe(HabitatPoint(0.5, 0.5), listOf(beacon))
        val stillInside = task.observe(HabitatPoint(0.51, 0.5), listOf(beacon))
        val afterExitAndReentry = task.observe(HabitatPoint(0.8, 0.8), listOf(beacon)) +
            task.observe(HabitatPoint(0.5, 0.5), listOf(beacon))

        assertEquals(-0.7, first.single().reward, 1e-9)
        assertTrue(stillInside.isEmpty())
        assertEquals(-0.7, afterExitAndReentry.single().reward, 1e-9)
    }

    @Test
    fun sensorEncodingSeparatesBearingFromValenceContext() {
        val ids = (0 until 32).map { "sensory-$it" }
        val position = HabitatPoint(0.8, 0.2)
        val agent = MotorState(positionX = 0.5, positionY = 0.5)
        val positive = StimulusBeacon("same", position, BeaconValence.POSITIVE)
        val negative = positive.copy(valence = BeaconValence.NEGATIVE)

        val positiveTargets = encodeForFrames(BeaconSensorEncoder(ids), agent, positive, 8)
        val negativeTargets = encodeForFrames(BeaconSensorEncoder(ids), agent, negative, 8)
        val positiveContext = setOf(ids[12], ids[13])
        val negativeContext = setOf(ids[14], ids[15])

        assertEquals(positiveContext, positiveTargets - negativeTargets)
        assertEquals(negativeContext, negativeTargets - positiveTargets)
    }

    @Test
    fun controllerLimitsBeaconsAndAllowsValenceReversalWithoutChangingIdentity() {
        val controller = BeaconExperimentController(maximumBeacons = 2)
        val first = controller.create(HabitatPoint(0.2, 0.3), BeaconValence.POSITIVE, 0.4)
        controller.create(HabitatPoint(0.8, 0.7), BeaconValence.NEGATIVE, 0.6)

        val reversed = first.copy(valence = BeaconValence.NEGATIVE)
        controller.update(reversed)

        assertEquals(first.id, controller.beacons.value.first().id)
        assertEquals(0.205, controller.beacons.value.first().position.x, 1e-9)
        assertEquals(BeaconValence.NEGATIVE, controller.beacons.value.first().valence)
        try {
            controller.create(HabitatPoint(0.5, 0.5), BeaconValence.POSITIVE, 0.5)
            throw AssertionError("Expected maximum Beacon count to be enforced.")
        } catch (_: IllegalArgumentException) {
            // Expected.
        }
    }

    @Test
    fun directionalRecruitmentIncreasesAsAgentApproachesBeacon() {
        val ids = (0 until 32).map { "sensory-$it" }
        val beacon = StimulusBeacon(
            id = "b1",
            position = HabitatPoint(0.8, 0.5),
            valence = BeaconValence.POSITIVE,
        )
        val far = encodeForFrames(
            BeaconSensorEncoder(ids),
            MotorState(positionX = 0.2, positionY = 0.5),
            beacon,
            10,
        )
        val near = encodeForFrames(
            BeaconSensorEncoder(ids),
            MotorState(positionX = 0.6, positionY = 0.5),
            beacon,
            10,
        )

        assertTrue(near.size > far.size)
    }

    @Test
    fun inactiveBeaconDoesNotRecruitSensoryNeurons() {
        val ids = (0 until 32).map { "sensory-$it" }
        val encoder = BeaconSensorEncoder(ids)
        val inactive = StimulusBeacon(
            id = "inactive",
            position = HabitatPoint(0.8, 0.5),
            valence = BeaconValence.POSITIVE,
            isActive = false,
        )

        assertTrue(encoder.encode(MotorState(), listOf(inactive)).isEmpty())
    }

    @Test
    fun simultaneousBeaconsUseDisjointBearingAndValencePopulations() {
        val ids = (0 until 32).map { "sensory-$it" }
        val encoder = BeaconSensorEncoder(ids)
        val agent = MotorState(positionX = 0.5, positionY = 0.5)
        val positiveRight = StimulusBeacon(
            id = "a",
            position = HabitatPoint(0.8, 0.5),
            valence = BeaconValence.POSITIVE,
        )
        val negativeLeft = StimulusBeacon(
            id = "b",
            position = HabitatPoint(0.2, 0.5),
            valence = BeaconValence.NEGATIVE,
        )

        val recruited = buildSet {
            repeat(8) { addAll(encoder.encode(agent, listOf(negativeLeft, positiveRight))) }
        }

        assertTrue((3..5).map { ids[it] }.all(recruited::contains))
        assertTrue((12..13).map { ids[it] }.all(recruited::contains))
        assertTrue((16..18).map { ids[it] }.all(recruited::contains))
        assertTrue((30..31).map { ids[it] }.all(recruited::contains))
        assertEquals(10, recruited.size)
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
