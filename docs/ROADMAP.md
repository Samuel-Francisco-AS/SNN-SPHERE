# Trilha de integração sensório-motora adotada — 2026-11-30

A rodada de reconhecimento estrutural e causal foi encerrada. A análise integrada está em [relatório consolidado](experiments/2026-11-30-integrated-sensorimotor-analysis-and-implementation-proposal.md), e a decisão arquitetural foi registrada em [ADR-0026](adr/0026-explicit-sensorimotor-population-layout.md).

**Diagnóstico de referência:** conectividade estrutural ampla não resultou em efeito motor direcional detectável; os alvos sensoriais foram recrutados, mas a influência estrutural direta foi predominantemente inibitória no perfil avaliado; as quatro populações motoras tinham graus médios de entrada próximos; o decoder anterior distribuía arbitrariamente todos os neurônios não sensoriais; e os canais de velocidade não representavam os pequenos movimentos observados devido ao truncamento do recrutamento.

**Sequência aprovada:**

1. **Etapa 1 — papéis explícitos e readout motor tipado.** Layout determinístico Sphere 500: 96 sensoriais E; quatro saídas motoras E com 28 neurônios cada; núcleo associativo com 142 E e 150 I. O decoder deve receber somente os IDs explícitos das quatro saídas. Estado: código e testes publicados; validação Fedora confirmada pelo mantenedor em 2026-11-30 (testes focais, core, suíte completa e assembleDebug). Validação comportamental Android ainda pendente.
2. **Etapa 2 — topologia sensório-associativa-motora.** Implementada e validada pelo mantenedor em 2026-11-30: teste focal `NetworkTopologyProfileTest`, módulos core, suíte `./gradlew test` e `./gradlew assembleDebug` passaram no Fedora. Observação comportamental no Moto G06 e validação causal permanecem pendentes.
3. **Etapa 3 — codificação sensorial contínua.** Implementada e validada pelo mantenedor em 2026-11-30. A auditoria seguinte encontrou concentração no prefixo de cada canal; a distribuição circular por canal foi adicionada em ADR-0030 e aguarda nova validação local.
4. **Etapa 4 — validação multivariada.** Executada e analisada em 2026-11-30 (ADR-0029): a codificação sensorial e a alteração associativa foram observadas; a saída motora permaneceu próxima da chance, coerente com o fan-out estrutural simétrico.
5. **Etapa 5 — observação no Moto G06.** Validar circuito fechado sem inferir intenção ou aprendizagem somente a partir de movimento.
6. **Etapa 6 — plasticidade gradual.** STDP, homeostase e recompensa só após transmissão e estabilidade demonstradas.
7. **Trilha separada:** profiling e otimização do fator de tempo real.

**Restrições preservadas:** não aumentar corrente sensorial para compensar arquitetura; não ativar aprendizagem nesta primeira etapa; não inserir política fixa de navegação/evitação; não interpretar alcance topológico como transmissão; manter performance como eixo separado.

---

## Investigação automatizada da saturação — implementada e validada (2026-11-30)

O teste determinístico `SpontaneousRecurrentActivityExperimentTest` em `:core:neural` substitui a transcrição manual do painel Android. Usa 500 neurônios, seed fixa (91104), 4.000 passos por cenário e quatro janelas de 1.000 passos. Compara recorrência + drive de 2 Hz, recorrência + 0.5 Hz, recorrência sem drive (0 Hz) e controle sem conexões recorrentes com drive de 2 Hz.

O mantenedor confirmou `BUILD SUCCESSFUL` no teste focal no Fedora 44 e forneceu o CSV gerado em `build/reports/experiments/spontaneous-recurrent-activity.csv`. Os resultados completos estão em [relatório automatizado](experiments/2026-11-30-spontaneous-recurrent-activity.md).

**Resultado central:** recorrência + 2 Hz levou a taxa populacional média a 326.7025 Hz, com 100% dos neurônios ativos e 98.4% acima de 90% do teto refratário em todas as janelas. O controle sem recorrência e com o mesmo drive ficou em 2.0165 Hz, sem células próximas do teto. Com recorrência + 0.5 Hz, a média foi 0.465 Hz e não houve saturação. Sem drive, partindo do repouso, a rede permaneceu silenciosa.

A evidência aponta para amplificação recorrente muito intensa na configuração de 2 Hz e comportamento não linear entre 0.5 e 2 Hz. Não identifica o mecanismo sináptico exato nem localiza o limiar. O silêncio em 0 Hz não testa resposta a uma perturbação inicial; o controle desconectado não é topologicamente equivalente. Não foram alterados parâmetros do runtime Android, corrente sensorial de 32 nA, decoder ou política motora.

**Próxima investigação:** varrer valores intermediários de drive com controles desconectados pareados e testar um pulso externo breve seguido de drive zero para medir persistência/decadência da atividade. A investigação continua no core automatizado, sem exigir transcrição manual do dispositivo. ADR-0021 registra decisão, validação e limites.


## Segunda investigação automatizada — limiar e persistência (implementada e validada em 2026-11-30)

Adicionado o teste `RecurrentThresholdAndPersistenceExperimentTest` em `:core:neural`, sem alterar o runtime Android.

**Varredura de drive:** 0.5, 0.75, 1.0, 1.25, 1.5, 1.75 e 2.0 Hz por neurônio, cada nível comparando a mesma seed e parâmetros numa rede recorrente (p=0.08) e num controle sem sinapses recorrentes (p=0). Cada cenário tem três janelas de 1.000 passos.

**Persistência após perturbação:** compara redes com drive espontâneo desligado, aplicando um pulso de 32 nA por um passo a 100 neurônios excitatórios (25% da população excitatória), seguido por 3 segundos sem drive. Acompanha a atividade em 12 janelas de 250 passos. O controle desconectado deve cessar os disparos depois da janela inicial; a rede recorrente não tem resultado presumido.

A varredura escreve `build/reports/experiments/recurrent-drive-threshold-sweep.csv` e o protocolo de pulso escreve `build/reports/experiments/recurrent-pulse-persistence.csv`, em arquivos separados para evitar sobrescrita ao executar ambos os testes na mesma tarefa Gradle. Métricas incluem spikes totais e por classe, taxas populacional/excitatória/inibitória, fração ativa, fração próxima do teto e máxima taxa individual. ADR-0022 documenta protocolo e limitações.

**Resultados:** a faixa de transição ficou delimitada entre 1.25 e 1.50 Hz/neuron nesta configuração. Em 1.50 Hz, a taxa recorrente sobe de 1.476 Hz na primeira janela para 125.884 Hz na segunda e 331.852 Hz na terceira; controles desconectados permanecem próximos ao drive e não saturam. No protocolo de pulso, 100 alvos excitadores recebem o pulso inicial; a rede recorrente permanece em aproximadamente 332 Hz durante os 3 s observados, com toda a população ativa, enquanto o controle desconectado fica em silêncio após a janela inicial. A persistência é real neste protocolo, mas ocorre em saturação extrema. Isso não prova memória funcional, comportamento adaptativo ou validade biológica.

O mantenedor confirmou no Fedora 44 o teste focal, `:core:domain:test :core:neural:test`, a suíte completa (`123 actionable tasks`) e `assembleDebug`, todos com `BUILD SUCCESSFUL`. Os resultados detalhados estão em [relatório da segunda investigação](experiments/2026-11-30-recurrent-threshold-and-persistence.md) e ADR-0022. O experimento não altera parâmetros do aplicativo, corrente sensorial, decoder ou política motora.


## Bateria final antes da implementação de soluções — concluída (2026-11-30)

O mantenedor executou `FinalRecurrentDynamicsExperimentTest` no Fedora 44 e forneceu o CSV único com 324 registros de nove variantes, duas seeds e três protocolos. O teste focal, `:core:domain:test :core:neural:test`, `./gradlew test` (123 tarefas) e `./gradlew assembleDebug` foram concluídos com `BUILD SUCCESSFUL`.

