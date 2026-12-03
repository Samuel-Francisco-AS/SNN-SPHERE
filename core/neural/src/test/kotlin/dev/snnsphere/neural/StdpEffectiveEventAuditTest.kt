package dev.snnsphere.neural

import java.nio.file.Files
import java.nio.file.Path
import kotlin.math.abs
import kotlin.math.exp
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Reconstructs STDP pairs from the actual synaptic-arrival and postsynaptic-spike
 * events emitted by the network. It compares physical timestamps with the legacy
 * step-index convention used by the current trace implementation.
 */
class StdpEffectiveEventAuditTest {
    private enum class Pattern {
        PRE_THEN_POST,
        POST_THEN_PRE,
        JITTERED_BALANCED,
    }

    private enum class Clock {
        PHYSICAL_EVENT_TIME,
        LEGACY_STEP_INDEX,
    }

    private data class Schedule(
        val prePulseSteps: Set<Int>,
        val postPulseSteps: Set<Int>,
        val fingerprint: Long,
    )

    private data class PairSummary(
        val causalPairs: Int,
        val antiCausalPairs: Int,
        val neutralPairs: Int,
        val potentiationNanoAmps: Double,
        val depressionNanoAmps: Double,
    ) {
        val netDeltaNanoAmps: Double
            get() = potentiationNanoAmps - depressionNanoAmps
    }

    private data class Row(
        val seed: Long,
        val pattern: Pattern,
        val pairingMode: StdpPairingMode,
        val scheduleFingerprint: Long,
        val preArrivals: Int,
        val postSpikes: Int,
        val unexpectedSpikes: Int,
        val physical: PairSummary,
        val stepIndex: PairSummary,
        val observedWeightDeltaNanoAmps: Double,
    )

    private class RecordingObserver : StdpEventObserver {
        val events = mutableListOf<StdpObservedEvent>()

        override fun observes(synapseId: String): Boolean = synapseId == SYNAPSE_ID

        override fun onEvent(event: StdpObservedEvent) {
            events += event
        }
    }

    @Test
    fun reconstructsEffectivePairsAndChecksTheImplementedClockConvention() {
        val rows = SEEDS.flatMap { seed ->
            PATTERNS.flatMap { pattern ->
                PAIRING_MODES.map { pairingMode ->
                    runCondition(seed, pattern, pairingMode)
                }
            }
        }

        assertEquals(SEEDS.size * PATTERNS.size * PAIRING_MODES.size, rows.size)
        for (pattern in PATTERNS) {
            assertEquals(
                SEEDS.size,
                rows.filter { it.pattern == pattern }.map { it.scheduleFingerprint }.toSet().size,
                "Each seed must produce a distinct $pattern schedule",
            )
        }
        for (seed in SEEDS) {
            for (pattern in PATTERNS) {
                assertEquals(
                    1,
                    rows.filter { it.seed == seed && it.pattern == pattern }
                        .map { it.scheduleFingerprint }.toSet().size,
                    "Pairing modes must share their input schedule",
                )
            }
        }

        // The event reconstruction must account for the actual weight delta under
        // the discrete step-index convention currently used by the STDP updater.
        rows.forEach { row ->
            val residual = row.observedWeightDeltaNanoAmps - row.stepIndex.netDeltaNanoAmps
            assertTrue(
                abs(residual) <= WEIGHT_RECONSTRUCTION_TOLERANCE,
                "Pair reconstruction mismatch for ${row.seed}/${row.pattern}/${row.pairingMode}: $residual",
            )
        }

        val report = writeReport(rows)
        println("SNN_STDP_EFFECTIVE_EVENT_REPORT=${report.toAbsolutePath()}")
        println("SNN_STDP_EFFECTIVE_EVENT_ROWS=${rows.size}")
        println("SNN_STDP_EFFECTIVE_EVENT_SEEDS=${SEEDS.size}")
        println("SNN_STDP_EFFECTIVE_EVENT_PATTERNS=${PATTERNS.size}")
        println("SNN_STDP_EFFECTIVE_EVENT_PAIRING_MODES=${PAIRING_MODES.joinToString()}")
    }

