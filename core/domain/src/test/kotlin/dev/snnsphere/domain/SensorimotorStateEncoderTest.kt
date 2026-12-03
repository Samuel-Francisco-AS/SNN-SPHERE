package dev.snnsphere.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SensorimotorStateEncoderTest {
    private val ids = (0 until 96).map { "neuron-%03d".format(it) }

    @Test
    fun targetErrorUsesTheFourDirectionalV2SensoryGroups() {
        val encoder = SensorimotorStateEncoder(ids)
        val result = encoder.encode(
            MotorState(positionX = 0.3, positionY = 0.5),
            HabitatPoint(0.7, 0.5),
        )
        assertTrue(result.recruitedNeuronIds.isNotEmpty())
        assertTrue(result.recruitedNeuronIds.all { it in ids.subList(8, 16) })
        assertEquals(0.0, result.intensityPerChannel.getValue(SensorimotorStateChannel.TARGET_LEFT))
        assertTrue(result.intensityPerChannel.getValue(SensorimotorStateChannel.TARGET_RIGHT) > 0.0)
    }

    @Test
    fun velocityIsEncodedSeparatelyFromTargetError() {
        val encoder = SensorimotorStateEncoder(ids)
        val result = encoder.encode(
            MotorState(positionX = 0.5, positionY = 0.5, velocityX = 0.21),
            HabitatPoint(0.5, 0.5),
        )
        assertEquals(0.0, result.intensityPerChannel.getValue(SensorimotorStateChannel.TARGET_RIGHT))
        assertEquals(0.5, result.intensityPerChannel.getValue(SensorimotorStateChannel.VELOCITY_RIGHT))
        assertTrue(result.recruitedNeuronIds.any { it in ids.subList(40, 48) })
        assertTrue(result.recruitedNeuronIds.none { it in ids.subList(8, 32) })
    }

    @Test
    fun zeroStateProducesNoSensoryRecruitmentAndResetClearsPulseHistory() {
        val encoder = SensorimotorStateEncoder(ids)
        val center = HabitatPoint(0.5, 0.5)
        assertEquals(emptySet(), encoder.encode(MotorState(), center).recruitedNeuronIds)
        encoder.encode(MotorState(positionX = 0.51), center)
        encoder.reset()
        assertEquals(emptySet(), encoder.encode(MotorState(), center).recruitedNeuronIds)
    }
}
