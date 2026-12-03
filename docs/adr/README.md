# Architecture Decision Records

ADRs registram decisões duradouras. Uma decisão aceita pode ser substituída, mas seu histórico permanece acessível.

| ADR | Decisão | Estado |
| --- | --- | --- |
| [0001](0001-modular-kotlin-architecture.md) | Motor neural Kotlin/JVM isolado e arquitetura modular | Aceito |
| [0002](0002-initial-neural-model.md) | LIF, rede de referência de 200 neurônios e fontes combinadas | Aceito |
| [0003](0003-android-ui-and-visual-identity.md) | Android Compose, identidade preta/azul e referência My-CT | Aceito |
| [0004](0004-three-dimensional-rendering-evaluation.md) | Gate técnico para seleção do renderizador 3D | Substituído por ADR-0011 |
| [0011](0011-sceneview-filament-neural-identity.md) | SceneView 4.18.0 + Google Filament e identidade neural procedural | Aceito historicamente; renderer atual simplificado em Compose Canvas |
| [0005](0005-current-based-synaptic-dynamics.md) | Dinâmica sináptica current-based | Aceito |
| [0006](0006-network-step-and-event-ordering.md) | Passo da rede e ordenação causal de eventos | Aceito |
| [0007](0007-stochastic-background-and-external-stimuli.md) | Atividade espontânea semeada e estímulos externos | Aceito |
| [0008](0008-reference-network-topology.md) | Topologia inicial configurável de 200 neurônios | Aceito |
| [0009](0009-continuous-scheduler-and-observability.md) | Scheduler contínuo e observabilidade do runtime | Aceito |
| [0010](0010-android-application-integration.md) | Fronteiras de domínio e integração Android/Compose | Aceito |
| [0012](0012-emergent-entity-and-shared-neural-identity.md) | Identidade neural central por Sphere e personalidade emergente por experiência | Aceito como direção; mecanismos sujeitos a experimentação |
| [0013](0013-mutable-synaptic-state-and-learning-roadmap.md) | Estado sináptico mutável encapsulado no motor e trilha incremental de aprendizagem | Aceito |
| [0014](0014-versioned-learned-state-snapshot.md) | Snapshot versionado e validado dos pesos aprendidos | Aceito |
| [0015](0015-android-atomic-learned-state-storage.md) | Persistência atômica dos pesos aprendidos no Android | Aceito |
| [0016](0016-sphere-geometric-habitat.md) | Habitat visual geométrico 2D e separação entre corpo, face e sistema motor futuro | Aceito |
| [0017](0017-two-dimensional-sphere-motor.md) | Dinâmica motora 2D determinística e contrato de atuação independente da SNN | Aceito |
| [0018](0018-neural-motor-decoding.md) | Readout motor explícito por IDs das populações LEFT/RIGHT/UP/DOWN | Aceito; round-robin substituído |
| [0019](0019-spatial-perception-feedback.md) | Feedback de posição, velocidade e limites do habitat para populações sensoriais | Aceito |
| [0020](0020-spatial-sensorimotor-observability.md) | Instrumentação agregada da cadeia sensório-motora espacial | Aceito |
| [0021](0021-automated-spontaneous-recurrent-experiment.md) | Bateria determinística para separar drive espontâneo e recorrência | Aceito |
| [0022](0022-recurrent-threshold-and-persistence-experiment.md) | Varredura do limiar recorrente e persistência após perturbação | Aceito |
| [0023](0023-final-recurrent-dynamics-investigation.md) | Bateria final para comparar estabilização da dinâmica recorrente | Aceito |
| [0024](0024-selectable-recurrent-dynamics-profiles.md) | Perfis explícitos e reversíveis para dinâmica recorrente | Proposto — validação pendente |
| [0025](0025-paired-sensorimotor-causality-experiment.md) | Experimento pareado de causalidade sensório-motora | Aceito como evidência experimental |
| [0026](0026-explicit-sensorimotor-population-layout.md) | Layout explícito de populações sensório-motoras e decoder tipado | Aceito |
| [0027](0027-associative-sensorimotor-topology.md) | Projeções sensoriais → núcleo associativo → saídas motoras com fan-out equilibrado | Aceito para validação experimental |
| [0028](0028-continuous-sensory-pulse-density-encoding.md) | Codificação sensorial contínua por densidade temporal de pulsos | Aceito para validação experimental |
| [0029](0029-sensorimotor-multivariate-validation.md) | Validação multivariada da cadeia sensório-associativa-motora | Executado; resultados analisados |
| [0030](0030-sensorimotor-transmission-audit.md) | Auditoria causal compacta e distribuição sensorial por canal | Executado, validado e analisado |
| [0031](0031-serialized-reward-application.md) | Aplicação serializada de recompensa pelo scheduler | Implementado e validado no Fedora |
## Modelo

