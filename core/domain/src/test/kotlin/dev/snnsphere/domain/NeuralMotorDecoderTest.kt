package dev.snnsphere.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class NeuralMotorDecoderTest {
    private val ids = (0 until 8).map { "neuron-$it" }

    @Test
    fun opponentPopulationActivityProducesDirectionalCommands() {
        val decoder = NeuralMotorDecoder(ids)
        val command = decoder.update(
            spikingNeuronIds = listOf("neuron-1", "neuron-1", "neuron-5", "neuron-5"),
            elapsedSimulationSeconds = 0.1,
        )
        assertTrue(command.horizontal > 0.0)
        assertEquals(0.0, command.vertical, 1e-12)
    }

    @Test
    fun outputIsBoundedAndDecaysWhenActivityStops() {
        val decoder = NeuralMotorDecoder(ids)
        val active = decoder.update(List(100) { "neuron-1" }, 0.1)
        val resting = decoder.update(emptyList(), 0.5)
        assertTrue(active.horizontal in -1.0..1.0)
        assertTrue(active.horizontal < 0.95, "A finite firing rate must not immediately saturate the actuator.")
        assertTrue(resting.horizontal < active.horizontal * 0.75, "Motor output must visibly decay after spiking stops.")
        assertTrue(resting.horizontal >= 0.0)
    }

    @Test
    fun exposesSpikeCountsAndSmoothedRatesForEachMotorPopulation() {
        val decoder = NeuralMotorDecoder(ids, NeuralMotorDecoderConfig(collectPopulationActivity = true))
        decoder.update(
            spikingNeuronIds = listOf("neuron-0", "neuron-1", "neuron-2", "neuron-3"),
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
    fun unknownNeuronSpikesAreIgnored() {
        val decoder = NeuralMotorDecoder(ids)
        val command = decoder.update(listOf("not-in-network"), 0.1)
        assertEquals(MotorCommand.NEUTRAL, command)
    }

    @Test
    fun resetClearsSmoothedPopulationRates() {
        val decoder = NeuralMotorDecoder(ids)
        decoder.update(listOf("neuron-1"), 0.1)
        decoder.reset()
        assertEquals(MotorCommand.NEUTRAL, decoder.update(emptyList(), 0.1))
    }

    @Test
    fun invalidTopologyAndElapsedTimeAreRejected() {
        assertFailsWith<IllegalArgumentException> { NeuralMotorDecoder(listOf("a", "a", "b", "c")) }
        val decoder = NeuralMotorDecoder(ids)
        assertFailsWith<IllegalArgumentException> { decoder.update(emptyList(), 0.0) }
    }
}
