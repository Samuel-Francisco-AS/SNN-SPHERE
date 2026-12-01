# Experimento controlado do Critic TD(0)

**Data:** 2026-12-01  
**Estado:** executado; gate aprovado no protocolo controlado  
**ADR:** [0045](../adr/0045-controlled-td-critic-value-experiment.md)

## Objetivo

Verificar se o Critic TD(0) aprende uma aproximação de valor útil em sequências sensório-motoras com retornos descontados conhecidos, superando o estimador nulo. Este é um teste de aprendizagem de valor isolado, não um benchmark comportamental da SNN.

## Protocolo

- Quatro trajetórias prescritas e simétricas: RIGHT, LEFT, DOWN e UP.
- Onze estados por trajetória; erro ao alvo reduz de 0,9 a 0,1.
- Velocidade normalizada de 0,3 alinhada à direção do alvo.
- Recompensa por progresso proporcional à redução de distância e recompensa terminal de 0,9.
- 120 episódios de treinamento por direção; alpha=0,05; gamma=0,95.
- Avaliação após o treino contra retornos Monte Carlo calculados sobre as mesmas sequências.
- Baseline: valor constante zero.

O comportamento que gera as trajetórias é prescrito e não chama a SNN nem o Actor. Isso isola o Critic e impede atribuir ao Actor qualquer resultado deste experimento.

## Execução

Comando executado:

./gradlew :core:domain:test --tests dev.snnsphere.domain.SensorimotorTdCriticExperimentTest

O mantenedor confirmou BUILD SUCCESSFUL após a correção de compilação do teste. O CSV foi produzido em core/domain/build/reports/experiments/sensorimotor-td-critic.csv. Para preservar os bytes e a precisão originais, o arquivo deve ser copiado diretamente desse caminho para docs/experiments/data/sensorimotor-td-critic/ pelo mantenedor antes do próximo push.

## Resultados

A avaliação produziu 44 registros (4 direções × 11 estados). O MAE calculado sobre os valores de erro absoluto do CSV é aproximadamente **0,0010276**. Todas as previsões foram finitas e limitadas a [-1,1], o MAE ficou abaixo da baseline zero e o valor estimado no estado próximo do alvo superou o valor no estado distante. Os três critérios de aprovação do teste foram satisfeitos.

O erro máximo observado foi aproximadamente 0,00324. As quatro direções exibem curvas praticamente coincidentes, coerentes com a simetria das trajetórias prescritas.

## Interpretação permitida

O resultado valida aprendizagem de valor do Critic nesse protocolo controlado e nessa distribuição de estados. Não demonstra generalização fora da distribuição, aprendizagem comportamental, eficácia do Actor ou benefício de plasticidade. O Critic ainda não foi integrado ao Actor nem à SNN.

## Próxima etapa

Observar o Critic durante episódios reais do Actor congelado, sem influenciar ações ou alterar sinapses. Registrar por transição estado, recompensa, valor atual, valor seguinte, alvo TD e erro TD; registrar também desfecho e invariância das ações/pesos em relação à execução de referência. Essa etapa é observacional e não deve habilitar STDP, modulação por recompensa, homeostase ou runtime Android.

## Histórico de execução

A primeira tentativa em 2026-12-01 falhou em compileTestKotlin devido à resolução ambígua de duas chamadas a assertTrue com trailing lambda. O teste foi corrigido para usar mensagem explícita como segundo argumento (commit f3c860f). Na execução seguinte, o mantenedor confirmou BUILD SUCCESSFUL e compartilhou o CSV para análise.