# Investigação de desempenho: integração LIF, decaimento sináptico e scheduler

**Data:** 2026-11-29  
**Branch inspecionada:** `perf/neural-step-hot-path`  
**Commit inspecionado:** `d0b4f30ad600c208fc9c1c8bfc782590872a5908`  
**Dispositivo de referência:** Moto G06  
**Escopo:** análise estática do caminho crítico e interpretação das capturas de profiling fornecidas pelo usuário. Nenhuma otimização de código foi implementada nesta investigação.

## 1. Resumo executivo

A análise identificou três grupos de custos com potencial de impacto:

1. **Integração LIF:** cada neurônio produz um `NeuronStepResult` e um `NeuronSnapshot` em toda chamada de `LifNeuron.step()`, inclusive quando o motor de rede só precisa saber se houve disparo. A remoção dos snapshots completos da rede não removeu essas alocações internas. Também há uma chamada de `exp()` por neurônio em cada tick ativo.
2. **Decaimento e acesso sináptico:** a corrente e o fator de decaimento são guardados em mapas indexados por `String`. O motor percorre as sinapses para decair correntes e volta a percorrer as conexões de entrada dos neurônios para somá-las, realizando buscas em mapas no caminho quente.
3. **Scheduler:** enquanto está rodando, o Actor executa `withTimeoutOrNull(stepIntervalMs) { commands.receive() }` antes de cada tick. Com o intervalo padrão de 1 ms, isso impõe uma espera após o processamento do tick anterior, mesmo quando o processamento já levou mais de 1 ms. A métrica de espera observada fica perto de 2,1–2,25 ms por tick, incluindo timeout, despertar e despacho.

**Prioridade recomendada:** primeiro eliminar objetos descartáveis do caminho LIF e reduzir acessos indiretos no motor; em paralelo, desenhar uma temporização por deadline para o scheduler. Não alterar simultaneamente as três áreas: implementar, validar e medir cada mudança isoladamente.

## 2. Evidências e limites dos dados

### 2.1 Capturas fornecidas pelo usuário

Valores médios por tick, em microssegundos:

| Métrica | Baixa anterior | Baixa atual | Alta anterior | Alta atual |
|---|---:|---:|---:|---:|
| Passo neural total | 10.353,8 | 8.448,6 | 3.891,7 | 3.087,8 |
| Integração LIF | 4.387,7 | 4.019,6 | 2.035,4 | 1.752,0 |
| Decaimento sináptico | 5.577,6 | 4.132,8 | 1.616,4 | 1.173,3 |
| Espera do scheduler | 2.397,0 | 2.246,3 | 1.966,8 | 2.149,1 |
| Tempo real | 0,08× | 0,09× | 0,17× | 0,19× |

A captura posterior ao pré-cálculo apresenta redução observada de aproximadamente 18,4% no passo neural na condição baixa e 20,7% na alta. O bloco de decaimento caiu aproximadamente 25,9% e 27,4%, respectivamente. São comparações de capturas rápidas, não benchmark controlado; não permitem atribuir toda a diferença exclusivamente à alteração nem estimar variância.

Nas capturas atuais, as fases internas somam aproximadamente 8.424,8 µs de 8.448,6 µs na condição baixa e 3.069,8 µs de 3.087,8 µs na alta. A diferença restante é pequena, mas os valores são médias de instrumentação e podem conter custo de medição/arredondamento.

### 2.2 Limitações

- Não há amostras repetidas controladas, percentis, temperatura, estado de energia ou duração sustentada documentados.
- Não há perfil de CPU por método, contagem de alocações, pausas de GC ou trilha Perfetto.
- A instrumentação mede blocos, não atribui custo a cada instrução ou chamada.
- A métrica “espera do scheduler” mede o intervalo inteiro ao redor de `withTimeoutOrNull`, não apenas o tempo nominal de 1 ms.
- A análise do código confirma trabalho executado, mas não mede isoladamente quanto cada operação custa no Moto G06.

Consequentemente, os itens abaixo são classificados como **fatos estáticos** ou **hipóteses a medir**, e não como ganhos garantidos.

