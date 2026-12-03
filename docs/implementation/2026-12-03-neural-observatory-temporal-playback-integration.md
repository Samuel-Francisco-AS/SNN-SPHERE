# Neural Observatory — integração de gravação e reprodução temporal

**Data:** 2026-12-03  
**Branch:** `feat/neural-observatory-2d`  
**Status:** gravação/reprodução temporal e controles lentos validados no Moto G06. Instrumentação do core e testes direcionados aprovados; DTO, projeção de serviço, reprodução e overlay sináptico publicados, aguardando validação local e no dispositivo.

## Objetivo desta fatia

Conectar o buffer temporal já existente à tela Neural Observatory e permitir inspecionar uma gravação congelada. A reprodução é estritamente observacional: não envia comandos ao scheduler, não avança ticks e não altera estado neural, pesos, estímulos ou comportamento motor.

## Implementação publicada

- `core/domain/.../NeuralTemporalRecording.kt`: DTOs imutáveis de domínio para amostras, estados de neurônios e eventos de spike. O contrato preserva tick e timestamp originais sem expor tipos internos de `:core:neural`.
- `SimulationController.neuralTemporalRecording`: fluxo observável do registro temporal.
- `NeuralSimulationService`: marca captura ativa sem copiar o histórico em start/resume; converte o buffer para o DTO em pause/stop/falha, executando a projeção em `Dispatchers.Default`. Não copia o histórico a cada frame neural nem bloqueia a thread chamadora da UI.
- `SimulationScheduler`: registra um snapshot basal no tick 0 ao iniciar a captura, antes do primeiro passo. Isso ancora o começo da linha do tempo e permite reproduzir os primeiros eventos a partir de um estado real.
- `NeuralTemporalPlaybackClock`: relógio independente no domínio, com busca, direção, velocidades 0,025x, 0,05x, 0,1x, 0,25x, 0,5x e 1x, além de avanço/retrocesso por amostra registrada.
- `NeuralTemporalPlaybackControls`: controles de reprodução, pausa, direção reversa, ciclo de velocidades e busca na linha do tempo; segunda linha com botões `− Amostra` e `+ Amostra`.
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

Observação de usabilidade: Sam considerou 0,1x rápido demais para inspeção detalhada. Em resposta, foram implementadas velocidades 0,05x e 0,025x e navegação discreta por amostra registrada. A velocidade inicial permanece 1x; o botão de velocidade percorre 0,025x → 0,05x → 0,1x → 0,25x → 0,5x → 1x. Os botões de amostra pausam a reprodução e posicionam o cursor no timestamp original da amostra adjacente, sem interpolar ou criar estados.

## Implementação incremental — velocidades lentas e passo discreto

Arquivos alterados:

- `core/domain/src/main/kotlin/dev/snnsphere/domain/NeuralTemporalRecording.kt`
- `feature/neural/src/main/kotlin/dev/snnsphere/feature/neural/NeuralTemporalPlaybackControls.kt`
- `core/domain/src/test/kotlin/dev/snnsphere/domain/NeuralTemporalRecordingTest.kt`

Foram adicionadas as velocidades 0,025x e 0,05x ao relógio de domínio e à interface. O controle discreto navega entre timestamps de amostras realmente gravadas. Quando o cursor está entre duas amostras, voltar seleciona a amostra atualmente exibida; avançar seleciona a próxima. Nos limites da gravação, o cursor permanece no limite e os botões correspondentes ficam desabilitados. Cada passo interrompe a reprodução contínua. O mecanismo continua isolado do scheduler e não altera ticks, estado neural ou habitat.

Testes adicionados para a progressão das duas velocidades lentas e para avanço/retrocesso, limites e cursor entre amostras. **Esses novos testes ainda precisam ser executados localmente**, assim como a compilação Android e a validação dos controles no Moto G06.

## Limitações funcionais ainda abertas

- A visualização atual reproduz amostras de estado neuronal e eventos de spike, mas **não representa corrente sináptica atravessando as sinapses**.
- Não há instrumentação no ponto real de entrega/aplicação da corrente sináptica. Um spike pré-sináptico não deve ser usado como substituto visual dessa corrente: transmissão, atraso, peso, sinal e corrente efetivamente aplicada precisam vir do evento real do motor.
- Não há interpolação de potencial, persistência em disco ou exportação nesta fatia.

## Próximos passos

1. Validar os novos controles e velocidades no Moto G06; ajustar layout/ergonomia se necessário.
2. Projetar instrumentação de corrente sináptica no ponto real em que a corrente é entregue/aplicada ao neurônio pós-sináptico; registrar tempo/tick, IDs de sinapse/origem/destino, polaridade, corrente e unidade, além de peso/atraso quando disponíveis.
3. Só então adicionar a representação visual da corrente na sinapse e sua reprodução temporal, sem inferir corrente a partir de spikes.
4. A suíte completa de `:core:neural:test` ainda não foi confirmada como aprovada; a validação funcional no Moto G06 cobre os fluxos de gravação e reprodução descritos acima.

