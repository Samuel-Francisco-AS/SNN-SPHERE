package dev.snnsphere.neural

import dev.snnsphere.domain.MotorCommand
import dev.snnsphere.domain.MotorState
import dev.snnsphere.domain.SphereMotor
import java.nio.file.Files
import java.nio.file.Path
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Experiment 5/5: spatial preference reversal and persistence across disk-backed sessions.
 *
 * A tabular TD(0) map is acquired under upper-positive/lower-negative contingencies,
 * serialized to disk, and restored into a fresh map object for a no-Beacon retention
 * probe. A later session reverses the contingencies. The trainable condition updates
 * the restored map; the frozen-reversal control receives identical exposure but cannot
 * update. The resulting map is serialized again and restored into another fresh
 * object for a final no-Beacon probe.
 *
 * This is an external behavioral/RL benchmark. It does not demonstrate SNN learning,
 * synaptic plasticity, or Android Runtime integration.
 */
class SpatialRewardPreferenceReversalPersistenceExperimentTest {
    private enum class Condition { TRAINABLE_REVERSAL, FROZEN_DURING_REVERSAL }

    private data class Probe(
        val upperOccupancy: Double,
        val lowerOccupancy: Double,
        val meanY: Double,
        val pathLength: Double,
        val movingFraction: Double,
    )

    private data class RunSummary(
        val seed: Int,
        val condition: Condition,
        val initialPositiveEvents: Int,
        val initialNegativeEvents: Int,
        val initialTopValueMean: Double,
        val initialBottomValueMean: Double,
        val initialMaximumValue: Double,
        val initialPreferredY: Double,
        val restoredInitialSnapshotExact: Boolean,
        val initialRetentionUpperOccupancy: Double,
        val initialRetentionLowerOccupancy: Double,
        val initialRetentionMeanY: Double,
        val initialRetentionMovingFraction: Double,
        val reversalPositiveEvents: Int,
        val reversalNegativeEvents: Int,
        val reversalTotalReward: Double,
        val finalTopValueMean: Double,
        val finalBottomValueMean: Double,
        val finalMaximumValue: Double,
        val finalPreferredY: Double,
        val restoredFinalSnapshotExact: Boolean,
        val finalRetentionUpperOccupancy: Double,
        val finalRetentionLowerOccupancy: Double,
        val finalRetentionMeanY: Double,
        val finalRetentionPathLength: Double,
        val finalRetentionMovingFraction: Double,
        val mapChangedDuringReversal: Boolean,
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

        fun update(x: Double, y: Double, nextX: Double, nextY: Double, reward: Double) {
            val current = cellIndex(x, y)
            val next = cellIndex(nextX, nextY)
            val target = (reward + DISCOUNT * values[next]).coerceIn(-1.0, 1.0)
            values[current] = (values[current] + LEARNING_RATE * (target - values[current]))
                .coerceIn(-1.0, 1.0)
        }

        fun meanValue(upper: Boolean): Double {
            val selected = values.indices.filter { index ->
                val centerY = cellCenter(index).second
                if (upper) centerY < 0.5 else centerY >= 0.5
            }
            return selected.map { values[it] }.average()
        }

        fun maximumValue(): Double = values.maxOrNull() ?: 0.0

        fun preferredCell(): Pair<Double, Double> {
            val index = values.indices.maxByOrNull { values[it] } ?: 0
            return cellCenter(index)
        }

        fun snapshotValues(): List<Double> = values.toList()

        fun writeSnapshot(path: Path) {
            Files.createDirectories(path.parent)
            Files.writeString(
                path,
                SNAPSHOT_MAGIC + "\n" + values.joinToString(",") + "\n",
            )
        }

        fun loadSnapshot(path: Path) {
            val lines = Files.readAllLines(path)
            require(lines.size == 2 && lines[0] == SNAPSHOT_MAGIC) { "Invalid spatial-map snapshot header" }
            val restored = lines[1].split(",").map(String::toDouble)
            require(restored.size == values.size) { "Invalid spatial-map snapshot dimension" }
            require(restored.all { it.isFinite() && it in -1.0..1.0 }) { "Invalid spatial-map value" }
            restored.forEachIndexed { index, value -> values[index] = value }
        }

        private fun cellIndex(x: Double, y: Double): Int {
            val nx = ((x - MIN_POSITION) / (MAX_POSITION - MIN_POSITION)).coerceIn(0.0, 0.999999)
            val ny = ((y - MIN_POSITION) / (MAX_POSITION - MIN_POSITION)).coerceIn(0.0, 0.999999)
            return floor(ny * GRID_SIDE).toInt() * GRID_SIDE + floor(nx * GRID_SIDE).toInt()
        }

        private fun cellCenter(index: Int): Pair<Double, Double> {
            val cellX = index % GRID_SIDE
            val cellY = index / GRID_SIDE
            val width = (MAX_POSITION - MIN_POSITION) / GRID_SIDE
            return MIN_POSITION + (cellX + 0.5) * width to MIN_POSITION + (cellY + 0.5) * width
        }
    }