## 3. Investigação A — integração de `LifNeuron`

Arquivo: `core/neural/src/main/kotlin/dev/snnsphere/neural/LifNeuron.kt`

### 3.1 Caminho atual

Para cada chamada a `step(deltaTimeMs, inputCurrentNanoAmps)`, o código:
1. valida `deltaTimeMs` e a corrente com `require`;
2. atualiza o estado refratário;
3. calcula o potencial de equilíbrio;
4. calcula `exp(-activeDurationMs / membraneTimeConstantMs)`;
5. atualiza o potencial de membrana;
6. verifica o limiar e, se necessário, reseta o potencial e inicia o refratário;
7. chama `result()`, que cria um `NeuronStepResult` contendo `snapshot()`;
8. `snapshot()` cria um novo `NeuronSnapshot`.

O caminho de `SpikingNeuralNetwork.advanceStep()` consome apenas `result.spikeEmitted`. O snapshot individual criado dentro do resultado não é usado pelo motor. O snapshot completo da rede é criado separadamente apenas nas janelas de observação.

### 3.2 Fatos estáticos encontrados

- O motor executa uma chamada de integração por neurônio a cada tick.
- Cada chamada normal cria um `NeuronStepResult` e um `NeuronSnapshot`, mesmo quando não há disparo.
- O ramo refratário que retorna antecipadamente também cria o resultado e o snapshot.
- A função exponencial é calculada por chamada quando o neurônio integra; no caso de 200 neurônios, isso representa até 200 avaliações de `exp()` por tick.
- Os parâmetros do neurônio são imutáveis após a construção. A duração ativa pode ser menor que `deltaTimeMs` quando o tick atravessa o fim do período refratário.
- `LifNeuron.step()` é API pública e aceita diferentes valores de `deltaTimeMs`; não se deve introduzir cache global que assuma silenciosamente um único passo.

### 3.3 Oportunidades recomendadas

**A1 — caminho interno sem snapshot (prioridade muito alta).** Introduzir uma operação interna de avanço que atualize o estado e retorne somente um `Boolean` (ou resultado primitivo equivalente indicando disparo). A rede usa esse caminho. Manter `step()` público com o contrato atual, materializando `NeuronStepResult` e `NeuronSnapshot` para consumidores externos. Isso elimina até dois objetos por neurônio por tick no caminho da rede, sem alterar equações, limiar, refratariedade ou API pública.

**A2 — fator de decaimento da membrana pré-calculado (prioridade alta, após A1).** Para o caminho da rede com `deltaTimeMs` fixo, pré-calcular `exp(-deltaTimeMs / tau)` por conjunto de parâmetros ou por neurônio. Quando o tick atravessa o fim do período refratário, usar o fator correspondente à duração parcial; esse ramo é menos frequente e pode continuar calculando `exp()` ou usar uma estratégia de cache validada. Preservar o comportamento de `step()` para durações arbitrárias.

**A3 — separar API pública de hot path.** Evitar que a conveniência de retornar snapshots obrigue a rede a pagar o custo de alocação em todos os neurônios. Não remover validações públicas sem medir e sem manter as garantias de entrada finita.

**A4 — medir custo de alocação.** Usar Android Studio Profiler/Perfetto para confirmar alocações por tick, pressão de GC e tempo de CPU antes/depois de A1. O profiling atual não captura isso diretamente.

### 3.4 Riscos e testes obrigatórios

- Equivalência do potencial, disparo e refratariedade entre API pública e caminho interno após cada tick.
- Cobrir entrada sub-limiar, disparo, reset, tick totalmente refratário e tick que cruza parcialmente o fim da refratariedade.
- Confirmar que snapshots públicos continuam refletindo o estado correto e que o estado de `hasFired` é reiniciado a cada passo.
- Testar `deltaTimeMs` variável na API pública e garantir que o caminho otimizado da rede usa o fator compatível com o passo configurado.
- Comparar a sequência de spikes com a mesma semente e a mesma sequência de entradas.

## 4. Investigação B — correntes e decaimento sináptico

