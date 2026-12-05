# Atualização de fase — Neural Observatory 2D (2026-12-03)

**Branch dedicada:** `feat/neural-observatory-2d`  
**Status atual:** Etapa 1 concluída e aprovada pelo mantenedor após validação prática no Moto G06. Etapa 2 com primeira implementação publicada; validação local e no dispositivo pendente.

- [Plano da fase Neural Observatory 2D](NEURAL-OBSERVATORY-2D-PLAN.md): trilha fixa de quatro etapas, sem subetapas.
- [ADR-0028 — Neural Observatory 2D](adr/0028-neural-observatory-2d.md): arquitetura da cena, isolamento e desempenho.
- [ADR-0029 — Atividade neural em tempo real](adr/0029-neural-observatory-live-activity.md): contrato e semântica da camada dinâmica.
- [Aceitação da Etapa 1 e início da Etapa 2](implementation/2026-12-03-neural-observatory-stage-1-acceptance-stage-2-start.md).
- [Primeira implementação da atividade neural em tempo real](implementation/2026-12-03-neural-observatory-stage-2-live-activity.md).

## Etapa 1 — concluída e aceita

- Anatomia 2D baseada na topologia real: IDs, populações, polaridades e sinapses direcionadas.
- Seleção, inspeção, pan/zoom e níveis de detalhe com agregação, adjacência e culling.
- Correções de zoom ancorado e continuidade das conexões selecionadas.
- Teste focal `NeuralStructureSnapshotTest`, compilação dos módulos afetados e `assembleDebug` foram executados com sucesso pelo mantenedor durante a validação da etapa.
- O mantenedor confirmou melhora significativa de desempenho após os refinamentos de culling no Moto G06. Aceitação prática registrada; não equivale a benchmark instrumentado.

## Etapa 2 — primeira implementação publicada; validação pendente

- `NeuralActivitySnapshot` e `NeuralNeuronActivity` publicados como contrato read-only de atividade observada.
- `SimulationController.neuralActivity` expõe a projeção por `StateFlow`.
- O serviço projeta `SimulationFrame.snapshot` e `spikesInWindow` existentes, sem segunda leitura da rede.
- A tela apresenta spikes por neurônio, potencial relativo, refratariedade, tick, tempo simulado, taxa e contagens com semântica distinta.
- A coleta de atividade pela tela só ocorre enquanto o observatório está visível; não há histórico ilimitado nem partículas persistentes.
- `NeuralActivitySnapshotTest` adicionado.
- Testes, compilação APK e validação no Moto G06 ainda precisam ser executados pelo mantenedor.

## Etapas futuras

- Etapa 3: plasticidade e mudanças reais de pesos/sinais de aprendizagem.
- Etapa 4: Actor, Critic e integração cognitivo-sensorimotora.

---

---

# Estado da implementação

**Atualizado:** 2026-12-01  
**Branch:** feat/neural-plasticity-learning  
**Auditoria científica:** em andamento; plano limitado a três rodadas em [estratégia de aprendizagem e auditoria](experiments/2026-12-01-sphere-learning-strategy-and-audit.md).

> **Nota de precedência:** a seção histórica abaixo registra decisões e validações de etapas anteriores. Afirmações antigas de que a topologia associativa não existe ou que a plasticidade está desligada no runtime foram superadas pelo código atual e pelos registros de 2026-12-01. Não devem ser usadas como descrição do runtime vigente.

## Estado atual verificado por inspeção de código — 2026-12-01

| Área | Estado no código | Evidência ainda necessária |
| --- | --- | --- |
| Rede do runtime | Sphere-500, layout direcional explícito | caracterização dinâmica e causal multiseed |
| Populações | 96 sensoriais, quatro motores de 28 e quatro associativas direcionais | recrutamento e transmissão por população |
| Beacon | bearing normalizado e contexto de valência separados | causalidade comportamental e reversão |
| Proximidade | distância disponível como feature do Critic; sem canal radial progressivo no encoder SNN | testar canal sensorial radial como hipótese isolada |
| Actor/decoder | decoder competitivo das quatro populações motoras | seletividade, latência, neutralidade e trajetória |
| Critic | TD(0) linear com 13 features | efeito preditivo em episódios reais e generalização |
| Plasticidade | STDP e modulação por erro TD conectadas ao scheduler no runtime | demonstrar mudanças úteis e dependentes da contingência |
| Persistência | pesos sinápticos e pesos do Critic são exportados/restaurados; Critic usa arquivo atômico versionado e checksum | teste ponta a ponta de retenção comportamental após reinício |
| Memória episódica/espacial | não demonstrada como mecanismo persistente implementado | projetar somente após evidência da aprendizagem Beacon |

### Distinções obrigatórias

- **Implementado:** existe no código.
- **Testado:** teste automatizado executado e resultado conhecido.
- **Observado:** comportamento visto no dispositivo, sem inferência causal.
- **Demonstrado:** efeito reproduzível em ensaio controlado, com controles e métricas adequadas.

### Plano científico vigente

A estratégia tem duas trilhas: (A) dinâmica sensorimotora, percepção e aprendizagem de comportamento; (B) plasticidade, consolidação, memória e retenção entre sessões. A auditoria terá no máximo três rodadas: (1) reconciliação de fonte, testes e linha de base; (2) causalidade sensorimotora; (3) aquisição/discriminação/reversão Beacon e retenção em simulação. Não haverá intervenção na política do runtime durante essas rodadas.

Consulte o documento [Estratégia científica de aprendizagem e plano de auditoria](experiments/2026-12-01-sphere-learning-strategy-and-audit.md) para hipóteses, desenho experimental, métricas e critérios de encerramento.

---

## Decisão atual e trilha aprovada — 2026-11-30

A etapa ampla de investigação sensório-motora foi encerrada. A análise integrada das auditorias, experimentos e observação no dispositivo está em [relatório consolidado](experiments/2026-11-30-integrated-sensorimotor-analysis-and-implementation-proposal.md); a direção adotada está formalizada em [ADR-0026](adr/0026-explicit-sensorimotor-population-layout.md).

**Trilha aprovada:** (1) papéis e polaridades explícitos + decoder somente para saídas tipadas; (2) topologia com núcleo associativo e projeções equilibradas; (3) codificação contínua de sinais sensoriais; (4) testes multivariados por neurônio; (5) validação Android; (6) ativação gradual de plasticidade. Otimização de RTF seguirá separadamente.

**Decisão de layout Sphere 500:** 96 sensoriais excitatórios; 28 excitatórios em cada uma das quatro populações motoras; núcleo associativo com 142 excitatórios e 150 inibitórios. Isso soma 350 E / 150 I. A topologia `SPHERE_SENSORIMOTOR_V1` agora organiza as projeções sensoriais→associativas→motoras conforme ADR-0027. STDP, homeostase e modulação por recompensa permanecem desligadas no runtime.

### Etapa 1 — implementação e validação

- [x] Layout determinístico e versionado em `:core:neural` (`NetworkPopulationLayout.sphere500`, ID `sphere-500-role-layout-v1`).
- [x] Fábrica retorna IDs ordenados e agrupados por papel (`neuronIdsFor`).
- [x] Decoder recebe quatro listas explícitas (`MotorNeuronPopulations`) e ignora IDs externos.
- [x] Serviço Android obtém encoder/decoder pelo layout e não por ordem de mapa.
- [x] Persistência usa um arquivo novo por perfil + versão de layout; arquivos antigos permanecem preservados.
- [x] Testes focais, módulos core, suíte global e `assembleDebug` confirmados pelo mantenedor em 2026-11-30.
- [ ] Smoke test no Moto G06 após validação automatizada.

## Entregue nesta branch

- Estrutura Gradle Kotlin/JVM, Version Catalog e Gradle Wrapper oficial 8.14 (scripts POSIX/Windows, JAR e distribuição fixada).
- Módulo isolado :core:neural, sem dependência de Android ou Compose.
- Neurônio LIF com parâmetros validados, snapshots imutáveis e integração exponencial exata para corrente constante durante o passo.
- Sinapses direcionadas excitatórias/inibitórias, peso como magnitude não negativa, atraso inteiro e corrente por conexão com decaimento exponencial.
- Rede de passo fixo com corrente de base, entradas externas imediatas, fila causal de spikes, snapshots e reset.
- Gerador de atividade espontânea tipo Poisson por neurônio, taxa de eventos configurável, pulso em nA e semente injetável.
- Estímulos externos agendados por tick, com conjunto de neurônios-alvo, corrente e duração em passos; estímulos simultâneos somam suas correntes.
- Fábrica Network200Factory: 200 neurônios por padrão, proporção 80/20 excitatória/inibitória, conectividade direcionada aleatória esparsa, sem autoconexões e sementes reproduzíveis independentes.
- Scheduler contínuo SimulationScheduler baseado em Kotlin Coroutines, fora do Android e da UI.
- Actor único em `Dispatchers.Default` como proprietário da rede: todos os passos e comandos são serializados, respeitando o contrato single-thread-confined do motor; o `CoroutineScope` externo controla seu ciclo de vida.
- Estados de sessão IDLE, RUNNING, PAUSED, STOPPED e FAILED; pause/resume preservam o estado neural e o tick; stop é terminal e não reseta implicitamente a rede.
- Entrada de estímulos agendados e correntes imediatas por canal de comandos limitado (capacidade padrão 256, configurável), com contrapressão aos produtores. Correntes imediatas acumuladas antes do próximo passo são somadas.
- API `scheduleStimulusForNextStep`: o actor atribui o tick de início usando o relógio real da rede ao processar o comando, evitando agendamento no passado quando o snapshot observado está conflado.
- Observação por StateFlow: frames com snapshot e métricas publicados em intervalo configurável, com semântica de valor mais recente/conflado.
- Observação de spikes por SharedFlow em lotes, com buffer limitado e descarte dos lotes mais antigos quando consumidores não acompanham a produção.
- Métricas técnicas e neurais: duração média/máxima do passo, passos por segundo, spikes por janela, spikes por segundo e fator de tempo real.
- Dependência kotlinx-coroutines-core adicionada ao módulo :core:neural.
- ADRs 0007, 0008 e 0009 registram atividade espontânea, estímulos, topologia e runtime/observabilidade.
- Workflow neural-core.yml permanece exclusivamente manual (workflow_dispatch). Não foi disparado CI nesta etapa.
- Módulo :core:domain com SimulationController, SessionStatus e SimulationDashboard, sem dependência Android.
- Módulo :core:ui com tema escuro e paleta preta/azul compartilhada.
- Módulo :feature:entity com EntityViewModel, factory, rota Compose, tela inicial, estados de sessão e controles.
- Renderer visual minimalista em `:feature:entity`, implementado com Compose Canvas: dois olhos como barras arredondadas azul neon, sem pupilas, íris ou reflexos anatômicos; brilho suave, olhar horizontal discreto e piscadas. A boca permanece como sorriso neon; a atividade neural altera somente sua curvatura de forma muito sutil, sem abertura brusca. A geometria neural, conexões e partículas foram removidas após feedback de avaliação no Moto G06.
- A face minimalista não depende de OpenGL ES 3.0 nem de runtime 3D externo.
- A curvatura discreta do sorriso e a intensidade do brilho respondem à atividade agregada; o início da sessão não deforma o rosto e não há mapeamento individual de SpikeEvents para elementos visuais.
- Módulo :app com Activity Compose conectada por Binder ao `NeuralSimulationService`; o serviço cria e possui a rede, o scheduler e o `CoroutineScope` em `Dispatchers.Default`.
- Ciclo de vida do scheduler vinculado ao serviço Android em primeiro plano, não ao ciclo de vida da Activity/ViewModel; o serviço publica notificação persistente com ação explícita de encerramento e mantém um partial wake lock somente enquanto a sessão está RUNNING; pausa, stop, falha ou destruição do serviço liberam o lock.
- Comando de estímulo da interface agenda corrente externa de 64 nA por 8 passos em um neurônio-alvo.
- Version Catalog ampliado com AGP, plugins Kotlin/Android/Compose, Compose BOM, Activity, Lifecycle e Coroutines; compileSdk/targetSdk 36 e minSdk 26 definidos.
- ADR 0010 registra fronteiras da integração Android e composição manual inicial; ADR 0011 registra historicamente a tentativa SceneView/Filament, substituída pela face minimalista.

## Parâmetros padrão da rede de referência

| Parâmetro | Valor |
| --- | ---: |
| Neurônios | 200 |
| Excitatórios | 160 (80%) |
| Inibitórios | 40 (20%) |
| Probabilidade de conexão direcionada | 0,08 |
| Passo temporal simulado | 1 ms |
| Taxa de eventos espontâneos por neurônio | 2 Hz |
| Pulso espontâneo | 32 nA |
| Peso sináptico | 1,5 nA |
| Atraso sináptico | 1 passo |
| Decaimento sináptico | 5 ms |
| Intervalo de observação padrão | 10 passos |
| Intervalo de cadência de parede padrão | 1 ms |

A quantidade de sinapses depende da semente e da amostragem. A cadência de parede não altera o passo temporal simulado: ela determina o ritmo de execução em tempo real, e o fator de tempo real é medido separadamente.

## Semântica e limites conhecidos

- A probabilidade de pelo menos um evento espontâneo em um passo é p = 1 - exp(-r × Δt), com r em eventos/ms. Cada evento aplica um pulso de corrente de um passo. A taxa da fonte não garante a taxa final de disparos.
- Para reprodutibilidade, manter a mesma semente, parâmetros e ordem estável de IDs. reset() não reinicia o RNG.
- Estímulos agendados usam ticks inteiros e duração em passos; estímulos simultâneos são somados.
- A topologia de 200 neurônios é experimental, não um microcircuito biologicamente validado nem uma arquitetura cognitiva.
- O modelo sináptico é current-based simplificado, não uma simulação completa por condutância.
- O scheduler recebe CoroutineScope externo. No Android, o serviço é responsável pelo scope e chama `close()` ao encerrar explicitamente a sessão; `onDestroy()` cancela o scope se o Android destruir o serviço/processo.
- StateFlow conflui snapshots intermediários intencionalmente. SharedFlow tem buffer limitado e pode descartar lotes antigos sob pressão; não é um registro histórico integral. Ao terminar o Actor, comandos pendentes recebem falha explícita; close() é serializado e idempotente.
- Stop encerra a sessão sem resetar a rede. Uma nova sessão após STOPPED requer uma nova instância de scheduler (e, para reiniciar a dinâmica desde o início, uma nova rede).
- O scheduler não tenta recuperar atraso com rajadas de passos. O intervalo de cadência é uma política de parede separada do tempo simulado.
- A rotina de decaimento ainda percorre todas as sinapses a cada passo; benchmarks são necessários antes de escalar.

## Validação — histórico e estado atual

Registro de 2026-11-29 no Fedora 44:

- Clone SSH da branch `feat/neural-core-foundation` realizado no commit `0fb5bdd`; working tree estava limpa e sincronizada.
- Ambiente identificado: Fedora 44 x86_64, OpenJDK 21.0.10 em `/opt/android-studio/jbr`, Android SDK em `/home/sam/Android/Sdk`, Platform 36, Build Tools 36.0.0, Platform Tools e Command-line Tools. Licenças SDK aceitas.
- Gradle Wrapper 8.14 baixado e iniciado com JDK 21.
- `./gradlew projects` terminou com `BUILD SUCCESSFUL` e reconheceu os módulos `:app`, `:core:domain`, `:core:neural`, `:core:ui` e `:feature:entity` (além do agrupador `:feature`).
- Primeira tentativa de `./gradlew :core:domain:test :core:neural:test` foi bloqueada pela ausência da toolchain JDK 17. O Fedora 44 não encontrou `java-17-openjdk-devel` nos repositórios habilitados; foi instalado Eclipse Temurin JDK 17.0.21.1+2 pelo repositório oficial Adoptium.
- `./gradlew -q javaToolchains` confirmou Temurin JDK 17 e JetBrains JDK 21; Gradle permaneceu executando no JDK 21.
- Segunda tentativa de `./gradlew :core:domain:test :core:neural:test` avançou até `:core:neural:compileKotlin` e encontrou incompatibilidade entre `MutableMap<String, Double>` e `LinkedHashMap<String, Double>` em `SimulationScheduler.kt:221`.
- Correção remota aplicada: `pendingCurrents` agora tem tipo explícito `MutableMap<String, Double>`, mantendo `linkedMapOf()` como implementação inicial. Commit `4d0b4c303355daa0639c91eb1709873ac9f4eb8e`. Após sincronizar a correção, a suíte avançou até a execução dos testes: 18 testes concluídos, 1 falha em `zeroInputDecaysTowardRestingPotential`. A investigação mostrou que o caso iniciava em 0 mV, acima do limiar de -55 mV, e portanto disparava legitimamente. O teste foi corrigido para iniciar em -60 mV e verificar decaimento sub-limiar; commit `b4db04388d9c324a2928ab0a6caf7b0a051bba9b`. A reexecução ainda está pendente.

**Estado:** toolchain resolvida; correção de compilação e ajuste do cenário LIF sincronizados; execução local de `./gradlew :core:domain:test :core:neural:test` concluída com `BUILD SUCCESSFUL`. A suíte JVM global, build Android e testes no dispositivo continuam pendentes. Nenhum teste aprovado, APK, benchmark ou validação física pode ser declarado. O registro detalhado está em [docs/validation/FEDORA-44-2026-11-29.md](validation/FEDORA-44-2026-11-29.md).

Histórico: antes da validação final, APK, benchmark e teste físico estavam pendentes. A atualização de 2026-11-29 abaixo registra a validação de build/testes e o teste manual de lifecycle no Moto G06. Nenhum benchmark de desempenho/consumo foi realizado. GitHub Actions não foi acionado.

A validação completa fica concentrada na etapa final, no Fedora, em torno da geração do APK:

1. **Antes da compilação:** revisar dependências/SDK/JDK, executar testes unitários e de integração do core, validar estados do scheduler, backpressure, sementes, estímulos e topologia.
2. **Durante a compilação:** acompanhar a compilação Gradle do APK, warnings, erros de empacotamento, tamanho e dependências incluídas.
3. **Após a compilação:** instalar no Moto G06 e validar inicialização, execução contínua, pause/resume/stop, resposta a estímulos, estabilidade, responsividade, consumo, comportamento térmico e efeito do partial wake lock com tela ligada/desligada.
4. Registrar resultados, problemas e correções em documentação antes de considerar a etapa concluída.

O workflow do GitHub Actions continua manual. Não acionar a CI sem autorização expressa e sem confirmação de disponibilidade de cota.

## Limites operacionais e pendências estruturais

- O serviço usa o tipo Android `specialUse` com notificação persistente e `WAKE_LOCK` parcial durante execução ativa. A elegibilidade e declaração exigidas pela política de distribuição da Google Play precisam ser revisadas antes de publicação nessa loja.
- `START_NOT_STICKY` evita prometer reinício automático: morte do processo pelo Android encerra a sessão em memória, sem recuperação do tick, RNG ou estado da rede.
- O serviço é criado/bindado enquanto a Activity está visível e é promovido a foreground quando o usuário inicia a simulação; depois disso mantém o runtime ativo mesmo após a Activity ser encerrada. O encerramento explícito está disponível na interface e na notificação.
- O Wrapper 8.14 está versionado; a primeira execução e a compatibilidade efetiva ainda precisam ser validadas no Fedora.
- A câmera é posicionada a 3 unidades no eixo Z e orientada para a origem; enquadramento real ainda depende de validação visual no Moto G06.

## Ainda não implementado

- Testes automatizados específicos para atividade espontânea, topologia e sobrecarga sustentada ainda não foram implementados. Foram adicionados testes de scheduler (pause/resume, correntes acumuladas, close, cancelamento do escopo e falha do Actor) e de estímulos (soma simultânea, overflow e duração), ainda aguardando execução no Fedora.
- Navegação e feature de inspeção neural; agregações especializadas por população/grupo.
- Tornar perceptíveis no Moto G06 os movimentos laterais do olhar e a modulação sutil do sorriso; a face neon básica e o brilho já foram aprovados visualmente. Uma representação 3D é uma possibilidade futura, não requisito da validação atual.
- Persistência e experimentos salvos.
- Benchmarks de desempenho, consumo e memória.
- Validação física no Moto G06.

## Próximas etapas

1. Completar navegação, inspeção neural e apresentação de métricas com acessibilidade.
2. Refinar a percepção dos movimentos de olhar e da expressão facial no Moto G06.
3. Avaliar desempenho, memória, consumo de bateria e comportamento térmico em execução prolongada.
4. Revisar a elegibilidade e as declarações do serviço foreground antes de eventual distribuição pela Google Play.


### Atualização — testes core aprovados no Fedora 44 (2026-11-29)

O usuário executou `./gradlew :core:domain:test :core:neural:test` no clone Fedora 44 e reportou `BUILD SUCCESSFUL in 2s`, com 6 tarefas acionáveis (2 executadas e 4 `UP-TO-DATE`). Registrar como aprovação das tarefas de teste dos dois módulos. A saída resumida não apresenta contagem total de testes, portanto não inferir quantidade. Próximos gates: revisar/ampliar cobertura de scheduler e estímulos, executar `./gradlew test`, depois compilar APK e validar no Moto G06. GitHub Actions permanece manual e não foi acionado.


