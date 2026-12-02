package dev.snnsphere.feature.entity

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.snnsphere.domain.SessionStatus
import dev.snnsphere.domain.BeaconValence
import dev.snnsphere.domain.HabitatPoint
import dev.snnsphere.domain.StimulusBeacon
import java.util.Locale

private enum class EntityPage { HABITAT, DIAGNOSTICS }

@Composable
fun ImmersiveEntityScreen(
    state: EntityScreenState,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onStimulate: () -> Unit,
    onDismissMessage: () -> Unit,
    onAddBeacon: (HabitatPoint, BeaconValence) -> Unit,
    onUpdateBeacon: (StimulusBeacon) -> Unit,
    onRemoveBeacon: (String) -> Unit,
) {
    var page by rememberSaveable { mutableStateOf(EntityPage.HABITAT) }
    val dashboard = state.dashboard
    val active = dashboard.status == SessionStatus.RUNNING
    val activity = (dashboard.spikesPerSecond / 30.0).toFloat().coerceIn(0f, 1f)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF05070B))
            .safeDrawingPadding()
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text("SNN / SPHERE", color = Color(0xFFEAF2FC), fontSize = 13.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 2.2.sp)
                Text(if (page == EntityPage.HABITAT) "HABITAT EXPERIMENTAL" else "OBSERVABILIDADE DO RUNTIME",
                    color = Color(0xFF66778C), fontSize = 8.sp, letterSpacing = 1.3.sp)
            }
            StatusPill(status = dashboard.status)
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            when (dashboard.status) {
                SessionStatus.IDLE -> Button(onClick = onStart, modifier = Modifier.weight(1f).height(40.dp)) { Text("Iniciar") }
                SessionStatus.RUNNING -> Button(onClick = onPause, modifier = Modifier.weight(1f).height(40.dp)) { Text("Pausar") }
                SessionStatus.PAUSED -> Button(onClick = onResume, modifier = Modifier.weight(1f).height(40.dp)) { Text("Retomar") }
                SessionStatus.STOPPED -> Button(onClick = onStart, enabled = false, modifier = Modifier.weight(1f).height(40.dp)) { Text("Encerrada") }
                SessionStatus.FAILED -> Button(onClick = onStart, enabled = false, modifier = Modifier.weight(1f).height(40.dp)) { Text("Falha") }
            }
            OutlinedButton(
                onClick = onStimulate,
                enabled = dashboard.status in setOf(SessionStatus.RUNNING, SessionStatus.PAUSED, SessionStatus.IDLE),
                modifier = Modifier.weight(1f).height(40.dp),
            ) { Text("Estimular") }
            OutlinedButton(
            onClick = onStop,
            enabled = dashboard.status == SessionStatus.RUNNING || dashboard.status == SessionStatus.PAUSED,
            modifier = Modifier.weight(1f).height(40.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF9AAABD)),
        ) { Text("Encerrar", fontSize = 10.sp) }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PageTab("Habitat", page == EntityPage.HABITAT, Modifier.weight(1f)) { page = EntityPage.HABITAT }
            PageTab("Diagnósticos", page == EntityPage.DIAGNOSTICS, Modifier.weight(1f)) { page = EntityPage.DIAGNOSTICS }
        }

        when (page) {
            EntityPage.HABITAT -> {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    var placementValence by rememberSaveable { mutableStateOf<BeaconValence?>(null) }
                    var selectedBeaconId by rememberSaveable { mutableStateOf<String?>(null) }
                    BoxWithConstraints(
                        Modifier.fillMaxSize().pointerInput(placementValence, selectedBeaconId, state.beacons) {
                            detectTapGestures { tap ->
                                val position = HabitatPoint(
                                    (tap.x / size.width).coerceIn(0f, 1f).toDouble(),
                                    (tap.y / size.height).coerceIn(0f, 1f).toDouble(),
                                )
                                val selected = state.beacons.firstOrNull { it.id == selectedBeaconId }
                                if (selected != null) {
                                    onUpdateBeacon(selected.copy(position = position))
                                    selectedBeaconId = null
                                } else {
                                    placementValence?.let { valence ->
                                        onAddBeacon(position, valence)
                                        placementValence = null
                                    }
                                }
                            }
                        },
                    ) {
                        SphereHabitat(
                            activity = activity,
                            isRunning = active,
                            motorState = state.motorState,
                            modifier = Modifier.fillMaxSize(),
                        )
                        state.beacons.forEach { beacon ->
                            // Marker appearance follows stable identity, never reward valence.
                            val color = if (beacon.id.endsWith("-1")) Color(0xFF54E69A) else Color(0xFFFF6478)
                            Box(
                                Modifier.offset(
                                    x = maxWidth * beacon.position.x.toFloat() - 10.dp,
                                    y = maxHeight * beacon.position.y.toFloat() - 10.dp,
                                ).size(20.dp).background(color.copy(alpha = if (beacon.isActive) 1f else 0.3f), CircleShape),
                            )
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { placementValence = BeaconValence.POSITIVE }, modifier = Modifier.weight(1f)) {
                            Text(if (placementValence == BeaconValence.POSITIVE) "Toque no habitat: +" else "+ Beacon", fontSize = 10.sp)
                        }
                        OutlinedButton(onClick = { placementValence = BeaconValence.NEGATIVE }, modifier = Modifier.weight(1f)) {
                            Text(if (placementValence == BeaconValence.NEGATIVE) "Toque no habitat: −" else "− Beacon", fontSize = 10.sp)
                        }
                    }
                    Column(Modifier.align(Alignment.BottomStart).padding(bottom = 28.dp)) {
                        state.beacons.forEach { beacon ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            val sign = if (beacon.valence == BeaconValence.POSITIVE) "+" else "−"
                            Text("${sign} ${beacon.id} • ${String.format(Locale.US, "%.1f", beacon.intensity)}",
                                color = Color(0xFFB7C7D8), fontSize = 9.sp)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { onUpdateBeacon(beacon.copy(intensity = (beacon.intensity - 0.1).coerceAtLeast(0.1))) }) { Text("−", color = Color.White) }
                                TextButton(onClick = { onUpdateBeacon(beacon.copy(intensity = (beacon.intensity + 0.1).coerceAtMost(1.0))) }) { Text("+", color = Color.White) }
                                TextButton(onClick = { selectedBeaconId = beacon.id; placementValence = null }) { Text("Mover", color = Color.White) }
                                TextButton(onClick = { onUpdateBeacon(beacon.copy(isActive = !beacon.isActive)) }) { Text(if (beacon.isActive) "On" else "Off", color = Color.White) }
                                TextButton(onClick = { onUpdateBeacon(beacon.copy(valence = if (beacon.valence == BeaconValence.POSITIVE) BeaconValence.NEGATIVE else BeaconValence.POSITIVE)) }) { Text("↔", color = Color.White) }
                                TextButton(onClick = { onRemoveBeacon(beacon.id); if (selectedBeaconId == beacon.id) selectedBeaconId = null }) { Text("×", color = Color(0xFFFF8794)) }
                            }
                            }
                        }
                    }
                    Column(
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("SPHERE", color = Color(0xFFB9C8D9), fontSize = 11.sp,
                            fontWeight = FontWeight.Light, letterSpacing = 5.sp)
                        Text(statusDescription(dashboard.status), color = Color(0xFF71839A),
                            fontSize = 8.sp, letterSpacing = 1.2.sp)
                    }
                    Text(
                        "x ${String.format(Locale.US, "%.2f", state.motorState.positionX)}   y ${String.format(Locale.US, "%.2f", state.motorState.positionY)}",
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
                        color = Color(0xFF71839A), fontSize = 9.sp,
                    )
                }
            }
            EntityPage.DIAGNOSTICS -> {
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val spatial = dashboard.spatialDiagnostics
                    DiagnosticCard("ATIVIDADE DA REDE") {
                        DiagnosticValue("Neurônios", dashboard.neuronCount.toString())
                        DiagnosticValue("Tick", dashboard.tick.toString())
                        DiagnosticValue("Disparos / s", String.format(Locale.US, "%.1f", dashboard.spikesPerSecond))
                        DiagnosticValue("Tempo real", String.format(Locale.US, "%.2f×", dashboard.realTimeFactor))
                        DiagnosticValue("Disparos no último tick", dashboard.firingNeuronCount.toString())
                        DiagnosticValue("Neurônios únicos na janela recente", spatial.uniqueActiveNeuronCount.toString())
                        DiagnosticValue(
                            "Ativos por população",
                            spatial.activeNeuronCountsByPopulation.entries
                                .filter { it.value > 0 }
                                .joinToString(" • ") { (population, count) -> "$population: $count" }
                                .ifEmpty { "Nenhum disparo na janela" },
                        )
                    }
                    DiagnosticCard("PERCEPÇÃO ESPACIAL • DEBUG") {
                        DiagnosticValue("Perfil neural", spatial.dynamicsProfile)
                        DiagnosticValue("Taxa populacional", String.format(Locale.US, "%.2f Hz/neuronio", spatial.populationRateHz))
                        DiagnosticValue("Saturação", "${spatial.saturationStatus} • ${String.format(Locale.US, "%.1f%%", spatial.saturationFraction * 100.0)}")
                        DiagnosticValue("Entrada sensorial", "${spatial.sensoryInputStatus} / ${spatial.sensoryResponseStatus}")
                        DiagnosticValue("Posição", "(${String.format(Locale.US, "%.3f", state.motorState.positionX)}, ${String.format(Locale.US, "%.3f", state.motorState.positionY)})")
                        DiagnosticValue("Velocidade", "(${String.format(Locale.US, "%.3f", state.motorState.velocityX)}, ${String.format(Locale.US, "%.3f", state.motorState.velocityY)})")
                        DiagnosticValue("Tempo de simulação", "${String.format(Locale.US, "%.1f", dashboard.simulationTimeMs / 1000.0)} s")
                        DiagnosticValue("Estímulos aceitos", spatial.acceptedStimuli.toString())
                        DiagnosticValue("Amostras neuronais", spatial.acceptedNeuronSamples.toString())
                        DiagnosticValue("Spikes sensoriais", spatial.sensorySpikes.toString())
                        DiagnosticValue("Saída motora", "L ${spatial.motorLeftSpikes} • R ${spatial.motorRightSpikes} • ↑ ${spatial.motorUpSpikes} • ↓ ${spatial.motorDownSpikes}")
                    }
                    DiagnosticCard("MEMÓRIA ESPACIAL • OBSERVAÇÃO") {
                        DiagnosticValue(
                            "Experiências positivas / negativas",
                            "${spatial.memoryPositiveExperienceCount} / ${spatial.memoryNegativeExperienceCount}",
                        )
                        DiagnosticValue(
                            "Evidência positiva local",
                            String.format(Locale.US, "%.4f", spatial.memoryPositiveEvidence),
                        )
                        DiagnosticValue(
                            "Evidência negativa local",
                            String.format(Locale.US, "%.4f", spatial.memoryNegativeEvidence),
                        )
                        DiagnosticValue(
                            "Tendência contextual",
                            String.format(Locale.US, "%+.4f", spatial.memoryPreference),
                        )
                        Text(
                            "Contagens abrangem toda a sessão. Evidências e tendência são ponderadas pela posição atual e pelo tempo de simulação. Esta memória é apenas observacional e não controla o movimento.",
                            color = Color(0xFF60738A),
                            fontSize = 9.sp,
                        )
                    }
                    if (dashboard.performanceProfile.enabled) {
                        val profile = dashboard.performanceProfile
                        DiagnosticCard("PROFILING • MÉDIA POR TICK") {
                            DiagnosticValue("Passo total", "${profile.totalStepNanos / 1_000.0} µs")
                            DiagnosticValue("Integração neuronal", "${profile.neuronIntegrationNanos / 1_000.0} µs")
                            DiagnosticValue("Entrega / ativação", "${profile.deliveryAndActivationNanos / 1_000.0} µs")
                            DiagnosticValue("Snapshot", "${profile.snapshotBuildNanos / 1_000.0} µs")
                            DiagnosticValue("Coordenação", "${profile.unattributedNanos / 1_000.0} µs")
                        }
                    }
                    dashboard.failureMessage?.let { DiagnosticCard("FALHA") { Text(it, color = Color(0xFFFF9EAA), fontSize = 12.sp) } }
                }
            }
        }

        state.actionMessage?.let { message ->
            Surface(color = Color(0xFF281B22), shape = RoundedCornerShape(10.dp), onClick = onDismissMessage) {
                Text(message, color = Color(0xFFFFC6CE), modifier = Modifier.fillMaxWidth().padding(9.dp), fontSize = 11.sp)
            }
            Spacer(Modifier.height(6.dp))
        }

    }
}