Arquivo: `core/neural/src/main/kotlin/dev/snnsphere/neural/SpikingNeuralNetwork.kt`

### 4.1 Caminho atual

A rede mantém:
- `synapses`: mapa de ID textual para objeto `Synapse`;
- `incomingSynapses` e `outgoingSynapses`: mapas de ID de neurônio para listas de objetos `Synapse`;
- `synapticCurrents`: mapa de ID de sinapse para `Double`;
- `synapticDecayFactors`: mapa de ID de sinapse para fator `Double`.

A integração de cada neurônio consulta sua lista de sinapses de entrada e soma cada corrente com `synapticCurrents.getValue(id)`. Depois da integração, `decaySynapticCurrents()` percorre todos os fatores e atualiza a corrente correspondente por outra busca no mapa.

### 4.2 Fatos estáticos encontrados

- A pré-computação já removeu `exp()` do loop de decaimento; a equação exponencial foi preservada.
- O loop de decaimento ainda percorre cada sinapse e faz acesso ao mapa de correntes por chave textual.
- A integração volta a percorrer as conexões de entrada e consulta a corrente por ID textual.
- Para uma topologia esparsa com 200 neurônios e probabilidade de conexão 0,08, a expectativa aproximada é de 3.184 conexões dirigidas (não é a contagem real garantida de uma semente específica).
- O custo atual cresce com o número de neurônios e conexões; o acesso por mapa, boxing de `Double` e indireção de objetos podem adicionar overhead no hot path.

### 4.3 Oportunidades recomendadas

**B1 — indexação inteira e armazenamento contíguo (prioridade muito alta).** Atribuir um índice inteiro estável a cada sinapse. Guardar correntes e fatores em arrays primitivos (`DoubleArray`) e representar as conexões de entrada/saída por índices. O loop passa a acessar posições contíguas sem hashing de `String` nem boxing. Manter um mapa de ID para índice somente nas fronteiras de API/comandos, não no loop por tick.

**B2 — estrutura de entrada pré-compilada.** Pré-calcular, para cada neurônio, a lista de índices de correntes que devem ser somadas. Evitar `incomingSynapses[neuron.id]`, `orEmpty()`, `sumOf` e lookup por ID em cada tick. Uma estrutura compacta CSR (offsets + índices) pode reduzir objetos e melhorar localidade de cache; começar com arrays de listas de índices se isso for mais simples e comparável.

**B3 — decaimento contíguo.** Percorrer `currents[i] *= decayFactors[i]` em arrays paralelos. Essa é uma transformação simples e preserva a ordem de atualização por sinapse. Comparar com a implementação atual isoladamente.

**B4 — manter semântica de topologia dinâmica.** `addSynapse()` deve continuar aceitando sinapses após a criação da rede. Pode ser necessário crescer/reconstruir os buffers e os índices de entrada/saída. `reset()` deve zerar correntes sem descartar fatores válidos.

**B5 — investigar sinapses inativas apenas com prova de equivalência.** Pular correntes iguais a zero pode reduzir trabalho se houver muitas sinapses inativas, mas adicionar ramificações e alterar a estrutura de iteração. Medir densidade de atividade e custo do branch antes de adotar.

### 4.4 Riscos e testes obrigatórios

- Preservar sinal excitatório/inibitório, atraso de entrega, soma de múltiplas chegadas na mesma sinapse e ordem temporal: integração usa a corrente corrente do tick; decaimento ocorre depois.
- Preservar inclusão dinâmica de sinapses, IDs duplicados rejeitados, endpoints válidos e reset.
- Comparar por tick correntes sinápticas, potenciais, spikes e timestamps com uma implementação de referência.
- Incluir redes pequenas determinísticas, sinapses múltiplas, atrasos diferentes e conexões sem disparos.
- Não trocar `Double` por `Float` nem aproximar exponenciais nesta etapa.

## 5. Investigação C — scheduler e temporização

Arquivo: `core/neural/src/main/kotlin/dev/snnsphere/neural/SimulationScheduler.kt`

### 5.1 Caminho atual

