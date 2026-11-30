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
    fun detailedEncodingReportsRecruitmentAndContinuousIntensityForEveryChannel() {
        val encoder = SpatialPerceptionEncoder(ids)
        val result = encoder.encodeDetailed(MotorState(positionX = 0.25, velocityX = 0.21))

        assertEquals(12, result.recruitedPerChannel.size)
        assertEquals(4, result.recruitedPerChannel.getValue(SpatialSensoryChannel.POSITION_LEFT))
        assertEquals(4, result.recruitedPerChannel.getValue(SpatialSensoryChannel.VELOCITY_RIGHT))
        assertEquals(0.5, result.signalIntensityPerChannel.getValue(SpatialSensoryChannel.VELOCITY_RIGHT))
        assertEquals(result.recruitedNeuronIds.size, result.totalRecruited)
        assertEquals(
            result.recruitedNeuronIds,
            SpatialPerceptionEncoder(ids).encode(MotorState(positionX = 0.25, velocityX = 0.21)),
        )
    }

    @Test
    fun lowContinuousVelocityIsPreservedAcrossSamplesInsteadOfBeingTruncatedToZero() {
        val encoder = SpatialPerceptionEncoder(ids)
        val slowMotion = MotorState(velocityX = 0.006)
        var recruitedSamples = 0

        repeat(100) {
            val encoding = encoder.encodeDetailed(slowMotion)
            recruitedSamples += encoding.recruitedPerChannel.getValue(SpatialSensoryChannel.VELOCITY_RIGHT)
            assertEquals(
                0.006 / 0.42,
                encoding.signalIntensityPerChannel.getValue(SpatialSensoryChannel.VELOCITY_RIGHT),
                absoluteTolerance = 1e-12,
            )
        }

        val expected = (100.0 * 8.0 * 0.006 / 0.42)
        assertTrue(recruitedSamples in (expected.toInt()..kotlin.math.ceil(expected).toInt()))
        assertTrue(recruitedSamples > 0)
    }


    @Test
    fun lowVelocityPulseDensityIsDistributedAcrossTheWholeChannelPopulation() {
        val encoder = SpatialPerceptionEncoder(ids)
        val counts = IntArray(8)
        repeat(100) {
            encoder.encode(MotorState(velocityX = 0.006)).forEach { id ->
                val index = ids.indexOf(id)
                if (index in 40 until 48) counts[index - 40]++
            }
        }

        assertTrue(counts.all { it > 0 })
        assertTrue(counts.maxOrNull()!! - counts.minOrNull()!! <= 1)
    }

    @Test
    fun highIntensityRecruitmentRotatesAcrossTheChannelInsteadOfRepeatingTheSamePrefix() {
        val encoder = SpatialPerceptionEncoder(ids)
        val channelCounts = IntArray(8)
        repeat(2) {
            encoder.encode(MotorState(velocityX = 0.21)).forEach { id ->
                val index = ids.indexOf(id)
                if (index in 40 until 48) channelCounts[index - 40]++
            }
        }

        assertTrue(channelCounts.all { it == 1 })
    }

    @Test
    fun fractionalAccumulatorsAreIndependentAndCanBeReset() {
        val encoder = SpatialPerceptionEncoder(ids)
        val rightward = MotorState(velocityX = 0.006)
        repeat(8) { encoder.encode(rightward) }
        encoder.reset()

        val afterReset = encoder.encode(rightward)
        assertTrue(afterReset.none { it in ids.drop(40).take(8) })

        val leftward = encoder.encode(MotorState(velocityX = -0.006))
        assertTrue(leftward.none { it in ids.drop(40).take(8) })

        val rotating = SpatialPerceptionEncoder(ids)
        rotating.encode(MotorState(velocityX = 0.21))
        rotating.reset()
        val afterCursorReset = rotating.encode(MotorState(velocityX = 0.21))
        assertEquals((40 until 44).map { ids[it] }.toSet(), afterCursorReset.intersect(ids.drop(40).take(8).toSet()))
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