A oscilação de câmera e as microengasgadas em zoom-out continuam como dívida técnica adiada. Não fazem parte desta fatia e não foram alteradas.


## Evidência de validação — velocidades lentas e passo discreto

Sam atualizou a branch em Fedora e executou em 2026-12-03:

| Verificação | Resultado |
|---|---|
| `git pull --ff-only origin feat/neural-observatory-2d` | **Fast-forward** para `a23f47d` |
| `:core:domain:test --tests dev.snnsphere.domain.NeuralTemporalRecordingTest` | **BUILD SUCCESSFUL**, 26 s |
| `:app:compileDebugKotlin` | **BUILD SUCCESSFUL**, 8 s |

Os testes de domínio dos novos rates (0,025x e 0,05x) e do passo discreto passaram; a compilação Android também passou. A validação funcional no Moto G06 com os novos controles ainda está pendente. Não gerar conclusão de aceitação do incremento antes dessa verificação.


## Evidência de validação funcional — velocidades lentas e passo discreto

Em 2026-12-03, Sam confirmou a validação no Moto G06: as velocidades de reprodução, incluindo 0,025x e 0,05x, e os controles `− Amostra` / `+ Amostra` funcionaram corretamente. Com isso, o incremento de inspeção temporal discreta está validado no dispositivo. A suíte de domínio e a compilação Android já tinham sido confirmadas como aprovadas antes dessa validação. Não se afirma aprovação da suíte completa de `:core:neural:test`.

## Próxima fatia — corrente sináptica aplicada (projeto aprovado para implementação)

A inspeção do motor confirmou o ponto semântico de captura: em `SpikingNeuralNetwork.advanceStep()`, cada neurônio soma as correntes de suas sinapses de entrada durante a integração; a corrente armazenada em cada sinapse é decaída exponencialmente somente depois da integração. Portanto, o registro observacional deve capturar, por sinapse e no próprio loop de integração, o valor assinado efetivamente somado à entrada do neurônio naquele tick — não o spike pré-sináptico nem apenas o peso nominal.

Contrato planejado para cada observação não nula:

- tick de integração e tempo simulado correspondente (`tick * deltaTimeMs`);
- ID da sinapse, neurônio de origem e neurônio de destino;
- polaridade excitatória/inibitória;
- corrente assinada efetivamente aplicada em nA;
- peso vigente em nA e atraso configurado em passos, como metadados explicativos.

A captura será opcional e observacional, sem alterar a soma, o decaimento, a ordem de integração ou a dinâmica. O buffer temporal terá capacidade limitada e contador explícito de eventos descartados; eventos de corrente não substituirão nem reduzirão a retenção de spikes. O domínio receberá DTOs imutáveis, e a reprodução reconstruirá o valor mais recente por sinapse até o cursor temporal. A renderização inicial deverá realçar arestas individuais em zoom de detalhe, diferenciando polaridade e intensidade; agregações de visão geral só serão introduzidas se preservarem significado e tiverem custo medido.

Ainda não há código de instrumentação ou visualização de corrente implementado nesta revisão. Esta seção registra a semântica e o escopo para a próxima implementação.


## Incremento inicial de instrumentação de corrente — publicado, validação pendente

A primeira fatia do motor foi publicada em 2026-12-03:

- Novo `SynapticCurrentEvent` com tick/tempo de integração, IDs de sinapse/origem/destino, polaridade, corrente assinada aplicada em nA, peso vigente e atraso em passos.
- `SpikingNeuralNetwork.advanceStep()` aceita um observador opcional e o chama no próprio loop de integração, para cada contribuição sináptica não nula, antes do decaimento do acumulador.
- Sem observador, nenhum evento de corrente é criado. A soma e o decaimento existentes não foram alterados intencionalmente.
- `TemporalRecordingBuffer` recebe os eventos, mantém trilha independente e limitada (capacidade inicial de 50.000), poda pelo horizonte e contabiliza `droppedSynapticCurrentEvents`.
- `SimulationScheduler` conecta o buffer como observador somente enquanto a captura está ativa.
- Testes direcionados adicionados para corrente excitatória, corrente inibitória com atraso, valor residual após decaimento, equivalência de dinâmica com observador ligado/desligado e descarte contabilizado no limite do buffer.

Arquivos principais: `SynapticCurrentEvent.kt`, `SpikingNeuralNetwork.kt`, `TemporalRecording.kt`, `SimulationScheduler.kt` e `SynapticCurrentObservationTest.kt`.