Enquanto `running == true`, o Actor aguarda:

```kotlin
withTimeoutOrNull(config.stepIntervalMs) { commands.receive() }
```

Se um comando chegar antes do timeout, o Actor o processa e volta ao loop. Se o timeout expirar, copia e limpa as correntes pendentes, executa um tick e retorna ao início do loop. O padrão de `stepIntervalMs` é 1 ms.

### 5.2 Fatos estáticos e interpretação

- O timeout ocorre antes de cada tick e, portanto, adiciona uma espera após o processamento do tick anterior.
- Se o processamento neural consumir 3 ms e o timeout consumir aproximadamente 1 ms, o ciclo de parede pode se aproximar de 4 ms, antes de outros custos. O scheduler não está usando o intervalo como deadline absoluto.
- As capturas atuais registram 2.246,3 µs de espera na condição baixa e 2.149,1 µs na alta. Essa métrica envolve espera/timeout, despertar e despacho; não significa que o parâmetro configurado esteja em 2 ms.
- O comportamento atual evita catch-up bursts: não tenta executar ticks acumulados para recuperar tempo perdido.
- Com o passo neural alto atual de aproximadamente 3,09 ms e a espera medida de aproximadamente 2,15 ms, o tempo de ciclo fica na ordem de 5,2 ms, coerente com o fator observado de aproximadamente 0,19×.

### 5.3 Oportunidades recomendadas

**C1 — pacing por deadline absoluto (prioridade muito alta).** Em vez de esperar 1 ms depois de cada tick, calcular o instante-alvo do próximo tick a partir de uma linha temporal monotônica. Depois de concluir um tick, aguardar somente o tempo restante até o próximo deadline. Se o processamento já ultrapassou o deadline, iniciar o próximo tick sem adicionar outra espera artificial. Isso remove a soma sistemática de “tempo de processamento + 1 ms”.

**C2 — preservar responsividade a comandos.** A espera até o deadline deve continuar selecionável/interrompível pelo canal de comandos. Pause, stop, shutdown, estímulos e correntes externas devem continuar sendo processados com latência limitada. Comandos pendentes devem ser drenados/processados de maneira controlada antes do tick correspondente, sem starvation.

**C3 — explicitar política de velocidade.** O atual `stepIntervalMs` descreve uma espera fixa pós-tick, não uma taxa-alvo robusta. Considerar renomear/documentar como período mínimo entre deadlines ou introduzir um alvo de pacing. Não prometer 0,5× por configuração: o motor precisa ter capacidade computacional para isso.

**C4 — preservar política sem bursts.** Se o Actor estiver atrasado, não executar uma sequência de ticks para recuperar deadlines passados. Reancorar o próximo deadline conforme política explícita, ou avançar um único tick e definir o seguinte a partir do relógio atual. Documentar a política e testá-la com relógio injetável/falso.

**C5 — separar medições.** Medir tempo de espera efetiva, atraso do deadline, tempo de processamento do tick e latência de comandos como métricas distintas. A métrica atual combina vários fatores e dificulta diagnóstico.

### 5.4 Riscos e testes obrigatórios

- Pause/Resume/Stop/Shutdown durante espera e durante carga.
- Estímulo agendado para o próximo passo e correntes submetidas em sequência.
- Garantir que nenhum comando confirmado seja perdido e que correntes simultâneas continuem somadas.
- Testar atraso artificial do motor e provar que não há catch-up burst.
- Testar relógio monotônico e deadlines com tolerâncias realistas; testes não devem depender de sleeps frágeis.
- Verificar cancelamento do escopo, encerramento do Actor e backpressure do canal.

## 6. Visão integrada e priorização

