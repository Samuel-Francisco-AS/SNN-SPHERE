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
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Round 5: reruns the Sphere-500 neural circuit with nominal 2 Hz spontaneous
 * background and evaluates decoder candidates on the resulting motor spikes.
 *
 * Unlike round 4, this is a fresh neural simulation, not a replay of round 3.
 * No production decoder settings, neural weights, or Runtime behavior are changed.
 */
class Sphere500MotorDecoderBackgroundRobustnessExperimentTest {
    private data class Condition(
        val name: String,
        val target: HabitatPoint?,
        val expectedAction: MotorAction?,
        val ablatedChannel: NetworkNeuronPopulation? = null,
    )

    private data class DecoderCandidate(
        val id: String,
        val smoothingSeconds: Double,
        val minimumEvidenceHz: Double,
        val minimumAdvantageHz: Double,
    )

    private data class Row(
        val candidate: String,
        val seed: Long,
        val condition: String,
        val bin: Int,
        val selectedAction: String,
        val motorLeft: Int,
        val motorRight: Int,
        val motorUp: Int,
        val motorDown: Int,
        val commandMagnitude: Double,
        val expectedScoreHz: Double?,
        val competingScoreHz: Double?,
    ) {
        val motorSpikes: Int
            get() = motorLeft + motorRight + motorUp + motorDown
    }

    @Test
    fun evaluatesDecoderCandidatesAgainstNominalSpontaneousBackground() {
        val rows = buildList {
            SEEDS.forEach { seed ->
                CONDITIONS.forEach { condition ->
                    addAll(runCondition(seed, condition))
                }
            }
        }
        assertEquals(SEEDS.size * CONDITIONS.size * ACTIVE_BINS * CANDIDATES.size, rows.size)
        assertTrue(rows.all {
            it.commandMagnitude.isFinite() &&
                it.expectedScoreHz?.isFinite() != false &&
                it.competingScoreHz?.isFinite() != false
        })

        val directory = Path.of("build", "reports", "experiments")
        Files.createDirectories(directory)
        val raw = directory.resolve(RAW_REPORT_FILE)
        Files.writeString(raw, buildString {
            appendLine(
                "candidate,seed,condition,bin,selected_action,motor_left,motor_right," +
                    "motor_up,motor_down,motor_spikes,command_magnitude," +
                    "expected_score_hz,competing_score_hz",
            )
            rows.forEach { row ->
                appendLine(listOf(
                    row.candidate, row.seed, row.condition, row.bin, row.selectedAction,
                    row.motorLeft, row.motorRight, row.motorUp, row.motorDown,
                    row.motorSpikes, row.commandMagnitude,
                    row.expectedScoreHz ?: "", row.competingScoreHz ?: "",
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
                    "incorrect_rate,neutral_rate,false_activation_rate," +
                    "mean_motor_spikes_bin,mean_command_magnitude",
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
                    row.meanMotorSpikes, row.meanCommandMagnitude,
                ).joinToString(","))
            }
        })

        println("SNN_DECODER_BACKGROUND_RAW=${raw.toAbsolutePath()}")
        println("SNN_DECODER_BACKGROUND_SUMMARY=${summary.toAbsolutePath()}")
        println(
            "SNN_DECODER_BACKGROUND_SEEDS=${SEEDS.size} CONDITIONS=${CONDITIONS.size} " +
                "CANDIDATES=${CANDIDATES.size} WINDOWS=${rows.size}",
        )
        assertEquals(
            CANDIDATES.size * CONDITIONS.size * (SEEDS.size + 1),
            summaries.size,
        )
        assertTrue(Files.size(raw) > 0 && Files.size(summary) > 0)
    }

