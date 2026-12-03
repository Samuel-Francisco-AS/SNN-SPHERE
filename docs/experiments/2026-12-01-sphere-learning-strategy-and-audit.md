# Estratégia científica de aprendizagem da Sphere e plano de auditoria

- Data: 2026-12-01
- Branch: `feat/neural-plasticity-learning`
- Estado: cinco experimentos executados/analisados; 3/5, 4/5 e 5/5 positivos nos limites descritos; rodada experimental encerrada; Runtime Android inalterado
- Limite vigente: no máximo cinco experimentos adicionais antes de formular hipóteses para o Runtime Android; teto absoluto, não quota

## Objetivo científico

O objetivo não é apenas produzir movimento. A Sphere deverá desenvolver uma política de comportamento por experiência, modificar essa política com aprendizagem e preservar parte das mudanças após o encerramento e a restauração de uma sessão.

Esses objetivos são relacionados, mas serão avaliados separadamente:

1. **Dinâmica sensorimotora:** movimento sustentado, estável e responsivo.
2. **Aprendizagem comportamental:** percepção, atribuição de valor, seleção de ações e adaptação às contingências.
3. **Aprendizagem persistente:** consolidação, memória e retenção/adaptação entre sessões.

Movimento isolado, atividade neural ou alteração de pesos não bastam para afirmar que houve aprendizagem.

## Estratégia aprovada: duas trilhas complementares

### Trilha A — desenvolvimento sensorimotor e aprendizagem de comportamento

A1. Demonstrar dinâmica motora sustentada em várias direções, sem saturação, bloqueio espacial ou dependência de alvo automático. Separar movimento espontâneo, resposta sensorial, recorrência e ausência de evidência motora.

A2. Representar independentemente:
- **Bearing:** direção da Beacon.
- **Proximidade:** sinal radial crescente conforme a distância diminui.
- **Valência:** contexto positivo/negativo, sem mapeamento direto para uma ação.

A função candidata para proximidade é (P(d)=\operatorname{clamp}(1-d/R,0,1)). A implementação deverá respeitar o orçamento sensorial e versionar o fingerprint/topologia. A proximidade hoje chega ao Critic, mas não constitui ainda um canal radial progressivo da SNN que participa do readout motor.

A3. Avaliar aprendizagem por consequências graduais, mantendo bearing, proximidade e valência separados. A hipótese de reward shaping é baseada em potencial:
(F(s,s')=\gamma\Phi(s')-\Phi(s)).
Aproximação/afastamento de Beacons positivas e negativas deve produzir diferenças de progresso. Recompensa de contato permanece evento separado. Valência não poderá ser convertida diretamente em comando motor.

A4. Ensaios de aquisição, discriminação e reversão: Beacon positiva isolada; negativa isolada; duas simultâneas; troca de valências mantendo posição/aparência; período sem recompensa; recuperação após retorno da contingência.

### Trilha B — plasticidade, memória e desenvolvimento contínuo

B1. Distinguir estados transitórios (potenciais, eventos pendentes, elegibilidade), parâmetros consolidados (pesos sinápticos e Critic) e memória de experiência (eventos, recompensas, posições e contexto temporal).

B2. Investigar consolidação sináptica inspirada em Synaptic Intelligence/EWC: estimar importância, estabilizar conexões relevantes e preservar plasticidade para adaptação. Não implementar antes de medir a aprendizagem atual e a interferência entre tarefas.

B3. Avaliar memória espacial/episódica como contexto aprendido, sem substituir o processo de decisão da SNN. Motivação intrínseca/novidade fica adiada até a aprendizagem Beacon estar isolada; não recompensar distância percorrida indiscriminadamente.

B4. Medir retenção após parar/reiniciar/restaurar, adaptação a novas contingências e esquecimento/interferência. Comparar comportamento antes e depois do ciclo de persistência.

## Evidências anteriores e interpretação

- Experimento recorrente de 2026-11-30: drive espontâneo de 2 Hz levou a aproximadamente 327 Hz/neuron, população quase toda ativa e 98,4% perto do teto. Controle sem recorrência permaneceu próximo de 2 Hz. COMBINED_DAMPING conteve a propagação nos dois seeds testados, mas também reduziu responsividade. É candidato experimental, não conclusão geral.
  - [Relatório de dinâmica recorrente](2026-11-30-final-recurrent-dynamics.md)
- Experimento de causalidade sensório-motora anterior à V3: 30 seeds; contrastes direcionais vs. controle com intervalos de confiança incluindo zero. Não demonstra transmissão direcional robusta naquela versão, mas não invalida a topologia V3 posterior.
  - [Relatório de causalidade sensório-motora](2026-11-30-sensorimotor-causality.md)
- Observação no dispositivo relatada pelo mantenedor: resposta inicial e aproximação parcial à Beacon positiva, seguida de retorno ao centro/ausência de resposta sustentada; Beacon negativa sem evitação observável. Observação útil para formular hipóteses, não evidência controlada de aprendizagem.
- Atividade instantânea de 3–15 neurônios observada na UI não é, isoladamente, diagnóstico de falha. É necessário separar contagem instantânea, neurônios distintos ativos na janela, spikes/taxa por população e saturação.

## Auditoria do código — constatações preliminares

A inspeção da branch confirma:

- Runtime usa Sphere-500 e `NetworkPopulationLayout.sphere500Directional()`; o nome legado `Network200Factory` não representa o tamanho real do runtime.
- A topologia direcional contém 96 sensoriais, quatro populações motoras com 28 neurônios e quatro populações associativas direcionais.
- `BeaconSensorEncoder` representa bearing normalizado, com três neurônios por direção e contexto de valência separado (dois neurônios por sinal e Beacon). A valência é, portanto, exposta como contexto sensorial na implementação atual, apesar de trechos históricos da ADR-0048 descreverem uma versão anterior em que não era.
- O encoder Beacon não possui canal radial de proximidade progressiva. O Critic recebe bearing X/Y, distância normalizada e valência, além de variáveis de estado corporal/alvo.
- `SensorimotorTdCritic` é um Critic linear TD(0) com 13 features. Ele estima valor; não seleciona diretamente a ação motora.
- `BeaconInteractionTask` gera recompensa/penalidade uma vez na entrada no raio; sair e reentrar é necessário para novo evento. Não há, nessa tarefa, recompensa progressiva de aproximação/afastamento.
- O serviço Android integra decoder competitivo, Critic, erro TD e aplicação de recompensa ao scheduler/STDP. Também persiste snapshots do Critic e estado sináptico em checkpoints; a retenção comportamental, porém, ainda não foi demonstrada experimentalmente.
- `CriticStateFileStore` usa AtomicFile, versão de formato e CRC32. O Critic valida dimensão e limites ao restaurar.
- Existem testes unitários do Critic TD(0), incluindo transições terminais/não terminais, separação de valência e restauração em memória. A auditoria mapeou a cobertura do encoder e da tarefa Beacon; integração comportamental de ponta a ponta e retenção após persistência em disco continuam sem demonstração.
- Há divergência documental: o README e o início de `docs/IMPLEMENTATION-STATUS.md` ainda afirmam que a topologia associativa não foi implementada e que a plasticidade está desativada no runtime. Isso conflita com o código e os registros mais recentes. A documentação deverá distinguir baseline histórica, implementação atual e evidência validada.

## Resultado da Rodada 1 — auditoria de fonte (parcialmente concluída)

**Inspeção e execução validadas em 2026-12-01.** O mantenedor executou `:core:domain:test` com `BeaconExperimentTest` e `SensorimotorTdCriticTest`; resultado informado: `BUILD SUCCESSFUL`.

Inventário confirmado:
- O módulo `:core:domain` já possui testes para `BeaconExperimentController`, `BeaconInteractionTask`, separação de bearing/valência, invariância do bearing com a distância, decoder competitivo, encoder sensorimotor e Critic TD(0).
- O módulo `:core:neural` já possui experimentos de política Actor, observação do Critic com Actor congelado, Target Reaching com STDP/recompensa, auditorias de transmissão direcional, estabilidade, topologia e persistência de pesos.
- O teste `SensorimotorTdCriticActorObservationExperimentTest` é observacional: o Critic aprende com episódios reais do Actor, mas seus valores não são lidos pelo Actor. Portanto não demonstra que o Critic esteja ensinando uma política.
- O experimento `DirectionalTargetReachingLearningExperimentTest` mede treino e avaliação congelada em V2; não equivale a aquisição/discriminação Beacon em V3.
- Não foi localizado diretório `app/src/test` nesta branch. A persistência do Critic tem implementação em `CriticStateFileStore`, mas falta um teste de integração do arquivo em disco no inventário inspecionado.
- A persistência dos pesos sinápticos já possui testes no módulo neural; isso não substitui teste de retenção comportamental pós-restauração.

**Ampliação de cobertura adicionada:** `BeaconExperimentTest` agora inclui testes para (a) Beacon inativa não recrutar neurônios e (b) duas Beacons simultâneas usarem grupos direcionais e contextuais disjuntos. Os testes verificam contratos do encoder, não aprendizagem nem comportamento emergente.

**Comando de validação local solicitado ao mantenedor:**
```bash
./gradlew :core:domain:test \
  --tests dev.snnsphere.domain.BeaconExperimentTest \
  --tests dev.snnsphere.domain.SensorimotorTdCriticTest
```

**Status: VALIDADA.** Os dois conjuntos de testes acima passaram. Isso confirma os contratos de domínio cobertos, mas não demonstra transmissão sensorimotora causal, aprendizagem comportamental ou retenção. Os experimentos legados de política continuam sendo referência, não evidência Beacon.

## Plano de auditoria inicial — três rodadas (histórico; substituído pelo teto de cinco experimentos)

### Rodada 1 — auditoria de fonte e caracterização basal

Objetivo: reconciliar documentação/código/testes e definir contratos experimentais, sem alterar a política de produção.

Verificações:
- mapear configuração real do runtime (tamanho, layout, perfil de dinâmica, STDP, modulação, Critic, decoder e persistência);
- mapear encoders, roteamento de projeções, tarefa Beacon e transições do Critic;
- verificar fingerprints/versões e restauração de pesos sinápticos e do Critic;
- inventariar testes existentes e lacunas; corrigir documentação desatualizada;
- estabelecer métricas e contratos CSV para atividade por população, ação, trajetória, recompensa, TD error e mudanças sinápticas.

Entregável: matriz Implementado / Testado / Observado / Demonstrado; inventário de testes e plano fechado das rodadas 2 e 3.

### Rodada 2 — causalidade sensorimotora controlada

Objetivo: medir se os sinais sensoriais V3 alteram de modo reproduzível as populações associativas, o decoder e a trajetória.

Condições mínimas:
- drive espontâneo sem estímulo direcional;
- estímulos direcionais pareados e controle neutro;
- comparação de perfis de dinâmica já existentes, sem escolher parâmetros com base em um único seed;
- política/readout congelado versus atualização habilitada, quando aplicável;
- múltiplas seeds pareadas e intervalos de confiança.

