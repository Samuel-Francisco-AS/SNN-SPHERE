# Intervenção experimental — Actor–Critic com política treinável por erro TD

- Data: 2026-12-01
- Estado: Actor contextual sintético validado localmente; próximo experimento fechado em especificação
- Runtime Android: **inalterado**

## Motivação

O runtime já possui um decoder competitivo (Actor/readout), um Critic TD(0) e encaminha o erro TD para modulação de elegibilidade/STDP. Porém, essa ligação não significa que o Critic altere diretamente a distribuição de ações: o decoder continua escolhendo com base nas taxas motoras, e os pesos do Critic não entram na seleção. O ensaio anterior demonstrou valor, não política.

## Decisão desta fatia

Adicionar `TdActorPolicy` em `:core:domain` como mecanismo experimental separado. Ele mantém preferências lineares por ação cardinal sobre as 13 features do estado do Critic e seleciona ações por uma distribuição softmax amostrada. Após a consequência ambiental, recebe o erro TD escalar e atualiza os parâmetros por gradiente de log-política com traços de elegibilidade:

`e_t = gamma * lambda * e_(t-1) + grad log pi(a_t|s_t)`

`theta <- clamp(theta + alpha * delta_t * e_t)`

O sinal TD positivo reforça a ação selecionada relativamente às alternativas; sinal negativo a enfraquece. A valência só aparece como uma feature contextual. Não existe regra codificada valência→ação, nem preferência motora inicial: a política começa uniforme.

O Actor possui snapshot/restauração em memória e limpa os traços transitórios ao restaurar. Isso não é ainda persistência em disco.

## Teste focal

`TdActorPolicyTest` usa um contextual bandit sintético determinístico (seed fixa). O ambiente fornece consequências distintas por contexto/ação; a política não conhece essa tabela. O ensaio verifica:
- distribuição inicial uniforme;
- aquisição de preferências por ação em dois contextos;
- redução de probabilidade após TD negativo;
- restauração exata do snapshot em memória;
- reversão das preferências após inversão da contingência.

O ambiente sintético não é a SNN nem o habitat físico. Um resultado positivo validará a regra de atualização e a capacidade de aprender uma política contextual neste harness, não a integração com o decoder spiking, a trajetória da Sphere ou a retenção entre reinicializações.

## Próxima integração, condicionada aos resultados

Após o teste focal passar, o passo seguinte é um harness fechado com Sphere-500 V3, Actor spiking, Critic TD e ambiente Beacon. A saída neural deve continuar sendo evidência observada; o Actor aprendido deve modular a escolha, sem substituir o sinal sensorial nem injetar comandos direcionais. Comparar Actor congelado versus treinável, múltiplas seeds, aquisição e reversão, e registrar probabilidades, ações, TD error, distância, recompensa e alterações de pesos.

A integração Android permanece bloqueada até evidência de ganho comportamental pareado e estabilidade. A persistência do Actor só deve ser conectada depois de sua política ser demonstrada no harness fechado.


## Correção de compilação (2026-12-01)

A primeira execução local reportou que o tamanho do snapshot estava declarado como constante usando `MotorAction.entries.size`, que não é uma expressão constante Kotlin. Corrigido para calcular `weightCount` a partir da quantidade de ações da instância. Nenhuma regra de aprendizagem foi alterada. A validação local deve ser repetida após atualizar a branch; ainda não há resultado de teste aprovado para esta intervenção.


## Correção do teste focal (2026-12-01)

A compilação seguinte identificou uma segunda falha introduzida no teste: a sequência literal `\\n` ficou dentro do comentário da chamada `resetEligibility()`, comentando inadvertidamente o bloco de reversão e provocando erros sintáticos em cascata. Corrigido o separador para uma quebra de linha real. Trata-se de defeito no código de teste, sem alteração na implementação do Actor. A execução do teste focal e da suíte do domínio continua pendente de confirmação local.


## Ajuste da validação de snapshot (2026-12-01)

A execução do teste focal passou pelas duas verificações de aquisição e falhou na comparação de probabilidades após snapshot/restauração. A causa foi um teste inconsistente: a instância restaurada usava temperatura softmax 0,25, enquanto a instância original usava 2,0. O snapshot contém os pesos aprendidos, não hiperparâmetros; temperaturas diferentes produzem probabilidades diferentes mesmo com pesos idênticos. A instância restaurada agora usa a mesma configuração da original. A falha não indicou defeito na aquisição nem corrupção do snapshot. A reversão ainda precisa ser validada após esta correção.


## Resultado da validação local (2026-12-01)

O mantenedor confirmou execução bem-sucedida dos dois comandos:

- `./gradlew :core:domain:test --tests dev.snnsphere.domain.TdActorPolicyTest` — `BUILD SUCCESSFUL`.
- `./gradlew :core:domain:test` — `BUILD SUCCESSFUL`, 57 testes concluídos.

Com isso, o teste focal validou a política uniforme inicial, aquisição de preferências nos dois contextos, redução da preferência após TD negativo, igualdade de probabilidades após restauração dos pesos com hiperparâmetros idênticos e reversão das contingências. O teste de TD negativo também passou.

**Conclusão limitada:** a atualização Actor por gradiente de log-política ponderado por erro TD funciona no contextual bandit sintético determinístico. Ainda não há evidência de que o Actor use atividade da SNN, altere a trajetória da Sphere, aprenda a política Beacon em malha fechada ou retenha parâmetros após reinicialização/disco.

## Especificação do próximo experimento fechado

A inspeção da arquitetura identificou um requisito para evitar um falso positivo: o Actor não pode selecionar ações somente a partir do estado direto do habitat/Critic, ignorando a atividade neural. O V3 já fornece quatro populações motoras e o BeaconSensorEncoder usa os neurônios sensoriais 64–95, com bearing separado de valência contextual.

A próxima extensão experimental do Actor deve receber, além das 13 features do estado do Critic, evidência observada das quatro populações motoras da SNN (taxas LEFT/RIGHT/UP/DOWN normalizadas). Assim, a distribuição de ações será condicionada tanto pelo contexto corporal/Beacon quanto pela atividade motora efetivamente produzida pela rede. O erro TD será aplicado somente depois da transição ambiental. O Actor escolherá a ação; a direção selecionada será aprendida a partir de evidência sensorial/neural e consequência, sem regra valência→direção.

Protocolo proposto:
1. Sphere-500 V3, COMBINED_DAMPING, Beacons com posição fixa durante cada episódio e encoder Beacon sensorial real.
2. Duas condições pareadas por seed: Actor congelado (mesmos pesos iniciais, sem updates) e Actor treinável (updates por TD). O Critic aprende nas duas condições; apenas o Actor difere.
3. Fases de aquisição com valências positivas/negativas e reversão das contingências mantendo posições e identidade das Beacons constantes.
4. Recompensa ambiental experimental baseada em potencial de proximidade com sinal da valência, F(s,s') = gamma * Phi(s') - Phi(s), mais evento de contato separado. O shaping será somente do harness, nunca ativado no runtime.
5. CSV por passo: seed, condição, fase, posição, distância por Beacon, bearing/valência, spikes e taxas sensoriais/associativas/motoras, probabilidades do Actor, ação selecionada, velocidade, recompensa, valor do Critic, TD error, distância percorrida e sucesso de contato.
6. CSV por episódio: aquisição/reversão, aproximações/afastamentos, tempo até contato, recompensa acumulada, neutralidade, atividade/saturação e mudança dos pesos do Actor/Critic.
7. Seeds pareadas, intervalos de confiança e controles de integridade: sem Beacon, Actor congelado, sem update do Actor, valência permutada e verificação de que a saída motora neural precede a ação.

Critério de avanço: o Actor treinável deve apresentar melhoria comportamental replicável em relação ao controle congelado, discriminar contingências e inverter a preferência após reversão, sem saturação ou movimento espúrio. Caso contrário, o resultado negativo será mantido e o mecanismo não será integrado ao runtime.

**Nota de arquitetura:** o Actor foi estendido experimentalmente para receber taxas motoras observadas da SNN além do estado contextual do Critic. Isso torna a atividade motora neural parte explícita da observação usada na política, mas ainda não prova que a SNN participa causalmente da escolha em um circuito fechado.


## Extensão para observação neural — implementação publicada, execução pendente

Foi adicionada a estrutura SensorimotorActorObservation, composta pelo estado de 13 features do Critic e por quatro taxas motoras medidas (LEFT/RIGHT/UP/DOWN). As taxas são normalizadas por 500 Hz e anexadas ao vetor do Actor, agora com 17 features. As APIs anteriores que recebem apenas SensorimotorCriticState continuam disponíveis e preenchem as quatro features neurais com zero, preservando os testes/contextos existentes.

O teste focal ganhou neuralMotorEvidenceCanConditionLearnedActionPreferences(): mantém o estado do Critic idêntico e altera somente a evidência de disparos motores, verificando aquisição de preferências distintas a partir dessa diferença. Isso é ainda um teste sintético da interface neural-contextual, não uma simulação da SNN. O próximo harness precisa alimentar essas quatro taxas a partir dos spikes reais de Sphere-500 V3 e verificar ablação/controle para confirmar contribuição causal.

