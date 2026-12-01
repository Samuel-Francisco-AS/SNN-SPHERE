package dev.snnsphere.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class TargetReachingTaskTest {
    @Test
    fun progressRewardTracksOnlyChangeInDistance() {
        val task = TargetReachingTask()
        task.reset(HabitatPoint(0.25, 0.5), HabitatPoint(0.75, 0.5))

        val closer = task.observe(HabitatPoint(0.35, 0.5))
        assertTrue(closer.progressReward > 0.0)
        assertEquals(0.0, closer.terminalReward)
        assertFalse(closer.isTerminal)

        val fartherTask = TargetReachingTask()
        fartherTask.reset(HabitatPoint(0.25, 0.5), HabitatPoint(0.75, 0.5))
        val farther = fartherTask.observe(HabitatPoint(0.15, 0.5))
        assertTrue(farther.progressReward < 0.0)
    }

    @Test
    fun reachingTargetProducesTerminalSuccessReward() {
        val task = TargetReachingTask()
        task.reset(HabitatPoint(0.25, 0.5), HabitatPoint(0.75, 0.5))

        val result = task.observe(HabitatPoint(0.72, 0.51))
        assertTrue(result.reachedTarget)
        assertTrue(result.isTerminal)
        assertEquals(1.0, result.terminalReward)
        assertFailsWith<IllegalStateException> {
            task.observe(HabitatPoint(0.7, 0.5))
        }
    }

    @Test
    fun timeoutProducesPenaltyAndTerminatesEpisode() {
        val task = TargetReachingTask(TargetReachingTaskConfig(maximumSteps = 1))
        task.reset(HabitatPoint(0.25, 0.5), HabitatPoint(0.75, 0.5))

        val result = task.observe(HabitatPoint(0.25, 0.5))
        assertTrue(result.timedOut)
        assertTrue(result.isTerminal)
        assertEquals(-0.25, result.terminalReward)
    }

    @Test
    fun resetRejectsStartAlreadyInsideTarget() {
        val task = TargetReachingTask()
        assertFailsWith<IllegalArgumentException> {
            task.reset(HabitatPoint(0.5, 0.5), HabitatPoint(0.52, 0.5))
        }
    }
}
