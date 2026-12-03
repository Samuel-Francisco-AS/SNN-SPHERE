# Desempenho e validação de tempo real

**Estado:** investigação iniciada; meta de aceite ainda não atingida.
**Dispositivo de referência:** Moto G06.
**Configuração de referência:** 200 neurônios, passo simulado de 1 ms, topologia e parâmetros padrão de `Network200Factory`.

## Objetivo

Atingir fator de tempo real sustentado de pelo menos **0,50×** no Moto G06, mantendo a configuração neural, a precisão numérica, a dinâmica LIF, a propagação sináptica, a atividade espontânea e a semântica de todos os ticks. Não aumentar a quantidade de neurônios nem adicionar funcionalidades antes desse gate.

O fator é:

`tempo simulado avançado / tempo de parede decorrido`.

0,50× significa avançar 500 ms simulados em 1 s de relógio. Não significa 500 passos por segundo quando o passo é 1 ms: nesse caso são 500 passos por segundo de parede.

## Evidência de partida

Em 2026-11-29, o usuário observou aproximadamente **0,18×** no indicador Tempo Real da aplicação, com a configuração padrão de 200 neurônios no Moto G06.

Essa observação não é benchmark controlado. Não há duração de amostra, temperatura, estado de energia, carga de primeiro plano/fundo ou repetição documentados. Portanto, 0,18× é referência observacional, não baseline estatístico nem caracterização do limite do aparelho.

A descrição de PR #1 também registrou ausência de benchmark controlado e profiling antes desta investigação.

## Inspeção estática inicial

O caminho de execução de `SpikingNeuralNetwork.step()` materializava `NetworkSnapshot` e um `NeuronSnapshot` por neurônio em todos os passos. O scheduler precisava dos spikes a cada passo, mas só publicava o snapshot completo a cada janela de observação (padrão: 10 passos). Essa construção intermediária era trabalho descartável no caminho crítico.

Outros candidatos que ainda precisam de medição:
- Percurso de todas as sinapses para decair as correntes; o recálculo de `exp(-dt / tau)` por sinapse/tick foi removido nesta revisão.
- Mapas temporários para atividade espontânea e estímulos agendados.
- Consultas de mapas/listas para correntes sinápticas de cada neurônio.
- Custo de publicação de frames e lotes de spikes.
- Espera de parede de 1 ms por ciclo do scheduler, além do tempo de processamento.
- Custo de CPU/energia/temperatura sob execução sustentada.

Esses itens são hipóteses de profiling, não causas raiz confirmadas.

## Primeira otimização

Na branch `perf/neural-step-hot-path`, o scheduler passa a chamar `advanceStep()`, que executa a dinâmica e retorna somente os spikes do passo, sem construir snapshots completos. O método público `step()` mantém o contrato anterior e continua retornando um snapshot completo. O scheduler materializa o snapshot apenas no limite da janela de observação.

Foi adicionado teste de equivalência entre o caminho público e o caminho interno, comparando spikes, tick e estado de todos os neurônios após cada passo.

**Validação pendente:** testes JVM, suíte global, APK e benchmark físico ainda não foram executados para esta branch. Nenhum ganho de desempenho é alegado.

## Protocolo de benchmark no Moto G06

Manter a mesma APK/configuração entre medições comparadas, mesma semente, mesmos parâmetros e o mesmo modo de tela/execução. Registrar:
- Modelo/variante do aparelho, versão Android, build/commit e configuração de energia.
- Estado de tela, foreground/background, temperatura inicial/final e duração.
- Neurônios e sinapses efetivos, deltaTime, taxa de atividade espontânea, intervalo de observação e cadência do scheduler.
- Fator de tempo real em janelas, mediana, p10/p90 e tendência ao longo do ensaio.
- Duração média/máxima do passo neural e custo de publicação.
- Memória/GC, CPU e, quando disponível, energia/temperatura.

Executar aquecimento e pelo menos três amostras sustentadas de 3 a 5 minutos, com aparelho em condição térmica comparável. Separar:
1. motor neural isolado (sem UI/observadores);
2. scheduler com publicação normal;
3. aplicação completa em primeiro plano;
4. aplicação em segundo plano, como verificação operacional separada.