Commits publicados:
- Extensão Actor: 1f2210f9299c3866b0cd06a9cd8623f28fe83148
- Observação neural: ec3fe549044587a0d6651875574e4019cf143e55
- Teste de condicionamento neural: 1c763c7e9507abbec359c3bcc3017ddfefc05ffd

Nenhum teste desta nova extensão foi executado localmente ainda; aguarda validação do mantenedor. O runtime Android continua inalterado.


### Revisão final da extensão de observação neural

Na revisão do código antes de solicitar execução, foi corrigida uma referência residual ao estado antigo na atualização do Actor, para que o cálculo das probabilidades use a observação completa (estado do Critic + evidência motora neural). O teste sintético de condicionamento neural usa temperatura 0,25 para que as features motoras normalizadas possam produzir uma separação mensurável dentro dos limites de peso definidos. Correções publicadas nos commits 3b9899131ad5ca4ff61fce317a33c7aaaf89273a e 9812cc74f037ad462ebf9dd91ac48cb5cf4c9894. Ainda não há execução local dessa extensão.


### Resultado da primeira execução do teste de evidência motora (2026-12-01)

O mantenedor executou a versão inicial da extensão. Os dois testes anteriores passaram, mas neuralMotorEvidenceCanConditionLearnedActionPreferences falhou (3 testes focais; 58 testes na suíte de domínio, com apenas essa falha). A falha ocorreu na asserção da preferência RIGHT após treino com evidência motora, portanto não há validação da extensão ainda.

A inspeção do harness mostrou que cada amostra contextual é uma experiência independente de um passo (bandit), mas os rastros de elegibilidade eram carregados para a amostra seguinte. Isso permitia que a atualização associada a uma evidência contaminasse a atualização da evidência oposta. O teste foi corrigido para limpar apenas a elegibilidade entre esses episódios terminais independentes, preservando os pesos aprendidos. Nenhum limiar de sucesso foi reduzido e nenhuma alteração foi feita no runtime. A nova execução local é necessária para confirmar se a correção resolve a falha.


## Validação local da observação neural e implementação do harness fechado (2026-12-01)

O mantenedor confirmou `BUILD SUCCESSFUL` para `TdActorPolicyTest` e para a suíte completa `:core:domain:test` (58 testes). A correção foi limpar a elegibilidade entre ensaios contextual-bandit independentes, sem apagar os pesos nem reduzir os limiares. Os três testes focais passaram, incluindo a separação de preferências quando somente as quatro taxas motoras fornecidas à observação são alteradas.

Foi implementado `SensorimotorBeaconActorCriticClosedLoopExperimentTest` em `:core:neural`. O harness usa Sphere-500 V3 real, `COMBINED_DAMPING`, `BeaconSensorEncoder` aplicado aos neurônios sensoriais 64–95, e mede as taxas das quatro populações motoras após cada passo da SNN. O Actor recebe as 13 features do Critic e as quatro taxas motoras observadas, seleciona uma ação cardinal e a executa via `SphereMotor`. Depois da transição, o ambiente calcula shaping potencial `F(s,s') = 0.95 * Phi(s') - Phi(s)` com `Phi` agregando proximidade assinada das duas Beacons; contato positivo/negativo e timeout têm eventos terminais separados. O Critic calcula TD(0) e seu erro atualiza o Actor apenas nas condições treináveis.

Quatro condições pareadas são executadas com os mesmos seeds, topologia e sequências de seeds de rede:
- `TRAINABLE_NEURAL`: Actor aprende com evidência motora real da SNN.
- `FROZEN_NEURAL`: Actor inicial congelado; Critic continua aprendendo.
- `TRAINABLE_WITHOUT_MOTOR_EVIDENCE`: Actor aprende, mas as quatro features de taxa motora são zeradas (ablação de evidência motora no Actor).
- `TRAINABLE_WITHOUT_SNN_BEACON_INPUT`: Actor mantém o estado contextual e a recompensa ambiental Beacon, mas a codificação sensorial Beacon é omitida da SNN. Esse controle isola a contribuição causal da entrada Beacon para a atividade neural observada, sem remover do Actor o estado do ambiente.

Cada seed executa quatro episódios de aquisição e quatro de reversão. As Beacons permanecem nas mesmas posições; suas valências trocam entre as fases. A coleta inclui CSV por passo (atividade sensorial, taxas associativas/motoras, probabilidades, ação, recompensa, valor e erro TD, posição/distância) e CSV por episódio (contatos, recompensa, trajetória, atividade, saturação e deltas L1 dos pesos Actor/Critic), além de contrastes pareados por seed com IC 95%.

**Limite científico explícito:** a topologia SNN é Sphere-500 V3, mas STDP, homeostase e reward-modulated STDP estão desativados neste primeiro circuito fechado. O que aprende é o Actor externo condicionado pela atividade motora real da SNN; o experimento não demonstra ainda alteração de sinapses da SNN, persistência em disco nem integração Android. A ablação testa se as taxas motoras acrescentam informação à política em relação ao Actor que recebe somente o estado contextual.

O teste também verifica que os pesos sinápticos da SNN permanecem idênticos ao fim de cada episódio. Nenhuma alegação de melhoria comportamental é feita antes de o mantenedor executar o ensaio e compartilhar os CSVs.

Implementação publicada no commit `21b8e3426775b70f3a7c74fea482e2b22ee1d642`; correção de encerramento do episódio no commit `d65ba60ed2eaf2c1806a0112a39e647d5f1da85a`. A execução local do novo harness está pendente.



### Refinamento do controle de ablação sensorial

O controle anteriormente descrito como ausência de Beacon foi refinado antes da execução. A versão final `TRAINABLE_WITHOUT_SNN_BEACON_INPUT` mantém as mesmas Beacons no ambiente, no estado contextual do Critic/Actor e na função de recompensa, mas suprime apenas o estímulo sensorial Beacon enviado aos neurônios 64–95 da SNN. Assim, a diferença para `TRAINABLE_NEURAL` isola se a entrada sensorial Beacon altera a evidência motora neural que chega ao Actor, sem confundir a comparação com a remoção do estado/recompensa ambiental. O controle independente `TRAINABLE_WITHOUT_MOTOR_EVIDENCE` continua zerando apenas as quatro taxas motoras na observação do Actor. Commit: `eac75635e21af331035d13ea46482e90d40534e6`.


## Resultado do primeiro ensaio fechado Sphere-500 V3 — análise dos CSVs (2026-12-01)

O mantenedor executou `SensorimotorBeaconActorCriticClosedLoopExperimentTest` com sucesso e forneceu os três CSVs. Foram coletados 256 episódios (8 seeds × 4 condições × 2 fases × 4 episódios) e 256.000 passos (1.000 por episódio). Todos os 256 episódios terminaram em `TIMEOUT`; não houve contato positivo nem negativo.

### Evidência sensorial e neural

Médias agregadas por condição:

| Condição | Spikes sensoriais/passo | Associativa L/R (Hz) | Associativa U/D (Hz) | Motora L/R (Hz) | Motora U/D (Hz) |
|---|---:|---:|---:|---:|---:|
| TRAINABLE_NEURAL | 3,5115 | 37,90 / 41,06 | 8,08 / 8,74 | 3,408 / 3,688 | 0,987 / 1,438 |
| FROZEN_NEURAL | 3,5026 | 37,90 / 41,07 | 7,71 / 8,87 | 3,399 / 3,682 | 0,988 / 1,430 |
| TRAINABLE_WITHOUT_MOTOR_EVIDENCE | 3,5115 | 37,90 / 41,06 | 8,08 / 8,74 | 3,408 / 3,688 | 0,987 / 1,438 |
| TRAINABLE_WITHOUT_SNN_BEACON_INPUT | 0,0643 | 1,76 / 1,79 | 1,76 / 1,72 | 1,304 / 1,348 | 1,370 / 1,470 |

A ablação sensorial reduziu fortemente os spikes Beacon e a atividade associativa, além de alterar as taxas motoras. Portanto, o encoder e a transmissão sensorial/associativa estão funcionalmente ativos no harness. A entrada Beacon da SNN não é ignorada pela rede.

### Falha de acoplamento à política

Apesar da alteração clara na atividade da SNN, as probabilidades médias do Actor permaneceram praticamente uniformes em todas as condições: aproximadamente 0,25 por ação. Na condição treinável, as médias foram LEFT 0,248701; RIGHT 0,250366; UP 0,248616; DOWN 0,252317. As probabilidades das condições sem evidência motora e sem entrada Beacon na SNN coincidiram com essas médias até diferenças na ordem de 10⁻⁷. As sequências de ações agregadas também foram quase uniformes (cerca de 16 mil seleções por direção em 64 mil passos).