Coletas:
- spikes e neurônios distintos ativos por população/janela;
- taxa e saturação por população;
- atividade de cada canal sensorial e associativo direcional;
- distribuição de ações LEFT/RIGHT/UP/DOWN/NEUTRAL;
- latência, duração de comando, trajetória, distância e bloqueio espacial;
- pesos antes/depois e sinapses modificadas, separados por projeção/polaridade.


**Preparação da Rodada 2 — experimento V3 adicionado**

Foi criado `SensorimotorV3CausalityExperimentTest`, sem modificar código de produção. O ensaio usa a topologia Sphere-500 direcional V3, perfil `COMBINED_DAMPING`, drive espontâneo de 2 Hz, pesos congelados (sem STDP/homeostase/recompensa) e 20 seeds pareadas. Para cada seed, compara controle sem entrada direcional com estímulos LEFT/RIGHT/UP/DOWN, iniciando cada condição em uma rede nova com a mesma seed.

O CSV `sensorimotor-v3-causality.csv` registra spikes sensoriais, neurônios sensoriais ativos, taxas por população associativa direcional e motora, balanço horizontal/vertical, neurônios motores distintos ativos, saída média do decoder, taxa global e fração de neurônios em saturação. Contrastes pareados são emitidos com média e IC95%. O ensaio isola transmissão e readout; não avalia aprendizagem nem comportamento com corpo/ambiente fechado.

Comando para execução local:
```bash
git pull --ff-only origin feat/neural-plasticity-learning

./gradlew :core:neural:test \
  --tests dev.snnsphere.neural.SensorimotorV3CausalityExperimentTest

cat core/neural/build/reports/experiments/sensorimotor-v3-causality.csv
```


**Resultado da Rodada 2 — executada e analisada em 2026-12-01**

O mantenedor confirmou `BUILD SUCCESSFUL` para `SensorimotorV3CausalityExperimentTest` e forneceu o CSV completo: 20 seeds, 100 observações (controle + quatro direções por seed) e seis contrastes pareados.

Resultados sensoriais/associativos:
- Os spikes sensoriais médios passaram de 96,8 no controle para aproximadamente 594–596 sob estímulo direcional.
- A população associativa correspondente à direção estimulada aumentou em todos os 20 seeds. A elevação média em relação ao controle foi: RIGHT +24,41 Hz; LEFT +25,80 Hz; UP +26,01 Hz; DOWN +25,44 Hz.
- Não houve saturação global registrada (`saturated_neuron_fraction = 0.0`).

Resultados de readout motor, usando o balanço horizontal (direita menos esquerda) e vertical (baixo menos cima):
| Contraste pareado | Média (Hz) | IC95% | Interpretação |
|---|---:|---:|---|
| RIGHT − CONTROL (horizontal) | +1,243 | −0,158 a +2,644 | inconclusivo |
| LEFT − CONTROL (horizontal) | −1,411 | −2,282 a −0,539 | efeito na direção esperada |
| DOWN − CONTROL (vertical) | +1,346 | +0,237 a +2,455 | efeito na direção esperada |
| UP − CONTROL (vertical) | −1,693 | −3,171 a −0,215 | efeito na direção esperada |
| RIGHT − LEFT (horizontal) | +2,654 | +1,221 a +4,086 | discriminação horizontal |
| DOWN − UP (vertical) | +3,039 | +1,495 a +4,583 | discriminação vertical |

Os intervalos são nominais de 95%; os quatro contrastes contra controle são análises direcionais exploratórias e não tiveram correção por comparações múltiplas. Os contrastes entre direções opostas também são positivos e seus IC95% não incluem zero. O resultado de RIGHT contra controle isoladamente permanece inconclusivo.

**Conclusão delimitada:** a V3 demonstra transmissão causal do estímulo para a população associativa apropriada e apresenta evidência de modulação direcional do readout motor em nível agregado. Isso corrige a impressão inicial de que a saída motora seria inteiramente inconsistente. Entretanto, a variabilidade entre seeds é considerável e RIGHT−CONTROL não foi conclusivo. O experimento não mede deslocamento físico, trajetória, controle em malha fechada, aprendizagem, alteração de pesos ou retenção: plasticidade foi desabilitada e cada condição foi avaliada em rede nova.

**Status: RODADA 2 VALIDADA.** A validação confirma os efeitos medidos neste harness congelado, não a capacidade de navegação ou aprendizagem da Sphere no runtime. Nenhuma alteração de produção foi feita.




### Preparação da Rodada 3 — experimento Beacon de valor, reversão e retenção

Foi adicionado `BeaconValueAcquisitionReversalRetentionExperimentTest` em `:core:domain`, sem alterações em código de produção. O harness usa o `SensorimotorTdCritic` existente e dois estados que mantêm bearing, distância e estado corporal idênticos, variando somente a valência Beacon (+1/-1).

Sequência:
1. **Baseline:** mede valores antes da experiência.
2. **Aquisição/discriminação simultânea:** 100 episódios por contingência, com recompensa +1 para o estado positivo e -1 para o negativo, intercalados.
3. **Remoção de recompensa:** 50 observações sem atualização; verifica que parâmetros e valores permanecem inalterados.
4. **Restauração:** copia o snapshot dos pesos para uma nova instância do Critic e compara os valores antes/depois.
5. **Reversão:** inverte as recompensas sem alterar os estados/valências e treina por 300 episódios; verifica inversão dos valores estimados.

O CSV será gravado em `core/domain/build/reports/experiments/beacon-value-acquisition-reversal-retention.csv`.

**Limite interpretativo essencial:** este ensaio testa aquisição/discriminação/reversão de valor pelo Critic, não aprendizagem de uma política motora. O Critic é um estimador de valor e não seleciona ações; portanto, mesmo um resultado positivo não demonstra aproximação/evitação aprendida pela Sphere. A fase sem recompensa testa estabilidade sem atualização, não esquecimento sob atividade concorrente. A restauração é de snapshot em memória para uma instância nova, não testa serialização em disco nem o ciclo Android stop/restart. Esses limites serão mantidos explícitos na análise.

Comando para execução local:
```bash
git pull --ff-only origin feat/neural-plasticity-learning

./gradlew :core:domain:test \
  --tests dev.snnsphere.domain.BeaconValueAcquisitionReversalRetentionExperimentTest

cat core/domain/build/reports/experiments/beacon-value-acquisition-reversal-retention.csv
```

**Resultado da Rodada 3 — executada e analisada em 2026-12-01**

O mantenedor confirmou `BUILD SUCCESSFUL` para `BeaconValueAcquisitionReversalRetentionExperimentTest` e forneceu o CSV completo.

| Etapa | Valor Beacon positiva | Valor Beacon negativa | Diferença |
|---|---:|---:|---:|
| BASELINE | 0,000000 | 0,000000 | 0,000000 |
| ACQUISITION_DISCRIMINATION | +0,999980 | −0,999983 | +1,999963 |
| REWARD_FREE_RETENTION | +0,999980 | −0,999983 | +1,999963 |
| IN_MEMORY_SNAPSHOT_RESTORE | +0,999980 | −0,999983 | +1,999963 |
| VALENCE_CONTINGENCY_REVERSAL | −1,000000 | +1,000000 | −2,000000 |

Interpretação:
- **Aquisição/discriminação:** a partir de valores basais iguais a zero, o Critic aprendeu valores quase máximos e opostos para estados cuja única diferença era a valência Beacon. Bearing, distância e estado corporal foram mantidos iguais.
- **Estabilidade sem recompensa:** os valores e parâmetros permaneceram inalterados durante 50 observações sem atualização. Isso demonstra estabilidade quando o Critic não é atualizado, não resistência ao esquecimento sob atividade concorrente.
- **Restauração em memória:** uma nova instância recebeu o snapshot e reproduziu exatamente os pesos/valores da instância treinada. Isso valida a transferência do snapshot em memória, não o armazenamento em disco nem o ciclo Android stop/restart.
- **Reversão:** mantendo os estados e suas valências, mas invertendo as contingências de recompensa, o Critic inverteu os sinais dos valores estimados. Isso é evidência de adaptação da representação de valor à contingência aprendida.

**Conclusão delimitada:** a implementação atual do Critic demonstra aquisição, discriminação, estabilidade sem atualização, restauração de snapshot em memória e reversão de valor em um harness controlado. Não demonstra que a Sphere aprendeu uma política de aproximação/evitação, que o Critic influencia a seleção de ações, que houve alteração comportamental fechada, ou que a aprendizagem sobrevive a uma reinicialização real. O Critic estima valor e não seleciona ações motoras.

**Status: RODADA 3 VALIDADA.** Com isso, as três rodadas autorizadas foram concluídas. Nenhuma alteração em política, decoder, encoder ou runtime de produção foi feita durante a auditoria.

### Encerramento da auditoria — síntese e decisão

As evidências sustentam três conclusões em níveis distintos:

1. **Transmissão sensorial/associativa V3 — demonstrada no harness congelado.** Estímulos direcionais recrutam de forma consistente as populações associativas correspondentes em 20 seeds; há também modulação direcional agregada do readout motor, embora RIGHT−CONTROL isoladamente tenha permanecido inconclusivo.
2. **Aprendizagem de valor Beacon pelo Critic — demonstrada no harness controlado.** O Critic adquire valores opostos para valências distintas, mantém esses valores sem atualização, transfere o snapshot em memória e adapta os valores quando as contingências são invertidas.
3. **Aprendizagem de política motora e retenção entre sessões — ainda não demonstradas.** Não temos evidência de que a informação de valor modifique a escolha motora da Sphere, nem de que uma política comportamental adquirida sobreviva a parar/reiniciar o runtime.

Decisão por etapa:
- **Avançar:** preservar a arquitetura e as evidências atuais como baseline; não descartar a V3 nem o Critic.
- **Corrigir/pré-requisito antes de declarar aprendizagem comportamental:** estabelecer uma ligação causal mensurável entre valor/erro TD, plasticidade nas projeções relevantes e seleção de ações, sem converter valência diretamente em comando motor. A ausência de um canal sensorial radial progressivo de proximidade também permanece uma limitação da representação atual.
- **Não declarar ainda:** navegação aprendida, aproximação/evitação aprendida, política motora consolidada ou retenção comportamental pós-restauração.

A próxima intervenção, caso aprovada, deve ser uma alteração experimental isolada e instrumentada para testar se a experiência e o sinal de aprendizagem conseguem modificar a política motora de forma mensurável. A integração em produção deve aguardar evidência de mudança de comportamento, e a persistência deve ser avaliada separadamente por um ciclo real de exportação/restauração.

O limite de três rodadas foi respeitado. Qualquer nova rodada investigativa ou alteração de comportamento requer uma nova decisão explícita do mantenedor.

### Rodada 3 — aprendizagem Beacon e retenção em simulação controlada

Objetivo: verificar se a cadeia atual consegue adquirir, discriminar, inverter e reter contingências; testar shaping somente como condição experimental isolada, sem ativá-lo no runtime de produção.

