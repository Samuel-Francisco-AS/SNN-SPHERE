

### Decisão revisada: preservar prioridade por atividade (2026-12-04)

A pedido do mantenedor, a seleção espacialmente distribuída em grade 8×8 foi revertida. O orçamento visual volta a priorizar as sinapses com maior número de contribuições efetivas na janela temporal representada, com ordenação determinística por contagem decrescente e ID como desempate. A sinapse inspecionada continua reservada mesmo quando não está entre as 128 primeiras. Esta decisão substitui exclusivamente a estratégia de distribuição espacial descrita no registro anterior.

Permanecem os refinamentos puramente visuais: marcador pequeno, cauda curta e halo discreto; remoção do núcleo branco grande e do anel de chegada; ausência de pulsos quando ambos os extremos não estão visíveis/selecionados; traço estrutural sutil sob a atividade. O objetivo é destacar a atividade sináptica efetivamente mais intensa na janela, sem retornar ao estilo visual exagerado anterior.

Código: `e3d7c80`. Testes, compilação e validação do novo APK ainda pendentes.


### Encerramento da Etapa 2 — baseline funcional aceito (2026-12-05)

O mantenedor confirmou a instalação da versão visual refinada no Moto G06 e considerou o resultado satisfatório como ponto inicial, encerrando esta etapa por ora. Evidências acumuladas: atividade agregada aparece durante a reprodução; a seleção de sinapse apresenta estatísticas coerentes com a janela temporal; os marcadores foram reduzidos e suavizados; a política final preserva prioridade para as 128 sinapses mais ativas da janela, com reserva para a sinapse inspecionada; a atividade permanece vinculada às conexões estruturais visíveis.

**Estado:** Etapa 2 encerrada e aceita como baseline funcional inicial pelo mantenedor. Isso não significa validação exaustiva de todos os cenários de desempenho, zoom, playback reverso, janelas vazias ou execução em segundo plano. Esses casos permanecem como verificações/refinamentos futuros, sem bloquear o encerramento acordado. A Etapa 3 — plasticidade e mudanças causadas pelo aprendizado — pode avançar.

Versão de código visual aceita como baseline: commit `e3d7c80` (seleção por atividade restaurada) e commits de refinamento visual anteriores. Aceitação registrada em 2026-12-05 com base no teste manual do mantenedor.


### Etapa 3 — contrato de observabilidade da plasticidade aprovado (2026-12-05)

O mantenedor aprovou a combinação de reprodução temporal da evolução dos pesos e comparação A/B entre estados antes/depois da experiência. O contrato foi formalizado no ADR-0031. Define baseline de pesos no início da captura, eventos imutáveis de mudança com peso anterior/novo/delta e mecanismo explícito (STDP, homeostase ou recompensa), amostras limitadas de elegibilidade separadas do peso, reconstrução por cursor, comparação por ID estável, limites de memória e contadores explícitos de descarte.

A decisão não habilita mecanismos de plasticidade no runtime Android nem altera regras de aprendizagem. STDP, homeostase e modulação por recompensa continuam opt-in; a interface deverá mostrar ausência de dados quando não estiverem ativos. O próximo trabalho é implementar os contratos/buffers e instrumentar todas as rotas reais de mutação sem interferir na dinâmica neural. Nenhuma implementação ou validação de dispositivo é declarada nesta decisão.


### Etapa 3 — primeira entrega do contrato de captura (2026-12-05)

Implementada a primeira fatia do registro de plasticidade:
- Contratos imutáveis para baseline de pesos efetivos, evento de mudança e enumeração explícita de mecanismo (STDP, HOMEOSTASIS, REWARD_MODULATION).
- Buffer circular de arrays primitivos, com materialização de eventos somente em snapshot e contador explícito de eventos descartados.
- Captura opt-in no `SpikingNeuralNetwork`, com baseline vinculado ao fingerprint da topologia e pesos efetivos no tick/tempo inicial.
- Instrumentação das mutações de peso efetivas nos caminhos STDP (pair-based e nearest-neighbor), homeostase e aplicação de recompensa.
- Função de reconstrução por cursor que valida continuidade da cadeia de pesos em vez de aceitar histórico inconsistente.
- Testes unitários adicionados para capacidade/descarte/ordem, reconstrução temporal e rejeição de histórico descontínuo.

