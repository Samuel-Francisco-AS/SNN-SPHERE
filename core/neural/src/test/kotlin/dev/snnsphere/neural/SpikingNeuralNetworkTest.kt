package dev.snnsphere.neural

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class SpikingNeuralNetworkTest {
    @Test
    fun excitatorySpikePropagatesToTargetAfterOneStepDelay() {
        val network = SpikingNeuralNetwork(deltaTimeMs = 5.0)
        network.addNeuron(LifNeuron("source"), baselineCurrentNanoAmps = 10.0)
        network.addNeuron(LifNeuron("target"))
        network.addSynapse(
            Synapse(
                id = "exc-1",
                sourceNeuronId = "source",
                targetNeuronId = "target",
                type = SynapseType.EXCITATORY,
                weightNanoAmps = 10.0,
                delaySteps = 1,
                decayTimeConstantMs = 5.0,
            ),
        )

        val sourceStep = network.step()
        assertEquals(listOf("source"), sourceStep.spikesThisStep.map { it.neuronId })

        val targetStep = network.step()
        assertTrue(targetStep.spikesThisStep.any { it.neuronId == "target" })
    }

    @Test
    fun inhibitoryInputHyperpolarizesTarget() {
        val network = SpikingNeuralNetwork(deltaTimeMs = 5.0)
        network.addNeuron(LifNeuron("source"), baselineCurrentNanoAmps = 10.0)
        network.addNeuron(LifNeuron("target"))
        network.addSynapse(
            Synapse(
                id = "inh-1",
                sourceNeuronId = "source",
                targetNeuronId = "target",
                type = SynapseType.INHIBITORY,
                weightNanoAmps = 10.0,
                delaySteps = 1,
                decayTimeConstantMs = 5.0,
            ),
        )

        network.step()
        val afterDelivery = network.step()
        val targetPotential = afterDelivery.neurons
            .single { it.neuronId == "target" }
            .membranePotentialMv

        assertTrue(targetPotential < -70.0)
        assertTrue(afterDelivery.spikesThisStep.none { it.neuronId == "target" })
    }

    @Test
    fun delayedSynapseDoesNotArriveBeforeConfiguredTick() {
        val network = SpikingNeuralNetwork(deltaTimeMs = 5.0)
        network.addNeuron(LifNeuron("source"), baselineCurrentNanoAmps = 10.0)
        network.addNeuron(LifNeuron("target"))
        network.addSynapse(
            Synapse(
                id = "exc-delayed",
                sourceNeuronId = "source",
                targetNeuronId = "target",
                type = SynapseType.EXCITATORY,
                weightNanoAmps = 10.0,
                delaySteps = 2,
                decayTimeConstantMs = 5.0,
            ),
        )

        network.step()
        val beforeArrival = network.step()
        assertEquals(-70.0, beforeArrival.neurons.single { it.neuronId == "target" }.membranePotentialMv)

        val atArrival = network.step()
        assertTrue(atArrival.spikesThisStep.any { it.neuronId == "target" })
    }

    @Test
    fun resetClearsTimeAndPendingSynapticActivity() {
        val network = SpikingNeuralNetwork(deltaTimeMs = 5.0)
        network.addNeuron(LifNeuron("source"), baselineCurrentNanoAmps = 10.0)
        network.addNeuron(LifNeuron("target"))
        network.addSynapse(
            Synapse(
                id = "exc-reset",
                sourceNeuronId = "source",
                targetNeuronId = "target",
                type = SynapseType.EXCITATORY,
                weightNanoAmps = 10.0,
                delaySteps = 3,
            ),
        )

        network.step()
        network.reset()

        assertEquals(0L, network.tick)
        assertEquals(0, network.snapshot().firingNeuronCount)
        assertEquals(-70.0, network.snapshot().neurons.single { it.neuronId == "target" }.membranePotentialMv)
        val next = network.step()
        assertTrue(next.spikesThisStep.any { it.neuronId == "source" })
        assertTrue(next.spikesThisStep.none { it.neuronId == "target" })
    }

    @Test
    fun duplicateNeuronIdsAreRejected() {
        val network = SpikingNeuralNetwork()
        network.addNeuron(LifNeuron("same"))
        assertFailsWith<IllegalArgumentException> {
            network.addNeuron(LifNeuron("same"))
        }
    }

    @Test
    fun synapseWithUnknownEndpointIsRejected() {
        val network = SpikingNeuralNetwork()
        network.addNeuron(LifNeuron("source"))
        assertFailsWith<IllegalArgumentException> {
            network.addSynapse(
                Synapse("bad", "source", "missing", SynapseType.EXCITATORY, 1.0),
            )
        }
    }
    @Test
    fun simultaneousScheduledStimuliAreSummed() {
        val network = SpikingNeuralNetwork(deltaTimeMs = 1.0)
        network.addNeuron(LifNeuron("target"))
        network.scheduleStimulus(
            ExternalStimulus("stimulus-a", setOf("target"), 16.0, startTick = 0L),
        )
        network.scheduleStimulus(
            ExternalStimulus("stimulus-b", setOf("target"), 16.0, startTick = 0L),
        )

        val result = network.step()

        assertTrue(result.spikesThisStep.any { it.neuronId == "target" })
    }

    @Test
    fun overlappingStimuliRejectNonFiniteAggregatedCurrent() {
        val network = SpikingNeuralNetwork()
        network.addNeuron(LifNeuron("target"))
        network.scheduleStimulus(
            ExternalStimulus("overflow-a", setOf("target"), Double.MAX_VALUE, startTick = 0L),
        )
        network.scheduleStimulus(
            ExternalStimulus("overflow-b", setOf("target"), Double.MAX_VALUE, startTick = 0L),
        )

        assertFailsWith<IllegalArgumentException> { network.step() }
    }

    @Test
    fun scheduledStimulusRemainsActiveForExactlyItsConfiguredDuration() {
        val network = SpikingNeuralNetwork(deltaTimeMs = 1.0)
        network.addNeuron(LifNeuron("target"))
        network.scheduleStimulus(
            ExternalStimulus(
                id = "two-step",
                targetNeuronIds = setOf("target"),
                currentNanoAmps = 0.1,
                startTick = 0L,
                durationSteps = 2,
            ),
        )

        val first = network.step().neurons.single().membranePotentialMv
        val second = network.step().neurons.single().membranePotentialMv
        val third = network.step().neurons.single().membranePotentialMv

        assertTrue(second > first, "The second active step must continue depolarizing the neuron.")
        assertTrue(third < second, "The current must stop after the configured second step.")
    }


    @Test
    fun advanceStepMatchesPublicStepWithoutRequiringIntermediateSnapshot() {
        fun createNetwork() = SpikingNeuralNetwork(deltaTimeMs = 1.0).apply {
            addNeuron(LifNeuron("source"), baselineCurrentNanoAmps = 10.0)
            addNeuron(LifNeuron("target"))
            addSynapse(
                Synapse(
                    id = "connection",
                    sourceNeuronId = "source",
                    targetNeuronId = "target",
                    type = SynapseType.EXCITATORY,
                    weightNanoAmps = 10.0,
                    delaySteps = 1,
                ),
            )
        }

        val publicNetwork = createNetwork()
        val hotPathNetwork = createNetwork()

        repeat(5) {
            val publicSnapshot = publicNetwork.step()
            val hotPathSpikes = hotPathNetwork.advanceStep()

            assertEquals(publicSnapshot.spikesThisStep, hotPathSpikes)
            assertEquals(publicSnapshot.tick, hotPathNetwork.tick)
            assertEquals(publicSnapshot.neurons, hotPathNetwork.snapshot().neurons)
        }
    }


    @Test
    fun synapticCurrentUsesPrecomputedExponentialDecayFactor() {
        val deltaTimeMs = 1.0
        val decayTimeConstantMs = 3.0
        val synapticWeightNanoAmps = 2.0
        val membraneTimeConstantMs = 1.0
        val membraneDecay = kotlin.math.exp(-deltaTimeMs / membraneTimeConstantMs)
        val synapticDecay = kotlin.math.exp(-deltaTimeMs / decayTimeConstantMs)
        val network = SpikingNeuralNetwork(deltaTimeMs = deltaTimeMs).apply {
            addNeuron(LifNeuron("source"), baselineCurrentNanoAmps = 10.0)
            addNeuron(
                LifNeuron(
                    "target",
                    parameters = NeuronParameters(
                        thresholdPotentialMv = 100.0,
                        membraneTimeConstantMs = membraneTimeConstantMs,
                        membraneResistanceMegaOhms = 1.0,
                    ),
                ),
            )
            addSynapse(
                Synapse(
                    id = "decay-check",
                    sourceNeuronId = "source",
                    targetNeuronId = "target",
                    type = SynapseType.EXCITATORY,
                    weightNanoAmps = synapticWeightNanoAmps,
                    decayTimeConstantMs = decayTimeConstantMs,
                ),
            )
        }

        network.step() // Source emits; delivery is scheduled for the next tick.
        val firstDelivery = network.step().neurons.single { it.neuronId == "target" }
        val expectedAfterFirstDelivery = -70.0 +
            synapticWeightNanoAmps * (1.0 - membraneDecay)
        assertEquals(expectedAfterFirstDelivery, firstDelivery.membranePotentialMv, 1e-10)

        // The source fires again on the next tick, so a fresh 2 nA arrival is
        // added to the decayed trace before the target integrates this step.
        val secondDelivery = network.step().neurons.single { it.neuronId == "target" }
        val decayedCurrent = synapticWeightNanoAmps * synapticDecay
        val currentDuringSecondDelivery = decayedCurrent + synapticWeightNanoAmps
        val expectedAfterSecondDelivery = -70.0 +
            (expectedAfterFirstDelivery + 70.0 - currentDuringSecondDelivery) * membraneDecay +
            currentDuringSecondDelivery
        assertEquals(expectedAfterSecondDelivery, secondDelivery.membranePotentialMv, 1e-10)
    }

    @Test
    fun profilingCollectsNonNegativePhaseDurations() {
        val network = SpikingNeuralNetwork().apply { addNeuron(LifNeuron("n1")) }
        val profile = NeuralStepProfile()

        network.advanceStep(profile = profile)

        assertTrue(profile.deliveryAndActivationNanos >= 0L)
        assertTrue(profile.spontaneousGenerationNanos >= 0L)
        assertTrue(profile.stimulusAggregationNanos >= 0L)
        assertTrue(profile.neuronIntegrationNanos >= 0L)
        assertTrue(profile.synapseDecayNanos >= 0L)
        assertTrue(profile.cleanupNanos >= 0L)
    }
}