### Atualização — revisão do scheduler e estímulos (2026-11-29)

Foram corrigidos os riscos de fila ilimitada, respostas de comandos pendentes após término do Actor, fechamento concorrente e captura indevida de cancelamento como erro comum. A fila agora tem capacidade padrão 256 e configurável. Foram adicionados testes para pausa/retomada, acumulação de correntes imediatas, encerramento idempotente, soma de estímulos simultâneos e duração de estímulo. As alterações estão na branch remota, mas ainda não foram compiladas nem executadas no Fedora. Portanto, o resultado anterior de BUILD SUCCESSFUL cobre somente a versão anterior dos testes; não deve ser usado como aprovação desta nova revisão.

### Validação Fedora 44 — 2026-11-29

Os testes JVM de `:core:domain` e `:core:neural` passaram. A execução de `./gradlew test` identificou ausência de `android.useAndroidX=true` em `gradle.properties`; a configuração foi corrigida na branch. A validação global permanece pendente de reexecução no Fedora.

### Validação global de testes — 2026-11-29

No Fedora 44, após a correção `android.useAndroidX=true`, `./gradlew test` concluiu com **BUILD SUCCESSFUL** em 21s (117 actionable tasks: 49 executed, 12 from cache, 56 up-to-date). Testes globais aprovados. Build APK e validação em dispositivo ainda pendentes.


## Revisão visual após primeira instalação — 2026-11-29

O usuário instalou e abriu a primeira APK no Moto G06. Feedback observado: a entidade parecia desorganizada, não formava uma esfera reconhecível e aparentava estar chapada na tela. Por decisão explícita do usuário, a representação foi simplificada: remover nódulos, conexões, partículas e geometria procedural; manter apenas olhos e boca.

A implementação substituta usou Compose Canvas, sem SceneView/Filament. A primeira versão 2D de olhos com pupilas e reflexos também foi rejeitada pelo usuário por não corresponder à identidade desejada; ela foi substituída pela revisão neon registrada abaixo.

**Validação pendente:** compilar e executar `./gradlew test` e `./gradlew assembleDebug` no Fedora, instalar a nova APK no Moto G06 e avaliar escala, centralização, animações e legibilidade. O feedback positivo/negativo da versão anterior não deve ser confundido com validação da nova implementação.\n\n### Recriação da identidade visual — face digital neon (2026-11-29)\n\nPor solicitação do usuário, a face foi recriada para comunicar um personagem digital simples e expressivo, sem tentar representar um rosto humano realista. Em `SphereFace`, os olhos agora são duas barras arredondadas azul neon, sem pupilas, íris ou reflexos; a boca é um traço curvo luminoso que pode assumir uma abertura arredondada. O brilho pulsa suavemente, os olhos fazem um deslocamento horizontal discreto e piscam em intervalos longos. A curvatura e abertura da boca e a intensidade do brilho são moduladas pela atividade agregada e pelo estado RUNNING. A tela identifica a linguagem visual como FACE NEON / EXPRESSÃO DIGITAL.\n\nA alteração está commitada na branch remota. Ainda não houve execução de testes, build APK ou validação física desta revisão. Próximos gates no Fedora: `./gradlew test` e `./gradlew assembleDebug`; depois instalar no Moto G06 e avaliar proporção, brilho, animações, legibilidade e comportamento em repouso/atividade. GitHub Actions permanece manual e não foi acionado.\n\n\n### Ajuste de luminosidade e animação facial — 2026-11-29\n\nApós avaliação do usuário, o brilho anterior foi considerado apagado e a transição de início da sessão foi percebida como uma careta de dor. `SphereFace` foi ajustado para um ciano mais saturado (`#00E5FF`), núcleo luminoso claro e três camadas de halo mais fortes nos olhos e na boca. A boca não abre mais em função da taxa de disparos: permanece um sorriso e sua curvatura varia em faixa estreita e suavizada com a atividade agregada. O início da sessão altera gradualmente apenas a intensidade luminosa, sem deformar olhos ou boca. O olhar foi desacelerado e a piscada ficou mais espaçada e menos profunda.\n\nEsta revisão foi enviada à branch remota, mas ainda aguarda `./gradlew test`, `./gradlew assembleDebug` e avaliação visual no Moto G06. GitHub Actions permanece manual e não foi acionado.\n

## Validação no Moto G06 — face neon e sessão em segundo plano (2026-11-29)

Resultados reportados pelo usuário após sincronização, testes, compilação e instalação da revisão atual:

- **Visual:** aprovado; o brilho e a composição da face neon foram considerados bons.
- **Animações:** piscadas dos olhos percebidas. Não foram percebidos movimentos laterais do olhar nem mudanças sutis da curvatura do sorriso. Esses efeitos não devem ser considerados validados e ficam como refinamento visual pendente.
- **Lifecycle em segundo plano:** aprovado no teste manual. O usuário iniciou a sessão, saiu da tela/aplicação e permaneceu fora por algum tempo. A notificação persistente do SNN-SPHERE permaneceu na área de notificações. Ao retornar, o tick estava maior e havia disparos, indicando que a simulação continuou avançando durante a ausência da Activity.
- **Encerramento explícito:** aprovado no teste manual; o comando de encerramento terminou a atividade/sessão.

A observação confirma continuidade enquanto o processo Android e o serviço permanecem vivos; não comprova sobrevivência à morte do processo pelo Android, reinicialização do aparelho ou persistência/restauração do estado neural. Não foi realizado benchmark de CPU, memória, bateria ou temperatura. A implementação não deve ser descrita como tendo animações faciais completas: somente o piscar foi visualmente confirmado.

O usuário também reportou build e testes na etapa de validação. A saída exata dos comandos não foi reproduzida nesta atualização; registrar a validação funcional manual acima separadamente de qualquer alegação quantitativa de build/testes. GitHub Actions continua manual e não foi acionado.


### Observação de desempenho no Moto G06 — 2026-11-29

Durante a validação manual da configuração padrão de 200 neurônios, o usuário observou que o indicador **Tempo real** chegou no máximo a aproximadamente **0,18×** durante o período observado. Isso equivale, naquele intervalo, a cerca de 18% da velocidade temporal simulada em relação ao relógio de parede. O valor é um relato de observação da interface, não um benchmark controlado nem uma caracterização estável do desempenho máximo do dispositivo.

A configuração de referência permanece em 200 neurônios. Não foi realizado teste com quantidades maiores, nem profiling de CPU, alocação de memória, custo por passo, consumo energético ou temperatura. A medição não permite atribuir a causa a um componente específico.

**Investigação futura prioritária antes de escalar a rede:** instrumentar separadamente o tempo do passo neural, percorrimento/atualização de sinapses, construção de snapshots, espera/recepção de comandos e publicação das métricas; então otimizar com medições comparáveis. A inspeção estática atual sugere pontos a medir — espera do Actor com timeout de 1 ms, percurso de sinapses e criação de snapshots —, mas ainda não demonstra qual deles domina o custo. Preservar a semântica de passo fixo e não descartar ticks para aparentar maior velocidade.


## Registro de visão — entidade digital emergente (2026-11-29)

Foi consolidada com o usuário uma direção de longo prazo para evoluir a Sphere em uma entidade digital persistente, semelhante a um “tamagotchi inteligente”. A visão completa, exemplos, hipóteses técnicas, riscos, experimentos e distinção entre implementado e futuro estão em [docs/ENTITY-VISION.md](ENTITY-VISION.md).

Decisões conceituais confirmadas:
- Uma rede neural central e identidade individual por Sphere, compartilhada entre atividades. Adaptadores específicos podem traduzir percepção, ações e avaliação de cada atividade, sem criar uma rede independente por brinquedo.
- Personalidade como padrões comportamentais emergentes e modificáveis, influenciados por arquitetura, histórico, memória, estado interno, ambiente e consequências.
- Autonomia elevada dentro do habitat; o usuário pode adicionar/remover objetos, configurar affordances, dificuldade e consequências, além de oferecer dicas e demonstrações.
- O usuário pode calibrar recompensas diferentes para resultados e estratégias — conclusão, rapidez, demora, número de tentativas, persistência, pedido de ajuda, trapaça, dano ou quebra — sem prescrever diretamente cada ação.
- Tendências como persistência, resiliência operacional, curiosidade, cautela, impulsividade, busca de ajuda, exploração de regras e intensidade de ação devem poder mudar com experiências futuras.
- A Sphere poderá desenvolver comportamentos extremos, destrutivos ou orientados a trapacear dentro do habitat, se as ações e consequências forem habilitadas. A fronteira externa de segurança permanece independente do sistema de recompensa.
- Dicas e “ensinar X vezes” serão intervenções abstratas que podem fornecer informação, exemplos ou demonstrações para problemas computacionais adequados à atividade; não pressupõem que uma rede pequena aprenda habilidades humanas completas como leitura.
- Mensagens e indicadores devem derivar de eventos e variáveis computacionais registrados, sem inventar monólogos ou alegar sentimentos subjetivos.

Possibilidades técnicas para pesquisa, ainda não implementadas: STDP, homeostase, aprendizado modulado por recompensa, atribuição de crédito, memória episódica/associativa, motivação intrínseca/extrínseca, estados afetivos computacionais, curiosidade, aprendizagem por demonstração, seleção de ações e generalização entre tarefas.

A autonomia quando o usuário não está olhando é desejada. A continuidade atual em segundo plano foi validada enquanto o serviço/processo Android permanece vivo; simulação offline e restauração após morte do processo ainda exigem persistência e política próprias. Não afirmar que a entidade já progride enquanto o processo está encerrado.

O usuário deseja investigar uma rede de 1.000 neurônios no futuro. Isso não é capacidade validada. A observação de aproximadamente 0,18× com 200 neurônios no Moto G06 permanece dado observacional, não benchmark; profiling e benchmark devem preceder a expansão.

**Estado:** registro documental e ADR-0012 criados. Nenhuma funcionalidade neural, atividade, memória, recompensa, motivação, personalidade ou autonomia adicional foi implementada por esta atualização. Nenhum teste/build foi executado nesta alteração exclusivamente documental. GitHub Actions permanece manual e não foi acionado.


## Investigação de desempenho — 2026-11-29

A meta definida com o usuário é atingir pelo menos **0,50× de tempo real sustentado no Moto G06**, mantendo 200 neurônios e a dinâmica neural atual. Não aumentar a rede nem adicionar funcionalidades antes desse gate. A observação anterior de aproximadamente 0,18× permanece não controlada e não deve ser tratada como baseline estatístico.

A inspeção estática identificou construção de um snapshot completo (incluindo um objeto por neurônio) em cada chamada de `SpikingNeuralNetwork.step()`, embora o scheduler publique snapshots somente a cada 10 passos por padrão. Na branch `perf/neural-step-hot-path`, o scheduler passa a usar `advanceStep()` para obter apenas os spikes e materializar o snapshot completo no limite da janela de observação. O contrato público de `step()` permanece inalterado. Foi adicionado teste de equivalência de spikes, tick e estado dos neurônios.

**Estado:** implementação e teste adicionados na branch; testes ainda não executados. Não há medição pós-otimização nem ganho de desempenho confirmado. O protocolo, os critérios e as hipóteses adicionais estão em [PERFORMANCE.md](PERFORMANCE.md). Próximo gate: sincronizar a branch no Fedora, executar testes core e globais, gerar APK e realizar benchmark controlado no Moto G06.


### Instrumentação de profiling — 2026-11-29

Após o resultado no Moto G06 permanecer entre aproximadamente 0,08× e 0,18×, foi adicionada instrumentação opcional na branch `perf/neural-step-hot-path`. O profiling detalha entrega/ativação, geração espontânea, agregação de estímulos, integração neural, decaimento sináptico, limpeza, espera do scheduler, construção de snapshots e custo não atribuído. A build debug ativa a coleta e exibe médias por tick em microssegundos; a configuração padrão do scheduler e builds release mantêm a coleta desligada. A instrumentação não altera a dinâmica neural nem a cadência do scheduler.

**Validação pendente:** executar testes, build debug e inspecionar o painel no Moto G06. Os valores coletados são diagnósticos e não substituem benchmark controlado. Alocações e pausas de GC ainda não são medidas diretamente.


### Pré-cálculo dos fatores de decaimento sináptico — 2026-11-29

Na branch `perf/neural-step-hot-path`, foi removido o cálculo de `exp(-deltaTimeMs / decayTimeConstantMs)` do caminho executado a cada tick. O fator agora é pré-calculado em `addSynapse()` e armazenado por ID; o decaimento percorre os fatores armazenados e multiplica a corrente correspondente. A implementação aproveita que o passo da rede e a constante de decaimento da sinapse são imutáveis. Inclusão de sinapses após a criação da rede continua suportada, com cálculo do fator no momento da inclusão; `reset()` limpa correntes, mas mantém os fatores válidos.

Foi adicionado teste de regressão para a evolução da corrente sináptica após a entrega e nos passos seguintes. A otimização preserva a equação de decaimento e não modifica scheduler, integração LIF, topologia, pesos ou parâmetros.

**Validação pendente:** os testes/build não foram executados por esta alteração remota. O próximo passo é executar `./gradlew :core:domain:test :core:neural:test` e `./gradlew test` no Fedora, corrigir qualquer regressão e então gerar a APK para medir novamente o profiling no Moto G06. Comparar principalmente **Decaimento sináptico**, **Passo neural total** e **Tempo real**, sob condições térmicas e energéticas semelhantes. Não há ganho de desempenho confirmado até essa medição.


### Investigação estática de desempenho — integração LIF, sinapses e scheduler (2026-11-29)

Relatório dedicado criado em `docs/PERFORMANCE-INVESTIGATION-2026-11-29.md`. A inspeção identificou: (1) alocações de `NeuronStepResult` e `NeuronSnapshot` por neurônio/tick ainda presentes no hot path, apesar da remoção dos snapshots completos intermediários; (2) acessos a mapas por IDs textuais na agregação e no decaimento de correntes sinápticas; (3) timeout de 1 ms aguardado após cada tick, em vez de temporização por deadline absoluto. Também foi registrada a oportunidade de pré-calcular o fator exponencial de membrana para o caminho de passo fixo, com tratamento explícito do fim de refratariedade.

O relatório separa fatos estáticos de hipóteses de desempenho, apresenta as capturas rápidas recentes (0,09× baixa e 0,19× alta), riscos, prioridades e testes de equivalência necessários. **Nenhuma otimização de código foi implementada nesta investigação e nenhum benchmark controlado foi executado.** A meta de 0,50× sustentado no Moto G06 permanece pendente. Próxima etapa recomendada: implementar uma única otimização por vez, começando pelo hot path LIF sem snapshots descartáveis, e validar no Fedora antes de medir novamente no aparelho.


### Otimizações LIF e scheduler implementadas (2026-11-29)

- [x] Caminho interno `LifNeuron.advanceAndReportSpike()` sem materialização de resultado/snapshot por neurônio/tick; API pública preservada.
- [x] `SpikingNeuralNetwork.advanceStep()` migrado para o caminho interno de baixo overhead.
- [x] Scheduler alterado para deadlines monotônicos, espera apenas do tempo restante e reancoragem após ticks atrasados para evitar catch-up bursts.
- [x] Teste de equivalência entre API pública e caminho interno do LIF, incluindo transições refratárias.
- [ ] Testes Gradle no Fedora.
- [ ] Build APK debug.
- [ ] Benchmark controlado no Moto G06 e confirmação por profiler de alocações/GC.

Commits remotos: `b0c96b0`, `54ec5e3`, `52d5458`, `afdf311`. Nenhuma validação Gradle/build/benchmark foi executada nesta etapa remota. O relatório técnico dedicado foi atualizado com a implementação e as limitações.
### Nova investigação analítica do decaimento sináptico — 2026-11-29

O usuário reportou novas capturas curtas no Moto G06: 0,11× (baixa) e 0,36× (alta). O decaimento sináptico foi a maior fase nas duas capturas: 6.854,8 µs na baixa e 1.159,2 µs na alta. A espera do scheduler apareceu como 0,0 µs. A inspeção estática confirmou que o decaimento percorre todas as sinapses e faz consultas/atualizações em mapas indexados por IDs textuais; a integração e as entregas pendentes também usam IDs textuais no hot path.

A variação de quase 5,9× entre as capturas não pode ser atribuída à quantidade de correntes ativas, pois o loop de decaimento percorre a topologia inteira a cada tick. Variações de CPU, preempção, GC, frequência e temperatura são hipóteses ainda não verificadas. A direção candidata para uma etapa posterior é indexação inteira e arrays primitivos, mas nenhuma alteração de código foi realizada nesta investigação.

Relatório técnico atualizado em [PERFORMANCE-INVESTIGATION-2026-11-29.md](PERFORMANCE-INVESTIGATION-2026-11-29.md). **Pendente:** profiling sustentado/Perfetto, testes e benchmark controlado; a meta de 0,50× não foi atingida.
### Implementação — armazenamento sináptico indexado (2026-11-29)

Implementada na branch `perf/neural-step-hot-path` a substituição dos mapas de correntes/fatores por `DoubleArray`, com índices inteiros estáveis para sinapses, adjacências e entregas pendentes. Os buffers crescem geometricamente para suportar sinapses adicionadas durante a execução. A ordem de soma e entrega foi preservada. Teste adicionado para crescimento além da capacidade inicial e inclusão dinâmica de 40 sinapses.

**Ainda pendente:** testes Gradle no Fedora, build APK debug e benchmark/profiling no Moto G06. Nenhum desses comandos foi executado nesta implementação remota; ganho de desempenho não confirmado. Meta de 0,50× sustentado permanece aberta.


### Investigação da última rodada de otimização — 2026-11-29

Após o usuário validar testes/build e atualizar a APK, duas capturas curtas no Moto G06 registraram RTF de **0,46×** (baixa) e **0,88×** (alta). A integração neural foi a maior fase: 1.355,7 µs e 932,4 µs, aproximadamente 84,5% e 85,6% do passo neural. O decaimento sináptico caiu para 19,0 µs e 11,3 µs. As capturas não são benchmark sustentado e não fecham a meta de 0,50×.

Foi concluída inspeção estática em quatro frentes: exponencial repetida no caminho LIF; lookups por ID e mapas transitórios de correntes no percurso de neurônios; alocações por tick e necessidade de medir GC; invariantes de precisão numérica e determinismo. As recomendações são pré-calcular o fator LIF de passo completo com fallback exato para refratariedade parcial, usar índices/buffers primitivos de correntes, eliminar mapas transitórios e criar lista de spikes sob demanda, preservando a ordem de soma e RNG.

Relatório: [docs/PERFORMANCE-FINAL-OPTIMIZATION-INVESTIGATION-2026-11-29.md](PERFORMANCE-FINAL-OPTIMIZATION-INVESTIGATION-2026-11-29.md).

**Estado:** investigação estática concluída; nenhuma alteração de produção realizada nesta etapa. O usuário definiu esta como a última rodada de otimização antes de iniciar plasticidade. A expansão para 500 neurônios será avaliada posteriormente, pois a expectativa de conexões cresce aproximadamente 6,27× em relação à topologia de 200 neurônios com probabilidade 0,08. A implementação final ainda aguarda decisão/execução; a meta de desempenho sustentado permanece aberta.


### Última rodada de otimização do hot path — implementação enviada (2026-11-29)

Implementada na branch `perf/neural-step-hot-path`:
- [x] Pré-calcular fator exponencial de membrana por neurônio para o passo fixo; manter exponencial exata quando o tick contém somente duração ativa parcial após refratariedade.
- [x] Atribuir índices inteiros estáveis aos neurônios e percorrer lista ordenada no hot path.
- [x] Substituir lookups por ID das correntes externas, espontâneas e agendadas por três buffers `DoubleArray` reutilizáveis, com crescimento geométrico.
- [x] Resolver destinos de estímulos para índices no agendamento e agregar no buffer sem mapa por tick.
- [x] Adicionar caminho indexado de geração espontânea, preservando a API pública e a sequência RNG seeded.
- [x] Materializar a lista de spikes somente quando houver disparo.
- [x] Adicionar testes de equivalência LIF/refratariedade, RNG e inclusão dinâmica de neurônios/buffers.
- [ ] Executar testes core e globais no Fedora.
- [ ] Executar `assembleDebug`.
- [ ] Medir alocações/GC com Android Studio Profiler ou Perfetto.
- [ ] Executar benchmark sustentado no Moto G06 e confirmar a meta de 0,50×.

**Importante:** implementação enviada remotamente; nenhum teste Gradle, build Android ou benchmark foi executado nesta etapa. A meta de desempenho sustentado continua pendente. O usuário definiu esta como a última rodada de otimização antes de iniciar a implementação de plasticidade; expansão para 500 neurônios será avaliada posteriormente.


