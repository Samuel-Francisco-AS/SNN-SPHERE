package dev.snnsphere.domain

import java.nio.file.Files
import java.nio.file.Path
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Paired parameter sweep for the spatial-memory motor bias.
 *
 * This is a calibration experiment, not an acceptance test: it exports the
 * preference/exploration trade-off across bias limits and gradient scales without selecting a
 * winner from one seed or silently relaxing the causal experiment criteria.
 */
class SpatialMemoryMotorBiasGainSurfaceExperimentTest {
    private enum class Condition { ACTIVE, FROZEN, DISABLED }

    private data class Metrics(
        val seed: Long,
        val maximumBias: Double,
        val gradientScale: Double,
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
    fun `exports paired exploration and preference metrics across bias and gradient scales`() {
        val biasLimits = listOf(0.08, 0.12, 0.16, 0.22, 0.30)
        val gradientScales = listOf(0.12, 0.20, 0.30)
        val seeds = (98601L..98616L).toList()
        val results = buildList {
            seeds.forEach { seed ->
                biasLimits.forEach { maximumBias ->
                    gradientScales.forEach { gradientScale ->
                        Condition.entries.forEach { condition ->
                            add(runCondition(seed, maximumBias, gradientScale, condition))
                        }
                    }
                }
            }
        }

        // The sweep must remain a valid locomotor experiment. Preference and
        // exploration outcomes are measurements, not pass/fail filters here.
        results.forEach { row ->
            assertTrue(row.pathLength.isFinite() && row.pathLength > 2.0, "Insufficient movement: $row")
            assertTrue(row.movingFraction > 0.70, "Locomotion collapsed: $row")
            assertTrue(row.edgeFraction < 0.35, "Excessive edge occupancy: $row")
            assertTrue(row.meanMemoryBiasMagnitude.isFinite(), "Invalid memory bias: $row")
        }

        writeReports(results, biasLimits, gradientScales)
    }

    private fun runCondition(seed: Long, maximumBias: Double, gradientScale: Double, condition: Condition): Metrics {
        val session = "calibration-$seed"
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
                maximumBiasMagnitude = maximumBias,
                gradientProbeDistance = 0.02,
                gradientScale = gradientScale,
            ),
        )

        val dt = 0.05
        val steps = (120.0 / dt).toInt()
        val startTimeMs = 12_000.0
        var preferredSamples = 0
        var aversiveSamples = 0
        var movingSamples = 0
        var edgeSamples = 0
        var transitions = 0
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
            val command = SpatialMemoryMotorBias.compose(baseline, memoryBias, maximumMagnitude = 1.0)
            val state = motor.advance(command, dt)
            val distance = hypot(state.positionX - previous.positionX, state.positionY - previous.positionY)
            pathLength += distance
            if (distance > 1e-5) movingSamples++
            if (state.positionX < 0.45) preferredSamples++
            if (state.positionX > 0.55) aversiveSamples++
            if (state.positionX < 0.23 || state.positionX > 0.77 ||
                state.positionY < 0.23 || state.positionY > 0.77
            ) edgeSamples++
            val side = when {
                state.positionX < 0.50 -> -1
                state.positionX > 0.50 -> 1
                else -> 0
            }
            if (side != 0 && previousSide != 0 && side != previousSide) transitions++
            if (side != 0) previousSide = side
            previous = state
        }

        return Metrics(
            seed, maximumBias, gradientScale, condition,
            preferredSamples.toDouble() / steps,
            aversiveSamples.toDouble() / steps,
            pathLength,
            movingSamples.toDouble() / steps,
            edgeSamples.toDouble() / steps,
            transitions,
            biasMagnitudeSum / steps,
        )
    }

    private fun writeReports(results: List<Metrics>, biasLimits: List<Double>, gradientScales: List<Double>) {
        val directory = Path.of("build", "reports", "experiments")
        Files.createDirectories(directory)
        val raw = buildString {
            appendLine("seed,maximum_bias,gradient_scale,condition,preferred_occupancy,aversive_occupancy,path_length,moving_fraction,edge_fraction,midline_transitions,mean_memory_bias_magnitude")
            results.forEach { row ->
                appendLine(
                    "${row.seed},${row.maximumBias},${row.gradientScale},${row.condition},${row.preferredOccupancy}," +
                        "${row.aversiveOccupancy},${row.pathLength},${row.movingFraction}," +
                        "${row.edgeFraction},${row.midlineTransitions},${row.meanMemoryBiasMagnitude}"
                )
            }
        }
        Files.writeString(directory.resolve("spatial-memory-motor-bias-gain-surface-raw.csv"), raw)

        val summary = buildString {
            appendLine("maximum_bias,gradient_scale,condition,mean_preferred_occupancy,mean_aversive_occupancy,mean_path_length,mean_moving_fraction,mean_edge_fraction,mean_midline_transitions,mean_memory_bias_magnitude")
            biasLimits.forEach { limit ->
                gradientScales.forEach { scale ->
                    Condition.entries.forEach { condition ->
                    val rows = results.filter { it.maximumBias == limit && it.gradientScale == scale && it.condition == condition }
                    fun mean(selector: (Metrics) -> Double) = rows.map(selector).average()
                    appendLine(
                        "$limit,$scale,$condition,${mean { it.preferredOccupancy }}," +
                            "${mean { it.aversiveOccupancy }},${mean { it.pathLength }}," +
                            "${mean { it.movingFraction }},${mean { it.edgeFraction }}," +
                            "${mean { it.midlineTransitions.toDouble() }}," +
                            "${mean { it.meanMemoryBiasMagnitude }}"
                    )
                    }
                }
            }
        }
        Files.writeString(directory.resolve("spatial-memory-motor-bias-gain-surface-summary.csv"), summary)
    }
}
