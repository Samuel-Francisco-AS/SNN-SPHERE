package dev.snnsphere.domain

import java.nio.file.Files
import java.nio.file.Path
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Controlled TD(0) value-learning experiment over fixed target-reaching trajectories.
 *
 * The behavior policy is represented by deterministic, pre-defined trajectories:
 * this isolates Critic learning and does not claim that the neural Actor reaches targets.
 */
class SensorimotorTdCriticExperimentTest {
    private enum class Direction(val horizontal: Boolean, val sign: Double) {
        RIGHT(true, 1.0),
        LEFT(true, -1.0),
        DOWN(false, 1.0),
        UP(false, -1.0),
    }

    private data class Transition(
        val state: SensorimotorCriticState,
        val reward: Double,
        val nextState: SensorimotorCriticState?,
        val terminal: Boolean,
    )

    private data class EvaluationRow(
        val direction: Direction,
        val step: Int,
        val distance: Double,
        val monteCarloReturn: Double,
        val predictedValue: Double,
    ) {
        val absoluteError: Double get() = abs(monteCarloReturn - predictedValue)
    }

    @Test
    fun learnsValueAcrossFixedSensorimotorTrajectories() {
        val trajectories = Direction.entries.associateWith(::trajectory)
        val critic = SensorimotorTdCritic(
            learningRate = LEARNING_RATE,
            discountFactor = DISCOUNT_FACTOR,
        )

        repeat(TRAINING_EPISODES) {
            Direction.entries.forEach { direction ->
                trajectories.getValue(direction).forEach { transition ->
                    critic.update(
                        state = transition.state,
                        reward = transition.reward,
                        nextState = transition.nextState,
                        terminal = transition.terminal,
                    )
                }
            }
        }

        val rows = Direction.entries.flatMap { direction ->
            val transitions = trajectories.getValue(direction)
            val returns = monteCarloReturns(transitions)
            transitions.mapIndexed { index, transition ->
                EvaluationRow(
                    direction = direction,
                    step = index,
                    distance = abs(transition.state.targetErrorX) +
                        abs(transition.state.targetErrorY),
                    monteCarloReturn = returns[index],
                    predictedValue = critic.evaluate(transition.state),
                )
            }
        }

        val meanAbsoluteError = rows.map { it.absoluteError }.average()
        val zeroBaselineMae = rows.map { abs(it.monteCarloReturn) }.average()
        val farValue = critic.evaluate(state(Direction.RIGHT, START_DISTANCE))
        val nearValue = critic.evaluate(state(Direction.RIGHT, END_DISTANCE))

        println("SNN_TD_CRITIC_ROWS=${rows.size}")
        println("SNN_TD_CRITIC_MAE=$meanAbsoluteError")
        println("SNN_TD_CRITIC_ZERO_BASELINE_MAE=$zeroBaselineMae")
        println("SNN_TD_CRITIC_FAR_VALUE=$farValue")
        println("SNN_TD_CRITIC_NEAR_VALUE=$nearValue")
        println("SNN_TD_CRITIC_TRAINING_EPISODES=$TRAINING_EPISODES")
        println("SNN_TD_CRITIC_REPORT=${writeReport(rows).toAbsolutePath()}")

        assertEquals(Direction.entries.size * STEPS_PER_TRAJECTORY, rows.size)
        assertTrue(rows.all {
            it.monteCarloReturn.isFinite() && it.predictedValue.isFinite() &&
                it.predictedValue in -1.0..1.0
        })
        assertTrue(
            meanAbsoluteError < zeroBaselineMae,
            "Trained Critic MAE $meanAbsoluteError did not beat zero baseline $zeroBaselineMae",
        )
        assertTrue(
            nearValue > farValue,
            "Expected a higher value near the target: near=$nearValue far=$farValue",
        )
    }

    private fun trajectory(direction: Direction): List<Transition> {
        val distances = (0 until STEPS_PER_TRAJECTORY).map { index ->
            START_DISTANCE - index * DISTANCE_DELTA
        }
        return distances.mapIndexed { index, distance ->
            val nextDistance = distances.getOrNull(index + 1)
            val progressReward = (distance - (nextDistance ?: END_DISTANCE)) * PROGRESS_SCALE
            val terminal = nextDistance == null
            Transition(
                state = state(direction, distance),
                reward = (progressReward + if (terminal) SUCCESS_REWARD else 0.0)
                    .coerceIn(-1.0, 1.0),
                nextState = nextDistance?.let { state(direction, it) },
                terminal = terminal,
            )
        }
    }

    private fun state(direction: Direction, distance: Double) =
        if (direction.horizontal) {
            SensorimotorCriticState(
                targetErrorX = direction.sign * distance,
                targetErrorY = 0.0,
                velocityX = direction.sign * NORMALIZED_VELOCITY,
                velocityY = 0.0,
            )
        } else {
            SensorimotorCriticState(
                targetErrorX = 0.0,
                targetErrorY = direction.sign * distance,
                velocityX = 0.0,
                velocityY = direction.sign * NORMALIZED_VELOCITY,
            )
        }

    private fun monteCarloReturns(transitions: List<Transition>): List<Double> {
        val returns = MutableList(transitions.size) { 0.0 }
        var accumulated = 0.0
        for (index in transitions.indices.reversed()) {
            val transition = transitions[index]
            accumulated = transition.reward +
                if (transition.terminal) 0.0 else DISCOUNT_FACTOR * accumulated
            returns[index] = accumulated.coerceIn(-1.0, 1.0)
        }
        return returns
    }

    private fun writeReport(rows: List<EvaluationRow>): Path {
        val csv = buildString {
            appendLine("direction,step,distance,monte_carlo_return,predicted_value,absolute_error")
            rows.forEach { row ->
                appendLine(listOf(
                    row.direction.name,
                    row.step,
                    row.distance,
                    row.monteCarloReturn,
                    row.predictedValue,
                    row.absoluteError,
                ).joinToString(","))
            }
        }
        val directory = Path.of("build", "reports", "experiments")
        Files.createDirectories(directory)
        return directory.resolve(REPORT_FILE).also { Files.writeString(it, csv) }
    }

    private companion object {
        const val LEARNING_RATE = 0.05
        const val DISCOUNT_FACTOR = 0.95
        const val TRAINING_EPISODES = 120
        const val STEPS_PER_TRAJECTORY = 11
        const val START_DISTANCE = 0.9
        const val DISTANCE_DELTA = 0.08
        const val END_DISTANCE = 0.1
        const val NORMALIZED_VELOCITY = 0.3
        const val PROGRESS_SCALE = 0.5
        const val SUCCESS_REWARD = 0.9
        const val REPORT_FILE = "sensorimotor-td-critic.csv"
    }
}
