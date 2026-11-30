# Desenvolvimento

## Stack de referência

- Kotlin.
- Gradle Kotlin DSL e Version Catalog.
- AndroidX, Jetpack Compose e Material 3.
- Kotlin Coroutines e Flow.
- Composição manual no `NeuralSimulationService` hospedeiro; Hilt permanece uma opção futura, caso a quantidade de módulos justifique.
- Room para dados estruturados e DataStore para preferências.
- JUnit e kotlinx-coroutines-test; Turbine/MockK quando úteis.
- Jetpack Compose Canvas para a face digital minimalista em azul neon (olhos em barras luminosas e sorriso em traço expressivo), isolada em :feature:entity. O brilho usa camadas de halo; a atividade neural modula apenas luminosidade e curvatura sutil do sorriso, sem abrir a boca ou deformar o rosto ao iniciar a sessão. A integração SceneView/Filament foi removida da implementação ativa após a avaliação inicial no Moto G06; ADR-0011 permanece como registro histórico da tentativa.
- GitHub Actions com workflow manual, mantido sem disparo automático enquanto a cota estiver indisponível.

O motor neural é uma biblioteca Kotlin/JVM pura, com bytecode alinhado a JVM 17. Os módulos `:core:domain` e `:core:neural` declaram `jvmToolchain(17)`; portanto, a máquina de desenvolvimento precisa ter um JDK 17 instalado para essas tarefas. O Gradle/Android Gradle Plugin pode executar em outro JDK compatível (o ambiente Fedora validado iniciou Gradle 8.14 no JDK 21), mas o JDK de execução não substitui a toolchain 17. Não elevar o bytecode do core para 21 apenas para contornar a ausência do JDK 17. Versões iniciais estão fixadas no Version Catalog: Kotlin 2.2.20, AGP 8.13.2, Compose BOM 2025.10.00, Lifecycle 2.9.4 e Coroutines 1.10.2. O app declara compileSdk/targetSdk 36 e minSdk 26. A compatibilidade efetiva do app ainda depende de build e validação no dispositivo.

## Ambiente

Registrar JDKs instalados, JDK usado pelo Gradle, Gradle, AGP, Kotlin, compileSdk/targetSdk/minSdk, Compose e dependências. O Gradle Wrapper oficial 8.14 está versionado (`gradlew`, `gradlew.bat`, `gradle-wrapper.properties` e JAR).

### Fedora 44 — registro de 2026-11-29

O clone SSH da branch `feat/neural-core-foundation` foi realizado no commit `0fb5bdd`. O Fedora 44 x86_64 tem OpenJDK 21.0.10 no `/opt/android-studio/jbr`, Android SDK em `/home/sam/Android/Sdk`, Platform 36, Build Tools 36.0.0, Platform Tools/ADB e Command-line Tools. Todas as licenças do SDK foram aceitas.

O Wrapper baixou e iniciou Gradle 8.14 com JDK 21. `./gradlew projects` terminou com sucesso e reconheceu todos os módulos. O pacote `java-17-openjdk-devel` não foi encontrado nos repositórios habilitados do Fedora 44; foi configurado o repositório RPM oficial Eclipse Adoptium e instalado Temurin JDK 17.0.21.1+2. `./gradlew -q javaToolchains` confirmou o JDK 17 em `/usr/lib/jvm/java-17-temurin-jdk` e o JetBrains JDK 21 em `/opt/android-studio/jbr`. O Gradle permaneceu executando no JDK 21.

A primeira tentativa de testes foi bloqueada pela ausência da toolchain. Após a instalação, a segunda tentativa avançou até `:core:neural:compileKotlin` e revelou incompatibilidade de tipos em `SimulationScheduler.kt:221` (`MutableMap` atribuído a uma variável inferida como `LinkedHashMap`). A correção foi aplicada remotamente na branch `feat/neural-core-foundation`, com tipo explícito `MutableMap<String, Double>` e implementação inicial `linkedMapOf()`. Commit: `4d0b4c303355daa0639c91eb1709873ac9f4eb8e`. O clone local ainda precisa sincronizar essa alteração e repetir os testes; nenhum teste foi aprovado até aqui.