O critério de aceite é fator de tempo real mediano **>= 0,50×** no cenário completo, sem perda de ticks, falhas, crescimento contínuo de memória ou degradação térmica inaceitável. Registrar também p10; não esconder quedas sustentadas atrás de uma média.

## Instrumentação de profiling

A opção `SimulationSchedulerConfig.profilingEnabled` habilita a coleta detalhada; por padrão permanece desligada. A build de depuração do app a ativa automaticamente e exibe o painel **PROFILING • MÉDIA POR TICK**. Builds release mantêm a instrumentação desativada.

Fases medidas dentro de cada tick:
- entrega de chegadas sinápticas e ativação de estímulos agendados;
- geração de atividade espontânea;
- agregação de correntes de estímulos;
- integração dos neurônios e agendamento de novas entregas;
- decaimento das correntes sinápticas;
- limpeza de estímulos expirados.

O scheduler também mede espera pelo próximo comando/timeout e construção do snapshot. A parcela não atribuída é calculada como o tempo da janela menos o tempo do passo neural, espera e construção do snapshot; agrega coordenação por tick, processamento de comandos, preparação de coleções e outros custos não isolados. A emissão final dos StateFlows e dos lotes de spikes ocorre depois do fechamento da janela e não é isolada neste primeiro corte. Não interprete essa parcela como medição pura da UI.

Os tempos são acumulados por janela e apresentados como média por tick em microssegundos. A instrumentação usa `System.nanoTime()` apenas quando habilitada e reutiliza o acumulador por passo. O perfil é diagnóstico, não benchmark final: comparar resultados instrumentados e não instrumentados e manter as mesmas condições térmicas/energéticas. Alocações e pausas de GC ainda não são medidas diretamente; isso exige Android Studio Profiler/Perfetto.

## Próximos passos

1. Executar testes e confirmar equivalência funcional da primeira otimização.
2. Medir a nova branch no Moto G06 e comparar com a observação anterior, reconhecendo que a referência de 0,18× não foi controlada.
3. Instrumentar os custos internos e a publicação, sem deixar instrumentação cara ativa no perfil normal.
4. Otimizar o gargalo medido, preservando o modelo.
5. Repetir o protocolo completo. Só depois de atingir e documentar 0,50× considerar aumento de neurônios ou novas funcionalidades.


## Pré-cálculo do decaimento sináptico — 2026-11-29

Na branch `perf/neural-step-hot-path`, cada sinapse recebe um fator de decaimento calculado uma única vez durante `addSynapse()`:

`factor = exp(-deltaTimeMs / decayTimeConstantMs)`

A cada tick, o motor apenas multiplica a corrente sináptica pelo fator armazenado. Como `deltaTimeMs` é imutável na instância da rede e `Synapse.decayTimeConstantMs` é imutável, o fator permanece válido durante toda a vida daquela sinapse. Sinapses adicionadas posteriormente também recebem seu próprio fator no momento da inclusão. O reset zera as correntes sem descartar os fatores, pois a topologia e os parâmetros não mudam.

A equação e a ordem de atualização da corrente permanecem as mesmas; a exponencial foi deslocada do caminho quente para a configuração da sinapse. Foi adicionado teste de regressão que verifica a resposta do neurônio-alvo após a entrega e o decaimento em passos sucessivos.

**Escopo deliberadamente limitado:** o scheduler e a integração LIF não foram alterados. O objetivo é isolar o impacto dessa remoção de chamadas repetidas a `exp()`. A alteração ainda precisa passar pelos testes no Fedora e por nova medição instrumentada no Moto G06. Nenhum ganho foi presumido ou declarado.


## Investigação integrada do hot path — 2026-11-29

Foi realizada inspeção estática de `LifNeuron`, integração e armazenamento sináptico em `SpikingNeuralNetwork`, e temporização do Actor em `SimulationScheduler`. O relatório dedicado [docs/PERFORMANCE-INVESTIGATION-2026-11-29.md](PERFORMANCE-INVESTIGATION-2026-11-29.md) registra os achados, evidências, limitações, riscos, prioridades e plano de validação.

