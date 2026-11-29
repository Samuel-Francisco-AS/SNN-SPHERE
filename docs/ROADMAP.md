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

**Estado: integração Android inicial e tela da entidade implementadas; build, testes e aceite visual adiados para a etapa final.**

Entregáveis implementados: módulos :app, :feature:entity, :core:ui e :core:domain; Activity Compose; tema preto/azul; serviço Android em primeiro plano proprietário do scheduler e da rede; conexão Binder; projeção do estado por ViewModel/StateFlow; controles de iniciar, pausar, retomar, encerrar e enviar estímulo; painel inicial de métricas.

Pendências: navegação entre telas, feature de inspeção neural, testes UI/acessibilidade e validação em dispositivo.

Gate: estados correspondem a dados reais; inspeção não interfere; validação em dispositivo.

## Fase 5 — Esfera 3D e entidade

**Estado: identidade visual aprovada e primeira implementação procedural com SceneView/Filament adicionada; validação de build e dispositivo pendente.**

Entregáveis nesta iteração: ADR-0011 aceita; SceneView 4.18.0 sobre Google Filament; esfera procedural de nódulos e ligações, olhos azuis com animação de olhar/piscar, boca minimalista e partículas luminosas limitadas. Pulsos modulados pela atividade agregada.

Pendências/gate: validar volume 3D, ciclo de vida e materiais no build final; medir fluidez, memória, CPU/GPU, consumo e temperatura no Moto G06; implementar correspondência individual de SpikeEvents com neurônios/conexões; revisar acessibilidade.

## Fase 6 — Persistência e refinamento

Entregáveis: armazenamento de configurações/experimentos, histórico resumido opcional, importação/exportação versionada se validada e ferramentas de diagnóstico.

Gate: migrações testadas, formatos versionados e motor desacoplado do banco.

## Futuro — expansão baseada em evidências

STDP, novos modelos, topologias dinâmicas, maior escala, sensores, visualização 3D da topologia, execução desktop e experimentos offline são possibilidades, não compromissos.

## Prioridade técnica

1. Correção matemática e determinismo.
2. Isolamento e testabilidade.
3. Responsividade e controle do runtime.
4. Observabilidade.
5. Interface e renderização.
6. Persistência e extensões.

A prioridade evita que a apresentação esconda um motor incorreto ou impossível de testar.