| Ordem | Área | Ação | Motivo |
|---|---|---|---|
| 1 | LIF | Remover `NeuronStepResult`/`NeuronSnapshot` descartáveis do hot path | Trabalho por neurônio, todos os ticks; provável pressão de alocação |
| 2 | Scheduler | Pacing por deadline, sem espera pós-tick redundante | Custo de ciclo estrutural que não melhora a simulação |
| 3 | Sinapses | Arrays primitivos e índices inteiros | Remove hashing/boxing em milhares de acessos por tick |
| 4 | LIF | Pré-calcular fator de membrana no caminho de passo fixo | Reduz avaliações de `exp()` por tick |
| 5 | Sinapses | Compactar adjacency e otimizar entregas pendentes | Melhora localidade e reduz objetos/coleções |
| 6 | Instrumentação | Alocação/GC, Perfetto e métricas de deadline | Confirma a origem dos ganhos e regressões |

A ordem 1–3 é uma prioridade de investigação/implementação, não uma afirmação de que os ganhos serão aditivos. Fazer uma alteração por vez e medir depois de cada uma.

### 6.1 Orçamento de desempenho

Para alcançar 0,50× com passo simulado de 1 ms, o ciclo completo precisa avançar em média 1 ms simulado a cada 2 ms de parede. O valor atual de 0,19× corresponde a cerca de 5,26 ms de parede por milissegundo simulado. O pacing por deadline pode remover espera redundante, mas não torna um tick de 3–8 ms mais rápido. O motor também precisa reduzir substancialmente o custo de integração e sinapses.

O objetivo deve ser avaliado no cenário completo, não apenas somando médias do profiling. A medição final precisa incluir publicação, comandos, UI/serviço e execução sustentada.

## 7. Plano de validação proposto

Para cada mudança:
1. Criar uma alteração isolada e registrar commit/base.
2. Executar `./gradlew :core:domain:test :core:neural:test` e `./gradlew test`.
3. Executar `./gradlew assembleDebug`.
4. Comparar equivalência determinística de estados e spikes, não apenas aprovação de testes unitários.
5. Medir no Moto G06 com mesma semente, topologia, estado térmico, energia, tela e duração; realizar aquecimento e pelo menos três amostras de 3–5 minutos.
6. Registrar mediana, p10/p90, fator de tempo real, duração do tick, atraso do deadline, CPU, memória/alocações/GC e temperatura.
7. Reverter ou revisar qualquer mudança que altere spikes, timestamps, correntes, refratariedade ou semântica de comandos sem decisão explícita.

**Critério de aceite permanece:** pelo menos 0,50× sustentado no Moto G06 com 200 neurônios, sem perda de ticks, regressão funcional, crescimento contínuo de memória ou degradação térmica inaceitável.

## 8. Estado desta investigação

- [x] Inspecionar `LifNeuron` e o caminho de integração em `SpikingNeuralNetwork`.
- [x] Inspecionar armazenamento, agregação e decaimento sináptico.
- [x] Inspecionar loop de temporização e processamento de comandos do scheduler.
- [x] Relacionar achados estáticos às capturas de profiling fornecidas.
- [x] Registrar oportunidades, riscos, testes e plano de medição.
- [ ] Implementar otimizações.
- [ ] Executar benchmark controlado e confirmar ganhos por área.

**Conclusão:** a maior oportunidade imediata no LIF é eliminar os snapshots individuais descartáveis; nas sinapses, remover mapas/IDs textuais do hot path; no scheduler, deixar de adicionar um timeout completo após cada tick e passar a usar deadlines absolutos. Essas três mudanças atacam fontes diferentes de custo e devem ser implementadas e medidas isoladamente.


## 9. Implementação das otimizações LIF e scheduler — 2026-11-29

**Commits de implementação:** `b0c96b0` (LIF), `54ec5e3` (integração da rede), `52d5458` (scheduler).  
**Teste de equivalência adicionado:** `afdf311`.

### 9.1 LIF sem alocações descartáveis

- `LifNeuron` agora expõe internamente `advanceAndReportSpike(deltaTimeMs, inputCurrentNanoAmps): Boolean`.
- O método atualiza os mesmos campos, aplica a mesma equação exponencial, limiar e período refratário e retorna somente se houve disparo.
- `SpikingNeuralNetwork.advanceStep()` usa esse caminho e não cria `NeuronStepResult` nem `NeuronSnapshot` para cada neurônio/tick.
- A API pública `LifNeuron.step()` preserva o contrato e continua retornando `NeuronStepResult` com snapshot.
- Foi adicionado teste que compara passo público e caminho interno ao longo de uma sequência que atravessa disparo e refratariedade.