Principais achados estáticos:
- `LifNeuron.step()` cria um `NeuronStepResult` e um `NeuronSnapshot` por neurônio/tick, embora o hot path da rede só use o booleano de disparo. O snapshot completo da rede já havia sido removido do caminho de cada tick, mas essas alocações individuais permanecem.
- A integração calcula `exp()` por neurônio/tick; os parâmetros são imutáveis, mas o caminho público aceita duração variável e o cruzamento de refratariedade pode exigir duração parcial.
- A agregação de correntes de entrada e o decaimento percorrem conexões/sinapses usando mapas indexados por IDs textuais e valores `Double`, candidatos a arrays primitivos e índices inteiros.
- O Actor aguarda `withTimeoutOrNull(stepIntervalMs)` antes de cada tick. O timeout padrão de 1 ms é pós-processamento, não deadline absoluto; a espera medida inclui timeout/despertar/despacho. Recomenda-se investigar pacing por deadline sem espera redundante, preservando responsividade e ausência de catch-up bursts.

As capturas rápidas mais recentes do Moto G06 registraram 0,09× (baixa) e 0,19× (alta), com passo neural de 8.448,6 µs e 3.087,8 µs, respectivamente. São observações diagnósticas não controladas, não benchmark sustentado. Nenhuma otimização adicional foi implementada por esta investigação; a meta de 0,50× permanece não atingida.


## Otimizações LIF e scheduler implementadas — 2026-11-29

Implementadas na branch `perf/neural-step-hot-path`:
- O caminho interno de `LifNeuron` retorna somente o booleano de disparo, evitando alocar `NeuronStepResult` e `NeuronSnapshot` por neurônio/tick. A API pública `step()` mantém seu contrato.
- `SimulationScheduler` passou a usar deadlines baseados em `System.nanoTime()`, aguardando somente o tempo restante. Se o processamento ultrapassar o deadline, o próximo tick pode começar sem um novo timeout completo; o deadline é reancorado no início real do tick para impedir catch-up bursts.
- O profiling da espera agora representa tempo efetivamente aguardado até o deadline, não o tempo de processamento já excedente.

Teste de equivalência LIF adicionado para comparar o caminho público e o interno através de disparo e refratariedade. Validação Gradle, APK e benchmark Moto G06 ainda pendentes. Detalhes e comandos em [relatório de investigação](PERFORMANCE-INVESTIGATION-2026-11-29.md).
## Novas capturas e investigação sináptica — 2026-11-29

O usuário reportou duas capturas curtas no Moto G06 após atualizar o app: **0,11×** na baixa e **0,36×** na alta. Na captura alta, o passo neural foi 2.752,5 µs; na baixa, 8.721,2 µs. O decaimento sináptico mediu 1.159,2 µs (alta) e 6.854,8 µs (baixa), representando aproximadamente 42,1% e 78,6% do passo neural, respectivamente. A espera do scheduler foi exibida como 0,0 µs nas duas capturas, coerente com a remoção da espera redundante após deadlines vencidos.

**Interpretação:** o decaimento é agora o maior alvo visível, mas a diferença de quase 5,9× entre baixa e alta não pode ser explicada pela quantidade de correntes ativas: o código atual percorre todas as sinapses em todo tick, independentemente de a corrente ser zero. A topologia permanece fixa durante a sessão. Variações de CPU/frequência, preempção, GC, aquecimento e duração curta da amostra podem contaminar o tempo medido dentro da fase; sem Perfetto, dados de GC/CPU e amostras sustentadas, a causa da variação não está confirmada.

A inspeção estática encontrou duas consultas/atualizações de mapas por ID textual no decaimento (`synapticDecayFactors` e `synapticCurrents`). A integração também consulta correntes por ID em cada conexão de entrada, e entregas pendentes carregam IDs textuais. A direção candidata descrita nesta investigação foi implementada na seção seguinte: índices inteiros estáveis, arrays primitivos, adjacências indexadas e entregas pendentes por índice. A validação e o ganho quantitativo ainda estão pendentes.

