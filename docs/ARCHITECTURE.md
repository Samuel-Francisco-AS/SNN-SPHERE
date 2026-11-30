# Arquitetura do SNN-SPHERE

**Estado:** integração Android/Compose com entidade visual 2D em Compose Canvas; habitat e face permanecem isolados do motor neural.

## 1. Princípios

1. Motor neural em Kotlin/JVM puro, independente de Android.
2. Domínio sem conhecimento de UI, armazenamento ou renderização 3D.
3. Simulação com relógio, parâmetros e aleatoriedade controláveis.
4. Processamento neural fora da thread principal.
5. Publicação de snapshots/eventos agregados, não de cada mutação interna.
6. Modelo de domínio como fonte de verdade; esfera e gráficos são projeções visuais.
7. Contratos pequenos, tipados e testáveis.

## 2. Stack de referência

| Área | Tecnologia | Observação |
| --- | --- | --- |
| Linguagem | Kotlin | Principal |
| Build | Gradle Kotlin DSL + Version Catalog | Versões centralizadas |
| Android | AndroidX | Plataforma |
| UI | Jetpack Compose + Material 3 | UI declarativa |
| Concorrência | Kotlin Coroutines + Flow | Worker e streams |
| Injeção | Composição manual inicial; Hilt avaliado futuramente | Sem dependência DI nesta primeira tela |
| Persistência | Room + DataStore | Dados estruturados e preferências |
| Testes | JUnit, coroutines-test, Turbine/MockK | Conforme necessidade |
| Renderização da entidade | Jetpack Compose Canvas | Habitat geométrico 2D e face neon em :feature:entity; sem runtime 3D externo |
| CI | GitHub Actions | Build, testes, lint |

As versões iniciais de AGP, Kotlin, Compose BOM, Lifecycle e Coroutines estão centralizadas no Version Catalog. A compatibilidade efetiva ainda precisa ser confirmada no gate de build final; não foi executado build nesta etapa.

## 3. Módulos propostos

~~~text
SNN-SPHERE/
├── app/
├── feature/
│   └── entity/
├── core/
│   ├── domain/
│   ├── neural/
│   ├── data/ (futuro)
│   └── ui/
├── docs/
└── gradle/
~~~

| Módulo | Responsabilidade |
| --- | --- |
| :app | Application, Activity, serviço Android em primeiro plano, Binder e composição de aplicação |
| :feature:entity | Tela da entidade, estados visuais e interação |
| :feature:neural | Inspeção da rede, disparos e métricas (futuro) |
| :core:domain | Contratos de aplicação e modelos de dashboard independentes da plataforma |
| :core:neural | Neurônios, sinapses, topologia, engine e scheduler lógico |
| :core:data | Repositórios, Room e DataStore |
| :core:ui | Tema escuro, paleta e componentes Compose compartilhados |

O módulo :core:neural deve ser uma biblioteca Kotlin/JVM sem plugin Android. Estado atual: :app, :feature:entity, :core:ui e :core:domain já possuem estrutura inicial; :core:data e a feature de inspeção permanecem futuras. A composição de dependências é manual no `NeuralSimulationService`, sem Hilt nesta fase. Evitar dependência circular: tipos fundamentais podem residir no domínio ou em um pequeno módulo comum. Não criar módulos adicionais apenas por antecipação.

## 4. Direção de dependências

~~~text
app ───────────────► feature:entity, core:ui, core:domain, core:neural
feature:entity ────► core:domain, core:ui
core:domain ───────► Kotlin/JVM + Coroutines
core:neural ───────► Kotlin/JVM + Coroutines
core:data (futuro) ► core:domain
~~~

Proibido: core:neural importar Compose, Android SDK, Room ou Hilt; domínio importar implementações concretas de UI/banco; UI escrever diretamente nos campos dos neurônios; renderizador controlar o passo temporal; banco ser consultado a cada passo neural.

## 5. Modelo neural

### 5.1 Neurônio LIF

