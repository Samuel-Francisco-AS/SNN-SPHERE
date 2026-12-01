# ADR-0045 — Experimento controlado de aprendizagem de valor TD(0)

- Estado: Implementado; execução local pendente
- Data: 2026-12-01

## Contexto

O `SensorimotorTdCritic` passou nos sete testes unitários focais e na suíte completa de `:core:domain:test`. Isso valida a implementação algébrica básica, mas não demonstra que a aproximação linear aprende uma função de valor útil ao longo de sequências de transições.

Antes de conectar o Critic ao Actor ou à rede neural, é necessário medir erro de previsão em trajetórias com retornos conhecidos.

## Decisão

Adicionar `SensorimotorTdCriticExperimentTest` em `:core:domain` como experimento determinístico de valor:

- Quatro trajetórias direcionais fixas: RIGHT, LEFT, DOWN e UP.
- Cada trajetória contém 11 estados sensório-motores, com erro relativo ao alvo decrescendo de 0,9 para 0,1 e velocidade normalizada constante de 0,3 alinhada ao alvo.
- Recompensa por progresso proporcional à redução da distância e recompensa terminal de sucesso 0,9.
- Treinamento online por 120 episódios por direção, com alpha 0,05 e gamma 0,95.
- Avaliação posterior nos estados das mesmas trajetórias, comparando V(s) com retorno descontado Monte Carlo calculado da sequência completa.
- Baseline de comparação: estimador nulo V(s)=0.
- CSV detalhado em `core/domain/build/reports/experiments/sensorimotor-td-critic.csv`.

## Métricas e critérios

O experimento registra por direção e passo: distância, retorno Monte Carlo, valor previsto e erro absoluto. Também imprime MAE do Critic, MAE da baseline zero e valores previstos em estados distante/próximo do alvo.

Gate mínimo:
1. todas as previsões devem ser finitas e limitadas a [-1,1];
2. MAE do Critic deve ficar abaixo da baseline zero;
3. o valor previsto no estado próximo deve superar o valor no estado distante.

A aprovação demonstra aprendizagem de valor no protocolo sintético controlado, não aprendizagem comportamental da SNN nem sucesso do Actor no Target Reaching.

## Limites e próxima etapa

As trajetórias são prescritas e não são produzidas pelo Actor competitivo nem pela SNN. O experimento isola o Critic e sua regra TD, reduzindo confusão causal. Não mede generalização para trajetórias fora da distribuição, nem impacto de valores na seleção de ações.

Se o gate passar, a próxima intervenção será um experimento de integração observacional com Actor congelado: executar a política existente sem atualizações e registrar previsões/erros TD ao longo dos episódios reais, sem alterar ações ou pesos sinápticos. Só depois avaliar integração de elegibilidade e plasticidade em decisão separada. Se falhar, corrigir a representação/algoritmo com base no CSV, sem varredura ampla.

STDP, modulação por recompensa, homeostase e runtime Android permanecem desligados.

## Histórico de implementação

A primeira tentativa de execução em 2026-12-01 falhou em `compileTestKotlin`: duas chamadas a `assertTrue` usavam trailing lambda incompatível com a resolução das sobrecargas disponíveis no projeto. Ambas foram alteradas para a forma explícita `assertTrue(condition, message)` no commit f3c860f. A execução após a correção está pendente.
