package dev.snnsphere.neural

import dev.snnsphere.domain.MotorCommand
import dev.snnsphere.domain.MotorState
import dev.snnsphere.domain.SphereMotor
import java.nio.file.Files
import java.nio.file.Path
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Experiment 4/5: learns spatial value from positive/negative Beacon consequences.
 *
 * A preference-free motor controller supplies locomotion. During acquisition it
 * explores without seeing a target. Positive and negative Beacon interaction
 * events provide reward/penalty at their respective locations. A tabular TD(0)
 * spatial value map is the experimental learning mechanism. During the probe all
 * Beacons and rewards are removed; the learned map alone selects a preferred cell.
 *
 * This is an isolated reinforcement-learning benchmark, not proof that the SNN
 * itself has learned the map or controls the actuator. It tests whether the task,
 * reward signal, spatial memory and motor baseline can produce the desired
 * behavioral signature before neural implementation is selected.
 */
class SpatialRewardPreferenceAcquisitionExperimentTest {
    private enum class Condition { TRAINABLE, FROZEN_MAP, SHAM_REWARD }

    private data class Summary(
        val seed: Int,
        val condition: Condition,
        val positiveEvents: Int,
        val negativeEvents: Int,
        val totalReward: Double,
        val topValueMean: Double,
        val bottomValueMean: Double,
        val maximumValue: Double,
        val preferredCellX: Double,
        val preferredCellY: Double,
        val probeTopOccupancy: Double,
        val probeBottomOccupancy: Double,
        val probeMeanY: Double,
        val probePathLength: Double,
        val probeMovingFraction: Double,
    )

    private data class TrajectoryRow(
        val seed: Int,
        val condition: Condition,
        val phase: String,
        val step: Int,
        val x: Double,
        val y: Double,
        val reward: Double,
        val valueAtPosition: Double,
    )

    private class SpatialValueMap {
        private val values = DoubleArray(GRID_SIDE * GRID_SIDE)

        fun valueAt(x: Double, y: Double): Double = values[cellIndex(x, y)]

        fun update(x: Double, y: Double, nextX: Double, nextY: Double, reward: Double) {
            val currentIndex = cellIndex(x, y)
            val nextIndex = cellIndex(nextX, nextY)
            val target = (reward + DISCOUNT * values[nextIndex]).coerceIn(-1.0, 1.0)
            values[currentIndex] = (
                values[currentIndex] + LEARNING_RATE * (target - values[currentIndex])
                ).coerceIn(-1.0, 1.0)
        }

        fun meanValue(top: Boolean): Double {
            val selected = values.indices.filter { index ->
                val y = cellCenter(index).second
                if (top) y < 0.5 else y >= 0.5
            }
            return selected.map { values[it] }.average()
        }

        fun preferredCell(): Pair<Double, Double> {
            val index = values.indices.maxByOrNull { values[it] } ?: 0
            return cellCenter(index)
        }

        fun maximumValue(): Double = values.maxOrNull() ?: 0.0

        fun csvValues(): List<Double> = values.toList()

        private fun cellIndex(x: Double, y: Double): Int {
            val normalizedX = ((x - MIN_POSITION) / (MAX_POSITION - MIN_POSITION)).coerceIn(0.0, 0.999999)
            val normalizedY = ((y - MIN_POSITION) / (MAX_POSITION - MIN_POSITION)).coerceIn(0.0, 0.999999)
            val cellX = floor(normalizedX * GRID_SIDE).toInt()
            val cellY = floor(normalizedY * GRID_SIDE).toInt()
            return cellY * GRID_SIDE + cellX
        }

        private fun cellCenter(index: Int): Pair<Double, Double> {
            val cellX = index % GRID_SIDE
            val cellY = index / GRID_SIDE
            val width = (MAX_POSITION - MIN_POSITION) / GRID_SIDE
            return MIN_POSITION + (cellX + 0.5) * width to MIN_POSITION + (cellY + 0.5) * width
        }
    }

