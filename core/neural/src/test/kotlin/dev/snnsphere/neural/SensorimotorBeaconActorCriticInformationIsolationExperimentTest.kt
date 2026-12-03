package dev.snnsphere.neural

import dev.snnsphere.domain.AssociativePopulationEvidence
import dev.snnsphere.domain.BeaconSensorEncoder
import dev.snnsphere.domain.BeaconValence
import dev.snnsphere.domain.HabitatPoint
import dev.snnsphere.domain.MotorAction
import dev.snnsphere.domain.MotorCommand
import dev.snnsphere.domain.MotorNeuronPopulations
import dev.snnsphere.domain.MotorPopulationEvidence
import dev.snnsphere.domain.NeuralMotorDecoder
import dev.snnsphere.domain.NeuralMotorDecoderConfig
import dev.snnsphere.domain.SensorimotorActorObservation
import dev.snnsphere.domain.SensorimotorCriticState
import dev.snnsphere.domain.SensorimotorTdCritic
import dev.snnsphere.domain.SphereMotor
import dev.snnsphere.domain.StimulusBeacon
import dev.snnsphere.domain.TdActorPolicy
import java.io.BufferedWriter
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import kotlin.math.hypot
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Closed-loop Beacon learning experiment using the real Sphere-500 V3 SNN.
 *
 * The SNN receives Beacon bearing/valence through its dedicated sensory neurons.
 * The Actor input is experimentally isolated across contextual, associative and
 * motor population evidence, including a temporally delayed neural control.
 * SphereMotor executes sampled actions; the environmental Critic always retains
 * full state access. SNN synaptic plasticity remains disabled so this experiment
 * isolates the information available to an external Actor around a fixed neural
 * sensorimotor substrate.
 */
class SensorimotorBeaconActorCriticInformationIsolationExperimentTest {
    private enum class Condition {
        CONTEXT_ONLY,
        NEURAL_ONLY,
        CONTEXT_AND_NEURAL,
        NEURAL_DELAYED_25_STEPS,
        NEURAL_ABLATED,
    }

    private enum class Phase { ACQUISITION, REVERSAL }

    private data class EpisodeSummary(
        val seed: Long,
        val condition: Condition,
        val phase: Phase,
        val episode: Int,
        val steps: Int,
        val terminal: String,
        val totalReward: Double,
        val pathLength: Double,
        val motorSpikes: Int,
        val meanMotorRateHz: Double,
        val actorWeightL1Delta: Double,
        val criticWeightL1Delta: Double,
        val saturatedNeuronFraction: Double,
    )

