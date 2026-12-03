package dev.snnsphere.feature.entity

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.CancellationException
import androidx.lifecycle.viewModelScope
import dev.snnsphere.domain.SimulationController
import dev.snnsphere.domain.SimulationDashboard
import dev.snnsphere.domain.MotorState
import dev.snnsphere.domain.StimulusBeacon
import dev.snnsphere.domain.BeaconValence
import dev.snnsphere.domain.HabitatPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class EntityScreenState(
    val dashboard: SimulationDashboard = SimulationDashboard(),
    val motorState: MotorState = MotorState(),
    val beacons: List<StimulusBeacon> = emptyList(),
    val actionMessage: String? = null,
)

class EntityViewModel(
    private val controller: SimulationController,
) : ViewModel() {
    private val mutableState = MutableStateFlow(EntityScreenState())
    val state: StateFlow<EntityScreenState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            controller.dashboard.collect { dashboard ->
                mutableState.value = mutableState.value.copy(dashboard = dashboard)
            }
        }
        viewModelScope.launch {
            controller.motorState.collect { motorState ->
                mutableState.value = mutableState.value.copy(motorState = motorState)
            }
        }
        viewModelScope.launch {
            controller.beacons.collect { beacons ->
                mutableState.value = mutableState.value.copy(beacons = beacons)
            }
        }
    }

    fun start() = dispatch { controller.start() }
    fun pause() = dispatch { controller.pause() }
    fun resume() = dispatch { controller.resume() }
    fun stop() = dispatch { controller.stop() }
    fun stimulate() = dispatch { controller.stimulate() }
    fun addBeacon(position: HabitatPoint, valence: BeaconValence) = dispatch { controller.addBeacon(position, valence, 0.5) }
    fun updateBeacon(beacon: StimulusBeacon) = dispatch { controller.updateBeacon(beacon) }
    fun removeBeacon(id: String) = dispatch { controller.removeBeacon(id) }

    fun dismissMessage() {
        mutableState.value = mutableState.value.copy(actionMessage = null)
    }

    private fun dispatch(action: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                action()
                mutableState.value = mutableState.value.copy(actionMessage = null)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                mutableState.value = mutableState.value.copy(
                    actionMessage = error.message ?: "Não foi possível executar a ação.",
                )
            }
        }
    }
}
