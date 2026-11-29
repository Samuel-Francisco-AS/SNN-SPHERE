package dev.snnsphere.neural

import kotlin.math.exp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LifNeuronTest {

    @Test
    fun zeroInputDecaysTowardRestingPotential() {
        val neuron = LifNeuron(
            id = "n-1",
            initialPotentialMv = -60.0,
        )

        val result = neuron.step(deltaTimeMs = 20.0, inputCurrentNanoAmps = 0.0)

        val expected = -70.0 + 10.0 * exp(-1.0)
        assertEquals(expected, result.snapshot.membranePotentialMv, absoluteTolerance = 1e-9)
        assertFalse(result.spikeEmitted)
    }

    @Test
    fun constantCurrentMovesPotentialTowardEquilibrium() {
        val neuron = LifNeuron(id = "n-2")

        val result = neuron.step(deltaTimeMs = 1.0, inputCurrentNanoAmps = 1.0)

        val equilibrium = -70.0 + 10.0
        val expected = equilibrium + (-70.0 - equilibrium) * exp(-1.0 / 20.0)
        assertEquals(expected, result.snapshot.membranePotentialMv, absoluteTolerance = 1e-9)
        assertFalse(result.spikeEmitted)
    }

    @Test
    fun thresholdCrossingEmitsSpikeAndResetsPotential() {
        val neuron = LifNeuron(id = "n-3")

        val result = neuron.step(deltaTimeMs = 5.0, inputCurrentNanoAmps = 10.0)

        assertTrue(result.spikeEmitted)
        assertTrue(result.snapshot.hasFired)
        assertEquals(-70.0, result.snapshot.membranePotentialMv)
        assertEquals(2.0, result.snapshot.refractoryRemainingMs)
    }

    @Test
    fun neuronRemainsResetDuringRefractoryPeriod() {
        val neuron = LifNeuron(id = "n-4")
        neuron.step(deltaTimeMs = 5.0, inputCurrentNanoAmps = 10.0)

        val first = neuron.step(deltaTimeMs = 1.0, inputCurrentNanoAmps = 10.0)
        val second = neuron.step(deltaTimeMs = 1.0, inputCurrentNanoAmps = 10.0)

        assertFalse(first.spikeEmitted)
        assertFalse(second.spikeEmitted)
        assertEquals(-70.0, second.snapshot.membranePotentialMv)
        assertEquals(0.0, second.snapshot.refractoryRemainingMs)
    }

    @Test
    fun neuronIntegratesRemainingStepAfterRefractoryPeriod() {
        val neuron = LifNeuron(id = "n-5")
        neuron.step(deltaTimeMs = 5.0, inputCurrentNanoAmps = 10.0)

        val result = neuron.step(deltaTimeMs = 8.0, inputCurrentNanoAmps = 10.0)

        assertTrue(result.spikeEmitted)
    }

    @Test
    fun resetRestoresRestingState() {
        val neuron = LifNeuron(id = "n-6")
        neuron.step(deltaTimeMs = 5.0, inputCurrentNanoAmps = 10.0)

        neuron.reset()

        assertEquals(-70.0, neuron.membranePotentialMv)
        assertEquals(0.0, neuron.refractoryRemainingMs)
        assertFalse(neuron.hasFired)
    }

    @Test
    fun invalidTimeStepIsRejected() {
        val neuron = LifNeuron(id = "n-7")

        assertFailsWith<IllegalArgumentException> {
            neuron.step(deltaTimeMs = 0.0, inputCurrentNanoAmps = 1.0)
        }
    }

    @Test
    fun invalidParametersAreRejected() {
        assertFailsWith<IllegalArgumentException> {
            NeuronParameters(membraneTimeConstantMs = 0.0)
        }
    }

    @Test
    fun precomputedFullStepDecayMatchesExactIntegrationAcrossRefractoryTransitions() {
        val parameters = NeuronParameters(
            thresholdPotentialMv = -60.0,
            membraneTimeConstantMs = 2.0,
            membraneResistanceMegaOhms = 10.0,
            refractoryPeriodMs = 1.5,
        )
        val exactNeuron = LifNeuron("exact", parameters)
        val cachedNeuron = LifNeuron("cached", parameters)
        val fullStepDecay = exp(-1.0 / parameters.membraneTimeConstantMs)
        val inputs = listOf(2.0, 2.0, 2.0, 2.0, 2.0, 0.0, 2.0, 2.0)

        inputs.forEach { current ->
            val exactSpike = exactNeuron.advanceAndReportSpike(1.0, current)
            val cachedSpike = cachedNeuron.advanceAndReportSpikeWithPrecomputedDecay(
                deltaTimeMs = 1.0,
                inputCurrentNanoAmps = current,
                fullStepDecayFactor = fullStepDecay,
            )

            assertEquals(exactSpike, cachedSpike)
            assertEquals(exactNeuron.membranePotentialMv, cachedNeuron.membranePotentialMv)
            assertEquals(exactNeuron.refractoryRemainingMs, cachedNeuron.refractoryRemainingMs)
            assertEquals(exactNeuron.hasFired, cachedNeuron.hasFired)
        }
    }

}