    @Test
    fun isolatesContextNeuralCombinedDelayedAndAblatedActorInputsOnSphere500V3() {
        val directory = Path.of("build", "reports", "experiments")
        Files.createDirectories(directory)
        val stepPath = directory.resolve(STEP_REPORT)
        val episodePath = directory.resolve(EPISODE_REPORT)
        val contrastPath = directory.resolve(CONTRAST_REPORT)
        val summaries = mutableListOf<EpisodeSummary>()

        Files.newBufferedWriter(
            stepPath,
            StandardOpenOption.CREATE,
            StandardOpenOption.TRUNCATE_EXISTING,
            StandardOpenOption.WRITE,
        ).use { stepWriter ->
            writeStepHeader(stepWriter)
            SEEDS.forEach { seed ->
                Condition.entries.forEach { condition ->
                    val actor = TdActorPolicy(
                        learningRate = ACTOR_LEARNING_RATE,
                        discountFactor = ACTOR_DISCOUNT,
                        traceDecay = ACTOR_TRACE_DECAY,
                        temperature = ACTOR_TEMPERATURE,
                    )
                    val critic = SensorimotorTdCritic(
                        learningRate = CRITIC_LEARNING_RATE,
                        discountFactor = DISCOUNT_FACTOR,
                    )
                    val random = Random(seed xor ACTION_RANDOM_SALT)

                    Phase.entries.forEach { phase ->
                        repeat(EPISODES_PER_PHASE) { episode ->
                            val networkSeed = seed + phase.ordinal * EPISODES_PER_PHASE + episode
                            summaries += runEpisode(
                                seed = seed,
                                networkSeed = networkSeed,
                                condition = condition,
                                phase = phase,
                                episode = episode,
                                actor = actor,
                                critic = critic,
                                random = random,
                                stepWriter = stepWriter,
                            )
                        }
                    }
                }
            }
        }

        Files.newBufferedWriter(
            episodePath,
            StandardOpenOption.CREATE,
            StandardOpenOption.TRUNCATE_EXISTING,
            StandardOpenOption.WRITE,
        ).use { writer ->
            writer.write(
                "seed,condition,phase,episode,steps,terminal,total_reward,path_length," +
                    "motor_spikes,mean_motor_rate_hz,actor_weight_l1_delta," +
                    "critic_weight_l1_delta,saturated_neuron_fraction",
            )
            writer.newLine()
            summaries.forEach { row ->
                writer.write(
                    listOf(
                        row.seed, row.condition.name, row.phase.name, row.episode,
                        row.steps, row.terminal, row.totalReward, row.pathLength,
                        row.motorSpikes, row.meanMotorRateHz, row.actorWeightL1Delta,
                        row.criticWeightL1Delta, row.saturatedNeuronFraction,
                    ).joinToString(","),
                )
                writer.newLine()
            }
        }

        val contrasts = pairedContrasts(summaries)
        Files.newBufferedWriter(
            contrastPath,
            StandardOpenOption.CREATE,
            StandardOpenOption.TRUNCATE_EXISTING,
            StandardOpenOption.WRITE,
        ).use { writer ->
            writer.write("phase,metric,comparison,n,mean_difference,ci95_lower,ci95_upper")
            writer.newLine()
            contrasts.forEach { row ->
                writer.write(
                    listOf(
                        row.phase, row.metric, row.comparison, row.n,
                        row.mean, row.lower95, row.upper95,
                    ).joinToString(","),
                )
                writer.newLine()
            }
        }

        assertEquals(SEEDS.size * Condition.entries.size * Phase.entries.size * EPISODES_PER_PHASE, summaries.size)
        assertTrue(summaries.all {
            it.totalReward.isFinite() && it.pathLength.isFinite() &&
                it.meanMotorRateHz.isFinite() && it.actorWeightL1Delta.isFinite() &&
                it.criticWeightL1Delta.isFinite() && it.saturatedNeuronFraction in 0.0..1.0
        })
        assertTrue(summaries.all { it.actorWeightL1Delta.isFinite() })

        println("SNN_BEACON_ACTOR_CRITIC_INFORMATION_ISOLATION_EPISODES=${summaries.size}")
        println("SNN_BEACON_ACTOR_CRITIC_INFORMATION_ISOLATION_STEPS_REPORT=${stepPath.toAbsolutePath()}")
        println("SNN_BEACON_ACTOR_CRITIC_INFORMATION_ISOLATION_EPISODES_REPORT=${episodePath.toAbsolutePath()}")
        println("SNN_BEACON_ACTOR_CRITIC_INFORMATION_ISOLATION_CONTRASTS_REPORT=${contrastPath.toAbsolutePath()}")
        contrasts.forEach { row ->
            println(
                "SNN_BEACON_ACTOR_CRITIC_INFORMATION_ISOLATION_CONTRAST phase=${row.phase} metric=${row.metric} " +
                    "comparison=${row.comparison} n=${row.n} mean=${row.mean} " +
                    "ci95=[${row.lower95},${row.upper95}]",
            )
        }
    }

