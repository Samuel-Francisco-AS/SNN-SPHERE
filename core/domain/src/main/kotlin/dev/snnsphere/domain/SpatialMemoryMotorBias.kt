package dev.snnsphere.domain

import kotlin.math.hypot

/**
 * Experimental bridge from contextual spatial memory to a bounded motor bias.
 *
 * The bridge adds a bounded contextual gradient to an independently generated baseline
 * motor command. It does not modify neural weights or the append-only experience ledger.
 * Paired domain experiments calibrate its influence before and alongside Runtime use.
 */
class SpatialMemoryMotorBias(
    private val memory: SpatialExperienceMemory,
    private val sessionId: String,
    private val config: SpatialMemoryMotorBiasConfig = SpatialMemoryMotorBiasConfig(),
) {
    init {
        require(sessionId.isNotBlank())
    }

    fun command(
        position: HabitatPoint,
        simulationTimeMs: Double,
        mode: SpatialMemoryInfluenceMode = SpatialMemoryInfluenceMode.ACTIVE,
        frozenAtSimulationTimeMs: Double = simulationTimeMs,
    ): MotorCommand {
        if (mode == SpatialMemoryInfluenceMode.DISABLED) return MotorCommand.NEUTRAL
        require(simulationTimeMs.isFinite() && simulationTimeMs >= 0.0)
        require(frozenAtSimulationTimeMs.isFinite() && frozenAtSimulationTimeMs >= 0.0)

        val queryTime = when (mode) {
            SpatialMemoryInfluenceMode.ACTIVE -> simulationTimeMs
            SpatialMemoryInfluenceMode.FROZEN -> frozenAtSimulationTimeMs
            SpatialMemoryInfluenceMode.DISABLED -> return MotorCommand.NEUTRAL
        }
        val probe = config.gradientProbeDistance
        fun preference(x: Double, y: Double): Double = memory.evaluate(
            sessionId = sessionId,
            position = HabitatPoint(x.coerceIn(0.0, 1.0), y.coerceIn(0.0, 1.0)),
            simulationTimeMs = queryTime,
        ).preference

        val left = preference(position.x - probe, position.y)
        val right = preference(position.x + probe, position.y)
        val up = preference(position.x, position.y - probe)
        val down = preference(position.x, position.y + probe)
        val gradientX = (right - left) / (2.0 * probe)
        val gradientY = (down - up) / (2.0 * probe)
        val gradientMagnitude = hypot(gradientX, gradientY)
        if (gradientMagnitude <= config.minimumGradientMagnitude) return MotorCommand.NEUTRAL

        // Smoothly scale weak gradients rather than turning every tiny numerical
        // difference into a full-strength steering command.
        val strength = config.maximumBiasMagnitude *
            (gradientMagnitude / (gradientMagnitude + config.gradientScale))
        return MotorCommand(
            horizontal = (gradientX / gradientMagnitude) * strength,
            vertical = (gradientY / gradientMagnitude) * strength,
        )
    }

    companion object {
        /** Adds the memory vector to the unchanged baseline and clamps total magnitude. */
        fun compose(
            baseline: MotorCommand,
            memoryBias: MotorCommand,
            maximumMagnitude: Double = 1.0,
        ): MotorCommand {
            require(maximumMagnitude.isFinite() && maximumMagnitude > 0.0 && maximumMagnitude <= 1.0)
            val x = baseline.horizontal + memoryBias.horizontal
            val y = baseline.vertical + memoryBias.vertical
            val magnitude = hypot(x, y)
            val scale = if (magnitude > maximumMagnitude) maximumMagnitude / magnitude else 1.0
            return MotorCommand(x * scale, y * scale)
        }
    }
}

enum class SpatialMemoryInfluenceMode {
    /** Memory evidence and recency advance with simulation time. */
    ACTIVE,
    /** Memory readout is evaluated at one fixed time; spatial query still follows the Sphere. */
    FROZEN,
    /** Memory has no contribution to the motor command. */
    DISABLED,
}

data class SpatialMemoryMotorBiasConfig(
    val maximumBiasMagnitude: Double = 0.22,
    val gradientProbeDistance: Double = 0.02,
    val gradientScale: Double = 0.20,
    val minimumGradientMagnitude: Double = 1e-6,
) {
    init {
        require(maximumBiasMagnitude.isFinite() && maximumBiasMagnitude in 0.0..1.0)
        require(gradientProbeDistance.isFinite() && gradientProbeDistance > 0.0 && gradientProbeDistance <= 0.25)
        require(gradientScale.isFinite() && gradientScale > 0.0)
        require(minimumGradientMagnitude.isFinite() && minimumGradientMagnitude >= 0.0)
    }
}
