# ADR-0029 — Validação multivariada da cadeia sensório-associativa-motora

- Estado: Aceito como protocolo experimental; resultados aguardam execução local
- Data: 2026-11-30
- Implementação: etapa 4 da trilha sensório-motora

## Contexto

Os testes estruturais da topologia comprovam as famílias de projeção, mas não demonstram transmissão. O experimento causal anterior media principalmente taxas agregadas e foi construído antes da adoção conjunta do layout explícito, topologia associativa e encoder temporal. Taxas agregadas podem ocultar padrões distribuídos por neurônio.

A etapa 3 corrigiu a perda matemática de velocidades baixas no encoder. É necessário avaliar a cadeia com a implementação de produção, em vez de reconstruir artificialmente conjuntos de alvos.

## Decisão

Adicionar `SensorimotorMultivariateExperimentTest` em `:core:neural`, usando `:core:domain` como dependência somente de teste para invocar o `SpatialPerceptionEncoder` real.

Cada cenário cria uma rede fresca de 500 neurônios com:
- `NetworkDynamicsProfile.COMBINED_DAMPING`;
- `NetworkPopulationLayout.sphere500()`;
- `NetworkTopologyProfile.SPHERE_SENSORIMOTOR_V1`;
- drive espontâneo de 2 Hz por neurônio;
- passo de 1 ms e corrente sensorial fixa de 32 nA.

Para cada uma de 12 seeds pareadas, são executadas cinco condições no centro do habitat:
1. repouso (`velocityX=0`);
2. movimento lento à direita (`+0,006`);
3. movimento lento à esquerda (`−0,006`);
4. movimento rápido à direita (`+0,21`);
5. movimento rápido à esquerda (`−0,21`).

Cada condição tem 250 passos de aquecimento e 400 passos de registro. A cada passo, o encoder de produção recebe o estado e os IDs recrutados são estimulados por um passo. Nenhuma modalidade é mapeada manualmente para uma saída motora.

## Métricas

- amostras/alvos sensoriais recrutados e disparos dos alvos no passo estimulado;
- spikes e taxas por neurônio nas 500 células;
- taxas por população sensorial, associativa total/E/I e cada saída motora;
- balanços RIGHT−LEFT e DOWN−UP;
- taxa populacional, taxa individual máxima e fração de células acima de 450 Hz;
- classificação offline de cinco condições por nearest-centroid, com validação leave-one-seed-out, separada para cada população.

A chance nominal da classificação de cinco classes é 20%. O seed retido não participa da construção dos centroides. O classificador é exclusivamente uma métrica de análise: não integra o runtime nem controla a Sphere.

## Artefatos

- `core/neural/build/reports/experiments/sensorimotor-multivariate-summary.csv`: métricas agregadas por seed/condição e acurácia LOSO por grupo.
- `core/neural/build/reports/experiments/sensorimotor-neuron-activity.csv`: contagem e taxa de cada neurônio por seed/condição.

## Limites e interpretação

- O teste é uma aproximação discreta de 1 ms por amostra; não reproduz o RTF nem a cadência real do serviço Android.
- O drive espontâneo estocástico e o número de seeds limitam a precisão estatística; resultados devem ser lidos como triagem experimental, não como prova definitiva.
- Acurácia acima da chance no sensorial confirma sobretudo que a codificação chega ao primeiro estágio. Evidência mais relevante para transmissão é separação consistente no núcleo associativo e nas saídas motoras, acompanhada de atividade sem saturação.
- A separação entre LEFT/RIGHT na atividade não implica que a rede aprendeu uma política correta de navegação. Não há plasticidade ativa nem recompensa.
- A taxa por neurônio e os CSVs brutos devem ser examinados antes de qualquer ajuste de topologia, pesos, corrente ou dinâmica.

## Consequências

O experimento não altera parâmetros de runtime, topologia, encoder, decoder ou plasticidade. Nenhum mecanismo de aprendizagem será habilitado com base apenas em acurácia classificatória offline.


## Histórico de implementação — 2026-11-30

A primeira compilação local reportada falhou porque algumas referências ainda usavam os nomes anteriores `targetSamples`/`targetSpikes` após a renomeação dos campos de observação. As referências foram corrigidas para `recruitedNeuronSamples`/`targetSpikesOnStimulusSteps` também nas asserções e no CSV. Commit de correção: `948edd13b1f6ce4cb6d86a50c24e6cd7056ac9d4`. A recompilação e a execução do experimento permanecem pendentes; este ajuste não constitui resultado experimental.


## Segunda correção de compilação — 2026-11-30

A compilação seguinte apontou ambiguidade na sobrecarga de `kotlin.test.assertTrue` usada com trailing lambda para a mensagem. A chamada foi alterada para passar explicitamente a condição e a mensagem como argumentos posicionais. Commit: `4ad2fde1d9d262988017e7c51ef1453cf1169dab`. A nova compilação e a execução do protocolo ainda precisam ser confirmadas localmente.
