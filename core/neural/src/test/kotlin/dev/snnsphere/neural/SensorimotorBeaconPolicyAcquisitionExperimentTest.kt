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
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Focused acquisition experiment for an external Actor coupled to the fixed Sphere-500 V3 SNN.
 *
 * One positive Beacon is placed east of a common episode start. The Actor must learn
 * from TD error to select actions that produce measurable approach. The three conditions
 * separate online policy learning from a frozen policy and isolate whether measured SNN
 * features add value beyond privileged contextual state. SNN synaptic plasticity is off.
 */
class SensorimotorBeaconPolicyAcquisitionExperimentTest {
    private enum class Condition {
        TRAINABLE_CONTEXT_AND_NEURAL,
        FROZEN_CONTEXT_AND_NEURAL,
        TRAINABLE_CONTEXT_ONLY,
    }

    private data class EpisodeSummary(
        val seed: Long,
        val condition: Condition,
        val episode: Int,
        val steps: Int,
        val terminal: String,
        val totalReward: Double,
        val initialDistance: Double,
        val finalDistance: Double,
        val progress: Double,
        val pathLength: Double,
        val meanApproachProgressPerStep: Double,
        val meanRightProbability: Double,
        val motorSpikes: Int,
        val meanMotorRateHz: Double,
        val actorWeightL1Delta: Double,
        val criticWeightL1Delta: Double,
        val probeRightBefore: Double,
        val probeRightAfter: Double,
        val saturatedNeuronFraction: Double,
    )

    private data class Contrast(
        val metric: String,
        val comparison: String,
        val n: Int,
        val mean: Double,
        val lower95: Double,
        val upper95: Double,
    )

