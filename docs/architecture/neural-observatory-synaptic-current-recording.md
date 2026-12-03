# Neural Observatory — registro e reprodução da corrente sináptica

**Data:** 2026-12-03  
**Branch:** `feat/neural-observatory-2d`  
**Estado:** contrato semântico decidido; instrumentação do motor e buffer temporal implementados e publicados; testes locais, DTOs, serviço e visualização pendentes.

## Objetivo

Acrescentar ao registro temporal uma trilha observacional das contribuições de corrente sináptica realmente aplicadas aos neurônios pós-sinápticos. A trilha deverá ser reproduzível no mesmo cursor temporal já usado para estados neuronais e spikes.

## Semântica do motor atual

A inspeção de `SpikingNeuralNetwork.advanceStep()` estabeleceu esta ordem:

1. `deliverArrivalsForCurrentTick()` remove as entregas pendentes do tick atual e soma o peso com sinal ao acumulador da sinapse.
2. Durante o loop de integração, cada neurônio percorre suas sinapses de entrada, lê `synapticCurrents[synapseIndex]` e soma o valor à corrente total de entrada.
3. Depois da integração de todos os neurônios, `decaySynapticCurrents()` multiplica cada acumulador pelo fator exponencial configurado.
4. O tick da rede avança.

Logo, a observação canônica é o valor do acumulador **antes do decaimento**, no instante em que é lido e incorporado à soma do neurônio. Esse é o valor que efetivamente contribuiu para a integração daquele passo.

## Contrato de evento

Cada contribuição não nula será registrada como evento imutável:

| Campo | Significado |
| --- | --- |
| `tick` | Tick de integração em que a corrente foi aplicada |
| `simulationTimeMs` | `tick * deltaTimeMs`, no relógio simulado do passo |
| `synapseId` | Identidade estável da conexão |
| `sourceNeuronId` | Neurônio pré-sináptico |
| `targetNeuronId` | Neurônio cuja integração recebeu a contribuição |
| `polarity` | Excitatória ou inibitória |
| `appliedCurrentNanoAmps` | Valor assinado realmente somado, em nA |
| `weightNanoAmps` | Magnitude de peso vigente no momento da leitura, em nA |
| `delaySteps` | Atraso configurado da conexão, em passos |

O sinal do valor aplicado deve ser preservado. A polaridade também será preservada explicitamente para facilitar leitura e validação. Corrente excitatória será positiva; inibitória, negativa, conforme o modelo atual.

Eventos de corrente são amostras discretas de contribuição por passo, não impulsos novos nem spikes. A chegada que iniciou ou reforçou a corrente pode ter ocorrido em um tick anterior. O campo `weightNanoAmps` é metadado; não deve ser confundido com a corrente residual efetivamente aplicada.

## Arquitetura de captura

- Adicionar um observador opcional ao caminho de integração da rede.
- O observador é chamado no mesmo ponto em que cada corrente é lida e somada.
- Com observador ausente, o motor não cria evento, lista ou callback por sinapse.
- O scheduler conecta o observador ao `TemporalRecordingBuffer` somente enquanto a captura temporal estiver ativa.
- O buffer armazena eventos em uma estrutura limitada, preserva ordem temporal e remove eventos anteriores ao horizonte móvel.
- A capacidade inicial deve ser conservadora e independente dos limites de amostras de estado e spikes. Excesso gera contador `droppedSynapticCurrentEvents`; nunca descarte silencioso.
- A captura de corrente não deve exigir snapshot completo por tick nem cópia do histórico em cada frame.
- A conversão para DTOs de domínio ocorre somente ao congelar/publicar o registro, fora do caminho quente sempre que possível.

## Reprodução

No cursor temporal (t), para cada sinapse, a interface seleciona o último evento original com `simulationTimeMs <= t`. Como o motor registra a contribuição em cada passo enquanto o acumulador é não nulo, esse evento representa o último valor conhecido aplicado naquela sinapse até o cursor. A âncora temporal inicial deve tratar todas as correntes como zero antes da primeira contribuição registrada.

Não interpolar valores entre ticks. Não reconstruir uma corrente a partir de spikes, pesos ou parâmetros. Se a retenção descartar eventos, a interface deve expor o contador e evitar sugerir completude que os dados não oferecem.

## Representação visual incremental

