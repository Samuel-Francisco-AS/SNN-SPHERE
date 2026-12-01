package dev.snnsphere.neural

import java.nio.file.Files
import java.nio.file.Path
import kotlin.math.exp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Bounded mechanism audit: verifies STDP timing/sign, reward eligibility timing/sign,
 * reward magnitude scaling, and the additive interaction of the two independent rules.
 * This is a mathematical audit, not a task-learning benchmark.
 */
class PlasticityMechanismAuditTest {
    private data class AuditRow(
        val mechanism: String,
        val reward: Double,
        val eligibility: Double,
        val expectedDelta: Double,
        val actualDelta: Double,
    )

    private val neuronParameters = NeuronParameters(
        restingPotentialMv = -70.0,
        resetPotentialMv = -70.0,
        thresholdPotentialMv = -69.0,
        membraneTimeConstantMs = 20.0,
        membraneResistanceMegaOhms = 10.0,
        refractoryPeriodMs = 0.0,
    )

    private fun network(
        stdp: StdpConfig? = null,
        reward: RewardModulationConfig? = null,
        delaySteps: Int = 1,
    ): SpikingNeuralNetwork = SpikingNeuralNetwork(
        deltaTimeMs = 1.0,
        stdpConfig = stdp,
        rewardModulationConfig = reward,
    ).apply {
        addNeuron(LifNeuron("pre", neuronParameters))
        addNeuron(LifNeuron("post", neuronParameters))
        addSynapse(
            Synapse(
                id = "ex",
                sourceNeuronId = "pre",
                targetNeuronId = "post",
                type = SynapseType.EXCITATORY,
                weightNanoAmps = 1.5,
                delaySteps = delaySteps,
            ),
        )
    }

    private fun stdpConfig() = StdpConfig(
        aPlusNanoAmps = 0.01,
        aMinusNanoAmps = 0.012,
        tauPlusMs = 20.0,
        tauMinusMs = 20.0,
        maximumWeightNanoAmps = 100.0,
    )

    private fun rewardConfig() = RewardModulationConfig(
        eligibilityTimeConstantMs = 1_000.0,
        learningRateNanoAmps = 0.01,
        maximumEligibility = 10.0,
        maximumWeightChangePerRewardNanoAmps = 0.1,
        maximumWeightNanoAmps = 100.0,
    )

    private fun causalRewardEligibility(network: SpikingNeuralNetwork): Double {
        network.step(mapOf("pre" to 100.0))
        network.step() // Presynaptic arrival is registered.
        network.step(mapOf("post" to 100.0))
        return network.eligibilityState("ex").eligibility
    }

