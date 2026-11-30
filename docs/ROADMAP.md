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

**Estado: contrato de snapshot e armazenamento inicial de pesos aprendidos implementados; validação da integração Android pendente.**

Entregáveis: armazenamento de configurações/experimentos, histórico resumido opcional, importação/exportação versionada se validada e ferramentas de diagnóstico.

Gate: migrações testadas, formatos versionados e motor desacoplado do banco.

## Futuro — entidade digital emergente

A direção conceitual está registrada em [docs/ENTITY-VISION.md](ENTITY-VISION.md) e [ADR-0012](adr/0012-emergent-entity-and-shared-neural-identity.md). A implementação da aprendizagem está sendo conduzida em etapas pequenas, com contratos e critérios próprios no [ADR-0013](adr/0013-mutable-synaptic-state-and-learning-roadmap.md).

### Trilha aprovada de plasticidade e aprendizagem

1. **Estado sináptico mutável — implementação concluída e validada no Fedora em 2026-11-29.** Separação entre peso inicial e efetivo, snapshots imutáveis e mutação encapsulada. Testes core, suíte global e `assembleDebug` passaram.
2. **STDP — implementação concluída e validada no Fedora em 2026-11-29.** Rastros exponenciais pré/pós, comparação temporal na chegada sináptica, regra aditiva excitatória, limites configuráveis, pares simultâneos neutros e testes matemáticos determinísticos. Testes core, suíte global e `assembleDebug` passaram.
3. **Homeostase e estabilidade local — implementação concluída e validada no Fedora em 2026-11-29.** Estimativa exponencial de taxa por neurônio e scaling gradual dos pesos excitatórios de entrada, com limites combinados com STDP. Testes core, suíte global e `assembleDebug` passaram. O experimento determinístico de rede 200 com drive de fundo baixo/nominal/alto, comparando baseline e plasticidade, foi executado e aprovado no Fedora em 2026-11-29. A estabilidade global não está comprovada.
4. **Expansão para 500 neurônios — implementação e validação funcional aprovadas no Fedora em 2026-11-29.** O teste `Network500ExperimentTest` passou: composição 80/20, conectividade dirigida de 8%, construção da rede e execução por 300 passos com STDP + homeostase, com atividade não nula e pesos finitos dentro dos limites. O usuário também confirmou aprovação dos testes core, suíte global e `assembleDebug`. Benchmark de CPU, memória, GC, tempo real e temperatura no Moto G06 ainda é obrigatório antes de adotar 500 como padrão.
5. **Aprendizagem modulada por recompensas — implementada e validada no Fedora em 2026-11-29.** RewardSignal separado de ExternalStimulus, elegibilidade pré/pós, decaimento temporal, atualização assinada de pesos excitatórios e limites. Teste focal, testes core, suíte global e assembleDebug passaram.
6. **Persistência do estado aprendido — implementação Android e validação Fedora aprovadas pelo usuário em 2026-11-29; validação em dispositivo pendente.** O app usa `AtomicFile` privado, envelope binário versionado, leitura validada antes do início, acesso ao snapshot serializado pelo ator e checkpoints a cada 30 s, pausa e encerramento explícito. Persiste somente pesos consolidados; tick/estado transitório não são retomados. O usuário confirmou `SimulationSchedulerTest`, testes core, suíte global e `assembleDebug` aprovados no Fedora 44 em 2026-11-29. A validação de criação/restauração/checkpoints no Moto G06 permanece pendente. ADR-0015.
7. **Integração com domínio e atividades futuras.** Expor operações por contratos de domínio, mantendo uma identidade neural central por Sphere.

A etapa funcional de 500 neurônios está aprovada no core, mas não equivale a benchmark de desempenho sustentado nem comprova estabilidade global. O runtime Android desta branch está configurado experimentalmente com 500 neurônios; o padrão genérico da factory permanece em 200. A adoção definitiva de 500 depende de benchmark de CPU/memória/GC e tempo real no Moto G06.

