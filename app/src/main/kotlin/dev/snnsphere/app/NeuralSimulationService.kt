package dev.snnsphere.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import dev.snnsphere.domain.SessionStatus
import dev.snnsphere.domain.SimulationController
import dev.snnsphere.domain.SimulationDashboard
import dev.snnsphere.domain.NeuralStructureSnapshot
import dev.snnsphere.domain.NeuralNeuronDescriptor
import dev.snnsphere.domain.NeuralSynapseDescriptor
import dev.snnsphere.domain.NeuralPolarity
import dev.snnsphere.domain.NeuralActivitySnapshot
import dev.snnsphere.domain.NeuralNeuronActivity
import dev.snnsphere.domain.NeuralTemporalRecording
import dev.snnsphere.domain.NeuralTemporalSynapseWindow
import dev.snnsphere.domain.NeuralTemporalSynapseStatistic
import dev.snnsphere.domain.NeuralTemporalSample
import dev.snnsphere.domain.NeuralNeuronState
import dev.snnsphere.domain.NeuralTemporalSpikeEvent
import dev.snnsphere.domain.NeuralTemporalSynapticCurrentEvent
import dev.snnsphere.domain.NeuralSynapticWeightBaseline
import dev.snnsphere.domain.NeuralSynapticWeightBaselineEntry
import dev.snnsphere.domain.NeuralSynapticWeightChangeEvent
import dev.snnsphere.domain.NeuralPlasticityMechanism
import dev.snnsphere.domain.NeuralEligibilityWindowSnapshot
import dev.snnsphere.domain.MotorCommand
import dev.snnsphere.domain.MotorAction
import dev.snnsphere.domain.MotorState
import dev.snnsphere.domain.CompetitiveMotorDecoder
import dev.snnsphere.domain.CompetitiveMotorDecoderConfig
import dev.snnsphere.domain.HabitatPoint
import dev.snnsphere.domain.StimulusBeacon
import dev.snnsphere.domain.BeaconValence
import dev.snnsphere.domain.BeaconSensorEncoder
import dev.snnsphere.domain.BeaconInteractionTask
import dev.snnsphere.domain.BeaconExperimentController
import dev.snnsphere.domain.SensorimotorCriticState
import dev.snnsphere.domain.SensorimotorStateEncoder
import dev.snnsphere.domain.SensorimotorTdCritic
import dev.snnsphere.domain.ExploratoryMotorController
import dev.snnsphere.domain.MotorNeuronPopulations
import dev.snnsphere.domain.SpatialSensoryChannel
import dev.snnsphere.domain.SphereMotor
import dev.snnsphere.domain.SimulationPerformanceProfile
import dev.snnsphere.domain.SpatialDiagnostics
import dev.snnsphere.domain.SpatialExperience
import dev.snnsphere.domain.SpatialExperienceMemory
import dev.snnsphere.domain.SpatialMemoryMotorBias
import dev.snnsphere.domain.SpatialMemoryMotorBiasConfig
import dev.snnsphere.domain.SpatialMemoryInfluenceMode
import dev.snnsphere.neural.Network200Factory
import dev.snnsphere.neural.NetworkDynamicsProfile
import dev.snnsphere.neural.NetworkNeuronPopulation
import dev.snnsphere.neural.NetworkPopulationLayout
import dev.snnsphere.neural.NetworkTopologyProfile
import dev.snnsphere.neural.RewardModulationConfig
import dev.snnsphere.neural.RewardSignal
import dev.snnsphere.neural.StdpConfig
import dev.snnsphere.neural.SimulationScheduler
import dev.snnsphere.neural.SynapseType
import dev.snnsphere.neural.SimulationStatus
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import java.io.File
import java.util.concurrent.atomic.AtomicLong
import java.util.UUID

/**
 * Owns the neural session independently of Activity/Compose lifecycle.
 * Consolidated learned weights are restored across process recreation; transient
 * simulation time, neuron state, pending events and eligibility traces are not.
 */
class NeuralSimulationService : Service() {
    inner class LocalBinder : Binder() {
        val controller: SimulationController get() = simulationController
    }

    private val binder = LocalBinder()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var simulationController: AndroidSimulationController
    private lateinit var notificationManager: NotificationManager
    private lateinit var cpuWakeLock: PowerManager.WakeLock
    @Volatile private var isShuttingDown = false
    @Volatile private var isForeground = false
    private val foregroundReady = CompletableDeferred<Unit>()
    /**
     * Temporary device-validation selection. Revert to BASELINE after the controlled
     * Moto G06 comparison or promote only after reviewing the collected evidence.
     */
    private val selectedDynamicsProfile = NetworkDynamicsProfile.COMBINED_DAMPING

    // Keep consolidated weights isolated by profile and semantic layout version. The
    // legacy files are intentionally left untouched and are never restored here.
    private val learnedStateStore by lazy {
        val fileName = when (selectedDynamicsProfile) {
            NetworkDynamicsProfile.BASELINE ->
                "learned-network-state-baseline-sphere500-directional-topology-v3.bin"
            NetworkDynamicsProfile.COMBINED_DAMPING ->
                "learned-network-state-combined-damping-sphere500-directional-topology-v3.bin"
        }
        LearnedStateFileStore(File(filesDir, fileName))
    }
    private val criticStateStore by lazy {
        val fileName = when (selectedDynamicsProfile) {
            NetworkDynamicsProfile.BASELINE ->
                "sensorimotor-critic-baseline-sphere500-directional-v3.bin"
            NetworkDynamicsProfile.COMBINED_DAMPING ->
                "sensorimotor-critic-combined-damping-sphere500-directional-v3.bin"
        }
        CriticStateFileStore(File(filesDir, fileName))
    }