### Validação Fedora e capturas finais da rodada de otimização — 2026-11-29

O usuário sincronizou `perf/neural-step-hot-path` por fast-forward até `7deabbe` e confirmou:
- [x] `./gradlew :core:domain:test :core:neural:test` — `BUILD SUCCESSFUL`.
- [x] `./gradlew test` — `BUILD SUCCESSFUL`.
- [x] `./gradlew assembleDebug` — `BUILD SUCCESSFUL`.

Três capturas curtas no Moto G06 reportaram RTF de **0,38×**, **0,54×** e **0,97×**. O passo neural foi de 794,0 µs, 1.689,3 µs e 749,5 µs; a integração LIF foi de 720,9 µs, 1.612,6 µs e 688,9 µs, representando cerca de 90,8%, 95,5% e 91,9% do passo. A espera do scheduler variou entre 1.833,3 µs, 0,0 µs e 185,5 µs. Snapshot e coordenação também apresentaram variação.

O usuário relatou percepção de regressão, com RTF frequentemente entre 0,40× e 0,55× e picos mais altos. Os dados são compatíveis com variabilidade entre capturas, mas não comprovam regressão: a amostra é curta e não controlada. A mediana observada é 0,54×, sem equivaler a desempenho sustentado. A meta de 0,50× sustentado permanece pendente; profiling de CPU/GC/temperatura e benchmark controlado ainda faltam.

**Decisão de escopo:** manter encerrada a rodada de otimização conforme combinado. Não alterar novamente o hot path sem nova autorização explícita e evidência adicional. Próxima etapa de engenharia após fechar a avaliação: planejamento/implementação da plasticidade sináptica; expansão para 500 neurônios continua posterior.


### Encerramento da rodada de otimização — 2026-11-29

- [x] Testes `:core:domain:test :core:neural:test` passaram no Fedora.
- [x] Suíte global `./gradlew test` passou no Fedora.
- [x] APK debug `./gradlew assembleDebug` foi construída com sucesso.
- [x] Três capturas curtas de desempenho no Moto G06 foram registradas em `docs/PERFORMANCE.md` e no relatório final.
- [x] Rodada de otimização encerrada por decisão do usuário; PR #2 autorizada para merge na `main`.
- [ ] Meta de 0,50× sustentado: não verificada nesta rodada; não é gate para iniciar plasticidade.
- [ ] Profiling de GC/CPU/temperatura e benchmark controlado: adiados para futuras rodadas dedicadas de desempenho e estabilidade.

**Próxima prioridade funcional:** projetar e implementar plasticidade sináptica. A expansão da rede será tratada em seguida, com validação específica de escala. Não inferir que os resultados atuais garantem desempenho em topologias maiores.


## Atualização — plasticidade e escala experimental (2026-11-29)

Na branch `feat/neural-plasticity-learning`, estado sináptico mutável, STDP e homeostase foram validados pelo usuário no Fedora 44. O experimento determinístico de estabilidade da rede 200 também passou, cobrindo drive de fundo de 0,5 Hz, 2 Hz e 8 Hz com comparação baseline/adaptativa. Os comandos focais, testes core, suíte global e `assembleDebug` foram aprovados.

A factory continua com 200 neurônios como padrão e oferece `LARGE_NETWORK_NEURON_COUNT = 500` para experimento. `Network500ExperimentTest` validou 500 unidades, composição 80/20, faixa de conectividade da seed de teste e 300 passos com STDP + homeostase. O usuário confirmou no Fedora os testes focais, testes core, suíte global e `assembleDebug` com sucesso. O runtime Android desta branch seleciona experimentalmente 500; benchmark sustentado no Moto G06 (CPU, heap/alocações, GC, fator de tempo real e temperatura) continua pendente e é um gate independente.


## Configuração temporária de profiling — 500 neurônios (2026-11-29)

O runtime Android em `NeuralSimulationService` agora solicita explicitamente 500 neurônios por meio de `Network200Factory.LARGE_NETWORK_NEURON_COUNT`. A configuração padrão da factory permanece 200. A mudança é destinada à validação de desempenho no Moto G06 e não deve ser interpretada como adoção definitiva de 500 neurônios. STDP e homeostase continuam desativadas no app. Aguardar testes/build no Fedora e confirmação visual do total no painel. O benchmark deve comparar 200 e 500 sob condições controladas.


## Atualização — modulação por recompensa (implementada e validada, 2026-11-29)

Foi adicionada à branch feat/neural-plasticity-learning uma primeira implementação opt-in de aprendizagem modulada por recompensas no módulo :core:neural:

- RewardSignal separado de ExternalStimulus, limitado a [-1, 1].
- RewardModulationConfig com constante de tempo de elegibilidade, taxa de aprendizagem, limites de elegibilidade, delta por recompensa e limites de peso.
- Rastros pré/pós independentes dos rastros STDP; elegibilidade pareada com componentes causal e anti-causal e decaimento exponencial.
- applyReward atualiza apenas pesos excitatórios elegíveis; sinapses inibitórias não são alteradas.
- eligibilityState fornece inspeção imutável.
- Reset limpa rastros/elegibilidade e preserva pesos consolidados.
- Network200Factory aceita configuração opcional; runtime Android não habilitado.

RewardModulationTest cobre reforço, punição, neutralidade, decaimento, reset, limites e opt-in. **Validação Fedora aprovada pelo usuário em 2026-11-29:** RewardModulationTest, testes core, suíte global (`./gradlew test`) e `./gradlew assembleDebug` concluídos com BUILD SUCCESSFUL.


## Snapshot versionado do estado aprendido — 2026-11-29

Foi adicionado ao `:core:neural` o contrato `LearnedNetworkState`, com versão de formato, pesos efetivos identificados por ID, fingerprint estrutural da topologia e checksum SHA-256. `SpikingNeuralNetwork.exportLearnedState()` cria o snapshot; `restoreLearnedState()` valida versão, topologia, integridade, cobertura/unicidade de IDs, valores finitos e limites configurados antes de aplicar os pesos. Entradas inválidas não devem causar restauração parcial.

O snapshot contém apenas aprendizado consolidado (pesos efetivos). Estado transitório, correntes, potenciais, filas, relógio, rastros STDP/homeostase e elegibilidade de recompensa ficam de fora. O motor continua sem I/O.

### Armazenamento Android — implementação adicionada; validação pendente

`app/LearnedStateFileStore` serializa o snapshot em envelope binário com assinatura e versão próprias e usa `android.util.AtomicFile` no diretório privado do app. O controller carrega e restaura antes de permitir iniciar/resumir ou estimular. O scheduler expõe comandos de exportação/restauração executados no próprio ator, evitando leitura concorrente dos buffers neurais. Checkpoints ocorrem a cada 30 segundos durante a execução e após pausa/encerramento explícito. Falhas de restauração bloqueiam o início e são exibidas no dashboard. Ver ADR-0015.

A persistência cobre somente pesos consolidados: a sessão não é retomada e tick, estado dos neurônios, correntes, filas e rastros transitórios reiniciam. Encerramento abrupto pode perder alterações desde o último checkpoint. Compatibilidade estrutural futura exige migração explícita.


## Atualização — trilha motora e habitat visual (2026-11-29)

A trilha de atividade motora foi aprovada pelo usuário e registrada em `docs/ROADMAP.md`: habitat visual, sistema motor 2D, interface neural, percepção espacial, aprendizado motor e persistência motora.

O item 1 recebeu uma primeira implementação na branch `feat/neural-plasticity-learning`:
- novo `SphereHabitat` com corpo geométrico arredondado em gradiente azul-escuro e contorno ciano;
- olhos e sorriso neon existentes preservados em uma camada facial independente e reduzida;
- flutuação vertical sutil e puramente decorativa;
- tela identifica a entidade como habitat, sem introduzir controles de movimento, posição neural, percepção espacial ou recompensa.

**Validação pendente:** o usuário ainda precisa executar `git pull --ff-only`, `./gradlew test` e `./gradlew assembleDebug`, instalar a APK e avaliar a composição visual no Moto G06. Nenhum build ou teste desta alteração visual foi executado por esta implementação remota.

### Validação Fedora — persistência Android (2026-11-29)

Após sincronizar o commit `57b4e8c`, o usuário confirmou `BUILD SUCCESSFUL` nos seguintes comandos: teste focal `SimulationSchedulerTest`, testes de `:core:domain` e `:core:neural`, suíte global `./gradlew test` e `./gradlew assembleDebug`. A camada Android de persistência está validada em build/testes no Fedora. A verificação no Moto G06 de criação do arquivo, restauração após encerramento forçado e checkpoints de pausa/encerramento permanece pendente. O usuário informou que não dispõe de ADB e fará a verificação diretamente no aparelho.


## Atualização — escala visual e sistema motor 2D (2026-11-29)

A composição visual foi reduzida em 50% por transformação uniforme aplicada ao conjunto do corpo, face e efeitos, preservando a proporção e o desenho interno.

O item 2 da trilha motora recebeu implementação inicial:
- `core:domain`: `MotorCommand`, `MotorState`, `MotorConfig` e `SphereMotor`, sem dependências Android/Compose/neural;
- aceleração vetorial, normalização diagonal, limite de velocidade, amortecimento exponencial, margem corporal nas bordas e reflexão com restituição;
- passo temporal limitado a no máximo 50 ms para evitar grandes saltos após atrasos;
- `SimulationController` expõe estado motor e contrato de envio de comandos;
- `NeuralSimulationService` possui a instância do motor e avança a dinâmica a 30 Hz enquanto a sessão neural está RUNNING;
- `EntityViewModel` observa o estado e `SphereHabitat` posiciona a entidade a partir das coordenadas normalizadas;
- comando atual é neutro. Não há ainda conexão de saídas neurais, exploração autônoma, percepção espacial nem aprendizado motor.

Testes unitários adicionados em `SphereMotorTest` para aceleração/coasting, normalização diagonal e limite de velocidade, reflexão de borda, reset e entradas/tempos inválidos. **Validação ainda não executada nesta alteração:** aguarda Gradle no Fedora e avaliação visual/funcional no Moto G06. O comportamento esperado até a etapa 3 é a Sphere permanecer parada (além da flutuação decorativa), pois nenhum controlador neural ou manual fornece comandos.

### Interface neural-motora — implementação adicionada; validação pendente

- [x] SimulationFrame.spikesInWindow publica os disparos de toda a janela de observação, evitando perder eventos entre snapshots.
- [x] NeuralMotorDecoder atribui os neurônios a quatro populações oponentes e estima taxas de disparo normalizadas por população.
- [x] Suavização exponencial no tempo simulado reduz a sensibilidade a janelas curtas e rajadas isoladas.
- [x] Diferenças direita-esquerda e baixo-cima geram MotorCommand; o SphereMotor mantém autoridade exclusiva sobre aceleração, amortecimento, velocidade e bordas.
- [x] Serviço Android conecta frames neurais ao decoder e avança o motor em seu loop de 30 Hz; pausa/estado não executável neutraliza e reinicia o decoder.
- [x] NeuralMotorDecoderTest cobre direção, limites, decaimento sem disparos, IDs desconhecidos, reset e entradas inválidas.
- [ ] Executar testes Gradle no Fedora e assembleDebug.
- [ ] Validar movimento contínuo e ausência de saltos/oscilações excessivas no Moto G06.

**Limites conhecidos:** os quatro grupos são uma codificação inicial por índice, não circuitos motores biologicamente validados. A atividade espontânea/recurrente pode produzir movimento exploratório, mas ainda não existe percepção espacial, navegação orientada a objetivos ou aprendizagem motora. STDP, homeostase e modulação por recompensa seguem desativadas no runtime Android.


#### Calibração do decoder após primeira execução no Fedora

A primeira bateria revelou saturação da saída com o ganho inicial 1.5: mesmo após cessarem os disparos, a taxa suavizada permanecia alta o bastante para manter tanh próxima de 1. O ganho padrão foi reduzido para 0.01 e o teste passou a exigir que a saída não sature imediatamente e caia de forma observável após uma janela sem disparos. Correção enviada; reexecução dos testes pelo mantenedor ainda pendente.


## Atualização — validação neural-motora e percepção espacial (2026-11-30)

A interface neural-motora está funcionalmente validada no Moto G06: o mantenedor confirmou os testes/build corrigidos e observou a Sphere mover-se lentamente na diagonal inferior direita, permanecendo depois parada durante a observação. RTF observado: 0,08×–0,11×. A causa do repouso e a diversidade comportamental continuam desconhecidas; não há evidência de navegação ou aprendizagem motora. Ver ADR-0018.

Foi adicionada a primeira implementação de percepção espacial:
- `SpatialPerceptionEncoder` em `:core:domain`, puro Kotlin;
- 12 canais sensoriais com oito neurônios cada (96 células): posição, velocidade e proximidade das quatro bordas;
- codificação populacional graduada por recrutamento de neurônios;
- serviço Android injeta um estímulo sensorial por frame, com duração proporcional aos passos neurais transcorridos;
- neurônios sensoriais são excluídos do readout motor direto, mas continuam integrados à topologia recorrente;
- a saída motora permanece decodificada a partir dos neurônios restantes.

A implementação usa 32 nA por célula recrutada como valor inicial experimental. Não há objetivo de navegação, política artificial ou recompensa. ADR-0019 registra a decisão.

**Validação da percepção espacial pendente:** testes focais, testes core, suíte Gradle, `assembleDebug` e observação funcional no Moto G06. Nenhum resultado de build/teste da nova etapa deve ser presumido até confirmação do mantenedor.


## Validação Fedora e observação inicial no Moto G06 — 2026-11-30

O mantenedor sincronizou a implementação e confirmou:
- `SpatialPerceptionEncoderTest` — `BUILD SUCCESSFUL`;
- `:core:domain:test :core:neural:test` — `BUILD SUCCESSFUL`;
- suíte completa `./gradlew test` — `BUILD SUCCESSFUL` (123 tarefas);
- `./gradlew assembleDebug` — `BUILD SUCCESSFUL`.

Após instalar a APK, a Sphere apareceu na posição central inicial — comportamento esperado porque o estado motor atual é transitório e ainda não é persistido entre recriações/atualizações da sessão. Durante aproximadamente dez minutos de observação, deslocou-se novamente na diagonal inferior direita e permaneceu naquele canto.

A observação confirma que o app inicia e mantém a execução com a camada de percepção espacial integrada, sem falha visível reportada. **Não comprova que os sinais sensoriais estejam alterando a atividade neural ou causando uma resposta de afastamento das bordas.** O padrão direcional anterior persistiu; não foi observada reação corretiva ao limite. A topologia recorrente aleatória não garante que as populações sensoriais tenham influência eficaz ou direcional sobre as populações motoras. Portanto, a etapa está validada em testes/build e smoke test no dispositivo, mas a eficácia comportamental da percepção espacial permanece não demonstrada.

O resultado indica que a próxima investigação deve instrumentar a cadeia sensorial: quantidade de neurônios recrutados por canal, estímulos efetivamente agendados, disparos das populações sensoriais e atividade das populações motoras. Não aumentar a corrente sensorial nem introduzir uma regra externa de desvio antes dessa observabilidade. O RTF desta observação não foi reportado nesta sessão; não inferir melhora ou regressão de desempenho.



## Instrumentação da percepção espacial e resposta motora — implementação adicionada (2026-11-30)

Foi adicionada uma camada de diagnóstico de baixo volume para investigar a repetição do movimento inferior direito:
- O encoder agora expõe o total recrutado e a contagem por canal sensorial, preservando encode() para o caminho normal.
- O decoder expõe contagens de spikes e taxas suavizadas por população motora (esquerda, direita, cima e baixo).
- Somente em builds DEBUG, o serviço agrega dados em janelas de aproximadamente dez segundos e publica um painel no app e uma linha Logcat SPATIAL_DIAG com recrutamento por canal, estímulos aceitos pelo ator, alvos neuronais, spikes sensoriais, spikes/taxas motoras, posição, velocidade e tick.
- Rejeições de estímulos são registradas; o coletor de frames continua ativo.
- A instrumentação detalhada não é executada em builds release. Nenhuma política de desvio, alteração de corrente (32 nA), topologia ou regra de aprendizagem foi adicionada.

ADR-0020 registra a decisão. **Validação Gradle e observação no Moto G06 pendentes.** A contagem de estímulos aceitos não prova aplicação efetiva da corrente; spikes sensoriais e atividade motora são campos independentes. Correlação não prova causalidade.


## Perfis de dinâmica recorrente — core validado e seleção Android experimental adicionada

- `NetworkDynamicsProfile` foi adicionado ao `:core:neural` com `BASELINE` (parâmetros históricos) e `COMBINED_DAMPING` (candidato derivado da bateria final).
- `Network200Factory.create(seed, profile, ...)` oferece seleção explícita; a API de baixo nível e o comportamento padrão anterior foram preservados.
- `NetworkDynamicsProfileTest` compara equivalência de configuração e executa protocolos determinísticos com duas seeds: pulso seguido por drive zero e drives de 0.5/1.25 Hz.
- O teste exige persistência saturada na baseline, extinção após a janela inicial no perfil combinado e atividade mensurável sem saturação nos dois níveis de drive.
- O mantenedor confirmou `NetworkDynamicsProfileTest`, testes core, suíte completa (123 tarefas) e `assembleDebug` com `BUILD SUCCESSFUL` em 2026-11-30.
- `NeuralSimulationService` seleciona temporariamente `COMBINED_DAMPING` para validação no Moto G06; a factory mantém `BASELINE` como padrão.
- STDP, homeostase, modulação por recompensa, corrente sensorial, decoder e política motora permanecem inalterados.
- A persistência de pesos é isolada por perfil: `BASELINE` preserva `learned-network-state.bin`; `COMBINED_DAMPING` usa `learned-network-state-combined-damping.bin`, evitando restauração cruzada entre fingerprints e preservando o estado baseline.
- O serviço registra o perfil selecionado no Logcat.
- Validação no Moto G06 pendente: confirmar perfil no Logcat, atividade sem saturação, resposta sensorial/motora e RTF. STDP, homeostase, recompensa, corrente sensorial, decoder e política motora permanecem inalterados. Ver ADR-0024.


## Diagnóstico ampliado de dinâmica neural — implementação adicionada (2026-11-30)

O painel DEBUG e `SPATIAL_DIAG` agora mostram o perfil efetivamente selecionado, taxa populacional média (spikes por neurônio por segundo), fração de neurônios >=450 Hz e classificação operacional de saturação (`SATURATED` >=50%; `ELEVATED` >=10%; `NOT_SATURATED` <10%). Os limiares são heurísticas de engenharia baseadas no teto aproximado de 500 Hz do período refratário de 2 ms, não validação biológica.

A entrada e a resposta sensorial são apresentadas separadamente: `NO_STIMULI` / `STIMULI_ACCEPTED` e `NO_SPIKES` / `SPIKES_OBSERVED`. As contagens por neurônio são temporárias e restritas às janelas DEBUG. Validação Gradle e build Android desta extensão pendentes do mantenedor.


## Experimento de causalidade sensório-motora — protocolo adicionado (2026-11-30)

O teste automatizado `SensorimotorCausalityExperimentTest` compara 30 seeds pareadas sob quatro condições (controle, estímulo POSITION_RIGHT, estímulo POSITION_LEFT e estímulo sensorial não direcional), com perfil COMBINED_DAMPING e drive espontâneo de 2 Hz. Mede taxas motoras pré/pós, balanços direcionais, atividade sensorial e atividade global. Gera `core/neural/build/reports/experiments/sensorimotor-causality.csv`, incluindo contrastes pareados e intervalos de confiança aproximados de 95%.

O protocolo não presume resposta direcional positiva e não altera parâmetros de runtime nem ativa plasticidade. Execução Gradle e análise do CSV ainda pendentes de confirmação pelo mantenedor. ADR-0025 e relatório experimental registram o desenho e suas limitações.

## Registro de decisão — nova arquitetura sensório-motora (2026-11-30)

As evidências consolidadas não sustentam aumentar corrente, densidade de conexões ou ativar plasticidade para compensar a ausência de resposta direcional. A etapa 1 introduz layout de papel explícito e decoder tipado. O núcleo associativo é reservado semanticamente, mas suas projeções ainda não estão organizadas; não descrever a etapa 1 como transmissão funcional resolvida.

Referências: ADR-0026, `docs/experiments/2026-11-30-integrated-sensorimotor-analysis-and-implementation-proposal.md` e `docs/ROADMAP.md`.


### Etapa 1 — código publicado; validação local pendente (2026-11-30)

Implementação adicionada na branch:
- `NetworkPopulationLayout.sphere500()` atribui 96 células sensoriais E, 28 E por cada saída motora, e 292 associativas (142 E / 150 I).
- `Network200Factory` aceita layout opcional, expõe IDs em ordem numérica estável e fornece IDs por papel; chamadas sem layout mantêm o comportamento legado.
- `NeuralMotorDecoder` agora exige `MotorNeuronPopulations`; IDs não associados a uma saída são ignorados.
- `NeuralSimulationService` constrói encoder e decoder pelo layout explícito.
- O serviço usa arquivos de pesos separados por perfil e versão de layout. Arquivos antigos não são apagados nem importados.
- Testes adicionados/atualizados em `NetworkPopulationLayoutTest` e `NeuralMotorDecoderTest`. A revisão final também adicionou asserções para a ordem estável dos 96 IDs sensoriais e a separação dos grupos motores (`0ba4baaa`, `cb39f28f`).

