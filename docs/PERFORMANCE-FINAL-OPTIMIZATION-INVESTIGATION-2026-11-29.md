# Investigação final de otimização — integração neural e alocações (2026-11-29)

## Escopo e decisão

Esta investigação cobre os quatro pontos solicitados para a última rodada de otimização antes da transição do projeto para plasticidade e experimentos de escala. A inspeção foi feita sobre a branch `perf/neural-step-hot-path`, sem alterar código de produção.

A rodada final deve permanecer concentrada no hot path do tick: integração LIF e preparação de correntes por neurônio. Não recomendo uma reescrita ampla do motor, paralelização, mudança de precisão numérica ou alteração da dinâmica. A meta de aceite continua sendo pelo menos **0,50× de tempo real sustentado no Moto G06**, com 200 neurônios e comportamento equivalente.

## Evidência mais recente no Moto G06

O usuário reportou que os testes e a build passaram, instalou a APK atualizada e realizou duas capturas curtas:

| Métrica | Baixa | Alta |
|---|---:|---:|
| Fator de tempo real | 0,46× | 0,88× |
| Passo neural total | 1.603,7 µs | 1.089,1 µs |
| Integração dos neurônios | 1.355,7 µs | 932,4 µs |
| Entrega/ativação | 26,4 µs | 22,4 µs |
| Geração espontânea | 164,4 µs | 84,8 µs |
| Agregação de estímulos | 11,7 µs | 11,3 µs |
| Decaimento sináptico | 19,0 µs | 11,3 µs |
| Limpeza de estímulos | 8,2 µs | 14,3 µs |
| Espera do scheduler | 511,7 µs | 0,0 µs |
| Construção do snapshot | 20,8 µs | 8,4 µs |
| Não atribuído/coordenação | 46,2 µs | 40,5 µs |

A integração representa aproximadamente **84,5%** do passo neural na captura baixa e **85,6%** na alta. O decaimento sináptico caiu para uma parcela residual. As capturas são curtas e não controladas; não demonstram ainda a meta sustentada. A espera de scheduler diferente entre as duas amostras reforça a necessidade de observar várias janelas, sem atribuir a diferença a uma mudança estrutural do motor.

## 1. Integração LIF: exponencial repetida

### Fato estático

`LifNeuron.advanceAndReportSpike()` calcula, em todo passo ativo:

```kotlin
val decay = exp(-activeDurationMs / parameters.membraneTimeConstantMs)
```

No caminho comum, sem atravessar o fim do período refratário, `activeDurationMs == deltaTimeMs`. Na rede, `deltaTimeMs` é imutável; `NeuronParameters` também é imutável. Portanto, para cada neurônio, o fator `exp(-deltaTimeMs / tau)` é constante durante a vida daquela instância da rede. Ainda há uma chamada a `exp()` por neurônio por tick ativo, apesar de os operandos serem invariáveis.

### Oportunidade recomendada

Pré-calcular o fator de passo completo por neurônio quando ele é adicionado à rede (ou armazená-lo em um cache privado associado à combinação de `deltaTimeMs` e `membraneTimeConstantMs`). O caminho interno usado pela rede recebe/usa esse fator. O caminho público `LifNeuron.step(deltaTimeMs, ...)` deve continuar aceitando passos arbitrários e preservando seu contrato.

Há uma exceção importante: quando um passo atravessa o fim de um período refratário, a integração ocorre somente durante a duração restante do tick. Nesse caso, o fator correto é `exp(-activeDurationMs / tau)`, não o fator de tick completo. A implementação deve manter o cálculo exato para esse caminho parcial, usando o fator pré-calculado apenas quando a duração ativa é exatamente o passo completo.

Com os parâmetros padrão (passo de 1 ms e período refratário de 2 ms), a maioria dos passos ativos usa o fator completo. A exceção continua necessária para parâmetros arbitrários e para não restringir futuras configurações.

### Riscos e testes