~~~markdown
# ADR-NNNN — Título
- Estado: Proposto | Aceito | Rejeitado | Substituído
- Data: YYYY-MM-DD
## Contexto
## Decisão
## Alternativas consideradas
## Consequências
~~~
| [0032](0032-multiplicative-homeostatic-scaling.md) | Escala homeostática multiplicativa e não saturante | Implementado e validado no Fedora |
| [0033](0033-paired-sensorimotor-stdp-probe.md) | Sonda pareada de STDP na Sphere 500 | Executado; validação completa no Fedora |
| [0034](0034-target-reaching-behavioral-benchmark.md) | Benchmark comportamental Target Reaching e recompensa derivada do desfecho | Executado e analisado; resultado comportamental negativo |
| [0035](0035-isolated-motor-actuation-calibration.md) | Calibração isolada da cadeia decoder–atuador | Executado e analisado; decoder–atuador não é gargalo geral demonstrado |
| [0036](0036-isolated-directional-transmission-audit.md) | Auditoria isolada de transmissão direcional | Executado; saída motora sem seletividade direcional confiável |

| [0037](0037-direction-preserving-associative-pathways.md) | Vias associativas com preservação direcional | Executado; transmissão direcional isolada validada; avaliação comportamental pendente |

| [0038](0038-stdp-reward-mechanism-audit.md) | Auditoria mecanística de STDP e modulação por recompensa | Executada e analisada; sem alteração de produção |
| [0039](0039-stdp-projection-causality-audit.md) | Auditoria causal de assimetria e pareamento STDP na projeção associativa→motora | Executada; limitação de repetição determinística documentada |
| [0040](0040-seeded-stdp-temporal-order-audit.md) | Auditoria STDP com sequências temporais semeadas e horizonte de 5.000 passos | Executada; pareamento altera fortemente os pesos; isolamento da ordem temporal inconclusivo |
| [0041](0041-effective-stdp-event-pair-audit.md) | Auditoria dos pares STDP efetivamente observados e da convenção temporal | Executada e analisada; quantização temporal por passo documentada |

| [0042](0042-sphere500-recurrent-stdp-projection-audit.md) | Auditoria recorrente focal de STDP na projeção associativo→motora da Sphere-500 V2 | Executada e analisada; amostragem limitada, continuação causal proposta |
| [0043](0043-competitive-sensorimotor-actor-policy.md) | Estado sensório-motor enriquecido e seleção competitiva de ação na V2 | Aceito; implementação experimental e validação pendente |

| [0044](0044-isolated-sensorimotor-td-critic.md) | Critic sensório-motor linear e isolado com TD(0) | Implementado; validação local pendente |
| [0045](0045-controlled-td-critic-value-experiment.md) | Avaliação controlada de aprendizagem de valor TD(0) em trajetórias prescritas | Implementado; execução pendente |

| [0045](0045-controlled-td-critic-value-experiment.md) | Avaliação controlada de aprendizagem de valor TD(0) em trajetórias prescritas | Executada e aprovada; generalização não demonstrada |
| [0046](0046-observational-td-critic-actor-integration.md) | Observação TD(0) em episódios do Actor congelado sem influência sobre a política | Implementado; execução pendente |
| [0047](0047-actor-critic-stdp-android-runtime.md) | Integração online Actor–Critic–STDP no Runtime Android | Implementação inicial registrada; validação Fedora/Android pendente |
| [0048](0048-immersive-habitat-beacon-experiments.md) | Habitat imersivo e experimentos interativos com Beacons | Layout implementado; mecanismo Beacon planejado |
| [0049](0049-synaptic-current-application-observability.md) | Instrumentação observacional da corrente sináptica realmente aplicada | Aceito para implementação incremental |