    @Test
    fun spatialPreferencePersistsAcrossDiskRestoreAndReversesWithNewContingencies() {
        val output = Path.of("build", "reports", "experiments")
        val snapshotDirectory = output.resolve(SNAPSHOT_DIRECTORY)
        Files.createDirectories(output)
        Files.createDirectories(snapshotDirectory)

        val summaries = mutableListOf<RunSummary>()
        val maps = mutableListOf<String>()
        val trajectories = mutableListOf<TrajectoryRow>()

        SEEDS.forEach { seed ->
            Condition.entries.forEach { condition ->
                val initialMap = SpatialValueMap()
                val initial = acquire(
                    seed, condition, initialMap, reverse = false, phase = "INITIAL_ACQUISITION",
                    updateMap = true, trajectory = trajectories,
                )
                val initialValues = initialMap.snapshotValues()
                val initialPreferred = initialMap.preferredCell()
                val initialSnapshot = snapshotDirectory.resolve("${seed}-${condition.name}-initial.snapshot")
                initialMap.writeSnapshot(initialSnapshot)

                // Session B: fresh object, disk restore, fresh body, no Beacon or reward.
                val restoredInitial = SpatialValueMap().also { it.loadSnapshot(initialSnapshot) }
                val initialRestoreExact = initialValues == restoredInitial.snapshotValues()
                assertTrue(initialRestoreExact, "Initial snapshot restore changed values for $seed/$condition")
                val firstProbe = probeWithoutBeacons(
                    seed, condition, restoredInitial, "INITIAL_RESTORED_PROBE", trajectories,
                )

                // Session C: fresh object restored from disk; contingencies are inverted.
                val reversalMap = SpatialValueMap().also { it.loadSnapshot(initialSnapshot) }
                val reversal = acquire(
                    seed, condition, reversalMap, reverse = true, phase = "REVERSAL_ACQUISITION",
                    updateMap = condition == Condition.TRAINABLE_REVERSAL, trajectory = trajectories,
                )
                val finalValues = reversalMap.snapshotValues()
                val finalPreferred = reversalMap.preferredCell()
                val finalSnapshot = snapshotDirectory.resolve("${seed}-${condition.name}-reversed.snapshot")
                reversalMap.writeSnapshot(finalSnapshot)

                // Session D: another fresh object, restored from the final disk snapshot.
                val restoredFinal = SpatialValueMap().also { it.loadSnapshot(finalSnapshot) }
                val finalRestoreExact = finalValues == restoredFinal.snapshotValues()
                assertTrue(finalRestoreExact, "Reversed snapshot restore changed values for $seed/$condition")
                val finalProbe = probeWithoutBeacons(
                    seed, condition, restoredFinal, "REVERSED_RESTORED_PROBE", trajectories,
                )

                summaries += RunSummary(
                    seed = seed,
                    condition = condition,
                    initialPositiveEvents = initial.positiveEvents,
                    initialNegativeEvents = initial.negativeEvents,
                    initialTopValueMean = initialMap.meanValue(upper = true),
                    initialBottomValueMean = initialMap.meanValue(upper = false),
                    initialMaximumValue = initialMap.maximumValue(),
                    initialPreferredY = initialPreferred.second,
                    restoredInitialSnapshotExact = initialRestoreExact,
                    initialRetentionUpperOccupancy = firstProbe.upperOccupancy,
                    initialRetentionLowerOccupancy = firstProbe.lowerOccupancy,
                    initialRetentionMeanY = firstProbe.meanY,
                    initialRetentionMovingFraction = firstProbe.movingFraction,
                    reversalPositiveEvents = reversal.positiveEvents,
                    reversalNegativeEvents = reversal.negativeEvents,
                    reversalTotalReward = reversal.totalReward,
                    finalTopValueMean = reversalMap.meanValue(upper = true),
                    finalBottomValueMean = reversalMap.meanValue(upper = false),
                    finalMaximumValue = reversalMap.maximumValue(),
                    finalPreferredY = finalPreferred.second,
                    restoredFinalSnapshotExact = finalRestoreExact,
                    finalRetentionUpperOccupancy = finalProbe.upperOccupancy,
                    finalRetentionLowerOccupancy = finalProbe.lowerOccupancy,
                    finalRetentionMeanY = finalProbe.meanY,
                    finalRetentionPathLength = finalProbe.pathLength,
                    finalRetentionMovingFraction = finalProbe.movingFraction,
                    mapChangedDuringReversal = initialValues != finalValues,
                )

                maps += "${seed},${condition.name},AFTER_INITIAL_ACQUISITION," +
                    initialValues.joinToString(",")
                maps += "${seed},${condition.name},AFTER_REVERSAL," + finalValues.joinToString(",")
            }
        }

        // Persist all observations before applying acceptance criteria, so a failed
        // criterion still leaves complete diagnostic reports for analysis.
        writeReports(output, summaries, maps, trajectories)

        val trainable = summaries.filter { it.condition == Condition.TRAINABLE_REVERSAL }
        val frozen = summaries.filter { it.condition == Condition.FROZEN_DURING_REVERSAL }

        // Acquisition and disk persistence must be valid before interpreting reversal.
        assertTrue(summaries.all { it.initialPositiveEvents >= MIN_EVENTS })
        assertTrue(summaries.all { it.initialNegativeEvents >= MIN_EVENTS })
        assertTrue(summaries.all { it.initialTopValueMean > it.initialBottomValueMean + MIN_VALUE_GAP })
        assertTrue(summaries.all { it.initialPreferredY < 0.5 })
        assertTrue(summaries.all { it.initialMaximumValue > MIN_VALUE })
        assertTrue(summaries.all { it.restoredInitialSnapshotExact })
        assertTrue(summaries.all { it.initialRetentionUpperOccupancy >= MIN_PREFERRED_OCCUPANCY })
        assertTrue(summaries.all { it.initialRetentionUpperOccupancy >
            it.initialRetentionLowerOccupancy + MIN_OCCUPANCY_GAP })
        assertTrue(summaries.all { it.initialRetentionMovingFraction >= MIN_MOVING_FRACTION })

        // Reversal exposure must include both new positive and negative consequences.
        assertTrue(summaries.all { it.reversalPositiveEvents >= MIN_EVENTS })
        assertTrue(summaries.all { it.reversalNegativeEvents >= MIN_EVENTS })

        // Trainable map should now value the lower half and express that preference
        // after a second disk write + restore into a fresh map object.
        assertTrue(trainable.all { it.finalBottomValueMean > it.finalTopValueMean + MIN_VALUE_GAP })
        assertTrue(trainable.all { it.finalPreferredY >= 0.5 })
        assertTrue(trainable.all { it.finalMaximumValue > MIN_VALUE })
        assertTrue(trainable.all { it.finalRetentionLowerOccupancy >= MIN_PREFERRED_OCCUPANCY })
        assertTrue(trainable.all { it.finalRetentionLowerOccupancy >
            it.finalRetentionUpperOccupancy + MIN_OCCUPANCY_GAP })
        assertTrue(trainable.all { it.finalRetentionMeanY > MAX_REVERSED_MEAN_Y })
        assertTrue(trainable.all { it.finalRetentionMovingFraction >= MIN_MOVING_FRACTION })
        assertTrue(trainable.all { it.mapChangedDuringReversal && it.restoredFinalSnapshotExact })

        // Frozen control must retain the original upper preference despite identical
        // reversed exposure; this distinguishes adaptation from mere drift.
        assertTrue(frozen.all { it.finalTopValueMean > it.finalBottomValueMean + MIN_VALUE_GAP })
        assertTrue(frozen.all { it.finalPreferredY < 0.5 })
        assertTrue(frozen.all { !it.mapChangedDuringReversal })
        assertTrue(frozen.all { it.finalRetentionUpperOccupancy >= MIN_PREFERRED_OCCUPANCY })
        assertTrue(frozen.all { it.finalRetentionUpperOccupancy >
            it.finalRetentionLowerOccupancy + MIN_OCCUPANCY_GAP })

        assertEquals(SEEDS.size * Condition.entries.size, summaries.size)
        println("SNN_SPATIAL_REVERSAL_RUNS=${summaries.size}")
        println("SNN_SPATIAL_REVERSAL_SUMMARY=${output.resolve(SUMMARY_REPORT).toAbsolutePath()}")
        println("SNN_SPATIAL_REVERSAL_MAPS=${output.resolve(MAP_REPORT).toAbsolutePath()}")
        println("SNN_SPATIAL_REVERSAL_TRAJECTORY=${output.resolve(TRAJECTORY_REPORT).toAbsolutePath()}")
        println("SNN_SPATIAL_REVERSAL_SNAPSHOTS=${snapshotDirectory.toAbsolutePath()}")
        println("SNN_SPATIAL_REVERSAL_MEAN_FINAL_LOWER_OCCUPANCY=${trainable.map { it.finalRetentionLowerOccupancy }.average()}")
        println("SNN_SPATIAL_REVERSAL_MEAN_FROZEN_UPPER_OCCUPANCY=${frozen.map { it.finalRetentionUpperOccupancy }.average()}")
    }