Commits principais da etapa:
- `7b01b290` — layout de populações.
- `bc81bb02` — integração do layout na fábrica.
- `39c6ffc1` — contrato explícito do decoder.
- `bd4438bd` e `1f67b8da` — cobertura dos novos contratos.
- `dcf2a731` — integração Android e persistência versionada.

**Validação Fedora confirmada pelo mantenedor em 2026-11-30:** `NetworkPopulationLayoutTest`, `NeuralMotorDecoderTest`, testes dos módulos core, suíte completa `./gradlew test` e `./gradlew assembleDebug` concluídos com `BUILD SUCCESSFUL`. A observação comportamental Android da arquitetura com papéis explícitos ainda não foi realizada. A conectividade aleatória foi substituída na etapa 2 pelo perfil associativo documentado em ADR-0027.


## Etapa 2 — topologia associativa sensório-motora publicada (2026-11-30)

Implementação na branch `feat/neural-plasticity-learning`:

- Novo `NetworkTopologyProfile`, independente do perfil de dinâmica, com `SPHERE_SENSORIMOTOR_V1`.
- `Network200Factory` cria três famílias de projeção: SENSORY → ASSOCIATIVE; recorrência ASSOCIATIVE → ASSOCIATIVE; ASSOCIATIVE → cada uma das quatro populações MOTOR.
- Probabilidades iniciais: sensorial→associativo 0,12; recorrência associativa E 0,06 e I 0,03.
- Fan-out associativo→motor estratificado por fonte: quatro alvos por saída para fontes E e dois por saída para fontes I. Cada fonte possui exatamente o mesmo fan-out para LEFT/RIGHT/UP/DOWN; os alvos são selecionados por seed.
- Nenhuma conexão sensorial→motor, motor→motor ou motor→associativo é criada nesta versão.
- O perfil topológico exige layout explícito; chamadas sem perfil preservam a conectividade legada.
- `NeuralSimulationService` seleciona a nova topologia e separa a persistência por perfil de dinâmica/topologia. Arquivos anteriores permanecem preservados.
- `NetworkTopologyProfileTest` verifica famílias de projeção, alcance sensorial ao núcleo, recorrência E/I, projeções às quatro saídas, simetria de fan-out/peso assinado, determinismo e exigência de layout.

ADR-0027 registra a decisão. Os parâmetros são hipóteses estruturais iniciais, não valores biologicamente validados. Não foi adicionada política direcional ou navegação programada. STDP, homeostase e modulação por recompensa permanecem desativadas.

**Validação Gradle/Fedora confirmada pelo mantenedor em 2026-11-30:** `NetworkTopologyProfileTest`, `:core:domain:test :core:neural:test`, `./gradlew test` e `./gradlew assembleDebug` passaram. Observação no Moto G06 e análise causal/multivariada por neurônio pertencem aos gates posteriores.


## Etapa 3 — codificação sensorial contínua implementada (2026-11-30)

- `SpatialPerceptionEncoder` agora usa acumuladores fracionários independentes por canal para codificação temporal por densidade de pulsos, evitando perda permanente de intensidades abaixo de 1/8.
- `SpatialSensoryEncoding.signalIntensityPerChannel` preserva as intensidades normalizadas contínuas; os contadores de recrutamento continuam disponíveis para diagnóstico.
- `SpatialPerceptionEncoder.reset()` reinicia o estado temporal do encoder.
- O serviço mantém a corrente sensorial de 32 nA e o contrato de estímulo atual; não houve alteração de topologia, dinâmica, decoder ou plasticidade.
- `SpatialPerceptionEncoderTest` inclui cobertura para velocidade 0,006, média temporal de recrutamento em 100 amostras, independência entre canais e reset.
- ADR-0028 documenta a decisão e limitações.

**Validação Fedora confirmada pelo mantenedor em 2026-11-30:** teste focal `SpatialPerceptionEncoderTest`, `:core:domain:test :core:neural:test`, `./gradlew test` e `./gradlew assembleDebug` passaram. A cadência real dos pulsos e a resposta neural continuam sendo avaliadas na etapa 4.


## Etapa 4 — investigação multivariada sensório-motora publicada (2026-11-30)

- Adicionado `SensorimotorMultivariateExperimentTest` em `:core:neural`, utilizando `SpatialPerceptionEncoder` real via dependência somente de teste em `:core:domain`.
- Cada cenário constrói a topologia/layout Sphere 500 reais e usa `COMBINED_DAMPING`, drive espontâneo de 2 Hz e estímulos sensoriais de 32 nA por passo.
- 12 seeds pareadas × cinco condições: repouso central, velocidade horizontal lenta ±0,006 e rápida ±0,21; 250 passos de aquecimento + 400 de coleta por cenário.
- Registra vetor de spikes de cada um dos 500 neurônios e métricas por população sensorial, associativa E/I e cada saída motora; calcula taxa máxima e fração próxima do teto.
- Classificação offline nearest-centroid com leave-one-seed-out, separada por grupo, para medir a separabilidade das cinco condições sem vazamento entre treino e teste. Chance nominal: 20%.
- Gera `sensorimotor-multivariate-summary.csv` e `sensorimotor-neuron-activity.csv` em `core/neural/build/reports/experiments/`.
- ADR-0029 documenta protocolo e limites. O classificador não participa do runtime e não define comportamento motor.

**Validação concluída pelo mantenedor em 2026-11-30:** teste focal, módulos core, suíte completa e `assembleDebug` passaram. Os resultados estão analisados em ADR-0029; a conclusão foi transmissão sensorial e associativa parcial, sem separação motora direcional útil. A auditoria causal compacta da próxima rodada está descrita em ADR-0030.


### Correção de compilação do experimento multivariado — 2026-11-30

A primeira execução local reportada pelo mantenedor falhou em `compileTestKotlin`: a renomeação dos campos de `Observation` para `recruitedNeuronSamples` e `targetSpikesOnStimulusSteps` não havia sido propagada a todas as referências nas asserções e na serialização CSV. As referências foram alinhadas aos nomes declarados, inclusive nos campos emitidos no resumo. O erro secundário do `assertTrue` era consequência da referência inexistente dentro da expressão booleana, não uma falha independente da API de asserção.

Correção publicada na branch `feat/neural-plasticity-learning`, commit `948edd13b1f6ce4cb6d86a50c24e6cd7056ac9d4`. A execução focal deve ser repetida pelo mantenedor. **Ainda não há resultado experimental nem confirmação de compilação após a correção.**


### Segunda correção de compilação do experimento multivariado — 2026-11-30

A segunda execução local falhou somente na sobrecarga de `assertTrue` com lambda final. A API de `kotlin.test` possui uma sobrecarga cujo primeiro parâmetro é uma mensagem e cujo segundo é um bloco; a forma anterior com mensagem em trailing lambda ficou ambígua para o compilador. A chamada foi reescrita com os dois argumentos posicionais: condição booleana seguida da mensagem `String`.

Correção publicada na branch `feat/neural-plasticity-learning`, commit `4ad2fde1d9d262988017e7c51ef1453cf1169dab`. Recompilação focal e execução experimental permanecem pendentes. Nenhum resultado experimental foi produzido ou presumido.


## Atualização de investigação e implementação — auditoria causal compacta (2026-11-30)

### Resultados da etapa multivariada (ADR-0029)

O mantenedor executou o teste focal, os testes dos módulos core, `./gradlew test` e `./gradlew assembleDebug`, com `BUILD SUCCESSFUL`. Uma primeira execução da suíte pareceu permanecer no teste experimental por aproximadamente 17 minutos e foi cancelada; as execuções seguintes concluíram, incluindo uma suíte em aproximadamente 1m29s e repetição completa com tarefas em cache.

Resultados principais em 12 seeds pareadas:
- taxas sensoriais médias: 2,08 Hz em repouso; 3,24 Hz em movimento lento; ~15,95 Hz em movimento rápido;
- taxas associativas médias: 1,73 Hz em repouso; 1,75–1,76 Hz em lento; 6,77–6,97 Hz em rápido;
- classificação LOSO de cinco condições: sensorial 100%; associativa E 41,7%; associativa I 40%; associativa total 38,3%; motor total 30%; saídas individuais 21,7–28,3%, contra chance nominal de 20%;
- taxa individual máxima 335 Hz e nenhuma célula acima do critério de 450 Hz.

A conclusão é transmissão sensorial e alteração associativa, principalmente sob estímulos rápidos, mas sem evidência de codificação motora direcional útil. A topologia atual impõe fan-out idêntico de cada fonte associativa para as quatro saídas. ADR-0029 registra métricas, interpretação e limites.

### Correção do recrutamento sensorial

A revisão do encoder revelou que o acumulador fracionário distribuía a quantidade de pulsos no tempo, mas `take(recruited)` selecionava sempre o prefixo do canal. Para sinais lentos, isso concentrava todos os pulsos na primeira célula; para intensidade 0,5, somente as quatro primeiras das oito células eram recrutadas.

Foi implementado um cursor circular independente por canal em `SpatialPerceptionEncoder`. O cursor avança pelo número de células recrutadas e é reiniciado por `reset()`. A quantidade média, a intensidade, a corrente sensorial e o contrato público permanecem inalterados. Foram adicionados testes de distribuição equilibrada em baixa intensidade e rotação em intensidade 0,5. **Validação local:** `SpatialPerceptionEncoderTest`, módulos core, suíte geral e `assembleDebug` passaram em 2026-11-30.

### Auditoria causal compacta publicada

Adicionado `SensorimotorTransmissionAuditTest` em `:core:neural`. O protocolo usa seis seeds, cinco condições, dois modos pareados (topologia intacta e ablação exclusiva de associativo→motor), 500 neurônios, drive espontâneo zero, 250 passos de aquecimento e 400 de registro. Usa o encoder real e corrente de 32 nA por um passo.

O teste verifica repouso silencioso, recrutamento lento, silêncio motor após ablação da única família de entrada motora, ausência de projeção sensorial direta para motor e simetria estrutural das quatro saídas. Gera quatro relatórios compactos: resumo por condição/modo, distribuição por população, auditoria estrutural e contrastes LEFT-input vs RIGHT-input pareados por seed/velocidade. ADR-0030 registra o protocolo, previsões estruturais e critérios de encerramento.

**Validação e resultados finais — 2026-11-30:** o mantenedor confirmou `SpatialPerceptionEncoderTest`, `SensorimotorTransmissionAuditTest`, `:core:domain:test :core:neural:test`, `./gradlew test` e `./gradlew assembleDebug`, todos com `BUILD SUCCESSFUL`. Os quatro CSVs foram versionados em `docs/experiments/data/sensorimotor-transmission-audit/` no commit `1108e93`.

A auditoria confirma recrutamento equilibrado dos oito neurônios do canal estimulado nas seis seeds; atividade associativa E/I em todas as seeds sob movimento rápido, mas não lento; e dependência causal da saída motora em relação às projeções associativo→motor (zero spikes motores em todas as condições abladas). Na topologia intacta, ocorreram 21 spikes motores nas 12 condições rápidas; quatro das seis seeds exibiram resposta. Nas quatro seeds responsivas, o contraste horizontal acompanhou o sentido do estímulo (LEFT→MOTOR_LEFT ou RIGHT→MOTOR_RIGHT), mas a resposta foi esparsa e houve coativação vertical em duas seeds. Isso é um indício direcional emergente, ainda insuficiente para declarar política motora funcional ou navegação aprendida.

A métrica de concentração do top 10% da população sensorial deve ser interpretada com cuidado: como apenas oito dos 96 neurônios sensoriais são estimulados por condição, os dez mais ativos englobam toda a atividade sensorial e produzem fração 1,0. A métrica por canal `recruited_top_neuron_fraction` mostra a distribuição equilibrada (0,125 em movimento rápido). ADR-0030 contém a análise completa.

**Estado:** auditoria encerrada; nenhuma outra varredura de parâmetros será aberta nesta etapa. A próxima trilha aprovada é avançar para plasticidade controlada e reversível, preservando a baseline topológica e exigindo avaliação comportamental antes de afirmar aprendizagem funcional. Não foram alterados pesos, topologia, perfil de dinâmica, decoder, corrente ou mecanismos de plasticidade do runtime nesta auditoria; a única alteração de produção foi a distribuição circular do recrutamento sensorial.


## Plasticidade — integração serializada de recompensa (2026-11-30)

A revisão do motor confirmou que STDP, homeostase, elegibilidade por recompensa e snapshots de pesos já estão implementados como mecanismos opcionais. Nesta rodada foi fechada a fronteira de concorrência da recompensa: SimulationScheduler.applyReward(RewardSignal) envia um comando ao actor, que aplica o sinal serializado com os ticks e retorna RewardApplicationResult.

A recompensa permanece estritamente avaliativa: não injeta corrente, não agenda estímulos e não avança o relógio neural. A operação é permitida em sessão idle/pausada/em execução; quando a configuração de recompensa não foi fornecida, o erro é devolvido ao chamador sem encerrar o actor.

**Testes adicionados, aguardando execução local:** aplicação positiva através do scheduler sem avanço de tick; erro explícito quando a plasticidade por recompensa está desabilitada, mantendo o actor operacional.

**Não ativado:** NeuralSimulationService continua sem StdpConfig, HomeostasisConfig ou RewardModulationConfig. Não há política automática de recompensa, mudança topológica, mudança de corrente sensorial, decoder ou comportamento motor. A integração de tarefa e a validação de aprendizagem comportamental permanecem futuras. ADR-0031 registra a decisão.


## Validação e correção da homeostase — 2026-11-30

O mantenedor confirmou no Fedora a aprovação de `SimulationSchedulerTest`, `RewardModulationTest`, `:core:domain:test :core:neural:test`, `./gradlew test` e `./gradlew assembleDebug` para a integração serializada de recompensa (ADR-0031).

Na revisão para a etapa seguinte, foi identificado que a homeostase anterior movia cada peso diretamente em direção ao limite mínimo ou máximo conforme o erro de frequência. Uma diferença persistente, mesmo pequena, podia conduzir à saturação. A regra foi substituída por escala multiplicativa exponencial, proporcional ao erro normalizado e ao intervalo decorrido, com clamp apenas nos limites de segurança configurados. Testes determinísticos agora verificam a atualização multiplicativa e a preservação da proporção entre conexões. A validação local desta correção está pendente (ADR-0032).

STDP, homeostase e recompensa continuam desativadas no `NeuralSimulationService`; esta alteração modifica apenas a regra opt-in no motor. Nenhuma política de recompensa ou comportamento de navegação foi introduzido.

## Plasticidade — validação da homeostase multiplicativa (2026-11-30)

O mantenedor confirmou no Fedora 44 a validação da correção registrada em ADR-0032. A primeira execução focal dos testes de `SpikingNeuralNetworkTest`, `RewardModulationTest` e `SimulationSchedulerTest` foi interrompida manualmente após aproximadamente 24 minutos; a repetição terminou com `BUILD SUCCESSFUL`. Uma execução intermediária dos módulos core também foi refeita após demora e concluiu com sucesso. Por fim, `:core:domain:test :core:neural:test`, `./gradlew test` (123 tarefas acionáveis, todas up-to-date na última execução) e `./gradlew assembleDebug` terminaram com `BUILD SUCCESSFUL`.

A correção multiplicativa está, portanto, validada localmente. A demora/interrupção das primeiras tentativas fica registrada como observação operacional, não como falha funcional reproduzida. A integração serializada de recompensa (ADR-0031) e a correção homeostática (ADR-0032) estão validadas no Fedora 44.

**Próxima etapa:** implementar um experimento controlado e reversível de plasticidade na configuração Sphere 500, comparando baseline sem aprendizagem com um único regime opt-in bem delimitado. Medir alterações e distribuição de pesos, atividade neural e estabilidade; manter o runtime Android sem STDP, homeostase ou recompensa até haver evidência suficiente. Evitar varreduras amplas de parâmetros e não declarar aprendizagem comportamental sem avaliação de tarefa.

## Plasticidade — sonda pareada de STDP publicada (2026-11-30)

Adicionado `SensorimotorStdpExperimentTest` para comparar, por seed e condição, a Sphere 500 sem plasticidade e com STDP excitatória opt-in. O protocolo mantém constantes `COMBINED_DAMPING`, `SPHERE_SENSORIMOTOR_V1`, encoder sensorial de produção, drive espontâneo de 2 Hz, corrente sensorial de 32 nA, 250 passos de aquecimento e 400 passos de registro. Usa seis seeds (93101–93106) e três condições (QUIET, FAST_RIGHT, FAST_LEFT). Homeostase e modulação por recompensa ficam desligadas para isolar STDP.

O teste gera `sensorimotor-stdp-summary.csv` (taxas por população e indicadores de estabilidade) e `sensorimotor-stdp-weights.csv` (mudanças agregadas por tipo de sinapse e projeção). As invariantes verificam que o controle não altera pesos e que a regra STDP atual não modifica sinapses inibitórias. Resultado nulo de mudança excitatória é permitido e será interpretado como evidência, não como falha fabricada.

**Resultado da execução focal (2026-11-30):** o mantenedor executou `SensorimotorStdpExperimentTest` com `BUILD SUCCESSFUL`. Foram produzidas 36 observações. Nas seis condições QUIET, a atividade por população foi idêntica entre baseline e STDP, embora ocorram pequenas alterações de peso devido ao drive espontâneo de 2 Hz — portanto, QUIET é ausência de estímulo sensorial, não silêncio neural. Nas 12 comparações rápidas, a taxa associativa caiu em todas: média de 10,32 Hz no baseline para 9,57 Hz com STDP (−0,75 Hz; cerca de −7,2%). A taxa sensorial ficou idêntica em cada par. O máximo individual foi 252,5 Hz e nenhum neurônio atingiu 450 Hz. Os pesos excitatórios mudaram; os inibitórios permaneceram intactos. As mudanças motoras são pequenas e não demonstram política direcional nem benefício comportamental.

**Estado da validação após a inclusão do experimento:** teste focal `SensorimotorStdpExperimentTest` validado; `./gradlew test` e `./gradlew assembleDebug` concluídos normalmente com `BUILD SUCCESSFUL` no Fedora 44. A execução combinada `./gradlew :core:domain:test :core:neural:test` foi posteriormente concluída com `BUILD SUCCESSFUL` no Fedora 44 em 2026-11-30, fechando o gate dos módulos core. O runtime Android permanece sem STDP, homeostase e recompensa habilitadas. ADR-0033 registra protocolo, resultados e limites de interpretação.


## Benchmark comportamental Target Reaching — fundação de domínio implementada (2026-11-30)

Foi adicionada a fundação headless do benchmark em :core:domain:

- TargetReachingTask / TargetReachingTaskConfig modelam episódio, raio do alvo, limite de passos, progresso geométrico, sucesso e timeout.
- TargetReachingStep separa recompensa de progresso e recompensa terminal; o valor combinado é limitado a [-1, 1].
- TargetDirectionEncoder converte o deslocamento relativo alvo−Sphere em quatro canais direcionais com pulse-density e recrutamento circular. Seu uso é exclusivo do benchmark e utiliza os quatro primeiros grupos sensoriais já alocados; o encoder de produção e o runtime Android não foram alterados.
- Testes unitários cobrem progresso positivo/negativo, sucesso terminal, timeout, reset, validação de episódio e ausência de recrutamento cruzado direcional.

A revisão do contrato sensorial mostrou que SpatialPerceptionEncoder não codifica um alvo arbitrário: seus canais POSITION representam posição em relação ao centro do habitat. O adaptador de alvo separado evita mascarar essa lacuna ou alterar o comportamento de produção.

**Estado:** fundação do ambiente e codificação direcional implementadas no repositório; validação Gradle local pendente. Ainda não existe harness neural ponta a ponta nem evidência de aprendizagem. A próxima entrega deve integrar estímulos, decoder motor, SphereMotor e RewardSignal em um teste determinístico com três condições pareadas (sem plasticidade, STDP sem recompensa, STDP com recompensa), treino separado de avaliação congelada e CSVs automáticos. ADR-0034 registra o protocolo e os limites. Nenhuma plasticidade foi ativada no serviço Android.


### Harness neural Target Reaching — implementado, validação pendente (2026-11-30)

Foi adicionado `TargetReachingBehaviorExperimentTest` em :core:neural. O harness fecha o ciclo TargetDirectionEncoder → ExternalStimulus → SNN → NeuralMotorDecoder → SphereMotor → TargetReachingTask → RewardSignal.

