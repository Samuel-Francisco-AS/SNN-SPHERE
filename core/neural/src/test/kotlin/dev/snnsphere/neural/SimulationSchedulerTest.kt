package dev.snnsphere.neural

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class SimulationSchedulerTest {
    @Test
    fun pauseAndResumePreserveSimulationClock() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val scheduler = SimulationScheduler(
            network = SpikingNeuralNetwork().apply { addNeuron(LifNeuron("n1")) },
            scope = scope,
            config = SimulationSchedulerConfig(stepIntervalMs = 2, observationIntervalSteps = 1),
        )

        try {
            scheduler.start()
            withTimeout(2_000) { scheduler.frames.first { it.snapshot.tick >= 3L } }
            scheduler.pause()
            val pausedTick = scheduler.frames.value.snapshot.tick

            kotlinx.coroutines.delay(30)
            assertEquals(pausedTick, scheduler.frames.value.snapshot.tick)
            assertEquals(SimulationStatus.PAUSED, scheduler.status.value)

            scheduler.resume()
            withTimeout(2_000) { scheduler.frames.first { it.snapshot.tick > pausedTick } }
            scheduler.pause()
            assertTrue(scheduler.frames.value.snapshot.tick > pausedTick)
        } finally {
            scheduler.close()
            scope.cancel()
        }
    }

    @Test
    fun simultaneousExternalCurrentsAreSummedBeforeTheNextStep() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val network = SpikingNeuralNetwork().apply { addNeuron(LifNeuron("target")) }
        val scheduler = SimulationScheduler(
            network = network,
            scope = scope,
            config = SimulationSchedulerConfig(stepIntervalMs = 2, observationIntervalSteps = 1),
        )

        try {
            scheduler.start()
            scheduler.pause()
            scheduler.submitExternalCurrents(mapOf("target" to 16.0))
            scheduler.submitExternalCurrents(mapOf("target" to 16.0))

            val spike = async(start = CoroutineStart.UNDISPATCHED) {
                withTimeout(2_000) {
                    scheduler.spikeBatches.first { batch -> batch.any { it.neuronId == "target" } }
                }
            }
            scheduler.resume()
            assertTrue(spike.await().any { it.neuronId == "target" })
        } finally {
            scheduler.close()
            scope.cancel()
        }
    }

    @Test
    fun closeIsIdempotentAndRejectsFurtherCommands() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val scheduler = SimulationScheduler(
            network = SpikingNeuralNetwork().apply { addNeuron(LifNeuron("n1")) },
            scope = scope,
        )

        scheduler.close()
        scheduler.close()
        assertEquals(SimulationStatus.STOPPED, scheduler.status.value)
        assertFailsWith<IllegalStateException> { scheduler.start() }
        scope.cancel()
    }

    @Test
    fun actorFailureIsPublishedAndPendingSessionCanBeClosed() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val network = SpikingNeuralNetwork().apply {
            addNeuron(LifNeuron("target"))
            scheduleStimulus(
                ExternalStimulus("overflow-a", setOf("target"), Double.MAX_VALUE, startTick = 0L),
            )
            scheduleStimulus(
                ExternalStimulus("overflow-b", setOf("target"), Double.MAX_VALUE, startTick = 0L),
            )
        }
        val scheduler = SimulationScheduler(
            network = network,
            scope = scope,
            config = SimulationSchedulerConfig(stepIntervalMs = 2, observationIntervalSteps = 1),
        )

        try {
            scheduler.start()
            withTimeout(2_000) { scheduler.status.first { it == SimulationStatus.FAILED } }
            assertTrue(scheduler.failure.value.orEmpty().contains("Combined scheduled stimulus"))
        } finally {
            scheduler.close()
            scope.cancel()
        }
    }

    @Test
    fun cancellingOwnerScopeDoesNotLeaveCommandsWaitingForever() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val scheduler = SimulationScheduler(
            network = SpikingNeuralNetwork().apply { addNeuron(LifNeuron("n1")) },
            scope = scope,
        )

        scope.cancel()
        withTimeout(2_000) { scheduler.close() }
        assertFailsWith<IllegalStateException> {
            withTimeout(2_000) { scheduler.start() }
        }
    }

    @Test
    fun learnedStateExportAndRestoreAreSerializedThroughTheActor() = runBlocking {
        fun network(initialWeight: Double) = SpikingNeuralNetwork().apply {
            addNeuron(LifNeuron("source"))
            addNeuron(LifNeuron("target"))
            addSynapse(
                Synapse(
                    id = "source-target",
                    sourceNeuronId = "source",
                    targetNeuronId = "target",
                    type = SynapseType.EXCITATORY,
                    weightNanoAmps = initialWeight,
                ),
            )
        }

        val sourceNetwork = network(1.0)
        sourceNetwork.updateSynapticWeight("source-target", 3.75)
        val sourceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val sourceScheduler = SimulationScheduler(sourceNetwork, sourceScope)
        val targetNetwork = network(2.0)
        val targetScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val targetScheduler = SimulationScheduler(targetNetwork, targetScope)

        try {
            val state = sourceScheduler.exportLearnedState()
            targetScheduler.restoreLearnedState(state)
            assertEquals(
                3.75,
                targetScheduler.exportLearnedState().synapseWeights.single().weightNanoAmps,
            )

            targetScheduler.start()
            withTimeout(2_000) { targetScheduler.frames.first { it.snapshot.tick > 0L } }
            targetScheduler.pause()
            val duringSession = targetScheduler.exportLearnedState()
            assertEquals(3.75, duringSession.synapseWeights.single().weightNanoAmps)
        } finally {
            sourceScheduler.close()
            targetScheduler.close()
            sourceScope.cancel()
            targetScope.cancel()
        }
    }

    @Test
    fun commandBufferCapacityMustBePositive() {
        assertFailsWith<IllegalArgumentException> {
            SimulationSchedulerConfig(commandBufferCapacity = 0)
        }
    }

    @Test
    fun profilingPublishesPerStepMeasurementsWhenEnabled() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val scheduler = SimulationScheduler(
            network = SpikingNeuralNetwork().apply { addNeuron(LifNeuron("n1")) },
            scope = scope,
            config = SimulationSchedulerConfig(
                stepIntervalMs = 1L,
                observationIntervalSteps = 2,
                profilingEnabled = true,
            ),
        )

        try {
            scheduler.start()
            val metrics = withTimeout(2_000L) { scheduler.metrics.first { it.tick >= 2L } }
            assertTrue(metrics.profilingEnabled)
            assertTrue(metrics.averageStepDurationNanos >= 0L)
            assertTrue(metrics.averageNeuronIntegrationNanos >= 0L)
            assertTrue(metrics.averageSchedulerWaitNanos >= 0L)
            assertTrue(metrics.averageSnapshotBuildNanos >= 0L)
        } finally {
            scheduler.close()
            scope.cancel()
        }
    }

    @Test
    fun rewardIsAppliedThroughActorWithoutAdvancingSimulationClock() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val network = SpikingNeuralNetwork(
            rewardModulationConfig = RewardModulationConfig(
                eligibilityTimeConstantMs = 10_000.0,
                learningRateNanoAmps = 0.1,
                maximumWeightChangePerRewardNanoAmps = 0.5,
                maximumWeightNanoAmps = 2.0,
            ),
        ).apply {
            val parameters = NeuronParameters(
                restingPotentialMv = -70.0,
                resetPotentialMv = -70.0,
                thresholdPotentialMv = -69.0,
                membraneTimeConstantMs = 20.0,
                membraneResistanceMegaOhms = 10.0,
                refractoryPeriodMs = 0.0,
            )
            addNeuron(LifNeuron("pre", parameters))
            addNeuron(LifNeuron("post", parameters))
            addSynapse(Synapse("ex", "pre", "post", SynapseType.EXCITATORY, 1.0))
            step(mapOf("pre" to 100.0))
            step()
            step(mapOf("post" to 100.0))
        }
        val scheduler = SimulationScheduler(network, scope)
        try {
            scheduler.start()
            scheduler.pause()
            val tickBeforeReward = scheduler.frames.value.snapshot.tick
            val weightBeforeReward = scheduler.exportLearnedState().synapseWeights.single().weightNanoAmps

            val result = scheduler.applyReward(RewardSignal(1.0))
            val weightAfterReward = scheduler.exportLearnedState().synapseWeights.single().weightNanoAmps

            assertEquals(1, result.modifiedSynapseCount)
            assertTrue(weightAfterReward > weightBeforeReward)
            assertEquals(tickBeforeReward, scheduler.frames.value.snapshot.tick)
            assertEquals(SimulationStatus.PAUSED, scheduler.status.value)
        } finally {
            scheduler.close()
            scope.cancel()
        }
    }

    @Test
    fun rewardCommandPropagatesDisabledPlasticityFailureWithoutFailingActor() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val scheduler = SimulationScheduler(
            network = SpikingNeuralNetwork().apply { addNeuron(LifNeuron("n1")) },
            scope = scope,
        )
        try {
            assertFailsWith<IllegalStateException> {
                scheduler.applyReward(RewardSignal(1.0))
            }
            assertEquals(SimulationStatus.IDLE, scheduler.status.value)
            scheduler.start()
            assertEquals(SimulationStatus.RUNNING, scheduler.status.value)
        } finally {
            scheduler.close()
            scope.cancel()
        }
    }

    @Test
    fun temporalRecordingOwnsPlasticityBaselineEventsAndEligibilitySnapshots() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val network = SpikingNeuralNetwork(
            rewardModulationConfig = RewardModulationConfig(
                eligibilityTimeConstantMs = 10_000.0,
                learningRateNanoAmps = 0.1,
                maximumWeightChangePerRewardNanoAmps = 0.5,
                maximumWeightNanoAmps = 2.0,
            ),
        ).apply {
            val parameters = NeuronParameters(
                restingPotentialMv = -70.0,
                resetPotentialMv = -70.0,
                thresholdPotentialMv = -69.0,
                membraneTimeConstantMs = 20.0,
                membraneResistanceMegaOhms = 10.0,
                refractoryPeriodMs = 0.0,
            )
            addNeuron(LifNeuron("pre", parameters))
            addNeuron(LifNeuron("post", parameters))
            addSynapse(Synapse("ex", "pre", "post", SynapseType.EXCITATORY, 1.0))
            step(mapOf("pre" to 100.0))
            step()
            step(mapOf("post" to 100.0))
        }
        val initialTick = network.tick
        val buffer = TemporalRecordingBuffer()
        val scheduler = SimulationScheduler(
            network = network,
            scope = scope,
            config = SimulationSchedulerConfig(stepIntervalMs = 2, observationIntervalSteps = 1),
            temporalRecordingBuffer = buffer,
        )

        try {
            scheduler.start()
            // Eligibility is sampled only after simulation time advances to an observation boundary.
            withTimeout(2_000) { scheduler.frames.first { it.snapshot.tick > initialTick } }
            scheduler.pause()
            val baselineWeight = buffer.snapshot().synapticWeightBaseline
                ?.entries?.single()?.weightNanoAmps
            assertEquals(1.0, baselineWeight)

            val reward = scheduler.applyReward(RewardSignal(1.0))
            assertEquals(1, reward.modifiedSynapseCount)
            scheduler.stop()

            val recording = buffer.snapshot()
            assertEquals("ex", recording.synapticWeightEvents.single().synapseId)
            assertEquals(1.0, recording.synapticWeightEvents.single().previousWeightNanoAmps)
            assertTrue(recording.synapticWeightEvents.single().newWeightNanoAmps > 1.0)
            assertTrue(recording.eligibilitySnapshots.any { it.synapseId == "ex" })
            assertEquals(0L, recording.droppedSynapticWeightEvents)
            assertEquals(0L, recording.droppedEligibilitySnapshots)
            assertTrue(recording.isFrozen)
        } finally {
            scheduler.close()
            scope.cancel()
        }
    }

}