    private data class Acquisition(
        val positiveEvents: Int,
        val negativeEvents: Int,
        val totalReward: Double,
    )

    private fun acquire(
        seed: Int,
        condition: Condition,
        map: SpatialValueMap,
        reverse: Boolean,
        phase: String,
        updateMap: Boolean,
        trajectory: MutableList<TrajectoryRow>,
    ): Acquisition {
        val random = Random(seed xor (if (reverse) REVERSAL_RANDOM_SALT else ACQUISITION_RANDOM_SALT))
        val motor = SphereMotor()
        var heading = random.nextDouble(0.0, 2.0 * PI)
        var positive = 0
        var negative = 0
        var total = 0.0

        repeat(ACQUISITION_STEPS) { step ->
            val before = motor.state
            val baseReward = initialReward(before.positionX, before.positionY)
            val reward = if (reverse) -baseReward else baseReward
            if (reward > 0.0) positive++
            if (reward < 0.0) negative++
            total += reward

            val next = advanceExploration(motor, heading, random, step)
            heading = next.second
            if (updateMap) {
                map.update(
                    before.positionX, before.positionY,
                    motor.state.positionX, motor.state.positionY, reward,
                )
            }
            if ((step + 1) % SAMPLE_EVERY == 0) {
                trajectory += TrajectoryRow(
                    seed, condition, phase, step + 1, motor.state.positionX,
                    motor.state.positionY, reward, map.valueAtForReport(motor.state.positionX, motor.state.positionY),
                )
            }
        }
        return Acquisition(positive, negative, total)
    }