O protocolo compara CONTROL, STDP_ONLY e STDP_REWARD em três seeds e quatro direções cardinais. Cada condição treina em quatro episódios. O snapshot de pesos é exportado e restaurado em uma nova rede sem plasticidade para quatro episódios de avaliação; o teste verifica que os pesos não mudam durante avaliação. São gerados `target-reaching-episodes.csv` e `target-reaching-weights.csv` em `core/neural/build/reports/experiments/`.

O teste não exige que STDP_REWARD vença os controles: o objetivo é produzir evidência observável sem fabricar um resultado positivo. A execução focal, revisão dos CSVs e validação global ainda estão pendentes. O runtime Android continua inalterado e sem plasticidade habilitada. ADR-0034 descreve o protocolo.


## Target Reaching — execução analisada; resultado comportamental negativo (2026-12-01)

O mantenedor confirmou a execução de `./gradlew :core:neural:test --tests dev.snnsphere.neural.TargetReachingBehaviorExperimentTest` com `BUILD SUCCESSFUL` em 12 s. Os dois relatórios foram versionados em `docs/experiments/data/target-reaching/`.

**Protocolo:** 3 seeds × 3 condições (CONTROL, STDP_ONLY, STDP_REWARD) × 4 direções × 2 fases (treino/avaliação) = 72 episódios. Cada episódio terminou por timeout no passo 2.000. A avaliação usou snapshot de pesos restaurado em rede nova sem plasticidade e o teste confirmou pesos congelados.

| Fase | Condição | Sucesso | Distância final média | Percurso médio |
| --- | --- | ---: | ---: | ---: |
| Treino | CONTROL | 0/12 | 0,50110 | 0,01333 |
| Treino | STDP_ONLY | 0/12 | 0,50024 | 0,00582 |
| Treino | STDP_REWARD | 0/12 | 0,50054 | 0,00588 |
| Avaliação | CONTROL | 0/12 | 0,50110 | 0,01333 |
| Avaliação | STDP_ONLY | 0/12 | 0,49963 | 0,00466 |
| Avaliação | STDP_REWARD | 0/12 | 0,49970 | 0,00432 |

A distância inicial era 0,5 em todos os casos. A distância final permaneceu praticamente inalterada e o percurso foi muito pequeno; não houve alcance do alvo nem política motora funcional.

**Plasticidade:** STDP alterou 99,96% das sinapses excitatórias em média (delta médio −0,04401 nA); STDP + recompensa alterou 100% (delta médio −0,03918 nA). Sinapses inibitórias permaneceram intactas e o controle não alterou pesos. A recompensa reduziu modestamente a depressão média, mas não produziu benefício comportamental. Conclusão: plasticidade sináptica observável, aprendizagem funcional não demonstrada.

O resultado é compatível com a limitação estrutural já identificada: a topologia não preserva uma associação direcional explícita entre os canais sensoriais e as quatro saídas motoras, cujo fan-out associativo é simétrico. Isso é uma hipótese arquitetural consistente com as evidências, não uma causa isolada provada pelo benchmark. Ganho do decoder e dinâmica de disparo também não foram isolados.

**Decisão:** encerrar a rodada Target Reaching como resultado nulo; não fazer varredura de hiperparâmetros nem ativar plasticidade no runtime Android. Uma próxima proposta, se aprovada, deve ser arquitetural e delimitada: preservar informação direcional até as saídas motoras e validar separadamente a faixa dinâmica do decoder antes de repetir o benchmark. ADR-0034 registra os resultados. Apenas o teste focal foi executado nesta entrega; não declarar suíte global ou build Android revalidados.


## Investigação decoder–atuador — calibração isolada implementada (2026-12-01)

A inspeção estática da cadeia identificou parâmetros que precisam ser medidos em conjunto: o harness Target Reaching usa 28 neurônios por população motora, observações de 1 ms, smoothing de 50 ms e outputGain 0,01. O decoder normaliza spikes pelo tamanho da população e duração da janela; o SphereMotor aplica aceleração 1,4, velocidade máxima 0,42 e amortecimento 1,5 s⁻¹ por padrão. A implementação não mostra, por si só, erro dimensional; o comportamento sob eventos discretos requer calibração.

Foi adicionado `MotorActuationCalibrationTest` em `:core:domain`. O teste usa trens determinísticos e distribuídos de 0 a 80 Hz, conserva os parâmetros do benchmark e executa 2.000 passos de 1 ms através do decoder e SphereMotor. O CSV `motor-actuation-calibration.csv` registrará taxa suavizada, comando e deslocamento. Nenhum código de produção, topologia, peso ou configuração Android foi alterado.

**Próximo gate:** executar `./gradlew :core:domain:test --tests dev.snnsphere.domain.MotorActuationCalibrationTest`, examinar o CSV e comparar a faixa de deslocamento controlado com o Target Reaching. A execução ainda está pendente; não inferir resultado antes dos dados. ADR-0035 documenta protocolo e hipóteses.


### Correção da calibração decoder–atuador — compilação focal (2026-12-01)

A primeira execução local de `MotorActuationCalibrationTest` falhou na compilação Kotlin por uma chamada ambígua a `assertTrue`: a mensagem havia sido passada como lambda final, forma incompatível com a sobrecarga booleana usada. A chamada foi ajustada para passar a mensagem como segundo argumento explícito. Também foi corrigido o cabeçalho do CSV de `final_smoothed_rate_hz` para `mean_smoothed_rate_hz`, que corresponde à média calculada ao longo dos 2.000 passos. Nenhum código de produção ou parâmetro experimental foi alterado. **Estado:** correção publicada; repetir o teste focal e inspecionar o CSV continuam pendentes.


### Calibração decoder–atuador — resultado e diagnóstico neural seguinte (2026-12-01)

O mantenedor executou `./gradlew :core:domain:test --tests dev.snnsphere.domain.MotorActuationCalibrationTest` com `BUILD SUCCESSFUL`. A taxa suavizada acompanhou a taxa de entrada (0,4769 Hz medidos para 0,5 Hz solicitados; 9,7440 Hz para 10 Hz; 78,0115 Hz para 80 Hz). O atuador respondeu de forma monotônica: deslocamento em 2 s de 0,0060 a 0,5 Hz, 0,0122 a 1 Hz, 0,0614 a 5 Hz, 0,1226 a 10 Hz e 0,2430 a 20 Hz. A 40–80 Hz, alcançou o limite de posição. Entrada zero manteve o motor imóvel.

**Conclusão:** não há evidência de falha geral no decoder ou no SphereMotor. O baixo percurso do Target Reaching aponta agora para pouca atividade motora diferencial e/ou cancelamento entre populações oponentes; isso ainda não foi isolado. A comparação de deslocamentos é indicativa, não uma conversão direta entre percurso e taxa de disparo.

Para obter a evidência faltante, `TargetReachingBehaviorExperimentTest` foi instrumentado (somente em código de teste) para registrar contagens de spikes LEFT/RIGHT/UP/DOWN, comandos médios assinados e absolutos, e picos absolutos por episódio. **Próximo gate:** executar novamente o teste focal, examinar os campos adicionais em `target-reaching-episodes.csv` e só então decidir sobre transmissão/topologia direcional. Nenhuma alteração de produção, ganho, dinâmica, topologia ou pesos foi realizada nesta etapa. ADR-0035 registra os resultados e a decisão.



## Auditoria isolada de transmissão direcional — implementação publicada; validação local pendente (2026-12-01)

A análise dos 72 episódios de Target Reaching mostrou disparos em LEFT/RIGHT/UP/DOWN, mas comandos direcionais médios pequenos e sem alinhamento consistente com a direção do alvo entre seeds. A calibração isolada do decoder–atuador (ADR-0035) foi executada com sucesso e demonstrou resposta monotônica a taxas controladas. O próximo teste precisa remover a malha fechada para localizar a perda de seletividade direcional.

Foi implementado `DirectionalTransmissionIsolationTest` em `:core:neural`, sem alterações de produção. Cada combinação de seed e direção usa uma rede Sphere-500 nova (seis seeds × quatro direções = 24 condições), perfil `COMBINED_DAMPING`, topologia `SPHERE_SENSORIMOTOR_V1`, drive espontâneo zero e plasticidade desabilitada. Após 250 passos de aquecimento, a entrada de alvo relativa ao centro é mantida por 1.000 passos de 1 ms. O encoder aplica estímulos sensoriais de 32 nA por um passo em cada amostra. A posição virtual permanece fixa: não há SphereMotor, ambiente, recompensa nem feedback motor.

O CSV `directional-transmission-isolation.csv` registra taxas sensoriais, associativas excitatórias/inibitórias e motoras LEFT/RIGHT/UP/DOWN, balanços horizontais/verticais, comandos médios do decoder (smoothing 50 ms; outputGain 0,01) e total de spikes motores. As condições independentes evitam que estado residual de uma direção contamine a seguinte. O teste verifica integridade, finitude e quantidade de observações, sem impor que a hipótese direcional seja confirmada.

**Estado:** código e ADR-0036 publicados na branch `feat/neural-plasticity-learning`; teste focal ainda não executado pelo mantenedor. Nenhum parâmetro de produção, peso, topologia ou configuração Android foi alterado. Não afirmar compilação ou sucesso até a execução local.

**Próximo gate:** executar `./gradlew :core:neural:test --tests dev.snnsphere.neural.DirectionalTransmissionIsolationTest` e inspecionar `core/neural/build/reports/experiments/directional-transmission-isolation.csv`. Preservar o relatório em `docs/experiments/data/directional-transmission-isolation/`, analisar a consistência dos contrastes dentro de cada seed e encerrar com uma decisão arquitetural delimitada. Não iniciar varredura de hiperparâmetros.


### Auditoria isolada de transmissão direcional — execução e resultado (2026-12-01)

O mantenedor executou `DirectionalTransmissionIsolationTest` no Fedora com `BUILD SUCCESSFUL`. As 24 condições (seis seeds × quatro direções) foram geradas e analisadas. Houve 426 disparos motores no total, mas a saída não codificou direção de forma confiável: considerando o sinal do balanço no eixo esperado, 6/24 condições foram corretas, 7/24 opostas e 11/24 nulas. Por direção: RIGHT 1/4 corretas, LEFT 0/4, DOWN 3/4 e UP 2/4. A atividade foi muito dependente do seed (27 a 156 spikes motores por seed).

A taxa sensorial agregada foi idêntica (22,59375 Hz) nas quatro direções, o que é compatível com estímulos de mesma magnitude; o CSV agrega os 96 neurônios e não informa qual grupo sensorial de oito células foi recrutado. Da mesma forma, as taxas associativas E/I agregadas demonstram atividade, mas não revelam assinaturas direcionais no núcleo associativo. Assim, a auditoria demonstra ausência de seletividade direcional motora robusta sob estímulo isolado, mas não localiza causalmente a perda entre sensorial→associativo e associativo→motor.

**Conclusão e decisão:** a saída motora atual não preserva uma relação confiável com a direção do estímulo. O fan-out associativo simétrico permanece uma hipótese arquitetural plausível, não uma causa isolada comprovada. Encerrar esta auditoria e não iniciar varreduras de parâmetros. A próxima intervenção deve ser arquitetural e delimitada, preservando explicitamente a identidade direcional ao longo do caminho associativo até as populações motoras; validar a mudança contra esta linha de base. Nenhum código de produção foi alterado nesta auditoria.

O relatório deve ser preservado em `docs/experiments/data/directional-transmission-isolation/directional-transmission-isolation.csv` pelo mantenedor.


## Intervenção arquitetural — vias associativas direcionais V2 (2026-12-01)

Com base nos resultados da auditoria isolada (6/24 sinais corretos, 7 opostos, 11 nulos), foi implementada uma topologia experimental alternativa, mantendo a V1 como baseline imutável.

- NetworkPopulationLayout.sphere500Directional() distribui os mesmos 500 neurônios e a mesma composição E/I em quatro grupos associativos dedicados, cada um com células excitatórias e inibitórias.
- SPHERE_SENSORIMOTOR_DIRECTIONAL_V2 roteia os quatro primeiros grupos sensoriais de oito células para as vias LEFT/RIGHT/UP/DOWN correspondentes, restringe recorrência dentro de cada via e projeta cada via somente à respectiva saída motora.
- Os oito grupos sensoriais restantes continuam podendo alcançar as quatro vias; não há projeção sensorial→motor.
- Pesos, dinâmica COMBINED_DAMPING, decoder, smoothing, ganho, estímulos e seeds permanecem iguais aos da linha de base. Para compensar os conjuntos-alvo quatro vezes menores, a probabilidade efetiva de entrada/recorrência é multiplicada por quatro e o fan-out motor por fonte também é multiplicado por quatro; assim o grau esperado por fonte é mantido aproximadamente constante, mas concentrado no canal correspondente. Nenhuma plasticidade ou configuração do runtime Android foi ativada.
- Testes estruturais verificam isolamento de canais, recorrência local, correspondência associativo→motor e preservação do grau total de fan-out motor por fonte.
- DirectionalPathwayArchitectureExperimentTest compara V1 e V2 em 6 seeds × 4 direções, totalizando 48 condições independentes e pareadas. O CSV inclui atividade associativa por canal na V2 e contrastes motores.

**Estado:** implementação e documentação publicadas na branch feat/neural-plasticity-learning. Testes Gradle e experimento comparativo ainda aguardam execução local no Fedora. Não declarar eficácia antes de analisar o CSV.

**Limite de integração:** a associação dos quatro primeiros grupos com direções é válida para o adaptador experimental TargetDirectionEncoder. O SpatialPerceptionEncoder de produção possui doze canais semânticos próprios; por isso V2 permanece opt-in e não foi conectada ao serviço Android. Uma futura adoção exige mapeamento semântico explícito.

Ver ADR-0037. Próximo gate: executar os testes estruturais e o experimento comparativo focal; preservar o CSV em docs/experiments/data/directional-pathway-architecture/ e decidir com base na seletividade por seed, não no volume bruto de spikes.


## Vias associativas direcionais V2 — validação isolada concluída (2026-12-01)

O mantenedor executou no Fedora:
- NetworkPopulationLayoutTest e NetworkTopologyProfileTest — BUILD SUCCESSFUL;
- DirectionalPathwayArchitectureExperimentTest — BUILD SUCCESSFUL.

Comparação pareada: seis seeds × quatro direções × duas topologias (48 condições).

**V1:** 6/24 balanços motores corretos, 7/24 opostos e 11/24 nulos, conforme a auditoria anterior.

**V2:** 24/24 condições com balanço no sentido esperado; 0 opostas; 0 nulas. Em todas as condições, somente a população motora correspondente à direção estimulada disparou. A atividade associativa fora do canal correspondente foi zero em todas as 24 condições. Todos os casos V2 tiveram disparos motores.

A atividade associativa correspondente na V2 variou aproximadamente de 44,06 a 80,46 Hz. O total motor foi 3.957 spikes em V2, contra 426 na V1. A normalização de grau esperado não garante dinâmica populacional equivalente após particionar o núcleo; o aumento de atividade deve ser monitorado, não tratado como objetivo.

**Conclusão:** a arquitetura dedicada preserva e transmite os canais direcionais no protocolo isolado. Isso é resultado arquitetural, não aprendizagem emergente: a correspondência está explicitamente codificada nas projeções. O teste não incluiu plasticidade, drive espontâneo, motor físico, recompensa nem feedback ambiental.

**Decisão:** manter V1 como baseline e V2 opt-in. Não conectar V2 ao runtime Android ainda. Próximo gate é comparar V1 e V2 no Target Reaching em malha fechada, sem plasticidade, mantendo seeds e parâmetros iguais. Avaliar sucesso, distância final, caminho e estabilidade da atividade motora. Não fazer varredura de ganhos.

O CSV está em core/neural/build/reports/experiments/directional-pathway-architecture.csv; preservar em docs/experiments/data/directional-pathway-architecture/ no próximo commit do mantenedor. Ver ADR-0037.


## Próximo gate implementado — Target Reaching fechado V1 × V2 (2026-12-01)

Foi adicionado DirectionalTargetReachingComparisonTest. O teste compara a topologia compartilhada V1 e a topologia direcional V2 em 48 episódios (6 seeds × 4 direções × 2 topologias), sem plasticidade e com drive espontâneo zero. Cada episódio tem até 2.000 passos de 1 ms. Encoder TargetDirectionEncoder, decoder, smoothing (50 ms), outputGain (0,01), corrente sensorial (32 nA), dinâmica COMBINED_DAMPING e SphereMotor são iguais entre condições. A entrada sensorial recebe explicitamente os IDs da população SENSORY.

O relatório directional-target-reaching-comparison.csv registra sucesso, passos, distância final, comprimento de trajetória, disparos por população motora e comandos médios/esperados. Esse teste avalia se a transmissão direcional isolada se converte em movimento útil em malha fechada; não avalia aprendizagem.

**Estado:** teste e documentação publicados; compilação e execução Gradle aguardam validação do mantenedor. Comandos:

```bash
./gradlew :core:neural:test \
  --tests dev.snnsphere.neural.DirectionalTargetReachingComparisonTest

cat core/neural/build/reports/experiments/directional-target-reaching-comparison.csv
```


## Target Reaching fechado V1 × V2 — resultado e investigação ampliada (2026-12-01)

O mantenedor executou `DirectionalTargetReachingComparisonTest` com `BUILD SUCCESSFUL`: 48 episódios (6 seeds × 4 direções × V1/V2), sem plasticidade e drive espontâneo zero, com horizonte de 2.000 passos.

- V1: 0/24 sucessos; distância final média aproximadamente 0,500, sem progresso comportamental relevante.
- V2: 0/24 sucessos; distância final média 0,41173, progresso médio de 0,08827. Todos os 24 episódios produziram comando no eixo e sentido esperados, com atividade motora somente na população correspondente. Distância final mínima entre condições: 0,26457; máxima: 0,48710. O alvo tem raio 0,04.

A V2, portanto, converte a transmissão direcional em deslocamento coerente no loop fechado, mas não alcança o alvo. A variação entre seeds impede tratar a média como comportamento robusto. Não há evidência de aprendizagem.

**Hipótese investigativa:** o encoder experimental reduz a intensidade dos pulsos proporcionalmente ao offset restante; esse sinal pode enfraquecer perto do alvo até a saída motora deixar de sustentar o movimento antes do raio de sucesso. Variabilidade de intensidade entre seeds é hipótese secundária, ainda não causalmente isolada.

**Próximo teste:** o mesmo `DirectionalTargetReachingComparisonTest` foi ampliado para 10.000 passos, sem alterar os parâmetros comportamentais. O relatório mudou para `directional-target-reaching-extended.csv` e registra distância nos passos 2.000/5.000, distância mínima, recrutamento sensorial médio e comando ortogonal médio, além dos resultados finais e atividade motora. Execução local pendente.

**Trilha aprovada:** (1) concluir investigação de 10.000 passos e formular hipótese específica; (2) implementar uma única intervenção focal e testá-la contra a baseline; (3) somente após a validação da intervenção, ativar STDP e modulação por recompensa no benchmark V2 para testar aprendizagem, com avaliação separada e pesos congelados. Nenhuma dessas configurações será ativada no runtime Android nesta fase.


## Target Reaching — resultado de 10.000 passos e intervenção focal (2026-12-01)

O teste estendido executado pelo mantenedor terminou com BUILD SUCCESSFUL e 48 episódios. V1: 0/24 sucessos. V2: **6/24 sucessos (25%)**, entre 3.646 e 9.017 passos. Sucessos: 93102 DOWN/UP, 93103 DOWN, 93104 RIGHT/LEFT, 93105 UP. Distância final média V2 ≈0,1243 e mediana ≈0,0838. Nos casos sem sucesso, distância mínima = distância final, sem evidência de overshoot nos dados coletados. A V2 preservou comandos no eixo esperado, sem comando ortogonal médio.

A hipótese foi refinada: 2.000 passos eram insuficientes para parte dos episódios; a rede consegue alcançar o alvo sem plasticidade em algumas condições. A entrada sensorial proporcional ao offset cai abaixo de um neurônio esperado por passo quando o erro é pequeno, potencialmente contribuindo para quase-sucessos. Não explica necessariamente os episódios que terminam longe do alvo, nos quais variabilidade de resposta por seed/direção continua sendo hipótese. O CSV não contém séries temporais completas para causalidade conclusiva.

**Intervenção implementada, execução pendente:** `TargetDirectionEncoder` aceita `minimumActiveIntensity` (default 0.0, preserva comportamento existente). O benchmark compara V1, V2 baseline e V2 com piso mínimo `1/8` para canais ativos não nulos, equivalente a um neurônio esperado por passo. O novo relatório é `directional-target-reaching-intervention.csv`; horizonte 10.000, seeds/direções e demais parâmetros permanecem constantes. Avaliar sucesso, distância final, recrutamento sensorial e pureza direcional. STDP e recompensa continuam desativados.


## Target Reaching — intervenção sensorial concluída; gate de aprendizagem aberto (2026-12-01)

O mantenedor executou `DirectionalTargetReachingComparisonTest` com `BUILD SUCCESSFUL` e preservou `directional-target-reaching-intervention.csv` no repositório. Foram 72 episódios (6 seeds × 4 direções × V1/V2/V2 com piso sensorial), com 10.000 passos máximos e sem plasticidade.