Condições:
- positiva e negativa isoladas;
- Beacons simultâneas;
- reversão de valência sem mudança de posição/aparência;
- controles sem atualização de aprendizagem e com valência/posição permutadas;
- persistência: treinar, exportar, restaurar em instância nova e repetir avaliação;
- adaptação pós-restauração e medição de interferência.

Coletas:
- aproximação/evitação, escolha relativa, distância ao longo do tempo e sucesso de interação;
- recompensa ambiental, valor do Critic e erro TD;
- mudanças sinápticas por população/projeção;
- retenção pré/pós-restauração e adaptação após reversão;
- CSV determinístico com seed, condição e parâmetros.

## Critérios para encerrar a auditoria

A auditoria termina após até três rodadas, mesmo que resultados sejam inconclusivos. Não será aberta uma quarta rodada sem nova decisão explícita. Ao final, emitir decisão por etapa: avançar, corrigir pré-requisito, ou rejeitar hipótese. Nenhuma alteração prática na política do runtime será feita durante essas rodadas; novos mecanismos (proximidade sensorial, reward shaping, SI/EWC, memória espacial/episódica) poderão ser avaliados em harnesses isolados e só depois submetidos a decisão de implementação.

## Convenções de evidência

- **Implementado:** existe no código.
- **Testado:** teste automatizado executado e resultado conhecido.
- **Observado:** comportamento visto no dispositivo, sem inferência causal.
- **Demonstrado:** efeito reproduzível em ensaio controlado, com controles e métricas adequadas.

Não declarar execução de testes, build ou observação que não tenha sido confirmada pelo mantenedor ou por resultado automatizado disponível. Resultados negativos e inconclusivos são evidências válidas.


**Correção de compilação — 2026-12-01**

A primeira execução local de `SensorimotorV3CausalityExperimentTest` não chegou a executar o ensaio: o compilador Kotlin rejeitou a constante `RECORDING_SECONDS`, que referenciava `RECORDING_STEPS` declarado posteriormente no companion object. A declaração foi reordenada para inicializar primeiro `RECORDING_STEPS`. Correção publicada no commit `13309c5`. A correção foi confirmada pelo mantenedor em nova execução local: `BUILD SUCCESSFUL`, seguida da geração do CSV completo e análise registrada na seção da Rodada 2. A falha inicial foi apenas de compilação; não produziu dados experimentais.

## Intervenção autorizada — política Actor treinável por erro TD (2026-12-01)

Após o encerramento das três rodadas de auditoria, o mantenedor autorizou uma nova intervenção experimental isolada: transformar o erro TD em sinal de aprendizagem da política de ações, sem regra direta valência→movimento.

Foi adicionada a classe `TdActorPolicy` em `:core:domain` e seu teste focal `TdActorPolicyTest`. A política começa uniforme, mantém preferências lineares por ação sobre as 13 features do estado do Critic, amostra ações por softmax e atualiza os parâmetros pelo gradiente da log-política acumulado em traços de elegibilidade, ponderado pelo erro TD observado. O sinal TD negativo reduz a preferência relativa pela ação escolhida; o positivo a reforça. O mecanismo aceita snapshot/restauração em memória e reinicia os traços transitórios.

O teste usa um ambiente contextual sintético com seed fixa para avaliar aquisição, discriminação contextual, efeito de TD negativo, restauração e reversão de contingências. Esse harness testa o algoritmo Actor, não a SNN nem o habitat físico. A execução local ainda está pendente.

**Limite de escopo:** o runtime Android, o decoder competitivo em produção, o encoder, a topologia, a configuração STDP e a persistência existente não foram alterados. O Actor experimental ainda não está conectado ao scheduler nem controla a Sphere. Não declarar aprendizagem comportamental integrada com base apenas no teste sintético.

Próximo gate, após validação local: harness fechado Sphere-500 V3 + Actor spiking + Critic TD + ambiente Beacon, comparando política congelada e treinável em seeds pareadas, aquisição e reversão. Só depois de evidência comportamental consistente considerar integração Android e persistência em disco do Actor.

Detalhes: [Intervenção experimental Actor–Critic TD](2026-12-01-td-actor-policy-intervention.md).


## Resultado do Actor contextual e gate seguinte (2026-12-01)

O mantenedor executou `TdActorPolicyTest` e a suíte completa `:core:domain:test`; ambos reportaram `BUILD SUCCESSFUL`, com 57 testes na suíte. O resultado valida aquisição, discriminação contextual, efeito de TD negativo, restauração em memória e reversão no contextual bandit sintético. Não demonstra integração SNN–Actor, navegação Beacon, política motora aprendida ou retenção após reinicialização.

A intervenção autorizada permanece experimental e isolada. A análise arquitetural do passo seguinte exige que o Actor receba também taxas observadas das quatro populações motoras da SNN, além do estado contextual do Critic. Sem isso, o Actor poderia aprender diretamente do estado do habitat e ignorar a cadeia neural, o que não responderia ao objetivo científico do projeto. O protocolo fechado, com V3, encoder Beacon, Actor congelado versus treinável, Critic TD, shaping de potencial experimental, aquisição/reversão e telemetria pareada, foi especificado no documento [Intervenção experimental Actor–Critic TD](2026-12-01-td-actor-policy-intervention.md).

O runtime Android permanece inalterado. O próximo trabalho autorizado é implementar esse harness e a extensão experimental de contexto neural; a integração de produção e persistência em disco continuam bloqueadas até evidência comportamental replicável.


A implementação experimental subsequente adicionou SensorimotorActorObservation e MotorPopulationEvidence ao Actor: além das 13 features contextuais do Critic, a política pode receber quatro taxas motoras medidas da SNN (LEFT/RIGHT/UP/DOWN), normalizadas a 500 Hz. Foi incluído teste sintético em que apenas a evidência motora muda entre contextos. Essa extensão ainda aguarda execução local; não é integração Android nem evidência de causalidade neural. Commits: 1f2210f (extensão Actor), ec3fe54 (observação), 1c763c7 (teste), 3b98991 e 9812cc7 (revisões). O próximo passo depende da validação deste teste antes de implementar o harness fechado Sphere-500 V3.


## Validação do Actor com evidência neural e harness fechado publicado (2026-12-01)

O mantenedor confirmou `BUILD SUCCESSFUL` no teste focal `TdActorPolicyTest` e na suíte `:core:domain:test`, agora com 58 testes. Os três testes focais passaram. Isso valida o Actor contextual e a sua capacidade sintética de condicionar preferências às quatro features de atividade motora, mas não é evidência de comportamento no habitat.

Foi publicado `SensorimotorBeaconActorCriticClosedLoopExperimentTest` em `:core:neural`, usando a topologia Sphere-500 V3 e o encoder Beacon real (neurônios sensoriais 64–95). O Actor escolhe a ação a partir do estado contextual e das taxas LEFT/RIGHT/UP/DOWN efetivamente medidas após cada integração da SNN; a ação movimenta `SphereMotor`; a transição produz shaping de potencial de proximidade assinado por valência e evento terminal de contato; o Critic TD atualiza e fornece o erro TD ao Actor treinável.

Condições pareadas: Actor treinável com evidência motora neural; Actor congelado; Actor treinável com as quatro features motoras ablacionadas. O protocolo tem oito seeds, quatro episódios por fase (aquisição e reversão), Beacons fixas com valências trocadas na reversão, CSV por passo/episódio e contrastes pareados com IC 95%. A telemetria inclui atividade sensorial, associativa e motora, probabilidades, ações, posição, distância, recompensa, valor/erro TD, trajetória, contatos e alterações dos parâmetros.

**Escopo/limite:** STDP, homeostase e reward-modulated STDP permanecem desativados. A SNN participa como substrato sensorial/associativo/motor observado, mas os pesos sinápticos são mantidos congelados e verificados por igualdade antes/depois de cada episódio. O aprendizado deste ensaio é do Actor externo condicionado pela atividade real das populações motoras. Ainda não prova plasticidade sináptica da SNN, retenção em disco ou runtime Android. O teste automatizado foi publicado, mas ainda aguarda execução local e análise dos CSVs.

Arquivos e protocolo detalhado em [Intervenção experimental Actor–Critic TD](2026-12-01-td-actor-policy-intervention.md). Commits do harness: `21b8e3426775b70f3a7c74fea482e2b22ee1d642`; correção de término de episódio: `d65ba60ed2eaf2c1806a0112a39e647d5f1da85a`; documentação: `f46124b509bc90df9827a6534dfb622f74cce7c4`.


O harness foi ampliado com um quarto controle negativo `TRAINABLE_WITHOUT_BEACONS`: nenhuma Beacon é codificada e o potencial Beacon fica zerado, permitindo medir deriva por atividade espontânea/exploração sem pista de valor. As quatro condições do protocolo agora são Actor treinável com evidência motora, Actor congelado, Actor treinável com ablação das taxas motoras e Actor treinável sem Beacon. Commit do controle: `38dcb5e1c1f5e28069253e8058a0af5cc0ffd2ff`; documentação: `973b66d89b823da6ccdf162b784a3eeaadf6a9c8`.


Refinamento do controle causal: o quarto braço do harness é `TRAINABLE_WITHOUT_SNN_BEACON_INPUT`, não uma remoção da Beacon do ambiente. A Beacon permanece no estado contextual do Actor/Critic e na recompensa, mas o encoder não estimula os neurônios Beacon 64–95. Isso compara a condição completa com a ablação da entrada sensorial para a SNN, mantendo contexto e reforço constantes. O braço `TRAINABLE_WITHOUT_MOTOR_EVIDENCE` continua removendo somente as quatro taxas motoras da observação do Actor. Commit: `eac75635e21af331035d13ea46482e90d40534e6`; documentação atualizada: `7cc9204703d64e49f02ec752e4a8256c891533c6`.


## Resultado do primeiro harness fechado Actor–Critic — 2026-12-01

O mantenedor executou o ensaio Sphere-500 V3 e compartilhou a telemetria agregada: 256 episódios e 256.000 passos, em oito seeds, quatro condições e duas fases (aquisição/reversão). Todos os episódios terminaram em timeout, sem contatos Beacon. O deslocamento médio foi de aproximadamente 0,02 unidade por episódio.

A ablação da entrada Beacon na SNN reduziu spikes sensoriais médios de 3,51 para 0,064 por passo, atividade associativa de aproximadamente 38–41 Hz para 1,7–1,8 Hz e alterou as taxas motoras. Isso confirma que a entrada sensorial modifica a dinâmica neural medida. Contudo, as probabilidades do Actor permaneceram praticamente uniformes (~25% por ação), e as condições com ablação das taxas motoras ou da entrada Beacon na SNN produziram trajetórias e métricas comportamentais idênticas à condição completa. O Actor alterou pesos (delta L1 médio ~0,069), mas não demonstrou mudança funcional de política. A diferença de recompensa entre Actor treinável e congelado foi inconclusiva em aquisição e reversão; nenhum contato ocorreu.

