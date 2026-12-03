package dev.snnsphere.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CompetitiveMotorDecoderTest {
    private val populations = MotorNeuronPopulations(
        left = (0 until 4).map { "left-$it" },
        right = (0 until 4).map { "right-$it" },
        up = (0 until 4).map { "up-$it" },
        down = (0 until 4).map { "down-$it" },
    )

    @Test
    fun strongestMotorPopulationWinsAndProducesSingleAxisCommand() {
        val decoder = CompetitiveMotorDecoder(
            populations,
            CompetitiveMotorDecoderConfig(
                smoothingTimeConstantSeconds = 0.001,
                velocityInhibitionHzPerUnitSpeed = 0.0,
            ),
        )
        val output = decoder.update(
            spikingNeuronIds = List(8) { "right-${it % 4}" },
            elapsedSimulationSeconds = 0.1,
            bodyVelocityX = 0.0,
            bodyVelocityY = 0.0,
        )
        assertEquals(MotorAction.RIGHT, output.selectedAction)
        assertTrue(output.command.horizontal > 0.0)
        assertEquals(0.0, output.command.vertical)
    }

    @Test
    fun commonModeActivityDoesNotCreateAnArbitraryAction() {
        val decoder = CompetitiveMotorDecoder(
            populations,
            CompetitiveMotorDecoderConfig(smoothingTimeConstantSeconds = 0.001),
        )
        val spikes = MotorAction.entries.flatMap { action ->
            val ids = when (action) {
                MotorAction.LEFT -> populations.left
                MotorAction.RIGHT -> populations.right
                MotorAction.UP -> populations.up
                MotorAction.DOWN -> populations.down
            }
            ids + ids
        }
        val output = decoder.update(spikes, 0.1, 0.0, 0.0)
        assertEquals(null, output.selectedAction)
        assertEquals(MotorCommand.NEUTRAL, output.command)
    }

    @Test
    fun velocitySuppressesAnActionThatWouldContinueCurrentMotion() {
        val decoder = CompetitiveMotorDecoder(
            populations,
            CompetitiveMotorDecoderConfig(
                smoothingTimeConstantSeconds = 0.001,
                velocityInhibitionHzPerUnitSpeed = 100.0,
            ),
        )
        val output = decoder.update(
            spikingNeuronIds = List(8) { "right-${it % 4}" },
            elapsedSimulationSeconds = 0.1,
            bodyVelocityX = 0.4,
            bodyVelocityY = 0.0,
        )
        assertTrue(output.actionScoresHz.getValue(MotorAction.RIGHT) <
            output.actionScoresHz.getValue(MotorAction.LEFT))
        assertTrue(output.selectedAction != MotorAction.RIGHT)
    }

    @Test
    fun velocityAloneCannotInventAnActionWithoutNeuralEvidence() {
        val decoder = CompetitiveMotorDecoder(populations)
        val output = decoder.update(emptyList(), 0.1, 0.4, 0.0)
        assertEquals(null, output.selectedAction)
        assertEquals(MotorCommand.NEUTRAL, output.command)
    }

    @Test
    fun resetClearsRateHistory() {
        val decoder = CompetitiveMotorDecoder(populations)
        decoder.update(listOf("right-0"), 0.1, 0.0, 0.0)
        decoder.reset()
        val output = decoder.update(emptyList(), 0.1, 0.0, 0.0)
        assertEquals(null, output.selectedAction)
    }
}
