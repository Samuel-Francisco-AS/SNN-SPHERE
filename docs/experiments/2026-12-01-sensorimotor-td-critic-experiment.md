# Experimento controlado do Critic TD(0)

**Data:** 2026-12-01  
**Estado:** implementado; execução local pendente  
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

```bash
./gradlew :core:domain:test \
  --tests dev.snnsphere.domain.SensorimotorTdCriticExperimentTest
```

Relatório CSV esperado: `core/domain/build/reports/experiments/sensorimotor-td-critic.csv`.

## Métricas e gate

O teste imprime MAE do Critic, MAE da baseline zero, valor previsto longe/perto do alvo e caminho do CSV. O gate exige previsões finitas e limitadas a [-1,1], MAE inferior à baseline zero e valor maior no estado próximo que no distante.

## Interpretação permitida

Se aprovado, conclui-se apenas que o Critic aprende valores nas trajetórias prescritas e nessa distribuição. Não demonstra generalização fora da distribuição, aprendizagem comportamental, eficácia do Actor ou benefício de plasticidade. O passo seguinte será observar o Critic durante episódios do Actor congelado, sem influenciar a política nem alterar sinapses.

## Histórico de execução

A primeira tentativa em 2026-12-01 falhou em `compileTestKotlin` devido à resolução ambígua de duas chamadas a `assertTrue` com trailing lambda. O teste foi corrigido para usar mensagem explícita como segundo argumento (commit f3c860f). Ainda não há métricas experimentais; executar novamente após atualizar o branch.
