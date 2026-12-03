# ADR-0019 — Feedback de percepção espacial para a SNN

- Estado: Aceito
- Data: 2026-11-30
- Decisores: mantenedores do SNN-SPHERE

## Contexto

A Sphere já possui estado motor 2D e um decoder que transforma atividade de populações neurais em comandos de movimento. Sem feedback sensorial, porém, a rede não recebe informação sobre posição, velocidade ou proximidade das bordas do habitat. Movimento neural-motor isolado não constitui percepção nem navegação.

## Decisão

- Adicionar `SpatialPerceptionEncoder` ao módulo puro `:core:domain`.
- Reservar 96 neurônios da topologia atual de 500 para 12 populações sensoriais de oito neurônios: posição horizontal (esquerda/direita), posição vertical (topo/base), velocidade horizontal (esquerda/direita), velocidade vertical (cima/baixo) e proximidade de cada uma das quatro bordas.
- Codificar intensidade por recrutamento populacional graduado: cada canal ativa de zero a oito neurônios. A codificação não escolhe movimentos nem calcula trajetórias.
- Excluir os neurônios sensoriais do readout motor direto. Eles continuam conectados à rede e podem influenciar outras populações por suas sinapses recorrentes.
- A cada frame neural, o serviço codifica o estado motor mais recente e agenda um único estímulo externo para os neurônios sensoriais recrutados. O estímulo dura o número de passos neurais transcorridos desde o frame anterior, mantendo o feedback aproximadamente contínuo no relógio simulado e evitando um produtor sensorial de 30 Hz que ultrapassaria a rede no dispositivo.
- O estímulo sensorial usa 32 nA por neurônio recrutado. O valor é uma calibração inicial experimental, não um parâmetro biológico.
- Nenhum alvo, recompensa ou política de navegação é introduzido. A rede recebe sinais sobre o próprio corpo e habitat; a atividade recorrente continua determinando a saída motora.

## Alternativas consideradas

- Injetar o estado diretamente no decoder motor: rejeitado, pois criaria um caminho sensório-motor externo à SNN.
- Usar apenas quatro sinais de borda: rejeitado nesta primeira versão por omitir posição e velocidade.
- Usar um loop sensorial de 30 Hz: rejeitado porque o runtime medido no Moto G06 processa a simulação muito mais lentamente que tempo real e poderia acumular comandos.
- Reservar toda a rede para sensores: rejeitado porque a população motora precisa continuar recebendo atividade de outras regiões da rede.

## Consequências e limites

- A SNN passa a receber feedback fechado do estado corporal e do habitat.
- Na implementação original desta ADR, os 96 neurônios sensoriais eram separados do restante da lista, que era distribuído em quatro grupos motores por round-robin. Essa atribuição foi substituída pelo layout explícito de ADR-0026: 96 sensoriais, 112 saídas motoras e 292 células associativas, com polaridades definidas por papel.
- Os neurônios sensoriais não são desconectados do restante da topologia. A influência sobre movimento depende das sinapses aleatórias existentes e não é garantida nem direcionada.
- A codificação é uma abstração de engenharia, não um modelo sensorial biologicamente validado.
- STDP, homeostase e modulação por recompensa continuam desativadas no runtime Android. Aprendizado motor permanece etapa posterior.
- O fator de tempo real observado entre 0,08× e 0,11× permanece uma limitação importante; a implementação não tenta otimizar o hot path nesta etapa.

## Validação

Implementação e testes unitários adicionados. O mantenedor confirmou em 2026-11-30 os testes focais, testes core, suíte Gradle completa (123 tarefas) e `assembleDebug` com `BUILD SUCCESSFUL`. No Moto G06, após instalar a APK, a Sphere iniciou no centro, moveu-se novamente na diagonal inferior direita e permaneceu no canto durante aproximadamente dez minutos. Isso confirma um smoke test sem falha visível, mas não demonstra eficácia causal da percepção nem resposta de afastamento das bordas. O comportamento direcional repetido motiva instrumentação da cadeia sensorial antes de recalibrar correntes ou alterar a topologia.


## Validação Fedora e observação inicial no Moto G06 — 2026-11-30

O mantenedor sincronizou a implementação e confirmou:
- `SpatialPerceptionEncoderTest` — `BUILD SUCCESSFUL`;
- `:core:domain:test :core:neural:test` — `BUILD SUCCESSFUL`;
- suíte completa `./gradlew test` — `BUILD SUCCESSFUL` (123 tarefas);
- `./gradlew assembleDebug` — `BUILD SUCCESSFUL`.

Após instalar a APK, a Sphere apareceu na posição central inicial — comportamento esperado porque o estado motor atual é transitório e ainda não é persistido entre recriações/atualizações da sessão. Durante aproximadamente dez minutos de observação, deslocou-se novamente na diagonal inferior direita e permaneceu naquele canto.

A observação confirma que o app inicia e mantém a execução com a camada de percepção espacial integrada, sem falha visível reportada. **Não comprova que os sinais sensoriais estejam alterando a atividade neural ou causando uma resposta de afastamento das bordas.** O padrão direcional anterior persistiu; não foi observada reação corretiva ao limite. A topologia recorrente aleatória não garante que as populações sensoriais tenham influência eficaz ou direcional sobre as populações motoras. Portanto, a etapa está validada em testes/build e smoke test no dispositivo, mas a eficácia comportamental da percepção espacial permanece não demonstrada.

O resultado indica que a próxima investigação deve instrumentar a cadeia sensorial: quantidade de neurônios recrutados por canal, estímulos efetivamente agendados, disparos das populações sensoriais e atividade das populações motoras. Não aumentar a corrente sensorial nem introduzir uma regra externa de desvio antes dessa observabilidade. O RTF desta observação não foi reportado nesta sessão; não inferir melhora ou regressão de desempenho.


## Atualização — alocação sensorial determinística (2026-11-30)

ADR-0026 fixa o layout do runtime Sphere 500. As 96 células sensoriais são excitatórias e ocupam os IDs estáveis `neuron-000` a `neuron-095`, em doze blocos de oito na ordem de `SpatialSensoryChannel`. O serviço passa a fornecer ao encoder a lista estável e ordenada retornada pela fábrica, em vez da ordem embaralhada de `neuronPolarities.keys`.

A regra de recrutamento por prefixo e a quantização de oito níveis permanecem nesta etapa; portanto, a perda de movimentos muito lentos identificada na análise não foi corrigida aqui e permanece na etapa 3. As sinapses ainda seguem a topologia global aleatória; as novas atribuições não asseguram transmissão funcional seletiva.
