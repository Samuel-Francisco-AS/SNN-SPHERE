# ADR-0013 — Estado sináptico mutável e trilha incremental de aprendizagem

- **Estado:** Aceito
- **Data:** 2026-11-29

## Contexto

A implementação inicial representa cada sinapse como configuração imutável, incluindo o peso inicial. Para suportar plasticidade, o motor precisa alterar pesos durante a simulação sem expor arrays ou referências mutáveis aos consumidores e sem introduzir alocações no caminho quente.

A evolução será feita em etapas: estado mutável, STDP, homeostase, expansão para 500 neurônios, modulação por recompensa, persistência e integração ao domínio.

## Decisão

1. `Synapse` continua descrevendo a configuração estrutural e o peso inicial da conexão.
2. `SpikingNeuralNetwork` é o proprietário exclusivo do peso efetivo durante a execução. O armazenamento usa `DoubleArray` indexado pela posição estável da sinapse.
3. O motor mantém um índice de ID para posição, usado apenas em operações de configuração/inspeção, fora dos loops por tick.
4. Consumidores consultam `SynapseStateSnapshot`, um valor imutável que não expõe o buffer interno.
5. A mutação é feita por `updateSynapticWeight`, com visibilidade `internal`, para que mecanismos do módulo neural possam atualizar pesos sem oferecer edição arbitrária aos módulos consumidores.
6. Pesos permanecem magnitudes finitas e não negativas; a polaridade excitatória/inibitória define o sinal aplicado à corrente.
7. `reset()` limpa estado dinâmico da simulação, filas e correntes, mas preserva os pesos efetivos. Reset de aprendizagem, quando necessário, será uma operação distinta e explícita.
8. A inclusão de sinapses continua suportada durante a simulação; o buffer de pesos cresce geometricamente junto aos demais buffers sinápticos.
9. Esta etapa não implementa regra de aprendizagem, limites biológicos, STDP, homeostase, recompensa, persistência ou mudança de topologia.

## Alternativas consideradas

- Tornar `Synapse.weightNanoAmps` mutável: rejeitada porque mistura configuração estrutural com estado de execução e permite mutação por qualquer detentor da referência.
- Usar `MutableMap<String, Double>` para os pesos: rejeitada no caminho de simulação por custo de lookup/boxing e alocação; o motor já usa índices inteiros e arrays primitivos.
- Expor um setter público: rejeitada para manter a autoridade de atualização dentro do módulo neural.
- Recriar a topologia após cada aprendizagem: rejeitada porque interrompe estado corrente, atrasos pendentes e identidade das conexões.

## Consequências

### Positivas

- O peso efetivo pode mudar sem substituir a sinapse nem alterar seus índices.
- O caminho de entrega consulta o peso atual no momento da chegada, inclusive para eventos que já estavam agendados.
- A API de inspeção publica somente um snapshot imutável.
- O armazenamento permanece compacto e alinhado à estratégia de desempenho existente.
- `reset()` não apaga silenciosamente aprendizagem acumulada.

### Custos e riscos

- A configuração inicial e o peso efetivo passam a ser conceitos distintos; snapshots e futura persistência devem deixar isso explícito.
- O índice de IDs exige manutenção sincronizada com a inclusão de sinapses.
- A mutação interna ainda precisa de política de limites e regras de atualização, entregues nas etapas seguintes.
- Persistir/restaurar pesos requer formato versionado e validação de topologia, ainda não definidos.

## Critérios de saída da etapa 1

- Peso efetivo armazenado separadamente da configuração `Synapse`.
- Leitura externa por snapshot imutável.
- Mutação interna validada para valores finitos e não negativos.
- Entrega sináptica usa o peso efetivo atualizado.
- `reset()` preserva os pesos efetivos.
- Testes cobrem polaridade, atualização, valores inválidos, IDs desconhecidos e preservação após reset.
- Testes Gradle e build Android executados pelo ambiente Fedora antes de considerar a etapa validada.

## Trilha aprovada

1. Estado sináptico mutável.
2. STDP e testes matemáticos.
3. Homeostase e limites de estabilidade.
4. Configuração/validação de 500 neurônios.
5. Aprendizagem modulada por recompensas.
6. Persistência do estado aprendido.
7. Integração com o domínio e atividades futuras.


