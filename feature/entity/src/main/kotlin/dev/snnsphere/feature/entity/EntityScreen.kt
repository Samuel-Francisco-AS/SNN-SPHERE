package dev.snnsphere.feature.entity

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.snnsphere.domain.SessionStatus
import dev.snnsphere.domain.SpatialDiagnostics
import dev.snnsphere.domain.SpatialSensoryChannel
import java.util.Locale

@Composable
fun EntityScreen(
    state: EntityScreenState,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onStimulate: () -> Unit,
    onDismissMessage: () -> Unit,
) {
    val dashboard = state.dashboard
    val active = dashboard.status == SessionStatus.RUNNING
    val activity = (dashboard.spikesPerSecond / 30.0).toFloat().coerceIn(0f, 1f)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF05070B))
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    "SNN / SPHERE",
                    color = Color(0xFFEAF2FC),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.6.sp,
                )
                Text(
                    "ENTIDADE NEURAL / HABITAT",
                    color = Color(0xFF66778C),
                    fontSize = 9.sp,
                    letterSpacing = 1.7.sp,
                )
            }
            StatusPill(status = dashboard.status)
        }

        Spacer(Modifier.height(26.dp))
        Text(
            "Uma presença em formação",
            color = Color(0xFFB9C8D9),
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "Observe. Estimule. Explore.",
            color = Color(0xFF66778C),
            fontSize = 12.sp,
            letterSpacing = 0.5.sp,
        )
        Spacer(Modifier.height(8.dp))

        SphereHabitat(
            activity = activity,
            isRunning = active,
            motorState = state.motorState,
            modifier = Modifier
                .fillMaxWidth()
                .height(310.dp),
        )

        Text(
            "SNN / SPHERE",
            color = Color(0xFFEAF2FC),
            fontSize = 22.sp,
            fontWeight = FontWeight.Light,
            letterSpacing = 8.sp,
        )
        Spacer(Modifier.height(5.dp))
        Text(
            "CORPO GEOMÉTRICO  •  FACE NEON",
            color = Color(0xFF5D9CCB),
            fontSize = 8.sp,
            letterSpacing = 1.5.sp,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            when (dashboard.status) {
                SessionStatus.RUNNING -> "ATIVIDADE NEURAL EM CURSO"
                SessionStatus.PAUSED -> "SESSÃO PAUSADA"
                SessionStatus.STOPPED -> "SESSÃO ENCERRADA"
                SessionStatus.FAILED -> "FALHA NA SIMULAÇÃO"
                SessionStatus.IDLE -> "AGUARDANDO INÍCIO"
            },
            color = Color(0xFF7D91A8),
            fontSize = 9.sp,
            letterSpacing = 1.8.sp,
        )

        Spacer(Modifier.height(26.dp))
        MetricsPanel(
            tick = dashboard.tick,
            neurons = dashboard.neuronCount,
            spikesPerSecond = dashboard.spikesPerSecond,
            realTimeFactor = dashboard.realTimeFactor,
        )
        if (dashboard.performanceProfile.enabled) {
            Spacer(Modifier.height(12.dp))
            PerformanceProfilePanel(dashboard.performanceProfile)
        }
        if (dashboard.spatialDiagnostics.enabled) {
            Spacer(Modifier.height(12.dp))
            SpatialDiagnosticsPanel(dashboard.spatialDiagnostics, dashboard.simulationTimeMs)
        }

        dashboard.failureMessage?.let { failure ->
            Spacer(Modifier.height(10.dp))
            Text(
                failure,
                color = Color(0xFFFF9EAA),
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
            )
        }

        Spacer(Modifier.height(22.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when (dashboard.status) {
                SessionStatus.IDLE -> Button(
                    onClick = onStart,
                    modifier = Modifier.weight(1f).height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                ) { Text("Iniciar sessão", fontWeight = FontWeight.SemiBold) }
                SessionStatus.RUNNING -> Button(
                    onClick = onPause,
                    modifier = Modifier.weight(1f).height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                ) { Text("Pausar", fontWeight = FontWeight.SemiBold) }
                SessionStatus.PAUSED -> Button(
                    onClick = onResume,
                    modifier = Modifier.weight(1f).height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                ) { Text("Retomar", fontWeight = FontWeight.SemiBold) }
                SessionStatus.STOPPED -> Button(
                    onClick = onStart,
                    modifier = Modifier.weight(1f).height(52.dp),
                    enabled = false,
                    shape = RoundedCornerShape(16.dp),
                ) { Text("Sessão encerrada") }
                SessionStatus.FAILED -> Button(
                    onClick = onStart,
                    modifier = Modifier.weight(1f).height(52.dp),
                    enabled = false,
                    shape = RoundedCornerShape(16.dp),
                ) { Text("Simulação interrompida") }
            }
            OutlinedButton(
                onClick = onStimulate,
                enabled = dashboard.status == SessionStatus.RUNNING ||
                    dashboard.status == SessionStatus.PAUSED ||
                    dashboard.status == SessionStatus.IDLE,
                modifier = Modifier.weight(1f).height(52.dp),
                shape = RoundedCornerShape(16.dp),
            ) { Text("Enviar estímulo") }
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = onStop,
            enabled = dashboard.status == SessionStatus.RUNNING ||
                dashboard.status == SessionStatus.PAUSED,
            modifier = Modifier.fillMaxWidth().height(46.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF9AAABD)),
        ) {
            Text("Encerrar sessão", fontSize = 12.sp)
        }

        state.actionMessage?.let { message ->
            Spacer(Modifier.height(12.dp))
            Surface(
                color = Color(0xFF281B22),
                shape = RoundedCornerShape(12.dp),
                onClick = onDismissMessage,
            ) {
                Text(
                    message,
                    color = Color(0xFFFFC6CE),
                    modifier = Modifier.padding(12.dp),
                    fontSize = 12.sp,
                )
            }
        }
        Spacer(Modifier.height(22.dp))
        Text(
            "A atividade exibida representa uma simulação computacional.",
            color = Color(0xFF526174),
            fontSize = 10.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))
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
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(6.dp).background(color, CircleShape))
            Spacer(Modifier.size(7.dp))
            Text(
                when (status) {
                    SessionStatus.IDLE -> "AGUARDANDO"
                    SessionStatus.RUNNING -> "ATIVA"
                    SessionStatus.PAUSED -> "PAUSADA"
                    SessionStatus.STOPPED -> "ENCERRADA"
                    SessionStatus.FAILED -> "FALHA"
                },
                color = color,
                fontSize = 9.sp,
                letterSpacing = 1.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun MetricsPanel(
    tick: Long,
    neurons: Int,
    spikesPerSecond: Double,
    realTimeFactor: Double,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Color(0xFF0D131D),
        shape = RoundedCornerShape(20.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF1B2939)),
    ) {
        Row(
            modifier = Modifier.padding(vertical = 17.dp, horizontal = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MetricCell("NEURÔNIOS", if (neurons == 0) "—" else neurons.toString())
            MetricCell("TICK", tick.toString())
            MetricCell("DISPAROS / s", String.format(Locale.US, "%.1f", spikesPerSecond))
            MetricCell("TEMPO REAL", String.format(Locale.US, "%.2f×", realTimeFactor))
        }
    }
}