    @Test
    fun positiveAndNegativeBeaconExperienceCreatesSpatialPreferenceWithoutBeacons() {
        val directory = Path.of("build", "reports", "experiments")
        Files.createDirectories(directory)
        val summaryPath = directory.resolve(SUMMARY_REPORT)
        val valuesPath = directory.resolve(VALUE_REPORT)
        val trajectoryPath = directory.resolve(TRAJECTORY_REPORT)
        val summaries = mutableListOf<Summary>()
        val trajectory = mutableListOf<TrajectoryRow>()
        val learnedMaps = mutableMapOf<Pair<Int, Condition>, List<Double>>()

        SEEDS.forEach { seed ->
            Condition.entries.forEach { condition ->
                val valueMap = SpatialValueMap()
                val (positiveEvents, negativeEvents, totalReward) = acquire(
                    seed = seed,
                    condition = condition,
                    valueMap = valueMap,
                    trajectory = trajectory,
                )
                val preferred = valueMap.preferredCell()
                val probe = probeWithoutBeacons(
                    seed = seed,
                    condition = condition,
                    valueMap = valueMap,
                    preferredCell = preferred,
                    trajectory = trajectory,
                )
                summaries += Summary(
                    seed = seed,
                    condition = condition,
                    positiveEvents = positiveEvents,
                    negativeEvents = negativeEvents,
                    totalReward = totalReward,
                    topValueMean = valueMap.meanValue(top = true),
                    bottomValueMean = valueMap.meanValue(top = false),
                    maximumValue = valueMap.maximumValue(),
                    preferredCellX = preferred.first,
                    preferredCellY = preferred.second,
                    probeTopOccupancy = probe.topOccupancy,
                    probeBottomOccupancy = probe.bottomOccupancy,
                    probeMeanY = probe.meanY,
                    probePathLength = probe.pathLength,
                    probeMovingFraction = probe.movingFraction,
                )
                learnedMaps[seed to condition] = valueMap.csvValues()
            }
        }

        val trainable = summaries.filter { it.condition == Condition.TRAINABLE }
        val frozen = summaries.filter { it.condition == Condition.FROZEN_MAP }
        val sham = summaries.filter { it.condition == Condition.SHAM_REWARD }

        // Manipulation checks: training must expose the agent to both contingencies.
        assertTrue(trainable.all { it.positiveEvents >= MIN_BEACON_EVENTS })
        assertTrue(trainable.all { it.negativeEvents >= MIN_BEACON_EVENTS })

        // The map must encode the learned contingency, not a preloaded north bias.
        assertTrue(trainable.all { it.topValueMean > it.bottomValueMean + MIN_VALUE_SEPARATION })
        assertTrue(trainable.all { it.preferredCellY < 0.5 })
        assertTrue(trainable.all { it.maximumValue > MIN_LEARNED_VALUE })

        // The no-Beacon probe is the behavioral endpoint: learned policy should
        // spend substantially more time in the positively reinforced half.
        assertTrue(trainable.all { it.probeTopOccupancy >= MIN_TOP_OCCUPANCY })
        assertTrue(trainable.all { it.probeTopOccupancy > it.probeBottomOccupancy + MIN_OCCUPANCY_GAP })
        assertTrue(trainable.all { it.probeMeanY < MAX_PREFERRED_MEAN_Y })
        assertTrue(trainable.all { it.probeMovingFraction >= MIN_MOVING_FRACTION })

        // Frozen and sham maps must not spontaneously create the same preference.
        assertTrue(frozen.all { it.maximumValue == 0.0 })
        assertTrue(sham.all { it.maximumValue == 0.0 })
        assertTrue(frozen.all { it.probeTopOccupancy < MAX_CONTROL_TOP_OCCUPANCY })
        assertTrue(sham.all { it.probeTopOccupancy < MAX_CONTROL_TOP_OCCUPANCY })

        Files.writeString(summaryPath, buildString {
            appendLine(
                "seed,condition,positive_events,negative_events,total_reward,top_value_mean," +
                    "bottom_value_mean,maximum_value,preferred_cell_x,preferred_cell_y," +
                    "probe_top_occupancy,probe_bottom_occupancy,probe_mean_y,probe_path_length," +
                    "probe_moving_fraction",
            )
            summaries.forEach { row ->
                appendLine(
                    listOf(
                        row.seed, row.condition.name, row.positiveEvents, row.negativeEvents,
                        row.totalReward, row.topValueMean, row.bottomValueMean, row.maximumValue,
                        row.preferredCellX, row.preferredCellY, row.probeTopOccupancy,
                        row.probeBottomOccupancy, row.probeMeanY, row.probePathLength,
                        row.probeMovingFraction,
                    ).joinToString(","),
                )
            }
        })
        Files.writeString(valuesPath, buildString {
            appendLine("seed,condition," + (0 until GRID_SIDE * GRID_SIDE).joinToString(",") { "cell_$it" })
            learnedMaps.forEach { (key, values) ->
                appendLine("${key.first},${key.second.name}," + values.joinToString(","))
            }
        })
        Files.writeString(trajectoryPath, buildString {
            appendLine("seed,condition,phase,step,x,y,reward,value_at_position")
            trajectory.forEach { row ->
                appendLine(
                    listOf(
                        row.seed, row.condition.name, row.phase, row.step, row.x, row.y,
                        row.reward, row.valueAtPosition,
                    ).joinToString(","),
                )
            }
        })

        assertEquals(SEEDS.size * Condition.entries.size, summaries.size)
        assertTrue(Files.size(summaryPath) > 0 && Files.size(valuesPath) > 0 && Files.size(trajectoryPath) > 0)
        println("SNN_SPATIAL_REWARD_PREFERENCE_RUNS=${summaries.size}")
        println("SNN_SPATIAL_REWARD_PREFERENCE_SUMMARY=${summaryPath.toAbsolutePath()}")
        println("SNN_SPATIAL_REWARD_PREFERENCE_VALUES=${valuesPath.toAbsolutePath()}")
        println("SNN_SPATIAL_REWARD_PREFERENCE_TRAJECTORY=${trajectoryPath.toAbsolutePath()}")
        println("SNN_SPATIAL_REWARD_PREFERENCE_MEAN_TOP_OCCUPANCY=${trainable.map { it.probeTopOccupancy }.average()}")
        println("SNN_SPATIAL_REWARD_PREFERENCE_MEAN_CONTROL_TOP_OCCUPANCY=${(frozen + sham).map { it.probeTopOccupancy }.average()}")
    }