**Limites desta entrega:** a captura é oferecida por handle do core, mas ainda não foi conectada ao ciclo de vida do `TemporalRecordingBuffer`/scheduler nem propagada ao módulo domain/app. Elegibilidade ainda não tem amostragem temporal. A atualização interna genérica e restauração de estado aprendido não são classificadas como mecanismos de plasticidade; inicialização/restauração ficam fora da trilha de aprendizagem da gravação. Portanto, esta é uma primeira entrega de core, não a integração completa nem uma funcionalidade pronta para a UI.

Arquivos: `SynapticPlasticityRecording.kt`, `SpikingNeuralNetwork.kt` e `SynapticPlasticityRecordingTest.kt`. Commits: `004dfde`, `7e4425c`, `8d1b207`, `a78e6ce`, `214f517`. Testes e compilação ainda precisam ser executados no Fedora; não há validação de dispositivo nesta entrega.


### Etapa 3 — validação local da primeira entrega de core (2026-12-05)

O mantenedor atualizou a branch `feat/neural-observatory-2d` via `git pull --ff-only` (avanço local de `e5b590f` para `e783233`) e executou os testes dos módulos neural e domain. O teste de `:core:neural:test` aparentou demora na primeira tentativa e foi cancelado; na segunda execução concluiu com **BUILD SUCCESSFUL** em 8min06s. O mantenedor reportou os testes como aprovados. Não foi relatada compilação de APK nem validação em dispositivo para esta entrega.

**Evidência:** saída de terminal compartilhada pelo mantenedor nesta conversa em 2026-12-05. A aprovação cobre os testes automatizados executados, não a integração da captura com `TemporalRecordingBuffer`/scheduler/domain/app, que permanece pendente.

**Próxima etapa:** integrar o handle de captura ao ciclo de vida da gravação temporal, propagar os dados imutáveis para snapshots e implementar amostragem temporal limitada de elegibilidade, com testes de integração e de não interferência na dinâmica neural.


### Etapa 3 — integração da captura à gravação temporal (2026-12-05)

Implementada a segunda fatia da Etapa 3:
- O SimulationScheduler inicia a captura de plasticidade no mesmo limite em que inicia a gravação temporal, usando o estado efetivo da rede como baseline.
- A captura permanece anexada durante pausas e retomadas; é encerrada em Stop, Shutdown ou falha do ator. A pausa congela a gravação temporal, mas não destrói a sessão de captura, preservando a continuidade ao retomar.
- TemporalRecordingBuffer agora agrega baseline, eventos de mudança de peso e contadores de descarte ao snapshot imutável.
- Elegibilidade não nula é amostrada somente em fronteiras de observação, com janela temporal e buffer limitado independente; zero não é sintetizado quando não há traço ativo.
- Os modelos de domínio e a projeção do serviço Android foram ampliados para transportar baseline, eventos, mecanismo, elegibilidade e contadores sem expor tipos internos do core.
- Adicionado teste de integração do scheduler cobrindo baseline, evento de recompensa, amostra de elegibilidade e encerramento congelado.

**Limites:** não há interface visual de plasticidade nem reprodução de pesos/A-B ainda. A captura continua sendo observabilidade passiva e não habilita mecanismos novos; a rede Android mantém suas configurações atuais. Testes desta segunda fatia, compilação e APK ainda não foram executados/validados pelo mantenedor. Revisar especialmente pausa/recompensa, continuidade após resume, custo do snapshot e contadores rolling-window.

Commits desta fatia: 7c62be1, 38f7bed, 5656fed, 924df23, 0e8c2f1, eb685c6.