A comparação `TRAINABLE_NEURAL_MINUS_TRAINABLE_WITHOUT_MOTOR_EVIDENCE` produziu diferenças exatamente zero para recompensa, contato e trajetória. A comparação com ablação da entrada Beacon na SNN também produziu diferenças exatamente zero nessas métricas, embora a atividade neural medida tenha mudado substancialmente. Isso indica que a atividade alterada não está produzindo uma diferença funcional detectável na política ou na trajetória nesta configuração.

O Actor treinável alterou seus pesos (delta L1 médio 0,06890); o Critic também (0,02323). Entretanto, alteração de parâmetros não se converteu em política diferenciada. A condição congelada teve delta L1 do Actor igual a zero, como esperado. As diferenças de recompensa entre Actor treinável e congelado foram pequenas e inconclusivas: aquisição +0,01979 (IC95% −0,01833 a +0,05791); reversão +0,04095 (IC95% −0,11544 a +0,19733). Não houve contato em nenhuma condição.

### Deslocamento e duração

O comprimento médio de trajetória foi 0,02097 na condição treinável e 0,01828 na congelada, em episódios de apenas 1 segundo simulado. Todas as condições tiveram deslocamento muito pequeno (média global próxima de 0,02 unidade) e terminaram por timeout. A taxa motora média ficou aproximadamente entre 1,37 e 2,38 Hz por episódio, sem saturação registrada. Portanto, o ensaio não demonstrou navegação, aproximação, contato, discriminação comportamental ou reversão motora.

### Hipótese técnica e decisão

A inspeção do código confirma que as quatro taxas motoras são divididas por 500 Hz antes de entrar no vetor de 17 features. As taxas medidas neste ensaio (em geral cerca de 1–4 Hz) viram features de magnitude aproximada 0,002–0,008. Essa escala pode tornar a contribuição neural muito pequena em relação às features contextuais do Critic. É uma hipótese plausível para a quase invariância da política, mas ainda não é causa demonstrada: a distribuição quase uniforme também pode decorrer da escala/normalização geral das features, da magnitude dos pesos/logits, da temperatura softmax ou do pequeno sinal TD por passo.

Há uma limitação adicional do desenho: o Actor recebe diretamente bearing, erro de alvo, distância e valência do estado do Critic. Assim, o harness não isola a aprendizagem a partir da SNN; o Actor pode, em princípio, aprender a partir do estado ambiental direto. O braço sem entrada Beacon na SNN mantém deliberadamente esse contexto direto, e por isso a igualdade comportamental observada revela que a contribuição neural não está sendo aproveitada pela política atual.

**Decisão:** não ajustar arbitrariamente o divisor 500, não aumentar a taxa de aprendizagem para forçar sucesso e não integrar o Actor ao runtime. A próxima intervenção será uma calibração controlada da representação/escala das features e da sensibilidade do softmax, com telemetria explícita de logits, norma das features, norma dos pesos por grupo e contribuição de cada grupo às preferências. O ensaio deve variar somente o ganho/normalização das quatro features motoras em braços pareados, mantendo seeds, ambiente, Critic, recompensas e demais parâmetros constantes. Deve também incluir um controle contextual-only e uma avaliação em que o caminho de informação relevante para a política seja explicitamente distinguível, sem codificar valência diretamente como direção motora.

O horizonte de 1.000 passos (1 segundo) será reavaliado depois da calibração da política: prolongar o episódio antes de demonstrar que as escolhas deixam de ser quase uniformes apenas multiplicaria dados de uma política sem efeito. A SNN e seu encoder permanecem validados como transmissores sensoriais/associativos neste harness; o Actor fechado permanece **não validado comportamentalmente**. Pesos sinápticos SNN continuaram congelados por desenho; não há evidência de plasticidade SNN, retenção em disco ou integração Android.


## Segunda intervenção: calibração da escala e decomposição do Actor (2026-12-01)

A partir da telemetria do primeiro ensaio, foi implementada uma calibração controlada. A normalização fixa por 500 Hz foi substituída por uma referência explícita `referenceRateHz` em `MotorPopulationEvidence`. O valor padrão continua sendo 500 Hz, portanto os chamadores existentes mantêm exatamente a escala anterior. A normalização agora é taxa/referência, sem clipping silencioso em 1,0: a escala experimental fica explícita e taxas acima da referência continuam observáveis, em vez de saturarem a feature.

O ensaio Sphere-500 V3 agora compara, com as mesmas oito seeds, condições, topologia, Critic, recompensa e duração:
- referência 500 Hz (baseline anterior);
- referência 50 Hz;
- referência 10 Hz;
- referência 2,5 Hz;
- controle contextual-only (evidência motora zerada);
- Actor congelado;
- ablação da entrada Beacon na SNN.

Os três novos braços alteram somente a escala das quatro features motoras observadas. O controle contextual-only é a comparação direta para estimar se a atividade motora acrescenta algo à política. O braço de ablação Beacon continua verificando se a estimulação sensorial altera a atividade neural, sem retirar o contexto ambiental direto.

Foi adicionada instrumentação não-mutável `TdActorPolicy.policyDiagnostics()`, que separa por ação:
- logits antes do softmax;
- contribuição linear das 13 features contextuais;
- contribuição linear das quatro features motoras;
- norma L2 de cada grupo de features;
- probabilidades resultantes.

O CSV por passo foi ampliado com essas colunas, permitindo verificar se a evidência motora ganha escala, se os pesos aprendidos passam a utilizá-la e se isso realmente desloca a distribuição de ações. O teste de domínio verifica que a referência de 10 Hz aumenta a norma das features motoras em 50 vezes em relação a 500 Hz, sem alterar a norma contextual, e que a decomposição de logits é consistente.

Com sete condições, o harness coleta 448 episódios (8 seeds × 7 condições × 2 fases × 4 episódios) e até 448.000 passos. As comparações pareadas incluem cada referência alternativa contra o baseline de 500 Hz. O horizonte continua em 1.000 passos; não foi aumentado para não confundir sensibilidade da política com duração de exploração.

**Cuidados de interpretação:** a grade 500/50/10/2,5 Hz é uma análise de sensibilidade, não uma escolha antecipada do melhor parâmetro. A ausência de clipping permite identificar saturação do softmax/logits, mas valores normalizados acima de 1 também podem amplificar ruído. Um ganho que produza logits extremos, probabilidades quase determinísticas ou pesos saturados não será automaticamente considerado melhor. O critério é contribuição mensurável, estável e replicável da evidência neural, acompanhada de mudança comportamental e comparada ao controle contextual-only. Nenhuma direção é associada diretamente à valência.

Arquivos de saída mantêm os nomes existentes:
- `sensorimotor-beacon-actor-critic-closed-loop-steps.csv` (agora com logits, decomposição contextual/neural e normas L2);
- `sensorimotor-beacon-actor-critic-closed-loop-episodes.csv`;
- `sensorimotor-beacon-actor-critic-closed-loop-contrasts.csv`.

Validação local pendente. Executar após atualizar a branch:
```bash
./gradlew :core:domain:test --tests dev.snnsphere.domain.TdActorPolicyTest
./gradlew :core:domain:test
./gradlew :core:neural:test --tests dev.snnsphere.neural.SensorimotorBeaconActorCriticClosedLoopExperimentTest
```


## Resultado da calibração de escala e diagnóstico da política (2026-12-01)

O mantenedor confirmou execução local bem-sucedida de:
- `./gradlew :core:domain:test --tests dev.snnsphere.domain.TdActorPolicyTest`;
- `./gradlew :core:domain:test`;
- `./gradlew :core:neural:test --tests dev.snnsphere.neural.SensorimotorBeaconActorCriticClosedLoopExperimentTest`.

Os três comandos reportaram `BUILD SUCCESSFUL`. O harness atualizado gerou 448 episódios e 448.000 passos possíveis (8 seeds × 7 condições × 2 fases × 4 episódios; o CSV fornecido contém 64.000 passos por condição).

### Resultado comportamental

Nenhuma condição registrou contato positivo ou negativo. As diferenças entre o baseline de 500 Hz e os braços 50/10 Hz foram pequenas e inconclusivas para recompensa e trajetória. A condição 2,5 Hz alterou mais a distribuição de ações e a trajetória, mas não demonstrou melhor comportamento: na reversão, `TRAINABLE_NEURAL_MINUS_TRAINABLE_NEURAL_REFERENCE_2_5HZ` para comprimento de trajetória foi −0,02867 (IC95% −0,04174 a −0,01561), isto é, o braço 2,5 Hz percorreu mais distância; isso não prova aproximação nem sucesso. A diferença de recompensa em aquisição foi +0,06231 para baseline menos 2,5 Hz, com IC95% [−0,04510; +0,16973], portanto inconclusiva. Na reversão, a diferença de recompensa também foi inconclusiva e muito variável.

Os contrastes de recompensa, contato e trajetória entre baseline, contexto-only e ablação da entrada Beacon na SNN permaneceram exatamente zero. Não houve evidência de aquisição comportamental, discriminação de valência, reversão motora ou contato.

### Diagnóstico dos logits

Médias agregadas fornecidas pelo mantenedor:

| Condição | Norma L2 contexto | Norma L2 motora | Maior magnitude aproximada de contribuição motora |
|---|---:|---:|---:|
| 500 Hz | 1,8449 | 0,0122 | 0,0000003 |
| 50 Hz | 1,8449 | 0,1219 | 0,000027 |
| 10 Hz | 1,8447 | 0,6098 | 0,00058 |
| 2,5 Hz | 1,8438 | 2,4444 | 0,0181 |

Em 500/50/10 Hz, a contribuição motora aprendida aos logits permanece muito pequena. Em 2,5 Hz, ela deixa de ser desprezível e, para algumas ações, supera a contribuição contextual. Portanto, a hipótese inicial de que a escala de entrada era insuficiente explica parte do efeito no baseline, mas não explica sozinha a ausência de comportamento útil: amplificar a evidência muda logits/probabilidades sem produzir contato ou benefício comportamental replicável.

A condição sem entrada Beacon na SNN reduz a norma motora de forma mensurável (0,0060 contra 0,0122 no baseline), mas mantém logits e probabilidades praticamente idênticos. A ablação de evidência motora também é indistinguível do baseline em resultados comportamentais. Isso reforça que, na configuração de 500 Hz, o Actor aprendeu quase exclusivamente a partir das 13 features contextuais privilegiadas.

### Interpretação e decisão

O problema não é mais apenas a escala. O Actor recebe bearing, erro de alvo, distância e valência diretamente do estado calculado pelo ambiente/Critic. Essas features permitem contornar a SNN. As quatro taxas motoras absolutas, por sua vez, são um sinal fraco e predominantemente não contrastivo; a política não demonstra depender delas. A grade de escala mostra que forçar ganho aumenta a influência matemática, mas não garante que a evidência carregue informação direcional útil nem que a política aprenda uma navegação eficaz.

**Decisão:** encerrar a calibração sem eleger 2,5 Hz como parâmetro vencedor e sem alterar o runtime. Não aumentar a duração dos episódios, taxa de aprendizagem ou temperatura para mascarar a falta de acoplamento. A hipótese de aprendizagem comportamental permanece não demonstrada.

### Próximo experimento proposto — isolar a informação neural

Uma nova rodada deve separar explicitamente as fontes de informação da política, mantendo o Critic ambiental completo apenas para calcular TD/recompensa:
1. **Context-only:** Actor recebe o estado contextual privilegiado, sem evidência neural.
2. **Neural-only:** Actor recebe evidência extraída exclusivamente das populações SNN; as features de bearing/distância/valência do ambiente são zeradas na observação do Actor, mas continuam disponíveis ao Critic e à função de recompensa.
3. **Context + neural:** condição combinada, para medir se a SNN acrescenta informação além do atalho contextual.
4. **Ablation/shuffle neural:** controle que remove ou desalinha temporalmente a evidência neural, preservando o restante do protocolo.

A representação neural deve ser avaliada além das taxas motoras absolutas: incluir atividade associativa direcional e contrastes entre populações motoras oponentes pode separar sinal direcional de atividade comum/espontânea. Nenhuma feature neural deve codificar diretamente valência como uma ação. A coleta deve registrar previsibilidade direcional das populações antes de atribuir sucesso ao Actor, pesos/contribuições por grupo, TD-error, logits, ações, trajetória e contatos.

Esse protocolo responde à questão que a calibração não resolveu: a SNN contém informação direcional suficiente para sustentar uma política quando o Actor não tem acesso ao estado privilegiado do habitat? A execução dessa nova rodada requer autorização explícita do mantenedor. Runtime Android, plasticidade SNN e persistência continuam fora do escopo.


## Terceira intervenção: isolamento da informação contextual e neural (2026-12-01)

### Pergunta e desenho

A calibração anterior mostrou que aumentar o ganho motor pode alterar os logits, mas não demonstrou comportamento útil. A hipótese seguinte é que o Actor contorna a SNN porque recebe bearing, erro de alvo, distância e valência diretamente do estado ambiental. Esta rodada separa as fontes de informação disponíveis à política, sem privar Critic ou recompensa do estado completo.

O contrato de observação experimental foi ampliado:
- **Contexto privilegiado:** as 13 features existentes de `SensorimotorCriticState`.
- **Atividade associativa:** taxas das populações ASSOCIATIVE_LEFT/RIGHT/UP/DOWN, mais dois contrastes oponentes assinados (LEFT−RIGHT e UP−DOWN), normalizados por 50 Hz.
- **Atividade motora:** taxas MOTOR_LEFT/RIGHT/UP/DOWN, mais dois contrastes oponentes assinados, normalizados por 2,5 Hz.
- **Diagnóstico:** contribuições separadas para contexto, associação, motor e soma neural, além das normas L2 dos grupos.

A dimensão da observação experimental do Actor passa a 25 features: 13 contextuais, 6 associativas e 6 motoras. Os contrastes oponentes não codificam valência nem selecionam diretamente uma ação; são representações assinadas derivadas das populações medidas.

### Condições pareadas

Novo teste: `SensorimotorBeaconActorCriticInformationIsolationExperimentTest`.

1. `CONTEXT_ONLY`: estado ambiental completo; evidências associativa e motora zeradas.
2. `NEURAL_ONLY`: contexto ambiental zerado (exceto o intercepto constante do modelo); Actor recebe atividade associativa e motora atual.
3. `CONTEXT_AND_NEURAL`: estado contextual e atividade neural atual.
4. `NEURAL_DELAYED_25_STEPS`: somente evidência neural, atrasada em 25 passos de integração (25 ms), como controle de alinhamento temporal.
5. `NEURAL_ABLATED`: contexto neutralizado e evidência neural removida da observação do Actor.

Em todas as condições, a SNN recebe o mesmo estímulo Beacon e executa a mesma topologia; a ablação remove a evidência da entrada do Actor, não o estímulo da rede. O Critic TD, shaping, recompensa terminal e avaliação de transição continuam usando o estado ambiental completo. Assim, a intervenção isola o que a política pode observar, sem mudar a função de avaliação do ambiente.

Protocolo: oito seeds pareadas, aquisição e reversão, quatro episódios por fase e condição, até 1.000 passos por episódio: 320 episódios / até 320.000 passos. SNN STDP, homeostase e reward-modulated STDP permanecem desativados; pesos sinápticos são verificados invariantes. CSVs próprios para passos, episódios e contrastes evitam sobrescrever os resultados das rodadas anteriores.

### Hipóteses discrimináveis e limites

- `NEURAL_ONLY` acima de `NEURAL_ABLATED` sugere que as features neurais carregam informação útil à política, mas não prova causalidade sináptica: o Actor externo continua aprendendo.
- `NEURAL_ONLY` acima de `NEURAL_DELAYED_25_STEPS` sugere que alinhamento temporal importa.
- `CONTEXT_AND_NEURAL` acima de `CONTEXT_ONLY` sugere valor incremental da atividade neural além do atalho contextual.
- Se `CONTEXT_ONLY` funcionar e `NEURAL_ONLY` falhar, a representação neural disponível ao Actor ainda não sustenta a tarefa.
- Se todas falharem, o ensaio continua inconclusivo sobre qualidade da representação: pode haver também limitação de horizonte, dinâmica motora ou sinal TD.

A telemetria deve ser lida em conjunto: logits/contribuições por grupo, taxas associativas/motoras, TD-error, distribuição de ações, trajetória, recompensa e contatos. Maior percurso ou logits maiores, isoladamente, não contam como aprendizagem.

### Estado de validação

Implementação publicada; execução local ainda pendente. Não alterar runtime Android, não ativar plasticidade SNN e não integrar a política experimental antes de analisar os resultados e decidir o próximo gate.


**Refinamento da telemetria do atraso temporal:** o CSV registra separadamente as taxas neurais atuais medidas no passo e as taxas efetivamente entregues à observação do Actor (`actor_assoc_*` e `actor_motor_*`). Isso permite verificar que o braço atrasado usa a amostra de 25 passos anteriores, em vez de inferir o atraso apenas pelo nome da condição. A execução local segue pendente.

O CSV de contrastes inclui comparações pareadas diretas `CONTEXT_AND_NEURAL − CONTEXT_ONLY`, `CONTEXT_AND_NEURAL − NEURAL_ONLY`, `NEURAL_ONLY − CONTEXT_ONLY`, `NEURAL_ONLY − NEURAL_ABLATED` e `NEURAL_ONLY − NEURAL_DELAYED_25_STEPS`, por fase e métrica. Assim, tanto a contribuição incremental da SNN quanto o efeito do acesso contextual e do alinhamento temporal podem ser examinados com seeds pareadas.


## Resultado da terceira intervenção: isolamento de informação contextual e neural (2026-12-01)

O mantenedor executou o harness de isolamento e forneceu os CSVs de contrastes e episódios. O protocolo comparou cinco condições em oito seeds, nas fases de aquisição e reversão. Os contrastes foram pareados por seed (n=8; IC 95%).

### Resultados principais