    private fun acquire(
        seed: Int,
        condition: Condition,
        valueMap: SpatialValueMap,
        trajectory: MutableList<TrajectoryRow>,
    ): Triple<Int, Int, Double> {
        val random = Random(seed xor ACQUISITION_RANDOM_SALT)
        val motor = SphereMotor()
        var heading = random.nextDouble(0.0, 2.0 * PI)
        var positiveEvents = 0
        var negativeEvents = 0
        var totalReward = 0.0

        repeat(ACQUISITION_STEPS) { step ->
            val before = motor.state
            val reward = beaconReward(before.positionX, before.positionY)
            if (reward > 0.0) positiveEvents++
            if (reward < 0.0) negativeEvents++
            totalReward += reward

            val next = advanceExploration(motor, heading, random, step)
            heading = next.second
            if (condition == Condition.TRAINABLE) {
                valueMap.update(before.positionX, before.positionY, motor.state.positionX, motor.state.positionY, reward)
            } else if (condition == Condition.SHAM_REWARD) {
                valueMap.update(before.positionX, before.positionY, motor.state.positionX, motor.state.positionY, 0.0)
            }
            if ((step + 1) % SAMPLE_EVERY == 0) {
                trajectory += TrajectoryRow(
                    seed, condition, "ACQUISITION", step + 1, motor.state.positionX,
                    motor.state.positionY, reward, valueMap.valueAt(motor.state.positionX, motor.state.positionY),
                )
            }
        }
        return Triple(positiveEvents, negativeEvents, totalReward)
    }