## Decisão adicional — STDP por chegada sináptica

- **Estado:** Implementação concluída e validada no Fedora em 2026-11-29 (`:core:domain:test :core:neural:test`, `test` e `assembleDebug` aprovados).
- **Escopo:** regra pair-based aditiva para sinapses excitatórias. Sinapses inibitórias permanecem inalteradas até que exista uma regra de plasticidade inibitória própria.
- **Configuração:** `StdpConfig` é opcional e desabilitada por padrão. Define taxas `aPlusNanoAmps` e `aMinusNanoAmps`, constantes temporais `tauPlusMs` e `tauMinusMs` e peso máximo.
- **Rastros:** cada sinapse mantém um rastro pré-sináptico; cada neurônio mantém um rastro pós-sináptico. Ambos decaem exponencialmente por passo.
- **Tempo:** o rastro pré-sináptico é registrado quando o spike chega à sinapse, respeitando `delaySteps`. Assim, a regra compara a chegada pré-sináptica com o disparo pós-sináptico, e não simplesmente a emissão na origem.
- **Equações:** para cada chegada pré-sináptica, `w ← max(0, w − A− · y)`; para cada spike pós-sináptico, `w ← min(wmax, w + A+ · x)`. `x` e `y` são os rastros anteriores ao tick, já decaídos. Os eventos do mesmo tick são avaliados antes de incrementar qualquer rastro, deixando pares de atraso zero neutros.
- **Estabilidade:** pesos ficam em `[0, wmax]` enquanto STDP está habilitada; configuração, peso inicial e atualizações internas são validados contra esse teto. Isso é um limite algorítmico local, não substitui a homeostase da etapa 3.
- **Reset:** limpa rastros e eventos pendentes, preservando pesos aprendidos, em continuidade com a decisão da etapa 1.
- **Custo:** rastros usam arrays primitivos indexados. O buffer temporário de chegadas cresce geometricamente e não cria uma lista/objeto por evento de STDP. A regra é executada somente quando explicitamente configurada.

### Critérios de saída da etapa 2

- Potenciação causal e depressão anti-causal conferidas por equações determinísticas.
- Atraso sináptico incorporado à comparação temporal.
- Pares simultâneos neutros; conexões inibitórias não alteradas.
- Pesos limitados e configuração inválida rejeitada.
- Reset limpa rastros sem apagar pesos.
- Testes core, suíte global e build Android executados no Fedora antes do aceite.

A implementação inicial não demonstra, por si só, aprendizagem de tarefas ou comportamento adaptativo útil. Isso exigirá protocolos experimentais e, posteriormente, modulação por recompensa.


## Decisão adicional — homeostase por taxa de disparo

- **Estado:** Implementação concluída e validada no Fedora em 2026-11-29 (`:core:domain:test :core:neural:test`, `test` e `assembleDebug` aprovados). A estabilidade global permanece em avaliação experimental.
- **Objetivo:** limitar deriva de atividade causada pela plasticidade sem impor um padrão comportamental rígido. A regulação atua sobre pesos excitatórios de entrada, não sobre identidade, estímulos ou conteúdo das experiências.
- **Configuração:** `HomeostasisConfig` é opcional e desabilitada por padrão. Expõe taxa-alvo (`targetFiringRateHz`), constante temporal do estimador (`rateTimeConstantMs`), ganho de adaptação (`learningRatePerSecond`), intervalo de atualização e limites inferior/superior dos pesos.
- **Estimador:** cada neurônio mantém uma taxa de disparo estimada por média móvel exponencial. A contribuição de cada spike é normalizada pelo passo e pela constante temporal; o estimador é atualizado a cada tick.
- **Regra:** a cada `updateIntervalSteps`, calcula-se o erro relativo limitado a [-1, 1]. Se a taxa estiver abaixo do alvo, pesos excitatórios de entrada avançam suavemente em direção ao limite superior; acima do alvo, avançam em direção ao limite inferior. A fração de ajuste é `1 - exp(-learningRatePerSecond × |erro| × intervaloEmSegundos)`.
- **Escopo:** sinapses inibitórias não são alteradas por esta regra. A etapa não altera limiar LIF, período refratário, estímulos ou gerador de atividade espontânea.
- **Limites combinados:** quando STDP e homeostase estão habilitadas, o motor usa a interseção dos limites configurados. Peso inicial, mutação interna, STDP e homeostase respeitam os limites efetivos. A configuração é rejeitada se o mínimo efetivo não for menor que o máximo.
- **Reset:** zera estimativas de taxa e contadores de intervalo, preservando pesos aprendidos, em continuidade com as decisões anteriores.
- **Custo:** rastros em arrays primitivos; cálculo de escala ocorre apenas no intervalo configurado. O estimador adiciona uma passagem linear pelos neurônios por tick somente quando a homeostase está habilitada.

