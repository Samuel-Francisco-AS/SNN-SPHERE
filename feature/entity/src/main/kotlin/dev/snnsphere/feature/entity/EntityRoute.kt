package dev.snnsphere.feature.entity

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.snnsphere.domain.SimulationController
import dev.snnsphere.feature.neural.NeuralObservatoryScreen

@Composable
fun EntityRoute(controller: SimulationController) {
    var showNeuralObservatory by remember { mutableStateOf(false) }
    val structure by controller.neuralStructure.collectAsStateWithLifecycle()

    if (showNeuralObservatory) {
        val neuralActivity by controller.neuralActivity.collectAsStateWithLifecycle()
        val neuralTemporalRecording by controller.neuralTemporalRecording.collectAsStateWithLifecycle()
        NeuralObservatoryScreen(
            structure = structure,
            activity = neuralActivity,
            recording = neuralTemporalRecording,
            onBack = { showNeuralObservatory = false },
        )
    } else {
        val viewModel: EntityViewModel = viewModel(
            factory = EntityViewModelFactory(controller),
        )
        val state by viewModel.state.collectAsStateWithLifecycle()
        Box(Modifier.fillMaxSize()) {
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
            Button(
                onClick = { showNeuralObservatory = true },
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 48.dp, end = 12.dp),
            ) {
                Text("Neural Core")
            }
        }
    }
}