    private fun runCondition(seed: Long, pattern: Pattern, pairingMode: StdpPairingMode): Row {
        val schedule = buildSchedule(seed, pattern)
        val observer = RecordingObserver()
        val parameters = NeuronParameters(
            restingPotentialMv = -70.0,
            resetPotentialMv = -70.0,
            thresholdPotentialMv = -69.0,
            membraneTimeConstantMs = 20.0,
            membraneResistanceMegaOhms = 0.1,
            refractoryPeriodMs = 0.0,
        )
        val network = SpikingNeuralNetwork(
            deltaTimeMs = 1.0,
            stdpConfig = StdpConfig(
                aPlusNanoAmps = A_PLUS_NANO_AMPS,
                aMinusNanoAmps = A_MINUS_NANO_AMPS,
                tauPlusMs = TAU_PLUS_MS,
                tauMinusMs = TAU_MINUS_MS,
                maximumWeightNanoAmps = 10.0,
                pairingMode = pairingMode,
            ),
        ).apply {
            addNeuron(LifNeuron(PRE_NEURON_ID, parameters))
            addNeuron(LifNeuron(POST_NEURON_ID, parameters))
            addSynapse(
                Synapse(
                    id = SYNAPSE_ID,
                    sourceNeuronId = PRE_NEURON_ID,
                    targetNeuronId = POST_NEURON_ID,
                    type = SynapseType.EXCITATORY,
                    weightNanoAmps = INITIAL_WEIGHT_NANO_AMPS,
                    delaySteps = 1,
                    decayTimeConstantMs = 5.0,
                ),
            )
            stdpEventObserver = observer
        }

        var preSpikeCount = 0
        var postSpikeCount = 0
        var unexpectedSpikeCount = 0
        repeat(TOTAL_STEPS) { step ->
            val currents = buildMap {
                if (step in schedule.prePulseSteps) put(PRE_NEURON_ID, PULSE_CURRENT_NANO_AMPS)
                if (step in schedule.postPulseSteps) put(POST_NEURON_ID, PULSE_CURRENT_NANO_AMPS)
            }
            val spikes = network.step(currents).spikesThisStep
            preSpikeCount += spikes.count { it.neuronId == PRE_NEURON_ID }
            postSpikeCount += spikes.count { it.neuronId == POST_NEURON_ID }
            unexpectedSpikeCount += spikes.count {
                it.neuronId != PRE_NEURON_ID && it.neuronId != POST_NEURON_ID
            }
        }

        assertEquals(CYCLE_COUNT, preSpikeCount, "Unexpected presynaptic spike count")
        assertEquals(CYCLE_COUNT, postSpikeCount, "Unexpected postsynaptic spike count")
        assertEquals(0, unexpectedSpikeCount, "The 1×1 circuit must not emit unrelated spikes")

        val preArrivals = observer.events.count {
            it.kind == StdpObservedEventKind.PRESYNAPTIC_ARRIVAL
        }
        val postSpikes = observer.events.count {
            it.kind == StdpObservedEventKind.POSTSYNAPTIC_SPIKE
        }
        assertEquals(CYCLE_COUNT, preArrivals)
        assertEquals(CYCLE_COUNT, postSpikes)

        val physical = reconstructPairs(observer.events, pairingMode, Clock.PHYSICAL_EVENT_TIME)
        val stepIndex = reconstructPairs(observer.events, pairingMode, Clock.LEGACY_STEP_INDEX)
        val observedDelta = network.synapseState(SYNAPSE_ID).weightNanoAmps -
            INITIAL_WEIGHT_NANO_AMPS

        return Row(
            seed = seed,
            pattern = pattern,
            pairingMode = pairingMode,
            scheduleFingerprint = schedule.fingerprint,
            preArrivals = preArrivals,
            postSpikes = postSpikes,
            unexpectedSpikes = unexpectedSpikeCount,
            physical = physical,
            stepIndex = stepIndex,
            observedWeightDeltaNanoAmps = observedDelta,
        )
    }

    private fun reconstructPairs(
        events: List<StdpObservedEvent>,
        pairingMode: StdpPairingMode,
        clock: Clock,
    ): PairSummary = when (pairingMode) {
        StdpPairingMode.ALL_TO_ALL -> reconstructAllToAll(events, clock)
        StdpPairingMode.NEAREST_NEIGHBOR -> reconstructNearestNeighbor(events, clock)
    }