Refinamento da segunda fatia: a amostragem de elegibilidade agora exige avanço positivo do relógio de simulação entre limites, evitando duplicar amostras de duração zero quando Pause e Stop ocorrem sem tick intermediário. Commit: d236343.


### Etapa 3 — primeira validação da integração temporal (2026-12-05)

O mantenedor atualizou a branch local de `e783233` para `1e6e630` e executou `./gradlew :core:neural:test`, `:core:domain:test` e `:app:assembleDebug`. O módulo neural executou 145 testes e apresentou uma falha no teste novo `SimulationSchedulerTest.temporalRecordingOwnsPlasticityBaselineEventsAndEligibilitySnapshots`; os demais 144 testes passaram. O módulo domain concluiu com **BUILD SUCCESSFUL** e `:app:assembleDebug` também concluiu com **BUILD SUCCESSFUL**.

**Estado:** integração ainda não aprovada. A falha precisa ser diagnosticada pela mensagem de asserção no XML/HTML do relatório Gradle antes de alterar o teste ou a implementação. A compilação do APK confirma compatibilidade de compilação, não validação em dispositivo.

**Evidência:** saída de terminal compartilhada pelo mantenedor em 2026-12-05. Próximo passo: identificar o valor esperado/obtido da asserção falha e corrigir a causa no scheduler ou na amostragem, preservando a semântica de elegibilidade e os limites de observabilidade passiva.


### Diagnóstico e ajuste do teste de integração de plasticidade (2026-12-05)

O XML do Gradle localizou a falha na asserção de existência de `eligibilitySnapshots` para a sinapse `ex` (linha 328 do teste). Baseline e evento de alteração de peso estavam presentes; a gravação não continha amostra de elegibilidade porque o teste iniciava e pausava o scheduler imediatamente, sem garantir avanço do relógio até uma fronteira de observação. A implementação amostra elegibilidade apenas quando o tempo de simulação avança, portanto o teste dependia de uma corrida entre o comando Pause e o primeiro tick.

**Ajuste:** o teste agora aguarda explicitamente um frame cujo tick seja maior que o tick inicial da rede antes de pausar e aplicar recompensa. Isso torna determinística a condição temporal que o teste pretende validar, sem enfraquecer a asserção nem alterar a dinâmica neural ou a política de amostragem. Commit: `cdb2845`.

**Estado:** correção publicada; testes ainda precisam ser reexecutados pelo mantenedor. A causa foi identificada no sincronismo do teste, não há evidência nesta execução de defeito no mecanismo de captura em si.


### Etapa 3 — integração temporal validada por testes e compilação (2026-12-05)

O mantenedor atualizou a branch local de `1e6e630` para `a094f95`, incorporando o ajuste de sincronismo do teste de elegibilidade, e repetiu a validação completa:
- `./gradlew :core:neural:test` — **BUILD SUCCESSFUL** (145 testes na execução anterior que revelou a corrida; a execução corrigida concluiu com sucesso em 8min05s).
- `./gradlew :core:domain:test` — **BUILD SUCCESSFUL**.
- `./gradlew :app:assembleDebug` — **BUILD SUCCESSFUL** (103 tarefas concluídas/atualizadas).

A falha anterior foi resolvida aguardando o primeiro avanço efetivo de tick antes da pausa no teste de integração. A asserção de amostra de elegibilidade foi mantida. Assim, a integração da captura de plasticidade com scheduler, gravação temporal, domínio e projeção Android está validada por testes automatizados e compilação do APK.

**Limites ainda vigentes:** não houve validação manual do APK em dispositivo; não existe ainda UI de reprodução temporal dos pesos nem comparação A/B. Esta aprovação não demonstra, por si só, que mecanismos de plasticidade estejam habilitados na configuração Android nem que tenham ocorrido alterações de peso em uma sessão real. A próxima fatia pode avançar para a apresentação dos dados capturados no Observatório, começando pela inspeção/reprodução temporal dos pesos e mantendo a comparação A/B baseada em IDs estáveis.

**Evidência:** saída de terminal compartilhada pelo mantenedor nesta conversa em 2026-12-05; branch atualizada até `a094f95`.