- Não aproximar `exp()` por polinômios ou tabelas discretizadas nesta rodada.
- Não mudar a ordem das operações da equação de membrana.
- Adicionar teste que compare estado e spikes entre o caminho antigo/referência e o caminho com fator pré-calculado em vários valores de `tau` e `deltaTimeMs`.
- Cobrir explicitamente refratariedade que termina no meio de um tick, refratariedade que termina exatamente na fronteira, disparo e reset.
- Verificar equivalência com tolerância numérica estrita e igualdade exata dos eventos de spike.

**Prioridade: alta.** É uma operação matemática cara executada uma vez por neurônio por tick, com parâmetros invariáveis.

## 2. Percurso dos neurônios e acesso às correntes

### Fato estático

A rede mantém os neurônios em `LinkedHashMap<String, NeuronNode>`. A cada tick, percorre `neurons.values`. Para cada neurônio, o loop consulta até três mapas por ID:

- correntes imediatas recebidas em `externalCurrentsNanoAmps`;
- mapa produzido por `SpontaneousActivityGenerator.generate()`;
- mapa criado por `aggregateStimulusCurrents()`.

A topologia e a ordem dos neurônios permanecem estáveis durante a execução, mas o caminho quente continua usando chaves String e lookups repetidos. A geração espontânea percorre os IDs e cria um mapa de resultados por tick; a agregação de estímulos também materializa um mapa temporário.

### Oportunidade recomendada

Introduzir índices inteiros estáveis para neurônios, atribuídos em `addNeuron()`, mantendo o mapa ID→índice somente nas fronteiras de API. Manter uma lista/array ordenado de nós para o loop principal e buffers reutilizáveis `DoubleArray` para correntes transitórias:

1. limpar a faixa ativa dos buffers no início do tick;
2. traduzir as correntes externas recebidas por ID para índices uma única vez;
3. acumular atividade espontânea diretamente no buffer, preservando a ordem atual de iteração e a mesma quantidade/ordem de chamadas ao gerador aleatório;
4. acumular estímulos agendados no buffer por índice;
5. integrar cada neurônio lendo correntes por índice, preservando rigorosamente a ordem atual da soma: baseline, externa, espontânea, agendada e sináptica.

O gerador espontâneo pode ganhar um método interno que preencha o buffer fornecido pela rede, enquanto a API pública que retorna `Map<String, Double>` permanece disponível para compatibilidade. Alvos de estímulos podem ser resolvidos para índices quando o estímulo é agendado, sem remover a validação de IDs desconhecidos.

### Riscos e testes

- A sequência do RNG precisa permanecer idêntica para a mesma seed, topologia e ordem de neurônios. Não iterar por HashMap nem alterar a ordem de chamadas a `nextDouble()`.
- A soma em ponto flutuante deve manter a ordem atual.
- Cobrir correntes externas, espontâneas, estímulos simultâneos, duração de estímulos, alvos repetidos e estímulos agendados antes/depois do tick corrente.
- Manter suporte a neurônios adicionados antes/durante a configuração, com expansão de buffers fora do tick.
- Não remover os mapas de IDs das APIs públicas nem alterar a semântica dos estímulos.

**Prioridade: alta.** Além dos lookups por neurônio, esta alteração tem potencial para remover mapas temporários que hoje são construídos a cada tick.

## 3. Alocações e pressão de GC

### Fatos estáticos

O hot path já evita `NeuronStepResult` e `NeuronSnapshot` por neurônio/tick e já evita snapshots completos intermediários. Porém, ainda há alocações recorrentes visíveis no código:

- `SpontaneousActivityGenerator.generate()` constrói um mapa por tick (quando a atividade está habilitada);
- `aggregateStimulusCurrents()` usa `buildMap` e retorna um mapa por tick;
- `advanceStep()` cria uma lista mutável de spikes em todo tick, mesmo quando nenhum neurônio dispara;
- eventos de spike e `PendingDelivery` são objetos criados quando há disparos/conexões de saída;
- estruturas de fila/lista de entregas pendentes podem crescer conforme a atividade.