    private fun probeWithoutBeacons(
        seed: Int,
        condition: Condition,
        map: SpatialValueMap,
        phase: String,
        trajectory: MutableList<TrajectoryRow>,
    ): Probe {
        val preferred = map.preferredCell()
        val motor = SphereMotor()
        var pathLength = 0.0
        var upper = 0
        var lower = 0
        var moving = 0
        var ySum = 0.0

        repeat(PROBE_STEPS) { step ->
            val before = motor.state
            val next = advanceAroundPreferredCell(motor, preferred.first, preferred.second, step)
            pathLength += hypot(next.positionX - before.positionX, next.positionY - before.positionY)
            if (next.positionY < 0.5) upper++ else lower++
            if (hypot(next.velocityX, next.velocityY) >= MOVING_THRESHOLD) moving++
            ySum += next.positionY
            if ((step + 1) % SAMPLE_EVERY == 0) {
                trajectory += TrajectoryRow(
                    seed, condition, phase, step + 1, next.positionX, next.positionY,
                    0.0, map.valueAtForReport(next.positionX, next.positionY),
                )
            }
        }
        return Probe(
            upper / PROBE_STEPS.toDouble(),
            lower / PROBE_STEPS.toDouble(),
            ySum / PROBE_STEPS,
            pathLength,
            moving / PROBE_STEPS.toDouble(),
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
            heading += random.nextDouble(-MAX_TURN_RADIANS, MAX_TURN_RADIANS)
        }
        val state = motor.state
        var hx = cos(heading)
        var hy = sin(heading)
        if (state.positionX < MIN_POSITION + WALL_DISTANCE && hx < 0.0) hx = -hx
        if (state.positionX > MAX_POSITION - WALL_DISTANCE && hx > 0.0) hx = -hx
        if (state.positionY < MIN_POSITION + WALL_DISTANCE && hy < 0.0) hy = -hy
        if (state.positionY > MAX_POSITION - WALL_DISTANCE && hy > 0.0) hy = -hy
        heading = atan2(hy, hx)
        val next = driveVelocity(motor, TARGET_SPEED * cos(heading), TARGET_SPEED * sin(heading))
        return next to heading
    }

