# ADR-0021 — Experimento automatizado de drive espontâneo e recorrência

- Estado: Aceito
- Data: 2026-11-30
- Decisores: mantenedores do SNN-SPHERE

## Contexto

As nove amostras do Moto G06 registradas no experimento [saturação sensório-motora](../experiments/2026-11-30-spatial-sensorimotor-saturation.md) mostraram atividade sensorial basal antes de estímulos espaciais e taxas motoras próximas do teto refratário. A coleta manual no painel DEBUG é trabalhosa e não permite isolar drive espontâneo e propagação recorrente.

## Decisão

Criar um experimento determinístico Kotlin/JVM em SpontaneousRecurrentActivityExperimentTest, usando a factory existente, 500 neurônios, seed de topologia fixa e janelas de 1.000 passos (1 s simulado). O teste compara quatro condições:

1. Topologia recorrente com drive espontâneo atual de 2 Hz por neurônio.
2. Mesma topologia e seed com drive reduzido para 0,5 Hz.
3. Mesma topologia e seed sem drive espontâneo (0 Hz).
4. Controle sem sinapses recorrentes (probabilidade 0), mantendo drive espontâneo de 2 Hz.

A quarta condição isola a atividade produzida pelo drive externo na ausência de recorrência. A terceira mede se a rede, partindo do repouso e sem drive inicial, sustenta atividade por si só; silêncio nessa condição não prova que a recorrência não amplifica atividade quando iniciada.

Por janela, o teste calcula spikes totais e separados por classe excitatória/inibitória, taxa média da população e taxas excitatória/inibitória, fração de neurônios ativos, fração de neurônios com taxa individual igual ou superior a 90% do teto teórico e maior taxa individual observada.

O teto nominal é calculado a partir do passo temporal e período refratário: 1000 / (deltaTimeMs + refractoryPeriodMs). A bateria escreve automaticamente build/reports/experiments/spontaneous-recurrent-activity.csv no diretório de trabalho do projeto Gradle e imprime o caminho absoluto e resumos por cenário no output do teste.

## Consequências

- A coleta e agregação deixam de depender de observação/transcrição manual do painel Android.
- Seeds e parâmetros iguais tornam a comparação repetível.
- O cenário sem drive espontâneo começa com neurônios em repouso; por isso, ausência de spikes não exclui amplificação recorrente de uma atividade iniciada por outro estímulo.
- O cenário sem recorrência é um controle de drive, não uma rede equivalente em conectividade.
- O experimento mede taxas populacionais por classe, não causalidade sináptica individual, dinâmica sensorial específica, comportamento motor ou desempenho do Moto G06.
- A bateria não altera parâmetros do runtime Android, a corrente sensorial de 32 nA, o decoder ou a política motora.

## Validação

A implementação foi adicionada à branch feat/neural-plasticity-learning. Execução Gradle, inspeção do CSV gerado e interpretação dos resultados permanecem pendentes de execução pelo mantenedor no Fedora 44. Nenhum resultado numérico desta bateria é afirmado nesta decisão.