**Estado:** código publicado; ainda não executado localmente por Sam. DTOs de domínio, projeção do serviço, overlay visual no Canvas e inspeção de sinapse ainda não foram implementados. Não considerar a trilha de corrente funcionalmente completa até testes, compilação e validação no Moto G06.


## Evidência de validação local — instrumentação de corrente sináptica (2026-12-03)

Sam atualizou a branch para o commit `dcf6ac0` e confirmou no Fedora:

| Verificação | Resultado |
|---|---|
| `SynapticCurrentObservationTest` + `TemporalRecordingTest` em `:core:neural:test` | **BUILD SUCCESSFUL**, 48 s |
| `:app:compileDebugKotlin` | **BUILD SUCCESSFUL**, 8 s |

Os testes direcionados da instrumentação passaram, incluindo os cenários cobertos pela classe `SynapticCurrentObservationTest`; a classe temporal também passou. A compilação Kotlin do app passou. Isso valida o incremento do núcleo em testes automatizados e compilabilidade Android, mas ainda não valida a apresentação visual nem o comportamento no Moto G06.

**Próxima fatia:** projetar os eventos de corrente em DTOs de domínio, expô-los pela camada de serviço sem cópia por frame, integrá-los ao cursor temporal e renderizar as correntes por sinapse no Observatório. Depois executar testes/compilação e validar no Moto G06. Não gerar APK antes da conclusão dessa integração e de seus gates locais.


## Integração de domínio, reprodução e renderização de corrente — publicada; validação pendente

Foi publicada uma segunda fatia da trilha sináptica:

- NeuralTemporalSynapticCurrentEvent projeta para o domínio tick/tempo, ID da sinapse, origem/destino, polaridade, corrente aplicada assinada em nA, peso e atraso. O DTO valida finitude, identidade, ordem temporal no registro e consistência do sinal com a polaridade.
- NeuralSimulationService.publishTemporalRecording() converte a trilha do buffer em DTOs em fronteira de lifecycle, incluindo o contador droppedSynapticCurrentEvents; não há cópia por frame.
- NeuralTemporalPlaybackControls seleciona eventos reais no intervalo entre a amostra de estado exibida e o cursor temporal atual. O player não consulta o motor nem sintetiza correntes.
- O Canvas associa eventos ao ID estrutural da sinapse. No detalhe, arestas visíveis recebem overlay de intensidade relativa e cor por polaridade; tocar uma aresta seleciona a sinapse e abre um painel com origem/destino, polaridade, peso estrutural inicial, atraso e última contribuição registrada no intervalo.
- Ao selecionar um neurônio, o painel também informa quantos eventos de corrente envolveram aquele neurônio no intervalo e o pico absoluto observado.
- A interface exibe a quantidade total de eventos registrados e contabiliza descartes de corrente no aviso de capacidade.

**Semântica visual importante:** o overlay representa contribuições efetivamente observadas no intervalo temporal selecionado, usando o último evento de cada sinapse nesse intervalo. Não representa uma corrente contínua interpolada, não extrapola o decaimento após o último evento e não transforma spike pré-sináptico em corrente. Na visão geral, o overlay fica restrito a conexões selecionadas; no detalhe, a conexões com endpoint visível. A trilha continua disponível somente na reprodução de gravação congelada nesta fatia.

Arquivos alterados: NeuralTemporalRecording.kt (domínio), NeuralSimulationService.kt, NeuralTemporalPlaybackControls.kt, NeuralObservatoryScreen.kt e NeuralTemporalRecordingTest.kt.

Testes de domínio adicionados para ordenação cronológica dos eventos e coerência entre polaridade e sinal. **Nenhum teste ou compilação desta nova integração foi executado ainda.** Não gerar APK. Próximo gate: testes de domínio, compilação dos módulos de observatório/entidade/app e inspeção no Moto G06; avaliar legibilidade, custo de renderização e retenção de eventos.


## Neural Observatory — integração visual de corrente sináptica publicada (2026-12-03)

DTO, projeção do serviço, recorte no player, overlay no Canvas e seleção/inspeção de sinapse foram publicados. O overlay usa somente eventos de corrente aplicados registrados no intervalo temporal da amostra exibida até o cursor; não interpola corrente nem extrapola decaimento. Testes de domínio foram adicionados para cronologia e sinal/polaridade.

**Validação pendente:** executar testes de domínio e compilação dos módulos de apresentação/app; depois validar no Moto G06. Os testes direcionados do core neural e a compilação Android anteriores referem-se apenas ao incremento de instrumentação do motor, não a esta integração de UI. Não gerar APK antes dos novos gates locais.


## Evidência de validação local da integração visual — 2026-12-03

Sam atualizou a branch local para `b1ca620` e confirmou no Fedora:

