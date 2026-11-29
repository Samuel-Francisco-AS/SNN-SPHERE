package dev.snnsphere.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.snnsphere.domain.SessionStatus
import dev.snnsphere.domain.SimulationController
import dev.snnsphere.domain.SimulationDashboard
import dev.snnsphere.feature.entity.EntityRoute
import dev.snnsphere.neural.ExternalStimulus
import dev.snnsphere.neural.Network200Factory
import dev.snnsphere.neural.SimulationScheduler
import dev.snnsphere.neural.SimulationStatus
import dev.snnsphere.ui.theme.SphereTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val host = ViewModelProvider(this)[SimulationHostViewModel::class.java]
        setContent {
            SphereTheme {
                EntityRoute(controller = host.controller)
            }
        }
    }
}

/** Activity-retained composition root; viewModelScope owns the scheduler lifecycle. */
class SimulationHostViewModel : ViewModel() {
    val controller: SimulationController = AndroidSimulationController(viewModelScope)
}

private class AndroidSimulationController(
    scope: CoroutineScope,
) : SimulationController {
    private val network = Network200Factory.create(seed = 20261129L).network
    private val scheduler = SimulationScheduler(network = network, scope = scope)

    override val dashboard: StateFlow<SimulationDashboard> = combine(
        scheduler.status,
        scheduler.frames,
        scheduler.failure,
    ) { status, frame, failure ->
        val neural = frame.snapshot
        SimulationDashboard(
            status = status.toDomainStatus(),
            tick = neural.tick,
            simulationTimeMs = neural.simulationTimeMs,
            neuronCount = neural.totalNeuronCount,
            firingNeuronCount = neural.firingNeuronCount,
            spikesPerSecond = frame.metrics.spikesPerSecond,
            realTimeFactor = frame.metrics.realTimeFactor,
            averageStepDurationNanos = frame.metrics.averageStepDurationNanos,
            failureMessage = failure,
        )
    }.stateIn(
        scope = scope,
        started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000),
        initialValue = SimulationDashboard(neuronCount = network.neuronCount),
    )

    override suspend fun start() = scheduler.start()
    override suspend fun pause() = scheduler.pause()
    override suspend fun resume() = scheduler.resume()
    override suspend fun stop() = scheduler.stop()

    override suspend fun stimulate() {
        val tick = dashboard.value.tick
        val neuronId = "neuron-" + (tick % network.neuronCount).toString().padStart(3, '0')
        scheduler.scheduleStimulus(
            ExternalStimulus(
                id = "touch-$tick",
                targetNeuronIds = setOf(neuronId),
                currentNanoAmps = 64.0,
                startTick = tick + 1,
                durationSteps = 8,
            ),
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
