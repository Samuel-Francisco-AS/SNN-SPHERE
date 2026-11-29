package dev.snnsphere.feature.entity

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.snnsphere.domain.SimulationController

@Composable
fun EntityRoute(controller: SimulationController) {
    val viewModel: EntityViewModel = viewModel(
        factory = EntityViewModelFactory(controller),
    )
    val state by viewModel.state.collectAsState()
    EntityScreen(
        state = state,
        onStart = viewModel::start,
        onPause = viewModel::pause,
        onResume = viewModel::resume,
        onStop = viewModel::stop,
        onStimulate = viewModel::stimulate,
        onDismissMessage = viewModel::dismissMessage,
    )
}