@Composable
private fun SpatialDiagnosticsPanel(diagnostics: SpatialDiagnostics, simulationTimeMs: Double) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Color(0xFF0A1018),
        shape = RoundedCornerShape(16.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF1B2939)),
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(
                "PERCEPÇÃO ESPACIAL • DEBUG",
                color = Color(0xFF65C8E8),
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.4.sp,
            )
            Spacer(Modifier.height(8.dp))
            Text("PERFIL NEURAL", color = Color(0xFF71839A), fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Text(diagnostics.dynamicsProfile, color = Color(0xFFEAF2FC), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Text("Taxa populacional: ${String.format(Locale.US, "%.2f", diagnostics.populationRateHz)} Hz/neuronio", color = Color(0xFF91A2B7), fontSize = 10.sp)
            Text("Neurônios únicos na janela recente: ${diagnostics.uniqueActiveNeuronCount}", color = Color(0xFFEAF2FC), fontSize = 10.sp)
            Text(
                "Ativos por população: " + diagnostics.activeNeuronCountsByPopulation.entries
                    .filter { it.value > 0 }
                    .joinToString(" • ") { (population, count) -> "$population: $count" }
                    .ifEmpty { "nenhum disparo" },
                color = Color(0xFF91A2B7), fontSize = 9.sp,
            )
            Text(
                "Saturação: ${diagnostics.saturationStatus}  •  ${String.format(Locale.US, "%.1f", diagnostics.saturationFraction * 100.0)}% dos neurônios ≥ 450 Hz",
                color = when (diagnostics.saturationStatus) {
                    "SATURATED" -> Color(0xFFFF8794)
                    "ELEVATED" -> Color(0xFFFFC979)
                    "NOT_SATURATED" -> Color(0xFF69D6AE)
                    else -> Color(0xFF91A2B7)
                },
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Tick ${diagnostics.tick}  •  posição (${String.format(Locale.US, "%.2f", diagnostics.positionX)}, ${String.format(Locale.US, "%.2f", diagnostics.positionY)})",
                color = Color(0xFFEAF2FC),
                fontSize = 10.sp,
            )
            Text(
                "Tempo de simulação: ${String.format(Locale.US, "%.1f", simulationTimeMs / 1000.0)} s",
                color = Color(0xFF91A2B7),
                fontSize = 10.sp,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "MEMÓRIA ESPACIAL • OBSERVAÇÃO",
                color = Color(0xFF65C8E8),
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
            )
            Text(
                "Experiências positivas / negativas: ${diagnostics.memoryPositiveExperienceCount} / ${diagnostics.memoryNegativeExperienceCount}",
                color = Color(0xFFEAF2FC),
                fontSize = 10.sp,
            )
            Text(
                "Evidência positiva local: ${String.format(Locale.US, "%.4f", diagnostics.memoryPositiveEvidence)}",
                color = Color(0xFF91A2B7),
                fontSize = 10.sp,
            )
            Text(
                "Evidência negativa local: ${String.format(Locale.US, "%.4f", diagnostics.memoryNegativeEvidence)}",
                color = Color(0xFF91A2B7),
                fontSize = 10.sp,
            )
            Text(
                "Tendência contextual: ${String.format(Locale.US, "%+.4f", diagnostics.memoryPreference)}",
                color = Color(0xFFEAF2FC),
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                "Contagens de sessão; evidências ponderadas pela posição e pelo tempo. A memória não controla o movimento.",
                color = Color(0xFF60738A),
                fontSize = 9.sp,
            )
            Text(
                "Velocidade (${String.format(Locale.US, "%.3f", diagnostics.velocityX)}, ${String.format(Locale.US, "%.3f", diagnostics.velocityY)})",
                color = Color(0xFF91A2B7),
                fontSize = 10.sp,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "ENTRADA SENSORIAL",
                color = Color(0xFF71839A),
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
            )
            Text(
                "Entrada: ${diagnostics.sensoryInputStatus}  •  resposta: ${diagnostics.sensoryResponseStatus}",
                color = when {
                    diagnostics.sensoryInputStatus == "NO_STIMULI" -> Color(0xFFFFC979)
                    diagnostics.sensoryResponseStatus == "NO_SPIKES" -> Color(0xFFFFC979)
                    else -> Color(0xFF69D6AE)
                },
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
            )
            Text(
                "Estímulos aceitos: ${diagnostics.acceptedStimuli}  •  alvos: ${diagnostics.acceptedNeuronSamples}  •  spikes sensoriais: ${diagnostics.sensorySpikes}",
                color = Color(0xFFEAF2FC),
                fontSize = 10.sp,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "RECRUTAMENTO POR CANAL (AMOSTRAS)",
                color = Color(0xFF71839A),
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
            )
            SpatialSensoryChannel.entries.chunked(2).forEach { channels ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    channels.forEach { channel ->
                        Column(Modifier.weight(1f)) {
                            Text(
                                channel.name.lowercase().replace('_', ' '),
                                color = Color(0xFF91A2B7),
                                fontSize = 9.sp,
                            )
                            Text(
                                diagnostics.recruitedPerChannel[channel]?.toString() ?: "0",
                                color = Color(0xFFEAF2FC),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "SAÍDA MOTORA • SPIKES NA JANELA",
                color = Color(0xFF71839A),
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
            )
            Text(
                "L ${diagnostics.motorLeftSpikes}  •  R ${diagnostics.motorRightSpikes}  •  Cima ${diagnostics.motorUpSpikes}  •  Baixo ${diagnostics.motorDownSpikes}",
                color = Color(0xFFEAF2FC),
                fontSize = 10.sp,
            )
            Text(
                "Taxas Hz — L ${String.format(Locale.US, "%.2f", diagnostics.motorLeftRateHz)}  R ${String.format(Locale.US, "%.2f", diagnostics.motorRightRateHz)}  C ${String.format(Locale.US, "%.2f", diagnostics.motorUpRateHz)}  B ${String.format(Locale.US, "%.2f", diagnostics.motorDownRateHz)}",
                color = Color(0xFF91A2B7),
                fontSize = 9.sp,
            )
            Spacer(Modifier.height(5.dp))
            Text(
                "Amostras agregadas em aproximadamente 10 s. Aceitação do estímulo não garante disparo; correlação não prova causalidade.",
                color = Color(0xFF60738A),
                fontSize = 9.sp,
            )
        }
    }
}

@Composable
private fun PerformanceProfilePanel(profile: dev.snnsphere.domain.SimulationPerformanceProfile) {
    val rows = listOf(
        "Passo neural total" to profile.totalStepNanos,
        "Integração dos neurônios" to profile.neuronIntegrationNanos,
        "Entrega/ativação" to profile.deliveryAndActivationNanos,
        "Geração espontânea" to profile.spontaneousGenerationNanos,
        "Agregação de estímulos" to profile.stimulusAggregationNanos,
        "Decaimento sináptico" to profile.synapseDecayNanos,
        "Limpeza de estímulos" to profile.cleanupNanos,
        "Espera do scheduler" to profile.schedulerWaitNanos,
        "Construção do snapshot" to profile.snapshotBuildNanos,
        "Não atribuído / coordenação" to profile.unattributedNanos,
    )
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Color(0xFF0A1018),
        shape = RoundedCornerShape(16.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF1B2939)),
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(
                "PROFILING • MÉDIA POR TICK",
                color = Color(0xFF65C8E8),
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.4.sp,
            )
            Spacer(Modifier.height(9.dp))
            rows.forEach { (label, nanos) ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(label, color = Color(0xFF91A2B7), fontSize = 10.sp)
                    Text(
                        String.format(Locale.US, "%.1f µs", nanos / 1_000.0),
                        color = Color(0xFFEAF2FC),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
            Spacer(Modifier.height(5.dp))
            Text(
                "Instrumentação ativa nesta build de depuração; valores são estimativas por janela.",
                color = Color(0xFF60738A),
                fontSize = 9.sp,
            )
        }
    }
}

@Composable
private fun MetricCell(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = Color(0xFFEAF2FC), fontSize = 16.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(4.dp))
        Text(label, color = Color(0xFF71839A), fontSize = 8.sp, letterSpacing = 1.sp)
    }
}
