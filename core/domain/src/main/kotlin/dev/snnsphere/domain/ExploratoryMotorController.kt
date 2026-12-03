package dev.snnsphere.domain

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Goal-free correlated-wander drive used to preserve baseline locomotion and exploration.
 *
 * The controller has no target, reward input, Beacon input, spatial value map or memory.
 * Its slowly diffusing heading creates persistent movement; a local boundary field steers
 * the command back toward the habitat interior without selecting a destination.
 *
 * Neural motor output is intentionally composed by the Runtime, not by this class, so the
 * exploratory baseline can be measured and ablated independently.
 */
class ExploratoryMotorController(
    seed: Long,
    private val config: ExploratoryMotorConfig = ExploratoryMotorConfig(),
) {
    private val random = Random(seed)
    private var headingRadians = random.nextDouble(0.0, 2.0 * PI)

    fun nextCommand(state: MotorState, deltaSeconds: Double): MotorCommand {
        require(deltaSeconds.isFinite() && deltaSeconds > 0.0 && deltaSeconds <= 0.5) {
            "Exploration delta time must be in (0, 0.5] seconds."
        }

        val angularNoise = random.nextDouble(-1.0, 1.0) *
            config.angularDiffusionRadiansPerSqrtSecond * sqrt(deltaSeconds)
        headingRadians = wrapAngle(headingRadians + angularNoise)

        var directionX = cos(headingRadians)
        var directionY = sin(headingRadians)

        val margin = config.boundaryMarginFraction
        val buffer = config.boundaryBufferFraction
        val leftPressure = ((margin + buffer - state.positionX) / buffer).coerceIn(0.0, 1.0)
        val rightPressure = ((state.positionX - (1.0 - margin - buffer)) / buffer).coerceIn(0.0, 1.0)
        val topPressure = ((margin + buffer - state.positionY) / buffer).coerceIn(0.0, 1.0)
        val bottomPressure = ((state.positionY - (1.0 - margin - buffer)) / buffer).coerceIn(0.0, 1.0)

        directionX += config.boundarySteeringGain * (leftPressure - rightPressure)
        directionY += config.boundarySteeringGain * (topPressure - bottomPressure)

        val magnitude = hypot(directionX, directionY)
        if (magnitude > 1e-12) {
            directionX /= magnitude
            directionY /= magnitude
        } else {
            directionX = cos(headingRadians)
            directionY = sin(headingRadians)
        }

        return MotorCommand(
            horizontal = directionX * config.commandMagnitude,
            vertical = directionY * config.commandMagnitude,
        )
    }

    private fun wrapAngle(angle: Double): Double {
        val wrapped = angle % (2.0 * PI)
        return if (wrapped < 0.0) wrapped + 2.0 * PI else wrapped
    }
}

data class ExploratoryMotorConfig(
    /** Baseline command magnitude; neural action is composed independently by Runtime. */
    val commandMagnitude: Double = 0.35,
    /** Heading diffusion in radians per square-root second. */
    val angularDiffusionRadiansPerSqrtSecond: Double = 0.55,
    /** Physical edge margin must match SphereMotor's configured habitat margin. */
    val boundaryMarginFraction: Double = 0.205,
    /** Width of the soft boundary-avoidance field, in normalized habitat coordinates. */
    val boundaryBufferFraction: Double = 0.12,
    /** Strength of inward steering relative to the persistent heading. */
    val boundarySteeringGain: Double = 3.0,
) {
    init {
        require(commandMagnitude.isFinite() && commandMagnitude in 0.0..1.0)
        require(angularDiffusionRadiansPerSqrtSecond.isFinite() &&
            angularDiffusionRadiansPerSqrtSecond >= 0.0)
        require(boundaryMarginFraction.isFinite() && boundaryMarginFraction in 0.0..0.45)
        require(boundaryBufferFraction.isFinite() && boundaryBufferFraction > 0.0 &&
            boundaryBufferFraction <= 0.5 - boundaryMarginFraction)
        require(boundarySteeringGain.isFinite() && boundarySteeringGain >= 0.0)
    }
}