A expansão para 500 neurônios é um objetivo de validação, não uma garantia de desempenho. A topologia dirigida com probabilidade de conexão 0,08 tem valor esperado de aproximadamente 19.960 sinapses nessa escala; o teste automatizado aceita uma faixa de 18.500 a 21.500 para a seed fixa. Medir o custo sustentado no Moto G06 antes de alterar a configuração padrão. A meta de desempenho registrada em [PERFORMANCE.md](PERFORMANCE.md) permanece um gate separado.

STDP isoladamente não é suficiente para garantir aprendizagem de tarefas úteis. Experimentos deverão isolar variáveis e comparar instâncias com condições iniciais equivalentes.

## Prioridade técnica

1. Correção matemática e determinismo.
2. Isolamento e testabilidade.
3. Responsividade e controle do runtime.
4. Observabilidade.
5. Desempenho mensurável.
6. Persistência e extensões.
7. Interface e renderização.

A prioridade evita que a apresentação esconda um motor incorreto ou impossível de testar.


## Configuração experimental de 500 neurônios no runtime Android — 2026-11-29

Por solicitação do usuário, o `NeuralSimulationService` agora instancia a rede com `Network200Factory.LARGE_NETWORK_NEURON_COUNT` (500). A factory continua mantendo 200 como valor padrão genérico; a escolha de 500 é explícita e localizada na composição do serviço Android. Esta configuração é temporária para profiling comparativo no Moto G06, não uma aprovação de 500 como padrão definitivo. A configuração funcional validada no teste de 500 neurônios permanece separada da medição de desempenho real do aplicativo. STDP e homeostase continuam desativadas no runtime Android, pois esta alteração muda somente a população e não habilita silenciosamente novos comportamentos.

Antes de medir, sincronizar a branch, executar testes e `assembleDebug`, instalar a APK e confirmar no painel que o total exibido é 500. Registrar o commit/build usado. Para comparação justa, será necessário também produzir uma build de controle com 200 neurônios sob os mesmos parâmetros e condições térmicas.


## Decisão de sequência após observação de 500 neurônios — 2026-11-29

A observação breve no Moto G06 com 500 neurônios registrou RTF de 0,10× (oscilação percebida principalmente entre 0,08× e 0,12×), tick 8.676 e passo neural total de 10.302,7 µs. A integração respondeu por 9.064,1 µs (~88%); entrega/ativação, 1.103,4 µs (~10,7%). O usuário percebeu maior estabilidade que na configuração de 200 neurônios anteriormente testada, mas a amostra não é comparação controlada nem benchmark sustentado. O registro completo está em [PERFORMANCE.md](PERFORMANCE.md).

**Decisão:** a configuração Android de 500 neurônios permanece experimental. A rodada de otimização fica encerrada e não será reaberta agora; a meta de 0,50× sustentado e a investigação comparativa de desempenho/estabilidade ficam adiadas, sem bloquear a trilha funcional. A próxima etapa é projetar e implementar aprendizagem modulada por recompensas; depois virão persistência do estado aprendido e integração com o domínio/atividades. STDP e homeostase continuam desativadas no runtime Android até uma decisão explícita de integração.


## Implementação inicial — modulação por recompensa (validada no Fedora em 2026-11-29)

A branch inclui RewardModulationConfig (opt-in), RewardSignal separado de ExternalStimulus, rastros pré/pós e elegibilidade por sinapse, decaimento exponencial e SpikingNeuralNetwork.applyReward. O sinal avaliativo é escalar e limitado a [-1, 1]; zero é neutro. A regra atual acumula elegibilidade temporal pareada: eventos pré-sinápticos após atividade pós contribuem negativamente; disparos pós após chegadas pré contribuem positivamente. A recompensa aplica o sinal assinado à elegibilidade acumulada, com limite por aplicação e limites de peso. Somente sinapses excitatórias são modificadas nesta primeira versão; inibitórias permanecem inalteradas.