**Resultado central:** a baseline não satura com drive espontâneo de 0.5 ou 1.25 Hz, mas um pulso breve de 32 nA inicia atividade autossustentada próxima do teto (~332.5 Hz). Alterações isoladas de fração E, conectividade, pesos, decaimento ou atraso reduzem a severidade, mas não eliminam o regime saturado.

A única variante estável após o pulso nos dois seeds foi a combinação de amortecimento: fração E 0.7, conectividade E/I 0.06/0.12, pesos E/I 1.0/2.0 nA, decaimento 3 ms e atraso 2 passos. Após ativar os 87 alvos, a primeira janela teve ~0.70 Hz e as janelas posteriores ficaram silenciosas. Porém, essa configuração também reduz as taxas nos protocolos de drive para 0.396 Hz (0.5 Hz) e 0.813 Hz (1.25 Hz), portanto responsividade deve ser preservada na implementação.

O relatório completo está em [experimento final de dinâmica recorrente](experiments/2026-11-30-final-recurrent-dynamics.md), e ADR-0023 foi atualizado com a decisão e os limites. **A rodada ampla de investigação está encerrada.** Próxima etapa: implementar a combinação como candidata controlada e reversível, mantendo baseline para comparação; não ativar automaticamente no runtime Android. A aceitação precisa combinar ausência de saturação autossustentada com atividade e resposta útil aos estímulos.

Nenhum parâmetro do runtime Android, corrente sensorial, decoder, política motora ou ativação de plasticidade foi alterado nesta bateria.


## Perfis de dinâmica recorrente — implementação adicionada; validação pendente

Adicionado `NetworkDynamicsProfile` em `:core:neural`, com dois perfis explícitos:

- `BASELINE` preserva os parâmetros históricos da fábrica e continua sendo o padrão das chamadas existentes.
- `COMBINED_DAMPING` aplica fração E 0.7, conectividade E/I 0.06/0.12, pesos E/I 1.0/2.0 nA, decaimento 3 ms e atraso de dois passos.

A sobrecarga `Network200Factory.create(seed, profile, ...)` permite selecionar o perfil sem perder a API de baixo nível para experimentos com parâmetros individuais. Foi adicionado `NetworkDynamicsProfileTest` para comparar os perfis em duas seeds, verificar equivalência dos parâmetros e medir persistência pós-pulso e resposta a drive de 0.5/1.25 Hz.

**Critérios de aceitação:** baseline reproduz saturação persistente no protocolo de pulso; o perfil combinado extingue a atividade após a janela inicial; e mantém atividade mensurável nos dois níveis de drive sem aproximação do teto refratário.

**Validação automatizada:** o mantenedor confirmou em 2026-11-30 que `NetworkDynamicsProfileTest`, `:core:domain:test :core:neural:test`, a suíte global (`123 actionable tasks`) e `assembleDebug` passaram no Fedora 44.

**Seleção temporária no Android:** `NeuralSimulationService` agora solicita explicitamente `COMBINED_DAMPING` para a próxima validação no Moto G06. A escolha fica isolada no ponto de composição do serviço; `Network200Factory` e chamadas legadas continuam com `BASELINE` como padrão. O serviço registra o perfil ativo no Logcat.

A persistência também é separada por perfil: `BASELINE` continua usando `learned-network-state.bin`, preservando os pesos já existentes; `COMBINED_DAMPING` usa `learned-network-state-combined-damping.bin` e começa sem importar pesos de uma topologia diferente. Isso evita falha de fingerprint ou mistura acidental de aprendizado entre perfis.

**Validação no dispositivo pendente:** instalar o novo APK, confirmar no Logcat a linha `Selected network dynamics profile: COMBINED_DAMPING`, e observar atividade neural, RTF, movimento e resposta aos estímulos espaciais. STDP, homeostase, recompensa, corrente sensorial (32 nA), decoder e política motora não foram alterados. ADR-0024 registra a decisão.


## Experimento pareado de causalidade sensório-motora — protocolo implementado (2026-11-30)

Adicionado `SensorimotorCausalityExperimentTest` em `:core:neural`. O protocolo compara 30 seeds pareadas e quatro condições no perfil `COMBINED_DAMPING`: controle sem estímulo, pulso em `POSITION_RIGHT`, pulso em `POSITION_LEFT` e ativação sensorial não direcional. Usa 500 neurônios, drive espontâneo de 2 Hz (igual ao default atual do serviço), pulso de 32 nA por um passo, 250 passos de aquecimento e janelas pré/pós de 250 passos.

O teste mede taxa motora total, balanços RIGHT-LEFT e DOWN-UP, disparos sensoriais e taxa global. Calcula contrastes pareados por seed e intervalos de confiança aproximados de 95%. O teste não exige que a hipótese direcional seja confirmada: resultado nulo ou inespecífico também informa a próxima decisão.

CSV único: `core/neural/build/reports/experiments/sensorimotor-causality.csv`. Protocolo e limites em [relatório de causalidade sensório-motora](experiments/2026-11-30-sensorimotor-causality.md) e ADR-0025.

**Estado:** implementação publicada na branch; execução do teste focal, suíte completa, build Android e inspeção dos resultados pendentes de validação local. Nenhum parâmetro do runtime, decoder, encoder ou mecanismo de plasticidade foi alterado.

## Etapa 2 — topologia associativa implementada e validada (2026-11-30)

A fábrica recebeu o perfil independente `NetworkTopologyProfile.SPHERE_SENSORIMOTOR_V1`, aplicado no runtime de 500 neurônios em conjunto com o layout explícito:

- sensoriais E → associativos E/I (`p=0,12`);
- recorrência associativa E → associativo (`p=0,06`) e I → associativo (`p=0,03`);
- associativos E → cada saída motora com quatro alvos por fonte; associativos I → cada saída com dois alvos por fonte;
- fan-out estratificado por fonte: cada neurônio associativo envia o mesmo número de conexões para LEFT, RIGHT, UP e DOWN, com alvos sorteados pela seed;
- sem projeções sensoriais diretas para motores, sem conexões motor-motor e sem feedback motor-associativo nesta versão.

O perfil topológico é separado do perfil de dinâmica e exige layout explícito. Chamadas legadas sem perfil preservam o gerador global aleatório. O runtime Android passa a usar arquivos de pesos separados por perfil de dinâmica e topologia; os arquivos anteriores permanecem intactos.

Testes estruturais adicionados em `NetworkTopologyProfileTest` verificam famílias de projeção permitidas, entrada sensorial no núcleo, projeções associativas para as quatro saídas, recorrência E/I, simetria exata do fan-out e peso assinado agregado, determinismo por seed e exigência de layout. ADR-0027 registra parâmetros, limites e decisão.

**Validação Gradle/Fedora confirmada pelo mantenedor em 2026-11-30:** `NetworkTopologyProfileTest`, `:core:domain:test :core:neural:test`, `./gradlew test` e `./gradlew assembleDebug` passaram. Observação no Moto G06 e análise causal/multivariada da etapa 4 continuam pendentes. STDP, homeostase e recompensa permanecem desativadas.


## Etapa 3 — codificação sensorial contínua implementada (2026-11-30)

O encoder `SpatialPerceptionEncoder` deixou de truncar diretamente `intensidade × 8`. Agora mantém um acumulador fracionário independente por canal e distribui o recrutamento ao longo das amostras (pulse-density / error-diffusion coding). A intensidade normalizada original também é exposta em `SpatialSensoryEncoding.signalIntensityPerChannel`; `reset()` limpa a memória temporal do encoder.

