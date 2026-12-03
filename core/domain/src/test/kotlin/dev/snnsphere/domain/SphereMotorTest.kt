package dev.snnsphere.domain

import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class SphereMotorTest {
    @Test
    fun commandAcceleratesAndNeutralCommandAllowsDampedCoasting() {
        val motor = SphereMotor()
        val accelerated = motor.advance(MotorCommand(horizontal = 1.0), 0.05)
        assertTrue(accelerated.velocityX > 0.0)
        assertEquals(0.5, accelerated.positionY)
        val coasting = motor.advance(MotorCommand.NEUTRAL, 0.05)
        assertTrue(coasting.velocityX > 0.0 && coasting.velocityX < accelerated.velocityX)
        assertTrue(coasting.positionX > accelerated.positionX)
    }

    @Test
    fun actuatorCommandsUsePositiveXRightAndPositiveYDown() {
        val right = SphereMotor().advance(MotorCommand(horizontal = 1.0), 0.05)
        val left = SphereMotor().advance(MotorCommand(horizontal = -1.0), 0.05)
        val down = SphereMotor().advance(MotorCommand(vertical = 1.0), 0.05)
        val up = SphereMotor().advance(MotorCommand(vertical = -1.0), 0.05)

        assertTrue(right.positionX > 0.5)
        assertTrue(left.positionX < 0.5)
        assertTrue(down.positionY > 0.5)
        assertTrue(up.positionY < 0.5)
        assertEquals(0.5, right.positionY)
        assertEquals(0.5, up.positionX)
    }

    @Test
    fun actorCardinalActionsProduceTheirDeclaredDisplacements() {
        val expected = mapOf(
            MotorAction.LEFT to (-1.0 to 0.0),
            MotorAction.RIGHT to (1.0 to 0.0),
            MotorAction.UP to (0.0 to -1.0),
            MotorAction.DOWN to (0.0 to 1.0),
        )

        expected.forEach { (action, direction) ->
            val state = SphereMotor().advance(
                MotorCommand(action.horizontal, action.vertical),
                0.05,
            )
            assertTrue(state.positionX.compareTo(0.5) == direction.first.compareTo(0.0))
            assertTrue(state.positionY.compareTo(0.5) == direction.second.compareTo(0.0))
        }
    }

    @Test
    fun diagonalCommandIsNormalizedAndSpeedIsCapped() {
        val config = MotorConfig(
            maximumAcceleration = 100.0,
            maximumSpeed = 0.2,
            linearDampingPerSecond = 0.0,
        )
        val state = SphereMotor(config).advance(MotorCommand(1.0, 1.0), 0.05)
        assertTrue(hypot(state.velocityX, state.velocityY) <= 0.2 + 1e-12)
        assertEquals(state.velocityX, state.velocityY, 1e-12)
    }

    @Test
    fun boundaryReflectsVelocityAndKeepsBodyInsideHabitat() {
        val config = MotorConfig(
            maximumAcceleration = 1.0,
            maximumSpeed = 1.0,
            linearDampingPerSecond = 0.0,
            boundaryRestitution = 0.4,
            boundaryMarginFraction = 0.2,
        )
        val motor = SphereMotor(config, MotorState(positionX = 0.79, velocityX = 0.8))
        val state = motor.advance(MotorCommand.NEUTRAL, 0.05)
        assertEquals(0.8, state.positionX)
        assertTrue(state.velocityX < 0.0)
        assertEquals(-0.32, state.velocityX, 1e-12)
    }

    @Test
    fun resetConstrainsPositionAndClearsVelocity() {
        val motor = SphereMotor()
        motor.advance(MotorCommand(1.0, -1.0), 0.05)
        val reset = motor.reset(MotorState(positionX = 0.0, positionY = 1.0))
        assertEquals(0.205, reset.positionX)
        assertEquals(0.795, reset.positionY)
        assertEquals(0.0, reset.velocityX)
        assertEquals(0.0, reset.velocityY)
    }

    @Test
    fun rejectsInvalidCommandsStatesAndTimeSteps() {
        assertFailsWith<IllegalArgumentException> { MotorCommand(horizontal = 1.1) }
        assertFailsWith<IllegalArgumentException> { MotorCommand(vertical = Double.NaN) }
        assertFailsWith<IllegalArgumentException> { MotorState(positionX = -0.1) }
        val motor = SphereMotor()
        assertFailsWith<IllegalArgumentException> { motor.advance(MotorCommand.NEUTRAL, 0.0) }
        assertFailsWith<IllegalArgumentException> { motor.advance(MotorCommand.NEUTRAL, 0.06) }
    }
}
