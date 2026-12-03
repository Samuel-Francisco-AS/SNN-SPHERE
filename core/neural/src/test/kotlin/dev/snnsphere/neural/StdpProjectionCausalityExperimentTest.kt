package dev.snnsphere.neural

import java.nio.file.Files
import java.nio.file.Path
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Seeded temporal-order audit of the isolated associative-to-motor projection.
 *
 * Every structured seed gets a genuinely different, precomputed jitter schedule.
 * Parameter comparisons within a seed/pattern share the exact same schedule,
 * isolating pairing and A-/A+ effects from random-input differences.
 */
class StdpProjectionCausalityExperimentTest {
    private enum class TemporalPattern {
        PRE_THEN_POST,
        POST_THEN_PRE,
        JITTERED_BALANCED,
        NO_STRUCTURED_INPUT,
    }

    private data class Condition(
        val name: String,
        val aMinusRatio: Double,
        val pairingMode: StdpPairingMode?,
        val temporalPattern: TemporalPattern,
        val spontaneousRateHz: Double = 0.0,
    )

    private data class EventSchedule(
        val currentsByStep: List<Map<String, Double>>,
        val fingerprint: Long,
    )

    private data class Checkpoint(
        val seed: Long,
        val condition: Condition,
        val step: Int,
        val sampleIntervalSteps: Int,
        val scheduleFingerprint: Long,
        val associativeRateHz: Double,
        val motorRateHz: Double,
        val cumulativeAssociativeSpikes: Int,
        val cumulativeMotorSpikes: Int,
        val meanWeightNanoAmps: Double,
        val minimumWeightNanoAmps: Double,
        val maximumWeightNanoAmps: Double,
        val p10WeightNanoAmps: Double,
        val medianWeightNanoAmps: Double,
        val p90WeightNanoAmps: Double,
        val floorFraction: Double,
        val ceilingFraction: Double,
        val netPotentiatedSynapses: Int,
        val netDepressedSynapses: Int,
        val positiveWeightDeltaNanoAmps: Double,
        val negativeWeightDeltaNanoAmps: Double,
    )

    @Test
    fun comparesPairingAndTemporalOrderAcrossIndependentSeededSchedules() {
        val rows = SEEDS.flatMap { seed ->
            CONDITIONS.flatMap { condition -> runCondition(seed, condition) }
        }

        assertEquals(SEEDS.size * CONDITIONS.size * CHECKPOINT_STEPS.size, rows.size)
        assertTrue(rows.all { row ->
            listOf(
                row.associativeRateHz, row.motorRateHz, row.meanWeightNanoAmps,
                row.minimumWeightNanoAmps, row.maximumWeightNanoAmps,
                row.p10WeightNanoAmps, row.medianWeightNanoAmps, row.p90WeightNanoAmps,
                row.floorFraction, row.ceilingFraction,
                row.positiveWeightDeltaNanoAmps, row.negativeWeightDeltaNanoAmps,
            ).all(Double::isFinite)
        })
        assertTrue(rows.all { it.floorFraction in 0.0..1.0 && it.ceilingFraction in 0.0..1.0 })
        assertTrue(rows.all { it.step in CHECKPOINT_STEPS })

        // Six seeds must now represent six distinct schedules, not duplicate trajectories.
        for (pattern in STRUCTURED_PATTERNS) {
            val fingerprints = SEEDS.map { seed ->
                rows.first { it.seed == seed && it.condition.temporalPattern == pattern }.scheduleFingerprint
            }
            assertEquals(SEEDS.size, fingerprints.toSet().size, "Schedules must differ for $pattern")
        }

        // Paired conditions for a seed/pattern must consume the same randomized input.
        for (seed in SEEDS) {
            for (pattern in STRUCTURED_PATTERNS) {
                val fingerprints = rows.filter {
                    it.seed == seed && it.condition.temporalPattern == pattern
                }.map { it.scheduleFingerprint }.toSet()
                assertEquals(1, fingerprints.size, "Paired conditions must share schedule: $seed/$pattern")
            }
        }

        val report = writeReport(rows)
        println("SNN_STDP_PROJECTION_CAUSALITY_REPORT=${report.toAbsolutePath()}")
        println("SNN_STDP_PROJECTION_CAUSALITY_ROWS=${rows.size}")
        println("SNN_STDP_PROJECTION_CAUSALITY_SEEDS=${SEEDS.size}")
        println("SNN_STDP_PROJECTION_CAUSALITY_CONDITIONS=${CONDITIONS.size}")
        println("SNN_STDP_PROJECTION_CAUSALITY_CHECKPOINTS=${CHECKPOINT_STEPS.joinToString()}")
    }

