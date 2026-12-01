package dev.snnsphere.feature.entity

import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.snnsphere.domain.SimulationController

@Composable
fun EntityRoute(controller: SimulationController) {
    val viewModel: EntityViewModel = viewModel(
        factory = EntityViewModelFactory(controller),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    ImmersiveEntityScreen(
        state = state,
        onStart = viewModel::start,
        onPause = viewModel::pause,
        onResume = viewModel::resume,
        onStop = viewModel::stop,
        onStimulate = viewModel::stimulate,
        onDismissMessage = viewModel::dismissMessage,
        onAddBeacon = viewModel::addBeacon,
        onUpdateBeacon = viewModel::updateBeacon,
        onRemoveBeacon = viewModel::removeBeacon,
    )
}
