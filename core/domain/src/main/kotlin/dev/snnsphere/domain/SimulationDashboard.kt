package dev.snnsphere.domain

/** Platform-neutral lifecycle state exposed to presentation layers. */
enum class SessionStatus { IDLE, RUNNING, PAUSED, STOPPED, FAILED }

/** Optional per-step timing breakdown; all values are nanoseconds. */
data class SimulationPerformanceProfile(
    val enabled: Boolean = false,
    val totalStepNanos: Long = 0L,
    val deliveryAndActivationNanos: Long = 0L,
    val spontaneousGenerationNanos: Long = 0L,
    val stimulusAggregationNanos: Long = 0L,
    val neuronIntegrationNanos: Long = 0L,
    val synapseDecayNanos: Long = 0L,
    val cleanupNanos: Long = 0L,
    val schedulerWaitNanos: Long = 0L,
    val snapshotBuildNanos: Long = 0L,
    val unattributedNanos: Long = 0L,
)


/** Aggregated spatial sensorimotor diagnostics; enabled only by debug builds. */
data class SpatialDiagnostics(
    val enabled: Boolean = false,
    val dynamicsProfile: String = "UNKNOWN",
    val populationRateHz: Double = 0.0,
    /** Distinct neurons that emitted at least one spike since the previous diagnostic snapshot. */
    val uniqueActiveNeuronCount: Int = 0,
    /** Distinct spiking neurons in each named runtime population during that diagnostic window. */
    val activeNeuronCountsByPopulation: Map<String, Int> = emptyMap(),
    val saturationFraction: Double = 0.0,
    val saturationStatus: String = "UNKNOWN",
    val sensoryInputStatus: String = "NO_STIMULI",
    val sensoryResponseStatus: String = "NO_SPIKES",
    val tick: Long = 0L,
    val positionX: Double = 0.5,
    val positionY: Double = 0.5,
    val velocityX: Double = 0.0,
    val velocityY: Double = 0.0,
    val recruitedPerChannel: Map<SpatialSensoryChannel, Long> = emptyMap(),
    val acceptedStimuli: Long = 0L,
    val acceptedNeuronSamples: Long = 0L,
    val sensorySpikes: Long = 0L,
    val motorLeftSpikes: Long = 0L,
    val motorRightSpikes: Long = 0L,
    val motorUpSpikes: Long = 0L,
    val motorDownSpikes: Long = 0L,
    val motorLeftRateHz: Double = 0.0,
    val motorRightRateHz: Double = 0.0,
    val motorUpRateHz: Double = 0.0,
    val motorDownRateHz: Double = 0.0,
    /** Contextual memory estimate at the current Sphere position and simulation time. */
    val memoryPreference: Double = 0.0,
    val memoryPositiveEvidence: Double = 0.0,
    val memoryNegativeEvidence: Double = 0.0,
    /** Session-wide contact counts; distinct from locally weighted evidence. */
    val memoryPositiveExperienceCount: Int = 0,
    val memoryNegativeExperienceCount: Int = 0,
)

/** Small immutable projection; neural implementation details never cross this boundary. */
data class SimulationDashboard(
    val status: SessionStatus = SessionStatus.IDLE,
    val tick: Long = 0L,
    val simulationTimeMs: Double = 0.0,
    val neuronCount: Int = 0,
    /** Spike events in the final simulation tick of the current frame; not a windowed unique-neuron count. */
    val firingNeuronCount: Int = 0,
    val spikesPerSecond: Double = 0.0,
    val realTimeFactor: Double = 0.0,
    val averageStepDurationNanos: Long = 0L,
    val performanceProfile: SimulationPerformanceProfile = SimulationPerformanceProfile(),
    val spatialDiagnostics: SpatialDiagnostics = SpatialDiagnostics(),
    val failureMessage: String? = null,
)