### Etapa 3 — primeira fatia de reprodução visual dos pesos (2026-12-05)

Implementada a primeira apresentação visual da trilha de plasticidade no Neural Observatory:
- O domínio reconstrói o peso efetivo no cursor temporal aplicando, em ordem, os eventos retidos ao baseline da sessão.
- Uma cadeia descontínua é omitida em vez de produzir um peso plausível, porém incorreto. Se o buffer global descartou qualquer evento, a reconstrução temporal de pesos é desabilitada para toda a gravação: sem os IDs descartados, não é possível excluir uma sequência evictada que tenha retornado ao valor do baseline.
- O Observatório usa a linha do tempo de gravação já existente para percorrer os pesos; a reprodução permanece somente leitura e só apresenta a camada de plasticidade quando a gravação está congelada.
- Até 128 sinapses com maior variação absoluta desde o baseline recebem sobreposição visual; a sinapse selecionada tem prioridade. Verde representa aumento de peso e rosa representa redução; polaridade excitatória/inibitória mantém sua codificação independente.
- A inspeção de uma sinapse apresenta peso estrutural inicial, peso no início da gravação, peso reconstruído no cursor, delta assinado e último mecanismo retido. Elegibilidade é apresentada em linha separada como sinal transitório.
- Reconstrução e leitura de eventos são atualizadas em cadência limitada a 20 Hz, sem reduzir a cadência normal do restante do Observatório.

Foram adicionados testes de domínio para reconstrução em diferentes cursores, preservação do baseline, identificação do mecanismo mais recente, histórico descontínuo e perda de eventos por limite do buffer.

**Limites:** esta fatia ainda não implementa seleção de dois cursores nem comparação A/B. A camada de pesos é um overlay de mudança desde o baseline; não representa uma causalidade comportamental. A compilação e os testes desta nova fatia ainda precisam ser executados pelo mantenedor no Fedora, seguidos de validação visual no Moto G06.

Commits de implementação: `b44ed06`, `e0739a7`, `36bd3aa`, `41111bf`, `2347f00`, `7eae8ac`, `648e21b`, `b80c986`, `5c6831f`.


Correção de conservadorismo da reprodução: após qualquer descarte no buffer de eventos de peso, o domínio agora desabilita a reconstrução da gravação inteira, pois os IDs dos eventos evictados não são conhecidos e uma sequência perdida poderia retornar ao peso inicial. Teste atualizado para exigir mapa vazio nesse cenário. A UI também explicita o timestamp efetivo da reconstrução amostrada a 20 Hz. Commits adicionais: `f434d4a`, `fc6f6d9`, `68c99f8`, documentação `601c98c` e `7c57f8f`; refinamento de mensagens de estado da UI `e6d3fb0`.

O cursor de reconstrução amostrado a 20 Hz é alinhado ao tempo do baseline da própria gravação, não ao zero global da simulação, preservando a referência temporal quando a captura começa após a simulação já ter avançado. Commit: `157710e`.


### Correção de compilação da primeira UI de reprodução de plasticidade (2026-12-05)

A primeira validação local da fatia visual encontrou erro Kotlin em `NeuralObservatoryScreen.kt`: o compilador não permite smart cast de `recording.synapticWeightBaseline` após teste de nulidade porque a propriedade pública é definida em outro módulo e não é estável para esse refinamento entre módulos.

**Correção:** a UI captura a propriedade em uma variável local (`displayedWeightBaseline`) e usa essa referência estável no teste de nulidade e na leitura de `entries`. A alteração é restrita à segurança de nulidade/compilação; não modifica reconstrução temporal, seleção de pesos ou comportamento visual.

**Evidência recebida:** `./gradlew :core:domain:test` — **BUILD SUCCESSFUL**; `:feature:neural:compileDebugKotlin` — falhou exclusivamente no smart cast descrito; `:app:assembleDebug` não chegou a validar a entrega porque a compilação do módulo de interface falhou. Correção publicada; testes, compilação do módulo e APK precisam ser repetidos pelo mantenedor.