### 9.2 Scheduler por deadline monotônico

- O scheduler mantém um deadline monotônico usando `System.nanoTime()`.
- Start e Resume definem o primeiro deadline para um intervalo à frente.
- A espera usa apenas o tempo restante até o deadline, arredondado para cima à precisão de milissegundos de `withTimeoutOrNull`.
- Quando o deadline já passou, o Actor verifica primeiro um comando já enfileirado; se não houver, inicia um tick imediatamente, sem acrescentar outro intervalo completo.
- O deadline seguinte é calculado a partir do início real do tick recém-iniciado. Se um tick exceder o período, o próximo pode iniciar imediatamente, mas o deadline subsequente é reancorado ao início real desse tick, evitando rajadas de catch-up.
- Pause, Stop, Shutdown e comandos de estímulo/corrente continuam sendo recebidos pelo mesmo Actor. A métrica de espera passa a acumular apenas o tempo efetivamente gasto aguardando antes do deadline, em vez de todo o intervalo de timeout quando o Actor já está atrasado.
- A configuração `stepIntervalMs` agora é documentada como intervalo mínimo entre deadlines/inícios de passos, não como atraso pós-conclusão.

### 9.3 Validação pendente

A implementação e o teste foram enviados à branch remota. **Nenhum teste Gradle, build Android ou benchmark de aparelho foi executado por esta alteração remota.** Validar no Fedora:
```bash
./gradlew :core:domain:test :core:neural:test
./gradlew test
./gradlew assembleDebug
```
Depois, medir no Moto G06 com o mesmo protocolo do baseline. Comparar especialmente alocações/GC, integração LIF, tempo real e espera efetiva do scheduler. O profiling atual não prova a quantidade de objetos removidos; usar Android Studio Profiler/Perfetto para confirmar.

### 9.4 Nota de interpretação

O pacing por deadline remove a espera pós-tick redundante quando o processamento já ultrapassou o deadline. Não reduz o custo de CPU de um tick. Com passos mais rápidos que o intervalo configurado, continua havendo espera para respeitar o pacing. A meta de 0,50× sustentado permanece sujeita à medição real.
## 10. Análise das novas capturas do Moto G06 — 2026-11-29

O usuário atualizou o aplicativo e reportou duas capturas curtas, mantendo a configuração de referência. Valores informados:

| Métrica | Captura baixa | Captura alta |
|---|---:|---:|
| Fator de tempo real | 0,11× | 0,36× |
| Passo neural total | 8.721,2 µs | 2.752,5 µs |
| Integração dos neurônios | 1.712,4 µs | 1.419,2 µs |
| Entrega/ativação | 19,3 µs | 42,6 µs |
| Geração espontânea | 90,2 µs | 90,4 µs |
| Agregação de estímulos | 9,2 µs | 8,2 µs |
| Decaimento sináptico | 6.854,8 µs | 1.159,2 µs |
| Limpeza de estímulos | 16,9 µs | 17,4 µs |
| Espera do scheduler | 0,0 µs | 0,0 µs |
| Construção do snapshot | 86,1 µs | 9,2 µs |
| Não atribuído/coordenação | 131,1 µs | 51,1 µs |

As capturas são curtas e observacionais; não constituem benchmark controlado nem permitem inferir desempenho sustentado. Comparadas às capturas rápidas anteriores (0,09× baixa e 0,19× alta), mostram avanço observado, especialmente na captura alta. A captura alta é aproximadamente 89,5% superior a 0,19×; a baixa é aproximadamente 22,2% superior a 0,09×. Não misturar essas comparações com o antigo baseline de 0,08×/0,18×, pois as condições e versões não foram controladas.

### 10.1 Leitura do perfil

O decaimento representa aproximadamente 78,6% do passo neural na captura baixa e 42,1% na alta. A integração LIF está em 1,42–1,71 ms; portanto, a próxima investigação deve priorizar o caminho sináptico, não uma nova alteração LIF.