A escolha preserva o contrato atual do scheduler: o serviço continua enviando pulsos de 32 nA, sem aumentar amplitude ou modificar o motor neural. Para uma velocidade de 0,006 com máximo 0,42, a intensidade é aproximadamente 0,0143; em uma população de oito células, isso equivale a cerca de 0,114 recrutamentos por amostra, em vez de zero permanente. O intervalo físico entre pulsos depende da cadência real de amostragem.

Testes adicionados/atualizados em `SpatialPerceptionEncoderTest` cobrem a intensidade contínua, preservação de baixa velocidade ao longo de 100 amostras, independência dos canais, reset e compatibilidade dos canais de posição/borda. ADR-0028 registra decisão, alternativas e limites.

**Validação Fedora confirmada pelo mantenedor em 2026-11-30:** teste focal `SpatialPerceptionEncoderTest`, módulos core, suíte `./gradlew test` e `./gradlew assembleDebug` passaram. A implementação matemática não prova transmissão ou resposta útil na SNN; a etapa 4 mede atividade por neurônio e separação multivariada.


## Etapa 4 — protocolo multivariado publicado; execução pendente (2026-11-30)

Foi adicionado `SensorimotorMultivariateExperimentTest` em `:core:neural`, com dependência de teste para utilizar o `SpatialPerceptionEncoder` de produção. Diferentemente da bateria causal anterior, o protocolo constrói a combinação efetivamente adotada: 500 neurônios, `COMBINED_DAMPING`, `sphere500()` e `SPHERE_SENSORIMOTOR_V1`.

O desenho compara 12 seeds pareadas e cinco condições no centro do habitat: repouso, velocidades horizontais lentas (±0,006) e rápidas (±0,21). Cada condição executa 250 passos de aquecimento e 400 passos de registro, aplicando 32 nA por um passo aos IDs retornados pelo encoder a cada amostra de 1 ms.

O teste registra atividade de cada neurônio, taxas sensoriais/associativas/motoras, balanços direcionais, recrutamento e disparos dos alvos, taxa máxima individual e fração acima de 450 Hz. Uma classificação nearest-centroid com validação leave-one-seed-out estima separabilidade das cinco condições em cada população, com chance nominal de 20%; o classificador é somente ferramenta offline e nunca controla o runtime.

Artefatos: `sensorimotor-multivariate-summary.csv` e `sensorimotor-neuron-activity.csv` em `core/neural/build/reports/experiments/`. ADR-0029 registra protocolo, parâmetros e limites. **Estado:** código/documentação publicados; teste focal, suíte geral, build Android e análise dos resultados ainda aguardam execução no Fedora. Nenhuma resposta funcional ou separação é presumida.


## Auditoria causal compacta antes da plasticidade — implementação publicada (2026-11-30)

A etapa multivariada (ADR-0029) confirmou atividade sensorial e associativa, mas não separação motora direcional útil. A revisão do encoder também encontrou concentração dos pulsos no prefixo das populações de oito células. Foi implementada distribuição circular independente por canal, preservando intensidade, quantidade média e corrente.

A nova auditoria `SensorimotorTransmissionAuditTest` compara seis seeds × cinco condições × dois modos (intacto/ablação associativo→motor), com drive espontâneo zero para isolar a entrada sensorial. Verifica silêncio motor após ablação, recrutamento e distribuição por neurônio, e simetria estrutural das quatro saídas. Os relatórios são compactos e separados em resumo, distribuição populacional, estrutura e contrastes direcionais pareados.

A topologia atual fornece por saída 568 arestas E e 300 I, com soma de peso assinado -32 nA; os quatro grupos recebem os mesmos totais e não há projeção sensorial direta para motor. Essa simetria é um limite de projeto explícito, não evidência isolada de uma falha de propagação.

**Escopo encerrado e validado (2026-11-30):** seis seeds, cinco condições e duas variantes pareadas executadas; os quatro CSVs estão versionados em `docs/experiments/data/sensorimotor-transmission-audit/` (commit `1108e93`). Os testes focais, módulos core, suíte geral e `assembleDebug` passaram no Fedora 44.

**Conclusões:** o encoder distribui os recrutamentos entre as oito células do canal; estímulos rápidos, mas não lentos, ativam o núcleo associativo; a ablação associativo→motor elimina todos os spikes motores, confirmando dependência causal da projeção. A topologia intacta produziu 21 spikes motores em 12 condições rápidas e um indício horizontal alinhado ao estímulo em quatro de seis seeds, porém a saída permanece esparsa e não constitui política motora funcional. A métrica global de concentração sensorial top-10% requer cautela porque somente oito de 96 sensores são estimulados por condição. ADR-0030 e `docs/IMPLEMENTATION-STATUS.md` registram a análise detalhada.

Não iniciar varredura adicional de parâmetros nesta etapa. Próxima trilha: avançar para plasticidade controlada e reversível, mantendo a topologia atual como baseline experimental; exigir evidência comportamental antes de afirmar aprendizagem. STDP/homeostase/recompensa não foram ativadas nesta auditoria.


## Plasticidade — primeira integração segura de recompensa (2026-11-30)

O motor já continha STDP e homeostase opt-in, além de elegibilidade pareada e aplicação de recompensa no nível da rede. Foi identificado que uma aplicação direta durante a simulação contínua violaria o contrato single-thread-confined. A implementação desta rodada adiciona SimulationScheduler.applyReward(RewardSignal), serializado pelo actor, com retorno de RewardApplicationResult.

A recompensa é avaliativa e não altera correntes, estímulos ou tempo simulado. A API propaga a ausência de configuração sem falhar o scheduler. Testes de integração cobrem aplicação em sessão pausada, ausência de avanço do tick e erro quando a configuração está desligada.

**Estado:** código e testes publicados; validação Fedora pelo mantenedor pendente. O runtime Android permanece sem STDP, homeostase e recompensa habilitadas. Não existe ainda política de recompensa por tarefa; portanto, esta entrega habilita o canal seguro de integração, não aprendizagem comportamental demonstrada. Ver ADR-0031.


## Plasticidade — validação da integração e correção homeostática (2026-11-30)

O mantenedor confirmou sucesso local no Fedora para `SimulationSchedulerTest`, `RewardModulationTest`, `:core:domain:test :core:neural:test`, `./gradlew test` e `./gradlew assembleDebug`, fechando a validação do canal serializado de recompensa (ADR-0031).

Antes de avançar para ativação experimental, a revisão identificou risco de saturação na regra homeostática: os pesos eram deslocados diretamente em direção aos limites rígidos sempre que a taxa estimada estivesse acima/abaixo do alvo. A regra agora usa fator multiplicativo exponencial derivado do erro normalizado, com limites rígidos apenas como proteção. Foi acrescentado teste que verifica preservação da proporção entre pesos de entradas excitatórias. Esta correção está publicada, mas aguarda validação local do mantenedor (ADR-0032).

A configuração permanece opt-in; o serviço Android não habilita STDP, homeostase nem modulação por recompensa. Não há recompensa automática nem alegação de aprendizagem comportamental.

## Plasticidade — integração e homeostase validadas (2026-11-30)

A integração serializada de `SimulationScheduler.applyReward(RewardSignal)` (ADR-0031) e a escala homeostática multiplicativa (ADR-0032) foram validadas pelo mantenedor no Fedora 44. Os testes focais, `:core:domain:test :core:neural:test`, a suíte `./gradlew test` e `./gradlew assembleDebug` concluíram com `BUILD SUCCESSFUL`. A primeira execução focal e uma execução intermediária dos módulos foram interrompidas/refeitas devido à demora; as repetições concluíram com sucesso. Nenhuma falha funcional permaneceu reproduzida.

