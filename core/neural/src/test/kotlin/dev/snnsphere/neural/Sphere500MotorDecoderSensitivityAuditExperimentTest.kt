package dev.snnsphere.neural

import dev.snnsphere.domain.CompetitiveMotorDecoder
import dev.snnsphere.domain.CompetitiveMotorDecoderConfig
import dev.snnsphere.domain.MotorAction
import dev.snnsphere.domain.MotorNeuronPopulations
import java.nio.file.Files
import java.nio.file.Path
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Round 4: replays the motor-population counts from round 3 through a controlled
 * decoder parameter sweep. No neural simulation or production parameter changes
 * occur in this experiment.
 *
 * The current decoder consumes population spike counts only, so repeated synthetic
 * IDs preserve its exact input statistic while avoiding a dependency on raw neuron
 * identity, which round 3 did not export.
 */
class Sphere500MotorDecoderSensitivityAuditExperimentTest {
    private data class SourceRow(
        val seed: Long,
        val condition: String,
        val bin: Int,
        val motorLeft: Int,
        val motorRight: Int,
        val motorUp: Int,
        val motorDown: Int,
    )

    private data class Sweep(
        val id: String,
        val smoothingSeconds: Double,
        val minimumEvidenceHz: Double,
        val minimumAdvantageHz: Double,
    )

    private data class ReplayRow(
        val sweep: String,
        val seed: Long,
        val condition: String,
        val bin: Int,
        val selectedAction: String,
        val motorSpikes: Int,
        val commandMagnitude: Double,
        val expectedScoreHz: Double?,
        val competingScoreHz: Double?,
    )

    @Test
    fun replaysRoundThreeMotorCountsAcrossDecoderSensitivityGrid() {
        val source = Path.of("build", "reports", "experiments", SOURCE_FILE)
        assertTrue(Files.exists(source), "Run round 3 first; missing source report: $source")
        val sourceRows = readSourceRows(source)
        assertEquals(SEEDS.size * SOURCE_CONDITIONS.size * BINS, sourceRows.size)
        assertEquals(SEEDS.toSet(), sourceRows.map { it.seed }.toSet())
        assertEquals(SOURCE_CONDITIONS, sourceRows.map { it.condition }.toSet())

        val populationsBySeed = SEEDS.associateWith(::motorPopulationsForSeed)
        val replayRows = sourceRows
            .groupBy { it.seed to it.condition }
            .flatMap { (key, rows) ->
                replayCondition(
                    seed = key.first,
                    condition = key.second,
                    rows = rows.sortedBy { it.bin },
                    populations = populationsBySeed.getValue(key.first),
                )
            }

        assertEquals(sourceRows.size * SWEEPS.size, replayRows.size)
        assertTrue(replayRows.all {
            it.commandMagnitude.isFinite() &&
                it.expectedScoreHz?.isFinite() != false &&
                it.competingScoreHz?.isFinite() != false
        })

        val directory = source.parent
        val rawReport = directory.resolve(RAW_REPORT_FILE)
        Files.writeString(rawReport, buildString {
            appendLine(
                "sweep,seed,condition,bin,selected_action,motor_spikes," +
                    "command_magnitude,expected_score_hz,competing_score_hz",
            )
            replayRows.forEach { row ->
                appendLine(listOf(
                    row.sweep, row.seed, row.condition, row.bin,
                    row.selectedAction, row.motorSpikes, row.commandMagnitude,
                    row.expectedScoreHz ?: "", row.competingScoreHz ?: "",
                ).joinToString(","))
            }
        })

        val summary = replayRows
            .groupBy { it.sweep to it.condition }
            .map { (key, rows) ->
                val expected = expectedAction(key.second)
                val correct = expected?.let { action -> rows.count { it.selectedAction == action.name } }
                val incorrect = expected?.let { action ->
                    rows.count { it.selectedAction != "NEUTRAL" && it.selectedAction != action.name }
                }
                val nonNeutral = rows.count { it.selectedAction != "NEUTRAL" }
                val meanExpected = rows.mapNotNull { it.expectedScoreHz }.averageOrNull()
                val meanCompeting = rows.mapNotNull { it.competingScoreHz }.averageOrNull()
                SummaryRow(
                    sweep = key.first,
                    condition = key.second,
                    windows = rows.size,
                    expectedAction = expected?.name ?: "",
                    expectedRate = correct?.toDouble()?.div(rows.size),
                    incorrectRate = incorrect?.toDouble()?.div(rows.size),
                    neutralRate = rows.count { it.selectedAction == "NEUTRAL" }.toDouble() / rows.size,
                    falseActivationRate = if (expected == null) nonNeutral.toDouble() / rows.size else null,
                    meanMotorSpikes = rows.map { it.motorSpikes }.average(),
                    meanCommandMagnitude = rows.map { it.commandMagnitude }.average(),
                    meanExpectedScoreHz = meanExpected,
                    meanCompetingScoreHz = meanCompeting,
                )
            }
            .sortedWith(compareBy<SummaryRow> { it.sweep }.thenBy { it.condition })

        val summaryReport = directory.resolve(SUMMARY_REPORT_FILE)
        Files.writeString(summaryReport, buildString {
            appendLine(
                "sweep,condition,windows,expected_action,expected_action_rate," +
                    "incorrect_action_rate,neutral_rate,false_activation_rate," +
                    "motor_spikes_bin,command_magnitude,expected_score_hz,competing_score_hz",
            )
            summary.forEach { row ->
                appendLine(listOf(
                    row.sweep, row.condition, row.windows, row.expectedAction,
                    row.expectedRate ?: "", row.incorrectRate ?: "", row.neutralRate,
                    row.falseActivationRate ?: "", row.meanMotorSpikes,
                    row.meanCommandMagnitude, row.meanExpectedScoreHz ?: "",
                    row.meanCompetingScoreHz ?: "",
                ).joinToString(","))
            }
        })

        println("SNN_DECODER_SWEEP_RAW=${rawReport.toAbsolutePath()}")
        println("SNN_DECODER_SWEEP_SUMMARY=${summaryReport.toAbsolutePath()}")
        println("SNN_DECODER_SWEEP_CONFIGS=${SWEEPS.size} WINDOWS=${sourceRows.size}")
        assertEquals(SWEEPS.size * SOURCE_CONDITIONS.size, summary.size)
        assertTrue(Files.size(rawReport) > 0 && Files.size(summaryReport) > 0)
    }

