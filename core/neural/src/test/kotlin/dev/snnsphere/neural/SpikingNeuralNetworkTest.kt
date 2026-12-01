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
            // Ensure a single deterministic source spike at the first tick.
            addNeuron(LifNeuron("source"), baselineCurrentNanoAmps = 100.0)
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

        // No new source spike arrives on this tick; only the prior trace remains,
        // multiplied by the precomputed exponential decay factor.
        val secondDelivery = network.step().neurons.single { it.neuronId == "target" }
        val decayedCurrent = synapticWeightNanoAmps * synapticDecay
        val expectedAfterDecay = -70.0 +
            (expectedAfterFirstDelivery + 70.0 - decayedCurrent) * membraneDecay +
            decayedCurrent
        assertEquals(expectedAfterDecay, secondDelivery.membranePotentialMv, 1e-10)
    }

    @Test
    fun allocationLightLifAdvanceMatchesPublicStepAcrossRefractoryTransitions() {
        val parameters = NeuronParameters(
            thresholdPotentialMv = -60.0,
            membraneTimeConstantMs = 2.0,
            membraneResistanceMegaOhms = 10.0,
            refractoryPeriodMs = 1.5,
        )
        val publicNeuron = LifNeuron("public", parameters)
        val hotPathNeuron = LifNeuron("hot-path", parameters)
        val inputs = listOf(2.0, 2.0, 2.0, 0.0, 0.0, 2.0, 2.0)

        inputs.forEach { current ->
            val publicResult = publicNeuron.step(1.0, current)
            val hotPathSpike = hotPathNeuron.advanceAndReportSpike(1.0, current)

            assertEquals(publicResult.spikeEmitted, hotPathSpike)
            assertEquals(publicNeuron.membranePotentialMv, hotPathNeuron.membranePotentialMv)
            assertEquals(publicNeuron.refractoryRemainingMs, hotPathNeuron.refractoryRemainingMs)
            assertEquals(publicNeuron.hasFired, hotPathNeuron.hasFired)
        }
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


    @Test
    fun indexedSynapseBuffersGrowAndSupportSynapsesAddedDuringSimulation() {
        val network = SpikingNeuralNetwork(deltaTimeMs = 1.0)
        network.addNeuron(
            LifNeuron(
                "source",
                parameters = NeuronParameters(
                    thresholdPotentialMv = -69.0,
                    membraneTimeConstantMs = 20.0,
                    membraneResistanceMegaOhms = 10.0,
                ),
            ),
        )
        network.addNeuron(
            LifNeuron(
                "target",
                parameters = NeuronParameters(
                    thresholdPotentialMv = 1_000.0,
                    membraneTimeConstantMs = 20.0,
                    membraneResistanceMegaOhms = 10.0,
                ),
            ),
        )

        network.step()
        repeat(40) { index ->
            network.addSynapse(
                Synapse(
                    id = "dynamic-$index",
                    sourceNeuronId = "source",
                    targetNeuronId = "target",
                    type = SynapseType.EXCITATORY,
                    weightNanoAmps = 10.0,
                    delaySteps = 1,
                    decayTimeConstantMs = 5.0,
                ),
            )
        }
        assertEquals(40, network.synapseCount)

        val sourceStep = network.step(mapOf("source" to 100.0))
        assertTrue(sourceStep.spikesThisStep.any { it.neuronId == "source" })

        val targetStep = network.step()
        val actualPotential = targetStep.neurons.single { it.neuronId == "target" }
            .membranePotentialMv
        val membraneDecay = kotlin.math.exp(-1.0 / 20.0)
        val expectedPotential = -70.0 + 400.0 * 10.0 * (1.0 - membraneDecay)

        assertEquals(expectedPotential, actualPotential, 1e-9)
    }


    @Test
    fun indexedCurrentBuffersSupportNeuronsAddedDuringSimulation() {
        val network = SpikingNeuralNetwork(deltaTimeMs = 1.0)
        network.addNeuron(LifNeuron("initial"))
        network.step()

        repeat(20) { index ->
            network.addNeuron(LifNeuron("late-$index"))
        }
        network.scheduleStimulus(
            ExternalStimulus(
                id = "late-target",
                targetNeuronIds = setOf("late-19"),
                currentNanoAmps = 1.0,
                startTick = network.tick,
            ),
        )

        val result = network.step(mapOf("late-19" to 0.5))
        val target = result.neurons.single { it.neuronId == "late-19" }
        val expected = -55.0 + (-70.0 - -55.0) * kotlin.math.exp(-1.0 / 20.0)

        assertEquals(expected, target.membranePotentialMv, 1e-10)
        assertEquals(-70.0, result.neurons.single { it.neuronId == "initial" }.membranePotentialMv)
    }

    @Test
    fun indexedSpontaneousGenerationMatchesPublicSeededMapApi() {
        val neuronIds = (0 until 200).map { "neuron-$it" }
        val publicGenerator = SpontaneousActivityGenerator(
            seed = 8128L,
            eventRateHz = 500.0,
            pulseCurrentNanoAmps = 17.0,
        )
        val indexedGenerator = SpontaneousActivityGenerator(
            seed = 8128L,
            eventRateHz = 500.0,
            pulseCurrentNanoAmps = 17.0,
        )
        val buffer = DoubleArray(neuronIds.size)

        repeat(12) {
            val expected = publicGenerator.generate(neuronIds, deltaTimeMs = 1.0)
            buffer.fill(0.0)
            indexedGenerator.generateInto(
                neuronIds = neuronIds,
                deltaTimeMs = 1.0,
                destination = buffer,
            )

            neuronIds.forEachIndexed { index, neuronId ->
                assertEquals(expected[neuronId] ?: 0.0, buffer[index])
            }
        }
    }


    @Test
    fun mutableSynapticWeightChangesFutureDeliveryAndSurvivesReset() {
        val network = SpikingNeuralNetwork(deltaTimeMs = 1.0).apply {
            addNeuron(LifNeuron("source"), baselineCurrentNanoAmps = 100.0)
            addNeuron(LifNeuron("target"))
            addSynapse(
                Synapse(
                    id = "mutable-weight",
                    sourceNeuronId = "source",
                    targetNeuronId = "target",
                    type = SynapseType.EXCITATORY,
                    weightNanoAmps = 1.0,
                    delaySteps = 1,
                ),
            )
        }

        network.step() // Source spike schedules delivery for the next tick.
        network.updateSynapticWeight("mutable-weight", 40.0)

        val state = network.synapseState("mutable-weight")
        assertEquals(40.0, state.weightNanoAmps)
        assertEquals(40.0, state.signedWeightNanoAmps)

        val delivery = network.step()
        assertTrue(delivery.spikesThisStep.any { it.neuronId == "target" })

        network.reset()
        assertEquals(40.0, network.synapseState("mutable-weight").weightNanoAmps)
    }

    @Test
    fun synapseStateReportsInhibitorySignWithoutExposingMutableStorage() {
        val network = SpikingNeuralNetwork().apply {
            addNeuron(LifNeuron("source"))
            addNeuron(LifNeuron("target"))
            addSynapse(
                Synapse(
                    id = "inhibitory-state",
                    sourceNeuronId = "source",
                    targetNeuronId = "target",
                    type = SynapseType.INHIBITORY,
                    weightNanoAmps = 2.5,
                ),
            )
        }

        val state = network.synapseState("inhibitory-state")

        assertEquals(2.5, state.weightNanoAmps)
        assertEquals(-2.5, state.signedWeightNanoAmps)
        assertFailsWith<IllegalArgumentException> {
            network.synapseState("missing")
        }
    }

    @Test
    fun synapticWeightUpdatesRejectInvalidValuesAndUnknownIds() {
        val network = SpikingNeuralNetwork().apply {
            addNeuron(LifNeuron("source"))
            addNeuron(LifNeuron("target"))
            addSynapse(
                Synapse(
                    id = "validated-weight",
                    sourceNeuronId = "source",
                    targetNeuronId = "target",
                    type = SynapseType.EXCITATORY,
                    weightNanoAmps = 1.0,
                ),
            )
        }

        assertFailsWith<IllegalArgumentException> {
            network.updateSynapticWeight("validated-weight", -1.0)
        }
        assertFailsWith<IllegalArgumentException> {
            network.updateSynapticWeight("validated-weight", Double.NaN)
        }
        assertFailsWith<IllegalArgumentException> {
            network.updateSynapticWeight("missing", 1.0)
        }
        assertEquals(1.0, network.synapseState("validated-weight").weightNanoAmps)
    }


    @Test
    fun stdpPotentiatesWhenPresynapticSpikePrecedesPostsynapticSpike() {
        val network = SpikingNeuralNetwork(
            deltaTimeMs = 1.0,
            stdpConfig = StdpConfig(
                aPlusNanoAmps = 2.0,
                aMinusNanoAmps = 3.0,
                tauPlusMs = 10.0,
                tauMinusMs = 20.0,
                maximumWeightNanoAmps = 10.0,
            ),
        ).apply {
            addNeuron(LifNeuron("source"))
            addNeuron(LifNeuron("target"))
            addSynapse(
                Synapse(
                    "causal",
                    "source",
                    "target",
                    SynapseType.EXCITATORY,
                    1.0,
                    delaySteps = 2,
                ),
            )
        }

        network.step(mapOf("source" to 100.0))
        network.step() // Configured delay has not elapsed.
        network.step() // Presynaptic spike reaches the synapse.
        network.step(mapOf("target" to 100.0))

        val expected = 1.0 + 2.0 * kotlin.math.exp(-1.0 / 10.0)
        assertEquals(expected, network.synapseState("causal").weightNanoAmps, 1e-12)
    }

    @Test
    fun stdpDepressesWhenPostsynapticSpikePrecedesPresynapticSpike() {
        val network = SpikingNeuralNetwork(
            deltaTimeMs = 1.0,
            stdpConfig = StdpConfig(
                aPlusNanoAmps = 2.0,
                aMinusNanoAmps = 3.0,
                tauPlusMs = 10.0,
                tauMinusMs = 20.0,
                maximumWeightNanoAmps = 10.0,
            ),
        ).apply {
            addNeuron(LifNeuron("source"))
            addNeuron(LifNeuron("target"))
            addSynapse(
                Synapse("anti-causal", "source", "target", SynapseType.EXCITATORY, 5.0),
            )
        }

        network.step(mapOf("target" to 100.0))
        network.step(mapOf("source" to 100.0))
        network.step() // Presynaptic spike reaches the synapse two ms after the post spike.

        val expected = 5.0 - 3.0 * kotlin.math.exp(-2.0 / 20.0)
        assertEquals(expected, network.synapseState("anti-causal").weightNanoAmps, 1e-12)
    }

    @Test
    fun stdpIgnoresZeroLagPairsAndDoesNotModifyInhibitorySynapses() {
        val config = StdpConfig(
            aPlusNanoAmps = 2.0,
            aMinusNanoAmps = 2.0,
            maximumWeightNanoAmps = 10.0,
        )
        val simultaneous = SpikingNeuralNetwork(deltaTimeMs = 1.0, stdpConfig = config).apply {
            addNeuron(LifNeuron("source"))
            addNeuron(LifNeuron("target"))
            addSynapse(Synapse("zero-lag", "source", "target", SynapseType.EXCITATORY, 1.0))
        }
        simultaneous.step(mapOf("source" to 100.0))
        simultaneous.step(mapOf("target" to 100.0)) // Arrival and post spike share this tick.
        assertEquals(1.0, simultaneous.synapseState("zero-lag").weightNanoAmps)

        val inhibitory = SpikingNeuralNetwork(deltaTimeMs = 1.0, stdpConfig = config).apply {
            addNeuron(LifNeuron("source"))
            addNeuron(LifNeuron("target"))
            addSynapse(Synapse("inhibitory", "source", "target", SynapseType.INHIBITORY, 1.0))
        }
        inhibitory.step(mapOf("source" to 100.0))
        inhibitory.step(mapOf("target" to 100.0))
        inhibitory.step()
        assertEquals(1.0, inhibitory.synapseState("inhibitory").weightNanoAmps)
    }

    @Test
    fun stdpClampsWeightsAndResetClearsTracesButPreservesLearnedWeight() {
        val network = SpikingNeuralNetwork(
            deltaTimeMs = 1.0,
            stdpConfig = StdpConfig(
                aPlusNanoAmps = 100.0,
                aMinusNanoAmps = 100.0,
                tauPlusMs = 10.0,
                tauMinusMs = 10.0,
                maximumWeightNanoAmps = 10.0,
            ),
        ).apply {
            addNeuron(LifNeuron("source"))
            addNeuron(LifNeuron("target"))
            addSynapse(Synapse("bounded", "source", "target", SynapseType.EXCITATORY, 9.0))
        }

        network.step(mapOf("source" to 100.0))
        network.step() // Presynaptic arrival is recorded.
        network.step(mapOf("target" to 100.0))
        assertEquals(10.0, network.synapseState("bounded").weightNanoAmps)

        network.reset()
        assertEquals(10.0, network.synapseState("bounded").weightNanoAmps)
        network.step(mapOf("source" to 100.0))
        network.step() // A pre arrival after reset must not see the old post trace.
        assertEquals(10.0, network.synapseState("bounded").weightNanoAmps)
    }

    @Test
    fun stdpIsDisabledByDefaultAndConfigurationRejectsInvalidValues() {
        val network = SpikingNeuralNetwork(deltaTimeMs = 1.0).apply {
            addNeuron(LifNeuron("source"))
            addNeuron(LifNeuron("target"))
            addSynapse(Synapse("disabled", "source", "target", SynapseType.EXCITATORY, 1.0))
        }
        network.step(mapOf("source" to 100.0))
        network.step(mapOf("target" to 100.0))
        assertEquals(1.0, network.synapseState("disabled").weightNanoAmps)

        assertFailsWith<IllegalArgumentException> {
            StdpConfig(aPlusNanoAmps = Double.NaN)
        }
        assertFailsWith<IllegalArgumentException> {
            StdpConfig(tauMinusMs = 0.0)
        }
        assertFailsWith<IllegalArgumentException> {
            StdpConfig(maximumWeightNanoAmps = Double.POSITIVE_INFINITY)
        }
    }


    @Test
    fun homeostasisScalesSilentNeuronsMultiplicativelyWithoutDrivingThemToUpperBound() {
        val config = HomeostasisConfig(
            targetFiringRateHz = 5.0,
            rateTimeConstantMs = 1_000.0,
            learningRatePerSecond = 10.0,
            updateIntervalSteps = 1,
            minimumWeightNanoAmps = 1.0,
            maximumWeightNanoAmps = 10.0,
        )
        val network = SpikingNeuralNetwork(
            deltaTimeMs = 100.0,
            homeostasisConfig = config,
        ).apply {
            addNeuron(LifNeuron("source"))
            addNeuron(LifNeuron("target"))
            addSynapse(Synapse("silent-input", "source", "target", SynapseType.EXCITATORY, 2.0))
        }

        network.step()

        val expected = 2.0 * kotlin.math.exp(1.0)
        assertEquals(expected, network.synapseState("silent-input").weightNanoAmps, 1e-12)
    }

    @Test
    fun homeostasisPreservesRelativeExcitatoryWeightRatiosDuringScaling() {
        val network = SpikingNeuralNetwork(
            deltaTimeMs = 100.0,
            homeostasisConfig = HomeostasisConfig(
                targetFiringRateHz = 5.0,
                rateTimeConstantMs = 1_000.0,
                learningRatePerSecond = 1.0,
                updateIntervalSteps = 1,
                minimumWeightNanoAmps = 0.1,
                maximumWeightNanoAmps = 10.0,
            ),
        ).apply {
            addNeuron(LifNeuron("source-a"))
            addNeuron(LifNeuron("source-b"))
            addNeuron(LifNeuron("target"))
            addSynapse(Synapse("small", "source-a", "target", SynapseType.EXCITATORY, 2.0))
            addSynapse(Synapse("large", "source-b", "target", SynapseType.EXCITATORY, 4.0))
        }

        network.step()

        val small = network.synapseState("small").weightNanoAmps
        val large = network.synapseState("large").weightNanoAmps
        assertEquals(2.0, large / small, 1e-12)
        assertTrue(small > 2.0)
        assertTrue(large < 10.0)
    }

    @Test
    fun homeostasisReducesWeightsForOveractiveNeuronsWithinConfiguredBounds() {
        val network = SpikingNeuralNetwork(
            deltaTimeMs = 1.0,
            homeostasisConfig = HomeostasisConfig(
                targetFiringRateHz = 5.0,
                rateTimeConstantMs = 1.0,
                learningRatePerSecond = 10.0,
                updateIntervalSteps = 1,
                minimumWeightNanoAmps = 1.0,
                maximumWeightNanoAmps = 10.0,
            ),
        ).apply {
            addNeuron(LifNeuron("source"))
            addNeuron(LifNeuron("target"))
            addSynapse(Synapse("active-input", "source", "target", SynapseType.EXCITATORY, 8.0))
        }

        val result = network.step(mapOf("target" to 100.0))

        assertTrue(result.spikesThisStep.any { it.neuronId == "target" })
        assertTrue(network.synapseState("active-input").weightNanoAmps < 8.0)
        assertTrue(network.synapseState("active-input").weightNanoAmps >= 1.0)
    }

    @Test
    fun homeostasisLeavesInhibitoryWeightsUntouchedAndClampsExcitatoryWeights() {
        val network = SpikingNeuralNetwork(
            deltaTimeMs = 100.0,
            homeostasisConfig = HomeostasisConfig(
                targetFiringRateHz = 5.0,
                rateTimeConstantMs = 1_000.0,
                learningRatePerSecond = 100.0,
                updateIntervalSteps = 1,
                minimumWeightNanoAmps = 1.0,
                maximumWeightNanoAmps = 10.0,
            ),
        ).apply {
            addNeuron(LifNeuron("source"))
            addNeuron(LifNeuron("target"))
            addSynapse(Synapse("exc", "source", "target", SynapseType.EXCITATORY, 9.0))
            addSynapse(Synapse("inh", "source", "target", SynapseType.INHIBITORY, 9.0))
        }

        repeat(20) { network.step() }

        assertTrue(network.synapseState("exc").weightNanoAmps <= 10.0)
        assertEquals(9.0, network.synapseState("inh").weightNanoAmps)
    }

    @Test
    fun homeostasisResetClearsRateHistoryButPreservesLearnedWeights() {
        val network = SpikingNeuralNetwork(
            deltaTimeMs = 1.0,
            homeostasisConfig = HomeostasisConfig(
                targetFiringRateHz = 5.0,
                rateTimeConstantMs = 1.0,
                learningRatePerSecond = 10.0,
                updateIntervalSteps = 1,
                minimumWeightNanoAmps = 1.0,
                maximumWeightNanoAmps = 10.0,
            ),
        ).apply {
            addNeuron(LifNeuron("source"))
            addNeuron(LifNeuron("target"))
            addSynapse(Synapse("reset-homeostasis", "source", "target", SynapseType.EXCITATORY, 8.0))
        }

        network.step(mapOf("target" to 100.0))
        val learnedWeight = network.synapseState("reset-homeostasis").weightNanoAmps
        assertTrue(learnedWeight < 8.0)

        network.reset()
        assertEquals(learnedWeight, network.synapseState("reset-homeostasis").weightNanoAmps)

        network.step()
        assertTrue(
            network.synapseState("reset-homeostasis").weightNanoAmps > learnedWeight,
            "A cleared firing-rate trace should allow the silent target to recover upward.",
        )
    }

    @Test
    fun homeostasisIsDisabledByDefaultAndRejectsInvalidConfiguration() {
        val network = SpikingNeuralNetwork(deltaTimeMs = 1.0).apply {
            addNeuron(LifNeuron("source"))
            addNeuron(LifNeuron("target"))
            addSynapse(Synapse("unchanged", "source", "target", SynapseType.EXCITATORY, 2.0))
        }
        repeat(10) { network.step(mapOf("target" to 100.0)) }
        assertEquals(2.0, network.synapseState("unchanged").weightNanoAmps)

        assertFailsWith<IllegalArgumentException> {
            HomeostasisConfig(targetFiringRateHz = 0.0)
        }
        assertFailsWith<IllegalArgumentException> {
            HomeostasisConfig(rateTimeConstantMs = Double.NaN)
        }
        assertFailsWith<IllegalArgumentException> {
            HomeostasisConfig(updateIntervalSteps = 0)
        }
        assertFailsWith<IllegalArgumentException> {
            HomeostasisConfig(minimumWeightNanoAmps = 5.0, maximumWeightNanoAmps = 5.0)
        }
    }


    @Test
    fun homeostasisAndStdpShareTheStrictestWeightBounds() {
        val network = SpikingNeuralNetwork(
            deltaTimeMs = 1.0,
            stdpConfig = StdpConfig(maximumWeightNanoAmps = 8.0),
            homeostasisConfig = HomeostasisConfig(
                minimumWeightNanoAmps = 2.0,
                maximumWeightNanoAmps = 10.0,
            ),
        ).apply {
            addNeuron(LifNeuron("source"))
            addNeuron(LifNeuron("target"))
        }

        assertFailsWith<IllegalArgumentException> {
            network.addSynapse(Synapse("too-low", "source", "target", SynapseType.EXCITATORY, 1.0))
        }
        assertFailsWith<IllegalArgumentException> {
            network.addSynapse(Synapse("too-high", "source", "target", SynapseType.EXCITATORY, 9.0))
        }
        network.addSynapse(Synapse("within-bounds", "source", "target", SynapseType.EXCITATORY, 5.0))
        assertFailsWith<IllegalArgumentException> {
            network.updateSynapticWeight("within-bounds", 1.0)
        }
        assertFailsWith<IllegalArgumentException> {
            network.updateSynapticWeight("within-bounds", 9.0)
        }
    }

}
