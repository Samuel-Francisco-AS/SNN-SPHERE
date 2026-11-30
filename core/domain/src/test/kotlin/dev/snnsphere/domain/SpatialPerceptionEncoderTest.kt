package dev.snnsphere.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SpatialPerceptionEncoderTest {
    private val ids = (0 until 120).map { "neuron-$it" }

    @Test
    fun centeredStationarySphereProducesNeutralSensoryInput() {
        val encoder = SpatialPerceptionEncoder(ids)
        assertTrue(encoder.encode(MotorState()).isEmpty())
    }

    @Test
    fun positionAndVelocityRecruitTheirDedicatedPopulations() {
        val encoder = SpatialPerceptionEncoder(ids)
        val active = encoder.encode(
            MotorState(positionX = 0.25, positionY = 0.5, velocityX = 0.21),
        )

        // Position-left is population 0; velocity-right is population 5.
        assertEquals((0 until 4).map { "neuron-$it" }.toSet(), active.intersect(ids.take(8).toSet()))
        assertTrue((40 until 44).map { "neuron-$it" }.all(active::contains))
        assertFalse(active.any { it in ids.drop(96) })
    }

    @Test
    fun boundaryProximityIncreasesTowardTheHabitatEdge() {
        val encoder = SpatialPerceptionEncoder(ids)
        val center = encoder.encode(MotorState())
        val nearLeftBoundary = encoder.encode(MotorState(positionX = 0.21))

        val boundaryPopulation = ids.drop(64).take(8).toSet()
        assertTrue(center.intersect(boundaryPopulation).isEmpty())
        assertTrue(nearLeftBoundary.intersect(boundaryPopulation).isNotEmpty())
    }

    @Test
    fun sensoryPopulationIsReservedAndTopologyMustLeaveMotorNeurons() {
        val encoder = SpatialPerceptionEncoder(ids)
        assertEquals(96, encoder.sensoryNeuronIds.size)
        assertEquals(12 * 8, encoder.sensoryNeuronIds.size)
        assertTrue(encoder.sensoryNeuronIds.none { it in ids.drop(96) })
        kotlin.test.assertFailsWith<IllegalArgumentException> {
            SpatialPerceptionEncoder(ids.take(99))
        }
    }

    @Test
    fun detailedEncodingReportsRecruitmentForEverySensoryChannel() {
        val encoder = SpatialPerceptionEncoder(ids)
        val result = encoder.encodeDetailed(MotorState(positionX = 0.25, velocityX = 0.21))

        assertEquals(12, result.recruitedPerChannel.size)
        assertEquals(4, result.recruitedPerChannel.getValue(SpatialSensoryChannel.POSITION_LEFT))
        assertEquals(4, result.recruitedPerChannel.getValue(SpatialSensoryChannel.VELOCITY_RIGHT))
        assertEquals(result.recruitedNeuronIds.size, result.totalRecruited)
        assertEquals(result.recruitedNeuronIds, encoder.encode(MotorState(positionX = 0.25, velocityX = 0.21)))
    }

    @Test
    fun invalidConfigurationIsRejected() {
        kotlin.test.assertFailsWith<IllegalArgumentException> {
            SpatialPerceptionConfig(neuronsPerChannel = 0)
        }
        kotlin.test.assertFailsWith<IllegalArgumentException> {
            SpatialPerceptionConfig(boundarySensingRange = 0.0)
        }
    }
}