A funcionalidade é opt-in e não foi ligada ao runtime Android. Network200Factory.create agora aceita rewardModulationConfig opcional. Testes determinísticos foram adicionados para recompensa positiva/negativa/neutra, elegibilidade, decaimento, reset, opt-in, parâmetros inválidos e limites. **Validação Fedora aprovada pelo usuário em 2026-11-29:** teste focal `RewardModulationTest`, testes core, suíte global `./gradlew test` e `./gradlew assembleDebug` concluídos com `BUILD SUCCESSFUL`. A persistência física e integração com domínio/atividades permanecem etapas posteriores.


## Trilha de atividade motora — Sphere em seu habitat

**Sequência aprovada em 2026-11-29:**

1. **Habitat visual — ajuste de escala implementado; validação pendente.** Corpo, face, contorno e efeitos foram reduzidos juntos para 50% da composição anterior, preservando proporções. A flutuação vertical suave permanece decorativa.
2. **Sistema motor — implementação inicial adicionada; validação Fedora e Moto G06 pendentes.** `SphereMotor` no domínio Kotlin/JVM oferece aceleração 2D, velocidade vetorial máxima, amortecimento exponencial, limites internos do habitat e reflexão com restituição. O serviço executa a integração a 30 Hz durante a sessão e publica `MotorState`; a renderização acompanha a posição. `MotorCommand` aceita entradas normalizadas [-1, 1] por eixo. A fonte permanece neutra até a etapa 3 conectar saídas da SNN.
3. **Interface neural — planejado.** Conectar saídas motoras da SNN ao sistema motor por contratos explícitos.
4. **Percepção espacial — planejado.** Apresentar à rede posição, velocidade e informações sobre os limites do habitat.
5. **Aprendizado motor — planejado.** Integrar consequências da atividade à elegibilidade, modulação por recompensa e plasticidade, com experimentos controlados.
6. **Persistência motora — planejado.** Garantir que padrões aprendidos relevantes sobrevivam ao encerramento e à recriação de sessões, distinguindo pesos consolidados de memória episódica e estado transitório.

A implementação será incremental. O motor não escolhe trajetórias nem produz comandos autônomos. Enquanto a interface neural não for conectada na etapa 3, o runtime usa comando neutro e a Sphere permanece na posição inicial. A dinâmica física e o contrato de comando já estão implementados e podem ser testados isoladamente.

### Etapa 3 — interface neural-motora (implementação adicionada; validação pendente)

A atividade de disparos da SNN agora é decodificada em quatro populações motoras oponentes (esquerda, direita, cima e baixo). As taxas de disparo por população são normalizadas pelo tamanho do grupo e suavizadas no tempo de simulação; diferenças entre pares produzem comandos horizontais e verticais limitados a [-1, 1]. O scheduler publica, junto de cada frame de observação, todos os disparos ocorridos na janela — não apenas os do último tick. O serviço Android encaminha o comando decodificado ao SphereMotor, que continua responsável pela física e pelos limites do habitat.

A conexão usa os 500 neurônios atuais distribuídos deterministicamente entre os quatro grupos. A atividade espontânea/recurrente pode gerar deslocamento exploratório, mas isso **não representa intenção, percepção espacial ou comportamento aprendido**. STDP, homeostase e modulação por recompensa continuam desativadas no runtime Android; a próxima etapa será fornecer percepção espacial à rede. Testes unitários do decoder foram adicionados. **Validação Fedora e Moto G06 pendente.**


**Nota de calibração:** a primeira execução Fedora detectou saturação da saída do decoder com o ganho inicial. O ganho padrão foi reduzido de 1.5 para 0.01 e o teste agora verifica quantitativamente a dessaturação após cessarem os disparos. A correção aguarda nova execução Gradle.


## Atualização — validação neural-motora e início da percepção espacial (2026-11-30)

A etapa 3 da trilha motora está **validada funcionalmente no Moto G06**. Após sincronizar a correção do ganho do `NeuralMotorDecoder`, o usuário confirmou que os testes passaram e que `assembleDebug` foi concluído com sucesso. Na observação do aplicativo, a Sphere deslocou-se lentamente na diagonal inferior direita e permaneceu parada durante o restante da observação. O fator de tempo real ficou entre 0,08× e 0,11×. Esse resultado confirma o caminho de disparos neurais até o atuador, mas não demonstra navegação, intenção, aprendizagem motora ou diversidade comportamental. A causa do repouso permanece indeterminada. ADR-0018 registra o resultado.

