package dev.snnsphere.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class NeuralMotorDecoderTest {
    private val motorNeurons = MotorNeuronPopulations(
        left = listOf("left-0", "left-1"),
        right = listOf("right-0", "right-1"),
        up = listOf("up-0", "up-1"),
        down = listOf("down-0", "down-1"),
    )

    private fun decoder(config: NeuralMotorDecoderConfig = NeuralMotorDecoderConfig()) =
        NeuralMotorDecoder(motorNeurons, config)

    @Test
    fun explicitOpponentPopulationActivityProducesDirectionalCommands() {
        val decoder = decoder()
        val command = decoder.update(
            spikingNeuronIds = listOf("right-0", "right-0", "right-1"),
            elapsedSimulationSeconds = 0.1,
        )
        assertTrue(command.horizontal > 0.0)
        assertEquals(0.0, command.vertical, 1e-12)
    }

    @Test
    fun opponentPopulationSignsMatchCartesianAxes() {
        fun decode(spikeId: String): MotorCommand {
            val decoder = decoder(
                NeuralMotorDecoderConfig(
                    smoothingTimeConstantSeconds = 0.001,
                    outputGain = 0.1,
                ),
            )
            return decoder.update(listOf(spikeId), 0.1)
        }

        assertTrue(decode("left-0").horizontal < 0.0)
        assertTrue(decode("right-0").horizontal > 0.0)
        assertTrue(decode("up-0").vertical < 0.0)
        assertTrue(decode("down-0").vertical > 0.0)
        assertEquals(0.0, decode("left-0").vertical, 1e-12)
        assertEquals(0.0, decode("up-0").horizontal, 1e-12)
    }

    @Test
    fun outputIsBoundedAndDecaysWhenActivityStops() {
        val decoder = decoder()
        val active = decoder.update(List(100) { "right-0" }, 0.1)
        val resting = decoder.update(emptyList(), 0.5)
        assertTrue(active.horizontal in -1.0..1.0)
        assertTrue(active.horizontal < 0.95, "A finite firing rate must not immediately saturate the actuator.")
        assertTrue(resting.horizontal < active.horizontal * 0.75, "Motor output must visibly decay after spiking stops.")
        assertTrue(resting.horizontal >= 0.0)
    }

    @Test
    fun exposesSpikeCountsAndSmoothedRatesForEachExplicitMotorPopulation() {
        val decoder = decoder(NeuralMotorDecoderConfig(collectPopulationActivity = true))
        decoder.update(
            spikingNeuronIds = listOf("left-0", "right-0", "up-0", "down-0"),
            elapsedSimulationSeconds = 0.5,
        )

        val activity = decoder.lastActivity
        assertEquals(1, activity.leftSpikeCount)
        assertEquals(1, activity.rightSpikeCount)
        assertEquals(1, activity.upSpikeCount)
        assertEquals(1, activity.downSpikeCount)
        assertTrue(activity.leftRateHz > 0.0)
        assertTrue(activity.rightRateHz > 0.0)
    }

    @Test
    fun sensoryAssociativeAndUnknownSpikesAreIgnoredByMotorReadout() {
        val decoder = decoder()
        val command = decoder.update(
            spikingNeuronIds = listOf(
                "sensory-0",
                "associative-0",
                "inhibitory-interneuron-0",
                "not-in-network",
            ),
            elapsedSimulationSeconds = 0.1,
        )
        assertEquals(MotorCommand.NEUTRAL, command)
    }

    @Test
    fun resetClearsSmoothedPopulationRates() {
        val decoder = decoder()
        decoder.update(listOf("right-0"), 0.1)
        decoder.reset()
        assertEquals(MotorCommand.NEUTRAL, decoder.update(emptyList(), 0.1))
    }

    @Test
    fun invalidMotorTopologyAndElapsedTimeAreRejected() {
        assertFailsWith<IllegalArgumentException> {
            MotorNeuronPopulations(
                left = listOf("same-id"),
                right = listOf("same-id"),
                up = listOf("up"),
                down = listOf("down"),
            )
        }
        assertFailsWith<IllegalArgumentException> {
            MotorNeuronPopulations(
                left = emptyList(),
                right = listOf("right"),
                up = listOf("up"),
                down = listOf("down"),
            )
        }
        val decoder = decoder()
        assertFailsWith<IllegalArgumentException> { decoder.update(emptyList(), 0.0) }
    }
}
