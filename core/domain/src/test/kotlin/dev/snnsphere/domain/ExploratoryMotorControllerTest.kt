package dev.snnsphere.domain

import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ExploratoryMotorControllerTest {
    @Test
    fun `same seed and state produce reproducible exploratory commands`() {
        val first = ExploratoryMotorController(seed = 71001L)
        val second = ExploratoryMotorController(seed = 71001L)
        val state = MotorState()

        repeat(100) {
            assertEquals(
                first.nextCommand(state, 0.05),
                second.nextCommand(state, 0.05),
            )
        }
    }

    @Test
    fun `goal free drive sustains movement and visits multiple habitat regions`() {
        val controller = ExploratoryMotorController(seed = 71002L)
        val motor = SphereMotor()
        val visited = mutableSetOf<Pair<Int, Int>>()
        var pathLength = 0.0
        var movingSteps = 0
        var previous = motor.state

        repeat(6_000) {
            val command = controller.nextCommand(motor.state, 0.02)
            val current = motor.advance(command, 0.02)
            val distance = hypot(current.positionX - previous.positionX, current.positionY - previous.positionY)
            pathLength += distance
            if (distance > 1e-6) movingSteps++
            visited.add(
                Pair(
                    (current.positionX * 4).toInt().coerceIn(0, 3),
                    (current.positionY * 4).toInt().coerceIn(0, 3),
                ),
            )
            previous = current
        }

        assertTrue(pathLength > 8.0, "The controller must produce sustained displacement.")
        assertTrue(movingSteps > 5_700, "Exploration must not collapse into long immobile periods.")
        assertTrue(visited.size >= 8, "Exploration should visit multiple distinct habitat contexts.")
    }

    @Test
    fun `boundary field steers away from each habitat edge`() {
        val config = ExploratoryMotorConfig(
            angularDiffusionRadiansPerSqrtSecond = 0.0,
            boundarySteeringGain = 20.0,
        )
        val left = ExploratoryMotorController(seed = 1L, config = config)
        val right = ExploratoryMotorController(seed = 1L, config)
        val top = ExploratoryMotorController(seed = 1L, config)
        val bottom = ExploratoryMotorController(seed = 1L, config)

        assertTrue(left.nextCommand(MotorState(positionX = 0.21), 0.05).horizontal > 0.0)
        assertTrue(right.nextCommand(MotorState(positionX = 0.79), 0.05).horizontal < 0.0)
        assertTrue(top.nextCommand(MotorState(positionY = 0.21), 0.05).vertical > 0.0)
        assertTrue(bottom.nextCommand(MotorState(positionY = 0.79), 0.05).vertical < 0.0)
    }

    @Test
    fun `commands are bounded and invalid time steps are rejected`() {
        val controller = ExploratoryMotorController(seed = 71003L)
        repeat(100) {
            val command = controller.nextCommand(MotorState(), 0.05)
            assertTrue(hypot(command.horizontal, command.vertical) <= 1.0 + 1e-12)
        }
        assertFailsWith<IllegalArgumentException> {
            controller.nextCommand(MotorState(), 0.0)
        }
        assertFailsWith<IllegalArgumentException> {
            controller.nextCommand(MotorState(), 0.6)
        }
    }
}