**Conclusão atualizada:** a transmissão sensorial/associativa está demonstrada também no harness fechado, mas a cadeia atividade neural → política do Actor → comportamento não foi demonstrada. O resultado não autoriza afirmar aprendizagem motora, aproximação/evitação, reversão comportamental ou retenção. O divisor de 500 Hz aplicado às taxas motoras é uma possível causa de subescala (as taxas observadas são em geral 1–4 Hz), ainda não confirmada. A política quase uniforme também exige examinar escala de todas as features, logits, pesos por grupo, temperatura e magnitude do TD error.

**Próximo gate experimental:** calibrar de forma controlada o ganho/normalização das quatro features motoras e instrumentar logits/contribuições por grupo; comparar contexto-only e observação com evidência neural em seeds pareadas. Não alterar o runtime, não habilitar plasticidade SNN e não aumentar o horizonte de episódio antes de estabelecer que a política efetivamente diferencia ações. O detalhe dos dados, limites e decisão está em [Intervenção experimental Actor–Critic TD](2026-12-01-td-actor-policy-intervention.md).


## Próxima intervenção publicada: calibração da escala Actor (2026-12-01)

Foi publicada uma segunda intervenção experimental para investigar por que as taxas motoras observadas da SNN quase não alteraram as probabilidades do Actor. `MotorPopulationEvidence` agora aceita uma referência de normalização explícita (500 Hz por padrão, preservando o uso atual), e `TdActorPolicy.policyDiagnostics()` expõe logits, contribuições separadas do contexto e da evidência motora, além das normas L2 dos grupos.

O ensaio fechado adiciona braços pareados com referências de 50, 10 e 2,5 Hz, mantendo 500 Hz como baseline, e conserva os controles contextual-only, Actor congelado e ablação sensorial Beacon. A coleta permanece com oito seeds, aquisição/reversão e 1.000 passos por episódio: 448 episódios / até 448.000 passos. O CSV por passo agora permite identificar se a contribuição neural é pequena por escala de entrada, por pesos aprendidos ou por softmax/temperatura. Não se escolhe antecipadamente um ganho vencedor; amplificação que gere logits extremos ou saturação não será considerada sucesso.

O teste focal de domínio inclui uma verificação da relação entre referência de normalização, norma das features e decomposição de logits. Execução local pendente; os três comandos e o protocolo estão registrados em `2026-12-01-td-actor-policy-intervention.md`. Nenhuma mudança no runtime Android ou plasticidade SNN.


## Resultado da segunda intervenção Actor–Critic: calibração da escala (2026-12-01)

O mantenedor confirmou `BUILD SUCCESSFUL` no teste focal do Actor, na suíte completa de domínio e no harness fechado Sphere-500 V3. A grade de referência motora 500/50/10/2,5 Hz mostrou aumento proporcional da norma das features e das contribuições motoras. Em 500/50/10 Hz, as contribuições aos logits permaneceram pequenas; em 2,5 Hz, tornaram-se perceptíveis e, para algumas ações, superaram as contribuições contextuais.

Apesar disso, não houve contatos Beacon em nenhuma condição. Os contrastes de recompensa e trajetória entre baseline e contexto-only/ablação sensorial permaneceram exatamente zero. O braço 2,5 Hz aumentou o percurso em reversão, mas não demonstrou aproximação útil; o contraste de recompensa permaneceu inconclusivo. Logo, ganho de feature e alteração de probabilidade não são evidência suficiente de aprendizagem comportamental.

**Conclusão:** o Actor ainda pode contornar a SNN porque recebe diretamente bearing, erro de alvo, distância e valência do estado ambiental. A calibração confirma que escala influencia a contribuição matemática, mas não demonstra que as taxas motoras absolutas contenham sinal direcional útil ou sustentem navegação. Não selecionar 2,5 Hz como parâmetro definitivo, não aumentar arbitrariamente learning rate/temperatura/horizonte e não integrar ao runtime.

**Próximo gate proposto:** nova rodada isolando contexto-only, neural-only e contexto+neural; no braço neural-only, o Actor recebe somente atividade associativa/motora da SNN, enquanto Critic e recompensa mantêm o estado ambiental completo. Incluir controles de ablação/desalinhamento temporal e testar representação por contrastes de populações oponentes, registrando se a atividade neural prediz direção antes de avaliar aprendizagem. Essa nova rodada exige autorização explícita, pois as três rodadas da auditoria original já foram encerradas. Nenhuma alteração no runtime Android, plasticidade SNN ou persistência.


## Terceira intervenção autorizada: isolamento de informação Actor–SNN (2026-12-01)

O mantenedor autorizou comparar contexto-only, neural-only e contexto+neural, com controles de ablação e desalinhamento temporal. Foi implementada uma observação experimental de 25 features: 13 contextuais, seis associativas (quatro taxas direcionais e dois contrastes oponentes) e seis motoras (quatro taxas e dois contrastes oponentes). Os contrastes preservam sinal direcional e não fazem mapeamento valência→ação.

O novo harness `SensorimotorBeaconActorCriticInformationIsolationExperimentTest` usa cinco condições pareadas: `CONTEXT_ONLY`, `NEURAL_ONLY`, `CONTEXT_AND_NEURAL`, `NEURAL_DELAYED_25_STEPS` (atraso de 25 ms) e `NEURAL_ABLATED`. A entrada Beacon da SNN é mantida em todas as condições; a ablação remove apenas a evidência neural entregue ao Actor. Critic e recompensa continuam recebendo o estado ambiental completo. O protocolo usa oito seeds, aquisição/reversão, quatro episódios por fase/condição e até 1.000 passos: 320 episódios / até 320.000 passos.

O Actor agora expõe contribuições contextuais, associativas, motoras e neurais agregadas. O novo ensaio escreve relatórios CSV próprios e não sobrescreve os relatórios das calibrações anteriores. STDP, homeostase, reward-modulated STDP e runtime Android permanecem inalterados. A execução local é obrigatória antes de interpretar qualquer resultado; implementação publicada não equivale a teste aprovado.


## Resultado da terceira intervenção Actor–SNN: isolamento de informação (2026-12-01)

O harness de cinco condições foi executado em oito seeds, aquisição e reversão. A evidência atualiza parcialmente a hipótese de acoplamento neural: a ablação da evidência neural entregue ao Actor já não produz trajetórias idênticas. Em aquisição, contexto+neural percorreu mais que contexto-only (+0,00347; IC95% +0,00020 a +0,00675), e neural-only percorreu mais que neural-ablated (+0,00346; +0,00128 a +0,00565). Em reversão, neural-only percorreu mais que contexto-only (+0,02907; +0,01823 a +0,03992) e neural-ablated (+0,03066; +0,02089 a +0,04044).

Isso demonstra influência funcional das features neurais sobre a quantidade de movimento, mas **não demonstra navegação ou orientação útil**. Não houve contatos positivos/negativos. Em aquisição, os contrastes de recompensa de contexto+neural/neural-only contra contexto-only e ablação incluem zero. Em reversão, neural-only superou a evidência atrasada em recompensa (+0,21948; IC95% +0,04112 a +0,39784), um único contraste positivo que exige replicação e cautela diante das comparações múltiplas. Os demais contrastes centrais de recompensa na reversão permanecem inconclusivos.

Conclusão atualizada: atividade neural altera a política/locomoção do Actor externo e pode carregar informação temporalmente relevante, mas não há evidência suficiente de que oriente aproximação/evitação Beacon ou que a política tenha aprendido a reversão. A SNN continua sem plasticidade nesta experiência (STDP/homeostase/reward-modulated STDP desativados); não há evidência de consolidação ou retenção comportamental. O próximo gate é análise direcional por passo — aproximação/afastamento projetado, alinhamento dos contrastes neurais com ação e inversão após troca de valência — antes de autorizar uma nova intervenção. Runtime Android permanece inalterado.


## Análise direcional temporalmente alinhada: resultado e próximo gate (2026-12-01)

Foi realizada análise por passo pareando features neurais pré-ação ao deslocamento real subsequente, com correlações calculadas por seed. O resultado não mostra sinal direcional estável. Na aquisição, progresso favorável foi positivo em 7/8 seeds em context+neural, mas também em 6/8 nas condições de controle. Na reversão, somente 4/8 seeds foram positivas em context+neural e neural-only; neural-ablated foi positiva em 5/8. Correlações associativas horizontais ficaram próximas de zero; sinais associativos verticais e motores foram muito heterogêneos entre seeds.

A análise anterior que correlacionava atividade neural ao vetor até a Beacon positiva foi metodologicamente inadequada para inferir predição motora. Foi substituída pela análise atual, que usa deslocamento efetivo após a ação e a atividade registrada antes dela.

**Decisão:** suspender novas varreduras de ganhos e expansão de seeds. O próximo trabalho será auditoria de mecanismo: canais/populações e ordem das features, janelas e escalas de spike-rate, decoder motor, mapeamento de ações e sinal de potencial/recompensa. Criar testes determinísticos de canal→feature, ação→deslocamento e shaping antes de nova experiência integrada. Não há base para integrar ao runtime ou habilitar plasticidade sináptica.


## Auditoria determinística do caminho sensório-motor — implementação publicada (2026-12-01)

A auditoria do código-fonte confirmou consistência nominal entre os eixos: o encoder Beacon usa LEFT/RIGHT para X negativo/positivo e UP/DOWN para Y negativo/positivo; o decoder motor calcula RIGHT−LEFT e DOWN−UP; o atuador aplica comandos positivos diretamente aos eixos X/Y. A valência ocupa neurônios contextuais separados dos 12 neurônios direcionais de cada Beacon.

Uma distinção arquitetural foi explicitada: no harness de isolamento Actor–Critic, o NeuralMotorDecoder fornece taxas observadas como features; ele não comanda o SphereMotor. A ação efetiva é amostrada pelo Actor como MotorAction e convertida em MotorCommand. Assim, o movimento obtido nesse harness não pode ser descrito como saída motora direta da SNN.

Foram publicados testes determinísticos para:
- quatro canais cardinais do BeaconSensorEncoder, separação de valência e invariância direcional com a distância;
- sinais oponentes do NeuralMotorDecoder;
- sinal dos comandos e deslocamento no SphereMotor.

Commits: 7147934a6c75621649ce6895ff09d34a53d9fcd6, e23d2392fde1968804aff91791319e0688dba815 e 2d3892ec8d183336947f4de0929019e05c399dc3. A execução local ainda está pendente; não registrar esses testes como aprovados até receber os resultados.

Próxima etapa, condicionada à validação: teste causal isolado de cada canal sensorial cardinal até sua população associativa correspondente, incluindo controles de valência e estímulos sem bearing. A avaliação deve usar taxas/spikes da população-alvo e populações não-alvo, com múltiplas seeds e janelas temporais definidas. Somente depois disso voltar a investigar a influência neural sobre a seleção de ação. Runtime Android, STDP de produção e persistência permanecem inalterados.


### Validação local da auditoria determinística (2026-12-01)

O mantenedor executou após atualizar a branch para o commit 0141a168:

- `./gradlew :core:domain:test` — BUILD SUCCESSFUL.
- `./gradlew :core:domain:test --tests dev.snnsphere.domain.BeaconSensorEncoderTest --tests dev.snnsphere.domain.NeuralMotorDecoderTest --tests dev.snnsphere.domain.SphereMotorTest` — BUILD SUCCESSFUL.

Os testes focais e a suíte completa de domínio passaram. Isso valida os contratos determinísticos de codificação cardinal, separação de valência, sinais do decoder e deslocamento do atuador no ambiente local informado pelo mantenedor. Não amplia a evidência para transmissão causal dentro da SNN, aprendizagem da política ou controle neural direto do atuador.

**Decisão:** encerrar a etapa de convenções geométricas/sinais e avançar para o experimento causal sensorial→associativo, sem alterar o runtime de produção.


## Próximo experimento — causalidade Beacon bearing→associativo (2026-12-01)

Publicado `SensorimotorBeaconAssociativeChannelCausalityExperimentTest` no commit `1756998c2b89061c2d37b8f8892c0ebf435cf596`. O protocolo usa 8 seeds e 11 condições: sem estímulo, valência positiva/negativa sem bearing e quatro bearings cardinais cruzados com as duas valências. A rede Sphere-500 V3 recebe apenas os estímulos do encoder Beacon; drive espontâneo e plasticidade ficam desativados. Não há Actor, Critic, decoder motor ou movimento.

A variável primária é a seletividade associativa: taxa da população correspondente ao bearing menos a média das outras três. O relatório CSV inclui taxas por população e atividade sensorial, permitindo distinguir ausência de entrada, falha de propagação e propagação não seletiva. A execução local está pendente; nenhuma conclusão empírica foi registrada ainda.

### Auditoria do primeiro ensaio causal Beacon→associativo — configuração corrigida (2026-12-01)

O CSV inicial (88 observações, oito seeds e 11 condições) apresentou spikes sensoriais, mas atividade associativa exclusivamente horizontal: UP/DOWN ficaram em 0 Hz em todas as observações. A investigação do código identificou que o ensaio instanciava `BeaconSensorEncoder` com a lista completa dos 96 neurônios sensoriais. O encoder usa os primeiros 32 IDs, enquanto a topologia Sphere-500 V3 reserva os IDs 64–95 para os dois canais Beacon e os seus canais de valência. Portanto, o estímulo foi aplicado aos grupos sensoriais legados (IDs 0–31), não à entrada Beacon V3. O padrão medido não permite concluir que os canais associativos V3 estejam defeituosos.

O harness foi corrigido para passar exclusivamente `sensoryIds.subList(64, 96)` ao encoder, com verificação de tamanho e comentário explicando a convenção V3. Commit: `d7f7a2cbe05184187b7ba780161f30657078e40d`. A nova execução local está pendente. Até a repetição, o CSV inicial fica classificado como diagnóstico de configuração inválida e não entra na linha de evidência causal do projeto.

Decisão: repetir o mesmo protocolo e seeds com a faixa correta; não alterar a topologia, os pesos, o runtime ou os parâmetros de dinâmica antes de observar o resultado corrigido.



## Próximo gate experimental — causalidade associativa→motora (2026-12-01)

Após a repetição válida do ensaio Beacon bearing→associativo, foi autorizado avançar para o próximo elo do circuito, sem alterar runtime ou parâmetros de produção. O novo `SensorimotorAssociativeToMotorCausalityExperimentTest` isola a projeção associativa→motora na topologia Sphere-500 V3.

A intervenção direta estimula exclusivamente os neurônios associativos excitatórios de um canal cardinal e mede todas as populações motoras. A auditoria estrutural acompanha as sinapses de saída e verifica a existência de projeções para o motor homônimo e ausência de projeções para os três motores não correspondentes. Quatro controles adicionais repetem a estimulação de cada canal em uma rede cuja probabilidade de projeção associativa→motora foi zerada globalmente; eles testam a dependência da resposta em relação a esse conjunto de projeções, não a ablação seletiva de um único canal. O braço de entrada natural usa o encoder Beacon real e mede a série temporal sensorial/associativa/motora; o controle de valência sem bearing remove os 12 alvos sensoriais direcionais e mantém os dois alvos contextuais.

Protocolo: 8 seeds (98101–98108), 14 condições por seed (controle, quatro intervenções diretas, quatro intervenções diretas com todas as projeções associativa→motora ablacionadas, quatro bearings naturais e valência-only), 250 passos de aquecimento e 500 passos registrados por condição. Saídas: CSV agregado por seed/condição e CSV por passo com spikes em cada população. Sem Actor, Critic, decoder motor, movimento, recompensa ou plasticidade; drive espontâneo e mecanismos STDP/homeostáticos estão desativados.

**Critério de interpretação:** (a) a intervenção direta deve recrutar o motor correspondente acima dos não correspondentes de forma replicável; (b) o braço natural deve apresentar sequência temporal compatível com entrada sensorial→associativa→motora; (c) o controle valência-only deve distinguir atividade contextual de recrutamento direcional. A resposta natural, isoladamente, não prova causalidade da projeção associativa→motora; a intervenção direta é o teste causal do elo. Mesmo um resultado positivo não demonstra que a saída motora neural controla o corpo, nem aprendizagem. Execução local e análise dos dois CSVs pendentes. Runtime, pesos e regras de aprendizagem de produção permanecem inalterados.



## Evidência obtida — transmissão associativa→motora (2026-12-01)

O experimento `SensorimotorAssociativeToMotorCausalityExperimentTest` foi executado e os relatórios agregados foram versionados em `docs/experiments/data/associative-to-motor-causality/`. O CSV agregado contém 112 observações (14 condições × 8 seeds, 98101–98108). 

Na estimulação direta, LEFT/RIGHT/UP/DOWN associativos recrutaram seus motores homônimos em 8/8 seeds, com taxas médias de 212,50/211,84/209,10/207,90 Hz, respectivamente; motores não correspondentes ficaram silenciosos. A primeira resposta motora ocorreu no passo 3. A topologia mostrou 576 projeções correspondentes por seed para LEFT/RIGHT, 560 para UP/DOWN e zero projeções para motores não correspondentes.

Nas quatro condições de ablação global das projeções associativo→motor, a atividade associativa estimulada permaneceu, enquanto todas as populações motoras ficaram em 0 Hz nos oito seeds. Resultado compatível com dependência causal da resposta direta em relação à classe de projeções ablacionada. A ablação não foi seletiva por canal.

Na entrada Beacon natural, a população associativa correspondente foi recrutada em 8/8 seeds por direção. As taxas motoras correspondentes médias foram LEFT 4,69 Hz (8/8 seeds), RIGHT 0,95 Hz (6/8), UP 4,85 Hz (7/8) e DOWN 3,00 Hz (8/8). Os primeiros spikes associativos surgiram em média nos passos 9,75–11,75; os primeiros spikes motores correspondentes, quando presentes, nos passos médios 39,0–76,17. Valence-only não produziu spikes motores; o controle sem estímulo permaneceu silencioso.

Conclusão limitada: a capacidade causal da projeção associativa→motora está demonstrada sob estimulação artificial direta, com dependência da classe de projeções. A entrada sensorial natural apresenta recrutamento motor direcional mais fraco e variável; os agregados são compatíveis com a sequência temporal, mas não provam sozinhos a causalidade da rota natural. O drive direto de 32 nA em cada passo de 1 ms por 500 passos gera taxas >200 Hz e não deve ser interpretado como regime fisiológico. Não há evidência ainda de comando motor corporal, movimento, aprendizagem ou plasticidade. 



### Correção e análise do relatório temporal

O relatório temporal não está vazio: contém 56.000 linhas de dados (112 condições-seed × 500 passos), 2.575.382 bytes, mais o cabeçalho. A leitura inicial por caminho falhou em retornar o conteúdo, mas o blob Git foi recuperado integralmente.

Nas condições Beacon naturais, os spikes sensoriais aparecem no passo 0 em todos os oito seeds. O primeiro spike associativo correspondente ocorre em média nos passos 9,75 (LEFT), 10,875 (RIGHT), 10,75 (UP) e 11,75 (DOWN). O primeiro spike motor correspondente ocorre em média nos passos 39 (LEFT, 8/8 seeds), 76,17 (RIGHT, 6/8), 58,14 (UP, 7/8) e 57,875 (DOWN, 8/8). A latência entre primeiro spike associativo correspondente e primeiro motor correspondente é 29,25; 65; 47,43; e 46,13 passos, respectivamente. Não há spikes em motores fora do canal correspondente nas condições naturais direcionais.

A latência varia por seed (LEFT 17–46; RIGHT 32–130; UP 16–189; DOWN 17–159 passos). RIGHT não recruta motor em 2/8 seeds e UP em 1/8. A condição valence-only produz atividade sensorial em todos os seeds e associativa em 7/8, mas nenhum spike motor; controle sem estímulo é silencioso. Isso reforça a ordenação sensorial→associativa→motora e a seletividade direcional da resposta natural, mas não demonstra causalidade da rota natural sem ablação/intervenção aplicada nessa própria condição. O resultado não inclui decoder, atuador ou deslocamento.

A leitura temporal corrige a pendência anteriormente registrada. Próximo experimento recomendado: ablação seletiva de cada canal associativo→motor durante entrada Beacon natural, pareada com sham e com medição temporal, para testar se a saída motora natural desaparece especificamente quando sua projeção correspondente é interrompida.


## Decisão de governança experimental — teto de cinco experimentos antes do Runtime Android (2026-12-01)

Esta decisão do mantenedor **substitui o plano anterior de três rodadas**: serão realizados no máximo cinco experimentos adicionais, contando o ensaio de ablação seletiva natural descrito abaixo e todos os ensaios de aprendizagem. O limite é um teto, não uma meta; se a evidência for suficiente antes, a investigação será encerrada sem preencher vagas restantes.

Distribuição de trabalho aprovada como plano inicial:
1. Ablação seletiva associativo→motor sob Beacon natural (experimento atual).
2. Aquisição comportamental: testar se experiência altera a política de ação, com Actor congelado/treinável e controles de evidência neural/contextual.
3. Reversão: trocar valências mantendo posições e testar adaptação da política, não apenas inversão do valor do Critic.
4. Retenção: avaliar a política após interrupção e restauração, distinguindo estado transitório e parâmetros consolidados.
5. Confirmação integrada: replicar apenas o efeito mais informativo, com controles pré-especificados e telemetria suficiente.

Não serão adicionadas varreduras exploratórias ou ajustes de parâmetros como experimentos independentes para contornar o teto. Se um ensaio revelar falha de mecanismo, a decisão será corrigir ou rejeitar a hipótese dentro da mesma etapa, não abrir uma sequência indefinida de novas rodadas.

Ao final do teto (ou antes, se suficiente), serão formuladas uma ou duas hipóteses de aplicação no Runtime Android, com mecanismo esperado, alteração mínima, métricas de sucesso, critérios de rejeição e plano de rollback. Nenhuma integração será presumida como aprovada antes dessa revisão.