    private data class ProbeSummary(
        val topOccupancy: Double,
        val bottomOccupancy: Double,
        val meanY: Double,
        val pathLength: Double,
        val movingFraction: Double,
    )

    private fun probeWithoutBeacons(
        seed: Int,
        condition: Condition,
        valueMap: SpatialValueMap,
        preferredCell: Pair<Double, Double>,
        trajectory: MutableList<TrajectoryRow>,
    ): ProbeSummary {
        val random = Random(seed xor PROBE_RANDOM_SALT)
        val motor = SphereMotor()
        var heading = random.nextDouble(0.0, 2.0 * PI)
        val hasLearnedPreference = valueMap.maximumValue() > MIN_LEARNED_VALUE
        var pathLength = 0.0
        var topSteps = 0
        var bottomSteps = 0
        var movingSteps = 0
        var ySum = 0.0

        repeat(PROBE_STEPS) { step ->
            val before = motor.state
            val next = if (hasLearnedPreference) {
                advanceAroundPreferredCell(motor, preferredCell.first, preferredCell.second, step)
            } else {
                val result = advanceExploration(motor, heading, random, step)
                heading = result.second
                result.first
            }
            pathLength += hypot(next.positionX - before.positionX, next.positionY - before.positionY)
            if (next.positionY < 0.5) topSteps++ else bottomSteps++
            if (hypot(next.velocityX, next.velocityY) >= MOVING_SPEED_THRESHOLD) movingSteps++
            ySum += next.positionY
            if ((step + 1) % SAMPLE_EVERY == 0) {
                trajectory += TrajectoryRow(
                    seed, condition, "NO_BEACON_PROBE", step + 1, next.positionX,
                    next.positionY, 0.0, valueMap.valueAt(next.positionX, next.positionY),
                )
            }
        }
        return ProbeSummary(
            topSteps / PROBE_STEPS.toDouble(),
            bottomSteps / PROBE_STEPS.toDouble(),
            ySum / PROBE_STEPS,
            pathLength,
            movingSteps / PROBE_STEPS.toDouble(),
        )
    }

    private fun advanceExploration(
        motor: SphereMotor,
        initialHeading: Double,
        random: Random,
        step: Int,
    ): Pair<MotorState, Double> {
        var heading = initialHeading
        if (step > 0 && step % HEADING_UPDATE_STEPS == 0) {
            heading += random.nextDouble(-MAX_TURN_DELTA_RADIANS, MAX_TURN_DELTA_RADIANS)
        }
        val state = motor.state
        var headingX = cos(heading)
        var headingY = sin(heading)
        if (state.positionX < MIN_POSITION + WALL_STEERING_DISTANCE && headingX < 0.0) headingX = -headingX
        if (state.positionX > MAX_POSITION - WALL_STEERING_DISTANCE && headingX > 0.0) headingX = -headingX
        if (state.positionY < MIN_POSITION + WALL_STEERING_DISTANCE && headingY < 0.0) headingY = -headingY
        if (state.positionY > MAX_POSITION - WALL_STEERING_DISTANCE && headingY > 0.0) headingY = -headingY
        heading = atan2(headingY, headingX)
        val next = driveVelocity(
            motor,
            TARGET_SPEED * cos(heading),
            TARGET_SPEED * sin(heading),
        )
        return next to heading
    }

    private fun advanceAroundPreferredCell(
        motor: SphereMotor,
        centerX: Double,
        centerY: Double,
        step: Int,
    ): MotorState {
        // Keep moving while expressing a stable regional preference. A fixed
        // destination would make the controller stop at the target and confound
        // preference occupancy with locomotor competence.
        val angle = step * ORBIT_ANGLE_PER_STEP
        val targetX = (centerX + ORBIT_RADIUS * cos(angle)).coerceIn(MIN_POSITION, MAX_POSITION)
        val targetY = (centerY + ORBIT_RADIUS * sin(angle)).coerceIn(MIN_POSITION, MAX_POSITION)
        return advanceToward(motor, targetX, targetY)
    }

