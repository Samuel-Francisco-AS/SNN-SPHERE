# Experimento 4/5 — aquisição de preferência espacial por reforço

- Data: 2026-12-01
- Branch: `feat/neural-plasticity-learning`
- Estado: executado e aprovado nos oito seeds; relatórios preservados no repositório
- Experimentos concluídos: 3/5
- Limite: teto absoluto de cinco experimentos adicionais

## Objetivo

Testar se experiências com uma Beacon positiva na região superior e uma Beacon negativa na região inferior podem produzir uma preferência espacial que continue influenciando o movimento após a retirada completa das Beacons.

O critério principal não é seguir uma Beacon presente. É a diferença comportamental durante uma fase de teste em que não existem Beacons nem recompensas.

## Relação com a decisão estratégica

A Sphere deverá chegar ao Runtime com competência motora geral, mas sem preferência espacial pré-programada. O experimento 3/5 demonstrou que o `SphereMotor` pode sustentar exploração espacial com um controlador de heading aleatório correlacionado. Esta competência será reutilizada como baseline de exploração durante a aquisição.

O experimento atual introduz um mecanismo explícito de aprendizado por reforço tabular (valor espacial TD(0)) como benchmark isolado. A arquitetura final continua em aberto. O objetivo é testar a tarefa comportamental e verificar se recompensa positiva/negativa pode produzir memória espacial e preferência observável. Este harness não afirma que a SNN aprendeu os valores nem que o mecanismo já está pronto para Runtime.

## Protocolo

O teste `SpatialRewardPreferenceAcquisitionExperimentTest` usa:
- Habitat normalizado e `SphereMotor` existente.
- Beacon positiva em (0,50; 0,30) e negativa em (0,50; 0,70), com raio de interação 0,16.
- Exploração motora sem alvo por 120 s simulados (6.000 passos de 20 ms).
- Mapa tabular de valor espacial 6×6, inicialmente zerado, atualizado por TD(0) a partir das recompensas/penalidades recebidas nas regiões de interação.
- Oito seeds (98501–98508).
- Três condições pareadas: `TRAINABLE` (atualiza mapa com reward real), `FROZEN_MAP` (recebe a mesma experiência, mas mapa congelado) e `SHAM_REWARD` (atualiza com reward zero).
- Prova de retenção comportamental imediata por 40 s simulados (2.000 passos) sem Beacons e sem recompensa.

Na fase sem Beacon, se o mapa adquiriu valor suficiente, o controlador motor navega até a célula de maior valor. Nos controles sem valor aprendido, mantém a exploração sem alvo. A preferência é, portanto, derivada do mapa adquirido, não de uma coordenada superior codificada no controlador.

## Métricas

- Número de eventos positivos e negativos encontrados durante aquisição.
- Recompensa total.
- Média de valor das células superiores e inferiores, valor máximo e coordenada da célula preferida.
- Ocupação da metade superior/inferior durante o teste sem Beacon.
- Coordenada Y média, comprimento da trajetória e fração de tempo em movimento.
- Mapa completo e trajetória amostrada a cada dez passos.

## Critérios pré-especificados

Para cada seed da condição treinável:
- pelo menos 20 eventos positivos e 20 negativos;
- valor médio superior excede o inferior em pelo menos 0,03;
- célula de maior valor está na metade superior e valor máximo >0,05;
- ocupação superior no teste sem Beacon ≥70%;
- diferença de ocupação superior-inferior >40 pontos percentuais;
- coordenada Y média no teste <0,42;
- movimento ativo em pelo menos 50% dos passos.

Nos controles congelado e sham:
- mapa permanece exatamente zero;
- ocupação superior <70%, sem uma preferência superior equivalente.

A análise é pareada por seed. Os critérios por seed evitam que uma média positiva esconda falhas individuais.

## Relatórios

- `spatial-reward-preference-summary.csv`
- `spatial-reward-preference-value-maps.csv`
- `spatial-reward-preference-trajectory.csv`

Diretório local:
`core/neural/build/reports/experiments/`

## Execução

```bash
git pull --ff-only origin feat/neural-plasticity-learning

./gradlew :core:neural:test \
  --tests dev.snnsphere.neural.SpatialRewardPreferenceAcquisitionExperimentTest

cat core/neural/build/reports/experiments/spatial-reward-preference-summary.csv
```

## Limitações e interpretação

Este é um benchmark de aprendizagem por reforço com memória espacial tabular externa à SNN. O controlador motor continua pré-configurado. O ensaio não prova plasticidade sináptica, aprendizagem da representação pela SNN, integração do Actor-Critic, persistência em disco ou retenção após reinício. A fase sem Beacon prova retenção dentro da mesma execução por 40 s simulados, não retenção entre sessões.

**Resultado observado (2026-12-01):** BUILD SUCCESSFUL. Todos os oito seeds passaram. Eventos positivos: 1.198–1.455 por seed; negativos: 1.118–1.562. Valor médio superior: 0,5677–0,6310; inferior: −0,6814 a −0,5789. A célula máxima ficou na metade superior em todos os seeds. Na prova sem Beacon, ocupação superior = 100% em todos os seeds; movimento ativo = 99,95%. Nos controles congelado/sham, os mapas permaneceram zerados e a ocupação superior ficou entre 40,5% e 61,95%, abaixo do limiar de 70%.\n\n**Conclusão:** resultado positivo para aquisição espacial e expressão de preferência sem estímulo dentro deste benchmark externo. A política motora foi explicitamente direcionada à célula de maior valor; logo, não se demonstrou descoberta autônoma da rota nem aprendizagem pela SNN. A retenção testada foi de 40 s dentro da mesma execução, não entre sessões. Os relatórios foram preservados no repositório.

O experimento 5/5 está publicado em `2026-12-01-spatial-reward-preference-reversal-persistence.md` e testa reversão, persistência em arquivo e retenção entre sessões. Nenhuma alteração de produção ou Runtime Android é autorizada.