    @Test
    fun measuresBeaconApproachPolicyAcquisitionAgainstFrozenAndContextOnlyControls() {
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
        ).use { writer ->
            writeStepHeader(writer)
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

                    repeat(EPISODES_PER_CONDITION) { episode ->
                        summaries += runEpisode(
                            seed = seed,
                            networkSeed = seed + episode * NETWORK_SEED_STRIDE,
                            condition = condition,
                            episode = episode,
                            actor = actor,
                            critic = critic,
                            random = random,
                            writer = writer,
                        )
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
                "seed,condition,episode,steps,terminal,total_reward,initial_distance,final_distance," +
                    "progress,path_length,mean_approach_progress_per_step,mean_right_probability," +
                    "motor_spikes,mean_motor_rate_hz,actor_weight_l1_delta,critic_weight_l1_delta," +
                    "probe_right_before,probe_right_after,saturated_neuron_fraction",
            )
            writer.newLine()
            summaries.forEach { row ->
                writer.write(
                    listOf(
                        row.seed, row.condition.name, row.episode, row.steps, row.terminal,
                        row.totalReward, row.initialDistance, row.finalDistance, row.progress,
                        row.pathLength, row.meanApproachProgressPerStep, row.meanRightProbability,
                        row.motorSpikes, row.meanMotorRateHz, row.actorWeightL1Delta,
                        row.criticWeightL1Delta, row.probeRightBefore, row.probeRightAfter,
                        row.saturatedNeuronFraction,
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
            writer.write("metric,comparison,n,mean_difference,ci95_lower,ci95_upper")
            writer.newLine()
            contrasts.forEach { row ->
                writer.write(
                    listOf(row.metric, row.comparison, row.n, row.mean, row.lower95, row.upper95)
                        .joinToString(","),
                )
                writer.newLine()
            }
        }

        assertEquals(SEEDS.size * Condition.entries.size * EPISODES_PER_CONDITION, summaries.size)
        assertTrue(summaries.all {
            it.totalReward.isFinite() && it.progress.isFinite() && it.pathLength.isFinite() &&
                it.actorWeightL1Delta.isFinite() && it.criticWeightL1Delta.isFinite() &&
                it.probeRightBefore.isFinite() && it.probeRightAfter.isFinite() &&
                it.saturatedNeuronFraction in 0.0..1.0
        })
        assertTrue(
            summaries.filter { it.condition == Condition.FROZEN_CONTEXT_AND_NEURAL }
                .all { it.actorWeightL1Delta == 0.0 },
            "Frozen Actor weights must remain unchanged.",
        )

        println("SNN_BEACON_POLICY_ACQUISITION_EPISODES=" + summaries.size)
        println("SNN_BEACON_POLICY_ACQUISITION_STEPS_REPORT=" + stepPath.toAbsolutePath())
        println("SNN_BEACON_POLICY_ACQUISITION_EPISODES_REPORT=" + episodePath.toAbsolutePath())
        println("SNN_BEACON_POLICY_ACQUISITION_CONTRASTS_REPORT=" + contrastPath.toAbsolutePath())
        contrasts.forEach {
            println(
                "SNN_BEACON_POLICY_ACQUISITION_CONTRAST metric=" + it.metric +
                    " comparison=" + it.comparison + " n=" + it.n + " mean=" + it.mean +
                    " ci95=[" + it.lower95 + "," + it.upper95 + "]",
            )
        }
    }

    private fun runEpisode(
        seed: Long,
        networkSeed: Long,
        condition: Condition,
        episode: Int,
        actor: TdActorPolicy,
        critic: SensorimotorTdCritic,
        random: Random,
        writer: BufferedWriter,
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
        val synapseWeightsBefore = bundle.network.exportLearnedState().synapseWeights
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
        val beaconSensoryIds = sensoryIds.subList(BEACON_SENSORY_START, BEACON_SENSORY_END).toSet()
        val neuronIndex = bundle.neuronIds.withIndex().associate { it.value to it.index }
        val spikeCountsByNeuron = IntArray(bundle.neuronCount)
        val beacon = StimulusBeacon(
            id = "positive-east",
            position = BEACON_POSITION,
            valence = BeaconValence.POSITIVE,
            interactionRadius = BEACON_INTERACTION_RADIUS,
        )
        val motor = SphereMotor()
        actor.resetEligibility()

        val initialPosition = HabitatPoint(motor.state.positionX, motor.state.positionY)
        val initialDistance = distance(initialPosition, beacon.position)
        var pathLength = 0.0
        var totalReward = 0.0
        var totalMotorSpikes = 0
        var totalMotorRate = 0.0
        var totalRightProbability = 0.0
        var approachProgress = 0.0
        var stepCount = 0
        var terminal = "TIMEOUT"
        var probeObservation: SensorimotorActorObservation? = null
        var probeRightBefore = 0.0

        for (step in 0 until MAX_STEPS) {
            val before = motor.state
            val beforePosition = HabitatPoint(before.positionX, before.positionY)
            val currentDistance = distance(beforePosition, beacon.position)
            val currentState = stateFor(before, beacon)
            val currentPotential = potential(beforePosition, beacon)

            val recruited = beaconEncoder.encode(before, listOf(beacon))
            if (recruited.isNotEmpty()) {
                bundle.network.scheduleStimulus(
                    ExternalStimulus(
                        id = "beacon-policy-" + seed + "-" + condition.name + "-" + episode + "-" + step,
                        targetNeuronIds = recruited,
                        currentNanoAmps = SENSORY_CURRENT_NANO_AMPS,
                        startTick = bundle.network.tick,
                        durationSteps = 1,
                    ),
                )
            }

            val spikes = bundle.network.advanceStep().map { it.neuronId }
            spikes.forEach { id -> neuronIndex[id]?.let { spikeCountsByNeuron[it]++ } }
            val sensorySpikeCount = spikes.count { it in beaconSensoryIds }
            val associativeRates = associativeIds.mapValues { (_, ids) ->
                spikes.count { it in ids }.toDouble() / (ids.size * DELTA_TIME_SECONDS)
            }
            motorDecoder.update(spikes, DELTA_TIME_SECONDS)
            val activity = motorDecoder.lastActivity
            totalMotorSpikes += activity.leftSpikeCount + activity.rightSpikeCount +
                activity.upSpikeCount + activity.downSpikeCount
            totalMotorRate += listOf(
                activity.leftRateHz, activity.rightRateHz, activity.upRateHz, activity.downRateHz,
            ).average()

            val associativeEvidence = AssociativePopulationEvidence(
                leftRateHz = associativeRates.getValue(NetworkNeuronPopulation.ASSOCIATIVE_LEFT),
                rightRateHz = associativeRates.getValue(NetworkNeuronPopulation.ASSOCIATIVE_RIGHT),
                upRateHz = associativeRates.getValue(NetworkNeuronPopulation.ASSOCIATIVE_UP),
                downRateHz = associativeRates.getValue(NetworkNeuronPopulation.ASSOCIATIVE_DOWN),
                referenceRateHz = ASSOCIATIVE_REFERENCE_HZ,
            )
            val motorEvidence = MotorPopulationEvidence(
                leftRateHz = activity.leftRateHz,
                rightRateHz = activity.rightRateHz,
                upRateHz = activity.upRateHz,
                downRateHz = activity.downRateHz,
                referenceRateHz = MOTOR_REFERENCE_HZ,
            )
            val observation = when (condition) {
                Condition.TRAINABLE_CONTEXT_ONLY -> SensorimotorActorObservation(currentState)
                Condition.TRAINABLE_CONTEXT_AND_NEURAL,
                Condition.FROZEN_CONTEXT_AND_NEURAL -> SensorimotorActorObservation(
                    currentState,
                    motorEvidence,
                    associativeEvidence,
                )
            }
            val diagnostics = actor.policyDiagnostics(observation)
            if (probeObservation == null) {
                probeObservation = observation
                probeRightBefore = diagnostics.probabilities.getValue(MotorAction.RIGHT)
            }
            val action = actor.selectAction(observation, random)
            val previousRightProbability = diagnostics.probabilities.getValue(MotorAction.RIGHT)
            totalRightProbability += previousRightProbability

            motor.advance(MotorCommand(action.horizontal, action.vertical), DELTA_TIME_SECONDS)
            val after = motor.state
            val afterPosition = HabitatPoint(after.positionX, after.positionY)
            val nextDistance = distance(afterPosition, beacon.position)
            val stepProgress = currentDistance - nextDistance
            approachProgress += stepProgress
            pathLength += distance(beforePosition, afterPosition)

            val contact = nextDistance <= beacon.interactionRadius
            val timedOut = step + 1 >= MAX_STEPS && !contact
            terminal = when {
                contact -> "POSITIVE_CONTACT"
                timedOut -> "TIMEOUT"
                else -> "RUNNING"
            }
            val nextPotential = potential(afterPosition, beacon)
            val terminalReward = if (contact) POSITIVE_CONTACT_REWARD else if (timedOut) TIMEOUT_PENALTY else 0.0
            val reward = (DISCOUNT_FACTOR * nextPotential - currentPotential + terminalReward)
                .coerceIn(-1.0, 1.0)
            totalReward += reward
            val isTerminal = contact || timedOut
            val nextState = if (isTerminal) null else stateFor(after, beacon)
            val update = critic.update(
                state = currentState,
                reward = reward,
                nextState = nextState,
                terminal = isTerminal,
            )
            if (condition != Condition.FROZEN_CONTEXT_AND_NEURAL) {
                // Critic values and targets are each bounded to [-1, 1], so their
                // difference can span [-2, 2]. Normalize at the Actor boundary,
                // whose policy-gradient API deliberately accepts a bounded signal.
                val normalizedTdError = (update.tdError / 2.0).coerceIn(-1.0, 1.0)
                actor.observe(observation, action, normalizedTdError)
            }

            writer.write(
                listOf(
                    seed, condition.name, episode, step + 1,
                    after.positionX, after.positionY, currentDistance, nextDistance,
                    stepProgress, action.name, reward, update.currentValue, update.tdError,
                    diagnostics.probabilities.getValue(MotorAction.LEFT),
                    diagnostics.probabilities.getValue(MotorAction.RIGHT),
                    diagnostics.probabilities.getValue(MotorAction.UP),
                    diagnostics.probabilities.getValue(MotorAction.DOWN),
                    associativeEvidence.leftRateHz, associativeEvidence.rightRateHz,
                    associativeEvidence.upRateHz, associativeEvidence.downRateHz,
                    motorEvidence.leftRateHz, motorEvidence.rightRateHz,
                    motorEvidence.upRateHz, motorEvidence.downRateHz,
                    sensorySpikeCount, pathLength,
                ).joinToString(","),
            )
            writer.newLine()
            stepCount = step + 1
            if (isTerminal) break
        }

        actor.resetEligibility()
        val finalPosition = HabitatPoint(motor.state.positionX, motor.state.positionY)
        val finalDistance = distance(finalPosition, beacon.position)
        val probeAfter = actor.actionProbabilities(checkNotNull(probeObservation))
            .getValue(MotorAction.RIGHT)
        val synapseWeightsAfter = bundle.network.exportLearnedState().synapseWeights
        assertEquals(
            synapseWeightsBefore,
            synapseWeightsAfter,
            "SNN synaptic weights changed while plasticity was disabled.",
        )

        return EpisodeSummary(
            seed = seed,
            condition = condition,
            episode = episode,
            steps = stepCount,
            terminal = terminal,
            totalReward = totalReward,
            initialDistance = initialDistance,
            finalDistance = finalDistance,
            progress = initialDistance - finalDistance,
            pathLength = pathLength,
            meanApproachProgressPerStep = if (stepCount == 0) 0.0 else approachProgress / stepCount,
            meanRightProbability = if (stepCount == 0) 0.0 else totalRightProbability / stepCount,
            motorSpikes = totalMotorSpikes,
            meanMotorRateHz = if (stepCount == 0) 0.0 else totalMotorRate / stepCount,
            actorWeightL1Delta = l1Delta(actorWeightsBefore, actor.weightsSnapshot()),
            criticWeightL1Delta = l1Delta(criticWeightsBefore, critic.weightsSnapshot()),
            probeRightBefore = probeRightBefore,
            probeRightAfter = probeAfter,
            saturatedNeuronFraction = spikeCountsByNeuron.count {
                it.toDouble() / (stepCount * DELTA_TIME_SECONDS) >= SATURATION_RATE_HZ
            }.toDouble() / bundle.neuronCount,
        )
    }

    private fun stateFor(state: dev.snnsphere.domain.MotorState, beacon: StimulusBeacon): SensorimotorCriticState {
        val dx = beacon.position.x - state.positionX
        val dy = beacon.position.y - state.positionY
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
            beaconValence = 1.0,
        )
    }

    private fun potential(position: HabitatPoint, beacon: StimulusBeacon): Double =
        1.0 - (distance(position, beacon.position) / MAX_BEACON_DISTANCE).coerceIn(0.0, 1.0)

    private fun distance(left: HabitatPoint, right: HabitatPoint): Double =
        hypot(left.x - right.x, left.y - right.y)

    private fun pairedContrasts(rows: List<EpisodeSummary>): List<Contrast> {
        val firstEpisodes = 0 until EARLY_EPISODES
        val lastEpisodes = (EPISODES_PER_CONDITION - LATE_EPISODES) until EPISODES_PER_CONDITION
        fun meanFor(seed: Long, condition: Condition, episodes: IntRange, value: (EpisodeSummary) -> Double): Double? {
            val selected = rows.filter {
                it.seed == seed && it.condition == condition && it.episode in episodes
            }
            return if (selected.size != episodes.count()) null else selected.map(value).average()
        }
        val metrics: List<Pair<String, (EpisodeSummary) -> Double>> = listOf(
            "progress" to EpisodeSummary::progress,
            "mean_approach_progress_per_step" to EpisodeSummary::meanApproachProgressPerStep,
            "positive_contact" to { row: EpisodeSummary -> if (row.terminal == "POSITIVE_CONTACT") 1.0 else 0.0 },
            "total_reward" to EpisodeSummary::totalReward,
            "probe_right_after" to EpisodeSummary::probeRightAfter,
        )
        val comparisons = listOf(
            Triple("TRAINABLE_CONTEXT_AND_NEURAL", Condition.TRAINABLE_CONTEXT_AND_NEURAL, Condition.FROZEN_CONTEXT_AND_NEURAL),
            Triple("TRAINABLE_CONTEXT_ONLY", Condition.TRAINABLE_CONTEXT_ONLY, Condition.FROZEN_CONTEXT_AND_NEURAL),
            Triple("NEURAL_INCREMENT", Condition.TRAINABLE_CONTEXT_AND_NEURAL, Condition.TRAINABLE_CONTEXT_ONLY),
        )
        val result = mutableListOf<Contrast>()
        metrics.forEach { (metric, value) ->
            comparisons.forEach { (name, left, right) ->
                val early = SEEDS.mapNotNull { seed ->
                    val l = meanFor(seed, left, firstEpisodes, value)
                    val r = meanFor(seed, right, firstEpisodes, value)
                    if (l == null || r == null) null else l - r
                }
                val late = SEEDS.mapNotNull { seed ->
                    val l = meanFor(seed, left, lastEpisodes, value)
                    val r = meanFor(seed, right, lastEpisodes, value)
                    if (l == null || r == null) null else l - r
                }
                if (early.isNotEmpty()) result += contrast(
                    "$metric/early", "$name", early,
                )
                if (late.isNotEmpty()) result += contrast(
                    "$metric/late", "$name", late,
                )
            }
        }
        Condition.entries.forEach { condition ->
            val learning = SEEDS.mapNotNull { seed ->
                val early = meanFor(seed, condition, firstEpisodes, EpisodeSummary::progress)
                val late = meanFor(seed, condition, lastEpisodes, EpisodeSummary::progress)
                if (early == null || late == null) null else late - early
            }
            if (learning.isNotEmpty()) result += contrast(
                "progress/late_minus_early", condition.name, learning,
            )
        }
        return result
    }

    private fun contrast(metric: String, comparison: String, values: List<Double>): Contrast {
        val mean = values.average()
        val sd = if (values.size < 2) 0.0 else kotlin.math.sqrt(
            values.sumOf { (it - mean) * (it - mean) } / (values.size - 1),
        )
        val critical = when (values.size) {
            1 -> 0.0
            2 -> 12.706
            3 -> 4.303
            4 -> 3.182
            5 -> 2.776
            6 -> 2.571
            7 -> 2.447
            else -> 2.365
        }
        val margin = critical * sd / kotlin.math.sqrt(values.size.toDouble())
        return Contrast(metric, comparison, values.size, mean, mean - margin, mean + margin)
    }

    private fun l1Delta(before: List<Double>, after: List<Double>): Double =
        before.zip(after).sumOf { (left, right) -> abs(right - left) }

    private fun writeStepHeader(writer: BufferedWriter) {
        writer.write(
            "seed,condition,episode,step,x,y,distance_before,distance_after,step_progress,action," +
                "reward,critic_value,td_error,p_left,p_right,p_up,p_down," +
                "assoc_left_hz,assoc_right_hz,assoc_up_hz,assoc_down_hz," +
                "motor_left_hz,motor_right_hz,motor_up_hz,motor_down_hz,sensory_spikes,path_length",
        )
        writer.newLine()
    }

    private companion object {
        const val DELTA_TIME_SECONDS = 0.001
        const val SPONTANEOUS_DRIVE_HZ = 2.0
        const val SENSORY_CURRENT_NANO_AMPS = 32.0
        const val MOTOR_RATE_SMOOTHING_SECONDS = 0.05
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
        const val TIMEOUT_PENALTY = -0.15
        const val SATURATION_RATE_HZ = 450.0
        const val BEACON_SENSORY_START = 64
        const val BEACON_SENSORY_END = 96
        const val MAX_STEPS = 1_600
        const val EPISODES_PER_CONDITION = 16
        const val EARLY_EPISODES = 4
        const val LATE_EPISODES = 4
        const val NETWORK_SEED_STRIDE = 101L
        const val ACTION_RANDOM_SALT = -7046029254386353131L
        const val ASSOCIATIVE_REFERENCE_HZ = 50.0
        const val MOTOR_REFERENCE_HZ = 500.0
        const val STEP_REPORT = "sensorimotor-beacon-policy-acquisition-steps.csv"
        const val EPISODE_REPORT = "sensorimotor-beacon-policy-acquisition-episodes.csv"
        const val CONTRAST_REPORT = "sensorimotor-beacon-policy-acquisition-contrasts.csv"
        val BEACON_POSITION = HabitatPoint(0.68, 0.5)
        val SEEDS = (98_301L..98_308L).toList()
    }
}