**Próximo passo aprovado:** experimento controlado, pareado e reversível na configuração Sphere 500. Manter a topologia e o perfil de dinâmica atuais constantes; comparar baseline sem plasticidade com um regime opt-in restrito, com protocolo, sementes e métricas definidos. Avaliar evolução/distribuição dos pesos, atividade por população, estabilidade e resposta a estímulos. Não ativar os mecanismos no serviço Android, não introduzir política de recompensa automática e não abrir uma varredura ampla de hiperparâmetros nesta rodada. O resultado deve decidir se há base para uma etapa comportamental posterior, sem presumir aprendizagem funcional.

## Etapa experimental de plasticidade — sonda STDP publicada (2026-11-30)

A primeira intervenção foi deliberadamente limitada à STDP excitatória, sem homeostase ou recompensa, para evitar confundir mecanismos ou inventar uma função de recompensa antes de existir uma tarefa comportamental validada. `SensorimotorStdpExperimentTest` compara baseline vs STDP em seis seeds pareadas e três condições (quieto, rápido à direita, rápido à esquerda), mantendo perfil de dinâmica, topologia, encoder, drive e estímulos constantes. Os relatórios de atividade e distribuição de pesos são gerados automaticamente; ADR-0033 documenta protocolo, invariantes e limitações.

**Resultado focal (2026-11-30):** teste executado com sucesso. A STDP alterou pesos excitatórios sem alterar sinapses inibitórias. Nas 12 comparações rápidas, a taxa associativa foi menor com STDP (média 10,32 → 9,57 Hz; −7,2%); taxas sensoriais permaneceram pareadas e não houve neurônios ≥450 Hz (máximo 252,5 Hz). Na condição QUIET, a atividade ficou idêntica entre modos apesar de pequenas alterações de peso, pois o drive espontâneo de 2 Hz permanece ativo. Isso confirma efeito mecanístico sobre pesos e dinâmica, mas não aprendizagem comportamental.

**Validação após a inclusão do experimento:** `./gradlew test` e `./gradlew assembleDebug` concluídos normalmente com `BUILD SUCCESSFUL` no Fedora 44. A execução posterior de `./gradlew :core:domain:test :core:neural:test` foi concluída com `BUILD SUCCESSFUL` no Fedora 44 (2026-11-30). Não ativar plasticidade no Android nem abrir varredura ampla de parâmetros. A próxima etapa aprovada é o benchmark comportamental Target Reaching, com recompensa derivada do resultado.


## Benchmark comportamental Target Reaching — fundação implementada (2026-11-30)

A fundação headless em :core:domain define a tarefa de alcançar uma região circular a partir de uma posição inicial externa. A recompensa deriva da variação da distância euclidiana ao alvo e do desfecho terminal (sucesso ou timeout), sem consultar atividade neural. O TargetDirectionEncoder fornece quatro canais direcionais relativos ao alvo, isolados do encoder de produção e sem alterar o layout ou o runtime Android.

Testes unitários cobrem a geometria da tarefa, recompensa positiva/negativa, sucesso, timeout, reset e codificação direcional sem cross-talk. A validação Gradle desta nova entrega ainda aguarda execução local.

**Limitação explícita:** SpatialPerceptionEncoder não contém informação de alvo arbitrário. O benchmark usa um adaptador específico sobre os quatro primeiros grupos sensoriais já alocados. A integração neural ponta a ponta ainda não foi implementada. Próxima ação: harness em :core:neural com três condições pareadas (controle, STDP, STDP + recompensa), episódios de treino separados de avaliação com pesos congelados e relatórios CSV automáticos. ADR-0034 registra os critérios e impede alegações prematuras de aprendizagem.


### Target Reaching — harness neural implementado (2026-11-30)

O harness `TargetReachingBehaviorExperimentTest` integra encoder direcional, estímulos, SNN, decoder, SphereMotor, ambiente e recompensa. Compara controle, STDP e STDP + recompensa em três seeds e quatro direções. Os quatro episódios de treino são seguidos por avaliação em nova rede com pesos restaurados e plasticidade desabilitada. O teste gera CSVs de episódios e pesos e verifica congelamento dos pesos na avaliação.

**Próximo gate:** executar o teste focal `./gradlew :core:neural:test --tests dev.snnsphere.neural.TargetReachingBehaviorExperimentTest`, analisar os relatórios, corrigir eventuais falhas e registrar os resultados. Não presumir sucesso comportamental; resultado nulo também encerra a rodada e informa a próxima decisão. Runtime Android permanece sem plasticidade.


### Target Reaching — resultado negativo e encerramento da rodada (2026-12-01)

O harness foi executado e analisado. Foram 72 episódios (3 seeds, 3 condições, 4 direções, treino e avaliação). Nenhum dos 36 episódios de avaliação alcançou o alvo; todos os 72 episódios terminaram por timeout em 2.000 passos. A distância inicial era 0,5 e a distância final média na avaliação permaneceu em 0,50110 (controle), 0,49963 (STDP) e 0,49970 (STDP + recompensa), com percursos médios inferiores a 0,014 unidades normalizadas.

A STDP modificou praticamente todas as sinapses excitatórias (delta médio −0,04401 nA); STDP + recompensa também modificou todas (delta médio −0,03918 nA). A recompensa atenuou modestamente a depressão sináptica, sem benefício comportamental. Não houve mudança de pesos inibitórios nem no controle. Os pesos foram congelados durante avaliação. CSVs preservados em `docs/experiments/data/target-reaching/`; ADR-0034 contém os resultados completos e limitações.

**Decisão:** encerrar esta rodada como resultado nulo. Não realizar varredura de hiperparâmetros nem habilitar plasticidade no runtime. A evidência aponta para a necessidade de uma arquitetura que preserve canais direcionais até as saídas motoras; a simetria do fan-out associativo atual é uma limitação conhecida. Isso ainda não isola a causa do baixo movimento, portanto qualquer continuação deve ser uma proposta arquitetural pequena e uma validação independente do ganho/faixa dinâmica do decoder — não uma otimização de STDP/recompensa.


### Investigação decoder–atuador — próximo experimento delimitado (2026-12-01)

Antes de alterar a topologia, foi implementada uma calibração isolada da cadeia NeuralMotorDecoder → SphereMotor. O teste injeta spikes determinísticos e distribuídos em uma população de 28 neurônios, em taxas de 0 a 80 Hz, usando o passo de 1 ms, smoothing de 50 ms, outputGain 0,01 e motor padrão do benchmark. Gera `motor-actuation-calibration.csv` com taxa suavizada, comando e deslocamento. Não altera produção.

**Próximo gate:** executar o teste focal em `:core:domain` e analisar o relatório. Se a transferência controlada gerar deslocamento suficiente, retornar à investigação da geração de spikes e da preservação de direção na topologia; se não, isolar a escala do decoder antes de qualquer alteração de circuito. Não iniciar varredura de parâmetros. ADR-0035 registra protocolo e hipóteses.


### Calibração decoder–atuador concluída; instrumentação neural em andamento (2026-12-01)

O teste focal `MotorActuationCalibrationTest` passou no Fedora. As taxas suavizadas acompanharam a entrada controlada e o SphereMotor produziu deslocamentos claros e monotônicos (0,0122 em 2 s a 1 Hz; 0,1226 a 10 Hz; saturação de posição a partir de 40 Hz). A cadeia decoder–atuador não é, portanto, o gargalo geral demonstrado pelos dados. O pequeno percurso do Target Reaching é mais compatível com saída motora fraca/esparsa ou cancelamento de populações oponentes, mas essa hipótese ainda requer medição direta.

A próxima execução de `TargetReachingBehaviorExperimentTest` produzirá contagens de spikes por população motora e estatísticas de comandos por episódio. Após análise desses dados, decidir se a próxima alteração será uma intervenção direcional mínima na transmissão/topologia. Não alterar parâmetros de produção nem iniciar varreduras. Ver ADR-0035.