    private fun runEpisode(
        seed: Long,
        networkSeed: Long,
        condition: Condition,
        phase: Phase,
        episode: Int,
        actor: TdActorPolicy,
        critic: SensorimotorTdCritic,
        random: Random,
        stepWriter: BufferedWriter,
    ): EpisodeSummary {
        val bundle = Network200Factory.create(
            seed = networkSeed,
            profile = NetworkDynamicsProfile.COMBINED_DAMPING,
            neuronCount = NetworkPopulationLayout.SPHERE_500_NEURON_COUNT,
            spontaneousEventRateHz = SPONTANEOUS_DRIVE_HZ,
            populationLayout = NetworkPopulationLayout.sphere500Directional(),
            topologyProfile = NetworkTopologyProfile.SPHERE_SENSORIMOTOR_DIRECTIONAL_V3,
            stdpConfig = null,
            homeostasisConfig = null,
            rewardModulationConfig = null,
        )
        val weightsBefore = bundle.network.exportLearnedState().synapseWeights
        val actorWeightsBefore = actor.weightsSnapshot()
        val criticWeightsBefore = critic.weightsSnapshot()

        val sensoryIds = bundle.neuronIdsFor(NetworkNeuronPopulation.SENSORY)
        val beaconEncoder = BeaconSensorEncoder(sensoryIds.subList(BEACON_SENSORY_START, BEACON_SENSORY_END))
        val motorDecoder = NeuralMotorDecoder(
            MotorNeuronPopulations(
                left = bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_LEFT),
                right = bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_RIGHT),
                up = bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_UP),
                down = bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_DOWN),
            ),
            NeuralMotorDecoderConfig(
                smoothingTimeConstantSeconds = MOTOR_RATE_SMOOTHING_SECONDS,
                collectPopulationActivity = true,
            ),
        )
        val associativeIds = mapOf(
            NetworkNeuronPopulation.ASSOCIATIVE_LEFT to bundle.neuronIdsFor(NetworkNeuronPopulation.ASSOCIATIVE_LEFT).toSet(),
            NetworkNeuronPopulation.ASSOCIATIVE_RIGHT to bundle.neuronIdsFor(NetworkNeuronPopulation.ASSOCIATIVE_RIGHT).toSet(),
            NetworkNeuronPopulation.ASSOCIATIVE_UP to bundle.neuronIdsFor(NetworkNeuronPopulation.ASSOCIATIVE_UP).toSet(),
            NetworkNeuronPopulation.ASSOCIATIVE_DOWN to bundle.neuronIdsFor(NetworkNeuronPopulation.ASSOCIATIVE_DOWN).toSet(),
        )
        val sensoryBeaconIds = sensoryIds.subList(BEACON_SENSORY_START, BEACON_SENSORY_END).toSet()
        val neuronIndex = bundle.neuronIds.withIndex().associate { it.value to it.index }
        val spikeCountsByNeuron = IntArray(bundle.neuronCount)

        val beacons = beaconsFor(phase)
        val neuralHistory = mutableListOf<Pair<AssociativePopulationEvidence, MotorPopulationEvidence>>()
        val motor = SphereMotor()
        actor.resetEligibility()
        var pathLength = 0.0
        var totalReward = 0.0
        var totalMotorSpikes = 0
        var totalMotorRate = 0.0
        var stepCount = 0
        var terminal = "TIMEOUT"

        for (step in 0 until MAX_STEPS) {
            val before = motor.state
            val currentState = stateFor(before, beacons)
            val currentPotential = potential(before, beacons)

            val recruited = beaconEncoder.encode(before, beacons)
            if (recruited.isNotEmpty()) {
                bundle.network.scheduleStimulus(
                    ExternalStimulus(
                        id = "beacon-actor-$seed-$condition-$phase-$episode-$step",
                        targetNeuronIds = recruited,
                        currentNanoAmps = SENSORY_CURRENT_NANO_AMPS,
                        startTick = bundle.network.tick,
                        durationSteps = 1,
                    ),
                )
            }

            val spikes = bundle.network.advanceStep().map { it.neuronId }
            spikes.forEach { id -> neuronIndex[id]?.let { spikeCountsByNeuron[it]++ } }
            val sensorySpikeCount = spikes.count { it in sensoryBeaconIds }
            val associativeRates = associativeIds.mapValues { (_, ids) ->
                spikes.count { it in ids }.toDouble() / (ids.size * DELTA_TIME_SECONDS)
            }

            motorDecoder.update(spikes, DELTA_TIME_SECONDS)
            val activity = motorDecoder.lastActivity
            totalMotorSpikes += activity.leftSpikeCount + activity.rightSpikeCount +
                activity.upSpikeCount + activity.downSpikeCount
            val motorRateMean = listOf(
                activity.leftRateHz, activity.rightRateHz,
                activity.upRateHz, activity.downRateHz,
            ).average()
            totalMotorRate += motorRateMean

            val currentAssociativeEvidence = AssociativePopulationEvidence(
                leftRateHz = associativeRates.getValue(NetworkNeuronPopulation.ASSOCIATIVE_LEFT),
                rightRateHz = associativeRates.getValue(NetworkNeuronPopulation.ASSOCIATIVE_RIGHT),
                upRateHz = associativeRates.getValue(NetworkNeuronPopulation.ASSOCIATIVE_UP),
                downRateHz = associativeRates.getValue(NetworkNeuronPopulation.ASSOCIATIVE_DOWN),
                referenceRateHz = ASSOCIATIVE_REFERENCE_HZ,
            )
            val currentMotorEvidence = MotorPopulationEvidence(
                leftRateHz = activity.leftRateHz,
                rightRateHz = activity.rightRateHz,
                upRateHz = activity.upRateHz,
                downRateHz = activity.downRateHz,
                referenceRateHz = MOTOR_REFERENCE_HZ,
            )
            val historyIndex = step - NEURAL_DELAY_STEPS
            val delayedEvidence = if (historyIndex >= 0) neuralHistory[historyIndex] else {
                AssociativePopulationEvidence(referenceRateHz = ASSOCIATIVE_REFERENCE_HZ) to
                    MotorPopulationEvidence(referenceRateHz = MOTOR_REFERENCE_HZ)
            }
            neuralHistory += currentAssociativeEvidence to currentMotorEvidence

            val neutralContext = SensorimotorCriticState(0.0, 0.0, 0.0, 0.0)
            val observation = when (condition) {
                Condition.CONTEXT_ONLY -> SensorimotorActorObservation(currentState)
                Condition.NEURAL_ONLY -> SensorimotorActorObservation(
                    neutralContext, currentMotorEvidence, currentAssociativeEvidence,
                )
                Condition.CONTEXT_AND_NEURAL -> SensorimotorActorObservation(
                    currentState, currentMotorEvidence, currentAssociativeEvidence,
                )
                Condition.NEURAL_DELAYED_25_STEPS -> SensorimotorActorObservation(
                    neutralContext, delayedEvidence.second, delayedEvidence.first,
                )
                Condition.NEURAL_ABLATED -> SensorimotorActorObservation(neutralContext)
            }
            val diagnostics = actor.policyDiagnostics(observation)
            val probabilities = diagnostics.probabilities
            val action = actor.selectAction(observation, random)
            val previousPosition = HabitatPoint(before.positionX, before.positionY)
            motor.advance(MotorCommand(action.horizontal, action.vertical), DELTA_TIME_SECONDS)
            val currentPosition = HabitatPoint(motor.state.positionX, motor.state.positionY)
            pathLength += hypot(currentPosition.x - previousPosition.x, currentPosition.y - previousPosition.y)

            val contact = beacons.firstOrNull { distance(currentPosition, it.position) <= it.interactionRadius }
            val timedOut = step + 1 >= MAX_STEPS && contact == null
            terminal = when {
                contact?.valence == BeaconValence.POSITIVE -> "POSITIVE_CONTACT"
                contact?.valence == BeaconValence.NEGATIVE -> "NEGATIVE_CONTACT"
                timedOut -> "TIMEOUT"
                else -> "RUNNING"
            }
            val terminalReward = when {
                contact?.valence == BeaconValence.POSITIVE -> POSITIVE_CONTACT_REWARD
                contact?.valence == BeaconValence.NEGATIVE -> NEGATIVE_CONTACT_PENALTY
                timedOut -> TIMEOUT_PENALTY
                else -> 0.0
            }
            val nextPotential = potential(motor.state, beacons)
            val shapingReward = DISCOUNT_FACTOR * nextPotential - currentPotential
            val reward = (shapingReward + terminalReward).coerceIn(-1.0, 1.0)
            totalReward += reward
            val isTerminal = contact != null || timedOut
            val nextState = if (isTerminal) null else stateFor(motor.state, beacons)

            val update = critic.update(
                state = currentState,
                reward = reward,
                nextState = nextState,
                terminal = isTerminal,
            )
            actor.observe(observation, action, update.tdError)

            stepWriter.write(
                listOf(
                    seed, condition.name, phase.name, episode, step + 1,
                    motor.state.positionX, motor.state.positionY,
                    nearestBeacon(currentPosition, beacons).id,
                    distance(currentPosition, nearestBeacon(currentPosition, beacons).position),
                    nearestBeacon(currentPosition, beacons).valence.name,
                    sensorySpikeCount,
                    associativeRates.getValue(NetworkNeuronPopulation.ASSOCIATIVE_LEFT),
                    associativeRates.getValue(NetworkNeuronPopulation.ASSOCIATIVE_RIGHT),
                    associativeRates.getValue(NetworkNeuronPopulation.ASSOCIATIVE_UP),
                    associativeRates.getValue(NetworkNeuronPopulation.ASSOCIATIVE_DOWN),
                    activity.leftRateHz, activity.rightRateHz, activity.upRateHz, activity.downRateHz,
                    observation.associativeEvidence.leftRateHz,
                    observation.associativeEvidence.rightRateHz,
                    observation.associativeEvidence.upRateHz,
                    observation.associativeEvidence.downRateHz,
                    observation.motorEvidence.leftRateHz,
                    observation.motorEvidence.rightRateHz,
                    observation.motorEvidence.upRateHz,
                    observation.motorEvidence.downRateHz,
                    probabilities.getValue(MotorAction.LEFT),
                    probabilities.getValue(MotorAction.RIGHT),
                    probabilities.getValue(MotorAction.UP),
                    probabilities.getValue(MotorAction.DOWN),
                    diagnostics.logits.getValue(MotorAction.LEFT),
                    diagnostics.logits.getValue(MotorAction.RIGHT),
                    diagnostics.logits.getValue(MotorAction.UP),
                    diagnostics.logits.getValue(MotorAction.DOWN),
                    diagnostics.contextContributions.getValue(MotorAction.LEFT),
                    diagnostics.contextContributions.getValue(MotorAction.RIGHT),
                    diagnostics.contextContributions.getValue(MotorAction.UP),
                    diagnostics.contextContributions.getValue(MotorAction.DOWN),
                    diagnostics.associativeContributions.getValue(MotorAction.LEFT),
                    diagnostics.associativeContributions.getValue(MotorAction.RIGHT),
                    diagnostics.associativeContributions.getValue(MotorAction.UP),
                    diagnostics.associativeContributions.getValue(MotorAction.DOWN),
                    diagnostics.motorContributions.getValue(MotorAction.LEFT),
                    diagnostics.motorContributions.getValue(MotorAction.RIGHT),
                    diagnostics.motorContributions.getValue(MotorAction.UP),
                    diagnostics.motorContributions.getValue(MotorAction.DOWN),
                    diagnostics.contextFeatureL2Norm,
                    diagnostics.associativeFeatureL2Norm,
                    diagnostics.motorFeatureL2Norm,
                    diagnostics.neuralFeatureL2Norm,
                    action.name, reward, update.currentValue, update.tdError, pathLength,
                ).joinToString(","),
            )
            stepWriter.newLine()
            stepCount = step + 1
            if (isTerminal) break
        }

        val finalPosition = motor.state
        val finalContact = beacons.firstOrNull {
            distance(HabitatPoint(finalPosition.positionX, finalPosition.positionY), it.position) <= it.interactionRadius
        }
        if (finalContact != null) terminal = if (finalContact.valence == BeaconValence.POSITIVE) {
            "POSITIVE_CONTACT"
        } else {
            "NEGATIVE_CONTACT"
        }
        val weightsAfter = bundle.network.exportLearnedState().synapseWeights
        assertEquals(weightsBefore, weightsAfter, "SNN synaptic weights changed despite plasticity being disabled.")
        actor.resetEligibility()

        return EpisodeSummary(
            seed = seed,
            condition = condition,
            phase = phase,
            episode = episode,
            steps = stepCount,
            terminal = terminal,
            totalReward = totalReward,
            pathLength = pathLength,
            motorSpikes = totalMotorSpikes,
            meanMotorRateHz = if (stepCount == 0) 0.0 else totalMotorRate / stepCount,
            actorWeightL1Delta = l1Delta(actorWeightsBefore, actor.weightsSnapshot()),
            criticWeightL1Delta = l1Delta(criticWeightsBefore, critic.weightsSnapshot()),
            saturatedNeuronFraction = spikeCountsByNeuron.count {
                it.toDouble() / (stepCount * DELTA_TIME_SECONDS) >= SATURATION_RATE_HZ
            }.toDouble() / bundle.neuronCount,
        )
    }

    private fun beaconsFor(phase: Phase): List<StimulusBeacon> {
        val eastValence = if (phase == Phase.ACQUISITION) BeaconValence.POSITIVE else BeaconValence.NEGATIVE
        val westValence = if (phase == Phase.ACQUISITION) BeaconValence.NEGATIVE else BeaconValence.POSITIVE
        return listOf(
            StimulusBeacon(
                id = "beacon-east",
                position = EAST_BEACON,
                valence = eastValence,
                interactionRadius = BEACON_INTERACTION_RADIUS,
            ),
            StimulusBeacon(
                id = "beacon-west",
                position = WEST_BEACON,
                valence = westValence,
                interactionRadius = BEACON_INTERACTION_RADIUS,
            ),
        )
    }

    private fun stateFor(state: dev.snnsphere.domain.MotorState, beacons: List<StimulusBeacon>): SensorimotorCriticState {
        val nearest = nearestBeacon(HabitatPoint(state.positionX, state.positionY), beacons)
        val dx = nearest.position.x - state.positionX
        val dy = nearest.position.y - state.positionY
        val distance = hypot(dx, dy)
        val denominator = distance.coerceAtLeast(1e-12)
        return SensorimotorCriticState(
            targetErrorX = (dx / MAX_AXIS_OFFSET).coerceIn(-1.0, 1.0),
            targetErrorY = (dy / MAX_AXIS_OFFSET).coerceIn(-1.0, 1.0),
            velocityX = (state.velocityX / MAX_SPEED).coerceIn(-1.0, 1.0),
            velocityY = (state.velocityY / MAX_SPEED).coerceIn(-1.0, 1.0),
            beaconBearingX = (dx / denominator).coerceIn(-1.0, 1.0),
            beaconBearingY = (dy / denominator).coerceIn(-1.0, 1.0),
            beaconDistance = (distance / MAX_BEACON_DISTANCE).coerceIn(0.0, 1.0),
            beaconValence = if (nearest.valence == BeaconValence.POSITIVE) 1.0 else -1.0,
        )
    }

    private fun potential(state: dev.snnsphere.domain.MotorState, beacons: List<StimulusBeacon>): Double {
        val position = HabitatPoint(state.positionX, state.positionY)
        return beacons.sumOf { beacon ->
            val proximity = 1.0 - (distance(position, beacon.position) / MAX_BEACON_DISTANCE).coerceIn(0.0, 1.0)
            val sign = if (beacon.valence == BeaconValence.POSITIVE) 1.0 else -1.0
            sign * proximity
        } / beacons.size
    }

    private fun nearestBeacon(position: HabitatPoint, beacons: List<StimulusBeacon>): StimulusBeacon =
        beacons.minBy { distance(position, it.position) }

    private fun distance(left: HabitatPoint, right: HabitatPoint): Double =
        hypot(left.x - right.x, left.y - right.y)

    private data class Contrast(
        val phase: String,
        val metric: String,
        val comparison: String,
        val n: Int,
        val mean: Double,
        val lower95: Double,
        val upper95: Double,
    )

    private fun pairedContrasts(rows: List<EpisodeSummary>): List<Contrast> {
        val metrics = listOf<Pair<String, (List<EpisodeSummary>) -> Double>>(
            "mean_reward" to { it.map(EpisodeSummary::totalReward).average() },
            "positive_contact_rate" to { it.count { row -> row.terminal == "POSITIVE_CONTACT" }.toDouble() / it.size },
            "negative_contact_rate" to { it.count { row -> row.terminal == "NEGATIVE_CONTACT" }.toDouble() / it.size },
            "mean_path_length" to { it.map(EpisodeSummary::pathLength).average() },
        )
        val comparisons = listOf(
            Condition.CONTEXT_AND_NEURAL to Condition.CONTEXT_ONLY,
            Condition.CONTEXT_AND_NEURAL to Condition.NEURAL_ONLY,
            Condition.NEURAL_ONLY to Condition.CONTEXT_ONLY,
            Condition.NEURAL_ONLY to Condition.NEURAL_ABLATED,
            Condition.NEURAL_ONLY to Condition.NEURAL_DELAYED_25_STEPS,
        )
        return Phase.entries.flatMap { phase ->
            metrics.flatMap { (metric, value) ->
                comparisons.mapNotNull { (left, right) ->
                    val paired = SEEDS.map { seed ->
                        val leftRows = rows.filter { it.seed == seed && it.condition == left && it.phase == phase }
                        val rightRows = rows.filter { it.seed == seed && it.condition == right && it.phase == phase }
                        if (leftRows.isEmpty() || rightRows.isEmpty()) null
                        else value(leftRows) - value(rightRows)
                    }.filterNotNull()
                    if (paired.isEmpty()) null else {
                        val mean = paired.average()
                        val sd = if (paired.size < 2) 0.0 else sqrt(
                            paired.sumOf { (it - mean) * (it - mean) } / (paired.size - 1),
                        )
                        val critical = when (paired.size) {
                            1 -> 0.0
                            2 -> 12.706
                            3 -> 4.303
                            4 -> 3.182
                            5 -> 2.776
                            6 -> 2.571
                            7 -> 2.447
                            else -> 2.365
                        }
                        val margin = critical * sd / sqrt(paired.size.toDouble())
                        Contrast(
                            phase = phase.name,
                            metric = metric,
                            comparison = "${left.name}_MINUS_${right.name}",
                            n = paired.size,
                            mean = mean,
                            lower95 = mean - margin,
                            upper95 = mean + margin,
                        )
                    }
                }
            }
        }
    }

    private fun l1Delta(before: List<Double>, after: List<Double>): Double =
        before.zip(after).sumOf { (left, right) -> kotlin.math.abs(right - left) }

    private fun writeStepHeader(writer: BufferedWriter) {
        writer.write(
            "seed,condition,phase,episode,step,x,y,nearest_beacon,distance,beacon_valence," +
                "sensory_spikes,assoc_left_hz,assoc_right_hz,assoc_up_hz,assoc_down_hz," +
                "motor_left_hz,motor_right_hz,motor_up_hz,motor_down_hz," +
                "actor_assoc_left_hz,actor_assoc_right_hz,actor_assoc_up_hz,actor_assoc_down_hz," +
                "actor_motor_left_hz,actor_motor_right_hz,actor_motor_up_hz,actor_motor_down_hz," +
                "p_left,p_right,p_up,p_down,logit_left,logit_right,logit_up,logit_down," +
                "context_logit_left,context_logit_right,context_logit_up,context_logit_down," +
                "associative_logit_left,associative_logit_right,associative_logit_up,associative_logit_down," +
                "motor_logit_left,motor_logit_right,motor_logit_up,motor_logit_down," +
                "context_feature_l2,associative_feature_l2,motor_feature_l2,neural_feature_l2," +
                "action,reward,critic_value,td_error,path_length",
        )
        writer.newLine()
    }

    private companion object {
        const val DELTA_TIME_SECONDS = 0.001
        const val SPONTANEOUS_DRIVE_HZ = 2.0
        const val SENSORY_CURRENT_NANO_AMPS = 32.0
        const val MOTOR_RATE_SMOOTHING_SECONDS = 0.05
        const val ASSOCIATIVE_REFERENCE_HZ = 50.0
        const val MOTOR_REFERENCE_HZ = 2.5
        const val NEURAL_DELAY_STEPS = 25
        const val ACTOR_LEARNING_RATE = 0.05
        const val ACTOR_DISCOUNT = 0.97
        const val ACTOR_TRACE_DECAY = 0.8
        const val ACTOR_TEMPERATURE = 0.5
        const val CRITIC_LEARNING_RATE = 0.05
        const val DISCOUNT_FACTOR = 0.95
        const val MAX_SPEED = 0.42
        const val MAX_AXIS_OFFSET = 1.0 - 2.0 * 0.205
        const val MAX_BEACON_DISTANCE = 0.834386
        const val BEACON_INTERACTION_RADIUS = 0.055
        const val POSITIVE_CONTACT_REWARD = 0.75
        const val NEGATIVE_CONTACT_PENALTY = -0.75
        const val TIMEOUT_PENALTY = -0.15
        const val SATURATION_RATE_HZ = 450.0
        const val BEACON_SENSORY_START = 64
        const val BEACON_SENSORY_END = 96
        const val MAX_STEPS = 1_000
        const val EPISODES_PER_PHASE = 4
        const val ACTION_RANDOM_SALT = -7046029254386353131L
        const val STEP_REPORT = "sensorimotor-beacon-actor-critic-information-isolation-steps.csv"
        const val EPISODE_REPORT = "sensorimotor-beacon-actor-critic-information-isolation-episodes.csv"
        const val CONTRAST_REPORT = "sensorimotor-beacon-actor-critic-information-isolation-contrasts.csv"
        val EAST_BEACON = HabitatPoint(0.72, 0.5)
        val WEST_BEACON = HabitatPoint(0.28, 0.5)
        val SEEDS = (97_001L..97_008L).toList()
    }
}