@Composable
private fun PageTab(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        modifier = modifier,
        onClick = onClick,
        color = if (selected) Color(0xFF10283A) else Color(0xFF0A1018),
        shape = RoundedCornerShape(11.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (selected) Color(0xFF28799A) else Color(0xFF1B2939)),
    ) {
        Text(label, modifier = Modifier.padding(vertical = 9.dp), color = if (selected) Color(0xFF8DEBFF) else Color(0xFF91A2B7),
            textAlign = TextAlign.Center, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun DiagnosticCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Color(0xFF0A1018),
        shape = RoundedCornerShape(15.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF1B2939)),
    ) {
        Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(title, color = Color(0xFF65C8E8), fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            content()
        }
    }
}

@Composable
private fun DiagnosticValue(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Color(0xFF91A2B7), fontSize = 10.sp)
        Text(value, color = Color(0xFFEAF2FC), fontSize = 10.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun StatusPill(status: SessionStatus) {
    val color = when (status) {
        SessionStatus.RUNNING -> Color(0xFF69D6AE)
        SessionStatus.PAUSED -> Color(0xFFFFC979)
        SessionStatus.FAILED -> Color(0xFFFF8794)
        else -> Color(0xFF8190A3)
    }
    Surface(color = color.copy(alpha = 0.10f), shape = CircleShape) {
        Text(
            when (status) {
                SessionStatus.IDLE -> "AGUARDANDO"
                SessionStatus.RUNNING -> "ATIVA"
                SessionStatus.PAUSED -> "PAUSADA"
                SessionStatus.STOPPED -> "ENCERRADA"
                SessionStatus.FAILED -> "FALHA"
            },
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            color = color, fontSize = 8.sp, letterSpacing = 0.8.sp, fontWeight = FontWeight.Bold,
        )
    }
}

private fun statusDescription(status: SessionStatus) = when (status) {
    SessionStatus.RUNNING -> "ATIVIDADE NEURAL EM CURSO"
    SessionStatus.PAUSED -> "SESSÃO PAUSADA"
    SessionStatus.STOPPED -> "SESSÃO ENCERRADA"
    SessionStatus.FAILED -> "FALHA NA SIMULAÇÃO"
    SessionStatus.IDLE -> "AGUARDANDO INÍCIO"
}