A espera do scheduler em 0,0 µs nas duas capturas é coerente com a alteração por deadline: quando o processamento já ultrapassa o deadline, não se adiciona uma espera pós-tick completa. O valor zero é uma média arredondada/exibida e não significa custo total nulo do Actor, despacho de comandos ou publicação.

### 10.2 Fato estático: custo estrutural do decaimento

Em `SpikingNeuralNetwork`, o decaimento atual percorre todos os elementos de `synapticDecayFactors`. Para cada sinapse, usa o ID textual para consultar `synapticCurrents` e depois atualizar o mesmo mapa. São, portanto, duas estruturas de mapa indexadas por `String` no hot path, além do percurso de todas as sinapses. Os valores `Double` são armazenados por coleções genéricas e podem envolver boxing/unboxing na JVM.

O número de iterações é determinado pela topologia, não pela quantidade de correntes efetivamente ativas: o método visita todas as sinapses em todo tick, inclusive correntes iguais a zero. A fábrica de referência usa 200 neurônios e probabilidade de conexão de 0,08, com auto-conexões excluídas; isso corresponde a cerca de 3.184 sinapses esperadas, mas a contagem real depende da semente e deve ser registrada pelo app/teste, não presumida.

A integração também percorre as listas de entrada por neurônio e faz uma consulta de mapa por ID de sinapse para somar correntes. A entrega de spikes usa IDs textuais em `PendingDelivery`, depois resolve sinapse e corrente novamente por mapas. Isso sugere que o custo sináptico está distribuído entre decaimento, agregação de correntes recebidas e entrega pendente; a instrumentação atual separa decaimento e integração, mas não separa os subcustos internos da fase sináptica.

### 10.3 Por que baixa e alta diferem tanto?

A topologia e a quantidade de sinapses não mudam entre ticks de uma mesma instância da rede. Além disso, `decaySynapticCurrents()` percorre todas as entradas independentemente da atividade. Portanto, a diferença de 6.854,8 µs para 1.159,2 µs (aproximadamente 5,9×) não é explicada, por si só, por haver mais ou menos correntes ativas.

As medições de fase usam tempo decorrido com `System.nanoTime()`; uma pausa de GC, preempção pelo sistema, migração/contenda de CPU, frequência dinâmica do processador ou aquecimento pode ser contabilizada dentro da fase que estava em execução. A duração curta das capturas também pode amplificar efeitos de aquecimento/JIT e variação entre janelas. Essas são hipóteses plausíveis, não causas confirmadas. Não há dados de Perfetto, CPU, frequência, GC ou temperatura que permitam escolher entre elas.

O fato de a fase de integração também variar (1.712,4 µs contra 1.419,2 µs), embora menos, reforça que a comparação baixa/alta não deve ser interpretada como mudança na quantidade de trabalho lógico sem uma medição repetida e controlada.

### 10.4 Próxima hipótese de otimização

A oportunidade estrutural mais forte é substituir os mapas por ID no caminho quente por índices inteiros e armazenamento primitivo:
- atribuir um índice estável a cada sinapse em `addSynapse()`;
- armazenar correntes e fatores em `DoubleArray` (com crescimento controlado para suportar inclusão dinâmica);
- armazenar adjacências de entrada/saída como índices de sinapse, não referências que exigem nova resolução textual;
- representar entregas pendentes por índice inteiro;
- manter o mapa `synapseId -> index` apenas nas fronteiras de API/configuração, fora dos loops por tick.

Isso é uma direção de projeto, não implementação aprovada. Exige preservar a ordem de soma das correntes, a ordem de entrega, o atraso, a inclusão dinâmica de sinapses, reset e a equivalência determinística de spikes/estados. Alterar a ordem de soma em ponto flutuante pode produzir pequenas diferenças numéricas e precisa de teste explícito.

Antes de uma refatoração ampla, a instrumentação deve separar (ou permitir medir isoladamente) o custo de decaimento puro, soma de correntes de entrada e entrega de eventos. Uma alternativa é um microbenchmark JVM controlado do método com topologia fixa, complementado por Perfetto/Android Studio Profiler no dispositivo.