## Experimento 1/5 — ablação seletiva associativo→motor sob Beacon natural (protocolo publicado)

Foi criado `SensorimotorNaturalBeaconAssociativeMotorSelectiveAblationExperimentTest`. O objetivo é fechar a lacuna causal deixada pelo ensaio anterior: verificar se a resposta motora observada com entrada Beacon natural depende especificamente da projeção da população associativa correspondente, e não apenas de uma rota paralela ou de atividade global.

O perfil de topologia recebeu o parâmetro opcional `disabledAssociativeMotorChannels`, vazio por padrão. A fábrica preserva a sequência de sorteios da topologia e omite apenas as sinapses de saída do canal selecionado. Assim, as redes pareadas mantêm a mesma seed e a mesma seleção de alvos para as demais projeções; a ablação é estrutural, aplicada na construção da rede. O comportamento padrão V3 não muda e o Runtime Android não passa a usar a ablação.

Protocolo:
- Sphere-500 V3, `COMBINED_DAMPING`, drive espontâneo zero e STDP/homeostase/reward-modulated STDP desativados.
- Oito seeds (98201–98208), com redes novas por condição.
- Para cada Beacon cardinal (LEFT/RIGHT/UP/DOWN): `INTACT`, `MATCHING_ABLATED` e `NONMATCHING_ABLATED`. Inclui-se um controle sem Beacon. Total: 13 condições × 8 seeds = 104 observações, com 500 passos registrados por condição.
- Beacon positiva natural codificada pelo `BeaconSensorEncoder` real e IDs V3 64–95.
- A ablação correspondente remove apenas a saída associativa→motora do canal sob teste. A ablação não correspondente remove outro canal associativo, preservando a via que deveria responder.
- Verificação estrutural por condição: quantidade de sinapses da população associativa testada para o motor correspondente, projeções para motores não correspondentes e quantidade de projeções do canal efetivamente ablacionado.
- Métricas: spikes/taxas sensoriais, associativas e motoras; taxa do motor correspondente versus média dos motores não correspondentes; latência do primeiro spike associativo e motor; séries temporais por passo.

Arquivos produzidos em `core/neural/build/reports/experiments`:
- `sensorimotor-natural-beacon-associative-motor-selective-ablation.csv`
- `sensorimotor-natural-beacon-associative-motor-selective-ablation-steps.csv`

Comando de execução:
```bash
git pull --ff-only origin feat/neural-plasticity-learning

./gradlew :core:neural:test \
  --tests dev.snnsphere.neural.SensorimotorNaturalBeaconAssociativeMotorSelectiveAblationExperimentTest
```

**Status:** executado localmente pelo mantenedor; o teste focal terminou com `BUILD SUCCESSFUL`. Os dois CSVs foram publicados e analisados. Ver resultados na seção seguinte. O ensaio não inclui Actor, Critic, decoder, atuador, movimento, recompensa ou aprendizagem.


## Resultado do experimento 1/5 — ablação seletiva sob Beacon natural (2026-12-01)

O mantenedor confirmou `BUILD SUCCESSFUL` para `SensorimotorNaturalBeaconAssociativeMotorSelectiveAblationExperimentTest` e versionou os dois relatórios em `docs/experiments/data/natural-beacon-selective-ablation/`.

**Integridade dos dados:** o CSV agregado contém 104 observações (13 condições × 8 seeds: 98201–98208). O CSV temporal contém 52.000 linhas de dados (104 condições-seed × 500 passos), além do cabeçalho. A leitura direta do arquivo temporal via `fetch_file` não retornou o conteúdo por limite de tamanho; o blob Git foi recuperado e analisado integralmente.

**Resultado causal primário:**
- Em todas as 32 comparações (quatro direções × oito seeds), a ablação da projeção associativa→motora correspondente reduziu a contagem de spikes do motor-alvo a zero.
- Em todas as 32 comparações, a ablação de um canal não correspondente preservou exatamente a série de spikes motores da condição intacta. As séries sensorial e associativa também permaneceram idênticas entre intacta e ablação não correspondente.
- A atividade sensorial e associativa foi preservada em todas as condições de ablação correspondente: para cada seed/direção, os spikes sensoriais e associativos por passo coincidiram com a condição intacta. Portanto, o desaparecimento motor não é explicado pela remoção da entrada Beacon ou pelo silenciamento da população associativa.
- A auditoria estrutural registrou zero projeções correspondentes após ablação correspondente, preservação das projeções correspondentes na condição intacta e na ablação não correspondente, e zero projeções para motores fora do canal testado.

**Dependência da resposta natural entre seeds:**

| Direção | Intacta com ao menos um spike motor | Primeiro spike associativo médio (passo) | Primeiro spike motor médio, entre respondedores (passo) |
|---|---:|---:|---:|
| LEFT | 6/8 | 11,00 | 34,67 |
| RIGHT | 7/8 | 10,75 | 39,43 |
| UP | 8/8 | 11,13 | 65,88 |
| DOWN | 6/8 | 11,50 | 40,83 |

Nas condições intactas, cinco das 32 combinações direção-seed não apresentaram spikes motores: LEFT 2/8, RIGHT 1/8, UP 0/8 e DOWN 2/8. Portanto, a rota é necessária para a resposta motora quando ela ocorre, mas a entrada Beacon natural não garante recrutamento motor em todos os seeds. As latências motoras são calculadas somente entre os seeds respondedores; em UP há uma cauda de latência (26–152 passos).

**Conclusão delimitada:** há evidência causal forte, sob o protocolo Sphere-500 V3 testado, de que a resposta motora natural observada depende da projeção associativa→motora do canal correspondente. O controle não correspondente, a preservação passo a passo da entrada sensorial/atividade associativa e a verificação estrutural tornam improvável uma explicação por supressão global ou perda do estímulo. O efeito é seletivo e específico por canal.

Isso ainda não demonstra que a Sphere navegue, que o decoder/atuador transforme esses spikes em deslocamento útil, que o Actor aprenda a política, nem que haja plasticidade ou retenção. O experimento foi realizado com STDP, homeostase e modulação por recompensa desativados, sem Actor/Critic/decoder/atuador/movimento. Além disso, a ausência de resposta motora em 5/32 condições intactas mostra que a rota não é suficiente para garantir saída em todas as seeds.

**Decisão:** experimento 1/5 concluído. A projeção associativa→motora correspondente passa a ser um mecanismo causal demonstrado para a resposta motora em spikes, sob as condições do ensaio. Isso não autoriza sua integração isolada no Runtime Android. O próximo experimento planejado (2/5) deve testar aquisição comportamental da política, distinguindo Actor treinável/congelado e os controles relevantes, sem ampliar o teto de cinco experimentos. Nenhuma alteração de runtime é autorizada por este resultado.


## Experimento 2/5 — aquisição da política de aproximação à Beacon (protocolo publicado; 2026-12-01)

Foi criado `SensorimotorBeaconPolicyAcquisitionExperimentTest`, sem alteração de código de produção ou Runtime Android. O ensaio é uma aquisição focal, não uma repetição da matriz de reversão/informação anterior.

**Pergunta primária:** ao longo de episódios de experiência, o Actor modifica seus parâmetros e passa a selecionar ações que produzem aproximação mensurável de uma Beacon positiva?

**Ambiente controlado:**
- Uma Beacon positiva fixa a leste, em (0,68; 0,50); cada episódio começa no estado inicial central do `SphereMotor`.
- Sphere-500 V3, `COMBINED_DAMPING`, drive espontâneo de 2 Hz, entrada Beacon natural via `BeaconSensorEncoder` e IDs sensoriais V3 64–95.
- 8 seeds (98301–98308), 16 episódios sequenciais por condição, até 1.600 passos por episódio. O Actor e o Critic persistem entre episódios da mesma seed/condição; o corpo e a rede SNN são reinicializados a cada episódio.
- STDP, homeostase e modulação por recompensa desativados. Os pesos sinápticos são comparados antes/depois de cada episódio e devem permanecer idênticos.
- Ações discretas do Actor são executadas pelo `SphereMotor`; o Critic recebe estado ambiental e atualiza por TD(0). A recompensa usa shaping por diferença de potencial e recompensa terminal por contato positivo, com penalidade por timeout.

**Condições pareadas:**
1. `TRAINABLE_CONTEXT_AND_NEURAL`: Actor treinável recebe contexto do Critic, evidência associativa e taxas motoras da SNN.
2. `FROZEN_CONTEXT_AND_NEURAL`: mesmas entradas e ambiente, mas pesos do Actor congelados; o Critic continua atualizando para manter o protocolo ambiental.
3. `TRAINABLE_CONTEXT_ONLY`: Actor treinável recebe o mesmo contexto, mas as features associativas/motoras da SNN são omitidas. A SNN continua recebendo Beacon e evoluindo; trata-se de ablação da informação neural na entrada do Actor, não de ablação da rede.

As condições usam os mesmos seeds de rede por seed/episódio e o mesmo seed de amostragem de ações, de modo que a comparação começa com a mesma sequência aleatória até que as políticas divirjam.

**Métricas pré-especificadas:**
- Primárias: progresso espacial (distância inicial menos distância final), progresso de aproximação médio por passo e comparação pareada entre Actor treinável e congelado nas quatro últimas versus quatro primeiras sessões.
- Evidência direta de mudança da política: probabilidade de RIGHT antes e depois do episódio, reavaliada sobre exatamente a mesma observação neural/contextual capturada no primeiro passo.
- Secundárias: taxa de contato positivo, recompensa acumulada, comprimento do trajeto, distribuição/probabilidade de ações, spikes/taxas motoras e associativas, alteração L1 dos pesos Actor/Critic e fração de saturação.
- Controles de integridade: pesos Actor invariantes na condição congelada; pesos sinápticos SNN invariantes em todas as condições.

**Critério de interpretação:** aquisição comportamental exige convergência de evidências — alteração não nula dos pesos/política do Actor, melhora de aproximação nas últimas sessões em relação às primeiras e desempenho superior ao Actor congelado, com consistência entre seeds. Contato positivo é evidência forte, mas sua ausência isolada não invalida progresso espacial reproduzível. A diferença entre contexto+neural e contexto-only estima contribuição incremental das features da SNN; não será presumida de antemão. Se o Actor mudar os pesos sem melhora direcional replicável, isso será classificado como atualização de política sem aprendizagem comportamental demonstrada.

**Limites:** o ensaio usa uma Beacon positiva e um ambiente 2D simplificado; não testa reversão de valência, duas Beacons concorrentes, plasticidade sináptica, consolidação, persistência em disco ou Runtime Android. Mesmo resultado positivo demonstra aprendizagem no Actor externo acoplado a uma SNN congelada, não aprendizagem sináptica da SNN.

Relatórios gerados em `core/neural/build/reports/experiments`:
- `sensorimotor-beacon-policy-acquisition-steps.csv`
- `sensorimotor-beacon-policy-acquisition-episodes.csv`
- `sensorimotor-beacon-policy-acquisition-contrasts.csv`

