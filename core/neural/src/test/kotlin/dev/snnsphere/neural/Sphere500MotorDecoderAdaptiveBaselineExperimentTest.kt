package dev.snnsphere.neural

import dev.snnsphere.domain.BeaconSensorEncoder
import dev.snnsphere.domain.BeaconValence
import dev.snnsphere.domain.CompetitiveMotorDecoder
import dev.snnsphere.domain.CompetitiveMotorDecoderConfig
import dev.snnsphere.domain.HabitatPoint
import dev.snnsphere.domain.MotorAction
import dev.snnsphere.domain.MotorNeuronPopulations
import dev.snnsphere.domain.MotorState
import dev.snnsphere.domain.StimulusBeacon
import java.nio.file.Files
import java.nio.file.Path
import kotlin.math.exp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Round 7: tests whether a per-run, pre-stimulus motor baseline improves
 * directional readout under nominal spontaneous activity.
 *
 * Each condition uses one fresh network. Its own first ten 100 ms bins estimate
 * the four motor-population baselines; the following ten bins are evaluated.
 * Baseline-normalized scores are compared with the unchanged production
 * CompetitiveMotorDecoder. This is an experimental readout only.
 */
class Sphere500MotorDecoderAdaptiveBaselineExperimentTest {
    private data class Condition(
        val name: String,
        val target: HabitatPoint?,
        val expectedAction: MotorAction?,
        val ablatedChannel: NetworkNeuronPopulation? = null,
    )

    private data class Counts(
        val left: Int,
        val right: Int,
        val up: Int,
        val down: Int,
    ) {
        fun ratesHz(populationSize: Int): DoubleArray = doubleArrayOf(
            left, right, up, down,
        ).map { it.toDouble() / (populationSize * BIN_SECONDS) }.toDoubleArray()
    }

    private data class Candidate(
        val id: String,
        val minimumEvidenceHz: Double,
        val minimumAdvantageHz: Double,
        val smoothingSeconds: Double,
        val baselineNormalized: Boolean,
    )

    private data class Row(
        val candidate: String,
        val seed: Long,
        val condition: String,
        val bin: Int,
        val selectedAction: String,
        val expectedAction: String,
        val baselineLeftHz: Double,
        val baselineRightHz: Double,
        val baselineUpHz: Double,
        val baselineDownHz: Double,
        val activeLeft: Int,
        val activeRight: Int,
        val activeUp: Int,
        val activeDown: Int,
        val winnerScoreHz: Double,
        val runnerUpScoreHz: Double,
        val advantageHz: Double,
    )

    @Test
    fun evaluatesWithinRunBaselineNormalizationAgainstMatchedControlsAndAblations() {
        val rows = buildList {
            SEEDS.forEach { seed ->
                CONDITIONS.forEach { condition ->
                    addAll(runCondition(seed, condition))
                }
            }
        }
        assertEquals(
            SEEDS.size * CONDITIONS.size * ACTIVE_BINS * CANDIDATES.size,
            rows.size,
        )
        assertTrue(rows.all {
            it.baselineLeftHz.isFinite() &&
                it.baselineRightHz.isFinite() &&
                it.baselineUpHz.isFinite() &&
                it.baselineDownHz.isFinite() &&
                it.winnerScoreHz.isFinite() &&
                it.runnerUpScoreHz.isFinite() &&
                it.advantageHz.isFinite()
        })

        val directory = Path.of("build", "reports", "experiments")
        Files.createDirectories(directory)
        val raw = directory.resolve(RAW_REPORT_FILE)
        Files.writeString(raw, buildString {
            appendLine(
                "candidate,seed,condition,bin,selected_action,expected_action," +
                    "baseline_left_hz,baseline_right_hz,baseline_up_hz,baseline_down_hz," +
                    "active_left_spikes,active_right_spikes,active_up_spikes,active_down_spikes," +
                    "winner_score_hz,runner_up_score_hz,advantage_hz",
            )
            rows.forEach { row ->
                appendLine(listOf(
                    row.candidate, row.seed, row.condition, row.bin,
                    row.selectedAction, row.expectedAction,
                    row.baselineLeftHz, row.baselineRightHz,
                    row.baselineUpHz, row.baselineDownHz,
                    row.activeLeft, row.activeRight, row.activeUp, row.activeDown,
                    row.winnerScoreHz, row.runnerUpScoreHz, row.advantageHz,
                ).joinToString(","))
            }
        })

        val summaries = rows
            .groupBy { Triple(it.candidate, it.condition, it.seed) }
            .map { (key, group) -> summarize(key.first, key.second, key.third.toString(), group) } +
            rows.groupBy { it.candidate to it.condition }
                .map { (key, group) -> summarize(key.first, key.second, "ALL", group) }

        val summary = directory.resolve(SUMMARY_REPORT_FILE)
        Files.writeString(summary, buildString {
            appendLine(
                "candidate,condition,seed,windows,expected_action,correct_rate," +
                    "incorrect_rate,neutral_rate,false_activation_rate",
            )
            summaries.sortedWith(
                compareBy<SummaryRow> { it.candidate }
                    .thenBy { it.condition }
                    .thenBy { if (it.seed == "ALL") "ZZZ" else it.seed },
            ).forEach { row ->
                appendLine(listOf(
                    row.candidate, row.condition, row.seed, row.windows,
                    row.expectedAction, row.correctRate ?: "", row.incorrectRate ?: "",
                    row.neutralRate, row.falseActivationRate ?: "",
                ).joinToString(","))
            }
        })

        println("SNN_ADAPTIVE_BASELINE_RAW=${raw.toAbsolutePath()}")
        println("SNN_ADAPTIVE_BASELINE_SUMMARY=${summary.toAbsolutePath()}")
        println(
            "SNN_ADAPTIVE_BASELINE_SEEDS=${SEEDS.size} CONDITIONS=${CONDITIONS.size} " +
                "CANDIDATES=${CANDIDATES.size} OBSERVATIONS=${rows.size}",
        )
        assertEquals(CANDIDATES.size * CONDITIONS.size * (SEEDS.size + 1), summaries.size)
        assertTrue(Files.size(raw) > 0 && Files.size(summary) > 0)
    }