O diagnóstico, os comandos, as saídas e os próximos gates estão registrados em [validação Fedora 44](validation/FEDORA-44-2026-11-29.md). Manter o Gradle no JDK 21 e a toolchain do core no JDK 17. Não alterar `JAVA_HOME` nem os arquivos de build sem necessidade comprovada.

## Convenções

- Kotlin idiomático, nomes claros e APIs pequenas.
- Preferir imutabilidade nos modelos publicados.
- Evitar estado global mutável.
- Injetar relógio, gerador aleatório e parâmetros no motor.
- Não criar objetos de UI no core.
- Não expor arrays mutáveis internos; publicar estado neural por snapshots imutáveis.
- Separar configuração estrutural de estado de execução mutável, mantendo a autoridade de atualização dentro do módulo proprietário.
- Usar unidades explícitas e documentar equações/hipóteses.

## Estratégia de testes

### Core unitário
Equação LIF, decaimento, limiar, spike, reset, refratário, entradas excitatórias/inibitórias, atraso sináptico se implementado, determinismo e parâmetros inválidos.

### Integração
Propagação, rede com grupos, atividade espontânea + estímulos, pausa/retomada, snapshots/eventos e backpressure.

### Android/UI
Navegação, estado da sessão, renderização dos estados, acessibilidade, atualização sem bloquear runtime, lifecycle e cancelamento.

### Benchmarks
Registrar dispositivo, SO, parâmetros, neurônios, sinapses, passo e duração. Reportar mediana e percentis. Separar cálculo do motor, publicação e renderização.

## Comandos esperados

Os módulos Android e JVM já existem, e o Gradle Wrapper 8.14 está incluído. Após confirmar que a toolchain JDK 17 é detectada, os comandos da etapa de validação são:

~~~bash
./gradlew projects
./gradlew :core:domain:test :core:neural:test
./gradlew test
./gradlew lint
./gradlew assembleDebug
~~~

Os comandos acima são alvos de validação, não resultados globalmente aprovados. O Wrapper, a configuração dos projetos e a detecção das toolchains JDK 17/21 já foram confirmados no Fedora. A primeira compilação revelou um erro de tipagem no scheduler, corrigido no remoto; sincronizar o clone e repetir os testes core antes de avançar. Registrar os resultados reais.

## Política de dependências

Antes de adicionar biblioteca, verificar manutenção, compatibilidade, tamanho, custo runtime, licença e alternativas nativas. A renderização ativa da entidade usa Compose Canvas, sem dependência 3D externa. Uma futura adoção de renderer 3D deverá partir de uma composição validada visualmente em dispositivo real e de uma nova decisão arquitetural; não reintroduzir SceneView/Filament sem essa avaliação.

## Fluxo Git

Branches focadas; commits descritivos; documentação/testes na mesma mudança; sem force-push; sem merge ou release sem autorização.

## Referência visual

My-CT foi consultado como referência de organização de tema, componentes, navegação e Compose. SNN-SPHERE reutilizará princípios, não identidade ou dependências automaticamente. Ver ARCHITECTURE.md.


### Atualização da validação LIF — 2026-11-29

Após sincronizar a correção de tipos do scheduler, os testes core avançaram até a execução: 18 testes concluídos e uma falha em `LifNeuronTest.zeroInputDecaysTowardRestingPotential`. A causa foi a fixture do teste iniciar em 0 mV, acima do limiar padrão de -55 mV; o modelo disparava corretamente, enquanto o teste esperava apenas decaimento. O teste foi corrigido para iniciar em -60 mV e comparar com `-70.0 + 10.0 * exp(-1.0)`. Nenhuma regra de produção do neurônio foi alterada. Commit remoto: `b4db04388d9c324a2928ab0a6caf7b0a051bba9b`. Reexecutar `./gradlew :core:domain:test :core:neural:test` no Fedora antes de avançar para build Android; não declarar os testes aprovados até obter o resultado.


### Resultado confirmado — testes JVM core (2026-11-29)

O usuário repetiu no Fedora 44:

```bash
./gradlew :core:domain:test :core:neural:test
```