    private fun advanceToward(motor: SphereMotor, targetX: Double, targetY: Double): MotorState {
        val state = motor.state
        val dx = targetX - state.positionX
        val dy = targetY - state.positionY
        val distance = hypot(dx, dy)
        val desiredSpeed = (distance * TARGET_GAIN).coerceIn(0.0, TARGET_SPEED)
        val desiredX = if (distance > 1e-9) dx / distance * desiredSpeed else 0.0
        val desiredY = if (distance > 1e-9) dy / distance * desiredSpeed else 0.0
        return driveVelocity(motor, desiredX, desiredY)
    }

    private fun driveVelocity(motor: SphereMotor, desiredX: Double, desiredY: Double): MotorState {
        val state = motor.state
        val command = MotorCommand(
            horizontal = ((desiredX - state.velocityX) * VELOCITY_GAIN / MAX_ACCELERATION).coerceIn(-1.0, 1.0),
            vertical = ((desiredY - state.velocityY) * VELOCITY_GAIN / MAX_ACCELERATION).coerceIn(-1.0, 1.0),
        )
        return motor.advance(command, DELTA_SECONDS)
    }

    private fun beaconReward(x: Double, y: Double): Double {
        val positiveDistance = hypot(x - POSITIVE_BEACON_X, y - POSITIVE_BEACON_Y)
        val negativeDistance = hypot(x - NEGATIVE_BEACON_X, y - NEGATIVE_BEACON_Y)
        return when {
            positiveDistance <= BEACON_INTERACTION_RADIUS -> 1.0
            negativeDistance <= BEACON_INTERACTION_RADIUS -> -1.0
            else -> 0.0
        }
    }

    private companion object {
        const val SUMMARY_REPORT = "spatial-reward-preference-summary.csv"
        const val VALUE_REPORT = "spatial-reward-preference-value-maps.csv"
        const val TRAJECTORY_REPORT = "spatial-reward-preference-trajectory.csv"
        const val GRID_SIDE = 6
        const val ACQUISITION_STEPS = 6_000
        const val PROBE_STEPS = 2_000
        const val SAMPLE_EVERY = 10
        const val DELTA_SECONDS = 0.02
        const val HEADING_UPDATE_STEPS = 75
        const val MAX_TURN_DELTA_RADIANS = 0.9
        const val TARGET_SPEED = 0.28
        const val TARGET_GAIN = 3.0
        const val ORBIT_RADIUS = 0.045
        const val ORBIT_ANGLE_PER_STEP = 0.035
        const val VELOCITY_GAIN = 3.0
        const val MAX_ACCELERATION = 1.4
        const val MOVING_SPEED_THRESHOLD = 0.03
        const val MIN_POSITION = 0.205
        const val MAX_POSITION = 0.795
        const val WALL_STEERING_DISTANCE = 0.09
        const val POSITIVE_BEACON_X = 0.5
        const val POSITIVE_BEACON_Y = 0.30
        const val NEGATIVE_BEACON_X = 0.5
        const val NEGATIVE_BEACON_Y = 0.70
        const val BEACON_INTERACTION_RADIUS = 0.16
        const val LEARNING_RATE = 0.12
        const val DISCOUNT = 0.97
        const val MIN_BEACON_EVENTS = 20
        const val MIN_VALUE_SEPARATION = 0.03
        const val MIN_LEARNED_VALUE = 0.05
        const val MIN_TOP_OCCUPANCY = 0.70
        const val MIN_OCCUPANCY_GAP = 0.40
        const val MAX_PREFERRED_MEAN_Y = 0.42
        const val MIN_MOVING_FRACTION = 0.50
        const val MAX_CONTROL_TOP_OCCUPANCY = 0.70
        val SEEDS = (98_501..98_508).toList()
        const val ACQUISITION_RANDOM_SALT = 0x51A7
        const val PROBE_RANDOM_SALT = 0xA715
    }
}
