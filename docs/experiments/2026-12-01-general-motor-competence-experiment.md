# Experimento 3/5 — competência motora geral sem preferência espacial

- Data: 2026-12-01
- Branch: `feat/neural-plasticity-learning`
- Estado inicial: protocolo e harness publicados; execução local pendente
- Experimentos concluídos antes deste: 2/5
- Limite: teto absoluto de cinco experimentos adicionais; não abrir varreduras fora do orçamento

## Decisão estratégica que fundamenta o ensaio

A Sphere deve chegar ao Runtime com competências gerais e básicas, mas sem preferências espaciais ou comportamentais pré-definidas. A competência de locomoção pode ser adquirida antes da convivência; valores, preferências e hábitos devem emergir da experiência individual com o usuário.

O exemplo orientador para a etapa posterior de aprendizagem é a associação de valor a regiões: Beacons positivas recorrentes na região superior e Beacons negativas na inferior devem ensinar uma preferência pela região superior, que deverá persistir na ausência das Beacons e poder ser revista quando as contingências forem invertidas.

Princípio adotado: **a Sphere deve saber agir, mas não deve chegar sabendo o que desejar.**

## Pergunta experimental

É possível estabelecer uma competência motora geral — locomoção contínua, controle de velocidade/direção e exploração do espaço disponível — sem introduzir preferência por uma região ou direção específica?

## Protocolo

O teste `GeneralMotorCompetenceExperimentTest` avalia um controlador motor de baixo nível, independente de Android, Compose e Runtime:

- O atuador é o `SphereMotor` existente.
- Um controlador de velocidade/heading fornece comandos limitados ao atuador.
- A direção inicial é sorteada por seed; o heading realiza um passeio aleatório correlacionado, com pequenas mudanças a cada 1,5 s.
- Próximo às bordas, o heading é refletido para o interior; não há alvo espacial, recompensa, Beacon, mapa de valor ou destino.
- O corpo inicia no centro e cada seed é avaliada por 120 s simulados, com passo de 20 ms.
- Oito seeds independentes (98401–98408) são utilizadas.
- Um controle neutro adicional verifica que o atuador não se desloca sem comandos.

O controlador é deliberadamente uma competência motora inicial pré-configurada. Não é um resultado de aprendizagem, não é uma política Actor-Critic treinada e não usa atividade da SNN. O experimento testa se uma base de controle geral é viável antes de decidir como incorporá-la ou destilá-la em mecanismos neurais.

## Métricas e critérios pré-especificados

Cada seed registra:

- comprimento total da trajetória e velocidade média;
- fração do tempo acima do limiar de movimento;
- cobertura de uma grade espacial 4×4;
- fração do tempo próxima às bordas;
- ocupação dos quatro quadrantes;
- distribuição do movimento em oito setores direcionais;
- posição final e amostras temporais da trajetória.

Critérios mínimos por seed:

- trajetória ≥ 15 unidades normalizadas em 120 s;
- movimento ativo em ≥ 95% dos passos;
- velocidade média entre 0,12 e 0,32 unidades/s;
- visita a pelo menos 12 das 16 células espaciais;
- tempo em zona de borda ≤ 45%;
- ocupação de cada quadrante entre 10% e 45%;
- ocupação de cada setor direcional entre 4% e 28%.

O controle neutro deve permanecer exatamente na posição inicial e com velocidade zero.

Os limites espaciais e direcionais procuram detectar preferências artificiais grosseiras; não provam uniformidade estatística perfeita. A amostra de oito seeds é uma validação inicial de engenharia, não uma caracterização populacional definitiva.

## Relatórios

- `general-motor-competence-summary.csv`: uma linha por seed, com métricas agregadas.
- `general-motor-competence-trajectory.csv`: posição, velocidade e heading amostrados a cada dez passos.

Saída local:
`core/neural/build/reports/experiments/`

## Execução

```bash
git pull --ff-only origin feat/neural-plasticity-learning

./gradlew :core:neural:test \
  --tests dev.snnsphere.neural.GeneralMotorCompetenceExperimentTest

cat core/neural/build/reports/experiments/general-motor-competence-summary.csv
```