A V1 obteve 0/24 sucessos; V2 original, 6/24; V2 com piso mínimo de intensidade sensorial 1/8, 7/24. Todos os seis sucessos anteriores foram mantidos e terminaram mais cedo (9 a 2.142 passos); houve um sucesso adicional em seed 93104 UP (8.930 passos). A seletividade direcional permaneceu intacta, sem comando ortogonal médio nem atividade motora fora da população correspondente. Os checkpoints em 2.000 e 5.000 passos não mudaram, indicando que o efeito aparece na aproximação final. O piso não resolve os episódios de baixa resposta/progresso insuficiente.

**Decisão:** aceitar o piso 1/8 como configuração fixa do benchmark V2, não como ajuste de produção. Não aumentar o piso nem executar varredura. A intervenção concluiu o gate comportamental e abre a etapa experimental de aprendizagem: comparar controle V2 sem plasticidade, V2 + STDP e V2 + STDP/recompensa, mantendo encoder/piso, topologia, dinâmica e parâmetros iguais. Cada condição terá treino e avaliação separados; avaliação em nova rede com pesos treinados restaurados e plasticidade desligada. Medir sucesso por seed/direção, progresso durante treino e avaliação, recompensa e alterações de pesos. Nenhuma ativação no runtime Android está autorizada por esse resultado.


## Aprendizagem Target Reaching — experimento implementado; execução pendente (2026-12-01)

Foi adicionado `DirectionalTargetReachingLearningExperimentTest` para comparar controle sem plasticidade, STDP isolada e STDP + recompensa na topologia V2, com piso sensorial 1/8 fixo. Protocolo pareado: seis seeds, quatro direções, quatro episódios de treino por condição e quatro episódios de avaliação após restauração dos pesos em uma rede nova sem plasticidade. Horizonte máximo de 10.000 passos; drive espontâneo zero.

O teste gera relatórios CSV de episódios (sucesso, passos, distância, caminho, recompensa, atividade e comandos motores) e de pesos (fração alterada e deltas por tipo sináptico). Verifica que o controle não altera pesos e que nenhuma condição altera pesos durante avaliação congelada. Total esperado: 144 episódios.

**Ainda não executado pelo mantenedor.** Comando focal:

```bash
./gradlew :core:neural:test \
  --tests dev.snnsphere.neural.DirectionalTargetReachingLearningExperimentTest
```

Após a execução, preservar os dois CSVs em `docs/experiments/data/directional-target-reaching-learning/` e analisar benefício em avaliação por seed/direção. Mudanças sinápticas isoladas não serão consideradas prova de aprendizagem. Nenhuma alteração foi feita no runtime Android.


## Aprendizagem Target Reaching — resultado negativo e encerramento (2026-12-01)

O mantenedor executou `DirectionalTargetReachingLearningExperimentTest` com `BUILD SUCCESSFUL`; os dois CSVs foram arquivados em `docs/experiments/data/directional-target-reaching-learning/`. O protocolo cobriu 144 episódios (seis seeds, três condições, quatro direções, treino e avaliação) e 36 registros de pesos.

Na avaliação com pesos congelados, CONTROL repetiu 7/24 sucessos e distância final média 0,12358. STDP_ONLY e STDP_REWARD tiveram 0/24 sucessos, distância final média 0,5 e caminho médio zero. Durante o treino, as duas condições plásticas também tiveram 0/24 sucessos, distância final média ≈0,4744 e caminho médio ≈0,0256; o controle teve 7/24 e caminho médio ≈0,3764.

STDP_ONLY alterou em média 50,87% das sinapses excitatórias (delta médio ≈−0,12490 nA; delta absoluto máximo 1,0 nA). STDP_REWARD alterou 51,34% (delta médio ≈−0,12462 nA; máximo ≈0,9973 nA). Sinapses inibitórias permaneceram inalteradas. A recompensa não produziu benefício comportamental mensurável nem diferença material em relação à STDP isolada. A avaliação restaurou os pesos em uma rede nova e confirmou que permaneceram congelados.

**Conclusão:** não houve aprendizagem comportamental; houve depressão excitatória ampla associada à supressão da saída motora. O resultado não permite localizar sozinho a causa na regra STDP, escala temporal ou interação com recompensa.

**Decisão:** encerrar esta rodada sem varredura de parâmetros ou nova intervenção no benchmark. Manter V2 + piso 1/8 como referência experimental sem plasticidade; não habilitar STDP, recompensa, homeostase ou V2 no runtime Android. Qualquer retomada deverá começar por auditoria mecanística isolada da regra de plasticidade e dos sinais de recompensa, com critérios explícitos de potenciação/depressão antes de novo teste comportamental.


## Auditoria mecanística de STDP e recompensa — protocolo implementado (2026-12-01)

Inspeção estática de SpikingNeuralNetwork, StdpConfig, RewardModulationConfig, RewardModulationTest, testes STDP existentes e TargetReachingTask identificou:

- STDP é pair-based aditiva all-to-all por rastros exponenciais. Os defaults têm A−=0,012 nA e A+=0,01 nA (assimetria depressiva de 20%); tau de ambos é 20 ms. A ordem de eventos e a chegada sináptica são consideradas, e os testes existentes já cobrem causalidade, anti-causalidade, atraso zero, limites e sinapses inibitórias inalteradas.
- Recompensa usa elegibilidade separada, também pair-based, e aplica delta = taxa × recompensa × elegibilidade. Ela não modula A+/A− nem a atualização STDP; os dois mecanismos são atualizadores independentes e aditivos sobre o mesmo peso. STDP_REWARD deve ser interpretado como coativação, não como STDP cujo ganho é modulado pela recompensa.
- A recompensa do Target Reaching deriva do progresso incremental de distância e é aplicada a cada passo. Para sinal ilustrativo 1e-4, taxa 0,01 nA e elegibilidade ~1, a atualização por aplicação é ~1e-6 nA, muito menor que um evento causal STDP típico (~0,01 nA). O CSV anterior não registrou o delta por chamada applyReward; portanto não permite atribuir quantitativamente o resultado retrospectivamente.

Foi adicionado PlasticityMechanismAuditTest, teste determinístico mínimo para verificar deltas previstos/observados em STDP causal, anti-causal, atraso zero, elegibilidade/recompensa positiva e negativa, sinal pequeno de progresso e composição aditiva STDP+recompensa. O teste escreve plasticity-mechanism-audit.csv. Execução no Fedora ainda pendente; nenhuma alteração de regra ou default foi feita.

**Decisão provisória:** inspeção não encontrou inversão algébrica evidente. As hipóteses mais fortes são o viés depressivo explícito dos defaults STDP e a escala pequena da recompensa incremental, que não modula diretamente a STDP. Não alterar parâmetros nem reexecutar Target Reaching até validar a auditoria isolada. Não habilitar STDP, recompensa ou homeostase no runtime Android. Ver ADR-0038.


## Auditoria mecanística STDP/recompensa — concluída (2026-12-01)

O mantenedor executou `PlasticityMechanismAuditTest` no Fedora com `BUILD SUCCESSFUL`. Os sete casos do CSV `plasticity-mechanism-audit.csv` confirmaram os deltas matematicamente esperados: STDP causal (+0,009512294245 nA), anticausal (−0,010858049016 nA), atraso zero (0), recompensa positiva/negativa com sinal correto, recompensa pequena de 1e-4 (delta ≈9,99e-7 nA) e composição STDP + recompensa aditiva. O erro entre valor previsto e observado ficou na ordem de 1e-13 nA ou menor.

**Conclusão:** não foi encontrado erro algébrico ou inversão de sinal nos mecanismos auditados. A configuração padrão STDP mantém viés depressivo explícito (A−=0,012 nA versus A+=0,01 nA). A recompensa atual usa elegibilidade separada e atua como segundo atualizador aditivo; não modula o ganho STDP. Um sinal incremental de progresso de 1e-4 produz atualização por aplicação cerca de quatro ordens de magnitude abaixo de um par STDP típico.

**Decisão:** auditoria fechada. Nenhum código de produção, default ou parâmetro foi alterado; sem nova execução Target Reaching ou varredura nesta rodada. A validação matemática local não explica integralmente a dinâmica acumulada na rede grande nem demonstra aprendizagem comportamental. STDP, recompensa e homeostase permanecem desativadas no runtime Android. ADR-0038 registra protocolo, dados, conclusão e limites.


## Auditoria causal STDP — protocolo original (ADR-0039)

A execução original de 1.000 passos foi concluída e analisada; seus resultados e limitações estão registrados na seção seguinte e no ADR-0039. A repetição determinística dos cronogramas estruturados entre seeds motivou a nova auditoria semeada ADR-0040.


## Auditoria causal STDP — resultado concluído (2026-12-01)

O StdpProjectionCausalityExperimentTest foi executado pelo mantenedor e seu CSV foi arquivado em docs/experiments/data/stdp-projection-causality/ (300 linhas). No microcircuito 4×4, all-to-all produziu potenciação líquida e nearest-neighbor depressão líquida, tanto com A−/A+=1,2 quanto com 1,0. Os pesos finais médios foram 2,7263/2,8837 nA e 2,1538/2,2115 nA, respectivamente. Nenhuma condição apresentou pesos no piso. O braço sem entrada estruturada e com drive espontâneo de 2 Hz mostrou deriva pequena (média final ≈2,5004 nA).

As seis seeds das condições estruturadas geram trajetórias determinísticas idênticas, pois não há drive espontâneo e os estímulos são fixos; não são seis réplicas independentes. O experimento demonstra sensibilidade ao modo de pareamento neste protocolo, mas não demonstra estado absorvente nem explica sozinho a supressão motora em Sphere-500/Target Reaching. ALL_TO_ALL permanece default; NEAREST_NEIGHBOR permanece opt-in experimental. Nenhuma alteração foi feita no runtime Android. Ver ADR-0039.


## Auditoria STDP com ordem temporal semeada — executada e analisada (2026-12-01)

O mantenedor executou os testes focais no Fedora e arquivou o CSV de 252 linhas em `docs/experiments/data/stdp-projection-causality/`. Foram seis seeds, 14 condições e checkpoints em 1.000, 3.000 e 5.000 passos. Os fingerprints confirmam seis cronogramas distintos por padrão e cronogramas idênticos entre condições pareadas da mesma seed/padrão.

No checkpoint final, ALL_TO_ALL terminou com pesos médios acima dos 2,5 nA iniciais nas sequências PRE_THEN_POST (4,293 nA com A−/A+=1,2; 4,880 nA com 1,0) e POST_THEN_PRE (3,126 e 4,101 nA). No padrão JITTERED_BALANCED, ALL_TO_ALL terminou em 2,083 nA com razão 1,2 e 2,828 nA com razão 1,0. NEAREST_NEIGHBOR terminou abaixo do inicial em todos os padrões: PRE_THEN_POST 0,968/1,228 nA; POST_THEN_PRE 0,584/0,903 nA; JITTERED_BALANCED 1,555/1,698 nA (razões 1,2/1,0). Nenhuma condição atingiu piso ou teto.

O controle sem plasticidade manteve exatamente todos os pesos em 2,5 nA. O controle sem estímulo estruturado e com drive espontâneo de 2 Hz terminou com média ≈2,4987 nA, indicando deriva pequena. As seeds tiveram baixa dispersão de pesos, embora os cronogramas fossem distintos; são variações de fase em simulação determinística, não réplicas independentes de ruído neural.

**Conclusão:** o modo de pareamento altera fortemente a trajetória de pesos neste microcircuito; A−/A+=1,0 reduz a depressão ou aumenta a potenciação em relação a 1,2. Entretanto, o teste ordenou pulsos de corrente externos, não os spikes efetivos. As taxas motoras frequentemente excederam 50 Hz, indicando spikes adicionais pela dinâmica sináptica, e os traços de 20 ms se sobrepõem ao ciclo de estímulo de 20 passos. Sem contagem e histogramas dos pares reais pré/pós, não é possível atribuir os sinais líquidos à ordem temporal pretendida.

**Decisão:** fechar ADR-0040 como executada, com resultado inconclusivo quanto ao isolamento causal da ordem temporal. Manter ALL_TO_ALL como default e NEAREST_NEIGHBOR opt-in; não declarar superioridade biológica, não alterar produção/runtime, não fazer varredura e não avançar para Sphere-500 com base neste resultado. Uma retomada deverá instrumentar chegadas pré e spikes pós efetivos por sinapse e contar pares LTP/LTD individuais. O resultado não demonstra aprendizagem nem explica sozinho a supressão motora no Target Reaching.

## ADR-0041 — auditoria dos pares STDP efetivos (executada e analisada — 2026-12-01)

Os testes focais passaram e o CSV de 36 condições foi arquivado. Todas as condições tiveram 20 chegadas pré, 20 spikes pós e zero spikes inesperados; fingerprints foram distintos entre seeds e pareados entre modos. A reconstrução pelo índice de passo reproduziu os pesos observados com resíduo da ordem de 1e-15 nA. A reconstrução por timestamps físicos divergiu, sobretudo nos padrões ordenados.

A inspeção confirmou que o atualizador agrupa eventos pelo índice do passo: chegada pré no início da integração e spike pós com timestamp no fim do intervalo são tratados como eventos do mesmo bin. Isso torna pares intra-passo neutros, embora exista uma separação física de um deltaTimeMs. A convenção é internamente consistente, mas perde ordenação subpasso; sua adequação biológica não foi estabelecida.

**Decisão:** fechar a auditoria sem alterar regras, defaults, traces ou parâmetros. Manter ALL_TO_ALL como default e NEAREST_NEIGHBOR opt-in. Avançar para a auditoria recorrente focal na Sphere-500 V2 descrita na ADR-0042. Target Reaching, varreduras e runtime Android continuam fora do escopo.

## ADR-0042 — auditoria recorrente Sphere-500 V2 executada e analisada (2026-12-01)

O teste focal passou no Fedora e os dois CSVs foram arquivados em docs/experiments/data/stdp-sphere500-recurrent-projection-audit/: 18 condições e 288 registros por sinapse. O controle sem plasticidade registrou 4.479 chegadas pré e 604 spikes pós na amostra, mantendo 96/96 pesos exatamente constantes. ALL_TO_ALL registrou 5.409 chegadas pré e 705 spikes pós; NEAREST_NEIGHBOR, 5.556 e 718, respectivamente.

Na amostra de 96 sinapses por modo (peso inicial 1,0 nA), ALL_TO_ALL teve delta médio +0,00868 nA (39 potenciadas, 43 deprimidas, 14 sem mudança); NEAREST_NEIGHBOR teve +0,01554 nA (73 potenciadas, 9 deprimidas, 14 sem mudança). ALL_TO_ALL foi positivo em 4/6 seeds e negativo em 2/6; NEAREST_NEIGHBOR foi positivo em 6/6. Ambos os modos plásticos tiveram maior atividade associativa/motora média que o controle, com taxa sensorial praticamente inalterada.

**Limitação decisiva:** a seleção das quatro primeiras sinapses por ID concentra as quatro conexões de cada canal no mesmo neurônio pré-sináptico em cinco seeds (e em dois neurônios no canal DOWN da seed 93106). Além disso, STDP foi ativada globalmente em todas as sinapses excitatórias; o observer apenas filtrou os registros, não restringiu a plasticidade às 16 conexões monitoradas. Assim, o resultado é exploratório e não identifica causalmente o efeito local da projeção associativo→motora, nem representa toda a população.

**Decisão:** fechar a auditoria sem alterar regras, parâmetros, topologia ou runtime Android, e sem reexecutar Target Reaching ou abrir varredura. Se houver retomada, propor um único protocolo corrigido com amostragem estratificada por múltiplos neurônios pré-sinápticos e plasticidade seletiva na projeção alvo, com controles pareados. ADR-0042 contém os dados, interpretação e limites.


## ADR-0043 — política Actor competitiva (2026-12-01)

Iniciada a implantação do item 1 da trilha Actor-Critic, mantendo V1/V2 como referências e sem alterar o runtime Android.

- Adicionado SensorimotorStateEncoder em :core:domain: quatro canais de erro relativo ao alvo e quatro canais de velocidade corporal, com acumuladores pulse-density independentes.
- Adicionado CompetitiveMotorDecoder: remove atividade comum, condiciona a competição à velocidade atual, exige evidência/margem mínimas e emite no máximo uma ação cardinal por passo (ou comando neutro).
- Adicionados testes unitários para codificação de erro/velocidade, reset, seleção competitiva, atividade comum e inibição de continuidade por velocidade.
- Adicionado SensorimotorActorPolicyExperimentTest: comparação pareada da política competitiva contra o decoder legado em V2, quatro seeds × quatro direções × duas políticas (32 episódios), sem plasticidade, drive espontâneo zero e horizonte de 10.000 passos.
- Relatório esperado: core/neural/build/reports/experiments/sensorimotor-actor-policy.csv.

**Limites explícitos:** os quatro grupos de erro usam as vias direcionais dedicadas existentes; os grupos de velocidade são contexto amplo na V2 atual, não vias dedicadas. A competição seleciona ações cardinais, não um vetor diagonal contínuo. Esta implementação é uma política/readout experimental, não aprendizagem sináptica.

**Validação:** testes e experimento ainda não foram executados pelo mantenedor após esta alteração. Não declarar sucesso comportamental nem ativar qualquer mecanismo no Android. ADR-0043 registra a decisão, alternativas e critérios de avaliação.


**Correção de integração após primeira execução local:** o mantenedor identificou falha de compilação em CompetitiveMotorDecoder: NeuralMotorDecoder.update retorna MotorCommand, enquanto as taxas/população observadas são expostas pela propriedade lastActivity. O decoder competitivo foi corrigido para consumir o retorno e ler lastActivity separadamente (commit ebafbb9). Os erros em cascata de inferência de tipos provinham desse contrato incorreto. A compilação e os testes focais precisam ser repetidos pelo mantenedor; não há ainda confirmação de BUILD SUCCESSFUL.


## Actor sensório-motor competitivo — validado (2026-12-01)

O mantenedor confirmou `BUILD SUCCESSFUL` nos testes `SensorimotorStateEncoderTest`, `CompetitiveMotorDecoderTest` e `SensorimotorActorPolicyExperimentTest`. No benchmark pareado (4 seeds × 4 direções; 16 episódios por política), LEGACY_OPPONENT obteve 2/16 sucessos (12,5%) e COMPETITIVE_VELOCITY 5/16 (31,25%). A política competitiva teve menor distância final média (0,11821 vs. 0,13833), venceu em distância em 12/16 pares, converteu três falhas em sucesso sem perder sucessos da baseline e apresentou menor média de spikes motores (1.012,81 vs. 1.124,25).

**Decisão:** congelar `SensorimotorStateEncoder` + `CompetitiveMotorDecoder` como baseline experimental do Actor. O resultado é uma melhoria inicial, não resolução do Target Reaching nem evidência de aprendizagem; taxa de sucesso ainda é 31,25% e há dependência de seed/direção. Encerrar esta rodada sem varredura adicional e avançar ao Critic TD, mantendo Actor/ambiente fixos. Validar primeiro valor e erro TD em testes controlados antes de integrar plasticidade. STDP, recompensa, homeostase e runtime Android continuam inalterados/desligados. Relatório: [resultados do Actor](experiments/2026-12-01-sensorimotor-actor-policy-results.md); decisão: [ADR-0043](adr/0043-competitive-sensorimotor-actor-policy.md).


## Critic TD(0) — primeira implementação (2026-12-01)

Implementado em `:core:domain` o `SensorimotorTdCritic`, com aproximação linear de valor sobre nove características derivadas de erro relativo ao alvo e velocidade normalizados. A atualização é semi-gradient TD(0): delta = reward + gamma × V(next) − V(current), com bootstrap zerado em transições terminais. Valor e pesos têm limites explícitos; pesos podem ser inspecionados por snapshot defensivo e restaurados ao zero por reset.

Foi adicionado `SensorimotorTdCriticTest` cobrindo baseline zero, terminal sem bootstrap, bootstrap descontado, sinais do erro TD, aprendizado de retorno terminal consistente, reset/snapshot e validação de entradas/configuração.

**Estado:** código e testes adicionados ao branch; execução local ainda pendente. Não declarar testes aprovados até confirmação do mantenedor. Critic não está conectado ao Actor, à SNN, ao scheduler, ao atuador ou ao runtime Android; nenhuma plasticidade ou atualização sináptica foi ativada. Próximo gate: executar o teste focal e revisar resultados antes de qualquer experimento integrado. Ver [ADR-0044](adr/0044-isolated-sensorimotor-td-critic.md).

## Critic TD(0) — validação unitária concluída e experimento de valor implementado (2026-12-01)

O mantenedor confirmou `BUILD SUCCESSFUL` tanto em `SensorimotorTdCriticTest` quanto na suíte completa `./gradlew :core:domain:test`. O Critic linear TD(0) permanece isolado, sem integração com Actor, SNN, atuador, plasticidade ou runtime.

