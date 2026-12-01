package dev.snnsphere.domain

import java.nio.file.Files
import java.nio.file.Path
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Isolates the existing motor readout and actuator from the SNN topology.
 *
 * A deterministic population-rate source emits evenly distributed spikes at a
 * requested aggregate rate. The production benchmark's decoder settings and
 * SphereMotor defaults are retained; this is a transfer-function calibration,
 * not a parameter search or a proposed production change.
 */
class MotorActuationCalibrationTest {
    private data class CalibrationRow(
        val targetRateHz: Double,
        val emittedSpikes: Int,
        val measuredRateHz: Double,
        val meanCommand: Double,
        val peakCommand: Double,
        val finalPositionX: Double,
        val displacementX: Double,
        val pathLength: Double,
        val finalVelocityX: Double,
    )

    @Test
    fun deterministicPopulationRatesProduceCalibrationReport() {
        val rows = TARGET_RATES_HZ.map(::calibrate)

        assertEquals(0, rows.first().emittedSpikes)
        assertEquals(0.0, rows.first().measuredRateHz, 1e-12)
        assertEquals(0.0, rows.first().meanCommand, 1e-12)
        assertEquals(0.5, rows.first().finalPositionX, 1e-12)
        assertTrue(rows.all {
            it.measuredRateHz.isFinite() &&
                it.meanCommand.isFinite() &&
                it.peakCommand.isFinite() &&
                it.finalPositionX in 0.205..0.795 &&
                it.pathLength.isFinite() &&
                it.finalVelocityX.isFinite()
        })
        assertTrue(
            rows.zipWithNext().all { (a, b) -> b.measuredRateHz >= a.measuredRateHz },
            "The decoder's smoothed population rate should be monotonic for increasing deterministic input rates.",
        )

        val report = writeReport(rows)
        println("SNN_MOTOR_ACTUATION_CALIBRATION=" + report.toAbsolutePath())
        rows.forEach { println("SNN_MOTOR_CALIBRATION_ROW=" + it) }
    }

    private fun calibrate(targetRateHz: Double): CalibrationRow {
        val population = List(MOTOR_POPULATION_SIZE) { "right-$it" }
        val decoder = NeuralMotorDecoder(
            MotorNeuronPopulations(
                left = List(MOTOR_POPULATION_SIZE) { "left-$it" },
                right = population,
                up = List(MOTOR_POPULATION_SIZE) { "up-$it" },
                down = List(MOTOR_POPULATION_SIZE) { "down-$it" },
            ),
            NeuralMotorDecoderConfig(
                smoothingTimeConstantSeconds = DECODER_SMOOTHING_SECONDS,
                outputGain = DECODER_OUTPUT_GAIN,
                collectPopulationActivity = true,
            ),
        )
        val motor = SphereMotor(
            initialState = MotorState(positionX = 0.5, positionY = 0.5),
        )

        var phase = 0.0
        var nextNeuron = 0
        var emittedSpikes = 0
        var commandSum = 0.0
        var smoothedRateSum = 0.0
        var peakCommand = 0.0
        var pathLength = 0.0

        repeat(STEPS) {
            phase += targetRateHz * population.size * DELTA_TIME_SECONDS
            val spikes = mutableListOf<String>()
            while (phase >= 1.0) {
                phase -= 1.0
                spikes += population[nextNeuron++ % population.size]
                emittedSpikes++
            }
            val command = decoder.update(spikes, DELTA_TIME_SECONDS)
            commandSum += command.horizontal
            smoothedRateSum += decoder.lastActivity.rightRateHz
            peakCommand = maxOf(peakCommand, abs(command.horizontal))

            val previousX = motor.state.positionX
            motor.advance(command, DELTA_TIME_SECONDS)
            pathLength += abs(motor.state.positionX - previousX)
        }

        return CalibrationRow(
            targetRateHz = targetRateHz,
            emittedSpikes = emittedSpikes,
            measuredRateHz = smoothedRateSum / STEPS,
            meanCommand = commandSum / STEPS,
            peakCommand = peakCommand,
            finalPositionX = motor.state.positionX,
            displacementX = motor.state.positionX - 0.5,
            pathLength = pathLength,
            finalVelocityX = motor.state.velocityX,
        )
    }

    private fun writeReport(rows: List<CalibrationRow>): Path {
        val csv = buildString {
            appendLine("target_population_rate_hz,emitted_spikes,mean_smoothed_rate_hz,mean_command,peak_command,final_position_x,displacement_x,path_length,final_velocity_x")
            rows.forEach { row ->
                appendLine(listOf(
                    row.targetRateHz,
                    row.emittedSpikes,
                    row.measuredRateHz,
                    row.meanCommand,
                    row.peakCommand,
                    row.finalPositionX,
                    row.displacementX,
                    row.pathLength,
                    row.finalVelocityX,
                ).joinToString(","))
            }
        }
        val directory = Path.of("build", "reports", "experiments")
        Files.createDirectories(directory)
        return directory.resolve(REPORT_FILE).also { Files.writeString(it, csv) }
    }

    private companion object {
        const val MOTOR_POPULATION_SIZE = 28
        const val DELTA_TIME_SECONDS = 0.001
        const val STEPS = 2_000
        const val DECODER_SMOOTHING_SECONDS = 0.05
        const val DECODER_OUTPUT_GAIN = 0.01
        const val REPORT_FILE = "motor-actuation-calibration.csv"
        val TARGET_RATES_HZ = listOf(0.0, 0.5, 1.0, 2.0, 5.0, 10.0, 20.0, 40.0, 80.0)
    }
}