    private data class SummaryRow(
        val sweep: String,
        val condition: String,
        val windows: Int,
        val expectedAction: String,
        val expectedRate: Double?,
        val incorrectRate: Double?,
        val neutralRate: Double,
        val falseActivationRate: Double?,
        val meanMotorSpikes: Double,
        val meanCommandMagnitude: Double,
        val meanExpectedScoreHz: Double?,
        val meanCompetingScoreHz: Double?,
    )

    private fun readSourceRows(path: Path): List<SourceRow> {
        val lines = Files.readAllLines(path)
        require(lines.isNotEmpty()) { "Round 3 report is empty: $path" }
        val columns = lines.first().split(',').withIndex().associate { it.value to it.index }
        fun field(values: List<String>, name: String) = values[columns.getValue(name)]
        return lines.drop(1).filter { it.isNotBlank() }.map { line ->
            val values = line.split(',')
            SourceRow(
                seed = field(values, "seed").toLong(),
                condition = field(values, "condition"),
                bin = field(values, "bin").toInt(),
                motorLeft = field(values, "motor_left").toInt(),
                motorRight = field(values, "motor_right").toInt(),
                motorUp = field(values, "motor_up").toInt(),
                motorDown = field(values, "motor_down").toInt(),
            )
        }
    }

    private fun motorPopulationsForSeed(seed: Long): MotorNeuronPopulations {
        val bundle = Network200Factory.create(
            seed = seed,
            profile = NetworkDynamicsProfile.COMBINED_DAMPING,
            neuronCount = NetworkPopulationLayout.SPHERE_500_NEURON_COUNT,
            spontaneousEventRateHz = 0.0,
            populationLayout = NetworkPopulationLayout.sphere500Directional(),
            topologyProfile = NetworkTopologyProfile.SPHERE_SENSORIMOTOR_DIRECTIONAL_V3,
        )
        return MotorNeuronPopulations(
            left = bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_LEFT),
            right = bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_RIGHT),
            up = bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_UP),
            down = bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_DOWN),
        )
    }

    private fun replayCondition(
        seed: Long,
        condition: String,
        rows: List<SourceRow>,
        populations: MotorNeuronPopulations,
    ): List<ReplayRow> {
        require(rows.size == BINS) { "Expected $BINS bins for $seed/$condition, got ${rows.size}" }
        val decoders = SWEEPS.associateWith { sweep ->
            CompetitiveMotorDecoder(
                motorNeurons = populations,
                config = CompetitiveMotorDecoderConfig(
                    smoothingTimeConstantSeconds = sweep.smoothingSeconds,
                    minimumEvidenceHz = sweep.minimumEvidenceHz,
                    minimumAdvantageHz = sweep.minimumAdvantageHz,
                    velocityInhibitionHzPerUnitSpeed = 0.0,
                    commandGainPerHz = COMMAND_GAIN_PER_HZ,
                ),
            )
        }
        val expected = expectedAction(condition)
        return buildList {
            rows.forEach { row ->
                val spikes = buildList {
                    repeat(row.motorLeft) { add(populations.left[it % populations.left.size]) }
                    repeat(row.motorRight) { add(populations.right[it % populations.right.size]) }
                    repeat(row.motorUp) { add(populations.up[it % populations.up.size]) }
                    repeat(row.motorDown) { add(populations.down[it % populations.down.size]) }
                }
                decoders.forEach { (sweep, decoder) ->
                    val output = decoder.update(
                        spikingNeuronIds = spikes,
                        elapsedSimulationSeconds = BIN_SECONDS,
                        bodyVelocityX = 0.0,
                        bodyVelocityY = 0.0,
                    )
                    val expectedScore = expected?.let(output.actionScoresHz::getValue)
                    val competingScore = expected?.let { action ->
                        output.actionScoresHz.filterKeys { it != action }.values.maxOrNull()
                    }
                    add(ReplayRow(
                        sweep = sweep.id,
                        seed = seed,
                        condition = condition,
                        bin = row.bin,
                        selectedAction = output.selectedAction?.name ?: "NEUTRAL",
                        motorSpikes = row.motorLeft + row.motorRight + row.motorUp + row.motorDown,
                        commandMagnitude = hypot(output.command.horizontal, output.command.vertical),
                        expectedScoreHz = expectedScore,
                        competingScoreHz = competingScore,
                    ))
                }
            }
        }
    }

    private fun expectedAction(condition: String): MotorAction? = when {
        condition.startsWith("RIGHT_") -> MotorAction.RIGHT
        condition.startsWith("LEFT_") -> MotorAction.LEFT
        condition.startsWith("UP_") -> MotorAction.UP
        condition.startsWith("DOWN_") -> MotorAction.DOWN
        condition == "CONTROL" -> null
        else -> error("Unknown round 3 condition: $condition")
    }

    private fun List<Double>.averageOrNull(): Double? = if (isEmpty()) null else average()

    private companion object {
        const val SOURCE_FILE = "sphere500-associative-motor-action-audit.csv"
        const val RAW_REPORT_FILE = "sphere500-motor-decoder-sensitivity-raw.csv"
        const val SUMMARY_REPORT_FILE = "sphere500-motor-decoder-sensitivity-summary.csv"
        const val BINS = 10
        const val BIN_SECONDS = 0.1
        const val COMMAND_GAIN_PER_HZ = 0.025
        val SEEDS = (98_301L..98_308L).toSet()
        val SOURCE_CONDITIONS = setOf(
            "CONTROL",
            "RIGHT_INTACT", "RIGHT_ABLATED",
            "LEFT_INTACT", "LEFT_ABLATED",
            "UP_INTACT", "UP_ABLATED",
            "DOWN_INTACT", "DOWN_ABLATED",
        )
        val SWEEPS = buildList {
            listOf(0.02, 0.05, 0.10).forEach { smoothing ->
                listOf(0.0, 0.25, 0.5, 1.0).forEach { evidence ->
                    listOf(0.0, 0.25, 0.5, 1.0).forEach { advantage ->
                        add(Sweep(
                            id = "smooth_${smoothing}_evidence_${evidence}_advantage_${advantage}",
                            smoothingSeconds = smoothing,
                            minimumEvidenceHz = evidence,
                            minimumAdvantageHz = advantage,
                        ))
                    }
                }
            }
        }
    }
}