    private fun advanceAroundPreferredCell(
        motor: SphereMotor,
        centerX: Double,
        centerY: Double,
        step: Int,
    ): MotorState {
        val angle = step * ORBIT_ANGLE_PER_STEP
        val x = (centerX + ORBIT_RADIUS * cos(angle)).coerceIn(MIN_POSITION, MAX_POSITION)
        val y = (centerY + ORBIT_RADIUS * sin(angle)).coerceIn(MIN_POSITION, MAX_POSITION)
        return advanceToward(motor, x, y)
    }

    private fun advanceToward(motor: SphereMotor, targetX: Double, targetY: Double): MotorState {
        val state = motor.state
        val dx = targetX - state.positionX
        val dy = targetY - state.positionY
        val distance = hypot(dx, dy)
        val speed = (distance * TARGET_GAIN).coerceIn(0.0, TARGET_SPEED)
        val vx = if (distance > 1e-9) dx / distance * speed else 0.0
        val vy = if (distance > 1e-9) dy / distance * speed else 0.0
        return driveVelocity(motor, vx, vy)
    }

    private fun driveVelocity(motor: SphereMotor, desiredX: Double, desiredY: Double): MotorState {
        val state = motor.state
        val command = MotorCommand(
            horizontal = ((desiredX - state.velocityX) * VELOCITY_GAIN / MAX_ACCELERATION).coerceIn(-1.0, 1.0),
            vertical = ((desiredY - state.velocityY) * VELOCITY_GAIN / MAX_ACCELERATION).coerceIn(-1.0, 1.0),
        )
        return motor.advance(command, DELTA_SECONDS)
    }

    private fun initialReward(x: Double, y: Double): Double {
        val upperDistance = hypot(x - BEACON_X, y - UPPER_BEACON_Y)
        val lowerDistance = hypot(x - BEACON_X, y - LOWER_BEACON_Y)
        return when {
            upperDistance <= INTERACTION_RADIUS -> 1.0
            lowerDistance <= INTERACTION_RADIUS -> -1.0
            else -> 0.0
        }
    }

    private fun SpatialValueMap.valueAtForReport(x: Double, y: Double): Double {
        val indexX = floor(((x - MIN_POSITION) / (MAX_POSITION - MIN_POSITION)).coerceIn(0.0, 0.999999) * GRID_SIDE).toInt()
        val indexY = floor(((y - MIN_POSITION) / (MAX_POSITION - MIN_POSITION)).coerceIn(0.0, 0.999999) * GRID_SIDE).toInt()
        return snapshotValues()[indexY * GRID_SIDE + indexX]
    }

