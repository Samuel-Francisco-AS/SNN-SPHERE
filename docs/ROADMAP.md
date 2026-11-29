# Roadmap

Cada fase termina com artefato verificável e critérios de saída. Não há datas prometidas.

## Fase 0 — Fundação documental
**Estado: concluída.**

Entregáveis: visão, requisitos, arquitetura modular, ADRs, política de desenvolvimento e segurança.

Gate: documentação coerente e suficiente para iniciar protótipo.

## Fase 1 — Repositório e neurônio mínimo

**Estado: fundação LIF/rede básica implementada; validação local pendente no Fedora.**

Entregáveis:
- projeto Gradle Kotlin DSL e Version Catalog;
- módulos Android/Compose e Kotlin/JVM;
- pipeline básico de build/testes;
- tipos mínimos para neurônio, sinapse, spike e tempo;
- implementação isolada de um neurônio LIF;
- testes matemáticos e de borda.

Gate: build reproduzível; core testável sem Android; resultados determinísticos; unidades e convenções documentadas.

## Fase 2 — Rede de referência

**Estado: implementação inicial de topologia 200, atividade estocástica e estímulos concluída; testes/benchmarks pendentes no Fedora.**

Entregáveis: topologia configurável de 200 neurônios, sinapses excitatórias/inibitórias, propagação de eventos, atividade espontânea semeada e entrada de estímulos agendados. Métricas e benchmarks permanecem pendentes.

Gate: testes de integração; atividade espontânea reproduzível; resposta mensurável a estímulos; benchmark de referência.

## Fase 3 — Runtime e observabilidade

**Estado: scheduler contínuo, estados da sessão e fluxos de observação implementados; validação e benchmarks adiados para a etapa final no Fedora.**

Entregáveis implementados: scheduler actor com Coroutines, start/pause/resume/stop, entrada segura de estímulos/correntes, snapshots e métricas em StateFlow, lotes de spikes em SharedFlow limitado e backpressure por descarte dos lotes mais antigos.

Gate: sessão longa sem vazamentos conhecidos, UI responsiva, consumo medido e navegação sem reinício acidental.

## Fase 4 — Aplicativo base e tela neural

**Estado: integração Android inicial e tela da entidade implementadas; testes globais reportados como aprovados e ciclo de vida validado manualmente no Moto G06.**

Entregáveis implementados: módulos :app, :feature:entity, :core:ui e :core:domain; Activity Compose; tema preto/azul; serviço Android em primeiro plano proprietário do scheduler e da rede; conexão Binder; projeção do estado por ViewModel/StateFlow; controles de sessão e painel inicial de métricas.

Pendências: navegação entre telas, feature de inspeção neural, testes UI/acessibilidade e benchmarks em dispositivo.

Gate: estados correspondem a dados reais; inspeção não interfere; validação em dispositivo.

## Fase 5 — Identidade visual e entidade

**Estado: face digital neon minimalista implementada e aprovada visualmente em sua composição no Moto G06.**

A face atual usa Compose Canvas. Piscadas foram percebidas no teste manual; movimentos laterais do olhar e variações sutis do sorriso ainda não foram confirmados como perceptíveis. A proposta anterior SceneView/Filament foi substituída pela representação minimalista.

Gate: refinamento de expressividade, acessibilidade e custo de renderização.

## Fase 6 — Persistência e experimentos

**Estado: futuro.**

Entregáveis: armazenamento de configurações/experimentos, histórico resumido opcional, importação/exportação versionada se validada e ferramentas de diagnóstico.

Gate: migrações testadas, formatos versionados e motor desacoplado do banco.

## Futuro — entidade digital emergente

A direção conceitual está registrada em [docs/ENTITY-VISION.md](ENTITY-VISION.md) e [ADR-0012](adr/0012-emergent-entity-and-shared-neural-identity.md). Não há implementação dessas capacidades ainda.

Possíveis etapas, sujeitas a protótipos e ADRs específicos:

1. Profiling e benchmark de referência antes de escalar; o usuário deseja explorar 1.000 neurônios, mas a observação de aproximadamente 0,18× em 200 neurônios no Moto G06 exige investigação.
2. Plasticidade sináptica, incluindo STDP e mecanismos de homeostase.
3. Aprendizado por recompensa, atribuição de crédito e consequências configuráveis por atividade.
4. Memória individual e persistência entre sessões.
5. Habitat com objetos, affordances, atividades simples e níveis de dificuldade.
6. Estados afetivos computacionais, motivação e tendências comportamentais modificáveis.
7. Dicas, demonstrações e aprendizado de quando solicitar ajuda.
8. Generalização entre atividades com uma rede neural central por Sphere.
9. Painel de eventos/verbalização fundamentado em registros reais.
10. Autonomia longitudinal e continuidade do habitat, incluindo política explícita para períodos em que o processo não estiver ativo.

Experimentos deverão isolar variáveis e comparar instâncias com condições iniciais equivalentes. STDP isoladamente não é suficiente para garantir aprendizagem de tarefas úteis.

## Prioridade técnica

1. Correção matemática e determinismo.
2. Isolamento e testabilidade.
3. Responsividade e controle do runtime.
4. Observabilidade.
5. Desempenho mensurável.
6. Persistência e extensões.
7. Interface e renderização.

A prioridade evita que a apresentação esconda um motor incorreto ou impossível de testar.
