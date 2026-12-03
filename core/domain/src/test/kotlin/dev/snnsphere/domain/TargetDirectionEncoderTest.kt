package dev.snnsphere.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TargetDirectionEncoderTest {
    private val ids = (0 until 96).map { "neuron-%03d".format(it) }

    @Test
    fun rightwardTargetRecruitsOnlyRightDirectionPopulation() {
        val encoder = TargetDirectionEncoder(ids)
        val recruited = encoder.encode(HabitatPoint(0.3, 0.5), HabitatPoint(0.7, 0.5))
        assertTrue(recruited.isNotEmpty())
        assertTrue(recruited.all { it in ids.subList(8, 16) })
    }

    @Test
    fun verticalTargetUsesUpOrDownPopulationWithoutCrossTalk() {
        val down = TargetDirectionEncoder(ids).encode(HabitatPoint(0.5, 0.3), HabitatPoint(0.5, 0.7))
        assertTrue(down.isNotEmpty())
        assertTrue(down.all { it in ids.subList(24, 32) })

        val up = TargetDirectionEncoder(ids).encode(HabitatPoint(0.5, 0.7), HabitatPoint(0.5, 0.3))
        assertTrue(up.isNotEmpty())
        assertTrue(up.all { it in ids.subList(16, 24) })
    }

    @Test
    fun resetClearsPulseDensityHistory() {
        val encoder = TargetDirectionEncoder(ids)
        val sphere = HabitatPoint(0.5, 0.5)
        val target = HabitatPoint(0.51, 0.5)
        repeat(20) { encoder.encode(sphere, target) }
        encoder.reset()
        assertEquals(emptySet(), encoder.encode(sphere, sphere))
    }
}