    private fun writeReports(
        output: Path,
        summaries: List<RunSummary>,
        maps: List<String>,
        trajectory: List<TrajectoryRow>,
    ) {
        Files.writeString(output.resolve(SUMMARY_REPORT), buildString {
            appendLine(
                "seed,condition,initial_positive_events,initial_negative_events,initial_top_value_mean," +
                    "initial_bottom_value_mean,initial_maximum_value,initial_preferred_y,initial_snapshot_restore_exact," +
                    "initial_retention_upper_occupancy,initial_retention_lower_occupancy,initial_retention_mean_y," +
                    "initial_retention_moving_fraction,reversal_positive_events,reversal_negative_events,reversal_total_reward," +
                    "final_top_value_mean,final_bottom_value_mean,final_maximum_value,final_preferred_y," +
                    "final_snapshot_restore_exact,final_retention_upper_occupancy,final_retention_lower_occupancy," +
                    "final_retention_mean_y,final_retention_path_length,final_retention_moving_fraction,map_changed_during_reversal",
            )
            summaries.forEach { row ->
                appendLine(
                    listOf(
                        row.seed, row.condition.name, row.initialPositiveEvents, row.initialNegativeEvents,
                        row.initialTopValueMean, row.initialBottomValueMean, row.initialMaximumValue,
                        row.initialPreferredY, row.restoredInitialSnapshotExact,
                        row.initialRetentionUpperOccupancy, row.initialRetentionLowerOccupancy,
                        row.initialRetentionMeanY, row.initialRetentionMovingFraction,
                        row.reversalPositiveEvents, row.reversalNegativeEvents, row.reversalTotalReward,
                        row.finalTopValueMean, row.finalBottomValueMean, row.finalMaximumValue,
                        row.finalPreferredY, row.restoredFinalSnapshotExact,
                        row.finalRetentionUpperOccupancy, row.finalRetentionLowerOccupancy,
                        row.finalRetentionMeanY, row.finalRetentionPathLength,
                        row.finalRetentionMovingFraction, row.mapChangedDuringReversal,
                    ).joinToString(","),
                )
            }
        })
        Files.writeString(output.resolve(MAP_REPORT), buildString {
            appendLine("seed,condition,phase," + (0 until GRID_SIDE * GRID_SIDE).joinToString(",") { "cell_$it" })
            maps.forEach { appendLine(it) }
        })
        Files.writeString(output.resolve(TRAJECTORY_REPORT), buildString {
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
    }

    private companion object {
        const val SUMMARY_REPORT = "spatial-reward-reversal-persistence-summary.csv"
        const val MAP_REPORT = "spatial-reward-reversal-persistence-maps.csv"
        const val TRAJECTORY_REPORT = "spatial-reward-reversal-persistence-trajectory.csv"
        const val SNAPSHOT_DIRECTORY = "spatial-reward-reversal-persistence-snapshots"
        const val SNAPSHOT_MAGIC = "SPHERE_SPATIAL_VALUE_MAP_V1"
        const val GRID_SIDE = 6
        const val ACQUISITION_STEPS = 6_000
        const val PROBE_STEPS = 2_000
        const val SAMPLE_EVERY = 10
        const val DELTA_SECONDS = 0.02
        const val HEADING_UPDATE_STEPS = 75
        const val MAX_TURN_RADIANS = 0.9
        const val TARGET_SPEED = 0.28
        const val TARGET_GAIN = 3.0
        const val ORBIT_RADIUS = 0.045
        const val ORBIT_ANGLE_PER_STEP = 0.035
        const val VELOCITY_GAIN = 3.0
        const val MAX_ACCELERATION = 1.4
        const val MOVING_THRESHOLD = 0.03
        const val MIN_POSITION = 0.205
        const val MAX_POSITION = 0.795
        const val WALL_DISTANCE = 0.09
        const val BEACON_X = 0.5
        const val UPPER_BEACON_Y = 0.30
        const val LOWER_BEACON_Y = 0.70
        const val INTERACTION_RADIUS = 0.16
        const val LEARNING_RATE = 0.12
        const val DISCOUNT = 0.97
        const val MIN_EVENTS = 20
        const val MIN_VALUE_GAP = 0.03
        const val MIN_VALUE = 0.05
        const val MIN_PREFERRED_OCCUPANCY = 0.70
        const val MIN_OCCUPANCY_GAP = 0.40
        const val MAX_REVERSED_MEAN_Y = 0.58
        const val MIN_MOVING_FRACTION = 0.50
        const val ACQUISITION_RANDOM_SALT = 0x51A7
        const val REVERSAL_RANDOM_SALT = 0x71B9
        val SEEDS = (98_601..98_608).toList()
    }
}
