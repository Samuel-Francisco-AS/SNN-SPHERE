package dev.snnsphere.neural

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ClosedSendChannelException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.max

/** Lifecycle state of a continuous simulation session. */
enum class SimulationStatus {
    IDLE,
    RUNNING,
    PAUSED,
    STOPPED,
    FAILED,
}

/** Runtime pacing and observation policy. */
data class SimulationSchedulerConfig(
    /** Minimum wall-clock interval between simulation-step start deadlines. */
    val stepIntervalMs: Long = 1L,
    /** Publish the latest snapshot and aggregated metrics after this many steps. */
    val observationIntervalSteps: Int = 10,
    /** Number of spike batches retained for slow collectors before oldest batches are dropped. */
    val spikeBatchBufferCapacity: Int = 64,
    /** Maximum number of pending commands before producers experience backpressure. */
    val commandBufferCapacity: Int = 256,
    /** Detailed timing collection; disabled by default to avoid measurement overhead. */
    val profilingEnabled: Boolean = false,
    /** Diagnostic switch: bypasses per-contribution synaptic-current recording in the simulation hot path. */
    val captureSynapticCurrents: Boolean = true,
    /** Maximum ticks per current-peak aggregation window; partial windows flush when capture pauses or stops. */
    val synapticCurrentSampleIntervalTicks: Int = 20,
) {
    init {
        require(stepIntervalMs >= 1L) { "Step interval must be at least one millisecond." }
        require(observationIntervalSteps >= 1) { "Observation interval must be at least one step." }
        require(spikeBatchBufferCapacity >= 1) { "Spike batch buffer capacity must be positive." }
        require(commandBufferCapacity >= 1) { "Command buffer capacity must be positive." }
        require(synapticCurrentSampleIntervalTicks >= 1) { "Synaptic current sample interval must be positive." }
    }
}

/** Aggregated technical and neural activity measurements for one observation window. */
data class SimulationMetrics(
    val tick: Long,
    val simulationTimeMs: Double,
    val windowDurationMs: Double,
    val stepsPerSecond: Double,
    val averageStepDurationNanos: Long,
    val maximumStepDurationNanos: Long,
    val spikesInWindow: Int,
    val spikesPerSecond: Double,
    /** Simulated milliseconds divided by elapsed wall-clock milliseconds. */
    val realTimeFactor: Double,
    val profilingEnabled: Boolean = false,
    val averageDeliveryAndActivationNanos: Long = 0L,
    val averageSpontaneousGenerationNanos: Long = 0L,
    val averageStimulusAggregationNanos: Long = 0L,
    val averageNeuronIntegrationNanos: Long = 0L,
    val averageSynapseDecayNanos: Long = 0L,
    val averageCleanupNanos: Long = 0L,
    val averageSchedulerWaitNanos: Long = 0L,
    val averageSnapshotBuildNanos: Long = 0L,
    val averageUnattributedNanos: Long = 0L,
)

/** Consistent snapshot/metrics pair published to observers. */
data class SimulationFrame(
    val snapshot: NetworkSnapshot,
    val metrics: SimulationMetrics,
    /** All spikes emitted during the observation window, not only the final tick. */
    val spikesInWindow: List<SpikeEvent> = emptyList(),
)

/**
 * Coroutine-driven continuous scheduler for [SpikingNeuralNetwork].
 *
 * A single actor owns every access to the network, preserving its single-thread-confined
 * contract while commands arrive safely from UI, sensors, or other application layers.
 * The caller owns [scope] and must cancel it when its containing component is destroyed.
 *
 * Snapshot frames use StateFlow (latest-value/conflated semantics). Spike batches use a
 * bounded SharedFlow that drops the oldest batch when collectors cannot keep up.
 * Simulation time is independent from wall-clock pacing; this class never performs
 * catch-up bursts after a slow step.
 */