    private fun runCondition(seed: Long, condition: Condition): List<Row> {
        val topology = NetworkTopologyProfile.SPHERE_SENSORIMOTOR_DIRECTIONAL_V3.copy(
            id = "round7-${NetworkTopologyProfile.SPHERE_SENSORIMOTOR_DIRECTIONAL_V3.id}-${condition.name}",
            disabledAssociativeMotorChannels = setOfNotNull(condition.ablatedChannel),
        )
        val bundle = Network200Factory.create(
            seed = seed,
            profile = NetworkDynamicsProfile.COMBINED_DAMPING,
            neuronCount = NetworkPopulationLayout.SPHERE_500_NEURON_COUNT,
            spontaneousEventRateHz = BACKGROUND_RATE_HZ,
            populationLayout = NetworkPopulationLayout.sphere500Directional(),
            topologyProfile = topology,
        )
        val network = bundle.network
        val sensoryIds = bundle.neuronIdsFor(NetworkNeuronPopulation.SENSORY)
        val beaconStart = NetworkPopulationLayout.SENSORY_NEURONS_PER_CHANNEL * 8
        val encoder = BeaconSensorEncoder(
            sensoryIds.subList(beaconStart, NetworkPopulationLayout.SENSORY_NEURON_COUNT),
        )
        val beacon = condition.target?.let {
            listOf(StimulusBeacon("round7-beacon", it, BeaconValence.POSITIVE))
        }.orEmpty()
        val motorPopulations = MotorNeuronPopulations(
            left = bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_LEFT),
            right = bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_RIGHT),
            up = bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_UP),
            down = bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_DOWN),
        )
        val baselineDecoder = CompetitiveMotorDecoder(
            motorPopulations,
            CompetitiveMotorDecoderConfig(
                smoothingTimeConstantSeconds = RAW_SMOOTHING_SECONDS,
                minimumEvidenceHz = RAW_MINIMUM_EVIDENCE_HZ,
                minimumAdvantageHz = RAW_MINIMUM_ADVANTAGE_HZ,
                velocityInhibitionHzPerUnitSpeed = 0.0,
                commandGainPerHz = COMMAND_GAIN_PER_HZ,
            ),
        )

        repeat(WARMUP_STEPS) { network.advanceStep() }
        val baselineBins = collectBins(network, encoder, emptyList())
        val baselineRates = doubleArrayOf(
            baselineBins.map { it.left }.average(),
            baselineBins.map { it.right }.average(),
            baselineBins.map { it.up }.average(),
            baselineBins.map { it.down }.average(),
        ).map { it / (MOTOR_NEURONS_PER_POPULATION * BIN_SECONDS) }.toDoubleArray()

        val normalizedScores = CANDIDATES.filter { it.baselineNormalized }.associateWith {
            DoubleArray(4)
        }
        val rawDecoders = CANDIDATES.filterNot { it.baselineNormalized }.associateWith {
            CompetitiveMotorDecoder(
                motorPopulations,
                CompetitiveMotorDecoderConfig(
                    smoothingTimeConstantSeconds = it.smoothingSeconds,
                    minimumEvidenceHz = it.minimumEvidenceHz,
                    minimumAdvantageHz = it.minimumAdvantageHz,
                    velocityInhibitionHzPerUnitSpeed = 0.0,
                    commandGainPerHz = COMMAND_GAIN_PER_HZ,
                ),
            )
        }

        val activeBins = collectBins(network, encoder, beacon)
        return buildList {
            activeBins.forEachIndexed { index, counts ->
                val spikes = expandSpikes(counts, motorPopulations)
                val outputs = mutableMapOf<String, Triple<String, Double, Double>>()

                rawDecoders.forEach { (candidate, decoder) ->
                    val output = decoder.update(
                        spikingNeuronIds = spikes,
                        elapsedSimulationSeconds = BIN_SECONDS,
                        bodyVelocityX = 0.0,
                        bodyVelocityY = 0.0,
                    )
                    val ranked = output.actionScoresHz.values.sortedDescending()
                    outputs[candidate.id] = Triple(
                        output.selectedAction?.name ?: "NEUTRAL",
                        ranked[0],
                        ranked[1],
                    )
                }

                normalizedScores.forEach { (candidate, smoothed) ->
                    val observedRates = counts.ratesHz(MOTOR_NEURONS_PER_POPULATION)
                    val alpha = 1.0 - exp(-BIN_SECONDS / candidate.smoothingSeconds)
                    for (channel in 0 until 4) {
                        val delta = observedRates[channel] - baselineRates[channel]
                        smoothed[channel] += alpha * (delta - smoothed[channel])
                    }
                    val meanDelta = smoothed.average()
                    val scores = smoothed.map { it - meanDelta }
                    val ranked = scores.withIndex().sortedByDescending { it.value }
                    val winner = ranked[0]
                    val runnerUp = ranked[1]
                    val advantage = winner.value - runnerUp.value
                    val selected = if (
                        winner.value >= candidate.minimumEvidenceHz &&
                        advantage >= candidate.minimumAdvantageHz
                    ) ACTIONS[winner.index].name else "NEUTRAL"
                    outputs[candidate.id] = Triple(selected, winner.value, runnerUp.value)
                }

                CANDIDATES.forEach { candidate ->
                    val output = outputs.getValue(candidate.id)
                    add(Row(
                        candidate = candidate.id,
                        seed = seed,
                        condition = condition.name,
                        bin = index + 1,
                        selectedAction = output.first,
                        expectedAction = condition.expectedAction?.name ?: "",
                        baselineLeftHz = baselineRates[0],
                        baselineRightHz = baselineRates[1],
                        baselineUpHz = baselineRates[2],
                        baselineDownHz = baselineRates[3],
                        activeLeft = counts.left,
                        activeRight = counts.right,
                        activeUp = counts.up,
                        activeDown = counts.down,
                        winnerScoreHz = output.second,
                        runnerUpScoreHz = output.third,
                        advantageHz = output.second - output.third,
                    ))
                }
            }
        }
    }

    private fun collectBins(
        network: SpikingNeuralNetwork,
        encoder: BeaconSensorEncoder,
        beacons: List<StimulusBeacon>,
    ): List<Counts> = buildList {
        repeat(ACTIVE_BINS) { bin ->
            var left = 0
            var right = 0
            var up = 0
            var down = 0
            repeat(STEPS_PER_BIN) { sample ->
                val targets = encoder.encode(AGENT, beacons)
                if (targets.isNotEmpty()) {
                    network.scheduleStimulus(
                        ExternalStimulus(
                            id = "round7-${network.tick}-$bin-$sample",
                            targetNeuronIds = targets,
                            currentNanoAmps = STIMULUS_CURRENT_NANO_AMPS,
                            startTick = network.tick,
                            durationSteps = 1,
                        ),
                    )
                }
                network.advanceStep().forEach { spike ->
                    when (spike.neuronId) {
                        in emptySet<String>() -> Unit
                    }
                    // Motor population IDs are mapped by their stable prefixes below.
                    when {
                        spike.neuronId.startsWith("motor-left-") -> left++
                        spike.neuronId.startsWith("motor-right-") -> right++
                        spike.neuronId.startsWith("motor-up-") -> up++
                        spike.neuronId.startsWith("motor-down-") -> down++
                    }
                }
            }
            add(Counts(left, right, up, down))
        }
    }

    private fun expandSpikes(counts: Counts, populations: MotorNeuronPopulations): List<String> =
        buildList {
            repeat(counts.left) { add(populations.left[it % populations.left.size]) }
            repeat(counts.right) { add(populations.right[it % populations.right.size]) }
            repeat(counts.up) { add(populations.up[it % populations.up.size]) }
            repeat(counts.down) { add(populations.down[it % populations.down.size]) }
        }

    private data class SummaryRow(
        val candidate: String,
        val condition: String,
        val seed: String,
        val windows: Int,
        val expectedAction: String,
        val correctRate: Double?,
        val incorrectRate: Double?,
        val neutralRate: Double,
        val falseActivationRate: Double?,
    )

    private fun summarize(
        candidate: String,
        conditionName: String,
        seed: String,
        rows: List<Row>,
    ): SummaryRow {
        val expected = CONDITIONS.first { it.name == conditionName }.expectedAction
        val neutral = rows.count { it.selectedAction == "NEUTRAL" }
        val correct = expected?.let { action -> rows.count { it.selectedAction == action.name } }
        val incorrect = expected?.let { action ->
            rows.count { it.selectedAction != "NEUTRAL" && it.selectedAction != action.name }
        }
        val negativeControl = conditionName == "CONTROL" || conditionName.endsWith("_ABLATED")
        val falseActivation = if (negativeControl) {
            (rows.size - neutral).toDouble() / rows.size
        } else null
        return SummaryRow(
            candidate = candidate,
            condition = conditionName,
            seed = seed,
            windows = rows.size,
            expectedAction = expected?.name ?: "",
            correctRate = correct?.toDouble()?.div(rows.size),
            incorrectRate = incorrect?.toDouble()?.div(rows.size),
            neutralRate = neutral.toDouble() / rows.size,
            falseActivationRate = falseActivation,
        )
    }

    private companion object {
        const val BACKGROUND_RATE_HZ = 2.0
        const val STIMULUS_CURRENT_NANO_AMPS = 32.0
        const val WARMUP_STEPS = 250
        const val STEPS_PER_BIN = 100
        const val BIN_SECONDS = 0.1
        const val ACTIVE_BINS = 10
        const val MOTOR_NEURONS_PER_POPULATION = 28
        const val COMMAND_GAIN_PER_HZ = 0.025
        const val RAW_SMOOTHING_SECONDS = 0.05
        const val RAW_MINIMUM_EVIDENCE_HZ = 0.5
        const val RAW_MINIMUM_ADVANTAGE_HZ = 1.0
        const val RAW_REPORT_FILE = "sphere500-motor-decoder-adaptive-baseline-raw.csv"
        const val SUMMARY_REPORT_FILE = "sphere500-motor-decoder-adaptive-baseline-summary.csv"
        val SEEDS = (98_501L..98_508L).toList()
        val AGENT = MotorState(0.5, 0.5)
        val ACTIONS = listOf(MotorAction.LEFT, MotorAction.RIGHT, MotorAction.UP, MotorAction.DOWN)
        val CANDIDATES = listOf(
            Candidate("raw_runtime_reference", 0.5, 1.0, 0.05, false),
            Candidate("baseline_normalized_e0p25_m2", 0.25, 2.0, 0.05, true),
            Candidate("baseline_normalized_e0p25_m4", 0.25, 4.0, 0.05, true),
        )
        val CONDITIONS = listOf(
            Condition("CONTROL", null, null),
            Condition("RIGHT_INTACT", HabitatPoint(0.75, 0.5), MotorAction.RIGHT),
            Condition("RIGHT_ABLATED", HabitatPoint(0.75, 0.5), MotorAction.RIGHT,
                NetworkNeuronPopulation.ASSOCIATIVE_RIGHT),
            Condition("LEFT_INTACT", HabitatPoint(0.25, 0.5), MotorAction.LEFT),
            Condition("LEFT_ABLATED", HabitatPoint(0.25, 0.5), MotorAction.LEFT,
                NetworkNeuronPopulation.ASSOCIATIVE_LEFT),
            Condition("UP_INTACT", HabitatPoint(0.5, 0.25), MotorAction.UP),
            Condition("UP_ABLATED", HabitatPoint(0.5, 0.25), MotorAction.UP,
                NetworkNeuronPopulation.ASSOCIATIVE_UP),
            Condition("DOWN_INTACT", HabitatPoint(0.5, 0.75), MotorAction.DOWN),
            Condition("DOWN_ABLATED", HabitatPoint(0.5, 0.75), MotorAction.DOWN,
                NetworkNeuronPopulation.ASSOCIATIVE_DOWN),
        )
    }
}