## Limites interpretativos e decisões posteriores

Um resultado positivo demonstrará que o atuador existente pode sustentar exploração geral sob um controlador pré-configurado, sem alvo ou preferência espacial explícita. Não demonstrará que a SNN controla a locomoção, que a competência foi aprendida por plasticidade, nem que a Sphere já consegue aprender valores a partir das Beacons.

Um resultado negativo exigirá rever o controlador, os limites físicos do atuador ou o modelo de movimento antes de qualquer ensaio de preferência espacial. Não será corrigido por introduzir um destino ou uma recompensa espacial, pois isso contaminaria a pergunta deste experimento.

O experimento 4/5 deverá partir de uma base motora funcional e avaliar aprendizagem de preferência por recompensa: aquisição de valor espacial por Beacons positivas/negativas, retirada dos estímulos e teste de retenção sem Beacon. O experimento 5/5 ficará reservado para reversão/adaptação e persistência entre sessões, conforme suficiência das evidências.

Nenhuma alteração do Runtime Android é autorizada por este ensaio.


## Resultado experimental — execução confirmada (2026-12-01)

O mantenedor executou o teste focal e confirmou `BUILD SUCCESSFUL`. Os oito seeds (98401–98408) passaram individualmente por todos os critérios pré-especificados.

Resumo observado:
- Comprimento de trajetória: 20,0326–20,2618 unidades (critério ≥15).
- Velocidade média: 0,16694–0,16885 unidades/s (critério 0,12–0,32).
- Fração do tempo em movimento: 99,33%–99,87% (critério ≥95%).
- Cobertura: 16/16 células em todos os seeds (critério ≥12/16).
- Fração em zona de borda: 2,77%–4,45% (limite ≤45%).
- Ocupação por quadrante: 18,18%–30,22% (faixa permitida 10%–45%).
- Ocupação por setor direcional: todos os setores entre 7,04% e 20,21% (faixa permitida 4%–28%).
- O teste também executou o controle neutro, que exige posição inicial e velocidade invariantes.

**Conclusão:** o controlador pré-configurado conseguiu produzir locomoção sustentada e exploração espacial ampla no `SphereMotor`, sem preferência espacial/direcional grosseira detectável pelas métricas estabelecidas. O resultado foi consistente nas oito seeds e superou os limites com margem considerável.

**Limite interpretativo:** esta é evidência de viabilidade de uma competência motora geral fornecida por um controlador externo/preconfigurado. Não é evidência de que a SNN controla o movimento, de aprendizagem motora por plasticidade, nem de aprendizagem de preferências. O controlador usa heading aleatório correlacionado e reflexão junto às bordas; portanto, a ausência de viés é relativa a esse protocolo e às métricas, não uma demonstração matemática de uniformidade ou ausência de toda preferência temporal.

Relatórios locais gerados:
- `core/neural/build/reports/experiments/general-motor-competence-summary.csv`
- `core/neural/build/reports/experiments/general-motor-competence-trajectory.csv`

O resumo por seed foi fornecido na conversa e analisado. O CSV temporal completo ainda não foi anexado/versionado, portanto a auditoria atual não inspecionou métricas temporais adicionais além do agregado. Para manter rastreabilidade integral, o próximo passo documental recomendado é versionar ambos os relatórios, preferencialmente comprimindo o CSV temporal se necessário.

**Decisão:** experimento 3/5 concluído com resultado positivo dentro do escopo. A base motora é viável como competência inicial sem preferência espacial explícita. Não promover automaticamente este controlador ao Runtime nem declarar integração neural. O experimento 4/5 poderá avançar para aquisição de preferência espacial por Beacons positivas/negativas, usando essa competência como baseline motora. A retirada das Beacons deverá ser parte do protocolo para testar se o valor aprendido orienta comportamento na ausência do estímulo. O experimento 5/5 permanece reservado para reversão/adaptação e retenção entre sessões.

Nenhuma alteração de produção ou integração Android foi autorizada.