- **Nenhum contato positivo ou negativo ocorreu** em qualquer fase/condição: todos os contrastes de taxa de contato são exatamente zero. Os episódios fornecidos terminam em `TIMEOUT`; portanto, não houve aproximação terminal nem interação com Beacon.
- **Aquisição:** `CONTEXT_AND_NEURAL - CONTEXT_ONLY` em recompensa média = −0,0921 (IC95% −0,2272 a +0,0430); `NEURAL_ONLY - CONTEXT_ONLY` = −0,0786 (−0,1866 a +0,0293); `NEURAL_ONLY - NEURAL_ABLATED` = −0,0603 (−0,1603 a +0,0397). Nenhum desses intervalos exclui zero. Em recompensa, não há evidência de vantagem da informação neural na aquisição.
- **Aquisição, trajetória:** contexto+neural percorreu +0,00347 unidades em relação a contexto-only (IC95% +0,000195 a +0,006746); neural-only percorreu +0,00346 em relação à ablação neural (IC95% +0,001276 a +0,005647). São diferenças de quantidade de movimento, não de orientação ou sucesso. O braço neural-only não superou contexto-only em trajetória com IC que exclua zero.
- **Reversão:** `NEURAL_ONLY - NEURAL_DELAYED_25_STEPS` em recompensa média = +0,21948 (IC95% +0,04112 a +0,39784), único contraste de recompensa cujo intervalo exclui zero. Isso é compatível com vantagem da evidência neural temporalmente alinhada sobre a mesma evidência atrasada em 25 passos (25 ms no integrador), mas permanece um achado isolado entre vários contrastes e não foi acompanhado de contatos.
- **Reversão, trajetória:** neural-only percorreu +0,02907 unidades em relação a contexto-only (IC95% +0,01823 a +0,03992) e +0,03066 em relação à ablação neural (IC95% +0,02089 a +0,04044). A condição contexto+neural também superou contexto-only em +0,03172 (IC95% +0,01576 a +0,04768). Mais uma vez, o efeito demonstrado é aumento de percurso, não aproximação seletiva à Beacon.

### Interpretação e limites

A informação neural entregue ao Actor tem **efeito funcional sobre a política/quantidade de movimento** em alguns contrastes, diferentemente das rodadas anteriores em que as ablações produziam resultados idênticos. Contudo, os dados não demonstram que esse movimento esteja orientado corretamente: não há contatos, a recompensa de aquisição não melhora e os intervalos dos contrastes centrais de recompensa incluem zero. Na reversão, o contraste positivo contra a evidência atrasada merece replicação, mas não basta para afirmar aprendizagem de uma política Beacon.

O aumento de `actor_weight_l1_delta` em condições neurais, visível nos episódios fornecidos, confirma que o Actor atualiza parâmetros com maior magnitude quando recebe features neurais; não prova, por si só, que os pesos codificam uma contingência útil. A ausência de saturação (fração reportada igual a zero nos episódios apresentados) elimina saturação global como explicação óbvia, mas não resolve a falta de sucesso comportamental.

O controle atrasado é útil, mas um atraso fixo não é uma ablação semântica perfeita: ele altera a correspondência temporal entre estado, atividade e consequência. O resultado deve ser tratado como indício de sensibilidade temporal, sujeito a múltiplas comparações e a replicação com maior número de seeds. Não inferir causalidade sináptica: STDP, homeostase e reward-modulated STDP continuam desativados e os pesos da SNN permanecem congelados. O aprendizado testado é do Actor externo.

### Decisão

**Avançar apenas para uma investigação diagnóstica curta; não integrar ao runtime e não habilitar plasticidade SNN ainda.** A próxima pergunta não deve ser simplesmente se o Actor se move mais, mas se os contrastes associativos/motores predizem o gradiente de aproximação à Beacon antes da ação e se a política aprende a inverter esse gradiente quando as valências são trocadas.

Antes de qualquer nova intervenção, analisar o CSV por passo para:
1. calcular correlação/precedência entre contrastes neurais (LEFT−RIGHT, UP−DOWN), ação selecionada e deslocamento projetado no vetor Beacon;
2. medir `d(t+1)-d(t)` separadamente para Beacon positiva e negativa, incluindo proporção de passos de aproximação/afastamento;
3. verificar se os sinais dos contrastes mudam coerentemente na reversão e se isso antecede, em vez de apenas acompanhar, a mudança da ação;
4. conferir a implementação da recompensa e a associação de episódio/fase no CSV, para excluir desalinhamento entre recompensa, TD error e ação;
5. replicar somente se surgir uma métrica direcional consistente, com mais seeds e controle atrasado/ablacionado pré-especificado.

O resultado atual atualiza a conclusão de “nenhuma contribuição neural funcional detectável” para “a evidência neural altera o movimento e pode conter informação temporalmente relevante, mas sua utilidade direcional e aprendizagem Beacon não foram demonstradas”. Runtime Android, persistência e plasticidade sináptica permanecem bloqueados.


## Análise direcional temporalmente alinhada (2026-12-01)

O mantenedor executou uma segunda análise do CSV por passo, agora pareando as features neurais registradas antes da ação com o deslocamento efetivamente produzido por essa ação (coordenadas pós-`motor.advance` menos posição anterior). A análise agregou correlações por seed, evitando tratar passos temporais de uma mesma execução como réplicas independentes.

### Resultados

- Na aquisição, progresso favorável médio foi positivo em 7/8 seeds em `CONTEXT_AND_NEURAL`, mas também em 6/8 em `CONTEXT_ONLY`, `NEURAL_ABLATED`, `NEURAL_DELAYED_25_STEPS` e `NEURAL_ONLY` (6/8 nos últimos dois). Portanto, o sinal de progresso não é específico da evidência neural.
- Na reversão, progresso favorável foi positivo em 4/8 seeds para `CONTEXT_AND_NEURAL`, `CONTEXT_ONLY`, `NEURAL_DELAYED_25_STEPS` e `NEURAL_ONLY`; `NEURAL_ABLATED` foi positivo em 5/8. Não há adaptação de direção consistente após a troca de valência.
- Contrastes associativos horizontais apresentaram correlação média praticamente nula com deslocamento horizontal: aquisição +0,0039 (context+neural e neural-only); reversão +0,0002 (context+neural) e +0,00004 (neural-only).
- Contrastes associativos verticais foram variáveis. Na reversão, correlação média com deslocamento vertical foi −0,256 em context+neural e −0,282 em neural-only, mas os mínimos/máximos entre seeds foram amplos (aprox. −0,615 a +0,009 e −0,621 a +0,047, respectivamente). Não é evidência estável de codificação vertical invertida.
- Contrastes motores também não foram estáveis. Por exemplo, correlação motor LEFT−RIGHT com dx em aquisição foi −0,154 em context+neural e −0,092 em neural-only, mas as amplitudes entre seeds incluíram relações positivas e negativas muito grandes. Na reversão, as médias aproximaram-se de zero e a dispersão permaneceu alta.
- O progresso favorável médio na aquisição foi positivo em todas as condições (aprox. +4,6e−6 em context-only/ablação, +1,0e−5 em neural-only e +1,31e−5 em context+neural), mas magnitudes pequenas e tendência semelhante nos controles impedem atribuição causal.
- Na reversão, progresso médio foi negativo em context+neural (−5,44e−6), context-only (−2,73e−6), neural-only (−5,40e−6) e delayed (−1,35e−6); neural-ablated foi ligeiramente positivo (+1,33e−6). O padrão reforça ausência de inversão comportamental consistente.

### Correção metodológica

A análise exploratória anterior correlacionou features neurais com o vetor até a Beacon positiva, não com o deslocamento realizado. Essas correlações não mediam predição motora e não devem sustentar conclusões sobre representação direcional. A análise atual usa deslocamento real por passo e features efetivamente fornecidas ao Actor antes da ação. Os resultados de progresso espacial calculados diretamente a partir das posições permanecem válidos; a interpretação das correlações anteriores fica substituída por esta.

### Conclusão e decisão

A evidência neural afeta a magnitude/estatística de atualização do Actor e pode alterar a quantidade de movimento, mas **não há sinal direcional consistente entre seeds nem vantagem comportamental robusta sobre controles**. A contribuição associativa horizontal é praticamente não correlacionada ao deslocamento; relações verticais/motoras são heterogêneas e não replicáveis no conjunto atual. A reversão falha como comportamento consistente.

Não ampliar o número de seeds nem executar outra varredura de ganhos ainda. O próximo passo é uma auditoria de mecanismo, não outra rodada de otimização: verificar a semântica e a ordem dos canais de `ASSOCIATIVE_LEFT/RIGHT/UP/DOWN`, a janela temporal e a escala dos contadores de spikes, a semântica de `NeuralMotorDecoder`, a correspondência entre `MotorAction` e `SphereMotor`, e se o vetor de features contém sinal espacial/valência suficiente ou apenas atividade global. Incluir testes unitários determinísticos de canal→feature, ação→deslocamento e sinal de shaping em estados controlados. Só depois desenhar uma intervenção causal pequena, com métricas direcionais pré-registradas.

Os dados ainda não demonstram aprendizagem de navegação, plasticidade da SNN, consolidação ou retenção. Runtime Android continua inalterado.