### 10.5 Decisão e estado

- [x] Inspecionar estaticamente o caminho de decaimento e seus acessos a mapas.
- [x] Registrar as duas novas capturas e suas limitações.
- [x] Identificar que a variação baixa/alta não é explicada pela quantidade de sinapses ativas.
- [x] Registrar a direção candidata de índices inteiros/arrays primitivos e os requisitos de equivalência.
- [ ] Medir subfases sinápticas e variabilidade com amostras sustentadas e condições controladas.
- [x] Implementar a primeira etapa de indexação sináptica (detalhes na seção 11).
- [ ] Reexecutar testes, build e benchmark após a implementação.

A investigação original foi analítica; a implementação subsequente está documentada na seção 11. Os testes e a build ainda não foram executados. A meta de 0,50× sustentado permanece não atingida; 0,36× é a melhor captura curta anterior, não resultado de aceite.
## 11. Implementação de armazenamento sináptico indexado — 2026-11-29

A pedido do usuário, foi implementada na branch `perf/neural-step-hot-path` a primeira etapa da refatoração de sinapses identificada na seção 10.4. O objetivo é remover buscas por IDs textuais dos loops de decaimento, integração de correntes sinápticas e entrega de spikes.

### 11.1 Alterações

- Cada sinapse recebe um índice inteiro estável na ordem de inclusão, armazenado em `synapsesByIndex`.
- Correntes e fatores de decaimento passam a ser armazenados em `DoubleArray`.
- Os buffers crescem geometricamente em `addSynapse()`, evitando cópia a cada inclusão e mantendo suporte à topologia dinâmica.
- As listas de adjacência de entrada/saída armazenam índices inteiros em vez de objetos `Synapse`.
- `PendingDelivery` carrega o índice da sinapse; a entrega resolve o objeto por acesso indexado, sem consulta por String.
- A agregação de correntes de entrada percorre os índices na ordem original de inclusão e soma os valores do array.
- O decaimento percorre os índices sequencialmente e multiplica corrente pelo fator pré-calculado.
- `reset()` zera a faixa utilizada do array, preservando topologia e fatores.

O mapa de sinapses por ID permanece na fronteira de configuração para rejeitar IDs duplicados e preservar validações existentes. IDs textuais continuam presentes nas APIs, snapshots e estruturas de estímulos; o escopo desta alteração é o hot path sináptico.

### 11.2 Compatibilidade e teste adicionado

Foi adicionado `indexedSynapseBuffersGrowAndSupportSynapsesAddedDuringSimulation`: inicia a rede, adiciona 40 sinapses depois do primeiro tick (forçando crescimento além da capacidade inicial), provoca um spike e verifica a resposta do alvo com a soma esperada das 40 correntes. Os testes existentes cobrem propagação excitatória/inibitória, atraso, reset e decaimento exponencial.

A ordem das sinapses nas adjacências e a ordem da soma foram preservadas. A sequência de entregas por tick continua sendo a mesma; somente a representação interna do identificador mudou.

### 11.3 Validação pendente e cautelas

- [x] Substituir mapas de corrente/fator por arrays primitivos indexados.
- [x] Indexar adjacências e entregas pendentes.
- [x] Crescimento geométrico para inclusão dinâmica de sinapses.
- [x] Adicionar teste de crescimento e inclusão após o início da simulação.
- [ ] Executar testes core e globais no Fedora.
- [ ] Executar `assembleDebug`.
- [ ] Medir no Moto G06, incluindo decaimento, integração, fator de tempo real e memória/GC.

**Nenhum teste Gradle, build Android ou benchmark foi executado remotamente.** Não há ganho quantitativo confirmado. A meta permanece 0,50× sustentado com 200 neurônios. Após sincronizar, validar primeiro com `./gradlew :core:domain:test :core:neural:test`, depois `./gradlew test` e `./gradlew assembleDebug`; somente então instalar e medir no aparelho.
