package dev.snnsphere.neural

import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Bounded causal audit of STDP pairing bias in an isolated associative-to-motor
 * projection. It compares A-/A+ ratios 1.2 and 1.0 with all-to-all and
 * nearest-neighbor pairing, plus a spontaneous-only no-sensory-input control.
 *
 * The four associative cells are driven as a fixed relay; only their outgoing
 * excitatory projection to four motor cells is plastic. This deliberately avoids
 * changing V2 or mixing in recurrent/sensory-to-associative plasticity.
 */
class StdpProjectionCausalityExperimentTest {
    private enum class Condition(
        val aMinusRatio: Double,
        val pairingMode: StdpPairingMode,
        val structuredInput: Boolean,
        val spontaneousRateHz: Double,
    ) {
        A120_ALL_TO_ALL(1.2, StdpPairingMode.ALL_TO_ALL, true, 0.0),
        A100_ALL_TO_ALL(1.0, StdpPairingMode.ALL_TO_ALL, true, 0.0),
        A120_NEAREST(1.2, StdpPairingMode.NEAREST_NEIGHBOR, true, 0.0),
        A100_NEAREST(1.0, StdpPairingMode.NEAREST_NEIGHBOR, true, 0.0),
        NO_SENSORY_INPUT(1.2, StdpPairingMode.ALL_TO_ALL, false, 2.0),
    }

    private data class Checkpoint(
        val seed: Long,
        val condition: Condition,
        val step: Int,
        val associativeRateHz: Double,
        val motorRateHz: Double,
        val meanWeightNanoAmps: Double,
        val minimumWeightNanoAmps: Double,
        val maximumWeightNanoAmps: Double,
        val p10WeightNanoAmps: Double,
        val medianWeightNanoAmps: Double,
        val p90WeightNanoAmps: Double,
        val floorFraction: Double,
        val netPotentiatedSynapses: Int,
        val netDepressedSynapses: Int,
        val positiveWeightDeltaNanoAmps: Double,
        val negativeWeightDeltaNanoAmps: Double,
    )

    @Test
    fun nearestNeighborPairsEachSpikeAtMostOnce() {
        val parameters = NeuronParameters(
            restingPotentialMv = -70.0,
            resetPotentialMv = -70.0,
            thresholdPotentialMv = -69.0,
            membraneTimeConstantMs = 20.0,
            membraneResistanceMegaOhms = 10.0,
            refractoryPeriodMs = 0.0,
        )
        val network = SpikingNeuralNetwork(
            deltaTimeMs = 1.0,
            stdpConfig = StdpConfig(
                aPlusNanoAmps = 0.01,
                aMinusNanoAmps = 0.012,
                tauPlusMs = 20.0,
                tauMinusMs = 20.0,
                pairingMode = StdpPairingMode.NEAREST_NEIGHBOR,
            ),
        ).apply {
            addNeuron(LifNeuron("pre", parameters))
            addNeuron(LifNeuron("post", parameters))
            addSynapse(
                Synapse(
                    id = "projection",
                    sourceNeuronId = "pre",
                    targetNeuronId = "post",
                    type = SynapseType.EXCITATORY,
                    weightNanoAmps = 1.5,
                    delaySteps = 1,
                ),
            )
        }

        network.step(mapOf("pre" to 100.0))
        network.step() // Presynaptic arrival at tick 1.
        network.step(mapOf("post" to 100.0)) // Causal pair at tick 2.
        val afterCausalPair = network.synapseState("projection").weightNanoAmps
        assertEquals(1.5 + 0.01 * kotlin.math.exp(-1.0 / 20.0), afterCausalPair, 1e-12)

        network.step(mapOf("post" to 100.0)) // Cannot reuse the already-paired pre spike.
        assertEquals(afterCausalPair, network.synapseState("projection").weightNanoAmps, 1e-12)

        network.step(mapOf("post" to 100.0)) // Latest post spike is now unpaired.
        network.step(mapOf("pre" to 100.0))
        network.step() // Presynaptic arrival follows the latest post spike by one step.
        val afterAntiCausalPair = network.synapseState("projection").weightNanoAmps
        assertEquals(
            afterCausalPair - 0.012 * kotlin.math.exp(-2.0 / 20.0),
            afterAntiCausalPair,
            1e-12,
        )
    }

