package dev.snnsphere.domain

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot

/** Normalized actuator input; neural integration is a later roadmap step. */
data class MotorCommand(val horizontal: Double = 0.0, val vertical: Double = 0.0) {
    init {
        require(horizontal.isFinite() && horizontal in -1.0..1.0)
        require(vertical.isFinite() && vertical in -1.0..1.0)
    }
    companion object { val NEUTRAL = MotorCommand() }
}

/** Normalized center position and velocity in habitat fractions per second. */
data class MotorState(
    val positionX: Double = 0.5,
    val positionY: Double = 0.5,
    val velocityX: Double = 0.0,
    val velocityY: Double = 0.0,
) {
    init {
        require(positionX.isFinite() && positionX in 0.0..1.0)
        require(positionY.isFinite() && positionY in 0.0..1.0)
        require(velocityX.isFinite() && velocityY.isFinite())
    }
}

/** Physical limits for the first deterministic 2D actuator model. */
data class MotorConfig(
    val maximumAcceleration: Double = 1.4,
    val maximumSpeed: Double = 0.42,
    val linearDampingPerSecond: Double = 1.5,
    val boundaryRestitution: Double = 0.35,
    val boundaryMarginFraction: Double = 0.205,
    val maximumDeltaSeconds: Double = 0.05,
) {
    init {
        require(maximumAcceleration.isFinite() && maximumAcceleration > 0.0)
        require(maximumSpeed.isFinite() && maximumSpeed > 0.0)
        require(linearDampingPerSecond.isFinite() && linearDampingPerSecond >= 0.0)
        require(boundaryRestitution.isFinite() && boundaryRestitution in 0.0..1.0)
        require(boundaryMarginFraction.isFinite() && boundaryMarginFraction in 0.0..0.45)
        require(maximumDeltaSeconds.isFinite() && maximumDeltaSeconds > 0.0 && maximumDeltaSeconds <= 0.1)
    }
}

/**
 * Deterministic 2D actuator dynamics, independent from Android, Compose and the SNN.
 * The owner supplies bounded commands and elapsed time; no clock or coroutine is owned here.
 */
class SphereMotor(
    private val config: MotorConfig = MotorConfig(),
    initialState: MotorState = MotorState(),
) {
    var state: MotorState = constrainToHabitat(initialState)
        private set

    fun reset(newState: MotorState = MotorState()): MotorState {
        state = constrainToHabitat(newState)
        return state
    }

    fun advance(command: MotorCommand, deltaSeconds: Double): MotorState {
        require(deltaSeconds.isFinite() && deltaSeconds > 0.0) {
            "Motor delta time must be finite and positive."
        }
        require(deltaSeconds <= config.maximumDeltaSeconds) {
            "Motor delta time exceeds the configured frame limit."
        }

        val commandMagnitude = hypot(command.horizontal, command.vertical)
        val commandScale = if (commandMagnitude > 1.0) 1.0 / commandMagnitude else 1.0
        val accelerationX = command.horizontal * commandScale * config.maximumAcceleration
        val accelerationY = command.vertical * commandScale * config.maximumAcceleration
        val damping = exp(-config.linearDampingPerSecond * deltaSeconds)

        var velocityX = (state.velocityX + accelerationX * deltaSeconds) * damping
        var velocityY = (state.velocityY + accelerationY * deltaSeconds) * damping
        val speed = hypot(velocityX, velocityY)
        if (speed > config.maximumSpeed) {
            val scale = config.maximumSpeed / speed
            velocityX *= scale
            velocityY *= scale
        }

        val margin = config.boundaryMarginFraction
        val maximumPosition = 1.0 - margin
        fun reflect(position: Double, velocity: Double): Pair<Double, Double> = when {
            position < margin -> margin to (abs(velocity) * config.boundaryRestitution)
            position > maximumPosition -> maximumPosition to (-abs(velocity) * config.boundaryRestitution)
            else -> position to velocity
        }
        val (x, vx) = reflect(state.positionX + velocityX * deltaSeconds, velocityX)
        val (y, vy) = reflect(state.positionY + velocityY * deltaSeconds, velocityY)
        state = MotorState(x, y, vx, vy)
        return state
    }

    private fun constrainToHabitat(value: MotorState): MotorState {
        val margin = config.boundaryMarginFraction
        return value.copy(
            positionX = value.positionX.coerceIn(margin, 1.0 - margin),
            positionY = value.positionY.coerceIn(margin, 1.0 - margin),
        )
    }
}