## Auditoria determinística de convenções sensório-motoras (2026-12-01)

A inspeção do código confirmou as seguintes convenções:

- BeaconSensorEncoder calcula o bearing com dx = beacon.x - agent.x e dy = beacon.y - agent.y; os canais direcionais são LEFT para X negativo, RIGHT para X positivo, UP para Y negativo e DOWN para Y positivo.
- Os dois Beacons usam blocos sensoriais separados. Em cada bloco, 12 neurônios codificam os quatro bearings (três por direção) e quatro neurônios codificam valência. Valência positiva e negativa recrutam subgrupos disjuntos e não selecionam uma ação.
- NeuralMotorDecoder calcula o comando horizontal como taxa RIGHT menos LEFT e o vertical como DOWN menos UP.
- SphereMotor aplica o sinal do comando diretamente aos eixos X e Y. Portanto, X positivo move à direita e Y positivo move para baixo.
- No harness Actor–Critic, entretanto, NeuralMotorDecoder.update() é usado para medir as populações motoras e fornecer features ao Actor. A atuação real vem de MotorAction, selecionada pelo Actor e convertida em MotorCommand antes de SphereMotor.advance(). A saída contínua do decoder não atua diretamente a Sphere nesse ensaio.

Foram adicionados testes determinísticos:
- BeaconSensorEncoderTest: quatro bearings cardinais, separação de valência e invariância do recrutamento direcional à distância para bearing idêntico.
- NeuralMotorDecoderTest: sinais LEFT/RIGHT/UP/DOWN nos dois eixos.
- SphereMotorTest: correspondência entre sinal do comando e deslocamento cartesiano, incluindo as quatro ações cardinais emitidas pelo Actor.

Os testes foram publicados, mas ainda aguardam execução local do mantenedor. Commits de código: 7147934a6c75621649ce6895ff09d34a53d9fcd6 (novo teste do encoder), e23d2392fde1968804aff91791319e0688dba815 (decoder) 2d3892ec8d183336947f4de0929019e05c399dc3 (atuador) e 9c6dc532df6f0dea63981048f08a36b3110d1df3 (mapeamento das ações do Actor).

**Limite:** esses testes verificam contratos determinísticos e convenções de sinal. Não demonstram que a SNN produza atividade associativa/motora direcional estável, que o Actor aprenda a usá-la, nem que a rede neural controle diretamente o atuador. O próximo gate após validação é testar causalmente a transmissão de cada canal sensorial para sua população associativa correspondente, com estímulos cardinais isolados e controles de valência, antes de qualquer nova simulação de aprendizagem.


## Experimento causal sensorial→associativo Beacon V3 (protocolo publicado, aguardando execução)

Foi criado `SensorimotorBeaconAssociativeChannelCausalityExperimentTest`, isolando a transmissão do bearing Beacon para as quatro populações associativas direcionais. O experimento não usa Actor, Critic, decoder motor, movimento, recompensa ou plasticidade sináptica.

Protocolo:
- Sphere-500, topologia direcional V3, 8 seeds (98001–98008).
- 11 condições por seed: baseline sem estímulo; Beacon central positivo e negativo (valência sem bearing); e quatro bearings cardinais, cada um com valência positiva e negativa.
- 250 passos de warm-up e 500 passos de registro por condição; drive espontâneo desligado.
- Encoder real `BeaconSensorEncoder`; cada estímulo é aplicado aos neurônios sensoriais recrutados pelo encoder.
- Medição de spikes sensoriais e taxas das quatro populações associativas.
- Para cada bearing, seletividade é calculada como taxa da população associativa esperada menos a média das outras três populações.
- CSV: `sensorimotor-beacon-associative-channel-causality.csv`.

A valência é testada separadamente por condições centrais e também cruzada com cada bearing, para detectar eventual modulação da seletividade. O resultado é observacional/causal no sentido de intervenção sobre entradas sensoriais em redes pareadas por seed; não prova aprendizagem, ação motora ou causalidade biológica.

**Status:** código publicado no commit `1756998c2b89061c2d37b8f8892c0ebf435cf596`; execução local pendente. Nenhum resultado é antecipado. Se a execução revelar ausência de spikes ou ausência de seletividade, isso será registrado como evidência negativa, não como falha a ser escondida por ajuste de parâmetros.

## Auditoria do primeiro ensaio causal Beacon→associativo: entrada sensorial incorreta (2026-12-01)

O CSV entregue pelo mantenedor contém 88 linhas (8 seeds × 11 condições). O ensaio registrou atividade sensorial (334 spikes nas condições centralizadas e 835 nas cardinais), mas as populações associativas UP e DOWN permaneceram em 0 Hz em todas as 88 observações. A população LEFT respondeu também a estímulos RIGHT; a população RIGHT respondeu a valência e a parte dos estímulos direcionais. À primeira vista, isso parecia uma falha assimétrica de roteamento.

A auditoria cruzada do harness com `BeaconSensorEncoder`, `NetworkPopulationLayout.sphere500Directional()` e `Network200Factory` identificou uma falha no ensaio, não uma evidência válida contra a topologia V3:

- O V3 reserva os IDs sensoriais 64–95 para os dois grupos Beacon: 12 neurônios direcionais + 4 de valência por Beacon.
- O harness selecionava todos os 96 IDs sensoriais e passava a lista inteira ao encoder.
- O encoder consome os primeiros 32 IDs recebidos. Assim, o ensaio estimulou os IDs 0–31, que pertencem aos canais legados de bearing/velocidade, e não a faixa Beacon 64–95.
- A coincidência entre os grupos de 3 neurônios do encoder e os blocos de 8 neurônios da topologia legada explica o padrão observado de atividade LEFT/RIGHT e o silêncio UP/DOWN. A valência também caiu em um grupo direcional legado, em vez de usar a rota contextual ampla do V3.

**Correção publicada:** o experimento agora fornece ao `BeaconSensorEncoder` somente `sensoryIds.subList(64, 96)`, calculado a partir das constantes do layout, e verifica que a faixa contém exatamente 32 IDs. Commit: `d7f7a2cbe05184187b7ba780161f30657078e40d`.

**Status científico:** os dados recebidos são mantidos como diagnóstico de erro de configuração, não como evidência de seletividade, falha de canal ou causalidade da topologia V3. A correção ainda precisa ser executada localmente e o CSV regenerado. O próximo passo é repetir o mesmo protocolo e as mesmas oito seeds; só então avaliar seletividade por canal e efeito da valência. Actor, Critic, decoder, movimento, plasticidade e runtime Android continuam fora deste ensaio.



## Próxima intervenção autorizada — causalidade associativa→motora (2026-12-01)

Foi publicado `SensorimotorAssociativeToMotorCausalityExperimentTest` em `:core:neural`, sem alterações no runtime. O ensaio usa Sphere-500 V3, `COMBINED_DAMPING`, oito seeds novas (98101–98108), drive espontâneo zero e STDP/homeostase/reward-modulated STDP explicitamente desativados.

O protocolo separa dois tipos de evidência:

1. **Intervenção direta:** estimula a 32 nA, a cada passo, somente os neurônios associativos excitatórios de um canal (LEFT/RIGHT/UP/DOWN). Mede as quatro populações motoras, as quatro associativas, latências de primeiro spike e a matriz estrutural de projeções da população estimulada para os motores. O teste exige que a topologia tenha projeções para o motor correspondente e nenhuma projeção para motores não correspondentes.
2. **Entrada natural:** apresenta uma Beacon positiva em cada bearing cardinal pelo `BeaconSensorEncoder` real, usando os IDs sensoriais V3 64–95. Um controle `NATURAL_VALENCE_ONLY` remove os 12 IDs direcionais e mantém somente os dois neurônios sensoriais de valência, isolando a ausência de bearing.

Condições: controle sem estímulo; quatro intervenções associativas diretas; quatro controles pareados com a projeção associativa→motora globalmente ablacionada; quatro bearings Beacon naturais; valência sem bearing. São 14 condições × 8 seeds = 112 observações, com 500 passos gravados por condição. O relatório agregado `sensorimotor-associative-to-motor-causality.csv` registra spikes/taxas por população, latências, contagem de projeções correspondentes/não correspondentes e contraste motor matched−off-target. O relatório temporal `sensorimotor-associative-to-motor-causality-steps.csv` preserva spikes por população em cada passo.

**Limites:** estimulação direta positiva demonstrará capacidade causal do canal associativo para recrutar o canal motor na topologia testada, não que a entrada natural percorra essa rota durante percepção. A condição natural mede ordem temporal e recrutamento, mas sem ablação seletiva da projeção não estabelece sozinha causalidade do caminho completo. Não há Actor, Critic, decoder, atuador, movimento, recompensa ou aprendizagem. O teste foi publicado, mas ainda não foi compilado/executado localmente; nenhuma conclusão empírica deve ser registrada antes do CSV.

Comando após atualizar a branch:
```bash
git pull --ff-only origin feat/neural-plasticity-learning

./gradlew :core:neural:test \
  --tests dev.snnsphere.neural.SensorimotorAssociativeToMotorCausalityExperimentTest
```



