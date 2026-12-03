package dev.snnsphere.domain

import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SpatialMemoryMotorBiasTest {
    private fun memory(): SpatialExperienceMemory {
        val memory = SpatialExperienceMemory(
            SpatialExperienceMemoryConfig(spatialSigma = 0.20, temporalHalfLifeMs = 60_000.0),
        )
        repeat(5) { index ->
            memory.record(
                SpatialExperience(
                    sessionId = "bias",
                    sequence = (index + 1).toLong(),
                    beaconId = "positive-$index",
                    valence = BeaconValence.POSITIVE,
                    reward = 1.0,
                    position = HabitatPoint(0.30, 0.50),
                    simulationTimeMs = index * 1_000.0,
                ),
            )
        }
        repeat(5) { index ->
            memory.record(
                SpatialExperience(
                    sessionId = "bias",
                    sequence = (index + 6).toLong(),
                    beaconId = "negative-$index",
                    valence = BeaconValence.NEGATIVE,
                    reward = -1.0,
                    position = HabitatPoint(0.70, 0.50),
                    simulationTimeMs = 5_000.0 + index * 1_000.0,
                ),
            )
        }
        return memory
    }

    @Test
    fun `gradient points toward positive context and away from negative context`() {
        val bias = SpatialMemoryMotorBias(memory(), "bias").command(
            position = HabitatPoint(0.50, 0.50),
            simulationTimeMs = 10_000.0,
        )

        assertTrue(bias.horizontal < 0.0, "Positive context is left; negative context is right.")
        assertTrue(hypot(bias.horizontal, bias.vertical) in 0.0..0.22)
    }

    @Test
    fun `empty experience ledger produces no motor bias`() {
        val bias = SpatialMemoryMotorBias(
            memory = SpatialExperienceMemory(),
            sessionId = "empty",
            config = SpatialMemoryMotorBiasConfig(
                maximumBiasMagnitude = 0.16,
                gradientProbeDistance = 0.02,
                gradientScale = 0.20,
            ),
        ).command(
            position = HabitatPoint(0.50, 0.50),
            simulationTimeMs = 1_000.0,
        )

        assertEquals(MotorCommand.NEUTRAL, bias)
    }

    @Test
    fun `disabled mode contributes exactly zero`() {
        val bias = SpatialMemoryMotorBias(memory(), "bias").command(
            position = HabitatPoint(0.50, 0.50),
            simulationTimeMs = 10_000.0,
            mode = SpatialMemoryInfluenceMode.DISABLED,
        )

        assertEquals(MotorCommand.NEUTRAL, bias)
    }

    @Test
    fun `frozen mode preserves readout recency while active mode advances it`() {
        val controller = SpatialMemoryMotorBias(memory(), "bias")
        val position = HabitatPoint(0.50, 0.50)
        val frozen = controller.command(
            position = position,
            simulationTimeMs = 120_000.0,
            mode = SpatialMemoryInfluenceMode.FROZEN,
            frozenAtSimulationTimeMs = 10_000.0,
        )
        val active = controller.command(
            position = position,
            simulationTimeMs = 120_000.0,
            mode = SpatialMemoryInfluenceMode.ACTIVE,
        )

        assertTrue(hypot(frozen.horizontal, frozen.vertical) > hypot(active.horizontal, active.vertical))
    }

    @Test
    fun `runtime calibration keeps memory contribution within selected conservative gain`() {
        val controller = SpatialMemoryMotorBias(
            memory = memory(),
            sessionId = "bias",
            config = SpatialMemoryMotorBiasConfig(
                maximumBiasMagnitude = 0.16,
                gradientProbeDistance = 0.02,
                gradientScale = 0.20,
            ),
        )

        val bias = controller.command(
            position = HabitatPoint(0.50, 0.50),
            simulationTimeMs = 10_000.0,
        )

        assertTrue(hypot(bias.horizontal, bias.vertical) <= 0.1600001)
        assertTrue(hypot(bias.horizontal, bias.vertical) > 0.0)
    }

    @Test
    fun `composition preserves baseline direction when memory is neutral and remains bounded`() {
        val baseline = MotorCommand(0.30, -0.10)
        assertEquals(baseline, SpatialMemoryMotorBias.compose(baseline, MotorCommand.NEUTRAL))

        val composed = SpatialMemoryMotorBias.compose(
            baseline = baseline,
            memoryBias = MotorCommand(-0.22, 0.22),
            maximumMagnitude = 0.40,
        )
        assertTrue(hypot(composed.horizontal, composed.vertical) <= 0.4000001)
    }
}
