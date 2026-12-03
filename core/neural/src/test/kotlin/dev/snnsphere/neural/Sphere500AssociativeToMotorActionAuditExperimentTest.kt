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
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Round 3: measures the complete sensory -> associative -> motor-spike -> decoder
 * chain and selectively removes the matched associative-to-motor projection.
 *
 * This is a circuit/readout audit, not a learning or closed-loop locomotion test.
 */
class Sphere500AssociativeToMotorActionAuditExperimentTest {
    private data class Condition(
        val name: String,
        val target: HabitatPoint?,
        val expectedAction: MotorAction?,
        val ablatedChannel: NetworkNeuronPopulation? = null,
    )

    private data class Row(
        val seed: Long,
        val condition: String,
        val bin: Int,
        val sensorySpikes: Int,
        val associativeSpikes: Int,
        val motorLeft: Int,
        val motorRight: Int,
        val motorUp: Int,
        val motorDown: Int,
        val selectedAction: String,
        val commandX: Double,
        val commandY: Double,
        val expectedScoreHz: Double?,
        val competingScoreHz: Double?,
    )

    @Test
    fun measuresDecoderActionAndMatchedProjectionAblationAcrossSeedsAndDirections() {
        val rows = buildList {
            SEEDS.forEach { seed ->
                CONDITIONS.forEach { condition -> addAll(runCondition(seed, condition)) }
            }
        }
        assertEquals(SEEDS.size * CONDITIONS.size * ACTIVE_BINS, rows.size)
        assertTrue(rows.all {
            it.commandX.isFinite() && it.commandY.isFinite() &&
                it.expectedScoreHz?.isFinite() != false &&
                it.competingScoreHz?.isFinite() != false
        })

        val directory = Path.of("build", "reports", "experiments")
        Files.createDirectories(directory)
        val report = directory.resolve(REPORT_FILE)
        Files.writeString(report, buildString {
            appendLine(
                "seed,condition,bin,sensory_spikes,associative_spikes," +
                    "motor_left,motor_right,motor_up,motor_down,selected_action," +
                    "command_x,command_y,expected_score_hz,competing_score_hz",
            )
            rows.forEach { row ->
                appendLine(listOf(
                    row.seed, row.condition, row.bin, row.sensorySpikes,
                    row.associativeSpikes, row.motorLeft, row.motorRight,
                    row.motorUp, row.motorDown, row.selectedAction,
                    row.commandX, row.commandY,
                    row.expectedScoreHz ?: "", row.competingScoreHz ?: "",
                ).joinToString(","))
            }
        })

        CONDITIONS.forEach { condition ->
            val selected = rows.filter { it.condition == condition.name }
            val expectedWins = selected.count { it.selectedAction == condition.expectedAction?.name }
            val nonNeutral = selected.count { it.selectedAction != "NEUTRAL" }
            println(
                "SNN_ASSOC_MOTOR_ACTION condition=${condition.name} " +
                    "expected_action_windows=$expectedWins non_neutral_windows=$nonNeutral " +
                    "mean_motor_spikes=${selected.map { it.motorLeft + it.motorRight + it.motorUp + it.motorDown }.average()} " +
                    "n=${selected.size}",
            )
        }
        println("SNN_ASSOC_MOTOR_ACTION_REPORT=${report.toAbsolutePath()}")
        assertTrue(Files.size(report) > 0)
    }