A instrumentação de fases não mede bytes alocados, frequência de GC nem pausas. Portanto, não é possível afirmar que GC explica a variação das capturas; é uma hipótese que precisa ser medida.

### Oportunidade recomendada

A primeira redução deve vir naturalmente dos buffers primitivos reutilizáveis propostos no ponto 2. Complementar com criação preguiçosa da lista de spikes: usar `emptyList()` quando não houver disparos e materializar uma lista mutável somente no primeiro spike do tick. Não reutilizar uma lista que possa escapar para o scheduler/consumidores, pois isso causaria mutação de lotes já publicados.

Não recomendo nesta rodada implementar um pool genérico de objetos, estruturas lock-free ou reutilização de `SpikeEvent`/entregas que escapem do tick. O risco de compartilhamento indevido, retenção e bugs de ciclo de vida supera o benefício ainda não medido.

### Como confirmar

Depois da implementação, comparar a build instrumentada com Android Studio Profiler ou Perfetto, registrando alocações por classe, bytes por segundo, frequência/duração de GC e pausas. Fazer também uma execução sem profiling para medir o custo real do motor. A instrumentação baseada em `System.nanoTime()` altera o perfil e não deve ser usada como única medida de aceite.

**Prioridade: média-alta.** Remover mapas transitórios por tick é uma melhoria estrutural clara; pools adicionais devem depender de evidência de GC.

## 4. Preservação numérica e determinismo

### Invariantes a preservar

- Equação LIF exata e parâmetros/limiares/refratariedade atuais.
- Ordem de soma de correntes por neurônio.
- Ordem de iteração dos neurônios e sinapses.
- Ordem de chamadas ao gerador aleatório e, portanto, a sequência de atividade espontânea para uma seed fixa.
- Tick, tempo simulado, atrasos e momento de entrega de spikes.
- Mesmo conjunto e ordem de eventos de spike para os cenários de equivalência.
- Contratos públicos de `step()`, estímulos, snapshots e gerador espontâneo.

O pré-cálculo do fator exponencial completo é especialmente atraente porque reutiliza o mesmo resultado matemático sem aproximar a função. Já a troca de mapas por arrays é numericamente segura somente se a ordem de acumulação for preservada. Não usar `FloatArray`, SIMD aproximado ou paralelização com redução em ordem variável nesta rodada.

### Preparação para plasticidade

Os índices estáveis de sinapses introduzidos na etapa anterior são uma boa base para plasticidade. No futuro, pesos sinápticos poderão ser estado mutável indexado, separado dos metadados estruturais (origem, destino, tipo e atraso). Isso permitiria STDP/homeostase atualizar pesos sem reconstruir topologia ou depender de IDs String no tick.

Não recomendo antecipar a implementação da plasticidade nesta rodada de desempenho. Apenas manter a separação conceitual entre topologia imutável e estado plástico mutável; os limites, regras e testes de aprendizado devem ser projetados como uma etapa própria.

## Plano recomendado para a última implementação

Agrupar em uma única rodada coerente, sem abrir uma sequência de micro-otimizações:

1. fator exponencial LIF pré-calculado por neurônio, com caminho exato para tick parcialmente refratário;
2. índice inteiro estável por neurônio e buffers reutilizáveis para correntes externas, espontâneas e agendadas;
3. geração espontânea e agregação de estímulos sem mapas temporários no hot path, mantendo APIs públicas e RNG determinístico;
4. lista de spikes criada sob demanda, sem reutilização insegura de objetos que escapem do tick;
5. testes de equivalência numérica, determinismo, estímulos e refratariedade; documentação atualizada.

A implementação deve ser feita em uma única branch/PR e validada pelo usuário no Fedora. Após testes core, suíte global e APK, fazer benchmark sustentado no Moto G06 com 200 neurônios. Não alterar novamente o motor para perseguir microganhos depois dessa rodada sem uma decisão explícita nova.

## Escala futura: 500 neurônios

A rede de 500 neurônios deve ser tratada como experimento posterior à plasticidade e à validação de 200 neurônios. Com probabilidade de conexão 0,08 e conexões dirigidas sem auto-conexões, a expectativa aproximada seria:

- 200 neurônios: 3.184 conexões;
- 500 neurônios: 19.960 conexões.

Isso é aproximadamente 2,5× mais neurônios e 6,27× mais conexões esperadas. O custo não cresce apenas pelo loop LIF: integração de correntes, armazenamento, entregas e futuras regras de plasticidade também crescem com a conectividade. A contagem real depende da seed/topologia e deve ser medida.

Antes de declarar 500 como configuração suportada, medir RTF, tempo de integração, número de sinapses, memória, alocações/GC e temperatura. Atingir 0,50× com 200 neurônios não garante 0,50× com 500.

## Estado desta investigação

- [x] Inspecionar integração LIF e identificar exponencial repetida.
- [x] Inspecionar loop de neurônios e lookups de correntes por ID.
- [x] Identificar mapas e listas transitórias no hot path.
- [x] Definir invariantes numéricos e determinísticos.
- [x] Registrar as capturas mais recentes do usuário.
- [x] Implementar a última rodada de otimização na branch `perf/neural-step-hot-path`.
- [ ] Executar testes core, suíte global e build APK no Fedora.
- [ ] Medir alocações/GC com Profiler ou Perfetto.
- [ ] Executar benchmark sustentado no Moto G06 e avaliar a meta de 0,50×.

A investigação original foi estática; a implementação subsequente está registrada na seção 5. Não foram executados testes Gradle, build Android ou benchmark remoto.


## 5. Implementação da última rodada — 2026-11-29

Implementação enviada à branch `perf/neural-step-hot-path`:

### 5.1 Fator LIF de passo fixo

- `SpikingNeuralNetwork.addNeuron()` pré-calcula `exp(-deltaTimeMs / membraneTimeConstantMs)` por neurônio.
- O hot path da rede chama `advanceAndReportSpikeWithPrecomputedDecay()` e reutiliza o fator quando a duração ativa corresponde ao tick completo.
- Quando a refratariedade termina dentro do tick, a duração parcial continua usando `exp(-activeDurationMs / tau)` exato.
- O caminho geral de `LifNeuron.step()`/integração interna sem cache continua aceitando durações arbitrárias.

### 5.2 Índices de neurônios e buffers

- Índices estáveis são atribuídos na ordem de `addNeuron()`; o mapa ID→índice fica nas fronteiras de API.
- O loop principal percorre uma lista ordenada de nós e lê correntes externas, espontâneas e agendadas em três `DoubleArray` reutilizáveis.
- Buffers crescem geometricamente quando novos neurônios são adicionados, inclusive após o início da simulação.
- Estímulos agendados convertem IDs de destino em índices uma única vez ao serem agendados. A agregação preserva a ordem de estímulos e a ordem de destinos, além da validação de correntes não finitas.

### 5.3 RNG e alocações

- `SpontaneousActivityGenerator.generateInto()` preenche diretamente o buffer indexado sem criar mapa por tick.
- A API pública `generate()` permanece disponível e mantém a sequência de chamadas ao RNG; teste compara os dois caminhos com seeds idênticas.
- A lista de spikes é criada somente no primeiro disparo do tick; quando não há spikes, retorna-se a lista vazia compartilhada.
- Eventos e entregas que escapam do tick continuam com propriedade/vida útil própria; não foi introduzido pool de objetos.

### 5.4 Testes adicionados

- Equivalência do fator LIF pré-calculado em passos completos e transições refratárias, incluindo duração parcial.
- Crescimento dos buffers de neurônios e inclusão dinâmica após o primeiro tick, com corrente externa e estímulo simultâneo.
- Equivalência da geração espontânea indexada com a API pública para 200 IDs e sequência seeded ao longo de 12 passos.

### 5.5 Validação pendente

- [ ] `./gradlew :core:domain:test :core:neural:test`
- [ ] `./gradlew test`
- [ ] `./gradlew assembleDebug`
- [ ] Profiling de alocações/GC com Android Studio Profiler ou Perfetto.
- [ ] Benchmark sustentado no Moto G06 com 200 neurônios.

