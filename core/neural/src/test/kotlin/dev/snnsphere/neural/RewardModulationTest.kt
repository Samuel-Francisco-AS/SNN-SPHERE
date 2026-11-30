package dev.snnsphere.neural

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class RewardModulationTest {
    private fun network(): SpikingNeuralNetwork {
        val network = SpikingNeuralNetwork(
            deltaTimeMs = 1.0,
            rewardModulationConfig = RewardModulationConfig(
                eligibilityTimeConstantMs = 10_000.0,
                learningRateNanoAmps = 0.1,
                maximumWeightChangePerRewardNanoAmps = 0.5,
                maximumWeightNanoAmps = 2.0,
            ),
        )
        val parameters = NeuronParameters(
            restingPotentialMv = -70.0,
            resetPotentialMv = -70.0,
            thresholdPotentialMv = -69.0,
            membraneTimeConstantMs = 20.0,
            membraneResistanceMegaOhms = 10.0,
            refractoryPeriodMs = 0.0,
        )
        network.addNeuron(LifNeuron("pre", parameters))
        network.addNeuron(LifNeuron("post", parameters))
        network.addSynapse(Synapse("ex", "pre", "post", SynapseType.EXCITATORY, 1.0))
        network.addSynapse(Synapse("inh", "pre", "post", SynapseType.INHIBITORY, 1.0))
        return network
    }

    private fun createEligibility(network: SpikingNeuralNetwork) {
        network.step(mapOf("pre" to 100.0))
        network.step()
        network.step(mapOf("post" to 100.0))
        assertTrue(network.eligibilityState("ex").eligibility > 0.0)
    }

    @Test
    fun positiveRewardPotentiatesEligibleExcitatorySynapseOnly() {
        val network = network()
        createEligibility(network)
        val before = network.synapseState("ex").weightNanoAmps
        val inhibitoryBefore = network.synapseState("inh").weightNanoAmps
        val result = network.applyReward(RewardSignal(1.0))
        assertEquals(1, result.modifiedSynapseCount)
        assertTrue(network.synapseState("ex").weightNanoAmps > before)
        assertEquals(inhibitoryBefore, network.synapseState("inh").weightNanoAmps)
    }

    @Test
    fun negativeRewardWeakensEligibleExcitatorySynapse() {
        val network = network()
        createEligibility(network)
        val before = network.synapseState("ex").weightNanoAmps
        network.applyReward(RewardSignal(-1.0))
        assertTrue(network.synapseState("ex").weightNanoAmps < before)
    }

    @Test
    fun neutralRewardDoesNotChangeWeightsOrAdvanceSimulation() {
        val network = network()
        createEligibility(network)
        val before = network.synapseState("ex").weightNanoAmps
        val tickBefore = network.tick
        val result = network.applyReward(RewardSignal(0.0))
        assertEquals(0, result.modifiedSynapseCount)
        assertEquals(before, network.synapseState("ex").weightNanoAmps)
        assertEquals(tickBefore, network.tick)
    }

    @Test
    fun eligibilityDecaysAndResetClearsItButPreservesLearnedWeights() {
        val network = network()
        createEligibility(network)
        val eligibilityBefore = network.eligibilityState("ex").eligibility
        network.step()
        assertTrue(network.eligibilityState("ex").eligibility < eligibilityBefore)
        network.applyReward(RewardSignal(1.0))
        val learnedWeight = network.synapseState("ex").weightNanoAmps
        network.reset()
        assertEquals(0.0, network.eligibilityState("ex").eligibility)
        assertEquals(learnedWeight, network.synapseState("ex").weightNanoAmps)
    }

    @Test
    fun rejectsInvalidRewardAndConfigurationAndRequiresOptIn() {
        assertFailsWith<IllegalArgumentException> { RewardSignal(1.1) }
        assertFailsWith<IllegalArgumentException> { RewardSignal(Double.NaN) }
        assertFailsWith<IllegalArgumentException> { RewardModulationConfig(eligibilityTimeConstantMs = 0.0) }
        assertFailsWith<IllegalStateException> { SpikingNeuralNetwork().applyReward(RewardSignal(1.0)) }
    }

    @Test
    fun rewardUpdatesRespectConfiguredMaximumWeight() {
        val network = network()
        createEligibility(network)
        network.applyReward(RewardSignal(1.0))
        assertTrue(network.synapseState("ex").weightNanoAmps <= 2.0)
    }
}