1. **Detalhe:** destacar a aresta individual com corrente não nula. Cor representa polaridade; intensidade/espessura/brilho representam magnitude absoluta com escala limitada e documentada. A direção visual é origem → destino.
2. **Inspeção:** ao selecionar uma sinapse, exibir origem, destino, polaridade, corrente aplicada (nA), peso vigente (nA), atraso (passos), tick e tempo.
3. **Reprodução:** a geometria da conexão permanece estrutural; apenas o overlay de atividade é derivado do evento selecionado no cursor. Pausa, direção, velocidade e passo por amostra continuam sendo controles do player, nunca do motor.
4. **Visão geral:** agregação por população não será incluída no primeiro incremento. Só poderá ser adicionada com regra de agregação explícita (por exemplo, soma assinada e contagem de conexões ativas), sem confundir magnitude agregada com uma corrente individual.

## Limites e riscos

O volume é potencialmente elevado: uma conexão com corrente residual pode produzir um evento por tick durante vários passos. O buffer já é limitado, mas a nova trilha exige seu próprio orçamento, contador de descarte e medição de memória/custo. O limite inicial deverá ser validado no Moto G06 com a topologia de referência antes de ser considerado adequado.

A interface já tem custo conhecido em zoom-out; não atualizar a geometria estrutural nem reconstruir toda a topologia por evento. O estado de corrente deve ser projetado em lookup por sinapse e o Canvas deve consumir uma projeção imutável, com renderização de detalhe restrita às arestas visíveis/selecionadas.

## Plano de implementação e validação

1. **Core neural e buffer (implementados; testes direcionados aprovados por Sam):** evento no ponto real de integração, retenção limitada a 50.000, poda temporal e contador de descarte.
2. **Domínio/serviço (implementados; testes e compilação aprovados):** DTO imutável e projeção apenas nas fronteiras de lifecycle.
3. **Player/Canvas (implementados; compilação aprovada):** recorte temporal por sinapse, overlay de detalhe e painel de inspeção; player sem acesso ao scheduler.
4. **Validação local:** testes de domínio e compilação de neural/entity/app aprovados em 2026-12-03.
5. **Dispositivo pendente:** avaliar estabilidade, responsividade, memória e legibilidade no Moto G06 antes de aceitar a trilha.

## Não objetivos

- Alterar a equação current-based, pesos, atrasos ou constantes de decaimento.
- Mudar scheduler, tick, ordem causal, estímulos, spikes, STDP, homeostase, recompensa ou comportamento motor.
- Inferir transmissão a partir de spikes pré-sinápticos.
- Persistência em disco ou exportação nesta primeira fatia.
- Correntes pós-sinápticas agregadas por neurônio como substituto da trilha por sinapse.


## Estado de implementação — integração de domínio e interface

A trilha foi conectada à apresentação:
- DTO de domínio e validação de ordem/sinal adicionados.
- Serviço projeta eventos e contador de descarte apenas ao publicar o registro congelado.
- Player recorta os eventos reais entre a amostra selecionada e o cursor.
- Canvas mapeia cada evento pelo ID estável da sinapse, aplica overlay no detalhe e permite selecionar uma aresta para inspecionar sua contribuição, polaridade, origem/destino, peso inicial e atraso.

O overlay é deliberadamente um retrato de contribuições observadas no intervalo amostra→cursor. Não se afirma que seja um traçado contínuo da corrente nem se extrapola o decaimento quando não há evento. Testes de domínio e compilação dos módulos neural/entity/app aprovados em 2026-12-03; validação de desempenho/legibilidade no Moto G06 permanece pendente.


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


## Revisão após validação no Moto G06 — regressão de desempenho (2026-12-03)

A primeira validação real revelou que a coleta síncrona por contribuição é excessivamente cara na topologia Sphere-500: o indicador de tempo real simulado caiu da faixa anterior de 0,25x–0,32x para 0,05x–0,06x, e o buffer de 50.000 eventos reportou 16.228.523 correntes descartadas. A inspeção do código confirmou criação de evento e chamada sincronizada do buffer dentro do loop de integração para cada corrente não nula. A causa é fortemente suspeita, mas requer A/B controlado.

**A trilha de corrente não está aceita.** Não aumentar o buffer como paliativo. Redesenhar a captura para remover alocação/lock por contribuição do caminho quente, declarar a resolução temporal e validar custo, memória e fidelidade. Ver [registro da regressão](../implementation/2026-12-03-neural-observatory-synaptic-current-performance-regression.md).

## Evidência no Moto G06: diagnóstico A/B de desempenho (2026-12-03)