Resultado reportado: `BUILD SUCCESSFUL in 2s`; 6 tarefas acionáveis, 2 executadas e 4 `UP-TO-DATE`. As tarefas de teste de `:core:domain` e `:core:neural` passaram. A saída resumida não exibe a contagem de testes; não registrar uma contagem presumida. Antes da build Android, revisar cobertura de scheduler, correntes externas, estímulos simultâneos, pause/resume, encerramento, falhas e backpressure; em seguida executar a suíte JVM global aplicável. APK e dispositivo permanecem gates posteriores.


### Revisão de scheduler e estímulos — 2026-11-29

A revisão estática identificou e corrigiu a fila ilimitada de comandos do scheduler, a possibilidade de respostas pendentes sem conclusão após o término do Actor, a falta de serialização de chamadas concorrentes a close() e o tratamento incorreto de CancellationException nos comandos de estímulo. A fila agora usa capacidade configurável (padrão 256), com contrapressão aos produtores. O término do Actor fecha o canal e conclui excepcionalmente comandos ainda pendentes.

Foram adicionados testes em SimulationSchedulerTest para pause/resume sem perda do tick, soma de correntes submetidas durante a pausa, fechamento idempotente, cancelamento do escopo proprietário, falha do Actor e validação de capacidade; e em SpikingNeuralNetworkTest para soma de estímulos simultâneos, rejeição de overflow na corrente agregada e duração exata do estímulo. As fixtures de disparo usam 16 nA por estímulo para superar o limiar em um passo de 1 ms, considerando a integração exponencial do LIF. **Esses novos testes ainda precisam ser executados no Fedora.** Após sincronizar a branch, executar:

~~~bash
./gradlew :core:domain:test :core:neural:test
~~~

Somente após aprovação, executar ./gradlew test. A validação Android, APK e Moto G06 permanece em gate separado. GitHub Actions continua manual e não foi acionado.

### Fedora 44 — validação completa dos módulos (2026-11-29)

- `./gradlew :core:domain:test :core:neural:test`: **BUILD SUCCESSFUL** após as correções de Actor/Scheduler.
- `./gradlew test`: bloqueado na configuração Android porque `android.useAndroidX` não estava habilitado; a propriedade foi adicionada ao `gradle.properties` (`android.useAndroidX=true`). Reexecutar `./gradlew test` para validar a correção.
- Nenhuma GitHub Action foi acionada.

### Suíte global de testes aprovada — Fedora 44 (2026-11-29)

Após habilitar `android.useAndroidX=true`, `./gradlew test` concluiu com **BUILD SUCCESSFUL** em 21s: 117 actionable tasks (49 executadas, 12 do cache e 56 up-to-date). A validação global de testes está aprovada para esta revisão. Próximo gate: `./gradlew assembleDebug`; instalação e validação em dispositivo permanecem pendentes.
\n\n### Identidade visual da entidade — 2026-11-29\n\nA face ativa usa somente formas neon simples, sem anatomia realista: duas barras arredondadas para os olhos e uma curva para a boca. Brilho, olhar, piscada e resposta da boca são animações Compose Canvas; a atividade neural agregada modula brilho e expressão. A revisão ainda precisa passar por `./gradlew test`, `./gradlew assembleDebug` e avaliação no Moto G06.\n

## Métricas exibidas na entidade

O painel da entidade apresenta quatro medidas que não devem ser confundidas:

- **Tick:** contador inteiro de passos discretos executados pela rede. Na configuração padrão, cada passo representa 1 ms de tempo simulado. O tempo simulado acumulado é `tick × deltaTimeMs`. Tick não é um contador de frames da interface nem de milissegundos de relógio do Android.
- **Disparos / s:** taxa de spikes observada na janela de métricas mais recente, calculada como a quantidade de eventos de disparo nessa janela dividida pelo tempo de parede decorrido na mesma janela. É uma taxa instantânea/aproximada, não o total histórico de disparos e nem a taxa espontânea configurada por neurônio.
- **Tempo real:** fator adimensional `tempo simulado / tempo de parede`, calculado por janela. Valor 1,00× indica que 1 segundo simulado avançou por segundo real; acima de 1× a simulação avança mais rápido que o relógio; abaixo de 1× avança mais devagar. A cadência de parede e o custo computacional podem fazer esse valor variar.
- **Neurônios:** quantidade de unidades neuronais na rede, não quantidade de neurônios que dispararam na janela.