## Auditoria isolada de transmissão direcional — implementada; execução pendente (2026-12-01)

A calibração decoder–atuador foi executada com sucesso pelo mantenedor e mostrou resposta monotônica a taxas controladas; portanto, não há evidência de gargalo geral no SphereMotor ou na normalização do decoder (ADR-0035). A instrumentação do Target Reaching, por sua vez, registrou atividade nas quatro saídas, mas comandos médios pequenos e desalinhamento direcional entre seeds. O benchmark em malha fechada não permite localizar sozinho onde a informação direcional se perde.

Foi adicionado `DirectionalTransmissionIsolationTest` em `:core:neural`. O protocolo executa seis seeds × quatro direções cardinais (24 condições), cada uma em uma rede nova Sphere-500, com `COMBINED_DAMPING`, topologia `SPHERE_SENSORIMOTOR_V1`, drive espontâneo zero e sem plasticidade. Após 250 passos de aquecimento, mantém uma entrada direcional fixa por 1.000 passos de 1 ms. Não há motor, ambiente, recompensa ou feedback de movimento. O relatório `directional-transmission-isolation.csv` registra taxas sensoriais, associativas E/I e das quatro populações motoras, balanços direcionais e comandos médios do decoder com parâmetros iguais aos do Target Reaching.

**Pergunta decisória:** se o contraste direcional chegar às populações motoras em redes isoladas, a investigação deve voltar à interação e ao feedback do benchmark; se a atividade associativa distinguir as entradas, mas a saída motora não, haverá evidência mais específica para uma intervenção na projeção associativo→motor; se a distinção já desaparecer no núcleo associativo, a investigação deverá se concentrar nessa etapa. O teste não presume nenhum desses resultados e não altera produção, pesos, topologia ou runtime Android.

**Próximo gate:** executar somente o teste focal:

```bash
./gradlew :core:neural:test \
  --tests dev.snnsphere.neural.DirectionalTransmissionIsolationTest

cat core/neural/build/reports/experiments/directional-transmission-isolation.csv
```

Depois, preservar o CSV em `docs/experiments/data/directional-transmission-isolation/`, analisar contrastes dentro de cada seed e encerrar a auditoria com uma decisão. Não abrir varredura de parâmetros. ADR-0036 registra protocolo, critérios e limites.


### Auditoria isolada de transmissão direcional — executada; resultado negativo (2026-12-01)

O mantenedor executou `DirectionalTransmissionIsolationTest` com `BUILD SUCCESSFUL`. As 24 condições (seis seeds × quatro direções) produziram 426 spikes motores, mas apenas 6/24 balanços no eixo esperado tiveram o sinal correto; 7/24 tiveram sinal oposto e 11/24 foram nulos. RIGHT: 1 correta, 4 opostas, 1 nula; LEFT: 0, 2, 4; DOWN: 3, 0, 3; UP: 2, 1, 3. A resposta variou bastante entre seeds.

A taxa sensorial total (22,59375 Hz em todas as condições) é agregada e não distingue qual grupo sensorial foi recrutado. As taxas associativas excitatória/inibitória também são agregadas. Logo, o resultado prova que a saída motora não é direcionalmente confiável sob entrada isolada, mas não determina se a informação se perde no núcleo associativo ou na projeção associativo→motor. A simetria do fan-out associativo segue como hipótese estrutural plausível, não causalmente isolada.

**Decisão:** fechar esta auditoria sem varredura de parâmetros. A próxima etapa de implementação deverá ser uma intervenção arquitetural pequena que preserve explicitamente a identidade dos quatro canais direcionais pelo caminho associativo até as quatro populações motoras, seguida de um teste comparativo focal com a linha de base atual. Não alterar ganho, dinâmica, plasticidade ou runtime como parte dessa intervenção. ADR-0036 registra resultados e limites.


## Próxima validação — vias associativas direcionais V2 (2026-12-01)

A intervenção V2 foi implementada como alternativa opt-in à topologia compartilhada V1. O objetivo é preservar a identidade de quatro canais direcionais em grupos associativos separados até as saídas motoras, sem alterar dinâmica, ganho, pesos ou plasticidade. A rede permanece com 500 neurônios e composição E/I original. As probabilidades efetivas nas populações reduzidas e o fan-out motor foram normalizados por fator quatro para preservar graus esperados por fonte, concentrando as conexões nos caminhos correspondentes.

**Gate atual:** executar os testes de layout/topologia e DirectionalPathwayArchitectureExperimentTest (6 seeds × 4 direções × V1/V2). Analisar contrastes esperados/oponentes por direção e seed, atividade no grupo associativo correspondente e atividade fora do canal. Arquivar o CSV em docs/experiments/data/directional-pathway-architecture/.

**Decisão posterior:** se V2 melhorar seletividade direcional de forma consistente, avançar para avaliação comportamental isolada e só então considerar integração semântica ao encoder de produção. Se não melhorar, manter V1 como padrão e revisar a hipótese estrutural com base nos registros por canal. Não abrir varredura de hiperparâmetros nem ativar plasticidade/runtime nesta etapa.


## Vias direcionais V2 — resultado e próximo gate (2026-12-01)

Os testes estruturais e o experimento comparativo foram executados pelo mantenedor com BUILD SUCCESSFUL. Na comparação pareada de 6 seeds × 4 direções, V1 obteve 6 sinais corretos, 7 opostos e 11 nulos. V2 obteve 24/24 sinais corretos, nenhum oposto ou nulo, e zero atividade nas vias associativas e motoras não correspondentes.

A conclusão é específica: o roteamento dedicado preserva a identidade direcional no circuito isolado. Não é aprendizagem emergente, pois a correspondência canal→via associativa→saída está codificada na topologia. V2 também elevou substancialmente a atividade motora (3.957 spikes versus 426 na V1); grau esperado normalizado não implica dinâmica populacional idêntica. Monitorar atividade e estabilidade sem tentar maximizar spikes.

**Decisão:** aceitar V2 como arquitetura experimental, manter V1 como baseline e não alterar runtime Android. Próximo gate: executar Target Reaching em malha fechada comparando V1 e V2, sem plasticidade, com mesmos seeds e parâmetros. Comparar taxa de sucesso, distância final, caminho e sinais motores. Não iniciar varredura de parâmetros. ADR-0037 registra protocolo, resultados e limites.


## Validação comportamental fechada V1 × V2 (2026-12-01)

Adicionado DirectionalTargetReachingComparisonTest: 6 seeds × 4 direções × 2 topologias (48 episódios), sem plasticidade e sem drive espontâneo, com decoder, smoothing, ganho, estímulo sensorial, dinâmica e motor idênticos. O objetivo é determinar se a transmissão direcional arquitetural V2 se converte em movimento útil no Target Reaching. O relatório incluirá sucesso, distância final, trajetória e atividade/comandos motores.

**Gate atual:** executar o teste focal e analisar directional-target-reaching-comparison.csv. Não ativar STDP/recompensa e não ajustar ganhos nesta rodada. Só depois de observar o comportamento será decidido se V2 pode seguir para integração sensorial semântica ou se a interface de controle em malha fechada requer revisão.


## Próxima trilha — investigação, intervenção e aprendizagem (2026-12-01)

A comparação V1 × V2 em malha fechada foi executada: V1 teve 0/24 sucessos e distância final média ≈0,500; V2 teve 0/24 sucessos, mas 24/24 comandos direcionais coerentes e distância final média 0,41173 após 2.000 passos. Isso confirma deslocamento coerente na V2, não alcance nem aprendizagem.