## Resultados — causalidade associativa→motora (2026-12-01)

Os CSVs foram publicados em `docs/experiments/data/associative-to-motor-causality/`. O agregado contém 112 linhas de observação (14 condições × 8 seeds: 98101–98108). O arquivo temporal `sensorimotor-associative-to-motor-causality-steps.csv` 

**Estimulação direta:** as quatro populações associativas recrutaram exclusivamente o motor homônimo em 8/8 seeds. Taxas motoras médias: LEFT 212,50 Hz; RIGHT 211,84 Hz; UP 209,10 Hz; DOWN 207,90 Hz. O primeiro spike motor ocorreu no passo 3 em todos os seeds/canais. A auditoria estrutural reportou 576 projeções correspondentes por seed para LEFT/RIGHT, 560 para UP/DOWN e zero projeções para motores não correspondentes.

**Ablação global associativo→motor:** nas quatro condições pareadas, a atividade associativa permaneceu (aprox. 211–224 Hz na população estimulada), mas a atividade motora foi zero em todos os oito seeds. A contagem de projeções correspondentes e não correspondentes foi zero. Isso sustenta dependência causal da resposta motora em relação ao conjunto de projeções associativo→motor sob estimulação direta. A ablação é global para essa classe de projeções, não seletiva por canal.

**Entrada natural Beacon:** a população associativa correspondente foi recrutada em todas as oito seeds em cada direção, com taxas médias de 35,43 Hz (LEFT), 29,71 Hz (RIGHT), 34,07 Hz (UP) e 33,05 Hz (DOWN). A saída motora correspondente foi muito menor e variável: LEFT 4,69 Hz (8/8 seeds com spikes); RIGHT 0,95 Hz (6/8); UP 4,85 Hz (7/8); DOWN 3,00 Hz (8/8). Primeiro spike associativo médio entre os passos 9,75–11,75; primeiro spike motor correspondente, quando presente, entre os passos médios 39,0–76,17. Diferença média entre primeiro spike associativo e motor: 29,25 passos (LEFT), 65 (RIGHT), 47,43 (UP), 46,13 (DOWN). Isso é compatível com ordenação temporal sensorial→associativa→motora nos casos com saída, mas os timestamps agregados não permitem avaliar causalidade natural ou latência completa por spike.

**Controle valência-only:** 334 spikes sensoriais por condição, sem spikes motores em qualquer seed. O controle não apresentou recrutamento motor direcional. Controle sem estímulo teve zero spikes sensoriais, associativos e motores.

**Interpretação e limites:** há evidência forte de que estimulação direta de cada canal associativo excitatório recruta o motor homônimo e de que a resposta depende da classe de projeções associativo→motor. A entrada Beacon natural também produz resposta motora direcional em muitos seeds, mas a resposta é fraca, variável e ausente em alguns seeds (RIGHT 2/8; UP 1/8). A estimulação direta é intensa e contínua (32 nA a cada passo de 1 ms por 500 passos) e gera taxas associativas/motoras acima de 200 Hz; não deve ser tomada como regime fisiológico nem comparada diretamente com as taxas naturais. Não foi testado decoder, comando do atuador, deslocamento, Actor/Critic, aprendizagem ou plasticidade. 



### Complemento após leitura do blob temporal

Correção da limitação anterior: o arquivo não está vazio. O `fetch_file` não devolveu o conteúdo por limite de leitura, mas o blob GitHub foi recuperado integralmente. O CSV contém 56.000 linhas de dados (112 condições-seed × 500 passos), 2.575.382 bytes, além do cabeçalho.

A inspeção temporal confirma, nas quatro direções naturais, spikes sensoriais já no passo 0 em todos os oito seeds. O primeiro spike associativo direcional ocorre em média nos passos 9,75 (LEFT), 10,875 (RIGHT), 10,75 (UP) e 11,75 (DOWN). O primeiro spike motor correspondente ocorre nos passos médios 39 (LEFT, 8/8), 76,17 (RIGHT, 6/8), 58,14 (UP, 7/8) e 57,875 (DOWN, 8/8). As diferenças entre o primeiro spike associativo correspondente e o primeiro motor correspondente são, respectivamente, 29,25; 65; 47,43; e 46,13 passos. Não houve spikes motores fora do canal correspondente em nenhuma condição natural direcional.

Por seed, os atrasos associativo→motor variam bastante: LEFT 17–46 passos; RIGHT 32–130; UP 16–189; DOWN 17–159. Os casos mais tardios (RIGHT seed 98105, UP seed 98108, DOWN seed 98108) indicam cauda de latência relevante, não uma transmissão rápida e uniforme. RIGHT não teve saída motora em 2/8 seeds; UP em 1/8. A valência-only produziu spikes sensoriais em todos os seeds e atividade associativa em 7/8, mas nenhum spike motor em qualquer seed. O controle sem estímulo permaneceu inteiramente silencioso.

A série temporal fortalece a evidência de seletividade e ordenação temporal da rota natural, mas não prova causalidade natural por si só: ainda não há ablação seletiva aplicada durante as condições naturais nem intervenção temporal no canal. O experimento de ablação global foi feito sob estimulação associativa direta. Também não mede deslocamento nem saída do decoder/atuador. A interpretação deve continuar restrita à dinâmica de spikes do circuito.


## Limite de experimentos e próximo gate para o Runtime Android (2026-12-01)

O mantenedor definiu teto absoluto de cinco experimentos adicionais antes de formular uma ou duas hipóteses de aplicação no Runtime Android. O experimento de ablação seletiva Beacon natural é o **1/5**. O plano restante prioriza aquisição da política, reversão, retenção após restauração e uma confirmação integrada apenas se necessária. O teto não é uma meta: resultados suficientes ou negativos podem encerrar a trilha antes.

A ablação seletiva foi desenhada para comparar, em seeds pareadas, a Beacon natural com (a) projeção associativa→motora intacta, (b) projeção correspondente removida e (c) projeção de outro canal removida. O parâmetro estrutural é vazio por padrão e não altera a topologia efetiva do Runtime Android. O teste mede spikes e latências, não ação do Actor ou deslocamento.

Critério de decisão após o CSV: a resposta motora correspondente deverá cair especificamente na condição de ablação correspondente, enquanto a ablação não correspondente deverá preservar a resposta; a atividade sensorial e associativa de entrada deverá permanecer comparável. Se esse padrão não aparecer de forma consistente entre seeds, não trataremos a projeção como mecanismo causal estabelecido e não a promoveremos ao Runtime.

Nenhuma execução local foi realizada pela assistente. O comando de Gradle e os caminhos dos dois CSVs estão registrados no documento de estratégia e auditoria. A integração Android continua bloqueada até concluir a evidência necessária e revisar explicitamente as hipóteses de aplicação.


## Resultado do experimento 1/5 — ablação seletiva Beacon natural (2026-12-01)

O teste focal `SensorimotorNaturalBeaconAssociativeMotorSelectiveAblationExperimentTest` foi executado pelo mantenedor com `BUILD SUCCESSFUL`. Os relatórios agregado e temporal estão versionados no diretório `docs/experiments/data/natural-beacon-selective-ablation/`.

O relatório temporal possui 52.000 linhas de dados (104 condições-seed × 500 passos). A análise por passo confirma:
- Ablação correspondente: zero spikes motores em 8/8 seeds para cada uma das quatro direções.
- Ablação não correspondente: a série motora permaneceu idêntica à condição intacta em 8/8 seeds por direção.
- Spikes sensoriais e associativos permaneceram idênticos entre intacta, ablação correspondente e ablação não correspondente, passo a passo.
- Nas condições intactas, houve resposta motora em LEFT 6/8, RIGHT 7/8, UP 8/8 e DOWN 6/8 seeds. Portanto, cinco de 32 condições intactas não recrutaram o motor-alvo, apesar da atividade sensorial/associativa.
- Primeiro spike associativo médio: LEFT 11,00; RIGHT 10,75; UP 11,13; DOWN 11,50 passos. Primeiro spike motor médio entre respondedores: LEFT 34,67; RIGHT 39,43; UP 65,88; DOWN 40,83 passos.

A interpretação é forte, mas estritamente delimitada: a projeção associativa→motora correspondente é necessária para a resposta motora natural em spikes quando essa resposta ocorre. A ablação não correspondente e a preservação das séries sensorial/associativa descartam a hipótese de que o efeito seja apenas silenciamento geral. O resultado não demonstra suficiência da entrada Beacon para produzir saída motora em todo seed, pois cinco condições intactas ficaram sem spikes motores.

Não houve Actor, Critic, decoder, atuador, deslocamento, recompensa ou plasticidade neste ensaio. Não há evidência de aquisição de política, navegação ou retenção. O Runtime Android permanece inalterado.

**Estado do plano:** experimento 1/5 concluído. Próximo gate previsto: experimento 2/5, aquisição comportamental, comparando política treinável e congelada com controles pré-especificados. O teto absoluto de cinco experimentos permanece; não abrir varreduras exploratórias adicionais.