Capturas completas, análise de variabilidade, riscos e plano estão em [PERFORMANCE-INVESTIGATION-2026-11-29.md](PERFORMANCE-INVESTIGATION-2026-11-29.md). São observações curtas, não benchmark controlado. **A meta de 0,50× sustentado continua pendente.**
## Armazenamento sináptico indexado — implementação enviada (2026-11-29)

O hot path sináptico foi refatorado na branch `perf/neural-step-hot-path`: correntes e fatores de decaimento usam `DoubleArray`; cada sinapse tem índice inteiro estável; adjacências de entrada/saída e entregas pendentes carregam índices em vez de IDs textuais. Os buffers crescem geometricamente durante `addSynapse()`, preservando inclusão dinâmica sem cópia por item. A ordem de inclusão, entrega e soma das correntes foi mantida. O mapa de IDs permanece para validação de duplicidade e configuração, fora dos loops por tick.

Foi adicionado teste que inclui 40 sinapses após o primeiro tick, força crescimento dos arrays e verifica a corrente agregada no neurônio-alvo. **A alteração ainda não foi validada por Gradle, build APK ou benchmark no Moto G06.** Não presumir ganho antes das medições. A captura curta de 0,36× continua sendo o melhor resultado reportado, e a meta de 0,50× sustentado permanece pendente.


## Capturas após indexação sináptica — 2026-11-29

O usuário reportou que os testes e a build passaram no Fedora, atualizou a APK e realizou duas capturas curtas no Moto G06: **0,46×** (baixa) e **0,88×** (alta). O passo neural mediu 1.603,7 µs e 1.089,1 µs; a integração neural mediu 1.355,7 µs e 932,4 µs; o decaimento sináptico caiu para 19,0 µs e 11,3 µs. A integração representa aproximadamente 84,5% e 85,6% do passo neural, respectivamente.

As capturas indicam que o gargalo dominante migrou para a integração dos neurônios. São amostras curtas, não benchmark sustentado; a meta de 0,50× permanece sem confirmação. O detalhamento integral está em [investigação final de otimização](PERFORMANCE-FINAL-OPTIMIZATION-INVESTIGATION-2026-11-29.md).

## Última rodada de otimização — escopo investigado

A inspeção estática identificou quatro frentes:
1. **Integração LIF:** `exp(-deltaTimeMs / tau)` ainda é recalculado por neurônio/tick, embora passo e parâmetros sejam imutáveis na rede. Pré-calcular o fator de passo completo; manter cálculo exato quando o tick atravessa parcialmente o fim da refratariedade.
2. **Percurso e correntes:** o loop consulta mapas por String para correntes externas, espontâneas e agendadas. Índices estáveis de neurônio e buffers primitivos reutilizáveis podem remover lookups e mapas temporários, preservando a ordem da soma e a ordem do RNG.
3. **Alocações/GC:** gerador espontâneo e agregação de estímulos criam mapas por tick; uma lista de spikes também é criada mesmo sem disparos. Priorizar buffers reutilizáveis e lista preguiçosa; não introduzir pools genéricos sem evidência.
4. **Precisão/determinismo:** preservar equação, ordem de soma, iteração, RNG, ticks, atrasos, refratariedade e eventos de spike. Não usar Float, aproximações exponenciais ou paralelização com redução em ordem variável.

A investigação não alterou código de produção. A recomendação é implementar uma última rodada coerente reunindo esses pontos, validar no Fedora e executar benchmark sustentado no Moto G06 com 200 neurônios. Depois dela, encerrar a rodada de performance e avançar para o projeto de plasticidade. A expansão para 500 neurônios será um experimento posterior: com conectividade dirigida de 0,08, a expectativa aproximada sobe de 3.184 para 19.960 sinapses (cerca de 6,27×), portanto o resultado com 200 neurônios não garante desempenho equivalente em 500.


## Última rodada de otimização implementada — 2026-11-29

