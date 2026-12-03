package dev.snnsphere.domain

import kotlinx.coroutines.flow.StateFlow
import dev.snnsphere.domain.StimulusBeacon
import dev.snnsphere.domain.BeaconValence

/** Application-facing commands and observable state for one simulation session. */
interface SimulationController {
    /** Static, immutable anatomy captured from the session's actual generated network. */
    val neuralStructure: StateFlow<NeuralStructureSnapshot>
    /** Latest real neural activity, aligned to scheduler observation frames. */
    val neuralActivity: StateFlow<NeuralActivitySnapshot>
    /** Frozen, immutable temporal history for read-only observatory playback. */
    val neuralTemporalRecording: StateFlow<NeuralTemporalRecording>
    val dashboard: StateFlow<SimulationDashboard>
    val beacons: StateFlow<List<StimulusBeacon>>
    val motorState: StateFlow<MotorState>
    fun submitMotorCommand(command: MotorCommand)
    suspend fun start()
    suspend fun pause()
    suspend fun resume()
    suspend fun stop()
    suspend fun addBeacon(position: HabitatPoint, valence: BeaconValence, intensity: Double)
    suspend fun updateBeacon(beacon: StimulusBeacon)
    suspend fun removeBeacon(id: String)
    suspend fun stimulate()
}