**Etapa 1 — investigação:** executar o teste ampliado para 10.000 passos, sem alterar dinâmica, ganho, encoder, decoder, topologia ou plasticidade. Analisar checkpoints de distância em 2.000/5.000 passos, distância mínima/final, recrutamento sensorial e comando ortogonal. Hipótese inicial: o sinal sensorial proporcional ao offset enfraquece perto do alvo e pode gerar equilíbrio antes da região de sucesso; variabilidade entre seeds é hipótese secundária.

**Etapa 2 — intervenção:** após o CSV, selecionar uma única causa sustentada pelos dados, alterar somente o mecanismo correspondente e comparar contra a baseline com protocolo e seeds fixos. Não fazer varredura ampla.

**Etapa 3 — aprendizagem:** somente depois da intervenção validada, executar V2 com STDP e modulação por recompensa ativos no mesmo cenário Target Reaching. Separar treino e avaliação, congelar pesos durante avaliação e comparar com controle sem plasticidade. Medir sucesso por direção/seed, evolução do desempenho e mudanças de pesos. A topologia direcional continua sendo um prior arquitetural explícito; a alegação de aprendizagem exigirá desempenho que melhore com treino e se mantenha em avaliação sem atualização de pesos.

O runtime Android permanece sem ativação de V2, STDP, homeostase ou recompensa até evidência comportamental suficiente e decisão específica.


## Resultado 10.000 passos e intervenção (2026-12-01)

A execução estendida mostrou V2 com 6/24 sucessos sem plasticidade (V1 0/24), entre 3.646 e 9.017 passos. Distância final média V2 ≈0,1243. O horizonte de 2.000 passos era insuficiente para parte dos casos. Não há evidência de overshoot nas distâncias mínimas/finais coletadas; há forte variação entre seed/direção.

**Intervenção única em avaliação:** piso de intensidade sensorial `1/8` para canais direcionais ativos não nulos, equivalente a um neurônio esperado por passo. Comparação com V2 baseline e V1, sem mudar topologia, dinâmica, corrente, decoder, ganho, seeds ou horizonte. Executar e avaliar `directional-target-reaching-intervention.csv`. Não fazer varredura de pisos.

Depois do resultado, decidir se a intervenção melhora consistentemente a taxa de sucesso sem perder seletividade direcional. Só então abrir etapa de aprendizagem com STDP e recompensa, treino separado de avaliação e pesos congelados na avaliação. Android runtime segue inalterado.


## Gate concluído — Target Reaching com piso sensorial (2026-12-01)

A comparação automatizada de 72 episódios foi executada com `BUILD SUCCESSFUL` e o CSV foi arquivado em `docs/experiments/data/directional-target-reaching-intervention/`. V1: 0/24 sucessos; V2: 6/24; V2 com piso mínimo de intensidade 1/8: 7/24. Os seis sucessos da V2 foram preservados e concluídos mais cedo; surgiu um sucesso adicional (seed 93104 UP). A seletividade direcional não foi degradada. Os checkpoints de 2.000/5.000 passos não mudaram, compatível com um efeito localizado na aproximação final.

**Decisão:** piso 1/8 aceito como condição fixa do benchmark, sem varredura ou ativação no Android. A hipótese de atenuação sensorial perto do alvo recebe apoio parcial; ela não explica falhas distantes ou baixa resposta global.

## Próxima etapa — aprendizagem controlada em V2

Implementar um experimento headless em `:core:neural` usando V2 e piso 1/8 constantes, comparando:
1. Controle sem plasticidade;
2. STDP sem recompensa;
3. STDP com modulação por recompensa derivada do progresso/desfecho do Target Reaching.

Usar seeds pareadas e as quatro direções. Cada condição treina em uma instância de rede; depois, exportar os pesos e restaurá-los em uma nova instância com plasticidade desligada para avaliação. O controle também deve passar pelo mesmo ciclo de exportação/restauração. Registrar resultados por episódio e por seed/direção, sucesso, distância final, passos, recompensa acumulada, atividade/comandos motores e estatísticas de alteração de pesos excitatórios/inibitórios. Verificar explicitamente que pesos não mudam durante avaliação.

Critério de aprendizagem: não basta observar alterações sinápticas. É necessário benefício comportamental consistente em avaliação congelada em relação ao controle pareado, sem perda da seletividade direcional. Se o resultado for nulo, registrar e encerrar a rodada sem varredura de parâmetros. Manter V1 como referência histórica e não habilitar V2, STDP, homeostase ou recompensa no runtime Android.


## Etapa seguinte implementada — experimento de aprendizagem V2 (execução pendente)

Foi criado `DirectionalTargetReachingLearningExperimentTest` com três condições: controle sem plasticidade, STDP e STDP + recompensa. Usa V2 e piso sensorial 1/8 em todas as condições, seis seeds × quatro direções, 10.000 passos máximos e drive espontâneo zero. O treino mantém uma rede por seed/modo; avaliação restaura os pesos em uma nova rede sem plasticidade e verifica congelamento dos pesos. São esperados 144 episódios e dois CSVs (resultados comportamentais e estatísticas sinápticas).

**Próximo gate:** executar o teste focal no Fedora, analisar treino e avaliação separadamente e arquivar ambos os CSVs em `docs/experiments/data/directional-target-reaching-learning/`. Só considerar aprendizagem demonstrada se houver benefício comportamental em avaliação congelada contra o controle pareado, sem perda de seletividade direcional. Se não houver, registrar resultado nulo e encerrar esta rodada sem ajuste de parâmetros.

Runtime Android permanece inalterado.


## Resultado da etapa de aprendizagem — rodada encerrada (2026-12-01)

O teste focal foi executado pelo mantenedor com `BUILD SUCCESSFUL`; os relatórios de episódios e pesos foram preservados no repositório. Em 144 episódios, o controle sem plasticidade obteve 7/24 sucessos no treino e repetiu os mesmos 7/24 na avaliação congelada (distância final média 0,12358). STDP isolada e STDP + recompensa obtiveram 0/24 em treino e avaliação. As duas condições plásticas terminaram a avaliação imóveis, com distância final 0,5 e caminho zero.

A STDP alterou aproximadamente 50,9% das sinapses excitatórias, com delta médio próximo de −0,125 nA; STDP + recompensa alterou 51,3%, com delta médio semelhante. Pesos inibitórios permaneceram constantes. A recompensa não resgatou o comportamento nem gerou diferença material em relação à STDP isolada. A verificação do teste confirmou que os pesos restaurados permaneceram congelados durante avaliação.

**Decisão:** encerrar a rodada como resultado negativo, sem varredura ou ajuste empírico de hiperparâmetros. A evidência aponta para depressão excitatória excessiva e supressão da saída motora, mas não localiza definitivamente a causa. V2 com piso sensorial 1/8 permanece como baseline experimental sem plasticidade. Runtime Android permanece inalterado e sem STDP/recompensa. Uma possível continuação deverá ser proposta separadamente como auditoria mecanística isolada da regra STDP e da escala dos sinais de recompensa; não iniciar automaticamente outra rodada de Target Reaching.


## Auditoria mecanística — etapa focal implementada (execução pendente)

A rodada comportamental foi encerrada com resultado negativo. A próxima etapa é estritamente mecanística, sem Target Reaching e sem alterações no runtime.

A inspeção do código identificou STDP aditiva all-to-all com A−=0,012 nA e A+=0,01 nA (viés depressivo de 20%) e recompensa aplicada por elegibilidade separada. A condição STDP_REWARD não modula o ganho da STDP: soma dois atualizadores independentes. O sinal de progresso incremental do Target Reaching pode ser da ordem de 1e-4; com taxa 0,01 nA e elegibilidade ~1, o delta de recompensa por aplicação é ~1e-6 nA, enquanto um par causal STDP típico altera ~0,01 nA. A magnitude total depende da sequência de elegibilidade e recompensas.