Implementada na branch `perf/neural-step-hot-path`:
- Pré-cálculo do fator exponencial LIF por neurônio para o passo fixo da rede; duração ativa parcial após refratariedade continua usando exponencial exata.
- Índices estáveis de neurônios e buffers reutilizáveis `DoubleArray` para correntes externas, espontâneas e agendadas; crescimento geométrico suporta inclusão dinâmica.
- Geração espontânea escreve diretamente no buffer indexado, sem mapa temporário por tick; a API pública baseada em Map foi mantida.
- Estímulos resolvem IDs para índices ao serem agendados e agregam correntes no buffer reutilizável, preservando ordem e validação de overflow.
- Lista de spikes é materializada apenas quando ocorre o primeiro disparo do tick.

Testes adicionados para equivalência LIF em transições refratárias, equivalência do RNG seeded entre APIs pública/indexada e expansão de buffers de neurônios com estímulo/corrente externa. A implementação preserva Double, ordem de soma, ordem de iteração e chamadas RNG.

**Validação pendente:** testes core, suíte global, APK, profiling de alocações/GC e benchmark sustentado no Moto G06. A alteração foi enviada remotamente; nenhum Gradle/build/teste/benchmark foi executado nesta etapa. A meta de 0,50× sustentado permanece pendente. Esta é a última rodada de otimização prevista antes da etapa de plasticidade.


## Validação final da implementação e capturas no Moto G06 — 2026-11-29

O usuário confirmou no Fedora: `./gradlew :core:domain:test :core:neural:test`, `./gradlew test` e `./gradlew assembleDebug` concluíram com `BUILD SUCCESSFUL`. A branch foi sincronizada por fast-forward até `7deabbe`.

Três capturas curtas após a última implementação registraram:

| Captura | RTF | Tick | Passo neural | Integração LIF | Scheduler | Snapshot | Coordenação |
|---|---:|---:|---:|---:|---:|---:|---:|
| 1 | 0,38× | 31.003 | 794,0 µs | 720,9 µs | 1.833,3 µs | 16,5 µs | 20,8 µs |
| 2 | 0,54× | 43.776 | 1.689,3 µs | 1.612,6 µs | 0,0 µs | 80,2 µs | 80,6 µs |
| 3 | 0,97× | 30.572 | 749,5 µs | 688,9 µs | 185,5 µs | 65,5 µs | 26,2 µs |

A integração representou aproximadamente 90,8%, 95,5% e 91,9% do passo neural. O custo das demais fases internas permaneceu baixo. O RTF variou bastante entre as capturas; a captura 2 também teve passo neural cerca de 2,2× maior que as outras. A espera do scheduler variou de 0 a 1.833,3 µs, portanto o RTF end-to-end não deve ser interpretado somente a partir do tempo de integração.

**Conclusão provisória:** há sinal de variabilidade significativa, mas três capturas curtas não comprovam regressão nem confirmam desempenho sustentado. A meta de 0,50× sustentado permanece pendente. Não foi realizado profiling de GC/CPU/temperatura. Manter o escopo de otimização encerrado conforme decisão do usuário; qualquer nova alteração no hot path exige decisão explícita e evidência de benchmark controlado.


## Encerramento da rodada de otimização — 2026-11-29

Por decisão do usuário, a rodada de otimização foi encerrada sem exigir benchmark sustentado adicional nesta fase. A prioridade do projeto passa a ser implementar plasticidade sináptica e, em seguida, evoluir a escala da rede. O desempenho e a estabilidade serão retomados em rodadas futuras dedicadas, com benchmarks controlados.

Estado final desta rodada: testes core, suíte global e `assembleDebug` passaram no Fedora; três capturas curtas no Moto G06 registraram RTF de 0,38×, 0,54× e 0,97×. Esses dados não comprovam regressão nem desempenho sustentado. A meta histórica de 0,50× sustentado fica **não concluída/não verificada nesta rodada**, e não deve bloquear o início das próximas funcionalidades. As futuras otimizações deverão partir de novas medições, sem presumir que a atual implementação é o limite de desempenho.


## Escala experimental de 500 neurônios — gate separado (2026-11-29)

