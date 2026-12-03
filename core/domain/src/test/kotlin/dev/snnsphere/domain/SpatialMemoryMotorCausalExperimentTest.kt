package dev.snnsphere.domain

import java.nio.file.Files
import java.nio.file.Path
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Paired closed-loop motor experiment for the experimental memory bridge.
 *
 * Each seed reuses the same exploratory random seed in ACTIVE, FROZEN and DISABLED
 * conditions. Neural drive is intentionally held at zero in this first isolation
 * experiment; this tests the causal memory-to-actuator path without claiming SNN learning.
 */
class SpatialMemoryMotorCausalExperimentTest {
    private enum class Condition { ACTIVE, FROZEN, DISABLED }

    private data class Metrics(
        val seed: Long,
        val condition: Condition,
        val preferredOccupancy: Double,
        val aversiveOccupancy: Double,
        val pathLength: Double,
        val movingFraction: Double,
        val edgeFraction: Double,
        val midlineTransitions: Int,
        val meanMemoryBiasMagnitude: Double,
    )

    @Test
    fun `paired memory conditions preserve locomotion and export causal comparison data`() {
        val seeds = (98601L..98616L).toList()
        val results = seeds.flatMap { seed ->
            Condition.entries.map { condition -> runCondition(seed, condition) }
        }

        val byCondition = results.groupBy { it.condition }
        val active = byCondition.getValue(Condition.ACTIVE).map { it.preferredOccupancy }.average()
        val frozen = byCondition.getValue(Condition.FROZEN).map { it.preferredOccupancy }.average()
        val disabled = byCondition.getValue(Condition.DISABLED).map { it.preferredOccupancy }.average()

        // Basic actuator integrity is a hard acceptance criterion in every paired run.
        results.forEach { result ->
            assertTrue(result.pathLength > 2.0, "Insufficient movement: $result")
            assertTrue(result.movingFraction > 0.70, "Locomotion collapsed: $result")
            assertTrue(result.edgeFraction < 0.35, "Excessive edge occupancy: $result")
            assertTrue(result.midlineTransitions > 1, "Exploration collapsed to one side: $result")
        }

        // The active and frozen conditions must differ from ablation at the group level.
        // This is a behavioral test of the bridge, not evidence of SNN synaptic learning.
        assertTrue(active > disabled, "Active memory did not increase occupancy of the positive context.")
        assertTrue(frozen > disabled, "Frozen memory did not retain a spatial action bias.")

        writeReports(results, active, frozen, disabled)
    }

