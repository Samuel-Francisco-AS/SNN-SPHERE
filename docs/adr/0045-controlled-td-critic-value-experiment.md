# ADR-0045 — Experimento controlado de aprendizagem de valor TD(0)

- Estado: Executado e aprovado no protocolo controlado; limites de generalização documentados
- Data: 2026-12-01

## Contexto

O SensorimotorTdCritic passou nos sete testes unitários focais e na suíte completa de :core:domain:test. Isso valida a implementação algébrica básica, mas não demonstra por si só que a aproximação linear aprende uma função de valor útil ao longo de sequências de transições.

Antes de conectar o Critic ao Actor ou à rede neural, foi medido o erro de previsão em trajetórias com retornos conhecidos.

## Decisão e protocolo executado

Adicionar e executar SensorimotorTdCriticExperimentTest em :core:domain como experimento determinístico de valor:

- Quatro trajetórias direcionais fixas: RIGHT, LEFT, DOWN e UP.
- Cada trajetória contém 11 estados sensório-motores, com erro relativo ao alvo decrescendo de 0,9 para 0,1 e velocidade normalizada constante de 0,3 alinhada ao alvo.
- Recompensa por progresso proporcional à redução da distância e recompensa terminal de sucesso 0,9.
- Treinamento online por 120 episódios por direção, com alpha 0,05 e gamma 0,95.
- Avaliação posterior nos estados das mesmas trajetórias, comparando V(s) com retorno descontado Monte Carlo calculado da sequência completa.
- Baseline de comparação: estimador nulo V(s)=0.
- CSV de execução gerado em core/domain/build/reports/experiments/sensorimotor-td-critic.csv; arquivamento literal no repositório permanece como ação local do mantenedor.

## Resultados

O mantenedor confirmou execução focal com BUILD SUCCESSFUL. A partir dos 44 registros fornecidos:

- MAE médio do Critic: aproximadamente 0,0010276.
- Todas as estimativas são finitas e permanecem em [-1,1].
- O valor estimado cresce da região distante para a próxima do alvo em todas as quatro trajetórias.
- O MAE do Critic ficou abaixo da baseline nula, conforme a asserção do experimento.

Os valores previstos ficaram muito próximos dos retornos Monte Carlo nos 44 estados, sem assimetria direcional material visível neste conjunto de trajetórias simétricas.

## Interpretação e limites

A aprovação demonstra que o Critic aprende valores com baixo erro no protocolo sintético controlado e na distribuição de estados avaliada. As trajetórias são prescritas e não são produzidas pelo Actor competitivo nem pela SNN. O experimento não mede generalização para trajetórias fora da distribuição, não demonstra aprendizagem comportamental, não valida o sucesso do Actor no Target Reaching e não prova benefício de plasticidade.

## Próxima etapa

A próxima intervenção será um experimento de integração observacional com Actor congelado: executar a política existente sem atualizações e registrar previsões/erros TD ao longo dos episódios reais, sem alterar ações ou pesos sinápticos. O Critic deve operar como observador; seus valores não influenciarão a política. O experimento deverá registrar estados, recompensas, valores atual/seguinte, alvo TD, erro TD e desfecho por episódio, com controles para confirmar que a política e os pesos permanecem inalterados.

Somente após analisar essa observação será proposta, em decisão separada, qualquer integração de elegibilidade e plasticidade.

STDP, modulação por recompensa, homeostase e runtime Android permanecem desligados.

## Histórico de implementação

A primeira tentativa de execução em 2026-12-01 falhou em compileTestKotlin: duas chamadas a assertTrue usavam trailing lambda incompatível com a resolução das sobrecargas disponíveis no projeto. Ambas foram alteradas para a forma explícita assertTrue(condition, message) no commit f3c860f. Após a correção, o mantenedor confirmou BUILD SUCCESSFUL e forneceu o CSV analisado.