    @Test
    fun comparesStdpBiasAndPairingOnAssociativeToMotorProjection() {
        val rows = SEEDS.flatMap { seed ->
            Condition.entries.flatMap { condition -> runCondition(seed, condition) }
        }

        assertEquals(SEEDS.size * Condition.entries.size * CHECKPOINTS.size, rows.size)
        assertTrue(rows.all { row ->
            listOf(
                row.associativeRateHz, row.motorRateHz, row.meanWeightNanoAmps,
                row.minimumWeightNanoAmps, row.maximumWeightNanoAmps,
                row.p10WeightNanoAmps, row.medianWeightNanoAmps, row.p90WeightNanoAmps,
                row.floorFraction, row.positiveWeightDeltaNanoAmps, row.negativeWeightDeltaNanoAmps,
            ).all(Double::isFinite)
        })
        assertTrue(rows.all { it.floorFraction in 0.0..1.0 })
        val report = writeReport(rows)
        println("SNN_STDP_PROJECTION_CAUSALITY_REPORT=${report.toAbsolutePath()}")
        println("SNN_STDP_PROJECTION_CAUSALITY_ROWS=${rows.size}")
        println("SNN_STDP_PROJECTION_CAUSALITY_SEEDS=${SEEDS.size}")
        println("SNN_STDP_PROJECTION_CAUSALITY_CONDITIONS=${Condition.entries.joinToString()}")
    }

    private fun runCondition(seed: Long, condition: Condition): List<Checkpoint> {
        val network = SpikingNeuralNetwork(
            deltaTimeMs = 1.0,
            spontaneousActivityGenerator = SpontaneousActivityGenerator(
                seed = seed + condition.ordinal * 10_000L,
                eventRateHz = condition.spontaneousRateHz,
                pulseCurrentNanoAmps = 32.0,
            ),
            stdpConfig = StdpConfig(
                aPlusNanoAmps = 0.01,
                aMinusNanoAmps = 0.01 * condition.aMinusRatio,
                tauPlusMs = 20.0,
                tauMinusMs = 20.0,
                maximumWeightNanoAmps = 10.0,
                pairingMode = condition.pairingMode,
            ),
        )
        val neuronParameters = NeuronParameters(
            restingPotentialMv = -70.0,
            resetPotentialMv = -70.0,
            thresholdPotentialMv = -55.0,
            membraneTimeConstantMs = 20.0,
            membraneResistanceMegaOhms = 10.0,
            refractoryPeriodMs = 2.0,
        )
        val associativeIds = List(4) { "assoc-$it" }
        val motorIds = List(4) { "motor-$it" }
        (associativeIds + motorIds).forEach { id ->
            network.addNeuron(LifNeuron(id, neuronParameters))
        }
        associativeIds.forEachIndexed { sourceIndex, sourceId ->
            motorIds.forEachIndexed { targetIndex, targetId ->
                network.addSynapse(
                    Synapse(
                        id = "assoc-motor-$sourceIndex-$targetIndex",
                        sourceNeuronId = sourceId,
                        targetNeuronId = targetId,
                        type = SynapseType.EXCITATORY,
                        weightNanoAmps = INITIAL_WEIGHT_NANO_AMPS,
                        delaySteps = 1,
                        decayTimeConstantMs = 5.0,
                    ),
                )
            }
        }

        val synapseIds = associativeIds.indices.flatMap { source ->
            motorIds.indices.map { target -> "assoc-motor-$source-$target" }
        }
        var previousWeights = synapseIds.map { network.synapseState(it).weightNanoAmps }
        val previousAssocCounts = IntArray(associativeIds.size)
        val previousMotorCounts = IntArray(motorIds.size)
        val totalAssocCounts = IntArray(associativeIds.size)
        val totalMotorCounts = IntArray(motorIds.size)
        val rows = mutableListOf<Checkpoint>()

        repeat(TOTAL_STEPS) { step ->
            val currents = if (!condition.structuredInput) {
                emptyMap()
            } else {
                buildMap {
                    // Postsynaptic pulses precede the associative relay pulse by 10 ms.
                    // The relay then also drives delayed postsynaptic activity, exposing
                    // both anti-causal and causal pair contributions in the same protocol.
                    if (step % CYCLE_STEPS == 0) {
                        motorIds.forEach { put(it, 32.0) }
                    }
                    if (step % CYCLE_STEPS == SOURCE_PHASE) {
                        associativeIds.forEach { put(it, 32.0) }
                    }
                }
            }
            val spikes = network.step(currents).spikesThisStep.map { it.neuronId }.toSet()
            associativeIds.forEachIndexed { index, id -> if (id in spikes) totalAssocCounts[index]++ }
            motorIds.forEachIndexed { index, id -> if (id in spikes) totalMotorCounts[index]++ }

            if ((step + 1) % CHECKPOINT_INTERVAL == 0) {
                val weights = synapseIds.map { network.synapseState(it).weightNanoAmps }
                val deltas = weights.zip(previousWeights) { current, previous -> current - previous }
                val assocWindowSpikes = totalAssocCounts.indices.sumOf {
                    totalAssocCounts[it] - previousAssocCounts[it]
                }
                val motorWindowSpikes = totalMotorCounts.indices.sumOf {
                    totalMotorCounts[it] - previousMotorCounts[it]
                }
                val sorted = weights.sorted()
                rows += Checkpoint(
                    seed = seed,
                    condition = condition,
                    step = step + 1,
                    associativeRateHz = assocWindowSpikes.toDouble() /
                        (associativeIds.size * CHECKPOINT_INTERVAL / 1_000.0),
                    motorRateHz = motorWindowSpikes.toDouble() /
                        (motorIds.size * CHECKPOINT_INTERVAL / 1_000.0),
                    meanWeightNanoAmps = weights.average(),
                    minimumWeightNanoAmps = sorted.first(),
                    maximumWeightNanoAmps = sorted.last(),
                    p10WeightNanoAmps = percentile(sorted, 0.10),
                    medianWeightNanoAmps = percentile(sorted, 0.50),
                    p90WeightNanoAmps = percentile(sorted, 0.90),
                    floorFraction = weights.count { it <= WEIGHT_FLOOR_NANO_AMPS }.toDouble() / weights.size,
                    netPotentiatedSynapses = deltas.count { it > WEIGHT_DELTA_EPSILON },
                    netDepressedSynapses = deltas.count { it < -WEIGHT_DELTA_EPSILON },
                    positiveWeightDeltaNanoAmps = deltas.filter { it > 0.0 }.sum(),
                    negativeWeightDeltaNanoAmps = -deltas.filter { it < 0.0 }.sum(),
                )
                previousWeights = weights
                totalAssocCounts.copyInto(previousAssocCounts)
                totalMotorCounts.copyInto(previousMotorCounts)
            }
        }
        return rows
    }