O primeiro modelo será Leaky Integrate-and-Fire. Ele acumula potencial de membrana, perde potencial ao longo do tempo e dispara quando alcança um limiar. Após o disparo, entra em período refratário e tem o potencial reinicializado.

Equação contínua simplificada:

`τₘ dV/dt = -(V - Eₗ) + Rₘ I(t)`

O primeiro integrador poderá usar passo discreto fixo. Equação, convenções de unidade, tratamento do limiar e reset serão formalizados em testes antes de otimizações.

Parâmetros configuráveis: potencial de repouso, reset, limiar, constante de tempo, período refratário, ganho de entrada e corrente de base/ruído quando aplicável.

### 5.2 Sinapses

A primeira implementação usa sinapses current-based direcionadas. O peso é uma magnitude não negativa em nA; o tipo explícito determina a polaridade: excitatória soma corrente positiva e inibitória soma corrente negativa. Cada conexão mantém uma corrente própria que decai exponencialmente com sua constante de tempo. Atrasos são inteiros em passos, com mínimo de um passo.

Este modelo é uma aproximação computacional, não uma simulação completa de condutância iônica. Plasticidade como STDP não será habilitada implicitamente na primeira versão. Ver ADRs 0005 e 0006.

### 5.3 Topologia

A fábrica `Network200Factory` constrói 200 neurônios por padrão, com 80% excitatórios e 20% inibitórios, mas aceita população explícita. `LARGE_NETWORK_NEURON_COUNT = 500` identifica a escala experimental em validação; não altera o padrão de produção. A conectividade é direcionada, aleatória, esparsa (probabilidade padrão 0,08) e sem autoconexões. A polaridade das conexões de saída segue a classe do neurônio pré-sináptico. Topologia e atividade usam sementes independentes. A quantidade de sinapses varia com a semente; em 500 neurônios e 8% de conectividade, o valor esperado é aproximadamente 19.960 conexões. O teste `Network500ExperimentTest` verifica a composição 400/100, a faixa de conexões para uma seed fixa e 300 passos com STDP + homeostase. O teste funcional do core não substitui benchmark de CPU/memória no Moto G06; manter 200 como padrão até cumprir o gate de desempenho.

Esta é uma topologia experimental de engenharia, não um microcircuito biologicamente validado. Não atribuir funções cognitivas a grupos ou IDs sem hipóteses e evidências.

A fábrica também expõe perfis nomeados em `NetworkDynamicsProfile`: `BASELINE` reproduz os parâmetros históricos e continua como padrão; `COMBINED_DAMPING` encapsula a combinação experimental de amortecimento registrada em ADR-0023. A seleção é explícita pela sobrecarga `Network200Factory.create(seed, profile, ...)`; a API de parâmetros individuais permanece disponível. Para a validação controlada no Moto G06, o `NeuralSimulationService` seleciona temporariamente `COMBINED_DAMPING`, com armazenamento de pesos isolado por perfil. A seleção ainda é experimental e reversível; sua promoção depende de evidências de atividade e responsividade conforme ADR-0024.

### 5.4 Atividade espontânea e estímulos externos

O motor combina:
- **Atividade espontânea:** eventos de corrente de fundo tipo Poisson, com probabilidade por passo `p = 1 - exp(-r × Δt)`, taxa de eventos configurável e semente injetável. Cada evento aplica um pulso de um passo; a taxa da fonte não é uma garantia da taxa final de disparos do neurônio.
- **Estímulos externos imediatos:** correntes por neurônio aplicadas em um passo.
- **Estímulos externos agendados:** corrente em um ou mais neurônios-alvo, iniciada em tick definido e mantida por duração inteira de passos. Estímulos simultâneos são somados. Para comandos relativos ao próximo passo, `scheduleStimulusForNextStep` deixa o actor atribuir o tick usando o relógio da rede; a UI não calcula ticks a partir de snapshots conflados.

O RNG da atividade é separado do RNG da topologia. O reset da rede limpa estados e estímulos, mas não reinicia o RNG; para repetir a sequência, criar nova instância com as mesmas sementes. A UI não altera diretamente neurônios: estímulos entram pela API do motor.