Foi adicionado PlasticityMechanismAuditTest para conferir matematicamente causalidade, anti-causalidade, neutralidade de atraso zero, sinal e escala da recompensa e soma dos dois mecanismos. O relatório focal será plasticity-mechanism-audit.csv.

**Gate atual:** Sam deve executar o teste no Fedora e compartilhar o CSV. Não alterar defaults, não fazer varredura, não reexecutar Target Reaching e não ativar mecanismos no Android até analisar a evidência. ADR-0038 documenta inspeção, protocolo e limites.


## Auditoria mecanística STDP/recompensa — concluída (2026-12-01)

O teste focal `PlasticityMechanismAuditTest` foi executado no Fedora com `BUILD SUCCESSFUL`. Os sete casos confirmaram as equações e sinais esperados, incluindo neutralidade de atraso zero e composição aditiva entre STDP e recompensa. Os deltas observados coincidiram com os previstos com erro absoluto da ordem de 1e-13 nA ou menor. O CSV `plasticity-mechanism-audit.csv` registra os resultados.

A auditoria confirmou duas propriedades relevantes: a configuração STDP padrão tem viés depressivo explícito de 20% (A−=0,012 nA; A+=0,01 nA); e recompensa é um atualizador aditivo separado, não um modulador do ganho STDP. Com elegibilidade próxima de 1, sinal de progresso 1e-4 e taxa 0,01 nA, a atualização por aplicação é aproximadamente 1e-6 nA.

**Decisão:** fechar a auditoria sem alterar produção, defaults ou parâmetros. Não reexecutar Target Reaching nem abrir varredura nesta rodada. A auditoria matemática local não demonstra aprendizagem e não localiza sozinha a causa dinâmica da supressão motora em rede grande. Qualquer nova intervenção deve ser proposta separadamente, com hipótese causal e teste delimitado. V2 continua experimental; STDP, recompensa e homeostase permanecem desligadas no runtime Android. Ver ADR-0038.


## Auditoria causal STDP — assimetria × regra de pareamento (2026-12-01)

A próxima etapa aprovada é um teste causal pequeno, sem Target Reaching e sem ativar plasticidade no Android. O core agora oferece `StdpPairingMode.ALL_TO_ALL` (default histórico) e `NEAREST_NEIGHBOR` (opt-in), com teste de semântica de pares não reutilizáveis.

O teste `StdpProjectionCausalityExperimentTest` compara um fatorial 2×2 (A−/A+ = 1,2 ou 1,0 × all-to-all ou nearest-neighbor) e um braço sem entrada estruturada, com drive espontâneo. Usa seis seeds, microcircuito 4 associativos→4 motores, 16 sinapses excitatórias, 1.000 passos e checkpoints de 100 passos. Registra distribuição dos pesos, fração no piso, deltas líquidos por sinapse e taxas associativas/motoras.

**Interpretação:** o microcircuito isola uma projeção e a regra temporal; não substitui uma auditoria Sphere-500. O braço sem entrada estruturada não é silêncio absoluto. Os deltas por checkpoint não contam pares LTP/LTD individualmente. O CSV ainda aguarda execução local; nenhuma hipótese foi declarada confirmada.

**Gate:** Sam executa o teste focal e compartilha o CSV. Depois decidimos, com base nos dados, se a investigação precisa ser replicada na Sphere-500 com plasticidade seletiva apenas associativo→motor. Não implementar R-STDP, homeostase, plasticidade inibitória ou novas projeções cruzadas nesta rodada. Não alterar o runtime Android.


## Auditoria causal STDP — gate encerrado (2026-12-01)

O teste focal foi executado e o CSV de 300 linhas está preservado em docs/experiments/data/stdp-projection-causality/. No microcircuito 4 associativos→4 motores, all-to-all resultou em potenciação líquida e nearest-neighbor em depressão líquida, independentemente de A−/A+=1,2 ou 1,0. Nenhuma condição atingiu o piso; o controle com drive espontâneo de 2 Hz apresentou deriva pequena. Assim, não há evidência de estado absorvente neste protocolo. A regra de pareamento e a sequência temporal dos disparos influenciaram o sinal líquido mais do que a razão A−/A+ isolada.

Limite importante: as seis seeds estruturadas geram trajetórias idênticas, pois os estímulos são determinísticos e o drive espontâneo está desligado. Não devem ser tratadas como seis réplicas independentes. O microcircuito simétrico não reproduz as dinâmicas de Sphere-500 e não localiza a causa da supressão motora no Target Reaching.

**Decisão:** encerrar sem varredura, manter ALL_TO_ALL como default e NEAREST_NEIGHBOR opt-in. Não reexecutar Target Reaching nesta rodada nem alterar runtime Android. Uma continuação futura deverá primeiro instrumentar pares temporais e obter replicação independente em protocolo causal mais informativo; somente depois avaliar uma reprodução focal em Sphere-500 com plasticidade restrita à projeção associativo→motora. ADR-0039 registra resultados, limitações e decisão.


## ADR-0040 — auditoria STDP temporal encerrada (2026-12-01)

O experimento semeado foi executado e arquivado (252 linhas; seis seeds; 14 condições; checkpoints em 1.000, 3.000 e 5.000 passos). ALL_TO_ALL terminou com potenciação nas sequências PRE_THEN_POST e POST_THEN_PRE, mas com efeito dependente da razão A−/A+ no padrão JITTERED_BALANCED. NEAREST_NEIGHBOR terminou com depressão em todos os padrões. A razão 1,0 atenuou a depressão em relação a 1,2. Controles: pesos exatamente constantes sem plasticidade; deriva pequena no controle com drive espontâneo de 2 Hz; nenhuma condição atingiu piso/teto.

**Limite decisivo:** a ordem controlada foi a dos pulsos de corrente, não a dos spikes efetivos e das chegadas pré por sinapse. A taxa motora excedeu a estimulação direta de 50 Hz em várias condições, indicando spikes adicionais; os traços de 20 ms também se sobrepõem ao ciclo de estímulo de 20 passos. O relatório não conta pares LTP/LTD individuais. Portanto, o efeito do modo de pareamento é observado, mas o isolamento causal da ordem temporal é inconclusivo.

**Decisão:** encerrar esta rodada. Manter ALL_TO_ALL como default e NEAREST_NEIGHBOR opt-in; não alterar produção/runtime, não fazer varredura e não avançar para Sphere-500 com base nestes dados. Se houver retomada, fazer apenas uma instrumentação focal dos eventos pré/pós efetivos e dos pares por sinapse antes de qualquer inferência causal. A auditoria não demonstra aprendizagem funcional nem explica sozinha a supressão motora no Target Reaching.

## ADR-0041 — pares STDP efetivos e relógio temporal (executada; gate 1 concluído — 2026-12-01)

Os testes focais passaram e o CSV de 36 condições foi arquivado. Todas as condições tiveram 20 chegadas pré, 20 spikes pós e zero spikes extras. A reconstrução pelo índice de integração reproduziu os pesos observados com resíduo da ordem de 1e-15 nA; a reconstrução por timestamps físicos divergiu nos padrões ordenados.

A inspeção confirmou que eventos no mesmo intervalo são agrupados no mesmo bin STDP, apesar de a chegada pré ocorrer no início e o timestamp pós no fim do passo. A implementação é consistente com sua convenção discreta, mas perde ordenação subpasso. Não há evidência suficiente para classificar isso como bug ou adequação biológica.

**Decisão:** não alterar STDP, defaults, traces ou parâmetros. Manter ALL_TO_ALL como default e NEAREST_NEIGHBOR opt-in.

## ADR-0042 — resultado e decisão (2026-12-01)

