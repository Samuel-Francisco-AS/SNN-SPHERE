package dev.snnsphere.domain

import kotlinx.coroutines.flow.StateFlow

/** Application-facing commands and observable state for one simulation session. */
interface SimulationController {
    val dashboard: StateFlow<SimulationDashboard>
    suspend fun start()
    suspend fun pause()
    suspend fun resume()
    suspend fun stop()
    suspend fun stimulate()
}