Com a captura de correntes desativada no scheduler, Sam observou recuperação do fator de tempo real simulado para **0,25x–0,30x**. Isso se aproxima da faixa anterior à instrumentação (**0,25x–0,32x**) e contrasta com **0,05x–0,06x** quando a captura estava ativa. A rede continuou aplicando correntes sinápticas normalmente; somente a emissão/armazenamento dos eventos de observabilidade foi bypassada.

A evidência no dispositivo confirma fortemente a regressão causada pela instrumentação síncrona no caminho crítico. Manter `captureSynapticCurrents = false` na aplicação até existir uma coleta redesenhada e validada. A interface de corrente não deve ser considerada funcional/aceita nessa configuração diagnóstica.

## Redesenho da captura — amostragem compacta (implementado, validação pendente)

O callback por contribuição foi substituído no caminho de produção por amostragem compacta por tick:

- O scheduler solicita uma amostra a cada 20 ticks (20 ms quando `deltaTimeMs = 1.0`). O intervalo é configurável por `synapticCurrentSampleIntervalTicks`.
- Dentro do loop de integração, a rede apenas escreve índice da sinapse, corrente aplicada e peso vigente em arrays primitivos pré-alocados. Não cria `SynapticCurrentEvent` nem executa callback/lock por contribuição.
- Após integrar todos os neurônios e antes do decaimento das correntes, a rede faz uma única chamada por tick amostrado, com os arrays reutilizados e uma contagem de entradas válidas.
- O buffer copia somente a região ativa dos arrays, retém no máximo 512 quadros e limita a 50.000 contribuições retidas. A remoção de quadros é atômica e contabiliza todas as contribuições descartadas.
- IDs, origem/destino, polaridade e atraso são reconstruídos a partir dos metadados imutáveis da topologia apenas quando `snapshot()` publica o histórico congelado. Peso e corrente são os valores observados naquele tick.
- A configuração da aplicação reativa a captura usando o novo caminho compacto. O bypass de diagnóstico fica disponível via `captureSynapticCurrents = false`.

A resolução temporal é discreta: a visualização representa contribuições nos ticks amostrados, não cada tick da simulação. Nenhuma corrente é inferida a partir de spikes e nenhuma dinâmica foi alterada. Testes adicionados para ticks de amostragem e limites de retenção. **Ainda não executados por Sam; compilação e validação no Moto G06 pendentes.**

## Correção da interface do observador em lote (2026-12-03)

O buffer agora implementa explicitamente `SynapticCurrentSampleObserver` além do contrato legado e encaminha `onCurrentSample` para a retenção compacta. Isso corrige o erro de tipo encontrado na compilação do scheduler. Validação local pendente.

## Revisão visual — pulsos sinápticos de alto contraste (2026-12-03)

Após Sam relatar que o overlay anterior era difícil de perceber durante a inspeção temporal, a representação foi reforçada:

- Arestas individuais recebem halo externo, traço luminoso central e núcleo brilhante móvel, em vez de apenas pequenas variações de espessura/opacidade.
- O núcleo percorre a aresta origem → destino conforme a posição do cursor em relação ao timestamp do evento. Como o progresso é derivado do relógio temporal, a reprodução reversa faz o núcleo recuar; o passo discreto continua usando os timestamps gravados.
- O intervalo de percurso deriva dos timestamps das amostras adjacentes, sem pressupor uma duração fixa.
- Ciano identifica corrente excitatória; âmbar identifica corrente inibitória. A magnitude absoluta observada controla a intensidade, com piso de visibilidade.
- Em zoom intermediário/de detalhe, os eventos são desenhados nas conexões individuais visíveis ou selecionadas.
- Em visão geral, os eventos são agregados por população de origem/destino e polaridade. A intensidade agregada é a soma das magnitudes absolutas, e o pulso usa um evento representativo. Essa vista não deve ser interpretada como corrente de uma única sinapse.

A revisão continua estritamente observacional: usa apenas eventos gravados, sem inferir correntes de spikes, interpolar valores, extrapolar decaimento ou alterar a dinâmica/scheduler. A implementação está publicada em `NeuralObservatoryScreen.kt` e `NeuralTemporalPlaybackControls.kt`; validação local e no Moto G06 ainda pendentes. Registro: [reforço visual dos pulsos sinápticos](../implementation/2026-12-03-neural-observatory-synaptic-pulse-visualization.md).