    override fun onCreate() {
        super.onCreate()
        notificationManager = getSystemService(NotificationManager::class.java)
        cpuWakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "$packageName:NeuralSimulation")
            .apply { setReferenceCounted(false) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            notificationManager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "SNN-SPHERE — simulação neural", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Indica que o motor neural permanece ativo em segundo plano."
                    setShowBadge(false)
                },
            )
        }
        simulationController = AndroidSimulationController(serviceScope) {
            isShuttingDown = true
            isForeground = false
            android.os.Handler(mainLooper).post {
                if (cpuWakeLock.isHeld) cpuWakeLock.release()
                stopForeground(STOP_FOREGROUND_REMOVE)
                notificationManager.cancel(NOTIFICATION_ID)
                stopSelf()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            serviceScope.launch { simulationController.stop() }
            return START_NOT_STICKY
        }
        val notification = buildNotification("Rede neural ativa em segundo plano")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        isForeground = true
        foregroundReady.complete(Unit)
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onDestroy() {
        if (!foregroundReady.isCompleted) foregroundReady.cancel()
        if (cpuWakeLock.isHeld) cpuWakeLock.release()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun buildNotification(message: String): Notification {
        val stopIntent = PendingIntent.getService(
            this, STOP_REQUEST_CODE,
            Intent(this, NeuralSimulationService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIcon = Icon.createWithResource(this, android.R.drawable.ic_menu_close_clear_cancel)
        val openAppIntent = PendingIntent.getActivity(
            this, OPEN_APP_REQUEST_CODE, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("SNN-SPHERE")
            .setContentIntent(openAppIntent)
            .setContentText(message)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(Notification.Action.Builder(stopIcon, "Encerrar simulação", stopIntent).build())
            .build()
    }

    private fun publishNotification(status: SessionStatus) {
        if (isShuttingDown || !isForeground) return
        if (status == SessionStatus.RUNNING) {
            if (!cpuWakeLock.isHeld) cpuWakeLock.acquire()
        } else if (cpuWakeLock.isHeld) {
            cpuWakeLock.release()
        }
        val message = when (status) {
            SessionStatus.RUNNING -> "Rede neural ativa em segundo plano"
            SessionStatus.PAUSED -> "Simulação pausada — sessão preservada"
            SessionStatus.STOPPED -> "Sessão encerrada"
            SessionStatus.FAILED -> "Falha na simulação"
            SessionStatus.IDLE -> "Motor neural disponível"
        }
        notificationManager.notify(NOTIFICATION_ID, buildNotification(message))
    }

    private inner class AndroidSimulationController(
        scope: CoroutineScope,
        private val onStopped: () -> Unit,
    ) : SimulationController {
        private val networkBundle = Network200Factory.create(
            seed = 20261129L,
            profile = selectedDynamicsProfile,
            neuronCount = Network200Factory.LARGE_NETWORK_NEURON_COUNT,
            populationLayout = NetworkPopulationLayout.sphere500Directional(),
            topologyProfile = NetworkTopologyProfile.SPHERE_SENSORIMOTOR_DIRECTIONAL_V3,
            stdpConfig = StdpConfig(
                aPlusNanoAmps = 0.002,
                aMinusNanoAmps = 0.0024,
                tauPlusMs = 20.0,
                tauMinusMs = 20.0,
                maximumWeightNanoAmps = 4.0,
            ),
            rewardModulationConfig = RewardModulationConfig(
                eligibilityTimeConstantMs = 1_000.0,
                learningRateNanoAmps = 0.0002,
                maximumEligibility = 2.0,
                maximumWeightChangePerRewardNanoAmps = 0.002,
                minimumWeightNanoAmps = 0.0,
                maximumWeightNanoAmps = 4.0,
            ),
        )
        private val network = networkBundle.network
        private val neuralStructureSnapshot = MutableStateFlow(
            NeuralStructureSnapshot.create(
                topologyProfileId = networkBundle.topologyProfileId,
                populationLayoutId = networkBundle.populationLayoutId,
                neurons = networkBundle.neuronIds.map { neuronId ->
                    NeuralNeuronDescriptor(
                        id = neuronId,
                        population = networkBundle.neuronIdsByPopulation.entries
                            .firstOrNull { neuronId in it.value }?.key?.name,
                        polarity = when (networkBundle.neuronPolarities.getValue(neuronId)) {
                            dev.snnsphere.neural.NeuronPolarity.EXCITATORY -> NeuralPolarity.EXCITATORY
                            dev.snnsphere.neural.NeuronPolarity.INHIBITORY -> NeuralPolarity.INHIBITORY
                        },
                    )
                },
                synapses = networkBundle.synapses.map { synapse ->
                    NeuralSynapseDescriptor(
                        id = synapse.id,
                        sourceNeuronId = synapse.sourceNeuronId,
                        targetNeuronId = synapse.targetNeuronId,
                        polarity = when (synapse.type) {
                            dev.snnsphere.neural.SynapseType.EXCITATORY -> NeuralPolarity.EXCITATORY
                            dev.snnsphere.neural.SynapseType.INHIBITORY -> NeuralPolarity.INHIBITORY
                        },
                        initialWeightNanoAmps = synapse.weightNanoAmps,
                        delaySteps = synapse.delaySteps,
                    )
                },
            ),
        )
        override val neuralStructure: StateFlow<NeuralStructureSnapshot> =
            neuralStructureSnapshot.asStateFlow()
        private val mutableNeuralActivity = MutableStateFlow(NeuralActivitySnapshot.EMPTY)
        override val neuralActivity: StateFlow<NeuralActivitySnapshot> =
            mutableNeuralActivity.asStateFlow()
        private val mutableNeuralTemporalRecording =
            MutableStateFlow(NeuralTemporalRecording.EMPTY)
        override val neuralTemporalRecording: StateFlow<NeuralTemporalRecording> =
            mutableNeuralTemporalRecording.asStateFlow()

        /**
         * Copies the bounded recorder only at lifecycle boundaries, never on each neural frame.
         * Playback receives domain-owned immutable data and cannot access the live network.
         */
        private suspend fun publishTemporalRecording() {
            val domainRecording = withContext(Dispatchers.Default) {
                val recording = scheduler.temporalRecordingBuffer.snapshot()
                val synapseDescriptors = network.synapseDescriptors()
                NeuralTemporalRecording(
                samples = recording.samples.map { sample ->
                    NeuralTemporalSample(
                        tick = sample.tick,
                        simulationTimeMs = sample.simulationTimeMs,
                        neurons = sample.neurons.map { neuron ->
                            NeuralNeuronState(
                                neuronId = neuron.neuronId,
                                membranePotentialMv = neuron.membranePotentialMv,
                                refractoryRemainingMs = neuron.refractoryRemainingMs,
                            )
                        },
                        spikesThisStep = sample.spikesThisStep.map { spike ->
                            NeuralTemporalSpikeEvent(
                                neuronId = spike.neuronId,
                                simulationTimeMs = spike.simulationTimeMs,
                                tick = spike.tick,
                            )
                        },
                    )
                },
                spikeEvents = recording.spikeEvents.map { spike ->
                    NeuralTemporalSpikeEvent(
                        neuronId = spike.neuronId,
                        simulationTimeMs = spike.simulationTimeMs,
                        tick = spike.tick,
                    )
                },
                synapticCurrentEvents = recording.synapticCurrentEvents.map { event ->
                    NeuralTemporalSynapticCurrentEvent(
                        tick = event.tick,
                        simulationTimeMs = event.simulationTimeMs,
                        synapseId = event.synapseId,
                        sourceNeuronId = event.sourceNeuronId,
                        targetNeuronId = event.targetNeuronId,
                        polarity = if (event.polarity == SynapseType.EXCITATORY) NeuralPolarity.EXCITATORY else NeuralPolarity.INHIBITORY,
                        appliedCurrentNanoAmps = event.appliedCurrentNanoAmps,
                        weightNanoAmps = event.weightNanoAmps,
                        delaySteps = event.delaySteps,
                        aggregationWindowEndTimeMs = event.aggregationWindowEndTimeMs,
                    )
                },
                synapticWindowStatistics = recording.synapticWindowStatistics.map { window ->
                    NeuralTemporalSynapseWindow(
                        startTimeMs = window.startTimeMs,
                        endTimeMs = window.endTimeMs,
                        synapses = window.synapses.mapNotNull { statistic ->
                            val synapse = synapseDescriptors.getOrNull(statistic.synapseIndex)
                                ?: return@mapNotNull null
                            NeuralTemporalSynapseStatistic(
                                synapseId = synapse.id,
                                contributionCount = statistic.contributionCount,
                                excitatoryCount = statistic.excitatoryCount,
                                inhibitoryCount = statistic.inhibitoryCount,
                                meanAbsoluteCurrentNanoAmps = statistic.meanAbsoluteCurrentNanoAmps,
                                minimumAbsoluteCurrentNanoAmps = statistic.minimumAbsoluteCurrentNanoAmps,
                                maximumAbsoluteCurrentNanoAmps = statistic.maximumAbsoluteCurrentNanoAmps,
                            )
                        },
                    )
                },
                recordedThroughTimeMs = recording.recordedThroughTimeMs,
                isFrozen = recording.isFrozen,
                    droppedStateSamples = recording.droppedStateSamples,
                    droppedSpikeEvents = recording.droppedSpikeEvents,
                    droppedSynapticCurrentEvents = recording.droppedSynapticCurrentEvents,
                    observedSynapticCurrentEntries = recording.observedSynapticCurrentEntries,
                    retainedSynapticCurrentEntries = recording.retainedSynapticCurrentEntries,
                    capacityDroppedSynapticCurrentEntries = recording.capacityDroppedSynapticCurrentEntries,
                    expiredSynapticCurrentEntries = recording.expiredSynapticCurrentEntries,
                    observedSynapticCurrentBatches = recording.observedSynapticCurrentBatches,
                    synapticWeightBaseline = recording.synapticWeightBaseline?.let { baseline ->
                        NeuralSynapticWeightBaseline(
                            topologyFingerprint = baseline.topologyFingerprint,
                            simulationTimeMs = baseline.simulationTimeMs,
                            tick = baseline.tick,
                            entries = baseline.entries.map { entry ->
                                NeuralSynapticWeightBaselineEntry(
                                    synapseId = entry.synapseId,
                                    weightNanoAmps = entry.weightNanoAmps,
                                    polarity = if (entry.polarity == SynapseType.EXCITATORY) NeuralPolarity.EXCITATORY else NeuralPolarity.INHIBITORY,
                                )
                            },
                        )
                    },
                    synapticWeightEvents = recording.synapticWeightEvents.map { event ->
                        NeuralSynapticWeightChangeEvent(
                            tick = event.tick,
                            simulationTimeMs = event.simulationTimeMs,
                            synapseId = event.synapseId,
                            previousWeightNanoAmps = event.previousWeightNanoAmps,
                            newWeightNanoAmps = event.newWeightNanoAmps,
                            deltaNanoAmps = event.deltaNanoAmps,
                            mechanism = when (event.mechanism) {
                                dev.snnsphere.neural.PlasticityMechanism.STDP -> NeuralPlasticityMechanism.STDP
                                dev.snnsphere.neural.PlasticityMechanism.HOMEOSTASIS -> NeuralPlasticityMechanism.HOMEOSTASIS
                                dev.snnsphere.neural.PlasticityMechanism.REWARD_MODULATION -> NeuralPlasticityMechanism.REWARD_MODULATION
                            },
                        )
                    },
                    observedSynapticWeightEvents = recording.observedSynapticWeightEvents,
                    retainedSynapticWeightEvents = recording.retainedSynapticWeightEvents,
                    droppedSynapticWeightEvents = recording.droppedSynapticWeightEvents,
                    eligibilitySnapshots = recording.eligibilitySnapshots.map { snapshot ->
                        NeuralEligibilityWindowSnapshot(
                            startTimeMs = snapshot.startTimeMs,
                            endTimeMs = snapshot.endTimeMs,
                            synapseId = snapshot.synapseId,
                            eligibility = snapshot.eligibility,
                        )
                    },
                    droppedEligibilitySnapshots = recording.droppedEligibilitySnapshots,
                )
            }
            mutableNeuralTemporalRecording.value = domainRecording
        }
        private val sensoryNeuronIds = networkBundle.neuronIdsFor(NetworkNeuronPopulation.SENSORY).toSet()
        private val sensorimotorEncoder = SensorimotorStateEncoder(
            sensoryNeuronIds = networkBundle.neuronIdsFor(NetworkNeuronPopulation.SENSORY),
        )
        private val beaconSensoryNeuronIds =
            networkBundle.neuronIdsFor(NetworkNeuronPopulation.SENSORY).subList(64, 96).toSet()
        private val beaconSensorEncoder = BeaconSensorEncoder(
            sensoryNeuronIds = beaconSensoryNeuronIds.toList(),
        )
        private val beaconInteractionTask = BeaconInteractionTask()
        private val beaconExperimentController = BeaconExperimentController(maximumBeacons = 2)
        override val beacons: StateFlow<List<StimulusBeacon>> = beaconExperimentController.beacons

        private val critic = SensorimotorTdCritic(
            learningRate = 0.025,
            discountFactor = 0.97,
            maximumAbsoluteWeight = 4.0,
        )
        private fun criticState(
            state: MotorState,
            target: HabitatPoint,
            beacons: List<StimulusBeacon> = emptyList(),
        ): SensorimotorCriticState {
            val nearestBeacon = beacons.asSequence()
                .filter { it.isActive }
                .map { beacon ->
                    val dx = beacon.position.x - state.positionX
                    val dy = beacon.position.y - state.positionY
                    Triple(beacon, dx, dy)
                }
                .minByOrNull { (_, dx, dy) -> kotlin.math.hypot(dx, dy) }
            val beaconDistance = nearestBeacon?.let { (_, dx, dy) -> kotlin.math.hypot(dx, dy) }
            val beacon = nearestBeacon?.first
            val dx = nearestBeacon?.second ?: 0.0
            val dy = nearestBeacon?.third ?: 0.0
            return SensorimotorCriticState(
                targetErrorX = ((target.x - state.positionX) / 0.59).coerceIn(-1.0, 1.0),
                targetErrorY = ((target.y - state.positionY) / 0.59).coerceIn(-1.0, 1.0),
                velocityX = (state.velocityX / 0.42).coerceIn(-1.0, 1.0),
                velocityY = (state.velocityY / 0.42).coerceIn(-1.0, 1.0),
                beaconBearingX = if (beaconDistance != null && beaconDistance > 1e-9) (dx / beaconDistance).coerceIn(-1.0, 1.0) else 0.0,
                beaconBearingY = if (beaconDistance != null && beaconDistance > 1e-9) (dy / beaconDistance).coerceIn(-1.0, 1.0) else 0.0,
                beaconDistance = if (beaconDistance == null) 0.0 else (beaconDistance / BEACON_MAX_DISTANCE).coerceIn(0.0, 1.0),
                beaconValence = when (beacon?.valence) {
                    BeaconValence.POSITIVE -> 1.0
                    BeaconValence.NEGATIVE -> -1.0
                    null -> 0.0
                },
            )
        }
        private var previousCriticState = criticState(MotorState(), HabitatPoint(0.5, 0.5))
        private val sessionId = UUID.randomUUID().toString()
        // Session-local event memory. The bounded motor bridge is enabled experimentally;
        // it does not alter neural weights and is intentionally not persisted across sessions.
        private val spatialExperienceMemory = SpatialExperienceMemory()
        private val spatialMemoryMotorBias = SpatialMemoryMotorBias(
            memory = spatialExperienceMemory,
            sessionId = sessionId,
            config = SpatialMemoryMotorBiasConfig(
                maximumBiasMagnitude = 0.16,
                gradientProbeDistance = 0.02,
                gradientScale = 0.20,
            ),
        )
        private val spatialMemoryInfluenceMode = SpatialMemoryInfluenceMode.ACTIVE
        private var lastSpatialMemoryBiasCommand = MotorCommand.NEUTRAL
        private val exploratoryMotorController = ExploratoryMotorController(seed = UUID.fromString(sessionId).leastSignificantBits)
        private var lastExplorationCommand = MotorCommand.NEUTRAL
        private var lastNeuralMotorCommand = MotorCommand.NEUTRAL
        // Actor reads only the four explicit motor output populations. Critic TD error
        // modulates eligibility after the action and environment transition.
        private val motorDecoder = CompetitiveMotorDecoder(
            motorNeurons = MotorNeuronPopulations(
                left = networkBundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_LEFT),
                right = networkBundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_RIGHT),
                up = networkBundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_UP),
                down = networkBundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_DOWN),
            ),
            config = CompetitiveMotorDecoderConfig(),
        )
        private val scheduler = SimulationScheduler(
            network = network,
            scope = scope,
            config = dev.snnsphere.neural.SimulationSchedulerConfig(
                profilingEnabled = BuildConfig.DEBUG,
                // Preallocated per-synapse peak aggregation; one compact batch per configured interval, with partial flush on pause/stop; never per-synapse callbacks.
                captureSynapticCurrents = true,
                synapticCurrentSampleIntervalTicks = 20,
            ),
        )
        private val stimulusSequence = AtomicLong(0L)
        private val experienceSequence = AtomicLong(0L)
        private var lastSelectedMotorAction: MotorAction? = null
        private var lastActionScoresHz: Map<MotorAction, Double> = emptyMap()
        private val sphereMotor = SphereMotor()
        private val motorCommand = MutableStateFlow(MotorCommand.NEUTRAL)
        private var lastDecodedNeuralTick = 0L
        private var lastLearningLogNanos = 0L
        private var lastBeaconSensorLogNanos = 0L
        // Low-frequency diagnostic aggregation; no per-tick logging or UI emissions.
        private var diagnosticWindowStartedAtNanos = System.nanoTime()
        private val recruitedSamplesByChannel = LongArray(SpatialSensoryChannel.entries.size)
        private val diagnosticMovementLock = Any()
        private var previousDiagnosticPosition: HabitatPoint? = null
        private var diagnosticPathLength = 0.0
        private var diagnosticPositionSamples = 0L
        private var diagnosticMovingSamples = 0L
        private var diagnosticEdgeSamples = 0L
        private var acceptedSensoryStimuli = 0L
        private var acceptedSensoryNeuronSamples = 0L
        private var sensorySpikeCount = 0L
        private var diagnosticPopulationSpikeCount = 0L
        private var diagnosticSimulationSeconds = 0.0
        private val diagnosticSpikesByNeuron = HashMap<String, Long>()
        private val motorSpikeCounts = LongArray(4)
        private val mutableMotorState = MutableStateFlow(sphereMotor.state)
        override val motorState: StateFlow<MotorState> = mutableMotorState.asStateFlow()

        override suspend fun addBeacon(position: HabitatPoint, valence: BeaconValence, intensity: Double) {
            val beacon = beaconExperimentController.create(position, valence, intensity)
            android.util.Log.i(TAG, "BEACON_CREATED id=${beacon.id} position=(${position.x},${position.y}) valence=$valence intensity=$intensity")
        }

        override suspend fun updateBeacon(beacon: StimulusBeacon) {
            beaconExperimentController.update(beacon)
            android.util.Log.i(TAG, "BEACON_UPDATED id=${beacon.id} valence=${beacon.valence} intensity=${beacon.intensity} position=(${beacon.position.x},${beacon.position.y})")
        }

        override suspend fun removeBeacon(id: String) {
            beaconExperimentController.remove(id)
            android.util.Log.i(TAG, "BEACON_REMOVED id=$id")
        }

        override fun submitMotorCommand(command: MotorCommand) {
            motorCommand.value = command
        }
        private val initialization = CompletableDeferred<Unit>()
        private val initializationFailure = MutableStateFlow<String?>(null)

        private val mutableSpatialDiagnostics = MutableStateFlow(
            SpatialDiagnostics(enabled = BuildConfig.DEBUG),
        )

        override val dashboard: StateFlow<SimulationDashboard> = combine(
            scheduler.status, scheduler.frames, scheduler.failure, initializationFailure, mutableSpatialDiagnostics,
        ) { status, frame, failure, restoreFailure, spatialDiagnostics ->
            val snapshot = frame.snapshot
            SimulationDashboard(
                status = if (restoreFailure != null) SessionStatus.FAILED else status.toDomainStatus(),
                tick = snapshot.tick,
                simulationTimeMs = snapshot.simulationTimeMs,
                neuronCount = snapshot.totalNeuronCount,
                firingNeuronCount = snapshot.firingNeuronCount,
                spikesPerSecond = frame.metrics.spikesPerSecond,
                realTimeFactor = frame.metrics.realTimeFactor,
                averageStepDurationNanos = frame.metrics.averageStepDurationNanos,
                performanceProfile = SimulationPerformanceProfile(
                    enabled = frame.metrics.profilingEnabled,
                    totalStepNanos = frame.metrics.averageStepDurationNanos,
                    deliveryAndActivationNanos = frame.metrics.averageDeliveryAndActivationNanos,
                    spontaneousGenerationNanos = frame.metrics.averageSpontaneousGenerationNanos,
                    stimulusAggregationNanos = frame.metrics.averageStimulusAggregationNanos,
                    neuronIntegrationNanos = frame.metrics.averageNeuronIntegrationNanos,
                    synapseDecayNanos = frame.metrics.averageSynapseDecayNanos,
                    cleanupNanos = frame.metrics.averageCleanupNanos,
                    schedulerWaitNanos = frame.metrics.averageSchedulerWaitNanos,
                    snapshotBuildNanos = frame.metrics.averageSnapshotBuildNanos,
                    unattributedNanos = frame.metrics.averageUnattributedNanos,
                ),
                failureMessage = failure ?: restoreFailure,
                spatialDiagnostics = spatialDiagnostics,
            )
        }.stateIn(scope, SharingStarted.Eagerly, SimulationDashboard(neuronCount = network.neuronCount))

        init {
            android.util.Log.i(
                TAG,
                "Selected network dynamics profile: ${selectedDynamicsProfile.name}; " +
                    "population layout: ${networkBundle.populationLayoutId}; " +
                    "topology profile: ${networkBundle.topologyProfileId}; " +
                    "motor output groups: LEFT/RIGHT/UP/DOWN; learned-state file is dynamics/topology-scoped.",
            )
            scope.launch {
                try {
                    val savedState = learnedStateStore.read()
                    if (savedState != null) {
                        try {
                            scheduler.restoreLearnedState(savedState)
                            android.util.Log.i(
                                TAG,
                                "Restored ${savedState.synapseWeights.size} learned synaptic weights.",
                            )
                        } catch (error: IllegalArgumentException) {
                            if (error.message != "Learned state belongs to a different neural topology.") {
                                throw error
                            }
                            // A topology change intentionally invalidates old synaptic weights.
                            // Keep the current network's safe initial weights and allow startup;
                            // the next explicit start checkpoint will be written for this topology.
                            android.util.Log.w(
                                TAG,
                                "Saved synaptic weights belong to an older neural topology; " +
                                    "starting with initial weights for the current topology.",
                                error,
                            )
                        }
                    } else {
                        android.util.Log.i(TAG, "No learned state found; initial synaptic weights will be used.")
                    }
                    val savedCriticWeights = criticStateStore.read()
                    if (savedCriticWeights != null) {
                        critic.restoreWeights(savedCriticWeights)
                        android.util.Log.i(TAG, "Restored ${savedCriticWeights.size} TD critic weights.")
                    } else {
                        android.util.Log.i(TAG, "No saved TD critic found; zero-value initialization will be used.")
                    }
                    initialization.complete(Unit)
                } catch (error: Throwable) {
                    initializationFailure.value = error.message ?: "Falha ao restaurar o aprendizado salvo."
                    android.util.Log.e(TAG, "Learned-state restoration failed; simulation start is blocked.", error)
                    initialization.completeExceptionally(error)
                }
            }
            scope.launch { dashboard.collect { publishNotification(it.status) } }
            scope.launch {
                scheduler.status.collect { status ->
                    val domainStatus = when (status) {
                        SimulationStatus.IDLE -> SessionStatus.IDLE
                        SimulationStatus.RUNNING -> SessionStatus.RUNNING
                        SimulationStatus.PAUSED -> SessionStatus.PAUSED
                        SimulationStatus.STOPPED -> SessionStatus.STOPPED
                        SimulationStatus.FAILED -> SessionStatus.FAILED
                    }
                    mutableNeuralActivity.value = mutableNeuralActivity.value.copy(status = domainStatus)
                    if (status == SimulationStatus.FAILED) publishTemporalRecording()
                }
            }
            scope.launch {
                scheduler.frames.collect { frame ->
                    // Publish one bounded, immutable projection per scheduler observation frame.
                    // The UI receives latest-value semantics and never touches the neural actor.
                    val spikeCountsByNeuron = frame.spikesInWindow
                        .groupingBy { it.neuronId }
                        .eachCount()
                    val observedNeurons = frame.snapshot.neurons.map { neuron ->
                        NeuralNeuronActivity(
                            neuronId = neuron.neuronId,
                            membranePotentialMv = neuron.membranePotentialMv,
                            refractoryRemainingMs = neuron.refractoryRemainingMs,
                            spikeCountInWindow = spikeCountsByNeuron[neuron.neuronId] ?: 0,
                        )
                    }
                    val activityStatus = when (scheduler.status.value) {
                        SimulationStatus.IDLE -> SessionStatus.IDLE
                        SimulationStatus.RUNNING -> SessionStatus.RUNNING
                        SimulationStatus.PAUSED -> SessionStatus.PAUSED
                        SimulationStatus.STOPPED -> SessionStatus.STOPPED
                        SimulationStatus.FAILED -> SessionStatus.FAILED
                    }
                    mutableNeuralActivity.value = NeuralActivitySnapshot(
                        tick = frame.snapshot.tick,
                        simulationTimeMs = frame.snapshot.simulationTimeMs,
                        status = activityStatus,
                        neurons = observedNeurons,
                        spikeEventsInWindow = frame.spikesInWindow.size,
                        uniqueSpikingNeuronCount = spikeCountsByNeuron.size,
                        spikesPerSecond = frame.metrics.spikesPerSecond,
                    )
                    val elapsedTicks = frame.snapshot.tick - lastDecodedNeuralTick
                    if (elapsedTicks > 0L) {
                        val elapsedSeconds = elapsedTicks * network.deltaTimeMs / 1_000.0
                        val currentMotorState = mutableMotorState.value
                        val actorOutput = motorDecoder.update(
                            spikingNeuronIds = frame.spikesInWindow.map { it.neuronId },
                            elapsedSimulationSeconds = elapsedSeconds,
                            bodyVelocityX = currentMotorState.velocityX,
                            bodyVelocityY = currentMotorState.velocityY,
                        )
                        lastNeuralMotorCommand = actorOutput.command
                        lastExplorationCommand = exploratoryMotorController.nextCommand(
                            state = currentMotorState,
                            deltaSeconds = elapsedSeconds.coerceIn(0.001, 0.5),
                        )
                        // Preserve the established neural/exploration blend as the baseline.
                        // Contextual memory contributes only a small, bounded vector afterward.
                        val baselineHorizontal = actorOutput.command.horizontal * 0.65 +
                            lastExplorationCommand.horizontal * 0.35
                        val baselineVertical = actorOutput.command.vertical * 0.65 +
                            lastExplorationCommand.vertical * 0.35
                        val baselineCommand = MotorCommand(baselineHorizontal, baselineVertical)
                        lastSpatialMemoryBiasCommand = spatialMemoryMotorBias.command(
                            position = HabitatPoint(currentMotorState.positionX, currentMotorState.positionY),
                            simulationTimeMs = frame.snapshot.simulationTimeMs,
                            mode = spatialMemoryInfluenceMode,
                        )
                        motorCommand.value = SpatialMemoryMotorBias.compose(
                            baseline = baselineCommand,
                            memoryBias = lastSpatialMemoryBiasCommand,
                            maximumMagnitude = 1.0,
                        )
                        lastSelectedMotorAction = actorOutput.selectedAction
                        lastActionScoresHz = actorOutput.actionScoresHz

                        if (BuildConfig.DEBUG) {
                            diagnosticPopulationSpikeCount += frame.spikesInWindow.size
                            diagnosticSimulationSeconds += elapsedSeconds
                            frame.spikesInWindow.forEach { spike ->
                                diagnosticSpikesByNeuron[spike.neuronId] =
                                    (diagnosticSpikesByNeuron[spike.neuronId] ?: 0L) + 1L
                            }
                            val activity = actorOutput.populationActivity
                            motorSpikeCounts[0] += activity.leftSpikeCount
                            motorSpikeCounts[1] += activity.rightSpikeCount
                            motorSpikeCounts[2] += activity.upSpikeCount
                            motorSpikeCounts[3] += activity.downSpikeCount
                        }
                        if (BuildConfig.DEBUG) {
                            sensorySpikeCount += frame.spikesInWindow.count {
                                it.neuronId in sensoryNeuronIds
                            }
                        }
                        val currentPosition = HabitatPoint(currentMotorState.positionX, currentMotorState.positionY)
                        // The baseline has no spatial target. Zero target error prevents
                        // an automatic waypoint cue from competing with exploration.
                        val criticTarget = currentPosition
                        val activeBeacons = beaconExperimentController.beacons.value
                        val currentCriticState = criticState(currentMotorState, criticTarget, activeBeacons)
                        val sensorimotorEncoding = sensorimotorEncoder.encode(
                            state = currentMotorState,
                            target = criticTarget,
                        )
                        if (BuildConfig.DEBUG) {
                            val diagnosticChannels = mapOf(
                                dev.snnsphere.domain.SensorimotorStateChannel.TARGET_LEFT to SpatialSensoryChannel.POSITION_LEFT,
                                dev.snnsphere.domain.SensorimotorStateChannel.TARGET_RIGHT to SpatialSensoryChannel.POSITION_RIGHT,
                                dev.snnsphere.domain.SensorimotorStateChannel.TARGET_UP to SpatialSensoryChannel.POSITION_TOP,
                                dev.snnsphere.domain.SensorimotorStateChannel.TARGET_DOWN to SpatialSensoryChannel.POSITION_BOTTOM,
                                dev.snnsphere.domain.SensorimotorStateChannel.VELOCITY_LEFT to SpatialSensoryChannel.VELOCITY_LEFT,
                                dev.snnsphere.domain.SensorimotorStateChannel.VELOCITY_RIGHT to SpatialSensoryChannel.VELOCITY_RIGHT,
                                dev.snnsphere.domain.SensorimotorStateChannel.VELOCITY_UP to SpatialSensoryChannel.VELOCITY_UP,
                                dev.snnsphere.domain.SensorimotorStateChannel.VELOCITY_DOWN to SpatialSensoryChannel.VELOCITY_DOWN,
                            )
                            sensorimotorEncoding.recruitedPerChannel.forEach { (channel, count) ->
                                recruitedSamplesByChannel[diagnosticChannels.getValue(channel).ordinal] += count
                            }
                        }
                        val beaconTargets = beaconSensorEncoder.encode(currentMotorState, activeBeacons)
                        if (BuildConfig.DEBUG) {
                            val nowNanos = System.nanoTime()
                            if (nowNanos - lastBeaconSensorLogNanos >= LEARNING_DIAGNOSTIC_INTERVAL_NANOS) {
                                lastBeaconSensorLogNanos = nowNanos
                                val beaconSensorySpikes = frame.spikesInWindow.count {
                                    it.neuronId in beaconSensoryNeuronIds
                                }
                                android.util.Log.i(
                                    TAG,
                                    "BEACON_SENSORY tick=${frame.snapshot.tick} " +
                                        "activeBeacons=${beaconExperimentController.beacons.value.count { it.isActive }} " +
                                        "recruited=${beaconTargets.size} sensorySpikes=$beaconSensorySpikes",
                                )
                            }
                        }
                        val sensoryTargets = sensorimotorEncoding.recruitedNeuronIds + beaconTargets
                        if (sensoryTargets.isNotEmpty()) {
                            try {
                                // Completion means the network actor accepted the stimulus;
                                // sensory spikes are measured independently as neural response.
                                scheduler.scheduleStimulusForNextStep(
                                    id = "spatial-sense-${frame.snapshot.tick}",
                                    targetNeuronIds = sensoryTargets,
                                    currentNanoAmps = SPATIAL_SENSORY_CURRENT_NANO_AMPS,
                                    durationSteps = elapsedTicks.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                                )
                                if (BuildConfig.DEBUG) {
                                    acceptedSensoryStimuli++
                                    acceptedSensoryNeuronSamples += sensoryTargets.size
                                }
                            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                throw cancelled
                            } catch (error: Exception) {
                                android.util.Log.w(TAG, "Spatial sensory stimulus was rejected at tick ${frame.snapshot.tick}.", error)
                            }
                        }
                        val agentPosition = currentPosition
                        val beaconObservation = beaconInteractionTask.observeTransitions(
                            position = agentPosition,
                            beacons = activeBeacons,
                            simulationTimeMs = frame.snapshot.simulationTimeMs,
                        )
                        val beaconEvents = beaconObservation.entries
                        beaconObservation.exits.forEach { exit ->
                            android.util.Log.i(
                                TAG,
                                "SPATIAL_CONTACT_EXIT tick=${frame.snapshot.tick} " +
                                    "simulationTimeMs=${"%.1f".format(exit.simulationTimeMs)} " +
                                    "beaconId=${exit.beaconId} reason=${exit.reason} " +
                                    "centerDistance=${exit.distance?.let { "%.4f".format(it) } ?: "unavailable"} " +
                                    "surfaceDistance=${exit.surfaceDistance?.let { "%.4f".format(it) } ?: "unavailable"} " +
                                    "minimumCenterDistance=${exit.minimumCenterDistance?.let { "%.4f".format(it) } ?: "unavailable"} " +
                                    "minimumSurfaceDistance=${exit.minimumSurfaceDistance?.let { "%.4f".format(it) } ?: "unavailable"} " +
                                    "position=(${"%.4f".format(exit.position.x)},${"%.4f".format(exit.position.y)})",
                            )
                        }
                        val beaconReward = beaconEvents.sumOf { it.reward }
                        beaconEvents.forEach { event ->
                            val eventSequence = experienceSequence.incrementAndGet()
                            val memoryRecorded = spatialExperienceMemory.record(
                                SpatialExperience(
                                    sessionId = sessionId,
                                    sequence = eventSequence,
                                    beaconId = event.beaconId,
                                    valence = event.valence,
                                    reward = event.reward,
                                    position = event.position,
                                    simulationTimeMs = event.simulationTimeMs,
                                ),
                            )
                            if (memoryRecorded) {
                                android.util.Log.i(TAG, "SPATIAL_MEMORY_RECORDED session=$sessionId event=$eventSequence valence=${event.valence} position=${event.position}")
                            }
                            android.util.Log.i(
                                TAG,
                                "SPATIAL_CONTACT_ENTRY session=$sessionId event=$eventSequence " +
                                    "tick=${frame.snapshot.tick} simulationTimeMs=${"%.1f".format(event.simulationTimeMs)} " +
                                    "beaconId=${event.beaconId} valence=${event.valence} " +
                                    "centerDistance=${"%.4f".format(event.distance)} " +
                                    "surfaceDistance=${"%.4f".format(event.surfaceDistance)} " +
                                    "bodyRadius=${"%.4f".format(event.bodyRadius)} " +
                                    "beaconIntensity=${"%.4f".format(event.beaconIntensity)} " +
                                    "interactionRadius=${"%.4f".format(event.interactionRadius)}",
                            )
                            android.util.Log.i(
                                TAG,
                                "SPATIAL_EXPERIENCE session=$sessionId event=$eventSequence " +
                                    "tick=${frame.snapshot.tick} simulationTimeMs=${"%.1f".format(event.simulationTimeMs)} " +
                                    "beaconId=${event.beaconId} valence=${event.valence} " +
                                    "reward=${"%.4f".format(event.reward)} " +
                                    "position=(${"%.4f".format(event.position.x)},${"%.4f".format(event.position.y)}) " +
                                    "centerDistance=${"%.4f".format(event.distance)} " +
                                    "surfaceDistance=${"%.4f".format(event.surfaceDistance)} " +
                                    "beaconIntensity=${"%.4f".format(event.beaconIntensity)}",
                            )
                        }
                        // Positive Beacons are one-shot outcomes. Negative Beacons remain
                        // available for later contacts, but occupancy deduplication prevents
                        // repeated pulses while the Sphere stays inside the contact zone.
                        beaconExperimentController.consumePositiveContacts(beaconEvents).forEach { beaconId ->
                            android.util.Log.i(TAG, "BEACON_CONSUMED id=$beaconId eventTick=${frame.snapshot.tick}")
                        }
                        beaconEvents.filter { it.valence == BeaconValence.NEGATIVE }.forEach { event ->
                            android.util.Log.i(TAG, "BEACON_RETAINED id=${event.beaconId} eventTick=${frame.snapshot.tick}")
                        }
                        val combinedReward = beaconReward.coerceIn(-1.0, 1.0)
                        val criticTerminal = false
                        val nextCriticState = currentCriticState
                        val tdUpdate = critic.update(
                            state = previousCriticState,
                            reward = combinedReward,
                            nextState = nextCriticState,
                            terminal = criticTerminal,
                        )
                        // A real contact produces one symmetric, one-shot phasic pulse
                        // directly from Beacon valence. Between contacts the existing
                        // TD-error modulation path is preserved.
                        val rewardSignalValue = if (beaconEvents.isNotEmpty()) {
                            combinedReward
                        } else {
                            tdUpdate.tdError.coerceIn(-1.0, 1.0)
                        }
                        val rewardResult = if (kotlin.math.abs(rewardSignalValue) > 1e-9) {
                            scheduler.applyReward(RewardSignal(rewardSignalValue))
                        } else {
                            null
                        }
                        if (beaconEvents.isNotEmpty()) {
                            android.util.Log.i(
                                TAG,
                                "BEACON_REWARD_PULSE tick=${frame.snapshot.tick} " +
                                    "reward=${"%.4f".format(rewardSignalValue)} " +
                                    "modifiedSynapses=${rewardResult?.modifiedSynapseCount ?: 0}",
                            )
                        }
                        val nowNanos = System.nanoTime()
                        if (BuildConfig.DEBUG &&
                            kotlin.math.abs(rewardSignalValue) > 1e-9 &&
                            nowNanos - lastLearningLogNanos >= LEARNING_DIAGNOSTIC_INTERVAL_NANOS
                        ) {
                            lastLearningLogNanos = nowNanos
                            android.util.Log.i(
                                TAG,
                                "LEARNING tick=${frame.snapshot.tick} " +
                                    "reward=${"%.5f".format(combinedReward)} " +
                                    "beaconReward=${"%.5f".format(beaconReward)} " +
                                    "pulseReward=${"%.5f".format(rewardSignalValue)} " +
                                    "pulseSource=${if (beaconEvents.isNotEmpty()) "CONTACT" else "TD"} " +
                                    "value=${"%.5f".format(tdUpdate.currentValue)} " +
                                    "tdError=${"%.5f".format(tdUpdate.tdError)} " +
                                    "modifiedSynapses=${rewardResult?.modifiedSynapseCount ?: 0}",
                            )
                        }
                        previousCriticState = nextCriticState
                        lastDecodedNeuralTick = frame.snapshot.tick
                        if (BuildConfig.DEBUG) logSpatialDiagnosticsIfDue(frame)
                    }
                }
            }
            scope.launch {
                scheduler.status.collectLatest { status ->
                    if (status != SimulationStatus.RUNNING) {
                        motorCommand.value = MotorCommand.NEUTRAL
                        motorDecoder.reset()
                    } else {
                        var previousNanos = System.nanoTime()
                        while (true) {
                            delay(MOTOR_FRAME_INTERVAL_MS)
                            val now = System.nanoTime()
                            val deltaSeconds = ((now - previousNanos) / 1_000_000_000.0)
                                .coerceIn(0.0, MOTOR_MAX_DELTA_SECONDS)
                            previousNanos = now
                            if (deltaSeconds > 0.0) {
                                val nextMotorState = sphereMotor.advance(motorCommand.value, deltaSeconds)
                                mutableMotorState.value = nextMotorState
                                val nextPosition = HabitatPoint(nextMotorState.positionX, nextMotorState.positionY)
                                synchronized(diagnosticMovementLock) {
                                    previousDiagnosticPosition?.let { previous ->
                                        val distance = kotlin.math.hypot(
                                            nextPosition.x - previous.x,
                                            nextPosition.y - previous.y,
                                        )
                                        diagnosticPathLength += distance
                                        if (distance > 1e-5) diagnosticMovingSamples++
                                    }
                                    previousDiagnosticPosition = nextPosition
                                    diagnosticPositionSamples++
                                    val edgeMargin = 0.22
                                    if (nextMotorState.positionX <= edgeMargin ||
                                        nextMotorState.positionX >= 1.0 - edgeMargin ||
                                        nextMotorState.positionY <= edgeMargin ||
                                        nextMotorState.positionY >= 1.0 - edgeMargin
                                    ) diagnosticEdgeSamples++
                                }
                            }
                        }
                    }
                }
            }
            scope.launch {
                while (true) {
                    delay(CHECKPOINT_INTERVAL_MS)
                    if (scheduler.status.value == SimulationStatus.RUNNING) {
                        try {
                            persistLearnedState()
                        } catch (error: Exception) {
                            android.util.Log.e(TAG, "Periodic learned-state checkpoint failed.", error)
                        }
                    }
                }
            }
        }

        private fun logSpatialDiagnosticsIfDue(frame: dev.snnsphere.neural.SimulationFrame) {
            val now = System.nanoTime()
            if (now - diagnosticWindowStartedAtNanos < SPATIAL_DIAGNOSTIC_INTERVAL_NANOS) return

            val channels = SpatialSensoryChannel.entries.joinToString(",") { channel ->
                "${channel.name.lowercase()}=${recruitedSamplesByChannel[channel.ordinal]}"
            }
            val motor = motorDecoder.lastActivity
            val state = mutableMotorState.value
            val populationRateHz = if (diagnosticSimulationSeconds > 0.0) {
                diagnosticPopulationSpikeCount / (network.neuronCount * diagnosticSimulationSeconds)
            } else 0.0
            val saturatedNeuronCount = if (diagnosticSimulationSeconds > 0.0) {
                diagnosticSpikesByNeuron.values.count { it / diagnosticSimulationSeconds >= SATURATION_NEURON_RATE_THRESHOLD_HZ }
            } else 0
            val saturationFraction = saturatedNeuronCount.toDouble() / network.neuronCount
            val activeNeuronCountsByPopulation = NetworkNeuronPopulation.entries.associate { population ->
                population.name.lowercase() to networkBundle.neuronIdsFor(population)
                    .count { neuronId -> diagnosticSpikesByNeuron.containsKey(neuronId) }
            }
            val activePopulationSummary = activeNeuronCountsByPopulation.entries.joinToString(",") { (population, count) ->
                "$population=$count"
            }
            val saturationStatus = when {
                saturationFraction >= SATURATION_POPULATION_FRACTION -> "SATURATED"
                saturationFraction >= ELEVATED_SATURATION_POPULATION_FRACTION -> "ELEVATED"
                else -> "NOT_SATURATED"
            }
            val sensoryInputStatus = if (acceptedSensoryStimuli > 0L) "STIMULI_ACCEPTED" else "NO_STIMULI"
            val sensoryResponseStatus = if (sensorySpikeCount > 0L) "SPIKES_OBSERVED" else "NO_SPIKES"
            val movementMetrics = synchronized(diagnosticMovementLock) {
                val samples = diagnosticPositionSamples
                val metrics = Triple(
                    diagnosticPathLength,
                    if (samples > 0L) diagnosticMovingSamples.toDouble() / samples else 0.0,
                    if (samples > 0L) diagnosticEdgeSamples.toDouble() / samples else 0.0,
                )
                diagnosticPathLength = 0.0
                diagnosticPositionSamples = 0L
                diagnosticMovingSamples = 0L
                diagnosticEdgeSamples = 0L
                previousDiagnosticPosition = HabitatPoint(state.positionX, state.positionY)
                metrics
            }
            // Read-only observation of contextual memory at the Sphere's current location.
            // This value is telemetry only; it does not participate in motor command selection.
            val spatialMemoryEstimate = spatialExperienceMemory.evaluate(
                sessionId = sessionId,
                position = HabitatPoint(state.positionX, state.positionY),
                simulationTimeMs = frame.snapshot.simulationTimeMs,
            )
            mutableSpatialDiagnostics.value = SpatialDiagnostics(
                enabled = true,
                dynamicsProfile = selectedDynamicsProfile.name,
                populationRateHz = populationRateHz,
                uniqueActiveNeuronCount = diagnosticSpikesByNeuron.size,
                activeNeuronCountsByPopulation = activeNeuronCountsByPopulation,
                saturationFraction = saturationFraction,
                saturationStatus = saturationStatus,
                sensoryInputStatus = sensoryInputStatus,
                sensoryResponseStatus = sensoryResponseStatus,
                tick = frame.snapshot.tick,
                positionX = state.positionX,
                positionY = state.positionY,
                velocityX = state.velocityX,
                velocityY = state.velocityY,
                recruitedPerChannel = SpatialSensoryChannel.entries.associateWith {
                    recruitedSamplesByChannel[it.ordinal]
                },
                acceptedStimuli = acceptedSensoryStimuli,
                acceptedNeuronSamples = acceptedSensoryNeuronSamples,
                sensorySpikes = sensorySpikeCount,
                motorLeftSpikes = motorSpikeCounts[0],
                motorRightSpikes = motorSpikeCounts[1],
                motorUpSpikes = motorSpikeCounts[2],
                motorDownSpikes = motorSpikeCounts[3],
                motorLeftRateHz = motor.leftRateHz,
                motorRightRateHz = motor.rightRateHz,
                motorUpRateHz = motor.upRateHz,
                motorDownRateHz = motor.downRateHz,
                memoryPreference = spatialMemoryEstimate.preference,
                memoryPositiveEvidence = spatialMemoryEstimate.positiveEvidence,
                memoryNegativeEvidence = spatialMemoryEstimate.negativeEvidence,
                memoryPositiveExperienceCount = spatialMemoryEstimate.positiveExperienceCount,
                memoryNegativeExperienceCount = spatialMemoryEstimate.negativeExperienceCount,
            )
            android.util.Log.i(
                TAG,
                "SPATIAL_DIAG tick=${frame.snapshot.tick} " +
                    "position=(${"%.3f".format(state.positionX)},${"%.3f".format(state.positionY)}) " +
                    "velocity=(${"%.3f".format(state.velocityX)},${"%.3f".format(state.velocityY)}) " +
                    "pathLength=${"%.4f".format(movementMetrics.first)} " +
                    "movingFraction=${"%.4f".format(movementMetrics.second)} " +
                    "edgeFraction=${"%.4f".format(movementMetrics.third)} " +
                    "profile=${selectedDynamicsProfile.name} topology=${networkBundle.topologyProfileId} " +
                    "populationRateHz=${"%.3f".format(populationRateHz)} " +
                    "uniqueActiveNeurons=${diagnosticSpikesByNeuron.size}/${network.neuronCount} " +
                    "activeByPopulation={$activePopulationSummary} " +
                    "saturationStatus=$saturationStatus saturationFraction=${"%.3f".format(saturationFraction)} " +
                    "recruitmentSamples={$channels} " +
                    "sensoryInput=$sensoryInputStatus sensoryResponse=$sensoryResponseStatus " +
                    "acceptedStimuli=$acceptedSensoryStimuli " +
                    "acceptedNeuronSamples=$acceptedSensoryNeuronSamples " +
                    "sensorySpikes=$sensorySpikeCount " +
                    "motorSpikesWindow=(L:${motorSpikeCounts[0]},R:${motorSpikeCounts[1]}," +
                    "U:${motorSpikeCounts[2]},D:${motorSpikeCounts[3]}) " +
                    "motorRatesHz=(L:${"%.3f".format(motor.leftRateHz)}," +
                    "R:${"%.3f".format(motor.rightRateHz)},U:${"%.3f".format(motor.upRateHz)}," +
                    "D:${"%.3f".format(motor.downRateHz)}) " +
                    "selectedAction=${lastSelectedMotorAction ?: "NONE"} " +
                    "actionScoresHz=${MotorAction.entries.joinToString(",") { action -> "${action.name}:${"%.3f".format(lastActionScoresHz[action] ?: 0.0)}" }} " +
                    "neuralCommand=(${"%.3f".format(lastNeuralMotorCommand.horizontal)},${"%.3f".format(lastNeuralMotorCommand.vertical)}) " +
                    "explorationCommand=(${"%.3f".format(lastExplorationCommand.horizontal)},${"%.3f".format(lastExplorationCommand.vertical)}) " +
                    "memoryMotorBias=(${"%.3f".format(lastSpatialMemoryBiasCommand.horizontal)},${"%.3f".format(lastSpatialMemoryBiasCommand.vertical)}) " +
                    "memoryMotorBiasMagnitude=${"%.4f".format(kotlin.math.hypot(lastSpatialMemoryBiasCommand.horizontal, lastSpatialMemoryBiasCommand.vertical))} " +
                    "memoryInfluenceMode=$spatialMemoryInfluenceMode " +
                    "motorCommand=(${"%.3f".format(motorCommand.value.horizontal)},${"%.3f".format(motorCommand.value.vertical)}) " +
                    "memoryPreference=${"%.4f".format(spatialMemoryEstimate.preference)} " +
                    "memoryPositiveEvidence=${"%.4f".format(spatialMemoryEstimate.positiveEvidence)} " +
                    "memoryNegativeEvidence=${"%.4f".format(spatialMemoryEstimate.negativeEvidence)} " +
                    "memoryExperienceCounts=(positive:${spatialMemoryEstimate.positiveExperienceCount}," +
                    "negative:${spatialMemoryEstimate.negativeExperienceCount})",
            )
            recruitedSamplesByChannel.fill(0L)
            acceptedSensoryStimuli = 0L
            acceptedSensoryNeuronSamples = 0L
            sensorySpikeCount = 0L
            diagnosticPopulationSpikeCount = 0L
            diagnosticSimulationSeconds = 0.0
            diagnosticSpikesByNeuron.clear()
            motorSpikeCounts.fill(0L)
            diagnosticWindowStartedAtNanos = now
        }

        private suspend fun persistLearnedState() {
            val state = scheduler.exportLearnedState()
            learnedStateStore.write(state)
            criticStateStore.write(critic.weightsSnapshot())
        }

        override suspend fun start() {
            initialization.await()
            if (!isForeground) {
                ContextCompat.startForegroundService(
                    this@NeuralSimulationService,
                    Intent(this@NeuralSimulationService, NeuralSimulationService::class.java)
                        .setAction(ACTION_START),
                )
                foregroundReady.await()
            }
            persistLearnedState()
            scheduler.start()
            mutableNeuralTemporalRecording.value = NeuralTemporalRecording.EMPTY.copy(isFrozen = false)
        }
        override suspend fun pause() {
            initialization.await()
            scheduler.pause()
            publishTemporalRecording()
            persistLearnedState()
        }
        override suspend fun resume() {
            initialization.await()
            scheduler.resume()
            // Reuse the already-published immutable history; a full copy is needed only on freeze.
            mutableNeuralTemporalRecording.value =
                mutableNeuralTemporalRecording.value.copy(isFrozen = false)
        }

        override suspend fun stop() {
            try {
                initialization.await()
                scheduler.stop()
                publishTemporalRecording()
                persistLearnedState()
            } finally {
                try {
                    scheduler.close()
                } finally {
                    onStopped()
                }
            }
        }

        override suspend fun stimulate() {
            initialization.await()
            val sequence = stimulusSequence.incrementAndGet()
            val id = "neuron-" + (sequence % network.neuronCount).toString().padStart(3, '0')
            scheduler.scheduleStimulusForNextStep(
                id = "touch-$sequence",
                targetNeuronIds = setOf(id),
                currentNanoAmps = 64.0,
                durationSteps = 8,
            )
        }
    }

    private fun SimulationStatus.toDomainStatus(): SessionStatus = when (this) {
        SimulationStatus.IDLE -> SessionStatus.IDLE
        SimulationStatus.RUNNING -> SessionStatus.RUNNING
        SimulationStatus.PAUSED -> SessionStatus.PAUSED
        SimulationStatus.STOPPED -> SessionStatus.STOPPED
        SimulationStatus.FAILED -> SessionStatus.FAILED
    }

    companion object {
        private const val CHANNEL_ID = "snn_neural_runtime"
        private const val NOTIFICATION_ID = 2001
        private const val STOP_REQUEST_CODE = 2002
        private const val OPEN_APP_REQUEST_CODE = 2003
        private const val ACTION_START = "dev.snnsphere.app.action.START_SIMULATION"
        private const val ACTION_STOP = "dev.snnsphere.app.action.STOP_SIMULATION"
        private const val CHECKPOINT_INTERVAL_MS = 30_000L
        private const val MOTOR_FRAME_INTERVAL_MS = 33L
        private const val MOTOR_MAX_DELTA_SECONDS = 0.05
        private const val SPATIAL_SENSORY_CURRENT_NANO_AMPS = 32.0
        private const val BEACON_MAX_DISTANCE = 0.84
        private const val SPATIAL_DIAGNOSTIC_INTERVAL_NANOS = 10_000_000_000L
        private const val LEARNING_DIAGNOSTIC_INTERVAL_NANOS = 1_000_000_000L
        // 2 ms refractory period: theoretical ceiling is approximately 500 Hz.
        private const val SATURATION_NEURON_RATE_THRESHOLD_HZ = 450.0
        private const val SATURATION_POPULATION_FRACTION = 0.50
        private const val ELEVATED_SATURATION_POPULATION_FRACTION = 0.10
        private const val TAG = "SNN-SPHERE"
    }
}
