# ADR-0046 — Integração observacional do Critic TD com Actor congelado

- Estado: Etapa observacional histórica; substituída para integração de produção pelo ADR-0047
- Data: 2026-12-01

## Contexto

O Critic TD(0) passou nos testes unitários e no experimento controlado de trajetórias prescritas. O próximo gate é verificar seu comportamento sobre transições reais produzidas pelo Actor competitivo no Target Reaching, sem permitir que valores ou atualizações do Critic influenciem a política.

## Decisão

Adicionar SensorimotorTdCriticActorObservationExperimentTest em :core:neural como experimento observacional:

- Reutilizar a política COMPETITIVE_VELOCITY congelada, o encoder de oito canais, a topologia V2 e os quatro pares de início/alvo já usados no benchmark do Actor.
- Executar quatro seeds × quatro direções, com drive espontâneo zero e sem STDP, modulação por recompensa ou homeostase.
- Manter um Critic TD(0) separado por seed, atualizado online com as recompensas reais de TargetReachingStep.
- Normalizar erro relativo ao alvo pelo intervalo espacial útil do habitat (0,59) e velocidade pelo limite do atuador (0,42), ambos limitados a [-1,1].
- Fazer o Actor selecionar e aplicar a ação antes de qualquer chamada ao Critic. O Critic não é argumento do encoder, decoder, motor, rede ou ambiente.
- Capturar os pesos sinápticos antes e depois de cada episódio e exigir igualdade exata.
- Registrar por transição estado resumido (distância), recompensa, V(s), V(s'), alvo TD, erro TD, terminalidade e retorno descontado Monte Carlo; registrar também sucesso, distância final, caminho, ações/neutros e erro TD médio por episódio.

Arquivos de saída:
- core/neural/build/reports/experiments/sensorimotor-td-critic-actor-observation.csv
- core/neural/build/reports/experiments/sensorimotor-td-critic-actor-observation-episodes.csv

## Critérios de interpretação

O teste deve compilar, executar as 16 condições, produzir métricas finitas e demonstrar invariância dos pesos sinápticos em cada episódio. A estimativa de valor será analisada contra retornos descontados dos próprios episódios, mas não há threshold de precisão pré-definido: esta etapa mede comportamento do Critic em dados endógenos, não deve ser artificialmente aprovada por ajuste de parâmetros.

O fato de o Critic ser chamado somente após a escolha e aplicação da ação evita um caminho de influência causal sobre o Actor nesta implementação. A igualdade de pesos confirma que a rede permanece sem plasticidade durante a observação. O experimento não constitui comparação pareada de trajetórias com e sem Critic e não deve alegar prova estatística de equivalência de ações.

## Limites e próxima etapa

Um resultado positivo mostra que o Critic pode acompanhar transições reais e produzir estimativas/erros TD sem modificar a rede ou a política. Não demonstra que o Critic melhora o Actor, que a política aprende, nem que a estimativa generaliza para outras tarefas/seeds. Não habilitar plasticidade ou modulação por recompensa nesta etapa.

Após analisar os CSVs, decidir separadamente se existe evidência suficiente para um experimento de elegibilidade/plasticidade. STDP, recompensa moduladora, homeostase e runtime Android permanecem desligados.

## Histórico

Implementado em 2026-12-01. A execução local pelo mantenedor ainda está pendente.


## Atualização de direção — 2026-12-01

A etapa observacional foi encerrada como gate obrigatório. Seus resultados e limites permanecem como evidência histórica, mas a integração Android ponta a ponta passa a ser conduzida pelo ADR-0047. A decisão não afirma que o Critic melhora o comportamento; permite integrar e medir o sistema completo no Runtime real.