Comando:
```bash
git pull --ff-only origin feat/neural-plasticity-learning

./gradlew :core:neural:test \
  --tests dev.snnsphere.neural.SensorimotorBeaconPolicyAcquisitionExperimentTest
```

**Status:** protocolo e teste publicados; execução local e resultados pendentes. Experimento 2/5 em andamento. Runtime Android permanece inalterado.


**Correção de execução (2026-12-01):** a primeira execução do experimento 2/5 falhou em `actor.observe` porque o Critic limita separadamente valor e alvo TD a [-1, 1], mas a diferença TD pode, portanto, alcançar [-2, 2], enquanto o Actor aceita sinal de atualização apenas em [-1, 1]. O harness agora normaliza explicitamente `update.tdError / 2.0` na fronteira Critic→Actor, preservando sinal e escala relativa e mantendo o contrato do Actor. Correção publicada no commit `6194bf7`. A execução completa ainda precisa ser repetida; nenhum CSV dessa tentativa deve ser tratado como resultado válido.


## Resultado do experimento 2/5 — aquisição da política de aproximação (2026-12-01)

Os relatórios publicados em `docs/experiments/data/beacon-policy-acquisition/` contêm 384 episódios (8 seeds × 3 condições × 16 episódios) e os respectivos registros temporais comprimidos em gzip. Foram analisados os relatórios de episódios e contrastes pareados; a saída textual do Gradle não foi incluída na mensagem que acompanhou o push, portanto este registro não declara independentemente `BUILD SUCCESSFUL`.

**Resultado primário — não houve aquisição comportamental demonstrada:**
- `TRAINABLE_CONTEXT_AND_NEURAL`: 3 contatos positivos em 128 episódios; progresso médio agregado −0,0443; progresso médio nas quatro últimas sessões −0,0880, contra −0,0054 nas quatro primeiras.
- `FROZEN_CONTEXT_AND_NEURAL`: nenhum contato em 128 episódios; progresso médio agregado −0,0020. O delta L1 dos pesos do Actor foi zero, conforme esperado.
- `TRAINABLE_CONTEXT_ONLY`: 7 contatos positivos em 128 episódios; progresso médio agregado +0,00036; progresso médio nas quatro últimas sessões −0,0069, contra +0,0075 nas quatro primeiras.
- Todos os episódios que não terminaram em contato chegaram ao limite de 1.600 passos. Os contatos não se acumularam na condição contexto+neural nas quatro últimas sessões: houve zero contato nessa janela.

O Actor treinável alterou parâmetros (delta L1 médio por episódio: 0,2571 em contexto+neural e 0,1747 em contexto-only), mas isso não se traduziu em uma preferência estável por RIGHT nem em melhora espacial. Na condição contexto+neural, a probabilidade média de RIGHT foi 0,2505; a média da sonda sobre a mesma observação do primeiro passo foi 0,2565 antes e 0,2564 depois do episódio. Portanto, alteração de pesos não pode ser confundida com aquisição de uma política útil.

**Contrastes pareados por seed (n=8; IC 95%):**
- Progresso nas quatro últimas sessões, contexto+neural menos Actor congelado: −0,08714 [−0,16542; −0,00887].
- Progresso nas quatro últimas sessões, contexto+neural menos contexto-only: −0,08112 [−0,13633; −0,02591].
- Progresso médio por passo nas quatro últimas sessões, contexto+neural menos contexto-only: −0,0000527 [−0,0000917; −0,0000138].
- Mudança de progresso (últimas menos primeiras sessões) na condição contexto+neural: −0,08257 [−0,15851; −0,00663]. O braço congelado ficou próximo de zero: −0,00051 [−0,01298; +0,01196].
- Diferença de probabilidade de RIGHT na sonda, contexto+neural menos contexto-only nas últimas sessões: −0,03401 [−0,06110; −0,00691].

Os intervalos indicam que, neste protocolo, a condição contexto+neural teve desempenho espacial inferior ao controle contexto-only e ao Actor congelado na janela tardia. Isso não prova que a atividade SNN seja intrinsecamente prejudicial: mostra que a representação neural fornecida, combinada com este Actor, Critic e sinal de atualização, não acrescentou informação útil e esteve associada a pior resultado. O braço contexto-only também não demonstrou aquisição robusta: seus contrastes de progresso tardio contra o Actor congelado incluem zero.

**Integridade e limites:** os pesos sinápticos da SNN foram verificados como invariantes ao fim de cada episódio; STDP, homeostase e modulação por recompensa estavam desativados. A rede SNN e o corpo são reinicializados a cada episódio, enquanto Actor e Critic persistem dentro de cada seed/condição. O Actor recebe diretamente features privilegiadas do estado do habitat (bearing, erro de alvo, distância e velocidade), portanto o braço contexto-only não representa aprendizagem a partir da SNN. A sonda de RIGHT é medida sobre a observação inicial de cada episódio, antes e depois das atualizações daquele episódio.

**Decisão:** experimento 2/5 concluído com resultado negativo para aquisição comportamental. Não há base para afirmar que o Actor aprendeu a aproximar-se da Beacon, nem que as features neurais melhoraram a política. O experimento de reversão originalmente planejado como 3/5 fica bloqueado por enquanto: sem aquisição de uma política basal útil, uma reversão não distinguiria adaptação de valência de mera instabilidade/deriva. O próximo passo deve ser uma auditoria focal do acoplamento Actor–Critic e da utilidade/informatividade das features, sem varredura de hiperparâmetros nem mudança no Runtime. Qualquer nova execução conta dentro do teto absoluto de cinco experimentos; a reatribuição do experimento 3/5 requer decisão explícita do mantenedor. Nenhuma integração Android é autorizada.


## Decisão estratégica atualizada — competência antes da preferência (2026-12-01)

Esta decisão do mantenedor substitui prioridades anteriores que pressupunham que a próxima etapa deveria continuar a aquisição do Actor-Critic atual.

A Sphere deverá chegar ao Runtime com competências gerais e básicas, mas sem preferências espaciais ou comportamentais pré-definidas. Deve saber locomover-se, explorar, mudar de direção e controlar a velocidade; não deve chegar preferindo uma região, posição ou trajetória específica. Valores, preferências e hábitos devem ser construídos na convivência com o usuário.

O exemplo de referência para o aprendizado individual é:
- Beacons positivas apresentadas repetidamente na região superior do habitat;
- Beacons negativas apresentadas na região inferior;
- aquisição de valor associado às regiões a partir das consequências;
- preferência pela região superior mesmo após a retirada das Beacons;
- possibilidade de rever essa preferência quando as contingências forem invertidas.

**Princípio orientador: a Sphere deve saber agir, mas não deve chegar sabendo o que desejar.**

Competência motora prévia não é considerada uma preferência aprendida nem uma substituição do aprendizado online. O sistema deverá distinguir o que foi disponibilizado como competência inicial do que o indivíduo adquiriu durante a convivência.

### Nova organização do teto experimental

Os experimentos 1/5 e 2/5 permanecem concluídos e imutáveis como registros históricos. A alocação anterior de reversão imediata foi substituída porque não há aquisição comportamental basal demonstrada pelo Actor-Critic atual.

- **Experimento 1/5 — concluído:** ablação associativa→motora seletiva sob Beacon natural. Demonstrou necessidade da projeção correspondente para spikes motores nas condições em que havia resposta.
- **Experimento 2/5 — concluído, resultado negativo:** aquisição da política Actor-Critic. Houve alteração de pesos sem aquisição de aproximação útil; contexto+neural teve desempenho tardio inferior aos controles.
- **Experimento 3/5 — em execução pelo mantenedor:** competência motora geral, sustentada e sem preferência espacial. O protocolo foi publicado em `GeneralMotorCompetenceExperimentTest`; a execução local ainda está pendente.
- **Experimento 4/5 — planejado:** aprendizagem de preferência espacial por reforço, usando uma base motora funcional. O alvo conceitual é aprender valor de regiões a partir de Beacons positivas/negativas e manter a preferência sem estímulos.
- **Experimento 5/5 — reservado:** reversão/adaptação e retenção/persistência entre sessões, conforme a suficiência das evidências anteriores.

O teto continua absoluto: não haverá experimento adicional fora desses cinco. O plano poderá ser encerrado antes se as evidências forem suficientes ou se um resultado negativo tornar a hipótese inviável.

### Protocolo do experimento 3/5 — competência motora geral

Publicado `core/neural/src/test/kotlin/dev/snnsphere/neural/GeneralMotorCompetenceExperimentTest.kt` e o protocolo `docs/experiments/2026-12-01-general-motor-competence-experiment.md`.

O harness avalia o `SphereMotor` com um controlador de baixo nível pré-configurado, de heading correlacionado e velocidade-alvo. O heading inicial é aleatório por seed e muda gradualmente; próximo às bordas, sua componente externa é refletida. Não há Beacon, recompensa, destino, mapa espacial, Actor, Critic ou entrada SNN. O ensaio usa oito seeds, 120 segundos simulados por seed e passo de 20 ms, com controle neutro e relatórios agregado/temporal.

Critérios pré-especificados: trajetória mínima de 15 unidades normalizadas; movimento ativo em pelo menos 95% dos passos; velocidade média entre 0,12 e 0,32; cobertura de pelo menos 12/16 células; tempo em zona de borda ≤45%; ocupação de cada quadrante entre 10% e 45%; e ocupação de cada setor direcional entre 4% e 28%. O controle neutro deve permanecer imóvel.

**Limite essencial:** resultado positivo validará a viabilidade de uma base motora geral pré-configurada no atuador atual. Não demonstrará que a SNN controla a locomoção, que a competência foi aprendida por plasticidade ou que houve aprendizagem de preferência. A implementação de produção e a integração Android continuam não autorizadas.

Comando de execução:
```bash
git pull --ff-only origin feat/neural-plasticity-learning

./gradlew :core:neural:test \
  --tests dev.snnsphere.neural.GeneralMotorCompetenceExperimentTest

cat core/neural/build/reports/experiments/general-motor-competence-summary.csv
```


## Resultado do experimento 3/5 — competência motora geral (2026-12-01)

O mantenedor executou `GeneralMotorCompetenceExperimentTest` e confirmou `BUILD SUCCESSFUL`. Todos os oito seeds passaram por todos os critérios: trajetória 20,0326–20,2618; velocidade média 0,16694–0,16885; movimento ativo 99,33%–99,87%; 16/16 células visitadas; tempo em zona de borda 2,77%–4,45%; quadrantes entre 18,18% e 30,22%; setores direcionais entre 7,04% e 20,21%. O controle neutro também foi executado pelo teste.

**Conclusão:** há evidência de viabilidade de locomoção sustentada e exploração ampla com o `SphereMotor`, sob controlador motor pré-configurado e sem alvo, Beacon, recompensa ou preferência espacial explícita. Isso atende ao objetivo limitado do experimento 3/5. Não demonstra controle motor pela SNN, aprendizagem por plasticidade ou competência neural adquirida. A ausência de viés é limitada às métricas e ao protocolo avaliados.