Foi adicionado `SensorimotorTdCriticExperimentTest`: quatro trajetórias direcionais prescritas, 11 estados por trajetória, 120 episódios de treinamento por direção, alpha=0,05 e gamma=0,95. A avaliação compara valores previstos a retornos Monte Carlo e ao baseline zero, registrando MAE e valores próximo/distante do alvo em `core/domain/build/reports/experiments/sensorimotor-td-critic.csv`.

**Limite:** as trajetórias são sintéticas/prescritas e não são geradas pelo Actor nem pela SNN. Um resultado positivo valida aprendizagem de valor nesse protocolo, não aprendizagem comportamental nem generalização. Próximo gate: executar o experimento focal, analisar o CSV e, se aprovado, observar o Critic em episódios do Actor congelado sem influenciar ações ou sinapses. Ver [ADR-0045](adr/0045-controlled-td-critic-value-experiment.md) e [protocolo](experiments/2026-12-01-sensorimotor-td-critic-experiment.md).

### Correção de compilação do experimento TD (2026-12-01)

A primeira execução local de `SensorimotorTdCriticExperimentTest` falhou na compilação Kotlin devido à resolução ambígua da sobrecarga de `kotlin.test.assertTrue` com trailing lambda nas duas asserções finais. As asserções foram reescritas usando o parâmetro explícito `message` (commit f3c860f). A correção está publicada; a compilação e a execução do experimento ainda precisam ser repetidas pelo mantenedor.


## Critic TD(0) — experimento controlado executado e aprovado (2026-12-01)

O mantenedor executou SensorimotorTdCriticExperimentTest após a correção das asserções e confirmou BUILD SUCCESSFUL. O CSV com 44 estados (quatro trajetórias × 11 estados) foi produzido em core/domain/build/reports/experiments/sensorimotor-td-critic.csv. O MAE do Critic, calculado sobre o CSV, é aproximadamente 0,0010276; as estimativas são finitas, limitadas a [-1,1], inferiores em erro à baseline zero e crescentes em direção ao alvo.

**Conclusão delimitada:** o Critic aprende valores com precisão nesta distribuição sintética prescrita. Isso não demonstra generalização, aprendizagem comportamental, melhoria do Actor nem eficácia de plasticidade, pois as trajetórias não são geradas pela SNN/Actor.

**Próxima etapa aprovada:** integração estritamente observacional em episódios do Actor congelado. Registrar valores e erros TD por transição, sem permitir que o Critic influencie ações, recompensas do Actor ou pesos sinápticos. O arquivamento literal do CSV em docs/experiments/data ainda depende de cópia local pelo mantenedor. Ver [ADR-0045](adr/0045-controlled-td-critic-value-experiment.md) e [relatório](experiments/2026-12-01-sensorimotor-td-critic-experiment.md). 
## Integração observacional Actor-Critic — implementada; execução pendente (2026-12-01)

Foi adicionado SensorimotorTdCriticActorObservationExperimentTest em :core:neural. O experimento reutiliza o Actor competitivo congelado e a V2, em quatro seeds × quatro direções, com drive espontâneo e plasticidade desligados. Um Critic por seed aprende online a partir das recompensas reais, mas só é chamado depois que o Actor seleciona a ação e o motor/ambiente avançam. Os pesos sinápticos são comparados exatamente antes/depois de cada episódio.

