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

/** Small immutable projection; neural implementation details never cross this boundary. */
data class SimulationDashboard(
    val status: SessionStatus = SessionStatus.IDLE,
    val tick: Long = 0L,
    val simulationTimeMs: Double = 0.0,
    val neuronCount: Int = 0,
    val firingNeuronCount: Int = 0,
    val spikesPerSecond: Double = 0.0,
    val realTimeFactor: Double = 0.0,
    val averageStepDurationNanos: Long = 0L,
    val performanceProfile: SimulationPerformanceProfile = SimulationPerformanceProfile(),
    val failureMessage: String? = null,
)