A branch `feat/neural-plasticity-learning` adiciona `Network200Factory.LARGE_NETWORK_NEURON_COUNT = 500` e `Network500ExperimentTest` para validar construção e execução funcional curta do core com STDP + homeostase. Isso não muda a configuração padrão do aplicativo, que permanece em 200 neurônios, e não substitui este protocolo de benchmark. Em 500 unidades e conectividade dirigida de 8%, são esperadas aproximadamente 19.960 sinapses; o custo de decaimento percorre todas as sinapses a cada tick, portanto o aumento pode elevar significativamente o custo sustentado.

Antes de habilitar 500 no runtime Android, executar o protocolo completo nesta configuração e registrar, além das métricas já listadas, o heap/alocações, pausas e frequência de GC, fator de tempo real por janela e temperatura. O gate de aceite de 0,50× sustentado no cenário completo continua aplicável. A aprovação do teste funcional de 500 neurônios, isoladamente, não constitui autorização técnica para trocar o padrão de produção.


## Execução Android com 500 neurônios — preparação para profiling (2026-11-29)

A composição de `NeuralSimulationService` foi alterada explicitamente para construir a rede com `Network200Factory.LARGE_NETWORK_NEURON_COUNT` (500). A factory conserva seu padrão de 200 para outros consumidores; somente o runtime Android desta branch seleciona 500. Esta é uma configuração experimental solicitada para a próxima validação no Moto G06, não um novo padrão definitivo de produção.

A mudança não ativa STDP nem homeostase no runtime do app; ambas continuam com o comportamento anterior (desativadas por padrão). O teste funcional de 500 neurônios com esses mecanismos ativos continua sendo uma evidência separada do comportamento do app. Após sincronizar, confirmar no painel 500 neurônios e executar profiling sustentado. Para comparação 200 vs 500, usar builds equivalentes, mesma seed, mesmos estímulos, mesmo modo de execução e condições térmicas comparáveis. A meta de 0,50× sustentado permanece critério documentado, sem alegar que já foi atingida para 500.


## Observação breve — runtime Android com 500 neurônios (2026-11-29)

Após atualizar o aplicativo com a seleção experimental explícita de 500 neurônios em `NeuralSimulationService`, o usuário realizou uma observação breve no Moto G06 e reportou:

| Métrica | Amostra |
|---|---:|
| Neurônios | 500 |
| Fator de tempo real | 0,10× |
| Tick | 8.676 |
| Disparos (valor exibido pelo painel) | 16.050,5 |
| Passo neural total | 10.302,7 µs |
| Integração dos neurônios | 9.064,1 µs |
| Entrega/ativação | 1.103,4 µs |
| Geração espontânea | 42,2 µs |
| Agregação de estímulos | 7,6 µs |
| Decaimento sináptico | 49,7 µs |
| Limpeza de estímulos | 16,4 µs |
| Espera do Scheduler | 0,0 µs |
| Construção do snapshot | 28,8 µs |
| Não atribuído/Coordenação | 42,0 µs |

A integração dos neurônios corresponde a aproximadamente 88% do passo neural total informado; entrega/ativação, aproximadamente 10,7%. O usuário observou o fator de tempo real oscilando principalmente entre 0,08× e 0,12× e relatou maior estabilidade percebida em comparação com a configuração de 200 neurônios testada anteriormente.

**Interpretação e limites:** a queda de desempenho é compatível com o aumento de escala e foi considerada esperada pelo usuário. A maior estabilidade é uma observação qualitativa, não uma conclusão estatística: não houve comparação controlada simultânea entre 200 e 500, nem amostra sustentada, repetição padronizada ou dados de CPU/GC/temperatura. A captura é diagnóstica e não comprova estabilidade global da rede. STDP e homeostase continuam desativadas no runtime Android; a amostra representa a configuração de 500 neurônios sem esses mecanismos habilitados.

**Decisão de escopo do usuário:** registrar esta observação e prosseguir com os demais elementos da trilha de aprendizagem, adiando novas investigações e otimizações de desempenho/estabilidade para uma rodada futura dedicada. A meta de 0,50× sustentado permanece não atingida, mas deixa de ser bloqueio para a sequência funcional aprovada. Não alterar o hot path nem reabrir a rodada de otimização sem nova decisão explícita.