Os relatórios registram transições (V(s), V(s'), recompensa, alvo/erro TD, terminalidade e retorno descontado) e métricas por episódio. A implementação e os protocolos estão em [ADR-0046](adr/0046-observational-td-critic-actor-integration.md) e [relatório](experiments/2026-12-01-sensorimotor-td-critic-actor-observation.md).

**Gate atual:** executar o teste focal no Fedora e compartilhar ambos os CSVs. Não habilitar STDP, recompensa moduladora, homeostase ou qualquer influência do Critic sobre a política/runtime Android.

## Neural Observatory 2D — validação local inicial da Etapa 1 (2026-12-03)

O mantenedor sincronizou a branch `feat/neural-observatory-2d` com `origin/feat/neural-observatory-2d` usando tracking local. O HEAD validado foi `2bdf101` (`docs: reconcile implementation status with stage 1 code`).

Resultados reportados pelo mantenedor no Fedora:

- `./gradlew :core:domain:test --tests dev.snnsphere.domain.NeuralStructureSnapshotTest` — **BUILD SUCCESSFUL**.
- `./gradlew :feature:neural:compileDebugKotlin :feature:entity:compileDebugKotlin :app:compileDebugKotlin` — **BUILD SUCCESSFUL**.
- `./gradlew :app:assembleDebug` — **BUILD SUCCESSFUL**.

Isso confirma o teste focal do contrato estrutural, a compilação Kotlin dos módulos de observatório/entidade/app e a geração do APK Debug. A evidência é o log de terminal fornecido pelo mantenedor em 2026-12-03; não foi executada CI remota.

**Estado do gate:** validação automatizada e build local inicial aprovados. A Etapa 1 permanece **parcialmente validada**, não concluída: inspeção visual da cena, navegação pan/zoom, seleção/legibilidade, estabilidade e medição de desempenho no Moto G06 ainda estão pendentes. Não inferir que a experiência no dispositivo foi validada apenas pelo sucesso do build.


## Revisão visual e de desempenho da Etapa 1 — Moto G06 (2026-12-03)

A primeira inspeção no dispositivo confirmou que a tela abre, apresenta a topologia Sphere-500 (500 neurônios/10.570 sinapses) e permite selecionar um neurônio em zoom próximo. Entretanto, em zoom distante as conexões sobrepostas prejudicam a leitura e o mantenedor relatou pan lento, especialmente em zoom baixo.

A inspeção de `NeuralObservatoryScreen.kt` identificou que o Canvas percorre todas as sinapses a cada desenho; o culling atual só descarta conexões quando ambos os endpoints estão fora da região visível. Não há LOD nem agregação por população. Isso é uma explicação plausível para o custo, ainda sem perfil objetivo de FPS/CPU/GPU.

**Decisão:** não avançar à Etapa 2. Revisar a Etapa 1 com LOD por escala, agregação fiel por população/polaridade em zoom distante, renderização individual progressiva em zoom próximo, pré-computação de índices/geometria e medição no Moto G06. O registro completo está em [revisão no dispositivo](implementation/2026-12-03-neural-observatory-stage-1-device-review.md).


## Revisão de desempenho e apresentação — implementação inicial (2026-12-03)

Foi publicada uma primeira revisão de `NeuralObservatoryScreen.kt` no commit `133d486fa0e01b227c3b4628a1c6839a4bef1b62`.

Mudanças:
- Pré-resolução de IDs de origem/destino para coordenadas e polaridade em uma cena memorizada por snapshot estrutural, fora do Canvas.
- Agregação da visão geral por população de origem, população de destino e polaridade, calculada exclusivamente a partir das sinapses reais.
- Três regimes de detalhe: visão geral agregada abaixo de 58% de zoom; amostra visual determinística de até 2.200 arestas na faixa intermediária; sinapses individuais no zoom a partir de 125%.
- Indicação textual explícita de quando a cena está agregada, amostrada ou exibindo sinapses individuais.
- Destaque visual das sinapses incidentes ao neurônio selecionado.
- Grade espacial discreta, contraste e hierarquia visual refinados.
- Detectores de gesto com chave estável para não reiniciar a cada atualização de pan/zoom.

Limites e integridade:
- A amostragem e agregação afetam apenas a representação gráfica. O snapshot estrutural, a topologia e os dados do motor não são alterados.
- Conexões agregadas representam contagens derivadas de arestas reais; não devem ser interpretadas como sinapses individuais.
- A implementação ainda precisa ser compilada e testada localmente, inspecionada no Moto G06 e perfilada. Não declarar desempenho resolvido antes dessas validações.
- A Etapa 2 continua bloqueada até a aceitação da Etapa 1.


## Correções de câmera e continuidade de seleção (2026-12-03)

Publicadas duas correções em `NeuralObservatoryScreen.kt`:

- Zoom ancorado ao centroide do gesto: a transformação calcula o ponto do mundo sob os dedos antes da escala e compensa a translação depois dela, evitando deriva lateral ao aproximar/afastar.
- Índice de adjacência por neurônio pré-computado a partir das sinapses reais.
- Ao selecionar um neurônio, suas sinapses incidentes passam a ignorar a amostragem intermediária e o culling ordinário; também são destacadas na visão geral agregada.
- Vizinhança conectada recebe margem espacial ampliada e maior destaque para permitir que nós próximos entrem na viewport gradualmente durante a exploração.
- A renderização continua limitada pelo recorte natural do Canvas; nenhum dado ou coordenada topológica é alterado.

Commits: `d7ece0d` (zoom ancorado e primeira preservação de caminhos) e `9524a55` (seleção também na visão geral e deduplicação de arestas).

**Validação pendente:** teste de compilação e APK após os commits, seguido de verificação no Moto G06. A correção matemática do zoom precisa ser confirmada por interação real; continuidade visual das sinapses selecionadas também requer teste em zoom baixo, intermediário e alto.


## Otimização do modo de detalhe em zoom alto (2026-12-03)

Após relato de regressão de fluidez com zoom-in, foi removido o percurso completo de todas as sinapses por frame no modo de detalhe.

A renderização em zoom alto agora visita as listas de adjacência dos neurônios atualmente visíveis, desenhando cada aresta uma única vez: pelo endpoint de origem quando ambos estão visíveis, ou pelo endpoint visível quando a origem está fora da viewport. As arestas do neurônio selecionado que têm ambos os endpoints fora da viewport continuam sendo desenhadas separadamente, preservando linhas que atravessam a área visível.

Também foi pré-computado, junto ao snapshot da cena, o conjunto de IDs conectados a cada neurônio. Isso remove o `flatMap`/construção de conjunto de vizinhos do caminho de desenho a cada frame.

Commits: `932ef1f` (renderização por adjacência visível) e `ee1b23c` (ajuste de compatibilidade Kotlin).

A topologia estrutural e as conexões individuais não foram alteradas. A alteração limita o trabalho por frame à vizinhança dos nós visíveis, mais as arestas selecionadas fora da viewport.

**Validação pendente:** compilação e APK locais, seguida de teste no Moto G06 em zoom alto com e sem neurônio selecionado. Ainda não há benchmark ou confirmação de desempenho pós-correção.


## Ajuste adicional de desempenho em zoom alto (2026-12-03)

Novo relato do mantenedor: a faixa de 120% a 350% ainda apresentava peso e atraso de pan. A inspeção encontrou dois custos que permaneciam no modo de detalhe:

- A margem de overscan era fixa em coordenadas do mundo (96/280 unidades em revisões anteriores), fazendo a área candidata crescer em pixels conforme o zoom aumentava.
- A renderização por adjacência ainda submetia segmentos longos ao Canvas mesmo quando seus limites estavam inteiramente fora da viewport, dependendo apenas do recorte do próprio Canvas.

Correção publicada no commit `450bfe4`:
- overscan agora é definido em pixels de tela e convertido por `1 / zoom`, mantendo constante a região extra em todos os níveis;
- segmentos são descartados antes de `drawLine` quando seu bounding box não cruza a viewport expandida por uma pequena tolerância também em pixels de tela;
- sinapses selecionadas que cruzam a viewport continuam elegíveis mesmo quando ambos os endpoints estão fora da área de overscan.

A topologia permanece inalterada. Esta é uma otimização geométrica conservadora: o teste de bounding box pode aceitar algum segmento que não cruza de fato a viewport, mas não descarta segmentos que a cruzam.

**Validação pendente:** compilar, gerar APK e testar pan em 120%, 200%, 275% e 350%, com e sem seleção, no Moto G06. Não há benchmark objetivo ainda.


## Neural Observatory — gravação e reprodução temporal (2026-12-03)

A proposta temporal foi aprovada e a primeira fatia do núcleo foi publicada na branch `feat/neural-observatory-2d`.

- Buffer rolling de 10.000 ms, amostragem de estado em intervalo-alvo de 20 ms, limite provisório de 512 snapshots e 50.000 spikes.
- Captura automática em RUNNING e congelamento em PAUSED/STOPPED.
- Spikes preservados como eventos discretos com tick e timestamp originais; descartes por capacidade contabilizados.
- Relógio independente de reprodução com busca, direção reversa e velocidades 0,1x, 0,25x, 0,5x e 1x.
- Implementação: `core/neural/src/main/kotlin/dev/snnsphere/neural/TemporalRecording.kt`.
- Testes adicionados em `TemporalRecordingTest.kt`; execução local ainda pendente de confirmação.
- A primeira execução integral relatada pelo mantenedor concluiu 129 testes com uma falha em `SensorimotorNaturalBeaconAssociativeMotorSelectiveAblationExperimentTest`, na asserção de atividade associativa-alvo. O teste temporal ainda precisa ser executado isoladamente para distinguir seu resultado.
- A dívida técnica de tremor da câmera e microengasgadas em zoom-out permanece adiada e não aceita.

Ver [proposta arquitetural](architecture/neural-observatory-temporal-recording-and-playback-proposal.md) e [registro do núcleo temporal](implementation/2026-12-03-neural-observatory-temporal-core.md).


## Neural Observatory — reprodução temporal e instrumentação sináptica (2026-12-03)

- Reprodução temporal, velocidades lentas e passo discreto validados por Sam no Moto G06.
- Instrumentação inicial de corrente sináptica publicada: observa a contribuição assinada realmente consumida no loop de integração, com buffer temporal independente e limite explícito de 50.000 eventos.
- Testes direcionados da nova instrumentação foram adicionados, mas ainda aguardam execução local; DTOs de domínio, integração visual e validação Android da corrente permanecem pendentes.
- Decisão e contrato: [ADR-0049](adr/0049-synaptic-current-application-observability.md) e [especificação temporal](architecture/neural-observatory-synaptic-current-recording.md).
- Evidências e histórico: [integração temporal do Neural Observatory](implementation/2026-12-03-neural-observatory-temporal-playback-integration.md).


## Neural Observatory — instrumentação de corrente sináptica: testes locais aprovados (2026-12-03)

Sam atualizou `feat/neural-observatory-2d` para `dcf6ac0` e confirmou no Fedora:
- `./gradlew :core:neural:test --tests dev.snnsphere.neural.SynapticCurrentObservationTest --tests dev.snnsphere.neural.TemporalRecordingTest` — **BUILD SUCCESSFUL** (48 s).
- `./gradlew :app:compileDebugKotlin` — **BUILD SUCCESSFUL** (8 s).

Os testes direcionados da instrumentação e a classe temporal passaram; a compilação Kotlin do app também. Isso não representa aprovação da suíte completa de `:core:neural:test`, nem validação no dispositivo. Próximo passo: integrar eventos de corrente aos DTOs de domínio, serviço, reprodução temporal e Canvas; só então compilar e validar no Moto G06.


## Neural Observatory — DTO, reprodução e overlay de corrente sináptica publicados (2026-12-03)

A instrumentação do core foi conectada à camada de domínio e à interface:
- DTO imutável de corrente sináptica com identidade da sinapse, origem/destino, polaridade, corrente aplicada assinada em nA, peso, atraso, tick e tempo.
- Projeção do buffer pelo serviço apenas nas fronteiras de lifecycle, preservando o contador de descarte.
- Seleção dos eventos reais entre a amostra de estado exibida e o cursor temporal, sem inferência de corrente a partir de spikes.
- Overlay por sinapse no Canvas, com intensidade relativa e cor excitatória/inibitória; seleção por toque e painel com metadados e última contribuição no intervalo.
- Testes de domínio adicionados para cronologia e consistência de polaridade/sinal.

**Status:** código publicado, mas testes, compilação e validação no Moto G06 desta integração ainda pendentes. O overlay representa eventos de contribuição observados no intervalo, não corrente contínua interpolada nem decaimento extrapolado. Não gerar APK até aprovação dos gates locais.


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


## Incidente de desempenho — instrumentação de corrente sináptica (2026-12-03)

A validação de dispositivo relatou queda do tempo real simulado de 0,25x–0,32x para 0,05x–0,06x após a integração de correntes, além de 16.228.523 eventos descartados com buffer de 50.000. A inspeção aponta criação de evento e callback sincronizado por contribuição não nula dentro do loop crítico de integração. A causa ainda precisa de confirmação A/B, mas a trilha de corrente está **sob investigação e não aceita**. Não ampliar o buffer como paliativo. Plano detalhado: [registro do incidente](implementation/2026-12-03-neural-observatory-synaptic-current-performance-regression.md).

## Diagnóstico temporário — bypass da captura de correntes (2026-12-03)

Publicado um controle explícito `SimulationSchedulerConfig.captureSynapticCurrents`. O serviço da aplicação está temporariamente com a opção desativada para o diagnóstico no dispositivo. A dinâmica sináptica permanece ligada; somente a produção/registro de eventos de observabilidade é ignorada. A gravação de estados e spikes continua ativa. Teste automatizado adicionado para proteger essa separação.

**Status:** código publicado; testes, compilação APK e comparação no Moto G06 pendentes. A opção não é uma correção definitiva da instrumentação; é um bypass diagnóstico. Ver [incidente de desempenho](implementation/2026-12-03-neural-observatory-synaptic-current-performance-regression.md).

## Resultado do diagnóstico de desempenho no Moto G06 — 2026-12-03

Sam validou o APK com captura de correntes desativada e observou o tempo real simulado recuperar-se para **0,25x–0,30x**, comparável à faixa anterior à instrumentação (**0,25x–0,32x**). Com a captura ativa, a faixa observada havia caído para **0,05x–0,06x**.

Esse resultado de dispositivo confirma fortemente que a produção/registro síncrono dos eventos de corrente era responsável pela regressão. A dinâmica sináptica permaneceu ativa; o bypass desativou apenas a observabilidade das contribuições. A captura continua temporariamente desativada. A trilha visual de correntes não está aceita e deverá ser redesenhada sem trabalho por contribuição no caminho crítico, com resolução e orçamento de retenção explícitos. A confirmação foi reportada por Sam; benchmark automatizado e A/B cronometrado ainda não existem. Ver [registro detalhado](implementation/2026-12-03-neural-observatory-synaptic-current-performance-regression.md).

## Instrumentação de corrente — redesenho compacto publicado (2026-12-03)

A coleta de correntes foi redesenhada para não criar objetos nem chamar o buffer por sinapse no loop crítico. O motor mantém arrays primitivos pré-alocados e registra somente um quadro compacto a cada 20 ticks (configurável). O buffer limita 512 quadros e 50.000 contribuições; os metadados de cada evento são materializados na publicação do histórico congelado. A aplicação voltou a habilitar captura usando esse caminho compacto. O bypass `captureSynapticCurrents=false` permanece para diagnóstico.

A trilha agora tem resolução amostrada (20 ticks por padrão), não captura integral de todos os ticks. Testes adicionados para fidelidade dos valores observados, intervalo e limites. **Validação local e Moto G06 pendentes**; a recuperação de desempenho ainda não foi demonstrada com a nova captura ativa.

## Correção de compilação do amostrador compacto (2026-12-03)

O primeiro teste após o pull falhou em `core:neural:compileKotlin` por incompatibilidade de interface: o scheduler esperava `SynapticCurrentSampleObserver`, mas o buffer só implementava o observador legado. Corrigido em `TemporalRecording.kt`; o buffer implementa agora ambos os contratos. Commit `9634524`. Testes e compilação ainda aguardam nova execução local.

## Neural Observatory — pulsos sinápticos de alto contraste (2026-12-03)

Após feedback de que o overlay anterior era discreto demais, a interface foi revisada para exibir halo luminoso, traço central e núcleo móvel em cada conexão com contribuição registrada. O núcleo percorre origem → destino com progresso calculado pelo cursor temporal e pelos timestamps reais das amostras; na reprodução reversa, recua. Ciano/âmbar distinguem polaridade, e a intensidade acompanha a magnitude observada.

Em zoom intermediário/de detalhe, os pulsos aparecem nas sinapses individuais visíveis/selecionadas. Em visão geral, as contribuições são agregadas por população de origem/destino e polaridade, sem sugerir que o agregado seja uma sinapse individual. Nenhuma dinâmica neural, scheduler ou evento gravado foi alterado.

Implementação e limites: [registro da revisão visual](implementation/2026-12-03-neural-observatory-synaptic-pulse-visualization.md).

**Gate atual:** implementação publicada; testes/compilação locais e validação visual no Moto G06 pendentes. Verificar legibilidade nos três níveis de zoom, reprodução direta/reversa, passo discreto e ausência de regressão de desempenho. A Etapa 2 permanece não aceita; tremor da câmera/microengasgadas em zoom-out seguem como dívida técnica deferida.


## Neural Observatory — validação local dos pulsos sinápticos (2026-12-03)

Sam atualizou localmente `feat/neural-observatory-2d` por fast-forward até `9a46867` e confirmou no Fedora:

- `./gradlew :core:domain:test --tests dev.snnsphere.domain.NeuralTemporalRecordingTest` — **BUILD SUCCESSFUL**, 1 s (4 tarefas up-to-date).
- `./gradlew :feature:neural:compileDebugKotlin :feature:entity:compileDebugKotlin :app:compileDebugKotlin` — **BUILD SUCCESSFUL**, 3 s (4 executadas, 56 up-to-date).

Os gates focais de domínio e compilação dos módulos neural/entity/app passaram. Não equivalem à validação visual nem à confirmação de desempenho no Moto G06. A evidência foi registrada em [validação dos pulsos sinápticos](implementation/2026-12-03-neural-observatory-synaptic-pulse-visualization.md).

**Próximo gate:** gerar/instalar APK Debug e validar no Moto G06 legibilidade em três escalas, reprodução direta/reversa, stepping, polaridade, seleção/inspeção e ausência de regressão de desempenho. A Etapa 2 continua não aceita; dívida técnica de tremor de câmera/microengasgadas em zoom-out permanece deferida.


### Neural Observatory — correção da visibilidade dos pulsos (2026-12-03)

Após Sam instalar o APK e relatar que não percebia os pulsos sinápticos, foi identificada e corrigida uma falha na seleção da janela temporal no stepping discreto: em fronteiras exatas de amostra, as correntes do intervalo recém-concluído eram excluídas. A correção seleciona eventos gravados do intervalo anterior ao cursor somente nessa fronteira, preservando a janela normal durante reprodução contínua. Commit: `6fd04dc`. Validação de compilação/APK e inspeção visual no Moto G06 ainda pendentes.


### Neural Observatory — pulso sináptico direcional (2026-12-03)

Após Sam reportar que o overlay instalado continuava parecendo estático, o Canvas foi revisado: o pulso anterior iluminava a aresta inteira, ocultando a percepção de deslocamento. O desenho agora separa a conexão estrutural discreta de um cometa localizado com núcleo de alto contraste, cauda curta e marcador de chegada. Commit: `7361f29`. A posição é derivada do timestamp gravado/cursor; os valores de corrente permanecem discretos e reais. Novo APK e validação visual no Moto G06 ainda pendentes.


## Auditoria estática da trilha de correntes — diagnóstico de resolução temporal (2026-12-03)

Após a captura do Moto G06 mostrar 42.280 correntes retidas globalmente, mas zero eventos no intervalo temporal exibido, foi realizada leitura estática do motor, recorder, scheduler, projeção de domínio, serviço, controles de playback e Canvas.

**Achado principal:** `SpikingNeuralNetwork.advanceStep` só captura correntes quando `tick % 20 == 0`. Cada quadro é uma fotografia instantânea de um único tick; não agrega as contribuições dos 19 ticks intermediários. Correntes transitórias que ocorram e decaiam entre amostras podem ser perdidas. O buffer também descarta quadros vazios, portanto a ausência de evento não diferencia intervalo sem atividade de atividade não observada. A janela de playback e o Canvas dependem de eventos presentes no intervalo, então aumentar brilho não resolve a ausência de dados.

A conversão recorder → DTO de domínio → controles → Canvas está conectada na inspeção estática; não foi identificada perda sistemática na projeção. O desenho do cometa é condicionado à existência de eventos no intervalo. O uso de `associateBy(synapseId)` conserva apenas um evento representativo por sinapse na janela, uma simplificação visual que deve ser documentada.

**Próxima correção recomendada:** agregar contribuições por sinapse ao longo de todos os ticks do intervalo usando buffers primitivos pré-alocados, retendo pelo menos o pico absoluto e o timestamp/tick em que ocorreu. Emitir um quadro compacto por janela, sem callbacks nem objetos por contribuição no hot path. Diferenciar explicitamente amostra instantânea e contribuição agregada no DTO e na UI. Adicionar teste determinístico para corrente transitória entre ticks de amostragem e teste de igualdade da dinâmica com captura ligada/desligada. Medir desempenho novamente no Moto G06.

Relatório completo: [auditoria estática da trilha de correntes](implementation/2026-12-03-neural-observatory-static-current-pipeline-audit.md).

**Estado:** auditoria estática concluída; nenhuma alteração de código, teste, compilação ou APK nesta auditoria. Etapa 2 continua não aceita. Não ampliar callbacks síncronos por contribuição nem alterar o scheduler sem proteger o desempenho já recuperado.


### Achado complementar da auditoria — duração visual em 1,0x (2026-12-03)

A inspeção de `NeuralObservatoryScreen` também encontrou que a elegibilidade do pulso é limitada pela duração do intervalo simulado entre amostras. Em 1,0x e intervalo de 20 ms, o pulso pode durar aproximadamente 20 ms de tempo de parede — pouco mais de um quadro a 60 Hz. Isso torna o deslocamento praticamente imperceptível mesmo quando existe evento. A apresentação deverá considerar a velocidade do playback ou impor uma duração visual mínima em tempo de parede, deixando explícito que a persistência visual não representa corrente física contínua.

Esse achado é independente da amostragem instantânea em 1 de cada 20 ticks. Ambos estão documentados no relatório de auditoria estática.


## Neural Observatory — correção da captura de correntes e persistência visual (2026-12-03)

Aplicadas correções na trilha de observabilidade, sem alterar a integração neural, os pesos, spikes, atrasos, estímulos ou decisões motoras.

**Captura compacta por janela:**
- Em vez de observar apenas o valor instantâneo em um tick a cada 20, o motor acompanha o pico absoluto por sinapse em todos os ticks da janela.
- Buffers primitivos pré-alocados preservam índice da sinapse, corrente assinada no pico, peso, tick e timestamp reais do pico.
- Uma sinapse entra uma única vez no lote por janela. Um callback compacto ocorre no limite configurado (20 ticks por padrão); janelas parciais são descarregadas ao pausar, parar, encerrar ou falhar a sessão. Não há callback nem objeto por contribuição individual.
- A agregação pendente é limpa no reset.
- A gravação materializa os eventos no snapshot e distingue picos agregados com `aggregationWindowEndTimeMs`. A UI exibe “Pico observado”, timestamp do pico e fim da janela.

**Playback e apresentação:**
- Pulsos têm duração mínima de 240 ms de tempo de parede na velocidade selecionada, representada no relógio simulado.
- Eventos permanecem elegíveis durante a janela visual, mesmo após o cursor avançar além da amostra de estado seguinte.
- Reprodução reversa seleciona eventos futuros e anima o pulso do destino para a origem.
- A permanência visual representa apenas a apresentação de um pico observado, não corrente contínua ou decaimento inferido.

**Teste adicionado:** `SynapticCurrentObservationTest.windowAggregationRetainsTransientPeakBetweenSamplingBoundaries`, cobrindo corrente transitória entre amostras, timestamp do pico e fim da janela agregada. Teste de igualdade da dinâmica com captura habilitada/desabilitada permanece existente.

Relatório: [auditoria e correções da trilha de correntes](implementation/2026-12-03-neural-observatory-static-current-pipeline-audit.md).

**Gate atual:** código e documentação publicados; testes, compilação dos módulos e APK ainda não executados após estas alterações. Exigir execução local de `:core:neural:test`, `:core:domain:test`, compilação Kotlin dos módulos neural/entity/app e geração do APK. Depois, validar no Moto G06 legibilidade em zoom de detalhe, playback a 1,0x e velocidades lentas, direção reversa e fator de tempo real. Etapa 2 continua não aceita.


**Ajuste de fronteiras de flush:** a publicação normal de snapshots não descarrega prematuramente a agregação. O lote completo é publicado no intervalo configurado (20 ticks por padrão); uma janela parcial só é descarregada em pausa, parada, shutdown ou falha, inclusive quando não há um lote de snapshot pendente. Isso preserva a cadência de retenção de aproximadamente 500 janelas em 10 segundos e evita duplicação por callbacks em cada tick.


### Diagnóstico JUnit — semântica dos ticks (2026-12-04)

A saída JUnit das duas falhas foi analisada. Os ticks reais dos picos eram `[1, 3, 5]`; a expectativa incorreta `[1, 2, 4]` confundia intervalo de amostragem com instante de integração. No cenário transitório, a origem só dispara após integrar até o limiar e a corrente chega ao destino no tick 4 (4 ms), dentro da janela encerrada em 5 ms. As duas expectativas foram corrigidas no teste; nenhum código de dinâmica ou instrumentação foi modificado. Commit de teste: `f66961b`.

**Validação local concluída em 2026-12-04 (evidência fornecida pelo desenvolvedor):**
- `:core:neural:test --tests dev.snnsphere.neural.SynapticCurrentObservationTest --tests dev.snnsphere.neural.TemporalRecordingTest` — `BUILD SUCCESSFUL`.
- `:core:domain:test --tests dev.snnsphere.domain.NeuralTemporalRecordingTest` — `BUILD SUCCESSFUL`.
- `:feature:neural:compileDebugKotlin :feature:entity:compileDebugKotlin :app:compileDebugKotlin` — `BUILD SUCCESSFUL`.
- `:app:assembleDebug` — `BUILD SUCCESSFUL`; APK debug gerado.

O gate de testes focados, compilação Kotlin e geração do APK está aprovado. Ainda falta instalar e validar o comportamento visual/temporal no Moto G06, inclusive pulsos em zoom de detalhe, reprodução normal/reversa e desempenho. A etapa 2 permanece não aceita até essa validação.


### Evidência Moto G06 — pulsos acumulados no fim da gravação (2026-12-04)

O usuário observou uma faixa ciano densa apenas perto do fim da gravação (cursor 4560/4569 ms, zoom 72%); ao retornar ao início, ela some. A análise estática identificou que a visão intermediária desenhava todos os eventos por sinapse da janela visual de 240 ms. Ao fim, muitos pulsos recentes ficam simultaneamente congelados quando o playback para. Isso explica o aglomerado visual sem implicar corrente contínua real. A leitura `0,00000 nA` era potencialmente arredondamento de corrente não nula; valores menores que `0,00001 nA` agora usam notação científica.

Correção publicada: seleção priorizada (sinapse/neurônio selecionado) e limite de 24 pulsos na visão intermediária e 80 no zoom de detalhe; overview mantém agregação por população. O recorte é calculado fora do Canvas. Validação local/compilação/APK e novo teste no Moto G06 ainda pendentes. A etapa 2 permanece não aceita.


### Observação Moto G06 — pulsos tardios e custo gráfico (2026-12-04)

O usuário confirmou pulsos visíveis, mas somente em poucos frames perto do fim (cursor 3980/4038 ms, zoom 25%). Fator de tempo real caiu de 0,22x–0,30x para 0,18x–0,22x. O painel selecionado mostrava `5,426e-49 nA`, evidenciando resíduos de decaimento sem relevância visual.

Correções publicadas para validação:
- Piso de observabilidade `1e-12 nA` aplicado exclusivamente à gravação compacta; não modifica correntes usadas pela dinâmica neural.
- Visão geral não calcula mais a lista ordenada de pulsos individuais que não utiliza.
- Agregação por população ignora resíduos abaixo do piso.

**Não validado ainda:** testes, compilação, APK e desempenho após as mudanças. Comparar fator de tempo real em condições equivalentes antes de declarar regressão resolvida. Etapa 2 continua não aceita.


### Prioridade atual — corrigir distribuição temporal das correntes (2026-12-04)

O usuário observou que, numa gravação de 3089 ms, os pulsos só aparecem a partir de aproximadamente 2680 ms. A prioridade é fazer o observatório funcionar corretamente; investigação de desempenho (0,18x–0,22x relatado) fica adiada.

Foi publicada instrumentação de diagnóstico no player que mostra quantidade de correntes no terço inicial, médio e final da gravação e quantidade selecionada na janela atual. A próxima execução no dispositivo deve distinguir falha de captura, seleção temporal e renderização. Ainda não declarar causa raiz nem corrigir relógio/scheduler/dinâmica sem evidência. Commit da instrumentação: `84c0231`.


### Correção do diagnóstico temporal (2026-12-04)

O indicador anterior exibia placeholders Kotlin literalmente porque a interpolação estava escapada (`\${...}`). Além disso, o histograma por terços é uma estatística da gravação inteira e, portanto, não muda com o cursor. Corrigido em `dcaef2f`: histograma global identificado como estático, contador cumulativo de correntes até o cursor e quantidade na janela visual atual passam a ser exibidos separadamente. Validação local e no dispositivo pendente.


### Correção de sintaxe do player temporal (2026-12-04)

A compilação do usuário identificou uma chamada `Text(` órfã introduzida no diagnóstico `dcaef2f`. Removida em `cc51b34`. A compilação de confirmação ainda está pendente; não marcar como validada até receber novo resultado.


## Neural Observatory — decisão por estatísticas sinápticas agregadas (2026-12-04)

Sam aprovou abandonar a tentativa de reproduzir individualmente todas as correntes. Nova arquitetura: estatísticas por sinapse em janelas de 1.000 ms simulados (contagem efetiva, excitatórias/inibitórias, média, mínimo e máximo da magnitude em nA), histórico inicial de 10 s e representação alegórica seletiva com orçamento inicial de 128 sinapses. Card de inspeção consulta a janela sob o cursor. Pulsos representam atividade agregada, não correntes individuais.

ADR: [0030 — Agregação estatística sináptica e visualização alegórica](adr/0030-synaptic-window-statistics-and-alegorical-visualization.md).

**Primeira fatia de implementação publicada:**
- `SynapticWindowStatistic` / `SynapticWindowStatistics`: modelos imutáveis de resumo por sinapse/janela.
- `SynapticWindowAccumulator`: acumulador de arrays primitivos para contar contribuições efetivamente observadas, separar polaridade e calcular média/mínimo/máximo sem alocação por contribuição.
- Testes unitários para agregação, polaridade, piso de observabilidade e reset.

Commits: `cf04e79` (modelo/agregador), `18d87fa` (testes), ADR commit `19140dc`.

**Importante — ainda incompleto:** o acumulador está isolado e ainda não foi conectado ao loop de integração, flush de 1 segundo, recorder temporal, projeção de domínio, player ou Canvas. A captura antiga continua ativa até a nova trilha estar integrada e validada. Não gerar APK nem declarar a arquitetura implementada nesta fase. Próximo passo: ligar o acumulador ao motor sem callback/objeto por contribuição, emitir resumo no limite de janela, persistir até 10 janelas e integrar card/overlay de até 128 sinapses.


### Integração inicial do acumulador sináptico (2026-12-04)

Avanço publicado em fatias:
- O loop de integração de `SpikingNeuralNetwork` agora entrega ao acumulador cada corrente não nula no mesmo ponto em que ela é somada à entrada do neurônio pós-sináptico. O acumulador aplica seu piso de observabilidade e separa a polaridade sem criar um evento por contribuição.
- O scheduler fornece o acumulador somente enquanto a captura está ativa e fecha janelas pelos limites do relógio simulado de 1.000 ms.
- Pausa e parada fecham também a janela parcial, preservando as estatísticas já coletadas.
- O recorder mantém os resumos por sinapse em buffer temporal limitado a 10 segundos e materializa os dados somente ao fechar uma janela/snapshot.
- O módulo domain e a projeção do app agora expõem as janelas e as métricas por identidade estável da sinapse.

Commits desta fatia: `ed6b176`, `88b370b`, `885086f`, `8871404`, `a0ddbae`, `b732037`, `0a9b67a`.

**Ainda incompleto e não validado:** player e Canvas ainda não consomem as estatísticas agregadas; a captura detalhada antiga continua no código; não foram executados testes, compilação nem APK após esta integração. Também faltam testes de integração para fronteiras temporais, pausa/retomada e equivalência A/B da dinâmica com observabilidade ligada/desligada. Não instalar APK nem considerar a Etapa 2 concluída nesta fase. Próxima fatia: testes do caminho motor→scheduler→recorder e integração do player/card/overlay alegórico com orçamento determinístico de 128 sinapses.


### Neural Observatory — player e Canvas conectados às estatísticas sinápticas (2026-12-04)

A reprodução temporal agora seleciona a janela estatística de 1.000 ms que contém o cursor. Na fronteira final da gravação, mantém a última janela concluída. O callback do player entrega a lista agregada e os limites temporais da janela à tela.

O Canvas deixou de usar os eventos amostrados de corrente para desenhar pulsos. A nova apresentação usa exclusivamente as estatísticas agregadas:
- Visão geral: agrega contagens por população de origem/destino e polaridade.
- Zoom intermediário/detalhe: representa até 128 sinapses ativas, ordenadas deterministicamente por contagem e identidade.
- Sinapse selecionada: tem prioridade e permanece no orçamento visual de 128.
- O movimento do marcador é explicitamente alegórico e deriva da posição do cursor dentro da janela; não reconstrói correntes individuais nem afirma propagação física.

O cartão de inspeção da sinapse selecionada apresenta, para a janela sob o cursor, contagem efetiva, contagens excitatória/inibitória e magnitudes média, mínima e máxima em nA. Sem estatística para a sinapse na janela, a interface informa ausência de contribuição efetiva.

Os eventos detalhados antigos permanecem no modelo de gravação por compatibilidade/diagnóstico, mas não alimentam mais a visualização do observatório.

**Validação pendente:** ainda não foram executados testes, compilação, APK nem inspeção no Moto G06 após a conexão do player/Canvas. Verificar seleção de janela no início, fronteiras de 1.000 ms e janela parcial final; seleção de sinapse fora do top 128; orçamento máximo; reprodução direta/reversa e ausência de atividade visual em janelas vazias. A Etapa 2 permanece não aceita.


**Refinamento da integração visual:** a interface de playback e o Canvas foram desacoplados também do DTO de eventos individuais antigos. A inspeção de neurônio agora resume as contribuições das sinapses incidentes a partir das estatísticas da janela selecionada. Os eventos legados permanecem apenas no recording para compatibilidade/diagnóstico; não são mais solicitados pelo player nem consumidos pela tela do observatório.


### Validação local do primeiro APK com estatísticas sinápticas (2026-12-04)

Evidência fornecida por Sam após atualizar a branch `feat/neural-observatory-2d` até `b566bf6`:

- `./gradlew :core:neural:test` — BUILD SUCCESSFUL (8m36s; 6 tarefas).
- `./gradlew :core:domain:test` — BUILD SUCCESSFUL (9s; 4 tarefas).
- `./gradlew :feature:neural:compileDebugKotlin :feature:entity:compileDebugKotlin :app:compileDebugKotlin` — BUILD SUCCESSFUL (10s; 60 tarefas).
- `./gradlew :app:assembleDebug` — BUILD SUCCESSFUL (5s; 103 tarefas).

**Conclusão:** testes indicados, compilação Kotlin e geração do APK Debug passaram no ambiente Fedora do usuário. Isso não comprova ainda o comportamento em execução no Moto G06. A Etapa 2 continua pendente de validação visual/funcional no dispositivo, incluindo distribuição temporal das janelas, métricas da sinapse selecionada, janelas sem atividade, reprodução reversa e fluidez sob o orçamento de 128 sinapses.


### Validação funcional no Moto G06 e refinamento visual (2026-12-04)

**Evidência fornecida pelo mantenedor:** após instalar o APK atualizado, Sam realizou uma gravação de aproximadamente 3 segundos. No dispositivo, observou animações de atividade sináptica durante a reprodução e, ao selecionar uma sinapse, o cartão exibiu as estatísticas da janela temporal. A captura de tela mostra a janela 2000–3000 ms, sinapse `syn-2684`, 198 contribuições (198 excitatórias, 0 inibitórias), média de magnitude 0,00017 nA, mínima 1,188e-12 nA e máxima 0,00330 nA. Isso confirma o caminho integrado de gravação → playback → overlay agregado → inspeção quantitativa no dispositivo.

**Limite da evidência:** esta é uma validação funcional parcial da Etapa 2. Ainda não comprova reprodução reversa, comportamento em janelas sem atividade, distribuição temporal em todas as janelas, seleção fora do top 128 nem fluidez/desempenho. A Etapa 2 permanece em validação, não aceita formalmente.

**Feedback visual observado:** os marcadores parecem excessivamente grandes/brilhantes e a seleção concentrada por maior contagem produz hotspots espaciais. Alguns marcadores podem parecer soltos quando o segmento cruza a viewport, mas ambos os neurônios estão fora da seleção visível e a conexão estrutural não é desenhada naquele enquadramento.

**Refinamento publicado para validação:**
- Reduzir o marcador a um ponto pequeno com cauda curta e halo discreto, removendo o grande núcleo branco e o anel de chegada.
- Substituir o ranking global das 128 sinapses por seleção determinística com cobertura espacial em células, preservando um slot prioritário para a sinapse inspecionada.
- Não renderizar atividade quando ambos os extremos da sinapse estão fora do conjunto de nós visíveis/selecionados; desenhar um traço estrutural sutil sob cada marcador para reforçar a ligação à conexão real.
- A semântica permanece alegórica: atividade agregada por sinapse/janela, sem reconstrução de correntes individuais.

Código publicado em `b6851b1` e `4dfcfcb`. Testes, compilação e APK após o refinamento visual ainda pendentes. Não considerar o refinamento validado no dispositivo até nova inspeção do mantenedor.