    private fun reconstructAllToAll(
        events: List<StdpObservedEvent>,
        clock: Clock,
    ): PairSummary {
        val preTimes = events.filter { it.kind == StdpObservedEventKind.PRESYNAPTIC_ARRIVAL }
            .map { eventTime(it, clock) }
        val postTimes = events.filter { it.kind == StdpObservedEventKind.POSTSYNAPTIC_SPIKE }
            .map { eventTime(it, clock) }
        var causalPairs = 0
        var antiCausalPairs = 0
        var neutralPairs = 0
        var potentiation = 0.0
        var depression = 0.0

        preTimes.forEach { preTime ->
            postTimes.forEach { postTime ->
                when {
                    preTime < postTime -> {
                        causalPairs++
                        potentiation += A_PLUS_NANO_AMPS *
                            exp(-((postTime - preTime) * DELTA_TIME_MS) / TAU_PLUS_MS)
                    }
                    postTime < preTime -> {
                        antiCausalPairs++
                        depression += A_MINUS_NANO_AMPS *
                            exp(-((preTime - postTime) * DELTA_TIME_MS) / TAU_MINUS_MS)
                    }
                    else -> neutralPairs++
                }
            }
        }
        return PairSummary(causalPairs, antiCausalPairs, neutralPairs, potentiation, depression)
    }

    /**
     * Mirrors the production nearest-neighbor selection order: arrivals are handled
     * before postsynaptic spikes within each simulation step. Only the clock mapping
     * changes between physical timestamps and the legacy step-index convention.
     */
    private fun reconstructNearestNeighbor(
        events: List<StdpObservedEvent>,
        clock: Clock,
    ): PairSummary {
        var lastPre = -1L
        var lastPost = -1L
        var pairedPre = -1L
        var pairedPost = -1L
        var causalPairs = 0
        var antiCausalPairs = 0
        var neutralPairs = 0
        var potentiation = 0.0
        var depression = 0.0

        events.forEach { event ->
            val eventTick = eventTick(event, clock)
            when (event.kind) {
                StdpObservedEventKind.PRESYNAPTIC_ARRIVAL -> {
                    if (lastPost >= 0L && lastPost > lastPre && lastPost != pairedPost) {
                        val elapsedMs = (eventTick - lastPost) * DELTA_TIME_MS
                        depression += A_MINUS_NANO_AMPS * exp(-elapsedMs / TAU_MINUS_MS)
                        antiCausalPairs++
                        pairedPost = lastPost
                        pairedPre = eventTick
                    }
                    lastPre = eventTick
                }
                StdpObservedEventKind.POSTSYNAPTIC_SPIKE -> {
                    if (lastPre == eventTick) {
                        neutralPairs++
                        pairedPre = eventTick
                        pairedPost = eventTick
                    } else if (
                        lastPre >= 0L && lastPre > lastPost && lastPre != pairedPre
                    ) {
                        val elapsedMs = (eventTick - lastPre) * DELTA_TIME_MS
                        potentiation += A_PLUS_NANO_AMPS * exp(-elapsedMs / TAU_PLUS_MS)
                        causalPairs++
                        pairedPre = lastPre
                        pairedPost = eventTick
                    }
                    lastPost = eventTick
                }
            }
        }
        return PairSummary(causalPairs, antiCausalPairs, neutralPairs, potentiation, depression)
    }

    private fun eventTime(event: StdpObservedEvent, clock: Clock): Double =
        eventTick(event, clock) * DELTA_TIME_MS

    private fun eventTick(event: StdpObservedEvent, clock: Clock): Long = when (clock) {
        Clock.PHYSICAL_EVENT_TIME -> event.tick
        Clock.LEGACY_STEP_INDEX -> when (event.kind) {
            StdpObservedEventKind.PRESYNAPTIC_ARRIVAL -> event.tick
            StdpObservedEventKind.POSTSYNAPTIC_SPIKE -> event.tick - 1L
        }
    }