A auditoria recorrente Sphere-500 V2 foi executada e arquivada (18 condições; 288 linhas por sinapse). O controle sem plasticidade manteve 96/96 pesos constantes. Na amostra, ALL_TO_ALL teve delta médio +0,00868 nA (39 potenciações, 43 depressões, 14 inalteradas); NEAREST_NEIGHBOR +0,01554 nA (73 potenciações, 9 depressões, 14 inalteradas). ALL_TO_ALL foi positivo em 4/6 seeds; NEAREST_NEIGHBOR em 6/6. Ambos os modos plásticos elevaram em média atividade associativa e motora em relação ao controle, sem mudança material da taxa sensorial média.

**Limitação decisiva:** as quatro sinapses selecionadas por canal vêm essencialmente de um único neurônio pré-sináptico por canal/seed, devido à seleção das primeiras IDs. E STDP foi aplicada globalmente à rede excitatória; a filtragem do observer não restringiu a plasticidade à projeção monitorada. Portanto, o resultado não sustenta uma conclusão causal local nem uma generalização populacional.

**Decisão:** fechar a rodada como exploratória, sem alteração de STDP, topologia ou runtime, sem Target Reaching e sem varredura. Se houver continuação, será apenas um experimento corrigido com amostragem estratificada por vários neurônios pré-sinápticos e STDP seletiva na projeção associativo→motora, com controles pareados. ADR-0042 documenta o resultado e a proposta; nenhum novo experimento foi iniciado.


## Trilha Actor-Critic — item 1 em implantação (2026-12-01)

O item 1 foi iniciado como uma mudança isolada de política e representação, sem abrir nova auditoria de STDP:

1. SensorimotorStateEncoder apresenta erro relativo ao alvo e velocidade corporal em oito canais pulse-density.
2. CompetitiveMotorDecoder implementa competição determinística entre LEFT/RIGHT/UP/DOWN, remove atividade comum e usa velocidade como sinal de inibição para ações que prolongariam o movimento atual.
3. SensorimotorActorPolicyExperimentTest compara o novo readout com o decoder legado na mesma V2, com quatro seeds, quatro direções e 32 episódios no total, sem plasticidade.

**Próximo gate único:** executar testes unitários focais e o experimento no Fedora; avaliar sucesso, distância final, caminho, seleções/neutros e spikes. Não ajustar parâmetros em varredura. Se a política competitiva não superar a baseline, corrigir a interface de estado/ação com base no resultado antes de construir o Critic. Se superar, congelar a arquitetura do Actor e avançar ao Critic TD. A topologia V2 permanece experimental e o runtime Android inalterado.


## Actor validado — próximo passo: Critic TD (2026-12-01)

A implementação do estado sensório-motor enriquecido e do readout competitivo foi validada pelos testes focais e pelo benchmark pareado (4 seeds × 4 direções). COMPETITIVE_VELOCITY obteve 5/16 sucessos contra 2/16 da LEGACY_OPPONENT, menor distância final média (0,11821 contra 0,13833) e menor distância em 12/16 pares, sem regressão dos sucessos da baseline. O Actor competitivo fica congelado como baseline experimental; a taxa de sucesso ainda é baixa e o resultado não demonstra aprendizagem.

**Próxima etapa aprovada:** implementar o Critic de valor/erro temporal (TD), mantendo Actor, encoder, decoder, V2 e ambiente fixos. Começar por testes controlados da estimativa de valor, transição, bootstrap/terminal e sinal TD; não integrar ainda atualizações sinápticas nem recompensa no Actor. Após validar o Critic isoladamente, planejar sua integração com elegibilidade/plasticidade em etapa separada. STDP, homeostase, recompensa e integração Android permanecem desligadas. Ver [ADR-0043](adr/0043-competitive-sensorimotor-actor-policy.md) e [relatório do benchmark](experiments/2026-12-01-sensorimotor-actor-policy-results.md).


## Etapa Critic TD(0) — implementação inicial (2026-12-01)

Criado `SensorimotorTdCritic` em `:core:domain`: aproximação linear de valor sobre estado sensório-motor normalizado e atualização semi-gradient TD(0), com bootstrap descontado em transições não terminais e bootstrap zero em terminais. O componente é isolado do Actor, da SNN e de qualquer plasticidade. Testes focais cobrem valor inicial, terminal, bootstrap, sinal TD, aprendizado de retorno consistente, reset/snapshot e entradas inválidas.

**Gate atual:** executar `./gradlew :core:domain:test --tests dev.snnsphere.domain.SensorimotorTdCriticTest`. Se aprovado, revisar semântica e então planejar um experimento de valor/TD com Actor congelado. Não conectar Critic ao Actor, não aplicar recompensa a sinapses e não habilitar STDP/homeostase/runtime Android nesta etapa. Ver [ADR-0044](adr/0044-isolated-sensorimotor-td-critic.md).

## Critic TD(0) — validação unitária concluída; avaliação de valor em andamento (2026-12-01)

O `SensorimotorTdCritic` passou nos testes focais e na suíte completa `:core:domain:test`, conforme confirmação do mantenedor. Foi adicionado um experimento controlado em `:core:domain` com quatro trajetórias direcionais prescritas, 11 estados por trajetória, 120 episódios de treino por direção e comparação com retornos Monte Carlo/baseline zero. O CSV esperado é `core/domain/build/reports/experiments/sensorimotor-td-critic.csv`.

**Gate atual:** executar `./gradlew :core:domain:test --tests dev.snnsphere.domain.SensorimotorTdCriticExperimentTest` e compartilhar métricas/CSV. Critérios: previsões finitas e limitadas, MAE abaixo da baseline zero e valor maior perto do alvo. As trajetórias são sintéticas e não envolvem Actor/SNN; resultado positivo valida somente a aprendizagem de valor nessa distribuição. Se aprovado, executar observação do Critic em episódios reais do Actor congelado, sem influenciar ações ou pesos. Não ativar STDP, recompensa moduladora, homeostase ou runtime Android. Ver ADR-0044 e ADR-0045.

### Ajuste pontual — compilação do experimento TD

A primeira compilação do teste experimental revelou ambiguidade nas sobrecargas de `assertTrue`. O código foi corrigido para passar as mensagens como argumento explícito. Próximo passo permanece executar novamente o teste focal e analisar o CSV; nenhum resultado do experimento foi declarado.


## Próxima etapa — observação TD em episódios reais (2026-12-01)

O Critic TD(0) passou nos testes unitários e no experimento controlado de valor. No protocolo prescrito (4 direções × 11 estados; 120 episódios de treino por direção), o CSV apresentou MAE aproximado de 0,0010276 em 44 estados e cumpriu os critérios de previsão finita/limitada, erro inferior à baseline zero e valor maior perto do alvo.

**Decisão:** congelar o Critic e avançar para integração observacional com o Actor competitivo congelado. A execução deve registrar V(s), V(s'), recompensa, alvo TD e erro TD em transições reais, além dos desfechos por episódio. O Critic não poderá influenciar seleção de ações, dinâmica do ambiente ou pesos sinápticos; não haverá STDP, modulação por recompensa, homeostase ou alteração no runtime Android. O resultado controlado não deve ser interpretado como evidência de aprendizagem comportamental ou generalização.
## Etapa atual — observação do Critic em episódios do Actor (2026-12-01)

O experimento controlado de valor TD(0) foi aprovado. A etapa seguinte foi implementada em SensorimotorTdCriticActorObservationExperimentTest: observar transições reais do Actor competitivo congelado em 4 seeds × 4 direções, com um Critic por seed atualizado online após cada ação/avanço do ambiente. Os pesos sinápticos devem permanecer idênticos antes/depois de cada episódio.

**Gate único pendente:** executar o teste focal e analisar os CSVs de transições e episódios. O Critic não pode participar da seleção de ações; STDP, recompensa moduladora, homeostase e runtime Android permanecem desligados. Após os resultados, decidir se há base para um experimento separado de elegibilidade/plasticidade.