    private fun runCondition(seed: Long, condition: Condition): Metrics {
        val session = "motor-$seed"
        val memory = SpatialExperienceMemory(
            SpatialExperienceMemoryConfig(spatialSigma = 0.20, temporalHalfLifeMs = 60_000.0),
        )
        var sequence = 1L
        repeat(6) { index ->
            memory.record(
                SpatialExperience(
                    sessionId = session,
                    sequence = sequence++,
                    beaconId = "positive-$index",
                    valence = BeaconValence.POSITIVE,
                    reward = 1.0,
                    position = HabitatPoint(0.35, 0.50),
                    simulationTimeMs = index * 1_000.0,
                ),
            )
        }
        repeat(6) { index ->
            memory.record(
                SpatialExperience(
                    sessionId = session,
                    sequence = sequence++,
                    beaconId = "negative-$index",
                    valence = BeaconValence.NEGATIVE,
                    reward = -1.0,
                    position = HabitatPoint(0.65, 0.50),
                    simulationTimeMs = 6_000.0 + index * 1_000.0,
                ),
            )
        }

        val explorer = ExploratoryMotorController(
            seed = seed,
            config = ExploratoryMotorConfig(commandMagnitude = 0.35),
        )
        val motor = SphereMotor(initialState = MotorState(positionX = 0.50, positionY = 0.50))
        val bias = SpatialMemoryMotorBias(
            memory = memory,
            sessionId = session,
            config = SpatialMemoryMotorBiasConfig(
                maximumBiasMagnitude = 0.16,
                gradientProbeDistance = 0.02,
                gradientScale = 0.20,
            ),
        )

        val dt = 0.05
        val durationSeconds = 120.0
        val steps = (durationSeconds / dt).toInt()
        val startTimeMs = 12_000.0
        var preferredSamples = 0
        var aversiveSamples = 0
        var movingSamples = 0
        var edgeSamples = 0
        var midlineTransitions = 0
        var previousSide = 0
        var pathLength = 0.0
        var biasMagnitudeSum = 0.0
        var previous = motor.state

        repeat(steps) { step ->
            val simulationTimeMs = startTimeMs + step * dt * 1_000.0
            val baseline = explorer.nextCommand(motor.state, dt)
            val memoryBias = bias.command(
                position = HabitatPoint(motor.state.positionX, motor.state.positionY),
                simulationTimeMs = simulationTimeMs,
                mode = when (condition) {
                    Condition.ACTIVE -> SpatialMemoryInfluenceMode.ACTIVE
                    Condition.FROZEN -> SpatialMemoryInfluenceMode.FROZEN
                    Condition.DISABLED -> SpatialMemoryInfluenceMode.DISABLED
                },
                frozenAtSimulationTimeMs = startTimeMs,
            )
            biasMagnitudeSum += hypot(memoryBias.horizontal, memoryBias.vertical)
            val command = SpatialMemoryMotorBias.compose(
                baseline = baseline,
                memoryBias = memoryBias,
                maximumMagnitude = 1.0,
            )
            val state = motor.advance(command, dt)
            val distance = hypot(state.positionX - previous.positionX, state.positionY - previous.positionY)
            pathLength += distance
            if (distance > 1e-5) movingSamples++
            if (state.positionX < 0.45) preferredSamples++
            if (state.positionX > 0.55) aversiveSamples++
            if (state.positionX <= 0.23 || state.positionX >= 0.77 ||
                state.positionY <= 0.23 || state.positionY >= 0.77
            ) edgeSamples++
            val side = when {
                state.positionX < 0.50 -> -1
                state.positionX > 0.50 -> 1
                else -> 0
            }
            if (side != 0 && previousSide != 0 && side != previousSide) midlineTransitions++
            if (side != 0) previousSide = side
            previous = state
        }

        return Metrics(
            seed = seed,
            condition = condition,
            preferredOccupancy = preferredSamples.toDouble() / steps,
            aversiveOccupancy = aversiveSamples.toDouble() / steps,
            pathLength = pathLength,
            movingFraction = movingSamples.toDouble() / steps,
            edgeFraction = edgeSamples.toDouble() / steps,
            midlineTransitions = midlineTransitions,
            meanMemoryBiasMagnitude = biasMagnitudeSum / steps,
        )
    }

    private fun writeReports(
        results: List<Metrics>,
        active: Double,
        frozen: Double,
        disabled: Double,
    ) {
        val directory = Path.of("build", "reports", "experiments")
        Files.createDirectories(directory)
        val raw = buildString {
            appendLine("seed,condition,preferred_occupancy,aversive_occupancy,path_length,moving_fraction,edge_fraction,midline_transitions,mean_memory_bias_magnitude")
            results.forEach { row ->
                appendLine(
                    "${row.seed},${row.condition},${row.preferredOccupancy},${row.aversiveOccupancy}," +
                        "${row.pathLength},${row.movingFraction},${row.edgeFraction}," +
                        "${row.midlineTransitions},${row.meanMemoryBiasMagnitude}"
                )
            }
        }
        Files.writeString(directory.resolve("spatial-memory-motor-causal-raw.csv"), raw)

        val summary = buildString {
            appendLine("condition,mean_preferred_occupancy,mean_aversive_occupancy,mean_path_length,mean_moving_fraction,mean_edge_fraction,mean_midline_transitions,mean_memory_bias_magnitude")
            Condition.entries.forEach { condition ->
                val rows = results.filter { it.condition == condition }
                fun mean(selector: (Metrics) -> Double) = rows.map(selector).average()
                appendLine(
                    "$condition,${mean { it.preferredOccupancy }},${mean { it.aversiveOccupancy }}," +
                        "${mean { it.pathLength }},${mean { it.movingFraction }},${mean { it.edgeFraction }}," +
                        "${mean { it.midlineTransitions.toDouble() }},${mean { it.meanMemoryBiasMagnitude }}"
                )
            }
            appendLine("GROUP_COMPARISON,active=$active,frozen=$frozen,disabled=$disabled")
        }
        Files.writeString(directory.resolve("spatial-memory-motor-causal-summary.csv"), summary)
    }
}