    private fun buildSchedule(seed: Long, pattern: Pattern): Schedule {
        val random = Random(seed + pattern.ordinal * 100_003L)
        val preSteps = linkedSetOf<Int>()
        val postSteps = linkedSetOf<Int>()
        var fingerprint = FNV_OFFSET_BASIS
        repeat(CYCLE_COUNT) { cycle ->
            val cycleStart = cycle * CYCLE_STEPS
            val (prePhase, postPhase) = when (pattern) {
                Pattern.PRE_THEN_POST ->
                    random.nextInt(1, 5) to random.nextInt(10, 14)
                Pattern.POST_THEN_PRE ->
                    random.nextInt(10, 14) to random.nextInt(1, 5)
                Pattern.JITTERED_BALANCED ->
                    random.nextInt(1, 20) to random.nextInt(1, 20)
            }
            val preStep = cycleStart + prePhase
            val postStep = cycleStart + postPhase
            preSteps += preStep
            postSteps += postStep
            fingerprint = (fingerprint xor preStep.toLong()) * FNV_PRIME
            fingerprint = (fingerprint xor postStep.toLong()) * FNV_PRIME
        }
        return Schedule(preSteps, postSteps, fingerprint)
    }

    private fun writeReport(rows: List<Row>): Path {
        val csv = buildString {
            appendLine(
                "seed,pattern,pairing_mode,schedule_fingerprint,pre_arrivals,post_spikes,unexpected_spikes," +
                    "physical_causal_pairs,physical_anti_causal_pairs,physical_neutral_pairs," +
                    "physical_ltp_delta_nA,physical_ltd_delta_nA,physical_predicted_net_delta_nA," +
                    "step_causal_pairs,step_anti_causal_pairs,step_neutral_pairs," +
                    "step_ltp_delta_nA,step_ltd_delta_nA,step_predicted_net_delta_nA," +
                    "observed_weight_delta_nA,physical_residual_nA,step_residual_nA",
            )
            rows.forEach { row ->
                val physicalResidual = row.observedWeightDeltaNanoAmps - row.physical.netDeltaNanoAmps
                val stepResidual = row.observedWeightDeltaNanoAmps - row.stepIndex.netDeltaNanoAmps
                appendLine(
                    listOf(
                        row.seed, row.pattern.name, row.pairingMode.name, row.scheduleFingerprint,
                        row.preArrivals, row.postSpikes, row.unexpectedSpikes,
                        row.physical.causalPairs, row.physical.antiCausalPairs, row.physical.neutralPairs,
                        row.physical.potentiationNanoAmps, row.physical.depressionNanoAmps,
                        row.physical.netDeltaNanoAmps,
                        row.stepIndex.causalPairs, row.stepIndex.antiCausalPairs, row.stepIndex.neutralPairs,
                        row.stepIndex.potentiationNanoAmps, row.stepIndex.depressionNanoAmps,
                        row.stepIndex.netDeltaNanoAmps, row.observedWeightDeltaNanoAmps,
                        physicalResidual, stepResidual,
                    ).joinToString(","),
                )
            }
        }
        val directory = Path.of("build", "reports", "experiments")
        Files.createDirectories(directory)
        return directory.resolve(REPORT_FILE).also { Files.writeString(it, csv) }
    }

    private companion object {
        const val PRE_NEURON_ID = "pre"
        const val POST_NEURON_ID = "post"
        const val SYNAPSE_ID = "probe"
        const val INITIAL_WEIGHT_NANO_AMPS = 2.5
        const val A_PLUS_NANO_AMPS = 0.01
        const val A_MINUS_NANO_AMPS = 0.012
        const val TAU_PLUS_MS = 20.0
        const val TAU_MINUS_MS = 20.0
        const val DELTA_TIME_MS = 1.0
        const val PULSE_CURRENT_NANO_AMPS = 250.0
        const val CYCLE_COUNT = 20
        const val CYCLE_STEPS = 80
        const val TOTAL_STEPS = CYCLE_COUNT * CYCLE_STEPS
        const val WEIGHT_RECONSTRUCTION_TOLERANCE = 1e-9
        const val REPORT_FILE = "stdp-effective-event-audit.csv"
        const val FNV_OFFSET_BASIS = -3750763034362895579L
        const val FNV_PRIME = 1099511628211L
        val SEEDS = listOf(93_201L, 93_202L, 93_203L, 93_204L, 93_205L, 93_206L)
        val PATTERNS = Pattern.entries
        val PAIRING_MODES = StdpPairingMode.entries
    }
}
