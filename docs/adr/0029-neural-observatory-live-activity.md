# ADR-0029 — Atividade neural em tempo real no Neural Observatory

**Status:** Aprovado para implementação  
**Data:** 2026-12-03  
**Branch:** `feat/neural-observatory-2d`  
**Etapa:** 2 — Atividade neural e spikes em tempo real

## Contexto

A Etapa 1 foi validada pelo mantenedor no Moto G06 após correções sucessivas de pan/zoom, seleção, culling geométrico, adjacência e níveis de detalhe. O feedback final confirma melhora significativa de desempenho e autoriza o encerramento da etapa anatômica.

O scheduler já publica `SimulationFrame` por `StateFlow`. Cada frame contém um `NetworkSnapshot`, métricas e `spikesInWindow`, isto é, os eventos ocorridos durante toda a janela de observação. O snapshot contém potencial de membrana e estado refratário por neurônio. O fluxo de frames tem semântica conflada de valor mais recente; portanto, é adequado para uma visualização que deve refletir o estado atual, não para reproduzir todos os frames intermediários.

## Decisão

1. A atividade exibida será derivada exclusivamente de `SimulationFrame.snapshot`, `SimulationFrame.spikesInWindow` e `SimulationMetrics` reais.
2. A fronteira de domínio publicará um contrato read-only de atividade neural, sem expor `SpikingNeuralNetwork`, scheduler, actor ou objetos internos mutáveis.
3. O contrato representará tick e tempo simulados, potencial de membrana, estado refratário, spikes da janela e métricas agregadas. Identidades de neurônios devem corresponder aos IDs da anatomia estrutural.
4. A UI consumirá o valor mais recente e manterá somente estado transitório limitado para animação. Não criará uma fila ilimitada de eventos nem tentará reproduzir frames conflados.
5. Spikes serão indicados como eventos discretos ancorados ao neurônio e ao tempo/tick observados. Qualquer interpolação gráfica será explicitamente uma convenção visual, não uma afirmação de propagação contínua no motor.
6. A intensidade/cor de atividade será mapeada a valores reais (potencial, refratariedade e ocorrência de spike), com legenda e escala explícitas. Não inferir atividade de neurônios ausentes.
7. A observabilidade continuará somente leitura e não poderá bloquear, atrasar ou comandar o scheduler.
8. A frequência de atualização da UI será limitada à cadência útil da tela, independente da frequência de passos neurais. Caches e buffers terão limites explícitos; o desenho seguirá culling/LOD e evitará alocações por frame.
9. Quando a sessão estiver pausada ou encerrada, a última atividade será mantida ou identificada como congelada; estado indisponível será apresentado como indisponível, nunca como atividade zero.

## Semântica visual

- Neurônio em spike na janela: pulso/halo transitório associado ao ID real.
- Potencial de membrana: codificação contínua e legendada, usando o valor em mV do snapshot.
- Refratariedade: estado distinto, sem confundi-lo com inibição sináptica.
- Métricas: tick, tempo simulado, spikes na janela e taxa de disparo; distinguir contagem de eventos de contagem de neurônios únicos.
- Sinapses: a Etapa 2 não altera pesos, conectividade ou polaridade. Não representar spikes como partículas viajando por sinapses sem evidência de entrega/atraso correspondente no runtime.

## Alternativas rejeitadas

- Coletar diretamente o `SharedFlow` de lotes de spikes para a UI: pode descartar lotes sob pressão e desacoplar eventos do snapshot/métricas; os frames já fornecem eventos alinhados à janela e valor mais recente.
- Animar uma partícula por cada spike indefinidamente: custo e backlog crescem com atividade e não representam necessariamente a semântica causal da entrega sináptica.
- Publicar um estado por tick: aumenta pressão no serviço/UI e ignora a cadência de observação já configurada.
- Alterar parâmetros da rede ou o scheduler para tornar a atividade visualmente mais intensa: fora do escopo e quebra a não interferência.

## Critérios de aceitação

- Testes de contrato: cópia defensiva, IDs válidos, valores finitos, limites e semântica de contagens.
- Testes de projeção: spikes e potenciais são associados aos neurônios corretos; frames sem spikes não apagam indevidamente o potencial; pausa não simula atividade.
- Testes de isolamento: coletor lento/ausente não bloqueia nem altera o avanço da simulação.
- Testes de UI/renderização: estado mais recente, buffers limitados, nenhuma alocação ou varredura de toda a topologia por frame.
- Moto G06: fluidez da câmera preservada com atividade ligada em zoom 25%, 120%, 250% e 350%; sem crescimento contínuo de memória ou atraso proporcional à duração da sessão.

## Consequências

A anatomia da Etapa 1 permanece a fonte de identidade e topologia. A Etapa 2 adiciona uma camada dinâmica temporária sobre os mesmos neurônios. Plasticidade e mudanças de peso permanecem reservadas à Etapa 3.


## Aceitação do baseline funcional — 2026-12-05

Após a revisão visual (marcadores menores e discretos, seleção por maior atividade restaurada e vínculo explícito à conexão estrutural), o mantenedor instalou a versão atualizada no Moto G06 e considerou o resultado satisfatório como ponto inicial. A Etapa 2 fica encerrada e aceita como baseline funcional inicial.

Esta aceitação não equivale a uma certificação exaustiva de todos os cenários: playback reverso, janelas vazias, todos os níveis de zoom, execução em segundo plano e medições prolongadas de desempenho permanecem como verificações futuras. Esses itens não bloqueiam o encerramento acordado. A próxima etapa planejada é plasticidade e mudanças causadas pelo aprendizado.