    private fun runCondition(seed: Long, condition: Condition): List<Row> {
        val topology = NetworkTopologyProfile.SPHERE_SENSORIMOTOR_DIRECTIONAL_V3.copy(
            id = "round5-${NetworkTopologyProfile.SPHERE_SENSORIMOTOR_DIRECTIONAL_V3.id}-${condition.name}",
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
            listOf(StimulusBeacon("round5-beacon", it, BeaconValence.POSITIVE))
        }.orEmpty()
        val populations = MotorNeuronPopulations(
            left = bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_LEFT),
            right = bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_RIGHT),
            up = bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_UP),
            down = bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_DOWN),
        )
        val decoders = CANDIDATES.associateWith { candidate ->
            CompetitiveMotorDecoder(
                populations,
                CompetitiveMotorDecoderConfig(
                    smoothingTimeConstantSeconds = candidate.smoothingSeconds,
                    minimumEvidenceHz = candidate.minimumEvidenceHz,
                    minimumAdvantageHz = candidate.minimumAdvantageHz,
                    velocityInhibitionHzPerUnitSpeed = 0.0,
                    commandGainPerHz = COMMAND_GAIN_PER_HZ,
                ),
            )
        }

        repeat(WARMUP_STEPS) { network.advanceStep() }
        return buildList {
            repeat(ACTIVE_BINS) { bin ->
                val motorSpikeIds = ArrayList<String>()
                repeat(STEPS_PER_BIN) { sample ->
                    val targets = encoder.encode(AGENT, beacon)
                    if (targets.isNotEmpty()) {
                        network.scheduleStimulus(
                            ExternalStimulus(
                                id = "round5-$seed-${condition.name}-$bin-$sample",
                                targetNeuronIds = targets,
                                currentNanoAmps = STIMULUS_CURRENT_NANO_AMPS,
                                startTick = network.tick,
                                durationSteps = 1,
                            ),
                        )
                    }
                    motorSpikeIds += network.advanceStep().map { it.neuronId }
                }

                decoders.forEach { (candidate, decoder) ->
                    val output = decoder.update(
                        spikingNeuronIds = motorSpikeIds,
                        elapsedSimulationSeconds = BIN_SECONDS,
                        bodyVelocityX = 0.0,
                        bodyVelocityY = 0.0,
                    )
                    val expected = condition.expectedAction
                    add(Row(
                        candidate = candidate.id,
                        seed = seed,
                        condition = condition.name,
                        bin = bin + 1,
                        selectedAction = output.selectedAction?.name ?: "NEUTRAL",
                        motorLeft = output.populationActivity.leftSpikeCount,
                        motorRight = output.populationActivity.rightSpikeCount,
                        motorUp = output.populationActivity.upSpikeCount,
                        motorDown = output.populationActivity.downSpikeCount,
                        commandMagnitude = hypot(
                            output.command.horizontal,
                            output.command.vertical,
                        ),
                        expectedScoreHz = expected?.let(output.actionScoresHz::getValue),
                        competingScoreHz = expected?.let { action ->
                            output.actionScoresHz.filterKeys { it != action }.values.maxOrNull()
                        },
                    ))
                }
            }
        }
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
        val meanMotorSpikes: Double,
        val meanCommandMagnitude: Double,
    )

    private fun summarize(
        candidate: String,
        conditionName: String,
        seed: String,
        rows: List<Row>,
    ): SummaryRow {
        val condition = CONDITIONS.first { it.name == conditionName }
        val expected = condition.expectedAction
        val neutral = rows.count { it.selectedAction == "NEUTRAL" }
        val correct = expected?.let { action ->
            rows.count { it.selectedAction == action.name }
        }
        val incorrect = expected?.let { action ->
            rows.count { it.selectedAction != "NEUTRAL" && it.selectedAction != action.name }
        }
        val falseActivation = if (expected == null) {
            rows.count { it.selectedAction != "NEUTRAL" }.toDouble() / rows.size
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
            meanMotorSpikes = rows.map { it.motorSpikes }.average(),
            meanCommandMagnitude = rows.map { it.commandMagnitude }.average(),
        )
    }

    private companion object {
        const val BACKGROUND_RATE_HZ = 2.0
        const val STIMULUS_CURRENT_NANO_AMPS = 32.0
        const val WARMUP_STEPS = 250
        const val STEPS_PER_BIN = 100
        const val BIN_SECONDS = STEPS_PER_BIN * 0.001
        const val ACTIVE_BINS = 10
        const val COMMAND_GAIN_PER_HZ = 0.025
        const val RAW_REPORT_FILE = "sphere500-motor-decoder-background-robustness-raw.csv"
        const val SUMMARY_REPORT_FILE = "sphere500-motor-decoder-background-robustness-summary.csv"
        val SEEDS = (98_401L..98_408L).toList()
        val AGENT = MotorState(0.5, 0.5)
        val CANDIDATES = listOf(
            DecoderCandidate("runtime_reference", 0.05, 0.5, 1.0),
            DecoderCandidate("candidate_zero_evidence_quarter_margin", 0.02, 0.0, 0.25),
            DecoderCandidate("candidate_quarter_evidence_zero_margin", 0.02, 0.25, 0.0),
            DecoderCandidate("candidate_quarter_evidence_quarter_margin", 0.02, 0.25, 0.25),
            DecoderCandidate("adversarial_zero_zero", 0.02, 0.0, 0.0),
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
