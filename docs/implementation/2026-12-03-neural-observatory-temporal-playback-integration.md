# Neural Observatory — integração de gravação e reprodução temporal

**Data:** 2026-12-03  
**Branch:** `feat/neural-observatory-2d`  
**Status:** primeira integração publicada; compilação, testes locais e validação no Moto G06 pendentes.

## Objetivo desta fatia

Conectar o buffer temporal já existente à tela Neural Observatory e permitir inspecionar uma gravação congelada. A reprodução é estritamente observacional: não envia comandos ao scheduler, não avança ticks e não altera estado neural, pesos, estímulos ou comportamento motor.

## Implementação publicada

- `core/domain/.../NeuralTemporalRecording.kt`: DTOs imutáveis de domínio para amostras, estados de neurônios e eventos de spike. O contrato preserva tick e timestamp originais sem expor tipos internos de `:core:neural`.
- `SimulationController.neuralTemporalRecording`: fluxo observável do registro temporal.
- `NeuralSimulationService`: marca captura ativa sem copiar o histórico em start/resume; converte o buffer para o DTO em pause/stop/falha, executando a projeção em `Dispatchers.Default`. Não copia o histórico a cada frame neural nem bloqueia a thread chamadora da UI.
- `SimulationScheduler`: registra um snapshot basal no tick 0 ao iniciar a captura, antes do primeiro passo. Isso ancora o começo da linha do tempo e permite reproduzir os primeiros eventos a partir de um estado real.
- `NeuralTemporalPlaybackClock`: relógio independente no domínio, com busca, direção e velocidades 0,1x, 0,25x, 0,5x e 1x.
- `NeuralTemporalPlaybackControls`: controles de reprodução, pausa, direção reversa, velocidade e busca na linha do tempo.
- `NeuralObservatoryScreen` / `EntityRoute`: a tela recebe o registro congelado e usa a amostra selecionada para atualizar os indicadores visuais de potencial, refratariedade e spikes.

## Fidelidade temporal

- As amostras de estado conservam o tick e o tempo simulados originais.
- A lista completa de spikes continua preservada separadamente, inclusive entre amostras de estado.
- A interface localiza eventos por busca binária no timestamp e projeta os spikes ocorridos entre a amostra selecionada e o cursor atual. Não sintetiza eventos.
- O estado neural é mantido na última amostra disponível até a próxima amostra registrada; não há interpolação de potencial nesta primeira fatia.
- O indicador de taxa de spikes ao vivo é ocultado durante reprodução, pois não há uma taxa instantânea medida para um cursor arbitrário.
- O player só é habilitado quando o registro está congelado e a sessão não está RUNNING.

## Isolamento do motor

O relógio de reprodução recebe apenas um DTO congelado e tempo de parede decorrido. Ele não tem referência ao `SimulationController`, `SimulationScheduler` ou à rede neural. Alterar velocidade, direção ou posição afeta somente o cursor de apresentação.

A gravação permanece em memória. Não foi adicionada persistência em disco, exportação, instrumentação de chegada de corrente sináptica nem interpolação de estados.

## Testes adicionados

- `NeuralTemporalRecordingTest`: limites da linha do tempo, preservação de ticks/timestamps e rejeição de ordenação temporal inválida.
- Testes do relógio de domínio: velocidade, direção, limites do cursor, gravação não congelada e velocidade não suportada.
- `TemporalRecordingTest.schedulerFreezesCaptureOnPauseAndResumesItWithoutResettingTicks`: passa a exigir que a gravação inclua o estado basal do tick 0.

**Nenhum teste, compilação Android, APK ou validação em dispositivo foi executado por esta alteração remota.** A validação local deve ser feita após atualizar a branch.

## Próxima validação local

```bash
git pull --ff-only origin feat/neural-observatory-2d

./gradlew :core:domain:test --tests dev.snnsphere.domain.NeuralTemporalRecordingTest

./gradlew :core:neural:test --tests dev.snnsphere.neural.TemporalRecordingTest

./gradlew :app:compileDebugKotlin
```

Se os três passos passarem, gerar o APK Debug e validar no Moto G06: pausar a simulação, reproduzir para frente e para trás, buscar pontos intermediários e alternar 0,1x/0,25x/0,5x/1x. Confirmar que o tick do motor e o estado do habitat permanecem congelados durante a reprodução.

A oscilação de câmera e as microengasgadas em zoom-out continuam como dívida técnica adiada. Não fazem parte desta fatia e não foram alteradas.