### Critérios de saída da etapa 3

- Taxa abaixo do alvo aumenta gradualmente os pesos excitatórios de entrada.
- Taxa acima do alvo reduz gradualmente esses pesos.
- Sinapses inibitórias permanecem inalteradas.
- Limites inferior/superior são respeitados e combinados corretamente com STDP.
- Reset limpa a história homeostática sem apagar os pesos.
- Homeostase desabilitada por padrão e parâmetros inválidos rejeitados.
- Testes core, suíte global e build Android executados no Fedora antes do aceite.

A taxa-alvo é um parâmetro experimental, não uma prescrição universal de frequência para todos os neurônios. Valores padrão são pontos de partida e deverão ser avaliados com atividade espontânea, estímulos e topologias reais. A homeostase por scaling sináptico é uma primeira proteção, não prova estabilidade global da rede nem substitui métricas de atividade, saturação e silêncio nos experimentos.


## Decisão adicional — triagem experimental de estabilidade da rede 200

- **Estado:** Harness determinístico executado e aprovado no Fedora em 2026-11-29; os comandos do teste focal, suíte global e build Android passaram.
- **Objetivo:** observar se STDP + homeostase mantêm métricas finitas e pesos limitados sob diferentes intensidades de atividade de fundo, sem confundir testes locais do algoritmo com estabilidade global.
- **Topologia:** `Network200Factory`, 200 neurônios, conectividade dirigida de 0,08, peso inicial de 1,5 nA e seeds fixas. A factory aceita `StdpConfig` e `HomeostasisConfig` opcionais e expõe a lista de IDs das sinapses para inspeção experimental.
- **Cenários:** drive de fundo Poisson de 0,5 Hz, 2 Hz e 8 Hz. Cada cenário compara baseline sem plasticidade e condição adaptativa com STDP + homeostase, usando a mesma seed para preservar topologia e sequência de estímulos.
- **Duração e observação:** 3.000 passos de 1 ms por condição. O teste coleta taxa média populacional, taxa máxima por neurônio, quantidade de neurônios ativos, taxa populacional em janelas de 1.000 passos e mínimo/máximo/média dos pesos.
- **Critérios automatizados:** métricas finitas e não negativas; rede adaptativa não completamente silenciosa; taxa máxima por neurônio compatível com o limite de 500 Hz decorrente do período refratário padrão de 2 ms; pesos dentro de [0,25 nA, 4,0 nA]; mudança da média de pesos em relação ao baseline.
- **Limitações:** é uma triagem determinística de regressão, não uma prova matemática de estabilidade, não cobre múltiplas seeds nem toda a faixa de parâmetros e não estabelece validade biológica. As métricas automatizadas do ensaio foram verificadas pelos critérios do teste. A inspeção de métricas de dispositivo permanece obrigatória antes de habilitar 500 no runtime.
- **Comando focal:** `./gradlew :core:neural:test --tests dev.snnsphere.neural.NetworkStabilityExperimentTest`.

O gate experimental da rede 200 foi aprovado. A expansão para 500 neurônios pode avançar para validação funcional no core, mas a adoção como padrão permanece condicionada a testes e benchmark no dispositivo Android alvo.


## Decisão adicional — escala experimental de 500 neurônios