As métricas são publicadas em janelas de observação; portanto, disparos/s e tempo real podem oscilar entre atualizações. O tick e o tempo simulado acumulado são contadores do progresso da rede.

### Validação manual no Moto G06 — 2026-11-29

O usuário aprovou visualmente a face neon. No comportamento animado, percebeu as piscadas, mas não percebeu movimentos laterais do olhar ou variação do sorriso; esses dois efeitos permanecem pendentes de refinamento.

O teste manual de lifecycle foi bem-sucedido: a sessão foi iniciada, a aplicação foi deixada em segundo plano, a notificação persistente permaneceu visível e, ao retornar, o tick estava maior e havia disparos. O encerramento explícito também terminou a sessão. Isso valida continuidade enquanto o processo/serviço permanece vivo, não recuperação após morte do processo ou reinicialização. Benchmarks de CPU, memória, bateria e temperatura não foram executados.


## Gate de desempenho — atualização 2026-11-29

A meta mínima é 0,50× sustentado no Moto G06 com a configuração padrão de 200 neurônios. A observação de 0,18× não é benchmark controlado. O protocolo e a separação de cenários estão em [docs/PERFORMANCE.md](PERFORMANCE.md).

A primeira otimização na branch `perf/neural-step-hot-path` evita materializar um snapshot completo de todos os neurônios em cada passo do scheduler; snapshots são criados somente na janela de observação. O método público `step()` conserva seu contrato. Teste de equivalência foi adicionado. Testes e benchmark dessa alteração ainda não foram executados; nenhum ganho foi confirmado.


### Profiling do caminho crítico

A opção `profilingEnabled` do `SimulationSchedulerConfig` habilita a coleta de tempos por fase no motor e no scheduler. Ela é desativada por padrão; o app ativa a coleta somente em builds debug. O painel na tela principal apresenta a média por tick em microssegundos. O campo não atribuído agrega coordenação e custos não isolados, não apenas UI. Para benchmark, comparar também uma build sem profiling e utilizar Android Studio Profiler/Perfetto para alocações, GC e CPU.


### Estado sináptico mutável — 2026-11-29

A etapa 1 da trilha de aprendizagem separa o peso inicial declarado em `Synapse` do peso efetivo mantido em `DoubleArray` por `SpikingNeuralNetwork`. A inspeção usa `SynapseStateSnapshot`; a atualização é interna ao módulo neural. O reset da simulação limpa correntes e filas, mas preserva pesos efetivos. O usuário confirmou no Fedora 44, em 2026-11-29, aprovação de `./gradlew :core:domain:test :core:neural:test`, `./gradlew test` e `./gradlew assembleDebug`; a etapa 1 está validada.

### STDP — etapa 2 validada

A implementação é opt-in via `StdpConfig` (desabilitada por padrão). Usa rastros pré-sinápticos por sinapse e pós-sinápticos por neurônio, com decaimento exponencial. O rastro pré é registrado na chegada da corrente sináptica, respeitando o atraso configurado. A regra aditiva atua somente em sinapses excitatórias; pares simultâneos são neutros e pesos são limitados. `reset()` limpa os rastros, mas preserva pesos. Foram adicionados testes para causalidade, anti-causalidade, atraso, pares simultâneos, sinapses inibitórias, limites, reset e configuração inválida. O usuário confirmou no Fedora 44, em 2026-11-29, aprovação de `./gradlew :core:domain:test :core:neural:test`, `./gradlew test` e `./gradlew assembleDebug`.

### Homeostase — etapa 3 validada (2026-11-29)

A implementação é opt-in via `HomeostasisConfig`. Mantém uma estimativa exponencial de taxa de disparo por neurônio e, em intervalos configuráveis, move gradualmente os pesos excitatórios de entrada em direção ao limite inferior ou superior conforme a taxa estimada esteja acima ou abaixo do alvo. O erro é normalizado e limitado para evitar saltos abruptos. Sinapses inibitórias não são alteradas. Quando STDP também está ativa, ambas compartilham a interseção dos limites de peso. O reset limpa estimativas e contadores, preservando os pesos. Testes cobrem adaptação ascendente/descendente, limites, sinapses inibitórias, reset, opt-in e parâmetros inválidos.

