# Observação do Critic TD(0) em episódios do Actor

**Data:** 2026-12-01  
**Estado:** implementação publicada; execução local pendente  
**ADR:** [0046](../adr/0046-observational-td-critic-actor-integration.md)

## Objetivo

Observar o Critic TD(0) em transições reais do Target Reaching produzidas pelo Actor competitivo congelado, sem permitir que o Critic influencie ações, dinâmica ou pesos sinápticos.

## Protocolo

- Quatro seeds × quatro direções, reutilizando os casos do benchmark do Actor.
- Topologia Sphere-500 V2, drive espontâneo zero, sem STDP, recompensa moduladora ou homeostase.
- Encoder sensório-motor e CompetitiveMotorDecoder congelados.
- Um Critic TD(0) por seed, atualizado online com a recompensa real de cada transição.
- Erro ao alvo normalizado pelo intervalo útil 0,59; velocidade normalizada pelo limite 0,42.
- O Actor escolhe e aplica a ação primeiro. A atualização TD acontece somente após a transição do ambiente.
- Snapshot dos pesos sinápticos antes/depois de cada episódio, com igualdade exata como invariável obrigatória.

## Execução

./gradlew :core:neural:test --tests dev.snnsphere.neural.SensorimotorTdCriticActorObservationExperimentTest

## Relatórios

- sensorimotor-td-critic-actor-observation.csv: uma linha por transição, com recompensa, valores, alvo TD, erro TD, terminalidade e retorno descontado.
- sensorimotor-td-critic-actor-observation-episodes.csv: sucesso, passos, distância final, caminho, ações/neutros e erro TD médio por episódio.

Os arquivos serão gerados em core/neural/build/reports/experiments/.

## Interpretação

Esta etapa não exige que o Critic melhore a política. O propósito é verificar se ele acompanha estados/recompensas produzidos pelo Actor real, avaliar valores e erros TD contra os retornos dos episódios e confirmar que a rede permaneceu congelada. A chamada ao Critic ocorre depois da seleção/aplicação da ação, e os pesos são comparados antes/depois de cada episódio.

Não se deve alegar equivalência estatística de ações com e sem Critic: não há execução pareada duplicada. Também não se deve inferir aprendizagem comportamental, benefício de plasticidade ou generalização a partir deste experimento.

## Estado

Implementação publicada; aguarda execução focal no Fedora e análise dos dois CSVs.