class SimulationScheduler(
    private val network: SpikingNeuralNetwork,
    private val scope: CoroutineScope,
    private val config: SimulationSchedulerConfig = SimulationSchedulerConfig(),
    val temporalRecordingBuffer: TemporalRecordingBuffer = TemporalRecordingBuffer(),
) {
    private sealed interface Command {
        val reply: CompletableDeferred<Unit>
        data class Start(override val reply: CompletableDeferred<Unit>) : Command
        data class Pause(override val reply: CompletableDeferred<Unit>) : Command
        data class Resume(override val reply: CompletableDeferred<Unit>) : Command
        data class Stop(override val reply: CompletableDeferred<Unit>) : Command
        data class ScheduleStimulus(
            val stimulus: ExternalStimulus,
            override val reply: CompletableDeferred<Unit>,
        ) : Command
        data class ScheduleStimulusForNextStep(
            val stimulus: ExternalStimulus,
            override val reply: CompletableDeferred<Unit>,
        ) : Command
        data class SubmitCurrents(
            val currents: Map<String, Double>,
            override val reply: CompletableDeferred<Unit>,
        ) : Command
        data class ExportLearnedState(
            val stateReply: CompletableDeferred<LearnedNetworkState>,
            override val reply: CompletableDeferred<Unit> = CompletableDeferred(),
        ) : Command
        data class RestoreLearnedState(
            val state: LearnedNetworkState,
            override val reply: CompletableDeferred<Unit>,
        ) : Command
        data class ApplyReward(
            val signal: RewardSignal,
            val resultReply: CompletableDeferred<RewardApplicationResult>,
            override val reply: CompletableDeferred<Unit>,
        ) : Command
        data class Shutdown(override val reply: CompletableDeferred<Unit>) : Command
    }

    private val commands = Channel<Command>(config.commandBufferCapacity)
    private val closeMutex = Mutex()

    private val mutableStatus = MutableStateFlow(SimulationStatus.IDLE)
    val status: StateFlow<SimulationStatus> = mutableStatus.asStateFlow()

    private val mutableFailure = MutableStateFlow<String?>(null)
    val failure: StateFlow<String?> = mutableFailure.asStateFlow()

    private val initialMetrics = SimulationMetrics(
        tick = 0L,
        simulationTimeMs = 0.0,
        windowDurationMs = 0.0,
        stepsPerSecond = 0.0,
        averageStepDurationNanos = 0L,
        maximumStepDurationNanos = 0L,
        spikesInWindow = 0,
        spikesPerSecond = 0.0,
        realTimeFactor = 0.0,
        profilingEnabled = config.profilingEnabled,
    )
    private val mutableMetrics = MutableStateFlow(initialMetrics)
    val metrics: StateFlow<SimulationMetrics> = mutableMetrics.asStateFlow()

    private val mutableFrames = MutableStateFlow(
        SimulationFrame(snapshot = network.snapshot(), metrics = initialMetrics),
    )
    val frames: StateFlow<SimulationFrame> = mutableFrames.asStateFlow()

    private val mutableSpikeBatches = MutableSharedFlow<List<SpikeEvent>>(
        replay = 0,
        extraBufferCapacity = config.spikeBatchBufferCapacity,
        onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST,
    )
    val spikeBatches: SharedFlow<List<SpikeEvent>> = mutableSpikeBatches.asSharedFlow()

    init {
        temporalRecordingBuffer.configureSynapses(network.synapseDescriptors())
    }

    private val actorJob: Job = scope.launch(Dispatchers.Default) { runActor() }.also { job ->
        job.invokeOnCompletion { cause ->
            val terminalError = IllegalStateException(
                "The simulation actor is no longer available.",
                cause,
            )
            commands.close(terminalError)
            while (true) {
                val pending = commands.tryReceive().getOrNull() ?: break
                pending.reply.completeExceptionally(terminalError)
            }
        }
    }

    /** Starts an idle session. Use [resume] after pausing. */
    suspend fun start() = request { Command.Start(it) }

    /** Pauses without resetting neuron state, pending deliveries, or simulation time. */
    suspend fun pause() = request { Command.Pause(it) }

    /** Resumes a paused session without resetting its state. */
    suspend fun resume() = request { Command.Resume(it) }

    /** Stops the session permanently without implicitly resetting the network. */
    suspend fun stop() = request { Command.Stop(it) }

    /** Safely schedules a stimulus on the network actor, including while the session is paused. */
    suspend fun scheduleStimulus(stimulus: ExternalStimulus) =
        request { Command.ScheduleStimulus(stimulus, it) }

    /**
     * Schedules a multi-step stimulus relative to the network clock.
     * The actor assigns the current tick when it processes the command, so callers
     * do not need to read a potentially conflated observation frame.
     */
    suspend fun scheduleStimulusForNextStep(
        id: String,
        targetNeuronIds: Set<String>,
        currentNanoAmps: Double,
        durationSteps: Int = 1,
    ) {
        val template = ExternalStimulus(
            id = id,
            targetNeuronIds = targetNeuronIds,
            currentNanoAmps = currentNanoAmps,
            startTick = 0L,
            durationSteps = durationSteps,
        )
        request { Command.ScheduleStimulusForNextStep(template, it) }
    }

    /**
     * Queues immediate one-step currents for the next simulation step.
     * Multiple submissions targeting the same neuron before a step are summed.
     */
    suspend fun submitExternalCurrents(currentsNanoAmps: Map<String, Double>) {
        require(currentsNanoAmps.values.all { it.isFinite() }) {
            "All submitted currents must be finite."
        }
        request { Command.SubmitCurrents(currentsNanoAmps.toMap(), it) }
    }

    /** Exports learned weights on the network actor, avoiding concurrent access to the network. */
    suspend fun exportLearnedState(): LearnedNetworkState {
        val stateReply = CompletableDeferred<LearnedNetworkState>()
        val reply = CompletableDeferred<Unit>()
        commands.send(Command.ExportLearnedState(stateReply, reply))
        reply.await()
        return stateReply.await()
    }

    /** Restores learned weights on the network actor, serialized with simulation ticks. */
    suspend fun restoreLearnedState(state: LearnedNetworkState) =
        request { Command.RestoreLearnedState(state, it) }

    /**
     * Applies an evaluative reward to accumulated eligibility on the network actor.
     * This command never injects current or advances simulation time; it is serialized
     * with ticks and is available while the session is idle, paused, or running.
     */
    suspend fun applyReward(signal: RewardSignal): RewardApplicationResult {
        val resultReply = CompletableDeferred<RewardApplicationResult>()
        val reply = CompletableDeferred<Unit>()
        commands.send(Command.ApplyReward(signal, resultReply, reply))
        reply.await()
        return resultReply.await()
    }

    /** Stops the actor and releases its command channel. The caller still owns [scope]. */
    suspend fun close() = closeMutex.withLock {
        if (!actorJob.isCompleted && mutableStatus.value != SimulationStatus.FAILED) {
            try {
                request { Command.Shutdown(it) }
            } catch (_: ClosedSendChannelException) {
                // The actor completed between the state check and command submission.
            } catch (error: IllegalStateException) {
                if (!actorJob.isCompleted) throw error
                // A failed actor may complete a pending shutdown request exceptionally.
            }
        }
        actorJob.join()
    }

    private suspend fun request(command: (CompletableDeferred<Unit>) -> Command) {
        val reply = CompletableDeferred<Unit>()
        commands.send(command(reply))
        reply.await()
    }

    private suspend fun runActor() {
        var running = false
        var currentSynapticWindowStartMs =
            kotlin.math.floor(network.tick * network.deltaTimeMs / 1_000.0) * 1_000.0
        var nextSynapticWindowEndMs = currentSynapticWindowStartMs + 1_000.0
        val stepIntervalNanos = config.stepIntervalMs * 1_000_000L
        var nextStepDeadlineNanos = 0L
        var pendingCurrents: MutableMap<String, Double> = linkedMapOf()
        var windowStartedAtNanos = System.nanoTime()
        var windowStepCount = 0
        var windowSpikeCount = 0
        var totalStepDurationNanos = 0L
        var maximumStepDurationNanos = 0L
        val stepProfile = if (config.profilingEnabled) NeuralStepProfile() else null
        var deliveryAndActivationNanos = 0L
        var spontaneousGenerationNanos = 0L
        var stimulusAggregationNanos = 0L
        var neuronIntegrationNanos = 0L
        var synapseDecayNanos = 0L
        var cleanupNanos = 0L
        var schedulerWaitNanos = 0L
        var snapshotBuildNanos = 0L
        val windowSpikeEvents = mutableListOf<SpikeEvent>()
        var lastStepSpikes: List<SpikeEvent> = emptyList()
        var plasticityCapture: SynapticPlasticityCapture? = null
        var lastEligibilitySampleTimeMs = network.tick * network.deltaTimeMs

        fun mergeCurrents(currents: Map<String, Double>): String? {
            val unknownNeuron = currents.keys.firstOrNull { !network.containsNeuron(it) }
            if (unknownNeuron != null) return "Unknown neuron '$unknownNeuron' in submitted current input."

            val merged = pendingCurrents.toMutableMap()
            currents.forEach { (id, current) ->
                val combined = (merged[id] ?: 0.0) + current
                if (!combined.isFinite()) {
                    return "Combined external current for '$id' is not finite."
                }
                merged[id] = combined
            }
            pendingCurrents = merged
            return null
        }

        fun publishWindow(flushPartialCurrentSample: Boolean = false) {
            if (flushPartialCurrentSample) {
                val currentObserver = if (config.captureSynapticCurrents) {
                    temporalRecordingBuffer.takeIf { it.isCapturing }
                } else null
                network.flushSynapticCurrentSample(currentObserver)
                val currentSimulationTimeMs = network.tick * network.deltaTimeMs
                if (config.captureSynapticCurrents &&
                    currentSimulationTimeMs > currentSynapticWindowStartMs
                ) {
                    temporalRecordingBuffer.completeSynapticWindow(
                        startTimeMs = currentSynapticWindowStartMs,
                        endTimeMs = currentSimulationTimeMs,
                    )
                    currentSynapticWindowStartMs = currentSimulationTimeMs
                    nextSynapticWindowEndMs =
                        (kotlin.math.floor(currentSimulationTimeMs / 1_000.0) + 1.0) * 1_000.0
                }
            }
            val eligibilitySampleTimeMs = network.tick * network.deltaTimeMs
            if (eligibilitySampleTimeMs > lastEligibilitySampleTimeMs) {
                temporalRecordingBuffer.recordEligibility(
                    network.eligibilityWindowSnapshot(lastEligibilitySampleTimeMs, eligibilitySampleTimeMs),
                )
                lastEligibilitySampleTimeMs = eligibilitySampleTimeMs
            }
            if (windowStepCount == 0) return
            val simulationDurationMs = windowStepCount * network.deltaTimeMs
            val snapshotStartedAt = if (config.profilingEnabled) System.nanoTime() else 0L
            val nextSnapshot = network.snapshot(lastStepSpikes)
            if (config.profilingEnabled) snapshotBuildNanos += System.nanoTime() - snapshotStartedAt
            val now = System.nanoTime()
            val elapsedNanos = max(1L, now - windowStartedAtNanos)
            val elapsedMs = elapsedNanos / 1_000_000.0
            val divisor = max(1, windowStepCount)
            val unattributedNanos = max(0L, elapsedNanos - totalStepDurationNanos - schedulerWaitNanos - snapshotBuildNanos)
            val nextMetrics = SimulationMetrics(
                tick = network.tick,
                simulationTimeMs = network.tick * network.deltaTimeMs,
                windowDurationMs = elapsedMs,
                stepsPerSecond = windowStepCount / (elapsedNanos / 1_000_000_000.0),
                averageStepDurationNanos = totalStepDurationNanos / windowStepCount,
                maximumStepDurationNanos = maximumStepDurationNanos,
                spikesInWindow = windowSpikeCount,
                spikesPerSecond = windowSpikeCount / (elapsedNanos / 1_000_000_000.0),
                realTimeFactor = simulationDurationMs / elapsedMs,
                profilingEnabled = config.profilingEnabled,
                averageDeliveryAndActivationNanos = if (config.profilingEnabled) deliveryAndActivationNanos / divisor else 0L,
                averageSpontaneousGenerationNanos = if (config.profilingEnabled) spontaneousGenerationNanos / divisor else 0L,
                averageStimulusAggregationNanos = if (config.profilingEnabled) stimulusAggregationNanos / divisor else 0L,
                averageNeuronIntegrationNanos = if (config.profilingEnabled) neuronIntegrationNanos / divisor else 0L,
                averageSynapseDecayNanos = if (config.profilingEnabled) synapseDecayNanos / divisor else 0L,
                averageCleanupNanos = if (config.profilingEnabled) cleanupNanos / divisor else 0L,
                averageSchedulerWaitNanos = if (config.profilingEnabled) schedulerWaitNanos / divisor else 0L,
                averageSnapshotBuildNanos = if (config.profilingEnabled) snapshotBuildNanos / divisor else 0L,
                averageUnattributedNanos = if (config.profilingEnabled) unattributedNanos / divisor else 0L,
            )
            val spikesForWindow = if (windowSpikeEvents.isEmpty()) emptyList() else windowSpikeEvents.toList()
            temporalRecordingBuffer.record(nextSnapshot, spikesForWindow)
            mutableMetrics.value = nextMetrics
            mutableFrames.value = SimulationFrame(nextSnapshot, nextMetrics, spikesForWindow)
            if (spikesForWindow.isNotEmpty()) {
                mutableSpikeBatches.tryEmit(spikesForWindow)
            }
            windowSpikeEvents.clear()
            windowStartedAtNanos = System.nanoTime()
            windowStepCount = 0
            windowSpikeCount = 0
            totalStepDurationNanos = 0L
            maximumStepDurationNanos = 0L
            deliveryAndActivationNanos = 0L
            spontaneousGenerationNanos = 0L
            stimulusAggregationNanos = 0L
            neuronIntegrationNanos = 0L
            synapseDecayNanos = 0L
            cleanupNanos = 0L
            schedulerWaitNanos = 0L
            snapshotBuildNanos = 0L
        }

        try {
            while (true) {
                if (!running) {
                    when (val command = commands.receive()) {
                        is Command.Start -> {
                            if (mutableStatus.value != SimulationStatus.IDLE) {
                                command.reply.completeExceptionally(
                                    IllegalStateException("Only an idle session can be started."),
                                )
                            } else {
                                temporalRecordingBuffer.resumeCapture()
                                plasticityCapture = network.beginSynapticPlasticityCapture()
                                temporalRecordingBuffer.attachPlasticityCapture(plasticityCapture!!)
                                lastEligibilitySampleTimeMs = network.tick * network.deltaTimeMs
                                // Anchor the recording at the exact pre-run network state.
                                // This preserves the beginning of the first event interval.
                                temporalRecordingBuffer.record(network.snapshot(), emptyList())
                                running = true
                                windowStartedAtNanos = System.nanoTime()
                                nextStepDeadlineNanos = System.nanoTime() + stepIntervalNanos
                                mutableStatus.value = SimulationStatus.RUNNING
                                command.reply.complete(Unit)
                            }
                        }
                        is Command.Pause -> command.reply.complete(Unit)
                        is Command.Resume -> {
                            if (mutableStatus.value != SimulationStatus.PAUSED) {
                                command.reply.completeExceptionally(
                                    IllegalStateException("Only a paused session can be resumed."),
                                )
                            } else {
                                temporalRecordingBuffer.resumeCapture()
                                running = true
                                windowStartedAtNanos = System.nanoTime()
                                nextStepDeadlineNanos = System.nanoTime() + stepIntervalNanos
                                mutableStatus.value = SimulationStatus.RUNNING
                                command.reply.complete(Unit)
                            }
                        }
                        is Command.Stop -> {
                            publishWindow(flushPartialCurrentSample = true)
                            temporalRecordingBuffer.freezeCapture()
                            plasticityCapture?.close()
                            plasticityCapture = null
                            mutableStatus.value = SimulationStatus.STOPPED
                            command.reply.complete(Unit)
                        }
                        is Command.ScheduleStimulus -> {
                            if (mutableStatus.value == SimulationStatus.STOPPED) {
                                command.reply.completeExceptionally(
                                    IllegalStateException("A stopped session cannot accept new stimuli."),
                                )
                            } else {
                                try {
                                    network.scheduleStimulus(command.stimulus)
                                    command.reply.complete(Unit)
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (error: Exception) {
                                    command.reply.completeExceptionally(error)
                                }
                            }
                        }
                        is Command.ScheduleStimulusForNextStep -> {
                            if (mutableStatus.value == SimulationStatus.STOPPED) {
                                command.reply.completeExceptionally(
                                    IllegalStateException("A stopped session cannot accept new stimuli."),
                                )
                            } else {
                                try {
                                    network.scheduleStimulus(command.stimulus.copy(startTick = network.tick))
                                    command.reply.complete(Unit)
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (error: Exception) {
                                    command.reply.completeExceptionally(error)
                                }
                            }
                        }
                        is Command.SubmitCurrents -> {
                            if (mutableStatus.value == SimulationStatus.STOPPED) {
                                command.reply.completeExceptionally(
                                    IllegalStateException("A stopped session cannot accept new currents."),
                                )
                            } else {
                                val inputError = mergeCurrents(command.currents)
                                if (inputError == null) {
                                    command.reply.complete(Unit)
                                } else {
                                    command.reply.completeExceptionally(IllegalArgumentException(inputError))
                                }
                            }
                        }
                        is Command.ExportLearnedState -> {
                            try {
                                command.stateReply.complete(network.exportLearnedState())
                                command.reply.complete(Unit)
                            } catch (error: Exception) {
                                command.stateReply.completeExceptionally(error)
                                command.reply.completeExceptionally(error)
                            }
                        }
                        is Command.RestoreLearnedState -> {
                            try {
                                network.restoreLearnedState(command.state)
                                command.reply.complete(Unit)
                            } catch (error: Exception) {
                                command.reply.completeExceptionally(error)
                            }
                        }
                        is Command.ApplyReward -> {
                            try {
                                command.resultReply.complete(network.applyReward(command.signal))
                                command.reply.complete(Unit)
                            } catch (error: Exception) {
                                command.resultReply.completeExceptionally(error)
                                command.reply.completeExceptionally(error)
                            }
                        }
                        is Command.Shutdown -> {
                            publishWindow(flushPartialCurrentSample = true)
                            if (mutableStatus.value != SimulationStatus.FAILED) {
                                mutableStatus.value = SimulationStatus.STOPPED
                            }
                            command.reply.complete(Unit)
                            return
                        }
                    }
                } else {
                    val nowNanos = System.nanoTime()
                    val remainingNanos = nextStepDeadlineNanos - nowNanos
                    val waitStartedAt = if (config.profilingEnabled && remainingNanos > 0L) {
                        System.nanoTime()
                    } else {
                        0L
                    }
                    val command = if (remainingNanos > 0L) {
                        // withTimeoutOrNull uses millisecond precision; round up so we never
                        // intentionally wake before the monotonic deadline.
                        val waitMillis = max(1L, (remainingNanos + 999_999L) / 1_000_000L)
                        withTimeoutOrNull(waitMillis) { commands.receive() }
                    } else {
                        // Once overdue, service an already queued command first; otherwise
                        // run one tick immediately. The next deadline is rebased from that
                        // tick's actual start, preventing catch-up bursts.
                        commands.tryReceive().getOrNull()
                    }
                    if (config.profilingEnabled && waitStartedAt != 0L) {
                        schedulerWaitNanos += System.nanoTime() - waitStartedAt
                    }
                    if (command != null) {
                        when (command) {
                            is Command.Start -> command.reply.completeExceptionally(
                                IllegalStateException("The session is already active."),
                            )
                            is Command.Pause -> {
                                publishWindow(flushPartialCurrentSample = true)
                                temporalRecordingBuffer.freezeCapture()
                                running = false
                                mutableStatus.value = SimulationStatus.PAUSED
                                command.reply.complete(Unit)
                            }
                            is Command.Resume -> command.reply.completeExceptionally(
                                IllegalStateException("The session is already running."),
                            )
                            is Command.Stop -> {
                                publishWindow(flushPartialCurrentSample = true)
                                temporalRecordingBuffer.freezeCapture()
                                plasticityCapture?.close()
                                plasticityCapture = null
                                running = false
                                mutableStatus.value = SimulationStatus.STOPPED
                                command.reply.complete(Unit)
                            }
                            is Command.ScheduleStimulus -> {
                                try {
                                    network.scheduleStimulus(command.stimulus)
                                    command.reply.complete(Unit)
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (error: Exception) {
                                    command.reply.completeExceptionally(error)
                                }
                            }
                            is Command.ScheduleStimulusForNextStep -> {
                                try {
                                    network.scheduleStimulus(command.stimulus.copy(startTick = network.tick))
                                    command.reply.complete(Unit)
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (error: Exception) {
                                    command.reply.completeExceptionally(error)
                                }
                            }
                            is Command.SubmitCurrents -> {
                                val inputError = mergeCurrents(command.currents)
                                if (inputError == null) {
                                    command.reply.complete(Unit)
                                } else {
                                    command.reply.completeExceptionally(IllegalArgumentException(inputError))
                                }
                            }
                            is Command.ExportLearnedState -> {
                                try {
                                    command.stateReply.complete(network.exportLearnedState())
                                    command.reply.complete(Unit)
                                } catch (error: Exception) {
                                    command.stateReply.completeExceptionally(error)
                                    command.reply.completeExceptionally(error)
                                }
                            }
                            is Command.RestoreLearnedState -> {
                                try {
                                    network.restoreLearnedState(command.state)
                                    command.reply.complete(Unit)
                                } catch (error: Exception) {
                                    command.reply.completeExceptionally(error)
                                }
                            }
                            is Command.ApplyReward -> {
                                try {
                                    command.resultReply.complete(network.applyReward(command.signal))
                                    command.reply.complete(Unit)
                                } catch (error: Exception) {
                                    command.resultReply.completeExceptionally(error)
                                    command.reply.completeExceptionally(error)
                                }
                            }
                            is Command.Shutdown -> {
                                publishWindow(flushPartialCurrentSample = true)
                                temporalRecordingBuffer.freezeCapture()
                                plasticityCapture?.close()
                                plasticityCapture = null
                                running = false
                                mutableStatus.value = SimulationStatus.STOPPED
                                command.reply.complete(Unit)
                                return
                            }
                        }
                    } else {
                        val currentsForStep = pendingCurrents.toMap()
                        pendingCurrents.clear()
                        stepProfile?.reset()
                        val startedAt = System.nanoTime()
                        val spikes = network.advanceStep(
                            externalCurrentsNanoAmps = currentsForStep,
                            profile = stepProfile,
                            synapticCurrentSampleObserver = if (config.captureSynapticCurrents) {
                                temporalRecordingBuffer.takeIf { it.isCapturing }
                            } else {
                                null
                            },
                            synapticCurrentSampleIntervalTicks = config.synapticCurrentSampleIntervalTicks,
                            synapticWindowAccumulator = if (config.captureSynapticCurrents) {
                                temporalRecordingBuffer.currentSynapticWindowAccumulator()
                            } else {
                                null
                            },
                        )
                        val durationNanos = max(0L, System.nanoTime() - startedAt)
                        val completedSimulationTimeMs = network.tick * network.deltaTimeMs
                        while (completedSimulationTimeMs >= nextSynapticWindowEndMs) {
                            if (config.captureSynapticCurrents) {
                                temporalRecordingBuffer.completeSynapticWindow(
                                    startTimeMs = currentSynapticWindowStartMs,
                                    endTimeMs = nextSynapticWindowEndMs,
                                )
                            }
                            currentSynapticWindowStartMs = nextSynapticWindowEndMs
                            nextSynapticWindowEndMs += 1_000.0
                        }
                        nextStepDeadlineNanos = startedAt + stepIntervalNanos
                        if (stepProfile != null) {
                            deliveryAndActivationNanos += stepProfile.deliveryAndActivationNanos
                            spontaneousGenerationNanos += stepProfile.spontaneousGenerationNanos
                            stimulusAggregationNanos += stepProfile.stimulusAggregationNanos
                            neuronIntegrationNanos += stepProfile.neuronIntegrationNanos
                            synapseDecayNanos += stepProfile.synapseDecayNanos
                            cleanupNanos += stepProfile.cleanupNanos
                        }

                        windowStepCount += 1
                        windowSpikeCount += spikes.size
                        totalStepDurationNanos += durationNanos
                        maximumStepDurationNanos = max(maximumStepDurationNanos, durationNanos)
                        lastStepSpikes = spikes
                        windowSpikeEvents += spikes

                        if (windowStepCount >= config.observationIntervalSteps) {
                            publishWindow()
                        }
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            running = false
            // Flush the last completed observation window before freezing capture.
            publishWindow(flushPartialCurrentSample = true)
            temporalRecordingBuffer.freezeCapture()
            plasticityCapture?.close()
            plasticityCapture = null
            mutableFailure.value = error.message ?: error::class.simpleName
            mutableStatus.value = SimulationStatus.FAILED
        } finally {
            plasticityCapture?.close()
            commands.close()
        }
    }
}