O usuário confirmou no Fedora 44, em 2026-11-29, aprovação de `./gradlew :core:domain:test :core:neural:test`, `./gradlew test` e `./gradlew assembleDebug`. A implementação local está validada; isso não constitui evidência de estabilidade global em redes completas.


### Experimento de estabilidade da rede de referência — validado no Fedora (2026-11-29)

Foi adicionado `NetworkStabilityExperimentTest`, um ensaio determinístico e test-only sobre a topologia de referência de 200 neurônios. Para três intensidades de atividade de fundo (0,5 Hz, 2 Hz e 8 Hz), o ensaio compara redes com as mesmas seeds, uma sem plasticidade e outra com STDP + homeostase. Cada cenário executa 3.000 passos e coleta taxa média populacional, taxa máxima por neurônio, neurônios ativos, taxa populacional em janelas de 1.000 passos e estatísticas de pesos sinápticos.

O teste verifica finitude das métricas, ausência de silêncio total, teto compatível com o período refratário e respeito aos limites de peso [0,25 nA, 4,0 nA]. Também verifica que a condição adaptativa alterou a média populacional de pesos em relação ao baseline. Esse ensaio é uma triagem de regressão determinística, não demonstra estabilidade matemática, robustez a qualquer seed ou comportamento biologicamente válido. O usuário executou `./gradlew :core:neural:test --tests dev.snnsphere.neural.NetworkStabilityExperimentTest` e o teste passou. Em seguida, `./gradlew :core:domain:test :core:neural:test`, `./gradlew test` e `./gradlew assembleDebug` também passaram no Fedora 44 em 2026-11-29. O gate experimental da rede 200 está aprovado; a evidência continua limitada aos cenários/seeds codificados no teste.


### Configuração de 500 neurônios — implementação inicial aguardando Fedora

A `Network200Factory` mantém 200 neurônios como padrão e agora declara `LARGE_NETWORK_NEURON_COUNT = 500` como escala experimental explícita. A topologia continua dirigida, sem autossinapses, com fração excitatória padrão de 80% e probabilidade de conexão de 8%. Para 500 neurônios, o número esperado de conexões é `500 × 499 × 0,08 ≈ 19.960`; o valor real varia com a seed.

Foi adicionado `Network500ExperimentTest`: constrói 500 neurônios com seed fixa, verifica 400 excitatórios/100 inibitórios, IDs únicos, faixa esperada de 18.500–21.500 sinapses e executa 300 passos com STDP + homeostase ativos. Confere atividade não nula, tick final e pesos finitos dentro de [0,25 nA, 4,0 nA]. O teste é um gate funcional do core, não um benchmark de desempenho nem uma medição de memória.

Executar no Fedora:
```bash
./gradlew :core:neural:test --tests dev.snnsphere.neural.Network500ExperimentTest
./gradlew :core:domain:test :core:neural:test
./gradlew test
./gradlew assembleDebug
```

Mesmo com aprovação, manter 200 como padrão até medir CPU, heap/alocações, GC, fator de tempo real e temperatura no Moto G06 sob sessões sustentadas. A configuração de 500 é experimental e não deve ser ligada automaticamente à UI/runtime de produção nesta etapa.


### Runtime Android selecionado para 500 neurônios — 2026-11-29

Por solicitação do usuário, `NeuralSimulationService.AndroidSimulationController` passou a chamar `Network200Factory.create(..., neuronCount = Network200Factory.LARGE_NETWORK_NEURON_COUNT)`. O app passa a construir 500 neurônios nesta branch. A constante padrão da factory permanece 200, preservando o comportamento de outros consumidores e permitindo controle explícito. Esta é uma configuração de profiling experimental; não altera topologia, seed, passo temporal ou parâmetros de atividade. STDP/homeostase não foram habilitadas no runtime Android por esta alteração. **Validação local pendente:** executar testes, `assembleDebug` e confirmar no Moto G06 que o dashboard informa 500 neurônios antes de iniciar as medições.
