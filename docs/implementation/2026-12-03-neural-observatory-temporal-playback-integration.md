# Neural Observatory — integração de gravação e reprodução temporal

**Data:** 2026-12-03  
**Branch:** `feat/neural-observatory-2d`  
**Status:** integração validada por testes e compilação; reprodução temporal exercitada no Moto G06. Ajustes de velocidade lenta e instrumentação de corrente sináptica permanecem como próximos incrementos.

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
- `TemporalRecordingTest.schedulerFreezesCaptureOnPauseAndResumesItWithoutResettingTicks`: verifica captura congelada durante pausa, retomada sem reset e âncora basal no tick 0.

## Evidência de validação local — 2026-12-03

Executado por Sam após atualizar `feat/neural-observatory-2d`:

| Verificação | Resultado |
|---|---|
| `:core:domain:test --tests dev.snnsphere.domain.NeuralTemporalRecordingTest` | **BUILD SUCCESSFUL** |
| `:core:neural:test` (execução ampla anterior) | Interrompido manualmente após permanecer em execução por vários minutos; não considerar aprovado |
| `:core:neural:test --tests dev.snnsphere.neural.TemporalRecordingTest.schedulerFreezesCaptureOnPauseAndResumesItWithoutResettingTicks --no-daemon --info` | **BUILD SUCCESSFUL**, 14 s; executor de testes iniciou e encerrou normalmente |
| Classe completa `dev.snnsphere.neural.TemporalRecordingTest` | Sam confirmou posteriormente que **todos os testes passaram** |
| `:app:compileDebugKotlin` | **BUILD SUCCESSFUL** |

A confirmação posterior de Sam cobre a classe completa `TemporalRecordingTest`; não há evidência aqui de aprovação da suíte inteira de `:core:neural:test`. A compilação Android confirma compilabilidade, não substitui a validação funcional no dispositivo.

## Validação funcional no Moto G06 — 2026-12-03

Sam confirmou que, após compilar e instalar o novo APK Debug, testou a gravação, a seleção temporal, a reprodução para frente e para trás; todos esses fluxos funcionaram corretamente.

Observação de usabilidade: a menor velocidade disponível (0,1x) ainda parece rápida demais para inspeção detalhada. Isso é feedback de uso, não falha de fidelidade temporal. Próximo incremento recomendado: oferecer velocidades abaixo de 0,1x (avaliar 0,05x e 0,025x) e controles de avanço/retrocesso por amostra ou passo temporal, mantendo o relógio do player isolado do motor.

## Limitações funcionais ainda abertas

- A visualização atual reproduz amostras de estado neuronal e eventos de spike, mas **não representa corrente sináptica atravessando as sinapses**.
- Não há instrumentação no ponto real de entrega/aplicação da corrente sináptica. Um spike pré-sináptico não deve ser usado como substituto visual dessa corrente: transmissão, atraso, peso, sinal e corrente efetivamente aplicada precisam vir do evento real do motor.
- Não há interpolação de potencial, persistência em disco ou exportação nesta fatia.

## Próximos passos

1. Melhorar a inspeção lenta com velocidades abaixo de 0,1x e avanço/retrocesso discreto, sem alterar scheduler, tick ou estado da simulação.
2. Projetar instrumentação de corrente sináptica no ponto real em que a corrente é entregue/aplicada ao neurônio pós-sináptico; registrar tempo/tick, IDs de sinapse/origem/destino, polaridade, corrente e unidade, além de peso/atraso quando disponíveis.
3. Só então adicionar a representação visual da corrente na sinapse e sua reprodução temporal, sem inferir corrente a partir de spikes.
4. A suíte completa de `:core:neural:test` ainda não foi confirmada como aprovada; a validação funcional no Moto G06 cobre os fluxos de gravação e reprodução descritos acima.

A oscilação de câmera e as microengasgadas em zoom-out continuam como dívida técnica adiada. Não fazem parte desta fatia e não foram alteradas.