A implementação foi feita remotamente via GitHub. Nenhum comando Gradle, compilação, teste ou benchmark foi executado nesta etapa. Não há ganho de desempenho confirmado. A meta de 0,50× sustentado permanece pendente até validação física.


## 6. Validação Fedora e capturas posteriores à implementação — 2026-11-29

### Validação automatizada

O usuário sincronizou a branch por fast-forward até `7deabbe` e confirmou sucesso em todas as etapas:
- `./gradlew :core:domain:test :core:neural:test` — `BUILD SUCCESSFUL`.
- `./gradlew test` — `BUILD SUCCESSFUL`.
- `./gradlew assembleDebug` — `BUILD SUCCESSFUL`.

### Três capturas curtas no Moto G06

| Captura | RTF | Tick | Passo neural | Integração | Entrega | Espontânea | Agregação | Decaimento | Limpeza | Scheduler | Snapshot | Coordenação |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| 1 | 0,38× | 31.003 | 794,0 | 720,9 | 16,5 | 21,7 | 2,2 | 9,2 | 3,9 | 1.833,3 | 16,5 | 20,8 |
| 2 | 0,54× | 43.776 | 1.689,3 | 1.612,6 | 12,2 | 22,1 | 3,6 | 10,5 | 5,2 | 0,0 | 80,2 | 80,6 |
| 3 | 0,97× | 30.572 | 749,5 | 688,9 | 9,5 | 22,2 | 1,8 | 8,2 | 3,7 | 185,5 | 65,5 | 26,2 |

Todos os tempos estão em microssegundos. A integração corresponde a aproximadamente 90,8%, 95,5% e 91,9% do passo neural. O passo neural da captura 2 foi aproximadamente 2,2 vezes o das capturas 1 e 3. A espera do scheduler oscilou fortemente (1.833,3; 0,0; 185,5 µs), enquanto snapshot e coordenação também variaram.

### Interpretação e limites

Os dados confirmam que a integração LIF continua sendo a maior parcela do trabalho computacional interno. Entretanto, o RTF não acompanha apenas o tempo do passo neural: espera do scheduler, snapshot e coordenação também fazem parte do ciclo observado. A dispersão entre as três capturas é compatível com variação de escalonamento/frequência/condições do dispositivo, mas essas causas não foram isoladas e não devem ser tratadas como diagnóstico confirmado.

A sensação de regressão relatada pelo usuário é legítima e deve permanecer registrada. Ainda assim, a amostra é pequena e não controlada; não permite concluir que a implementação regrediu em relação à anterior. A mediana das três capturas é 0,54×, mas isso não equivale a uma medição sustentada.

**Estado:** testes core, suíte global e APK passaram no Fedora. Benchmark sustentado de 5–10 minutos em condições controladas e profiling de CPU/GC/temperatura ainda não foram realizados. A meta de 0,50× sustentado permanece sem confirmação. Conforme decisão do usuário, esta continua sendo a última rodada de otimização planejada; não fazer novas mudanças no hot path sem nova decisão explícita baseada em evidência.


## 7. Encerramento documental — 2026-11-29

O usuário decidiu encerrar a rodada atual de otimização e testes de desempenho para priorizar evolução funcional. Não será exigido benchmark sustentado adicional antes do merge. A implementação passou pelos testes core, suíte global e build debug no Fedora; as três capturas curtas do Moto G06 permanecem registradas na seção 6.

A meta de 0,50× sustentado não foi comprovada nesta rodada e fica explicitamente marcada como **não verificada**, sem ser tratada como gate para as próximas funcionalidades. Plasticidade sináptica será a próxima frente de implementação; a expansão da rede será planejada como etapa subsequente, com atenção ao crescimento da conectividade. Desempenho, estabilidade, consumo, memória e comportamento térmico voltarão a ser avaliados em rodadas futuras específicas, com protocolo de benchmark e profiling apropriados.
