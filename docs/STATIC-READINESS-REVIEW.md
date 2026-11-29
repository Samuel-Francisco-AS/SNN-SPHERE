# Revisão estática de prontidão — Fedora, APK e Moto G06

- Data: 2026-11-29
- Branch analisada: `feat/neural-core-foundation`
- Commit analisado: `677e13bdc229ef872a8aee7926d37b548aae6673`
- PR: [#1](https://github.com/Samuel-Francisco-AS/SNN-SPHERE/pull/1), aberto e Draft
- Método: leitura estática dos arquivos versionados e inspeção das APIs declaradas pelo SceneView 4.18.0.
- **Não foram executados** Gradle, testes, compilação, benchmarks, instalação, validação física ou GitHub Actions.

## Parecer

**Ainda não está pronto para iniciar a sequência completa de validação como está.** A estrutura do projeto e as dependências principais estão presentes, e há uma base razoável para iniciar a preparação do Fedora. Porém, há correções de configuração e de integração do renderer que devem anteceder o primeiro build. Além disso, existem lacunas conhecidas na cobertura de testes e no ciclo de vida do scheduler.

## Achados que devem ser resolvidos antes do primeiro build

### 1. Gradle Wrapper ausente — prioridade alta

O repositório não contém `gradlew`, `gradlew.bat` nem `gradle/wrapper/gradle-wrapper.properties`/JAR. O workflow manual usa Gradle 8.14 instalado pela action, mas o checkout local não tem uma versão do Gradle fixada e reproduzível.

**Ação recomendada:** adicionar o Gradle Wrapper fixado em Gradle 8.14, revisar os arquivos gerados e usar `./gradlew` em toda a documentação e validação local. Não executar o wrapper nesta etapa.

### 2. Câmera do SceneView sem posicionamento explícito — prioridade alta

Em `SphereFace.kt`, o renderer define `cameraManipulator = null`, mas não fornece `cameraNode` configurado. SceneView cria a câmera padrão por `rememberCameraNode(engine)`; o código não define posição nem orientação para enquadrar a esfera. O conteúdo é centrado automaticamente, mas centralizar a geometria não equivale a posicionar a câmera.

**Risco:** a câmera pode permanecer na origem da cena, sem enquadrar a estrutura, tornando o primeiro resultado visual incorreto ou invisível.

**Ação recomendada:** criar a câmera explicitamente, posicioná-la no eixo frontal a uma distância adequada e orientá-la para a origem; fornecer esse `cameraNode` ao `SceneView`. Confirmar o enquadramento no dispositivo na etapa física.

### 3. Toolchain JVM inconsistente — prioridade alta

`core/neural/build.gradle.kts` e `core/domain/build.gradle.kts` declaram `jvmToolchain(21)`. Os módulos Android declaram compatibilidade Java e Kotlin em JVM 17. Já ADR-0011 e a arquitetura descrevem JVM 17 como referência. O workflow também usa JDK 21.

**Risco:** a documentação não descreve o JDK necessário e os módulos JVM podem produzir bytecode diferente dos módulos Android. A compatibilidade desse bytecode no pipeline D8/R8 precisa ser intencional, não presumida.

**Ação recomendada:** alinhar os módulos Kotlin/JVM à versão de bytecode 17, se não houver requisito real por Java 21, ou formalizar Java 21 como toolchain e verificar explicitamente a compatibilidade Android. A opção mais conservadora para esta arquitetura é manter bytecode JVM 17 e usar JDK 17/21 apenas conforme exigido pelo Gradle/AGP.

## Achados importantes antes de considerar a validação concluída

### 4. Cobertura automatizada incompleta

A árvore contém 18 testes unitários: 8 de LIF, 6 de rede e 4 de sinapse. Não há testes para `Network200Factory`, `SpontaneousActivityGenerator`, `ExternalStimulus`, `SimulationScheduler`, backpressure, integração Android, estado de UI ou renderer. Também não há diretório `androidTest`.

Os testes existentes ainda não foram executados. A primeira etapa no Fedora poderá revelar falhas, mas não cobrirá sozinha todos os riscos de runtime.

**Ação recomendada:** antes ou durante o ciclo final, acrescentar testes para scheduler (start/pause/resume/stop/failure/close), estímulos e topologia reproduzível. Planejar ao menos uma verificação instrumentada da Activity e do ciclo de vida do SceneView.

### 5. Encerramento do scheduler não libera o actor

O botão de encerramento chega a `SimulationScheduler.stop()`, mas o actor permanece vivo aguardando comandos. `SimulationScheduler.close()` existe, porém não é chamado pelo controlador Android nem pelo `SimulationHostViewModel`.

**Risco:** depois de encerrar a sessão, a coroutine do actor permanece ativa enquanto o ViewModel existir.

**Ação recomendada:** definir um proprietário explícito do fechamento e chamar `close()` ao encerrar definitivamente a sessão ou no `onCleared()` do ViewModel. Preservar a distinção entre pausa, stop terminal e liberação de recursos.

### 6. Política de execução ao colocar o app em segundo plano

O scheduler usa `viewModelScope`, que sobrevive ao `onStop` da Activity. Portanto, a simulação pode continuar consumindo CPU enquanto o app está em segundo plano, embora o escopo de produto descreva execução durante a sessão ativa do aplicativo.

**Ação recomendada:** decidir se a sessão deve pausar ao perder foreground ou continuar explicitamente. Para a primeira validação no Moto G06, observar bateria, temperatura e comportamento ao alternar entre foreground/background.

### 7. Renderer ainda exige validação de recursos e custo

O renderer cria geometria procedural para 42 nódulos, 84 conexões, olhos, boca e partículas móveis. A estrutura é limitada, mas cada elemento usa geometria própria. A atualização animada do Compose pode recompor a árvore da cena. Não há medição de CPU/GPU, memória, fluidez, temperatura ou tamanho do APK.

O manifesto declara OpenGL ES 3.0 como requisito obrigatório. A compatibilidade efetiva do Moto G06 precisa ser confirmada no próprio aparelho.

**Ação recomendada:** manter a primeira execução física curta e monitorada; avaliar custo do renderer e, se necessário, consolidar geometrias ou reduzir tesselação/qualidade.

## Inconsistências documentais encontradas

- `README.md` ainda descreve a Activity como uma entidade ilustrada em Canvas e diz que o renderer 3D está pendente, contradizendo o código e ADR-0011.
- `docs/IMPLEMENTATION-STATUS.md` ainda lista a seleção do renderer como próxima etapa, embora ADR-0011 já a tenha aceitado.
- `docs/DEVELOPMENT.md` contém os caracteres literais `\\n` no item da dependência SceneView e ainda orienta comandos com `gradle` sem Wrapper.
- ADR-0004 foi marcado como substituído, mas conserva trechos que descrevem SceneView como candidato e o protótipo como trabalho futuro.
- ADR-0011/arquitetura dizem JVM 17, enquanto os módulos core declaram toolchain 21.

Esses pontos não são todos bloqueios de compilação, mas precisam ser reconciliados para que a documentação represente o estado real.

## Itens já presentes

- Módulos Gradle e Version Catalog estão versionados.
- AGP 8.13.2, Kotlin 2.2.20, Compose BOM, Lifecycle, Coroutines e SceneView 4.18.0 estão declarados.
- Os módulos Android usam compileSdk 36, minSdk 26 e targetSdk 36.
- Manifesto declara OpenGL ES 3.0.
- O motor neural permanece em Kotlin/JVM, separado da UI.
- O PR #1 permanece aberto e Draft; não foi integrado à `main`.
- `.github/workflows/neural-core.yml` está configurado somente para `workflow_dispatch`; nenhum workflow foi acionado.

## Sequência recomendada

1. Resolver Wrapper, alinhamento de bytecode/JDK e câmera explícita.
2. Corrigir as inconsistências documentais e os pontos de ciclo de vida identificados.
3. Preparar o Fedora com JDK, Android SDK/Platform 36 e Gradle por meio do Wrapper.
4. No gate final autorizado, executar primeiro os testes JVM existentes e novos, registrando resultados.
5. Compilar o APK e revisar warnings, empacotamento, ABIs e tamanho.
6. Instalar no Moto G06; validar inicialização, renderer, controles, pause/resume/stop, foreground/background, estabilidade, temperatura e consumo.
7. Registrar evidências e resultados, corrigir problemas e repetir os gates afetados.

## Limites desta revisão

Esta revisão não é prova de compilação nem de funcionamento. A ausência de erros identificados por leitura estática não substitui compilador Kotlin, Gradle, testes automatizados ou execução em hardware. Nenhuma dessas validações foi realizada nesta auditoria.


---

## Atualização após correções estruturais — 2026-11-29

A revisão acima é um registro histórico do estado no commit analisado. As seguintes correções foram posteriormente aplicadas na mesma branch, sem executar Gradle, testes, build, benchmark, instalação, validação física ou Actions:

- **Gradle Wrapper:** adicionados os scripts oficiais POSIX/Windows, o JAR oficial correspondente ao Gradle 8.14 e `gradle-wrapper.properties` apontando para a distribuição 8.14. A primeira execução ainda precisa ser validada no Fedora.
- **Toolchain:** `:core:neural` e `:core:domain` passaram a declarar `jvmToolchain(17)`, alinhando o bytecode do core aos módulos Android. O JDK de execução do Gradle/AGP continua sendo uma questão distinta.
- **Câmera:** `SphereFace` passou a fornecer uma câmera explícita, posicionada em Z=3 e orientada para a origem. O enquadramento visual permanece sem confirmação em dispositivo.
- **Runtime Android:** a propriedade do scheduler saiu do `viewModelScope` e passou para `NeuralSimulationService`, com `CoroutineScope` próprio, Binder para a Activity, promoção a foreground somente após Start, notificação persistente e ação de encerramento. Um `PARTIAL_WAKE_LOCK` é mantido apenas no estado RUNNING e liberado em pausa, stop, falha ou destruição. O actor é fechado no stop explícito. O serviço usa `START_NOT_STICKY`: se o Android matar o processo, a sessão em memória termina e não é restaurada.
- **Política Android:** foi declarado o tipo de serviço `specialUse` para computação neural contínua iniciada pelo usuário. Antes de distribuição pela Google Play, será necessário revisar os requisitos de declaração, elegibilidade e aprovação desse tipo de serviço.
- **Documentação:** README, arquitetura, desenvolvimento, estado da implementação e ADRs foram reconciliados com o renderer, serviço e Wrapper.

**Parecer atualizado:** os três bloqueios estruturais inicialmente identificados (Wrapper ausente, divergência de bytecode e câmera não configurada) foram tratados no código/configuração. Isso não equivale a prontidão comprovada para build: a compilação, a execução do serviço em segundo plano, a notificação, o renderer e a compatibilidade do Moto G06 ainda dependem da etapa de validação no Fedora e no aparelho.


---

## Registro de validação no Fedora 44 — 2026-11-29

A preparação local foi iniciada após a revisão estática histórica acima. O clone SSH da branch `feat/neural-core-foundation` foi concluído no commit `0fb5bdd`. Fedora 44 x86_64, OpenJDK 21.0.10 (JetBrains Runtime do Android Studio), Android SDK Platform 36, Build Tools 36.0.0, Platform Tools e Command-line Tools foram identificados; as licenças SDK foram aceitas.

O Gradle Wrapper 8.14 iniciou corretamente no JDK 21 e `./gradlew projects` concluiu com `BUILD SUCCESSFUL`, reconhecendo os módulos do projeto. A primeira tentativa de executar `./gradlew :core:domain:test :core:neural:test` foi bloqueada antes da compilação porque os módulos `:core:domain` e `:core:neural` declaram `jvmToolchain(17)`, mas o Fedora ainda não tinha JDK 17 instalado/detectável. O Gradle não tem repositório de download de toolchains configurado.

Este resultado não demonstra falha nas fontes nem incompatibilidade do Gradle. A decisão é preservar `jvmToolchain(17)` e instalar `java-17-openjdk-devel` no Fedora; o Gradle pode continuar sendo executado pelo JDK 21. Após confirmar a descoberta com `./gradlew -q javaToolchains`, repetir os testes core.

**Estado após esta tentativa:** Wrapper e configuração dos projetos validados; testes JVM ainda não executados; build Android, APK, instalação, benchmark e validação no Moto G06 ainda pendentes. Nenhuma GitHub Action foi acionada. O registro operacional completo está em [docs/validation/FEDORA-44-2026-11-29.md](validation/FEDORA-44-2026-11-29.md).


---

## Revisão de cobertura do scheduler e estímulos — 2026-11-29

A revisão foi retomada sobre a branch feat/neural-core-foundation, após a aprovação informada dos testes core no Fedora 44. Foram inspecionados estaticamente SimulationScheduler, SpikingNeuralNetwork, ExternalStimulus, LifNeuron, o controlador de domínio e os testes existentes.

### Achados e correções aplicadas

1. **Fila de comandos sem limite — corrigido.** O scheduler usava Channel.UNLIMITED, permitindo crescimento de memória sem limite caso produtores superassem o ritmo do Actor. A fila agora tem capacidade configurável (commandBufferCapacity, padrão 256); produtores aguardam espaço quando cheia. O buffer de spikes já era limitado e continua com política DROP_OLDEST.
2. **Respostas pendentes durante encerramento/cancelamento — corrigido.** Comandos carregam a referência à resposta no contrato selado. Quando o Actor termina, o canal é fechado e todos os comandos ainda enfileirados recebem falha explícita, em vez de permanecerem aguardando indefinidamente.
3. **Fechamento concorrente — corrigido.** close() é serializado com Mutex, tornando chamadas repetidas/concomitantes seguras e aguardando o término do Actor.
4. **Cancelamento capturado como erro comum — corrigido.** Os caminhos de agendamento de estímulos agora propagam CancellationException, em vez de convertê-la em falha recuperável de comando.
5. **Overflow e falha explícita — corrigidos/testados.** A agregação de correntes de estímulos simultâneos agora rejeita soma não finita, evitando contaminar o estado da membrana com infinito. Testes verificam a rejeição no motor e a transição do scheduler para FAILED.
6. **Cobertura adicionada.** SimulationSchedulerTest cobre pause/resume preservando o tick, soma de correntes imediatas submetidas durante a pausa, fechamento idempotente, cancelamento do escopo proprietário, falha do Actor e validação da capacidade da fila. SpikingNeuralNetworkTest cobre soma de estímulos agendados simultâneos e aplicação exata da duração em passos.

### Comportamentos confirmados por leitura estática

- Correntes imediatas são validadas e somadas por neurônio antes do próximo passo; overflow na soma é rejeitado sem substituir o acumulado anterior.
- Estímulos usam intervalo de ticks [startTick, endTickExclusive); estímulos simultâneos são agregados no mesmo passo.
- Pause não avança o relógio e mantém correntes pendentes, estímulos, entregas sinápticas e estado dos neurônios.
- Resume retoma a mesma rede e o mesmo tick.
- Stop é terminal para a sessão; close() libera o Actor. A rede não é resetada implicitamente.
- Snapshots usam StateFlow conflado; lotes de spikes usam buffer limitado com descarte dos mais antigos. Essa política é intencional e não equivale a um histórico integral.
- Falhas em network.step() levam o scheduler a FAILED; cancelamento do escopo interrompe o Actor.

### Limites que permanecem

- Os testes adicionados ainda **não foram executados** nesta revisão. É necessário sincronizar a branch no Fedora e rodar primeiro ./gradlew :core:domain:test :core:neural:test.
- Foi acrescentado teste de falha controlada por overflow na soma de estímulos, verificando publicação de FAILED e encerramento seguro. Também foi acrescentado teste de cancelamento do escopo proprietário. Ainda não há teste determinístico de sobrecarga sustentada da fila nem integração Android instrumentada.
- A revisão não substitui execução real; build Android, renderer, foreground service, wake lock, consumo e Moto G06 permanecem pendentes.

**Estado desta revisão:** correções e testes foram gravados na branch remota. A validação de compilação e execução dos novos testes está pendente no Fedora. GitHub Actions não foi acionado; PR #1 permanece Draft e sem merge.