    private fun runCondition(seed: Long, condition: Condition): List<Checkpoint> {
        val schedule = if (condition.temporalPattern == TemporalPattern.NO_STRUCTURED_INPUT) {
            EventSchedule(List(TOTAL_STEPS) { emptyMap<String, Double>() }, 0L)
        } else {
            buildSchedule(seed, condition.temporalPattern)
        }
        val stdp = condition.pairingMode?.let { pairing ->
            StdpConfig(
                aPlusNanoAmps = 0.01,
                aMinusNanoAmps = 0.01 * condition.aMinusRatio,
                tauPlusMs = 20.0,
                tauMinusMs = 20.0,
                maximumWeightNanoAmps = 10.0,
                pairingMode = pairing,
            )
        }
        val network = SpikingNeuralNetwork(
            deltaTimeMs = 1.0,
            spontaneousActivityGenerator = SpontaneousActivityGenerator(
                seed = seed + condition.name.hashCode().toLong() * 31L,
                eventRateHz = condition.spontaneousRateHz,
                pulseCurrentNanoAmps = 32.0,
            ),
            stdpConfig = stdp,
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
        var previousAssociativeSpikes = 0
        var previousMotorSpikes = 0
        var cumulativeAssociativeSpikes = 0
        var cumulativeMotorSpikes = 0
        var previousCheckpointStep = 0
        val rows = mutableListOf<Checkpoint>()

        repeat(TOTAL_STEPS) { zeroBasedStep ->
            val spikes = network.step(schedule.currentsByStep[zeroBasedStep])
                .spikesThisStep.map { it.neuronId }.toSet()
            cumulativeAssociativeSpikes += associativeIds.count { it in spikes }
            cumulativeMotorSpikes += motorIds.count { it in spikes }

            val step = zeroBasedStep + 1
            if (step in CHECKPOINT_STEPS) {
                val weights = synapseIds.map { network.synapseState(it).weightNanoAmps }
                if (condition.pairingMode == null) {
                    assertTrue(weights.all { kotlin.math.abs(it - INITIAL_WEIGHT_NANO_AMPS) <= 1e-12 })
                }
                val deltas = weights.zip(previousWeights) { current, previous -> current - previous }
                val intervalSteps = step - previousCheckpointStep
                val associativeWindowSpikes = cumulativeAssociativeSpikes - previousAssociativeSpikes
                val motorWindowSpikes = cumulativeMotorSpikes - previousMotorSpikes
                val sorted = weights.sorted()
                rows += Checkpoint(
                    seed = seed,
                    condition = condition,
                    step = step,
                    sampleIntervalSteps = intervalSteps,
                    scheduleFingerprint = schedule.fingerprint,
                    associativeRateHz = associativeWindowSpikes.toDouble() /
                        (associativeIds.size * intervalSteps / 1_000.0),
                    motorRateHz = motorWindowSpikes.toDouble() /
                        (motorIds.size * intervalSteps / 1_000.0),
                    cumulativeAssociativeSpikes = cumulativeAssociativeSpikes,
                    cumulativeMotorSpikes = cumulativeMotorSpikes,
                    meanWeightNanoAmps = weights.average(),
                    minimumWeightNanoAmps = sorted.first(),
                    maximumWeightNanoAmps = sorted.last(),
                    p10WeightNanoAmps = percentile(sorted, 0.10),
                    medianWeightNanoAmps = percentile(sorted, 0.50),
                    p90WeightNanoAmps = percentile(sorted, 0.90),
                    floorFraction = weights.count { it <= WEIGHT_FLOOR_NANO_AMPS }.toDouble() / weights.size,
                    ceilingFraction = weights.count { it >= MAXIMUM_WEIGHT_NANO_AMPS }.toDouble() / weights.size,
                    netPotentiatedSynapses = deltas.count { it > WEIGHT_DELTA_EPSILON },
                    netDepressedSynapses = deltas.count { it < -WEIGHT_DELTA_EPSILON },
                    positiveWeightDeltaNanoAmps = deltas.filter { it > 0.0 }.sum(),
                    negativeWeightDeltaNanoAmps = -deltas.filter { it < 0.0 }.sum(),
                )
                previousWeights = weights
                previousAssociativeSpikes = cumulativeAssociativeSpikes
                previousMotorSpikes = cumulativeMotorSpikes
                previousCheckpointStep = step
            }
        }
        return rows
    }

    private fun buildSchedule(seed: Long, pattern: TemporalPattern): EventSchedule {
        val random = Random(seed + pattern.ordinal * 100_003L)
        val events: Array<MutableMap<String, Double>> = Array(TOTAL_STEPS) { linkedMapOf() }
        var fingerprint = FNV_OFFSET_BASIS

        fun addEvent(step: Int, neuronId: String) {
            events[step][neuronId] = 32.0
            fingerprint = (fingerprint xor step.toLong()) * FNV_PRIME
            fingerprint = (fingerprint xor neuronId.hashCode().toLong()) * FNV_PRIME
        }

        val associativeIds = List(4) { "assoc-$it" }
        val motorIds = List(4) { "motor-$it" }
        for (cycleStart in 0 until TOTAL_STEPS step CYCLE_STEPS) {
            when (pattern) {
                TemporalPattern.PRE_THEN_POST -> {
                    associativeIds.forEach { id ->
                        addEvent(cycleStart + random.nextInt(1, 4), id)
                    }
                    motorIds.forEach { id ->
                        addEvent(cycleStart + random.nextInt(9, 12), id)
                    }
                }
                TemporalPattern.POST_THEN_PRE -> {
                    motorIds.forEach { id ->
                        addEvent(cycleStart + random.nextInt(1, 4), id)
                    }
                    associativeIds.forEach { id ->
                        addEvent(cycleStart + random.nextInt(9, 12), id)
                    }
                }
                TemporalPattern.JITTERED_BALANCED -> {
                    // Independent phase jitter per neuron lets each synapse experience
                    // both temporal orders across cycles instead of one global phase.
                    associativeIds.forEach { id ->
                        addEvent(cycleStart + random.nextInt(1, CYCLE_STEPS), id)
                    }
                    motorIds.forEach { id ->
                        addEvent(cycleStart + random.nextInt(1, CYCLE_STEPS), id)
                    }
                }
                TemporalPattern.NO_STRUCTURED_INPUT -> Unit
            }
        }
        return EventSchedule(events.map { it.toMap() }, fingerprint)
    }

    private fun percentile(sorted: List<Double>, fraction: Double): Double {
        val index = (fraction * (sorted.size - 1)).toInt()
        return sorted[index]
    }

    private fun writeReport(rows: List<Checkpoint>): Path {
        val csv = buildString {
            appendLine(
                "seed,condition,a_minus_over_a_plus,pairing_mode,temporal_pattern,spontaneous_rate_hz," +
                    "step,sample_interval_steps,schedule_fingerprint,associative_rate_hz,motor_rate_hz," +
                    "cumulative_associative_spikes,cumulative_motor_spikes,mean_weight_nA,min_weight_nA," +
                    "max_weight_nA,p10_weight_nA,median_weight_nA,p90_weight_nA,floor_fraction," +
                    "ceiling_fraction,net_potentiated_synapses,net_depressed_synapses," +
                    "positive_net_delta_nA,negative_net_delta_nA",
            )
            rows.forEach { row ->
                appendLine(
                    listOf(
                        row.seed, row.condition.name, row.condition.aMinusRatio,
                        row.condition.pairingMode?.name ?: "DISABLED",
                        row.condition.temporalPattern.name, row.condition.spontaneousRateHz,
                        row.step, row.sampleIntervalSteps, row.scheduleFingerprint,
                        row.associativeRateHz, row.motorRateHz,
                        row.cumulativeAssociativeSpikes, row.cumulativeMotorSpikes,
                        row.meanWeightNanoAmps, row.minimumWeightNanoAmps,
                        row.maximumWeightNanoAmps, row.p10WeightNanoAmps,
                        row.medianWeightNanoAmps, row.p90WeightNanoAmps,
                        row.floorFraction, row.ceilingFraction,
                        row.netPotentiatedSynapses, row.netDepressedSynapses,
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
        const val MAXIMUM_WEIGHT_NANO_AMPS = 10.0
        const val WEIGHT_DELTA_EPSILON = 1e-12
        const val TOTAL_STEPS = 5_000
        const val CYCLE_STEPS = 20
        const val REPORT_FILE = "stdp-projection-causality.csv"
        const val FNV_OFFSET_BASIS = -3750763034362895579L
        const val FNV_PRIME = 1099511628211L
        val CHECKPOINT_STEPS = listOf(1_000, 3_000, 5_000)
        val SEEDS = listOf(93_101L, 93_102L, 93_103L, 93_104L, 93_105L, 93_106L)
        val STRUCTURED_PATTERNS = listOf(
            TemporalPattern.PRE_THEN_POST,
            TemporalPattern.POST_THEN_PRE,
            TemporalPattern.JITTERED_BALANCED,
        )
        val CONDITIONS = buildList {
            STRUCTURED_PATTERNS.forEach { pattern ->
                listOf(1.2, 1.0).forEach { ratio ->
                    listOf(StdpPairingMode.ALL_TO_ALL, StdpPairingMode.NEAREST_NEIGHBOR).forEach { pairing ->
                        add(
                            Condition(
                                name = "${if (ratio == 1.2) "A120" else "A100"}_${pairing.name}_${pattern.name}",
                                aMinusRatio = ratio,
                                pairingMode = pairing,
                                temporalPattern = pattern,
                            ),
                        )
                    }
                }
            }
            add(
                Condition(
                    name = "NO_SENSORY_INPUT",
                    aMinusRatio = 1.2,
                    pairingMode = StdpPairingMode.ALL_TO_ALL,
                    temporalPattern = TemporalPattern.NO_STRUCTURED_INPUT,
                    spontaneousRateHz = 2.0,
                ),
            )
            add(
                Condition(
                    name = "PLASTICITY_DISABLED",
                    aMinusRatio = 1.2,
                    pairingMode = null,
                    temporalPattern = TemporalPattern.JITTERED_BALANCED,
                ),
            )
        }
    }
}