    private fun percentile(sorted: List<Double>, fraction: Double): Double {
        val index = (fraction * (sorted.size - 1)).toInt()
        return sorted[index]
    }

    private fun writeReport(rows: List<Checkpoint>): Path {
        val csv = buildString {
            appendLine(
                "seed,condition,a_minus_over_a_plus,pairing_mode,structured_input,step," +
                    "associative_rate_hz,motor_rate_hz,mean_weight_nA,min_weight_nA,max_weight_nA," +
                    "p10_weight_nA,median_weight_nA,p90_weight_nA,floor_fraction," +
                    "net_potentiated_synapses,net_depressed_synapses,positive_net_delta_nA,negative_net_delta_nA",
            )
            rows.forEach { row ->
                appendLine(
                    listOf(
                        row.seed, row.condition.name, row.condition.aMinusRatio,
                        row.condition.pairingMode.name, row.condition.structuredInput, row.step,
                        row.associativeRateHz, row.motorRateHz, row.meanWeightNanoAmps,
                        row.minimumWeightNanoAmps, row.maximumWeightNanoAmps,
                        row.p10WeightNanoAmps, row.medianWeightNanoAmps, row.p90WeightNanoAmps,
                        row.floorFraction, row.netPotentiatedSynapses, row.netDepressedSynapses,
                        row.positiveWeightDeltaNanoAmps, row.negativeWeightDeltaNanoAmps,
                    ).joinToString(","),
                )
            }
        }
        val directory = Path.of("build", "reports", "experiments")
        Files.createDirectories(directory)
        return directory.resolve(REPORT_FILE).also { Files.writeString(it, csv) }
    }

    private companion object {
        const val INITIAL_WEIGHT_NANO_AMPS = 2.5
        const val WEIGHT_FLOOR_NANO_AMPS = 1e-9
        const val WEIGHT_DELTA_EPSILON = 1e-12
        const val TOTAL_STEPS = 1_000
        const val CHECKPOINT_INTERVAL = 100
        const val CHECKPOINTS = 10
        const val CYCLE_STEPS = 20
        const val SOURCE_PHASE = 10
        const val REPORT_FILE = "stdp-projection-causality.csv"
        val SEEDS = listOf(93_101L, 93_102L, 93_103L, 93_104L, 93_105L, 93_106L)
    }
}