### 5.5 Tempo e determinismo

- Passo de simulação fixo e explícito.
- Separação entre tempo simulado e wall-clock.
- Fonte aleatória injetável e sementes controladas em testes.
- Política definida para atraso, pausa e recuperação de frames.
- Nenhum trabalho ilimitado de compensação na thread principal.

## 6. Ciclo de simulação

1. Caso de uso inicia a sessão.
2. Scheduler executa passos em dispatcher de trabalho.
3. Motor processa entradas, correntes sinápticas, integração, limiar, spikes e reset.
4. Motor publica eventos e snapshots em frequência controlada.
5. Casos de uso transformam saída em modelos para a tela.
6. UI atualiza esfera e inspeção sem bloquear o worker.

A implementação usa `SimulationScheduler`, um actor baseado em Coroutines que recebe `CoroutineScope` externo, executa em `Dispatchers.Default` e é o único proprietário do motor. No Android, o `NeuralSimulationService` é o proprietário do scope e do scheduler; a Activity apenas se conecta por Binder. Estados: IDLE, RUNNING, PAUSED, STOPPED e FAILED. Pausa preserva o estado; retomada continua do mesmo tick; stop encerra a sessão sem reset implícito; `close()` encerra o actor. A cadência de parede é configurável e não há rajadas para recuperar atraso. O ciclo de vida do scope pertence ao serviço Android em primeiro plano, não à Activity nem ao ViewModel. A notificação persistente oferece comando para encerrar; o serviço permanece ativo ao perder foreground e ao desanexar a UI. O Android ainda pode encerrar o processo, e não há restauração persistente do estado neural após morte do processo.

## 7. Contratos de saída

Preferir estruturas imutáveis:
- NeuronSnapshot: identificador, potencial, estado refratário e instante do último spike.
- SpikeEvent: neurônio e timestamp simulado.
- NetworkMetrics: spikes por janela, taxa média, atividade por grupo e tempo de processamento.
- EntityState: interpretação semântica como repouso, atenção, estímulo recebido ou atividade elevada.

EntityState é interpretação de sinais computacionais, não evidência de emoção ou experiência subjetiva.

A implementação publica `SimulationFrame` (snapshot + métricas) em `StateFlow`, com semântica de valor mais recente/conflado, e lotes de `SpikeEvent` em `SharedFlow` com buffer limitado e descarte dos lotes mais antigos sob pressão. O intervalo de observação é configurável. Métricas incluem duração média/máxima do passo, passos por segundo, spikes por janela, spikes por segundo e fator de tempo real. A frequência de publicação deve ser menor ou igual à frequência útil de renderização. Agrupar eventos em janelas evita sobrecarregar Compose.

## 8. Interface e identidade

### Direção visual

Fundo preto e entidade aproximadamente esférica, orgânica e geométrica em equilíbrio, construída com nódulos esféricos e ligações cilíndricas. Dois olhos azuis simples e animados e uma boca minimalista definem sua presença. Pulsos luminosos percorrem ligações; na primeira versão, sua densidade/intensidade é modulada pela atividade agregada da simulação.

### Referência My-CT