| Gate | Resultado |
|---|---|
| `./gradlew :core:domain:test --tests dev.snnsphere.domain.NeuralTemporalRecordingTest` | **BUILD SUCCESSFUL**, 5 s |
| `:feature:neural:compileDebugKotlin` | **BUILD SUCCESSFUL** |
| `:feature:entity:compileDebugKotlin` | **BUILD SUCCESSFUL** |
| `:app:compileDebugKotlin` | **BUILD SUCCESSFUL**, execução conjunta em 8 s |

A integração de domínio, player e Canvas passou pelos testes de domínio direcionados e pela compilação Kotlin dos módulos de apresentação, entidade e app. A validação no Moto G06 permanece pendente; não há ainda evidência de legibilidade, desempenho ou comportamento tátil no dispositivo. A suíte completa de testes não foi executada nesta rodada.

**Próximo passo autorizado:** gerar e instalar o APK Debug para avaliação no Moto G06. Validar: seleção de sinapses sem prejudicar a seleção de neurônios, cores excitatória/inibitória, corrente/tick/tempo exibidos, sincronização ao avançar/retroceder e stepping, comportamento em diferentes níveis de zoom e custo de renderização. Não marcar a etapa como aceita antes dessa inspeção.


## Validação no Moto G06 — regressão crítica da trilha de corrente (2026-12-03)

Sam confirmou que a interface não permitiu observar satisfatoriamente as correntes. A tela reportou o buffer no limite de 50.000 eventos e 16.228.523 correntes descartadas. Também foi observada queda do indicador de tempo real simulado de 0,25x–0,32x antes da integração para 0,05x–0,06x depois dela.

A inspeção identificou produção de um objeto e chamada sincronizada ao buffer para cada contribuição sináptica não nula dentro de `SpikingNeuralNetwork.advanceStep()`. Esse trabalho síncrono é uma hipótese fortemente sustentada para a regressão, mas ainda exige A/B controlado. A aceitação da trilha de corrente fica suspensa; não aumentar o buffer nem prosseguir com novas camadas visuais antes de redesenhar a coleta e recuperar o desempenho. Evidência e plano: [incidente de regressão](2026-12-03-neural-observatory-synaptic-current-performance-regression.md).

## Bypass diagnóstico da captura de correntes — publicado (2026-12-03)

A aplicação foi configurada temporariamente com `captureSynapticCurrents = false`, através de nova opção do scheduler. Isso remove a chamada ao observador e a alocação de eventos por contribuição no loop de integração, sem desligar correntes sinápticas da rede, alterar a dinâmica, nem interromper gravação de estados/spikes. Teste de scheduler adicionado para verificar a separação.

Ainda não executado localmente nem validado no Moto G06. A captura visual de correntes fica indisponível nesta compilação diagnóstica. Próximo passo: puxar a branch, executar o teste direcionado, compilar APK Debug e comparar o fator de tempo real com a faixa anterior sob as mesmas condições.

## Captura compacta de correntes — implementação publicada (2026-12-03)

O caminho de produção foi redesenhado: amostragem a cada 20 ticks por padrão, armazenamento em arrays primitivos pré-alocados no motor e uma única chamada em lote por tick amostrado. O buffer retém no máximo 512 quadros e 50.000 contribuições; converte índices em eventos completos apenas ao criar o snapshot do histórico. A aplicação voltou a ativar captura por esse mecanismo. O bypass de diagnóstico permanece configurável.

A trilha tem resolução discreta de 20 ticks (20 ms com `deltaTimeMs=1 ms`), não cobertura de cada tick. Foram adicionados testes para a amostragem e retenção limitada. Execução de testes, compilação e validação no Moto G06 ainda pendentes.

## Revisão da apresentação de corrente — pulsos luminosos (2026-12-03)

O overlay inicial foi considerado discreto demais durante a inspeção no Moto G06. A apresentação foi reforçada com halo externo, traço central luminoso e núcleo móvel sobre a conexão. A posição do núcleo deriva do cursor e dos timestamps originais; ao reproduzir para frente ele progride da origem ao destino, e ao reproduzir para trás recua. A duração é calculada pelo intervalo entre amostras adjacentes.

Em zoom intermediário/de detalhe, contribuições registradas realçam arestas individuais visíveis ou selecionadas. Em visão geral, eventos são agrupados por população de origem/destino e polaridade, com intensidade agregada pela soma das magnitudes absolutas. A agregação é apenas visual e não altera eventos ou dinâmica.

A implementação não infere correntes a partir de spikes, não interpola corrente nem extrapola decaimento. A revisão está descrita em [registro de pulsos sinápticos](2026-12-03-neural-observatory-synaptic-pulse-visualization.md). **Validação de compilação e dispositivo pendente**; não marcar a trilha de corrente nem a Etapa 2 como aceitas até inspeção no Moto G06.