    @Test
    fun auditsPlasticitySignsTimingAndRewardScale() {
        val rows = mutableListOf<AuditRow>()

        // STDP: pre-arrival precedes post spike by one trace-decay interval.
        val causal = network(stdp = stdpConfig(), delaySteps = 2)
        causal.step(mapOf("pre" to 100.0))
        causal.step()
        causal.step()
        val causalBeforePost = causal.synapseState("ex").weightNanoAmps
        causal.step(mapOf("post" to 100.0))
        val causalDelta = causal.synapseState("ex").weightNanoAmps - causalBeforePost
        val expectedCausal = 0.01 * exp(-1.0 / 20.0)
        assertEquals(expectedCausal, causalDelta, 1e-12)
        rows += AuditRow("STDP_CAUSAL", 0.0, 0.0, expectedCausal, causalDelta)

        // STDP: post spike precedes presynaptic arrival by two trace-decay intervals.
        val antiCausal = network(stdp = stdpConfig())
        antiCausal.step(mapOf("post" to 100.0))
        antiCausal.step(mapOf("pre" to 100.0))
        val antiBeforeArrival = antiCausal.synapseState("ex").weightNanoAmps
        antiCausal.step()
        val antiDelta = antiCausal.synapseState("ex").weightNanoAmps - antiBeforeArrival
        val expectedAnti = -0.012 * exp(-2.0 / 20.0)
        assertEquals(expectedAnti, antiDelta, 1e-12)
        rows += AuditRow("STDP_ANTI_CAUSAL", 0.0, 0.0, expectedAnti, antiDelta)

        // A pre-arrival and post spike in the same tick form a zero-lag neutral pair.
        val zeroLag = network(stdp = stdpConfig())
        zeroLag.step(mapOf("pre" to 100.0))
        zeroLag.step(mapOf("post" to 100.0))
        val zeroLagDelta = zeroLag.synapseState("ex").weightNanoAmps - 1.5
        assertEquals(0.0, zeroLagDelta, 1e-12)
        rows += AuditRow("STDP_ZERO_LAG", 0.0, 0.0, 0.0, zeroLagDelta)

        // Reward: causal eligibility is positive; signed reward controls update direction.
        val positive = network(reward = rewardConfig())
        val positiveEligibility = causalRewardEligibility(positive)
        val positiveBefore = positive.synapseState("ex").weightNanoAmps
        positive.applyReward(RewardSignal(1.0))
        val positiveDelta = positive.synapseState("ex").weightNanoAmps - positiveBefore
        val expectedPositive = 0.01 * positiveEligibility
        assertEquals(expectedPositive, positiveDelta, 1e-12)
        assertTrue(positiveEligibility > 0.0)
        rows += AuditRow("REWARD_CAUSAL_POSITIVE", 1.0, positiveEligibility, expectedPositive, positiveDelta)

        val negative = network(reward = rewardConfig())
        val negativeEligibility = causalRewardEligibility(negative)
        val negativeBefore = negative.synapseState("ex").weightNanoAmps
        negative.applyReward(RewardSignal(-1.0))
        val negativeDelta = negative.synapseState("ex").weightNanoAmps - negativeBefore
        val expectedNegative = -0.01 * negativeEligibility
        assertEquals(expectedNegative, negativeDelta, 1e-12)
        rows += AuditRow("REWARD_CAUSAL_NEGATIVE", -1.0, negativeEligibility, expectedNegative, negativeDelta)

        // Calibrate a small progress-like reward against the default learning rate.
        val weak = network(reward = rewardConfig())
        val weakEligibility = causalRewardEligibility(weak)
        val weakBefore = weak.synapseState("ex").weightNanoAmps
        weak.applyReward(RewardSignal(0.0001))
        val weakDelta = weak.synapseState("ex").weightNanoAmps - weakBefore
        val expectedWeak = 0.01 * 0.0001 * weakEligibility
        assertEquals(expectedWeak, weakDelta, 1e-12)
        assertTrue(weakDelta > 0.0 && weakDelta < 1e-6)
        rows += AuditRow("REWARD_SMALL_PROGRESS_SIGNAL", 0.0001, weakEligibility, expectedWeak, weakDelta)

        // The current architecture applies independent additive STDP and reward updates.
        val combined = network(stdpConfig(), rewardConfig(), delaySteps = 2)
        combined.step(mapOf("pre" to 100.0))
        combined.step()
        combined.step()
        val combinedBeforePost = combined.synapseState("ex").weightNanoAmps
        combined.step(mapOf("post" to 100.0))
        val stdpPart = 0.01 * exp(-1.0 / 20.0)
        val combinedEligibility = combined.eligibilityState("ex").eligibility
        val beforeReward = combined.synapseState("ex").weightNanoAmps
        combined.applyReward(RewardSignal(1.0))
        val combinedDelta = combined.synapseState("ex").weightNanoAmps - combinedBeforePost
        val expectedCombined = stdpPart + 0.01 * combinedEligibility
        assertEquals(expectedCombined, combinedDelta, 1e-12)
        assertEquals(stdpPart(), beforeReward - combinedBeforePost, 1e-12)
        rows += AuditRow("STDP_PLUS_REWARD_ADDITIVE", 1.0, combinedEligibility, expectedCombined, combinedDelta)

        val csv = buildString {
            appendLine("mechanism,reward,eligibility,expected_delta_nA,actual_delta_nA")
            rows.forEach { row ->
                appendLine("${row.mechanism},${row.reward},${row.eligibility},${row.expectedDelta},${row.actualDelta}")
            }
        }
        val output = Path.of("build", "reports", "experiments", "plasticity-mechanism-audit.csv")
        Files.createDirectories(output.parent)
        Files.writeString(output, csv)
        println("SNN_PLASTICITY_MECHANISM_AUDIT=${output.toAbsolutePath()}")
        assertEquals(7, rows.size)
    }

    private fun stdpPart(): Double = 0.01 * exp(-1.0 / 20.0)
}