O resumo por seed foi compartilhado na conversa; os relatórios locais são `general-motor-competence-summary.csv` e `general-motor-competence-trajectory.csv`. A série temporal completa ainda não foi versionada nem analisada, devendo ser preservada se possível para rastreabilidade.

**Decisão de gate:** experimento 3/5 concluído positivamente. O experimento 4/5 fica autorizado como próxima etapa de pesquisa: aquisição de preferência espacial por reforço, partindo da competência motora geral estabelecida. O protocolo deverá separar resposta imediata à Beacon de valor espacial aprendido, testar retirada completa das Beacons e evitar atribuir aprendizagem a simples permanência ou deriva do controlador. O experimento 5/5 permanece reservado para reversão/adaptação e retenção entre sessões. O teto absoluto de cinco experimentos continua vigente.

Nenhuma alteração de produção ou integração Android foi autorizada.


## Experimento 4/5 — aquisição de preferência espacial por reforço (protocolo publicado, 2026-12-01)

Após o resultado positivo do experimento 3/5, foi publicado `SpatialRewardPreferenceAcquisitionExperimentTest` e o protocolo `2026-12-01-spatial-reward-preference-acquisition.md`.

Pergunta: experiências positivas na região superior e negativas na inferior podem criar um mapa de valor espacial que continue orientando o movimento quando as Beacons forem removidas?

O harness reutiliza o `SphereMotor` e o controlador exploratório sem alvo do experimento 3/5. Durante 120 s simulados, uma Beacon positiva está na região superior (0,50; 0,30) e uma negativa na inferior (0,50; 0,70); eventos de interação entregam +1/-1. Um mapa tabular 6×6, inicialmente neutro, aprende valores por TD(0). O teste compara três condições pareadas por seed: mapa treinável, mapa congelado e sham com recompensa zero. Em seguida, todas as Beacons/recompensas são removidas e o teste observa 40 s de comportamento. Quando existe valor aprendido, o controlador permanece locomovendo-se em torno da célula de maior valor; controles sem valor continuam explorando sem alvo.

Critérios por seed na condição treinável: pelo menos 20 eventos de cada valência; valor médio superior maior que o inferior por ≥0,03; célula máxima na metade superior e valor máximo >0,05; ocupação superior ≥70% e diferença superior-inferior >40 p.p. durante a prova sem Beacon; Y médio <0,42; movimento ativo ≥50%. Controles congelado/sham devem manter mapa zero e ocupação superior <70%.

**Limite científico explícito:** este é um benchmark externo de aprendizagem por reforço e memória espacial, não prova de que a SNN adquiriu o mapa ou controla o atuador. O objetivo é validar a tarefa comportamental e estabelecer uma referência funcional independente da arquitetura neural. O Actor-Critic atual não é pressuposto nem reutilizado. O resultado negativo do experimento 2/5 permanece válido.

Relatórios:
- `spatial-reward-preference-summary.csv`
- `spatial-reward-preference-value-maps.csv`
- `spatial-reward-preference-trajectory.csv`

Comando:
```bash
git pull --ff-only origin feat/neural-plasticity-learning

./gradlew :core:neural:test \
  --tests dev.snnsphere.neural.SpatialRewardPreferenceAcquisitionExperimentTest

cat core/neural/build/reports/experiments/spatial-reward-preference-summary.csv
```

**Resultado do experimento 4/5 — aquisição de preferência espacial (2026-12-01):** o mantenedor executou o teste focal e confirmou BUILD SUCCESSFUL. Os oito seeds (98501–98508) passaram individualmente por todos os critérios. Foram observadas 1.198–1.455 interações positivas e 1.118–1.562 negativas por seed. O valor médio da metade superior ficou entre 0,5677 e 0,6310; na metade inferior, entre −0,6814 e −0,5789. A célula de valor máximo ficou na metade superior em todos os seeds. Na prova sem Beacons, a ocupação superior foi 100% em todos os oito seeds, com movimento ativo de 99,95%. Os controles frozen/sham mantiveram mapas zerados e ocupação superior entre 40,5% e 61,95%, abaixo do limiar de 70%.\n\n**Conclusão delimitada:** o benchmark externo demonstrou aquisição de valor espacial por TD(0) e expressão comportamental da preferência durante 40 s sem Beacons. O controlador externo orbitou a célula de maior valor; portanto, o resultado não demonstra descoberta autônoma da rota nem aprendizagem pela SNN. Não houve teste de persistência em disco nesta etapa. Os três relatórios foram preservados pelo mantenedor no repositório.\n\n**Experimento 5/5 publicado:** `SpatialRewardPreferenceReversalPersistenceExperimentTest` e `2026-12-01-spatial-reward-preference-reversal-persistence.md`. O protocolo executa aquisição superior-positiva/inferior-negativa, gravação/restauração de snapshot em arquivo em instâncias novas, prova sem Beacon, reversão das contingências e nova gravação/restauração seguida de outra prova sem Beacon. O controle `FROZEN_DURING_REVERSAL` recebe a mesma exposição invertida, mas não atualiza o mapa. A execução local está pendente. Este é o último experimento do teto; não haverá sexto experimento. Nenhuma alteração de produção ou Runtime Android foi autorizada.


## Encerramento da rodada experimental — cinco de cinco (2026-12-01)

O mantenedor executou `SpatialRewardPreferenceReversalPersistenceExperimentTest` e confirmou `BUILD SUCCESSFUL`. O experimento 5/5 passou em todos os oito seeds, nas duas condições.

- **Retenção inicial entre sessões:** 16/16 restaurações iniciais exatas; preferência superior preservada após restauração; ocupação superior de 100% na prova sem Beacons.
- **Reversão:** 8/8 mapas treináveis inverteram a ordenação de valores e moveram a célula máxima para a metade inferior. Após gravação/restauração, a prova sem Beacons apresentou 100% de ocupação inferior.
- **Controle congelado:** 8/8 mapas permaneceram inalterados apesar da exposição às contingências invertidas; preferência superior mantida com 100% de ocupação.
- **Retenção final:** 16/16 restaurações finais exatas (32/32 restaurações exatas somando as duas fronteiras de sessão). Movimento ativo foi 99,95% nas provas reportadas.

**Síntese da rodada:** há evidência experimental de (a) competência locomotora geral com controlador motor pré-configurado; (b) aquisição de valor espacial por reforço tabular externo; (c) expressão da preferência sem Beacons durante as provas; (d) serialização/restauração exata do mapa experimental; e (e) reversão da preferência dependente de atualização, com retenção após nova restauração. O controle congelado fortalece a atribuição da reversão à atualização do mapa.

**Limite transversal:** os experimentos positivos de preferência (4/5 e 5/5) utilizam mapa tabular TD(0) externo e controlador externo que recebe a célula de maior valor para orientar a órbita. Não demonstram aprendizagem de valor pela SNN, readout neural autônomo, controle neural da locomoção, plasticidade sináptica funcional para a tarefa, nem integração/persistência no Android Runtime. O experimento 2/5 continua sendo resultado negativo para aquisição útil pelo Actor-Critic testado; não deve ser apagado ou reinterpretado como positivo.

### Decisão após o teto experimental

A rodada de cinco experimentos está encerrada. Não será criado um sexto experimento nesta trilha. Os resultados justificam formular hipóteses para uma futura etapa de validação do Runtime, mas **não autorizam implementação ou integração automática**.

Hipóteses candidatas para discussão, não decisões de arquitetura:

1. **Separar competência motora basal de preferência aprendida:** preservar uma política motora geral capaz de explorar e locomover-se, enquanto um estado de valor espacial adquirido online modula a seleção de regiões/ações. A competência basal não deve codificar preferência espacial.
2. **Persistir estado consolidado de aprendizagem e testar sua influência causal no comportamento:** avaliar se valores/associações aprendidos podem ser representados em estado neural ou memória consolidada, restaurados no ciclo real do Runtime e usados pelo mecanismo de decisão sem um controlador externo que receba diretamente a célula ótima.

A primeira hipótese é sustentada pela viabilidade motora e pelo benchmark externo, mas ainda precisa de integração causal. A segunda é uma lacuna central: os experimentos desta rodada não demonstraram que a SNN ou o Actor atual aprendam e expressem essas preferências. Qualquer proposta futura deve começar por uma auditoria focada do caminho entre sinais Beacon, valor aprendido, seleção de ação e atuador, além de um contrato de persistência no Runtime. A escolha entre SNN, política auxiliar ou outra abordagem permanece aberta; o objetivo comportamental tem prioridade sobre a arquitetura.

**Gate:** antes de qualquer alteração de produção, apresentar ao mantenedor um plano de validação no Runtime com hipóteses explícitas, critérios de sucesso/falha e estratégia de rollback, e obter autorização explícita. Nenhuma alteração de produção, checkpoint Android ou integração Runtime foi realizada nesta rodada.


## Plano de validação do aprendizado no Runtime — proposta (2026-12-01)

Foi concluída uma auditoria focal do caminho atual no `NeuralSimulationService`, `CompetitiveMotorDecoder`, `SensorimotorTdCritic`, `BeaconInteractionTask` e stores de estado.

**Lacuna de representação:** em modo Beacon, `criticTarget` é definido como a posição atual para suprimir o alvo automático. As features do Critic incluem erro relativo ao alvo, velocidade, alinhamento, bearing, distância e valência, mas não coordenadas absolutas nem uma representação persistente explícita da região do habitat. Portanto, a função de valor atual não distingue explicitamente regiões superior/inferior quando as outras features são iguais e a Beacon está ausente.

**Lacuna de ação:** o `CompetitiveMotorDecoder` transforma atividade das populações motoras diretamente em comandos. O Critic atualiza valores e seu TD error pode modular plasticidade sináptica, mas a estimativa de valor do Critic não participa diretamente da seleção motora. Não há evidência de laço fechado causal entre valor espacial aprendido e ação escolhida no Runtime.

**Persistência parcial existente:** pesos sinápticos consolidados e pesos do Critic são gravados/restaurados por stores Android atômicos. Isso não demonstra persistência de uma preferência espacial funcional: o estado do Critic não representa explicitamente regiões e sua saída não influencia diretamente o decoder motor. Estado neural/transitório não é checkpoint consolidado.

Foi publicado `docs/experiments/2026-12-01-runtime-learning-validation-plan.md`, com duas hipóteses candidatas:
1. H1 — experiência espacial altera causalmente a seleção de ações, persistindo sem Beacons e sendo reversível; a ablação do caminho aprendido deve eliminar a preferência sem eliminar a locomoção basal.
2. H2 — o estado responsável pela preferência é consolidado/restaurado pelo ciclo real do Runtime, recuperando também o comportamento e permitindo atualização posterior.

O plano define gates de aprovação, observabilidade, validação causal, persistência, dispositivo e rollback. **É uma proposta para decisão do mantenedor, não autorização de implementação.** Não haverá sexto experimento de bancada nesta trilha. Nenhuma alteração de produção ou Runtime foi feita.