O repositório público [Samuel-Francisco-AS/My-CT](https://github.com/Samuel-Francisco-AS/My-CT) foi inspecionado como referência de maturidade Kotlin/Compose. Padrões úteis: tema centralizado, componentes compartilhados, navegação orientada a estado, animações delimitadas, semântica acessível e cautela com dependências.

Não copiar a identidade visual dourada/industrial nem componentes de terminal. SNN-SPHERE terá identidade própria em preto e azul.

### Habitat visual e identidade da Sphere

A implementação visual ativa usa Compose Canvas, sem SceneView/Filament. `SphereHabitat` apresenta um corpo geométrico arredondado, em tons azul-escuros com contorno ciano, e hospeda a face neon em uma camada independente. A face preserva olhos luminosos e sorriso minimalista em escala reduzida.

A composição foi reduzida uniformemente a 50% por transformação gráfica, incluindo corpo, face, contorno e efeitos. Uma oscilação vertical de poucos dp continua sendo apenas flutuação decorativa.

O domínio implementa `SphereMotor`, um integrador determinístico 2D com comando vetorial normalizado, aceleração, velocidade máxima, amortecimento exponencial e reflexão em limites que reservam margem para o corpo. `MotorState` usa coordenadas normalizadas do centro da entidade; `MotorCommand` representa entrada do atuador, ainda sem semântica neural. O motor não possui relógio: o serviço Android é seu proprietário e chama `advance` a 30 Hz durante a sessão RUNNING, limitando delta a 50 ms. O estado é publicado por `SimulationController` e consumido pelo ViewModel; Compose apenas projeta a posição.

O comando inicial permanece neutro até a etapa 3 conectar saídas da SNN. Portanto, nesta entrega a esfera ainda não se locomove por conta própria. Não há ainda percepção espacial, recompensa, política de exploração ou persistência do estado motor. Ver ADR-0016 e ADR-0017.
  
## 9. Persistência

- Room: configurações, topologias salvas, sessões e resultados resumidos, quando necessário.
- DataStore: preferências simples.
- Não persistir cada potencial a cada passo por padrão.
- Snapshots completos ou gravação de eventos devem ser opt-in e avaliados quanto a volume/desempenho.
- O motor funciona sem banco de dados.

O núcleo neural define `LearnedNetworkState`, um snapshot versionado dos pesos efetivos com fingerprint estrutural e checksum SHA-256. `exportLearnedState()` e `restoreLearnedState()` não executam I/O: a restauração rejeita versão, topologia, integridade ou pesos incompatíveis antes de aplicar qualquer alteração. O snapshot não inclui estado transitório nem rastros de elegibilidade. Na camada Android, `LearnedStateFileStore` usa `AtomicFile` no armazenamento privado, com envelope binário versionado. `SimulationScheduler` serializa exportação/restauração no ator da rede. O controller restaura antes de permitir início, e salva a cada 30 s durante execução, ao pausar e ao encerrar explicitamente. Isso recupera pesos após recriação do processo, mas não retoma a sessão: relógio, estado neuronal e eventos transitórios são reinicializados. Falhas de restauração bloqueiam o início para evitar sobrescrever aprendizado incompatível. Implementação publicada; testes do snapshot e validação Fedora da persistência Android confirmados pelo usuário em 2026-11-29. A verificação física de criação/restauração/checkpoints no Moto G06 permanece pendente. Ver ADR-0014 e ADR-0015.

## 10. Desempenho e observabilidade

200 neurônios é configuração inicial, não limite arquitetural. Não prometer escala antes de benchmarks.

Medir duração média e percentis do passo, neurônios/sinapses processados, custo de publicação, memória, bateria/temperatura e latência estímulo-resposta. Distinguir métricas técnicas (passos/s, tempo de processamento, eventos coalescidos) de métricas neurais (spikes por janela, taxa por grupo, potencial médio e variância).

Otimizar em etapas. Evitar alocação excessiva por passo, streams ilimitados e recomposição por cada spike. O scheduler limita o buffer de lotes e conflui snapshots; consumidores que precisem de histórico integral exigirão gravação dedicada e limitada. Benchmarks e comportamento sob consumidores lentos permanecem pendentes.

## 11. Evolução futura

Possibilidades sujeitas a requisitos e ADRs: STDP, novos modelos de neurônio, topologias dinâmicas, sensores Android com consentimento, importação/exportação, visualização 3D da topologia, execução acelerada e compartilhamento do motor com desktop. Nenhuma extensão deve comprometer o isolamento do núcleo.


### 5.6 Modulação por recompensa — primeira versão

RewardSignal representa avaliação de consequência e é independente de ExternalStimulus, que representa entrada neural. A recompensa nunca é convertida em corrente ou estímulo. O motor pode ser construído com RewardModulationConfig opcional; sem configuração, applyReward não está disponível e a aprendizagem modulada permanece desativada.

Rastros pré/pós e elegibilidade são mantidos separadamente do mecanismo STDP. A elegibilidade temporal é acumulada por sinapse excitatória e decai exponencialmente. Uma recompensa assinada modula o peso efetivo conforme a elegibilidade; limites configuráveis restringem taxa, delta por aplicação e magnitude do peso. A primeira versão não modifica sinapses inibitórias. applyReward é uma operação explícita entre passos, não avança o tick e não altera correntes neurais. Persistência de rastros e integração de domínio não fazem parte desta entrega.

## Interface neural-motora da Sphere

O SimulationScheduler agrega todos os SpikeEvent de cada janela de observação e os publica em SimulationFrame.spikesInWindow, preservando a serialização de acesso à rede no ator. NeuralMotorDecoder (domínio puro) distribui IDs em quatro populações oponentes, calcula taxas normalizadas por tamanho populacional e aplica suavização exponencial em tempo simulado. Diferenças esquerda/direita e cima/baixo são convertidas em MotorCommand limitado. O serviço Android consome os frames e envia o comando ao SphereMotor; o loop físico de 30 Hz permanece separado da frequência de observação neural.

A decodificação atual transforma assimetrias de disparo em movimento, não em objetivos semânticos. Sem percepção espacial, sinal de recompensa ativo e plasticidade habilitada no runtime, não há ainda aprendizagem de navegação nem intenção motora. Ao pausar/encerrar a execução, o decoder é zerado e o comando retorna ao neutro.


## Feedback de percepção espacial

O domínio contém `SpatialPerceptionEncoder`, que converte `MotorState` em recrutamento de 12 populações sensoriais: posição horizontal/vertical, velocidade horizontal/vertical e proximidade das quatro bordas do habitat. Cada população contém oito neurônios; a intensidade normalizada recruta de zero a oito células. Na topologia experimental de 500 neurônios, 96 células são reservadas para percepção e não participam do readout motor direto.

O serviço Android amostra o estado motor mais recente a cada frame neural e agenda um estímulo externo para as células recrutadas. A duração do estímulo corresponde ao número de passos neurais transcorridos desde o frame anterior, de modo que a entrada sensorial acompanha o relógio simulado e não cria um produtor de comandos de alta frequência. As células sensoriais permanecem conectadas às demais por sinapses recorrentes, podendo influenciar a atividade motora indiretamente.

A direção de dependências permanece: estado motor → encoder de domínio → estímulo do scheduler → SNN → decoder motor → motor 2D. O encoder não importa o motor neural nem o Android; a SNN não conhece o habitat. A codificação é experimental e não implica navegação ou comportamento aprendido. Ver ADR-0019.


## Perfil de dinâmica recorrente no Android — validação experimental

O ponto de composição de `NeuralSimulationService` seleciona explicitamente `NetworkDynamicsProfile.COMBINED_DAMPING` para a rodada de validação no Moto G06. Essa seleção não altera o padrão da `Network200Factory` nem chamadas existentes: `BASELINE` permanece o padrão do core e pode ser restaurado no serviço mudando uma única constante. O perfil selecionado é registrado no Logcat na inicialização do controller.

Os pesos aprendidos são armazenados em arquivos separados por perfil/topologia. `BASELINE` mantém o caminho legado `learned-network-state.bin`; `COMBINED_DAMPING` utiliza `learned-network-state-combined-damping.bin`. Dessa forma, o serviço nunca tenta restaurar pesos cujo fingerprint estrutural pertence ao outro perfil, e a mudança experimental não sobrescreve o estado aprendido baseline. O novo perfil inicia com seus próprios pesos iniciais até acumular e persistir aprendizado compatível.

Essa ativação é temporária e não constitui promoção de configuração. A validação no dispositivo deve verificar atividade sustentada sem saturação, responsividade sensorial e custo de execução antes de qualquer decisão de adoção.
