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


### Controle negativo adicional sem Beacon

Na revisão do harness, acrescentei uma quarta condição `TRAINABLE_WITHOUT_BEACONS`: a rede e o Actor continuam ativos, mas nenhuma Beacon é apresentada ao encoder e o potencial de proximidade é zero. O estado contextual mantém apenas a velocidade corporal; o timeout permanece como resultado terminal. Esse controle ajuda a distinguir aprendizagem dirigida por pistas/recompensas Beacon de deriva induzida por atividade espontânea ou exploração aleatória. O contraste é pareado com `TRAINABLE_NEURAL`. Commit: `38dcb5e1c1f5e28069253e8058a0af5cc0ffd2ff`.


### Refinamento do controle de ablação sensorial

O controle anteriormente descrito como ausência de Beacon foi refinado antes da execução. A versão final `TRAINABLE_WITHOUT_SNN_BEACON_INPUT` mantém as mesmas Beacons no ambiente, no estado contextual do Critic/Actor e na função de recompensa, mas suprime apenas o estímulo sensorial Beacon enviado aos neurônios 64–95 da SNN. Assim, a diferença para `TRAINABLE_NEURAL` isola se a entrada sensorial Beacon altera a evidência motora neural que chega ao Actor, sem confundir a comparação com a remoção do estado/recompensa ambiental. O controle independente `TRAINABLE_WITHOUT_MOTOR_EVIDENCE` continua zerando apenas as quatro taxas motoras na observação do Actor. Commit: `eac75635e21af331035d13ea46482e90d40534e6`.