## Experimento 2/5 — protocolo de aquisição comportamental (2026-12-01)

Publicado `SensorimotorBeaconPolicyAcquisitionExperimentTest` no commit de código `e02f9f292ca759fb9ab53e2c1002d2fbbfbe43fd`. O teste focaliza uma Beacon positiva fixa a leste e episódios reiniciados no centro. O Actor e o Critic retêm parâmetros entre 16 episódios por seed/condição; rede SNN e corpo são reinicializados por episódio. São usadas oito seeds, três condições e até 1.600 passos por episódio.

Condições: (1) Actor treinável com contexto + evidência associativa/motora; (2) mesmo Actor congelado, com Critic ainda atualizando; (3) Actor treinável com contexto apenas, enquanto a SNN continua recebendo a Beacon. A condição 3 isola a informação neural entregue ao Actor, não desativa a SNN. STDP, homeostase e modulação por recompensa permanecem desativados.

A variável comportamental primária é o progresso espacial em direção à Beacon, complementado por progresso médio por passo e taxa de contato positivo. A mudança de política é medida reavaliando a probabilidade de RIGHT sobre a mesma observação capturada no primeiro passo, antes e depois do episódio. Também são coletados pesos Actor/Critic, ações, recompensa, taxas associativas/motoras, spikes e saturação. Pesos SNN devem permanecer invariantes; o Actor congelado deve ter delta de pesos zero.

A análise compara as quatro primeiras e as quatro últimas sessões por seed e condição, com contrastes pareados e IC95%. Evidência de aprendizagem comportamental exige mudança de política acompanhada de melhora direcional replicável e superioridade ao Actor congelado. Mudança de pesos sem melhora direcional não será considerada aprendizagem comportamental. A contribuição incremental das features SNN será estimada pela comparação contexto+neural versus contexto-only, sem pressupor efeito.

O ensaio não testa reversão, plasticidade sináptica, consolidação, persistência em disco ou Runtime Android. A execução local está pendente; nenhum resultado é antecipado.


**Correção de execução (2026-12-01):** a primeira execução do experimento 2/5 falhou em `actor.observe` porque o Critic limita separadamente valor e alvo TD a [-1, 1], mas a diferença TD pode, portanto, alcançar [-2, 2], enquanto o Actor aceita sinal de atualização apenas em [-1, 1]. O harness agora normaliza explicitamente `update.tdError / 2.0` na fronteira Critic→Actor, preservando sinal e escala relativa e mantendo o contrato do Actor. Correção publicada no commit `6194bf7`. A execução completa ainda precisa ser repetida; nenhum CSV dessa tentativa deve ser tratado como resultado válido.


## Resultado do experimento 2/5 — aquisição da política (2026-12-01)

Os três relatórios foram publicados em `docs/experiments/data/beacon-policy-acquisition/`: 384 episódios (8 seeds × 3 condições × 16 episódios), contrastes pareados e série temporal comprimida em gzip.

O resultado não demonstra aquisição comportamental. O Actor treinável alterou pesos (delta L1 médio por episódio 0,2571 com contexto+neural; 0,1747 com contexto-only), mas a condição contexto+neural teve progresso médio agregado −0,0443, somente 3 contatos positivos em 128 episódios e probabilidade média de RIGHT de 0,2505. Nas quatro últimas sessões, seu progresso médio foi −0,0880, pior que nas quatro primeiras (−0,0054). O Actor congelado teve progresso médio −0,0020 e nenhum contato; contexto-only teve 7 contatos em 128 episódios e progresso agregado +0,00036, mas também não demonstrou melhora tardia consistente.

Os contrastes pareados por seed mostram progresso tardio contexto+neural menos congelado de −0,08714 (IC95% [−0,16542; −0,00887]) e contexto+neural menos contexto-only de −0,08112 (IC95% [−0,13633; −0,02591]). A mudança de progresso entre últimas e primeiras sessões em contexto+neural foi −0,08257 (IC95% [−0,15851; −0,00663]). A sonda de RIGHT não mostrou aumento útil; a diferença contexto+neural menos contexto-only na janela tardia foi −0,03401 (IC95% [−0,06110; −0,00691]).

A leitura é delimitada ao harness: as features neurais atuais não acrescentaram informação útil ao Actor e estiveram associadas a pior aproximação na janela tardia. Isso não demonstra que a SNN não contenha informação direcional; a representação entregue à política pode ser ruidosa ou mal escalada. O Actor também recebe diretamente o estado privilegiado do habitat, enquanto a rede SNN e o corpo reiniciam a cada episódio. Pesos sinápticos SNN permaneceram invariantes; não houve plasticidade sináptica nem teste de retenção.

**Decisão:** experimento 2/5 concluído sem evidência de aquisição. A reversão planejada como experimento 3/5 não deve começar antes de resolver a falha de aquisição basal; uma política que não se aproxima não fornece referência interpretável para medir reversão. Próximo passo proposto: auditoria focal do caminho Actor–Critic, da escala/ruído das features e do sinal TD, sem sweep de parâmetros. Reatribuir o experimento 3/5 requer aprovação explícita; o teto de cinco permanece. Runtime Android inalterado.


## Decisão estratégica posterior — competência motora geral antes da aprendizagem individual (2026-12-01)

O mantenedor esclareceu que a Sphere deve chegar ao Runtime com competências motoras gerais e básicas, mas sem preferência espacial ou de movimento no habitat. A locomoção é uma competência inicial; valores, preferências e hábitos devem ser adquiridos por experiência com o usuário. Exemplo-alvo: aprender que a região superior é melhor após receber Beacons positivas ali e Beacons negativas na região inferior, mantendo essa preferência na ausência de Beacons e podendo revê-la após inversão das contingências.

A conclusão negativa do experimento 2/5 permanece: o Actor-Critic atual alterou pesos sem adquirir aproximação útil, e contexto+neural apresentou desempenho tardio inferior aos controles. Portanto, a reversão prevista originalmente como próxima etapa foi adiada. Não faz sentido medir reversão de uma política cuja aquisição basal ainda não foi demonstrada.

O experimento 3/5 agora avalia uma base motora geral, sem Beacon, recompensa, alvo espacial, Actor, Critic ou entrada SNN. O protocolo está em `docs/experiments/2026-12-01-general-motor-competence-experiment.md`; o harness é `GeneralMotorCompetenceExperimentTest`. Ele utiliza o `SphereMotor` com controlador pré-configurado de heading correlacionado, oito seeds, 120 s simulados por seed e coleta de trajetória/cobertura espacial/direcional. A execução local está pendente.

Este ensaio não pretende provar aprendizagem neural nem promover o controlador diretamente ao Runtime. Seu papel é estabelecer se a competência motora geral pode ser fornecida como base inicial sem impor uma preferência espacial. O experimento 4/5 será dedicado à aprendizagem de preferência espacial por reforço; o experimento 5/5 ficará reservado para reversão/adaptação e retenção entre sessões. O limite absoluto de cinco experimentos permanece vigente.

Nenhuma alteração de produção ou integração Android foi autorizada.


## Resultado do experimento 3/5 — nova base motora disponível (2026-12-01)

O experimento 3/5 foi executado pelo mantenedor com `BUILD SUCCESSFUL`; oito seeds passaram pelos critérios de locomoção sustentada e exploração espacial/direcional sem viés grosseiro. O resultado está documentado em `2026-12-01-general-motor-competence-experiment.md`.

A competência foi produzida por controlador motor pré-configurado sobre `SphereMotor`, não pelo Actor-Critic e não pela SNN. Isso estabelece uma alternativa válida para a base de locomoção do agente, sem reabilitar a política Actor-Critic atual como mecanismo comprovado. O resultado negativo do experimento 2/5 permanece inalterado.

O próximo experimento autorizado (4/5) deve partir dessa baseline motora e testar aquisição de preferência espacial por experiência com Beacons positivas/negativas, incluindo retirada dos estímulos para verificar valor aprendido. Não assumir que o controlador exploratório, por si só, representa aprendizagem ou preferência. Nenhuma alteração do Runtime Android foi autorizada.


## Protocolo do experimento 4/5 — preferência espacial por reforço (2026-12-01)

O novo experimento não reutiliza o Actor-Critic que falhou em adquirir aproximação útil. Ele introduz um benchmark tabular externo de valor espacial TD(0), sobre a competência motora pré-configurada validada no experimento 3/5. Beacons positiva e negativa são posicionadas em regiões opostas; a aquisição ocorre durante exploração sem alvo; uma prova posterior remove completamente os estímulos e recompensas e mede a preferência espacial resultante. Controles congelado e sham distinguem aprendizado de mapa de viés motor preexistente.

O benchmark não demonstra aprendizagem da SNN nem constitui integração de produção. Seu papel é validar que a tarefa de atribuição de valor espacial, memória e comportamento sem Beacon é viável e mensurável antes de selecionar ou desenvolver o mecanismo neural apropriado. Protocolo completo em `2026-12-01-spatial-reward-preference-acquisition.md`. Execução local pendente; nenhum resultado foi antecipado.