- **Estado:** Configuração e teste funcional adicionados à branch; validação Gradle/Fedora pendente.
- **Objetivo:** verificar que a topologia e os mecanismos de plasticidade já implementados conseguem operar com 500 unidades antes de medir custo sustentado no Android.
- **Configuração:** `Network200Factory.LARGE_NETWORK_NEURON_COUNT = 500`. O padrão de produção permanece em `DEFAULT_NEURON_COUNT = 200`; a expansão não altera automaticamente o runtime ou a UI.
- **Topologia:** 500 neurônios, fração excitatória padrão de 80% (400 excitatórios e 100 inibitórios), conectividade dirigida de 8%, sem autossinapses. O número esperado de sinapses é `500 × 499 × 0,08 ≈ 19.960`; o resultado exato depende da seed.
- **Teste:** `Network500ExperimentTest` usa seed fixa, exige IDs de sinapse únicos e contagem entre 18.500 e 21.500, executa 300 passos com STDP + homeostase e verifica atividade, avanço do tick e limites de peso de 0,25 a 4,0 nA.
- **Limitações:** o teste não mede heap, alocações, GC, CPU, bateria, temperatura nem fator de tempo real. Também não prova estabilidade para seeds ou parâmetros arbitrários.
- **Gate Fedora:** executar `./gradlew :core:neural:test --tests dev.snnsphere.neural.Network500ExperimentTest`, seguido dos testes core, suíte global e `assembleDebug`.
- **Gate de dispositivo:** mesmo após os testes de core, manter 200 como padrão até benchmark sustentado no Moto G06, registrando CPU, memória/heap, GC, fator de tempo real e temperatura. Só então decidir se 500 pode ser habilitado no runtime.


## Registro de observação e decisão de sequência — 2026-11-29

O runtime Android foi configurado experimentalmente para 500 neurônios. Em observação breve no Moto G06, o usuário reportou RTF 0,10× (oscilando principalmente entre 0,08× e 0,12×), tick 8.676, 16.050,5 disparos conforme o indicador do painel e passo neural de 10.302,7 µs. A integração neural foi 9.064,1 µs (~88%) e entrega/ativação 1.103,4 µs (~10,7%). O usuário percebeu maior estabilidade em relação à experiência anterior com 200 neurônios.

Esta evidência é observacional e qualitativa; não representa benchmark sustentado, comparação controlada nem prova de estabilidade global. STDP e homeostase permanecem desativadas no runtime Android. O registro integral e a decisão de adiar otimizações estão em [PERFORMANCE.md](../PERFORMANCE.md).

**Decisão:** prosseguir com a etapa 5, aprendizagem modulada por recompensas, sem reabrir a otimização de desempenho nesta fase. A meta de RTF sustentado e a investigação comparativa 200/500 ficam adiadas para uma rodada futura e não bloqueiam as etapas funcionais restantes. Preservar a implementação atual e seus contratos; nenhuma alteração de hot path é autorizada por este registro.


## Etapa 5 — modulação por recompensa (implementação inicial; validação pendente)

**Decisão arquitetural:** recompensa é um sinal avaliativo separado de ExternalStimulus. Não injeta corrente, não agenda estímulos e não avança o relógio neural. A rede recebe RewardSignal(value) por applyReward; o valor finito pertence a [-1, 1], com zero neutro. A funcionalidade requer RewardModulationConfig explícita e permanece desabilitada por padrão.

A elegibilidade é mantida por sinapse excitatória, com rastros pré e pós independentes dos rastros STDP e decaimento exponencial. Uma chegada pré após atividade pós gera elegibilidade negativa; um disparo pós após chegada pré gera elegibilidade positiva. O sinal de recompensa multiplica a elegibilidade acumulada para atualizar magnitude sináptica, com taxa, limite de alteração por aplicação e limites de peso configuráveis. Sinapses inibitórias não são modificadas nesta primeira regra. A inspeção é somente leitura por eligibilityState; o resultado de applyReward informa quantidade de sinapses alteradas e delta total assinado.

reset() limpa rastros e elegibilidade, preservando pesos aprendidos, seguindo o contrato existente do motor. A fábrica aceita configuração opcional. Nenhuma ativação foi feita no NeuralSimulationService; a etapa não muda o runtime Android atual.

Testes adicionados em RewardModulationTest: reforço positivo, punição negativa, neutralidade sem avanço do tick, decaimento, reset, preservação do peso, opt-in, validação de entradas e limites. **A implementação está na branch, mas aguarda execução no Fedora; não declarar validada até o usuário confirmar os comandos.**

Limitações deliberadas da primeira versão: regra de elegibilidade pareada e aditiva; somente excitatórias; sem política de atribuição de crédito por tarefa, sem persistência e sem interface de domínio. Essas capacidades serão tratadas em etapas posteriores, com testes e decisão arquitetural próprios.