**Etapa 4 — percepção espacial (implementação inicial adicionada; validação pendente):** `SpatialPerceptionEncoder` reserva 96 dos 500 neurônios em 12 populações sensoriais de oito células: posição X/Y, velocidade X/Y e proximidade das quatro bordas. Intensidades recrutam de zero a oito neurônios por canal. O serviço Android injeta o estado corporal atual como estímulo externo sustentado por uma janela de passos neurais, sincronizado com os frames do scheduler. Os 96 neurônios sensoriais são excluídos do readout motor direto, mas permanecem conectados à rede recorrente; os demais neurônios formam as populações motoras. O valor sensorial inicial é 32 nA por neurônio recrutado. Não há política de navegação, alvo ou recompensa. ADR-0019 registra a decisão e seus limites.

A implementação sensorial é uma primeira codificação de engenharia, não um modelo biológico validado. **Pendente:** testes focais e suíte Gradle no Fedora, `assembleDebug`, e observação no Moto G06 para verificar se a rede recebe feedback sem instabilidade ou comandos acumulados. O RTF de 0,08×–0,11× permanece registrado; nenhuma otimização de desempenho foi reaberta.


## Validação da percepção espacial — 2026-11-30

O mantenedor confirmou no Fedora 44: teste focal `SpatialPerceptionEncoderTest`, testes `:core:domain:test :core:neural:test`, suíte completa `./gradlew test` (123 tarefas) e `./gradlew assembleDebug`, todos com `BUILD SUCCESSFUL`.

No Moto G06, após instalar a APK, a Sphere retornou à posição central inicial, moveu-se novamente na diagonal inferior direita e permaneceu naquele canto durante aproximadamente dez minutos. A posição central após a atualização é esperada: o estado motor ainda é transitório e não é persistido entre recriações da sessão. O smoke test não apresentou falha visível reportada.

**Conclusão limitada:** a integração inicia e executa no dispositivo, mas ainda não há evidência de que a entrada sensorial altere eficazmente a atividade neural ou produza afastamento das bordas. A repetição da direção inferior direita, já observada antes da percepção espacial, reforça a necessidade de instrumentar a cadeia de entrada sensorial, disparos sensoriais e saída motora. Não aumentar a corrente de 32 nA nem adicionar desvio externo antes de obter essas medições. O RTF não foi reportado nesta observação.



## Instrumentação da cadeia sensório-motora espacial — implementação adicionada; validação pendente (2026-11-30)

A investigação da permanência da Sphere no canto recebeu instrumentação sem introduzir política de navegação:
- SpatialPerceptionEncoder oferece SpatialSensoryEncoding com recrutamento por cada um dos 12 canais; o caminho simples encode permanece para builds release.
- NeuralMotorDecoder expõe contagens de disparos e taxas suavizadas das populações L/R/U/D.
- Em builds DEBUG, NeuralSimulationService agrega por aproximadamente dez segundos: amostras de recrutamento por canal, estímulos aceitos pelo ator, quantidade de alvos neuronais, disparos das 96 células sensoriais, atividade/taxas motoras, posição, velocidade e tick.
- Uma linha SPATIAL_DIAG é emitida no Logcat por janela e o mesmo snapshot agregado aparece em um painel compacto no app em builds DEBUG. Rejeições de estímulo são registradas sem encerrar a coleta de frames.
- A aceitação do estímulo pelo ator não é tratada como prova de aplicação da corrente; os spikes sensoriais são medidos separadamente.

A corrente permanece em 32 nA; topologia, decoder e regras de aprendizagem não foram alterados. A instrumentação detalhada fica desativada em builds release. ADR-0020 registra a decisão. **Validação pendente:** testes focais, testes core, suíte completa, assembleDebug e coleta de linhas SPATIAL_DIAG no Moto G06. Correlação observada não deve ser interpretada isoladamente como causalidade.