    private fun runCondition(seed: Long, condition: Condition): List<Row> {
        val topology = NetworkTopologyProfile.SPHERE_SENSORIMOTOR_DIRECTIONAL_V3.copy(
            id = "round3-${NetworkTopologyProfile.SPHERE_SENSORIMOTOR_DIRECTIONAL_V3.id}-${condition.name}",
            disabledAssociativeMotorChannels = setOfNotNull(condition.ablatedChannel),
        )
        val bundle = Network200Factory.create(
            seed = seed,
            profile = NetworkDynamicsProfile.COMBINED_DAMPING,
            neuronCount = NetworkPopulationLayout.SPHERE_500_NEURON_COUNT,
            spontaneousEventRateHz = 0.0,
            populationLayout = NetworkPopulationLayout.sphere500Directional(),
            topologyProfile = topology,
        )
        val network = bundle.network
        val sensoryIds = bundle.neuronIdsFor(NetworkNeuronPopulation.SENSORY)
        val beaconIds = sensoryIds.subList(
            NetworkPopulationLayout.SENSORY_NEURONS_PER_CHANNEL * 8,
            NetworkPopulationLayout.SENSORY_NEURON_COUNT,
        )
        val encoder = BeaconSensorEncoder(beaconIds)
        val beacon = condition.target?.let {
            listOf(StimulusBeacon("round3-beacon", it, BeaconValence.POSITIVE))
        }.orEmpty()
        val motorPopulations = MotorNeuronPopulations(
            left = bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_LEFT),
            right = bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_RIGHT),
            up = bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_UP),
            down = bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_DOWN),
        )
        val decoder = CompetitiveMotorDecoder(
            motorPopulations,
            CompetitiveMotorDecoderConfig(
                smoothingTimeConstantSeconds = 0.05,
                minimumEvidenceHz = 0.5,
                minimumAdvantageHz = 1.0,
                velocityInhibitionHzPerUnitSpeed = 0.0,
                commandGainPerHz = 0.025,
            ),
        )
        val sensorySet = sensoryIds.toHashSet()
        val associativeIds = (
            NetworkPopulationLayout.DIRECTIONAL_ASSOCIATIVE_POPULATIONS
                .flatMap(bundle::neuronIdsFor)
            ).toHashSet()

        repeat(WARMUP_STEPS) { network.advanceStep() }
        return buildList {
            repeat(ACTIVE_BINS) { bin ->
                val motorSpikeIds = ArrayList<String>()
                var sensoryCount = 0
                var associativeCount = 0
                repeat(STEPS_PER_BIN) { sample ->
                    val targets = encoder.encode(AGENT, beacon)
                    if (targets.isNotEmpty()) {
                        network.scheduleStimulus(
                            ExternalStimulus(
                                id = "round3-$seed-${condition.name}-$bin-$sample",
                                targetNeuronIds = targets,
                                currentNanoAmps = STIMULUS_CURRENT_NANO_AMPS,
                                startTick = network.tick,
                                durationSteps = 1,
                            ),
                        )
                    }
                    network.advanceStep().forEach { spike ->
                        if (spike.neuronId in sensorySet) sensoryCount++
                        if (spike.neuronId in associativeIds) associativeCount++
                        motorSpikeIds += spike.neuronId
                    }
                }
                val output = decoder.update(
                    spikingNeuronIds = motorSpikeIds,
                    elapsedSimulationSeconds = BIN_SECONDS,
                    bodyVelocityX = 0.0,
                    bodyVelocityY = 0.0,
                )
                val expectedScore = condition.expectedAction?.let(output.actionScoresHz::getValue)
                val competingScore = condition.expectedAction?.let { expected ->
                    output.actionScoresHz.filterKeys { it != expected }.values.maxOrNull()
                }
                add(Row(
                    seed = seed,
                    condition = condition.name,
                    bin = bin + 1,
                    sensorySpikes = sensoryCount,
                    associativeSpikes = associativeCount,
                    motorLeft = output.populationActivity.leftSpikeCount,
                    motorRight = output.populationActivity.rightSpikeCount,
                    motorUp = output.populationActivity.upSpikeCount,
                    motorDown = output.populationActivity.downSpikeCount,
                    selectedAction = output.selectedAction?.name ?: "NEUTRAL",
                    commandX = output.command.horizontal,
                    commandY = output.command.vertical,
                    expectedScoreHz = expectedScore,
                    competingScoreHz = competingScore,
                ))
            }
        }
    }

    private companion object {
        const val STIMULUS_CURRENT_NANO_AMPS = 32.0
        const val WARMUP_STEPS = 250
        const val STEPS_PER_BIN = 100
        const val BIN_SECONDS = STEPS_PER_BIN * 0.001
        const val ACTIVE_BINS = 10
        const val REPORT_FILE = "sphere500-associative-motor-action-audit.csv"
        val SEEDS = (98_301L..98_308L).toList()
        val AGENT = MotorState(0.5, 0.5)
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
