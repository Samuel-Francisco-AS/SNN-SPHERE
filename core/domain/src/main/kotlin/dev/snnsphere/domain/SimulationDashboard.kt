package dev.snnsphere.domain

/** Platform-neutral lifecycle state exposed to presentation layers. */
enum class SessionStatus { IDLE, RUNNING, PAUSED, STOPPED, FAILED }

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
    val failureMessage: String? = null,
)
