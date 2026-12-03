# Resultados — política sensório-motora Actor (2026-12-01)

## Protocolo

O mantenedor executou os testes focais de `:core:domain` para `SensorimotorStateEncoderTest` e `CompetitiveMotorDecoderTest`, ambos com `BUILD SUCCESSFUL`, e o experimento `SensorimotorActorPolicyExperimentTest`, também com `BUILD SUCCESSFUL`.

O CSV `sensorimotor-actor-policy.csv` contém 32 episódios: quatro seeds (93101, 93103, 93105, 93106), quatro direções cardinais e duas políticas pareadas. V2 foi usada nas duas condições, sem plasticidade, drive espontâneo ou alteração do atuador/horizonte. Cada episódio teve horizonte máximo de 10.000 passos.

## Resultados agregados

| Métrica | LEGACY_OPPONENT | COMPETITIVE_VELOCITY |
| --- | ---: | ---: |
| Sucessos | 2/16 (12,5%) | 5/16 (31,25%) |
| Distância final média | 0,13833 | 0,11821 |
| Passos médios | 9.577 | 8.135 |
| Spikes motores médios | 1.124,25 | 1.012,81 |

Na comparação pareada por seed/direção:
- Competitive obteve três sucessos adicionais e não perdeu nenhum dos dois sucessos da baseline (11 falhas em ambas; três falhas da baseline passaram a sucesso).
- A distância final foi menor em 12/16 pares e maior em 4/16; diferença média competitive − legacy = −0,02012.
- O tempo até o término/horizonte foi menor em cinco pares e maior em onze; a média agregada é influenciada por episódios que atingiram o limite de 10.000 passos. Portanto, passos não devem ser interpretados isoladamente como velocidade de convergência.
- Competitive selecionou ação em média 8.451,94 passos por episódio e permaneceu neutro em média 1.548,06 passos. O decoder legado não expõe seleções discretas equivalentes, portanto esses contadores não são comparáveis entre políticas.
- A média de spikes motores foi menor na política competitiva, apesar do aumento de sucessos; não há sinal agregado de atividade motora excessiva.

## Interpretação e limites

O resultado sustenta uma melhoria comportamental inicial do readout competitivo: mais sucessos, menor distância média e melhora de distância em 12/16 cenários pareados. O fato de haver três conversões falha→sucesso e nenhuma regressão sucesso→falha é encorajador.

A evidência ainda é limitada a quatro seeds e 16 tarefas pareadas. O sucesso permanece baixo (31,25%), com dependência de seed/direção; seed 93101 não teve sucesso em nenhuma direção. O Actor é uma política determinística sem aprendizagem sináptica: o resultado valida a interface de estado/ação/readout, não aprendizagem emergente. O comprimento do caminho e os passos devem ser interpretados junto à taxa de sucesso e à distância final, pois episódios bem-sucedidos terminam ao cruzar a região-alvo e os demais atingem o horizonte.

## Decisão

1. Aceitar `CompetitiveMotorDecoder` + `SensorimotorStateEncoder` como baseline experimental do Actor e congelar a implementação nesta etapa.
2. Não fazer nova varredura ou rodada investigativa do Actor com estes dados.
3. Avançar para o Critic de valor/erro temporal (TD), mantendo Actor e ambiente fixos para isolar a contribuição do Critic.
4. O Critic deverá primeiro ser validado em testes controlados de estimativa de valor/TD, antes de integrar qualquer atualização sináptica do Actor.
5. Permanecem desligados STDP, modulação por recompensa, homeostase e integração no runtime Android.

## Evidência reproduzível

Relatório gerado localmente pelo teste:
`core/neural/build/reports/experiments/sensorimotor-actor-policy.csv`

Comandos executados pelo mantenedor:
```bash
./gradlew :core:domain:test \
  --tests dev.snnsphere.domain.SensorimotorStateEncoderTest \
  --tests dev.snnsphere.domain.CompetitiveMotorDecoderTest

./gradlew :core:neural:test \
  --tests dev.snnsphere.neural.SensorimotorActorPolicyExperimentTest
```

Ambos os comandos terminaram com `BUILD SUCCESSFUL`. O CSV deve ser arquivado em `docs/experiments/data/sensorimotor-actor-policy/` quando for adicionado ao repositório.
