package dev.snnsphere.domain

import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Multi-seed acquisition, context separation, no-experience and reversal audit for B2. */
class SpatialMemoryAcquisitionAuditExperimentTest {
    private data class Row(
        val seed: Long,
        val noExperience: Double,
        val singlePositive: Double,
        val repeatedPositive: Double,
        val positiveContext: Double,
        val negativeContext: Double,
        val beforeReversal: Double,
        val afterReversal: Double,
        val positiveCount: Int,
        val negativeCount: Int,
    )

    @Test
    fun `multi seed memory acquisition context separation and reversal audit`() {
        val rows = (98701L..98716L).map(::runSeed)

        rows.forEach { row ->
            assertEquals(0.0, row.noExperience, 1e-12)
            assertTrue(row.repeatedPositive > row.singlePositive, "Repetition did not strengthen acquisition: $row")
            assertTrue(row.positiveContext > 0.0, "Positive context lost its positive tendency: $row")
            assertTrue(row.negativeContext < 0.0, "Negative context lost its negative tendency: $row")
            assertTrue(row.beforeReversal > 0.0, "Initial positive contingency was not acquired: $row")
            assertTrue(row.afterReversal < 0.0, "Consistent reversal did not reverse tendency: $row")
            assertEquals(6, row.positiveCount)
            assertEquals(8, row.negativeCount)
        }

        val output = Path.of("build", "reports", "experiments")
        Files.createDirectories(output)
        Files.writeString(
            output.resolve("spatial-memory-acquisition-audit-raw.csv"),
            buildString {
                appendLine("seed,no_experience,single_positive,repeated_positive,positive_context,negative_context,before_reversal,after_reversal,positive_count,negative_count")
                rows.forEach { row ->
                    appendLine(
                        "${row.seed},${row.noExperience},${row.singlePositive},${row.repeatedPositive}," +
                            "${row.positiveContext},${row.negativeContext},${row.beforeReversal}," +
                            "${row.afterReversal},${row.positiveCount},${row.negativeCount}"
                    )
                }
            },
        )
        Files.writeString(
            output.resolve("spatial-memory-acquisition-audit-summary.csv"),
            buildString {
                appendLine("metric,mean")
                appendLine("no_experience,${rows.map { it.noExperience }.average()}")
                appendLine("single_positive,${rows.map { it.singlePositive }.average()}")
                appendLine("repeated_positive,${rows.map { it.repeatedPositive }.average()}")
                appendLine("positive_context,${rows.map { it.positiveContext }.average()}")
                appendLine("negative_context,${rows.map { it.negativeContext }.average()}")
                appendLine("before_reversal,${rows.map { it.beforeReversal }.average()}")
                appendLine("after_reversal,${rows.map { it.afterReversal }.average()}")
            },
        )
    }

    private fun runSeed(seed: Long): Row {
        val config = SpatialExperienceMemoryConfig(spatialSigma = 0.15, temporalHalfLifeMs = 300_000.0)
        val empty = SpatialExperienceMemory(config).evaluate("empty-$seed", HabitatPoint(0.35, 0.35), 20_000.0)
        val single = SpatialExperienceMemory(config).also { memory ->
            memory.record(experience("single-$seed", 1, BeaconValence.POSITIVE, HabitatPoint(0.35, 0.35), 0.0))
        }.evaluate("single-$seed", HabitatPoint(0.35, 0.35), 20_000.0)

        val concurrent = SpatialExperienceMemory(config)
        repeat(6) { index ->
            concurrent.record(experience("contexts-$seed", (index + 1).toLong(), BeaconValence.POSITIVE,
                HabitatPoint(0.35, 0.35), index * 1_000.0))
        }
        repeat(6) { index ->
            concurrent.record(experience("contexts-$seed", (index + 7).toLong(), BeaconValence.NEGATIVE,
                HabitatPoint(0.65, 0.65), 6_000.0 + index * 1_000.0))
        }
        val positive = concurrent.evaluate("contexts-$seed", HabitatPoint(0.35, 0.35), 20_000.0)
        val negative = concurrent.evaluate("contexts-$seed", HabitatPoint(0.65, 0.65), 20_000.0)

        val reversal = SpatialExperienceMemory(config)
        repeat(6) { index ->
            reversal.record(experience("reverse-$seed", (index + 1).toLong(), BeaconValence.POSITIVE,
                HabitatPoint(0.35, 0.35), index * 1_000.0))
        }
        val before = reversal.evaluate("reverse-$seed", HabitatPoint(0.35, 0.35), 6_000.0).preference
        repeat(8) { index ->
            reversal.record(experience("reverse-$seed", (index + 7).toLong(), BeaconValence.NEGATIVE,
                HabitatPoint(0.35, 0.35), 7_000.0 + index * 1_000.0))
        }
        val after = reversal.evaluate("reverse-$seed", HabitatPoint(0.35, 0.35), 15_000.0)

        return Row(
            seed = seed,
            noExperience = empty.preference,
            singlePositive = single.preference,
            repeatedPositive = positive.preference,
            positiveContext = positive.preference,
            negativeContext = negative.preference,
            beforeReversal = before,
            afterReversal = after.preference,
            positiveCount = after.positiveExperienceCount,
            negativeCount = after.negativeExperienceCount,
        )
    }

    private fun experience(
        session: String,
        sequence: Long,
        valence: BeaconValence,
        position: HabitatPoint,
        timeMs: Double,
    ) = SpatialExperience(
        sessionId = session,
        sequence = sequence,
        beaconId = "${session}-beacon-$sequence",
        valence = valence,
        reward = if (valence == BeaconValence.POSITIVE) 1.0 else -1.0,
        position = position,
        simulationTimeMs = timeMs,
    )
}
