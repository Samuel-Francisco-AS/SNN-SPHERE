package dev.snnsphere.feature.neural

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import dev.snnsphere.domain.NeuralPolarity
import dev.snnsphere.domain.NeuralStructureSnapshot
import kotlin.math.hypot

private data class NeuralNodePosition(
    val id: String,
    val population: String,
    val polarity: NeuralPolarity,
    val point: Offset,
)

@Composable
fun NeuralObservatoryScreen(
    structure: NeuralStructureSnapshot,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var zoom by remember { mutableFloatStateOf(0.72f) }
    var pan by remember { mutableStateOf(Offset(48f, 48f)) }
    var selectedNeuronId by remember { mutableStateOf<String?>(null) }

    val positions = remember(structure) {
        val groups = structure.neurons.groupBy { it.population ?: "UNASSIGNED" }
        val groupNames = groups.keys.toList()
        buildList {
            groupNames.forEachIndexed { groupIndex, groupName ->
                groups.getValue(groupName).forEachIndexed { neuronIndex, neuron ->
                    add(
                        NeuralNodePosition(
                            id = neuron.id,
                            population = groupName,
                            polarity = neuron.polarity,
                            point = Offset(
                                x = 180f + groupIndex * 300f,
                                y = 150f + neuronIndex * 38f,
                            ),
                        ),
                    )
                }
            }
        }
    }
    val positionsById = remember(positions) { positions.associateBy { it.id } }
    val selected = positionsById[selectedNeuronId]

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF050A12))
            .padding(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    "NEURAL OBSERVATORY",
                    color = Color(0xFFE7F2FF),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    structure.topologyProfileId ?: "Topologia sem perfil nomeado",
                    color = Color(0xFF7F9BB8),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            Button(onClick = onBack) { Text("Voltar") }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "${structure.neuronCount} neurônios  •  ${structure.synapseCount} sinapses",
                color = Color(0xFF9DB2C9),
                style = MaterialTheme.typography.labelMedium,
            )
            Text(
                "Zoom ${(zoom * 100).toInt()}%",
                color = Color(0xFF9DB2C9),
                style = MaterialTheme.typography.labelMedium,
            )
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF080F1A))
                    .pointerInput(positions, pan, zoom) {
                        detectTransformGestures { _, panChange, zoomChange, _ ->
                            pan += panChange
                            zoom = (zoom * zoomChange).coerceIn(0.25f, 3.5f)
                        }
                    }
                    .pointerInput(positions, pan, zoom) {
                        detectTapGestures { tap ->
                            val worldPoint = Offset(
                                x = (tap.x - pan.x) / zoom,
                                y = (tap.y - pan.y) / zoom,
                            )
                            selectedNeuronId = positions.minByOrNull { node ->
                                hypot(
                                    node.point.x - worldPoint.x,
                                    node.point.y - worldPoint.y,
                                )
                            }?.takeIf { node ->
                                hypot(
                                    node.point.x - worldPoint.x,
                                    node.point.y - worldPoint.y,
                                ) <= 24f
                            }?.id
                        }
                    },
            ) {
                val left = -pan.x / zoom
                val top = -pan.y / zoom
                val right = (size.width - pan.x) / zoom
                val bottom = (size.height - pan.y) / zoom
                val visibleIds = positions.asSequence()
                    .filter { node ->
                        node.point.x in (left - 80f)..(right + 80f) &&
                            node.point.y in (top - 80f)..(bottom + 80f)
                    }
                    .map { it.id }
                    .toHashSet()

                withTransform({
                    translate(pan.x, pan.y)
                    scale(zoom, zoom, pivot = Offset.Zero)
                }) {
                    structure.synapses.forEach { synapse ->
                        if (synapse.sourceNeuronId !in visibleIds &&
                            synapse.targetNeuronId !in visibleIds
                        ) return@forEach
                        val source = positionsById[synapse.sourceNeuronId]?.point ?: return@forEach
                        val target = positionsById[synapse.targetNeuronId]?.point ?: return@forEach
                        drawLine(
                            color = if (synapse.polarity == NeuralPolarity.EXCITATORY) {
                                Color(0xFF3F9EBD).copy(alpha = 0.34f)
                            } else {
                                Color(0xFFE18B72).copy(alpha = 0.34f)
                            },
                            start = source,
                            end = target,
                            strokeWidth = 1.1f / zoom,
                        )
                    }
                    positions.forEach { node ->
                        if (node.id !in visibleIds) return@forEach
                        val color = if (node.polarity == NeuralPolarity.EXCITATORY) {
                            Color(0xFF63D4F2)
                        } else {
                            Color(0xFFFFA17D)
                        }
                        drawCircle(
                            color = color.copy(alpha = 0.82f),
                            radius = 5.2f / zoom,
                            center = node.point,
                        )
                        if (node.id == selectedNeuronId) {
                            drawCircle(
                                color = Color.White,
                                radius = 11f / zoom,
                                center = node.point,
                                style = Stroke(width = 2f / zoom),
                            )
                        }
                    }
                }
            }
            Surface(
                modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
                color = Color(0xDD111D2B),
            ) {
                Text(
                    "Arraste para mover  •  Pinça para zoom  •  Toque em um neurônio",
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    color = Color(0xFFB8C9DB),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            color = Color(0xFF101A27),
        ) {
            Column(Modifier.padding(12.dp)) {
                if (selected == null) {
                    Text(
                        "ANATOMIA ESTRUTURAL",
                        color = Color(0xFF75CBE6),
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Text(
                        "Excitatórios em azul • Inibitórios em âmbar. As arestas são conexões direcionadas reais.",
                        color = Color(0xFF9DB2C9),
                        style = MaterialTheme.typography.bodySmall,
                    )
                } else {
                    Text(
                        selected.id,
                        color = Color(0xFFE7F2FF),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        "População: ${selected.population}  •  Polaridade: ${selected.polarity.name}",
                        color = Color(0xFF9DB2C9),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        "A anatomia é estática nesta etapa; atividade e pesos dinâmicos serão integrados nas etapas seguintes.",
                        color = Color(0xFF71879F),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
    }
}