### Etapa 3 — primeira UI de reprodução de pesos validada por testes e compilação (2026-12-05)

Após a correção do smart cast em `NeuralObservatoryScreen.kt` (commits `1ae562b` e `ed06884`), o mantenedor atualizou a branch local de `0a92134` para `ed06884` e repetiu a validação:

- `./gradlew :core:domain:test` — **BUILD SUCCESSFUL**.
- `./gradlew :feature:neural:compileDebugKotlin` — **BUILD SUCCESSFUL**.
- `./gradlew :app:assembleDebug` — **BUILD SUCCESSFUL**.

**Estado:** a primeira fatia de reprodução visual da plasticidade está validada por testes de domínio e compilação do módulo de interface e do APK. A falha de compilação anterior foi resolvida com captura da baseline em variável local estável; não houve alteração na semântica de reconstrução temporal.

**Ainda pendente:** instalação e validação manual no Moto G06. Verificar se uma gravação congelada apresenta pesos reconstruídos no cursor, mudanças de fortalecimento/enfraquecimento, inspeção da sinapse selecionada e aviso conservador quando há eventos descartados. Também confirmar que sessões sem mudanças reais não sugerem plasticidade inexistente. A comparação A/B permanece bloqueada até essa validação visual.

**Evidência:** saída de terminal compartilhada pelo mantenedor em 2026-12-05. APK compilado; execução em dispositivo ainda não declarada.


### Etapa 3 — validação visual inicial da reprodução de plasticidade: histórico insuficiente (2026-12-05)

O mantenedor instalou a primeira UI de reprodução temporal no Moto G06 e compartilhou captura de uma gravação pausada. A inspeção visual não mostrou alterações de peso/aprendizado; os próprios indicadores da gravação explicam por que essa execução não permite avaliar a plasticidade:

- Buffer de eventos de plasticidade: **5.549.339 eventos descartados**.
- Reconstrução no cursor exibido (7.704 ms): **0/10.570 pesos reconstruídos**, **0 alterados desde o início** e zero sinapses com eventos disponíveis até aquele ponto.
- Buffer de correntes: **8.659.666 correntes descartadas**.
- A captura também mostra 409 amostras, 11.820 spikes e 10 janelas sinápticas; estes números são contexto da gravação, não evidência de mudanças de peso.

A reconstrução global é deliberadamente desabilitada quando há qualquer descarte de eventos de peso, pois os IDs dos eventos perdidos não são conhecidos e uma sequência removida poderia incluir alterações que depois retornaram ao baseline. Portanto, os zeros exibidos não demonstram ausência de mutações de plasticidade no motor: demonstram que o histórico retido é insuficiente para reconstruir ou provar essas mutações. A validação visual da reprodução temporal fica **inconclusiva/não aprovada**; a comparação A/B continua bloqueada.

O mantenedor também relatou queda de desempenho da simulação em tempo real nesta implantação. O problema de desempenho foi explicitamente separado desta investigação e será tratado posteriormente, sem misturar otimizações com o diagnóstico da perda de histórico.

**Próxima direção técnica:** investigar primeiro a taxa de geração e a política/capacidade dos buffers de eventos de plasticidade, distinguindo eventos realmente produzidos de eventos descartados; verificar se mecanismos de mutação de peso estão ativos na configuração Android e se produzem alterações efetivas; reduzir ou agregar o custo/volume do histórico sem perder a capacidade de reconstrução correta. Não aumentar limites de memória indiscriminadamente nem inferir aprendizado a partir de spikes/correntes. Repetir a validação em uma gravação curta controlada, com contadores de eventos produzidos, retidos e descartados e confirmação explícita de mecanismos ativos. A questão de desempenho permanece como trabalho posterior separado.

**Evidência:** captura de tela e relato manual do mantenedor em 2026-12-05, durante execução no Moto G06. Não foram fornecidos nesta etapa logs internos que confirmem se houve mutações efetivas de peso ou quais mecanismos estavam habilitados.
