# ADR-0043 — Política motora competitiva e estado sensório-motor enriquecido

- Estado: Implementado e validado como baseline experimental do Actor
- Data: 2026-12-01

## Contexto

A topologia direcional V2 transmite comandos direcionais de forma coerente, mas o Target Reaching ainda apresenta sucesso parcial e forte dependência de seed. O decoder legado subtrai taxas de populações oponentes independentemente em cada eixo; isso permite comandos simultâneos em dois eixos e não considera a velocidade atual do corpo na seleção da próxima ação.

A representação usada no benchmark anterior codifica apenas o deslocamento relativo ao alvo. O domínio já possui estado de velocidade no atuador, mas essa informação não participava da política motora do benchmark.

Os resultados negativos de STDP e STDP+recompensa não justificam ativar plasticidade nesta etapa. O primeiro objetivo é estabelecer uma interface sensório-motora estável e mensurável, sem confundir topologia pré-configurada com aprendizagem.

## Decisão

Implementar uma primeira política experimental sobre V2, sem alterar a topologia nem ativar plasticidade:

1. **Estado sensorial enriquecido:** SensorimotorStateEncoder codifica quatro canais de erro relativo ao alvo (LEFT/RIGHT/UP/DOWN) e quatro canais de velocidade corporal. Cada canal usa acumulador independente de pulse-density, preservando sinais fracos entre passos.
2. **Compatibilidade com V2:** os quatro primeiros grupos sensoriais de oito neurônios continuam alinhados às vias direcionais dedicadas. Os quatro grupos de velocidade ocupam os grupos seguintes da população sensorial e, na V2 atual, projetam-se amplamente para as vias associativas. Portanto, velocidade é contexto sensorial global nesta versão, não uma via direcional dedicada.
3. **Seleção competitiva de ação:** CompetitiveMotorDecoder centraliza a atividade comum das quatro populações, aplica uma penalização proporcional à velocidade na direção candidata, exige evidência e margem mínimas, e seleciona no máximo uma ação cardinal por passo. Sem vencedor claro, emite comando neutro.
4. **Separação de responsabilidades:** encoder e decoder permanecem em :core:domain, sem dependência da SNN, Android ou Compose. O motor físico continua independente.
5. **Validação pareada:** SensorimotorActorPolicyExperimentTest compara decoder legado e política competitiva no mesmo circuito V2, seeds, tarefas, corrente sensorial, dinâmica, horizonte e atuador. A comparação não ativa STDP, recompensa ou homeostase.
6. **Runtime:** nenhuma alteração de integração Android ou ativação em produção nesta etapa.

## Alternativas consideradas

- Manter o decoder oponente: preserva a baseline, mas não oferece seleção explícita entre quatro ações nem feedback de velocidade.
- Codificar velocidade em novas vias associativas dedicadas: rejeitada nesta primeira fatia para evitar alterar simultaneamente política, layout e topologia. A V2 atual recebe os grupos de velocidade como contexto amplo.
- Usar softmax probabilístico: adiado; uma seleção determinística com limiar e margem facilita depuração e avaliação causal inicial.
- Ativar STDP/recompensa junto com a política: rejeitado porque misturaria correção da interface comportamental com aprendizagem sináptica, impedindo atribuir resultados.

## Critérios de avaliação

O teste focal registra sucesso, distância final, comprimento do caminho, número de passos com ação selecionada, passos neutros e spikes motores. A política só será considerada uma melhoria se o resultado comportamental superar a baseline de forma consistente, sem instabilidade ou atividade motora excessiva. Taxa de seleção ou mudança de spikes, isoladamente, não constitui sucesso.

## Resultado do benchmark e decisão (2026-12-01)

Os testes focais de domínio e o experimento comportamental foram executados pelo mantenedor com `BUILD SUCCESSFUL`. O benchmark pareado cobriu quatro seeds × quatro direções (16 episódios por política), totalizando 32 episódios. `LEGACY_OPPONENT` obteve 2/16 sucessos (12,5%) e `COMPETITIVE_VELOCITY` obteve 5/16 (31,25%). A distância final média caiu de 0,13833 para 0,11821; a política competitiva terminou mais perto do alvo em 12/16 pares. Houve três conversões de falha em sucesso e nenhuma regressão de sucesso para falha. A média de spikes motores também foi menor (1.012,81 contra 1.124,25).

**Decisão:** aceitar e congelar `SensorimotorStateEncoder` + `CompetitiveMotorDecoder` como baseline experimental do Actor. O ganho é real, mas ainda limitado: 31,25% de sucesso em apenas quatro seeds e dependência residual de seed/direção. Não abrir nova varredura nem investigação do Actor nesta etapa. Avançar para a implementação do Critic de valor/erro temporal (TD), mantendo Actor e ambiente fixos para isolar a contribuição do Critic. Primeiro validar estimativa de valor e sinal TD em testes controlados; só depois considerar integração com plasticidade do Actor. O resultado completo está em [relatório do benchmark Actor](../experiments/2026-12-01-sensorimotor-actor-policy-results.md).

## Limitações conhecidas

- A correspondência entre os quatro canais de erro e as vias V2 permanece codificada na topologia; não é aprendizagem emergente.
- Os canais de velocidade ainda não têm projeções dedicadas por direção.
- A competição determinística cardinal não produz diagonal contínua; movimentos diagonais são realizados por alternância de ações.
- O feedback de velocidade é aplicado no readout motor e não é, por si só, uma sinapse aprendida.
- A primeira compilação local revelou integração incorreta com a API de NeuralMotorDecoder: update retorna MotorCommand e lastActivity contém as taxas. CompetitiveMotorDecoder foi corrigido para respeitar esse contrato (commit ebafbb9). O mantenedor confirmou `BUILD SUCCESSFUL` nos dois testes focais de domínio e no experimento do Actor.

## Consequências e próximo passo

Esta etapa estabelece um Actor spiking com seleção explícita de ação e estado sensório-motor mais rico. Com o benchmark concluído, o Actor competitivo foi aceito como baseline experimental. A etapa seguinte é implementar o Critic de valor/erro temporal (TD), sem alterar Actor ou ambiente. A plasticidade modulada por recompensa será integrada somente após validação independente do Critic.
