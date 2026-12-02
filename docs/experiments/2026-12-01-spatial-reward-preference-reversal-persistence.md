# Experimento 5/5 — reversão da preferência espacial e persistência entre sessões

- Data: 2026-12-01
- Branch: feat/neural-plasticity-learning
- Estado: protocolo e harness publicados; execução local pendente
- Experimentos concluídos: 4/5 (experimento 4/5 positivo)
- Limite: teto absoluto de cinco experimentos adicionais; este é o último experimento do plano

## Pergunta

Depois de aprender que a região superior é melhor, a Sphere mantém essa preferência após encerrar uma sessão e restaurar sua memória a partir de disco? Quando as contingências mudam — região inferior positiva e superior negativa — ela consegue atualizar a preferência? E essa nova preferência também sobrevive a outro encerramento/restauro?

O ensaio testa três propriedades separadas:
1. **Retenção inicial entre sessões:** a preferência superior deve persistir após serialização em arquivo e restauração em uma instância nova do mapa.
2. **Reversão/adaptação:** após inverter as consequências, o mapa treinável deve passar a preferir a região inferior.
3. **Retenção após reversão:** a nova preferência inferior deve sobreviver a uma segunda serialização/restauração e continuar orientando o movimento sem Beacons.

## Relação com o experimento 4/5

O experimento 4/5 demonstrou aquisição de valor espacial por TD(0) e expressão de preferência durante uma prova sem Beacons na mesma execução. O presente ensaio reutiliza a mesma grade 6×6, o mesmo SphereMotor, o mesmo controlador exploratório e os mesmos parâmetros de aprendizagem. A mudança central é introduzir fronteiras explícitas entre sessões e inverter as contingências depois de verificar a retenção inicial.

## Protocolo

O teste SpatialRewardPreferenceReversalPersistenceExperimentTest usa oito seeds (98601–98608) e duas condições pareadas:

- TRAINABLE_REVERSAL: aprende a contingência inicial e continua atualizando o mapa após a inversão.
- FROZEN_DURING_REVERSAL: aprende a contingência inicial, mas congela o mapa durante a inversão. Recebe a mesma exposição ambiental, servindo como controle de retenção da preferência antiga e de deriva não dependente de aprendizagem.

Cada seed/condição percorre quatro sessões lógicas, com instâncias novas de mapa e corpo nos pontos de restauração:

**Sessão A — aquisição inicial (120 s simulados):**
- Beacon positiva na região superior (0,50; 0,30), recompensa +1.
- Beacon negativa na região inferior (0,50; 0,70), recompensa −1.
- Exploração sem destino; mapa espacial 6×6 aprende por TD(0).

**Fronteira A→B — persistência em disco:**
- Serializa a grade em arquivo versionado.
- Descarta o objeto de mapa anterior.
- Cria uma instância nova e restaura os 36 valores do arquivo.
- Exige igualdade exata dos valores antes/depois da restauração.

**Sessão B — retenção inicial (40 s simulados):**
- Corpo reinicializado no centro.
- Nenhuma Beacon ou recompensa está presente.
- O controlador externo expressa a preferência orbitando a célula de maior valor.
- Mede ocupação superior/inferior, Y médio, trajetória e movimento.

**Sessão C — reversão (120 s simulados):**
- Novo corpo e novo mapa restaurado do snapshot inicial.
- As contingências são invertidas: Beacon superior passa a −1 e Beacon inferior a +1.
- A condição treinável atualiza o mapa; o controle congelado recebe as mesmas experiências, mas não atualiza.

**Fronteira C→D — segunda persistência em disco:**
- Serializa o mapa após a fase de reversão.
- Restaura em outra instância nova e exige igualdade exata dos 36 valores.

**Sessão D — retenção da preferência revisada (40 s simulados):**
- Corpo reinicializado; Beacons e recompensas ausentes.
- O controlador externo expressa a célula de maior valor restaurada.
- Mede se a preferência inferior (treinável) ou superior (controle congelado) persiste.

A exploração nas fases de aquisição/reversão usa trajetórias determinísticas pareadas por seed entre as duas condições. A exposição inicial é igual; a exposição de reversão também é igual. O controlador de prova não recebe coordenadas fixas superior/inferior: recebe somente a célula de maior valor do mapa restaurado.

## Critérios pré-especificados

Todos os oito seeds devem passar individualmente.

**Aquisição e persistência inicial, nas duas condições:**
- pelo menos 20 eventos positivos e 20 negativos;
- valor médio superior excede o inferior por pelo menos 0,03;
- célula de maior valor na metade superior e valor máximo >0,05;
- restauração do snapshot inicial preserva exatamente os 36 valores;
- ocupação superior na prova sem Beacon ≥70%;
- diferença superior−inferior >40 pontos percentuais;
- movimento ativo ≥50%.

**Reversão, condição TRAINABLE_REVERSAL:**
- pelo menos 20 eventos positivos e 20 negativos sob as contingências invertidas;
- valor médio inferior excede o superior por pelo menos 0,03;
- célula máxima na metade inferior e valor máximo >0,05;
- mapa difere do snapshot anterior à reversão;
- restauração do snapshot final preserva exatamente os 36 valores;
- ocupação inferior na prova final sem Beacon ≥70%;
- diferença inferior−superior >40 pontos percentuais;
- Y médio >0,58 e movimento ativo ≥50%.

**Controle FROZEN_DURING_REVERSAL:**
- mapa permanece exatamente igual ao mapa adquirido inicialmente;
- valor máximo continua na metade superior;
- ocupação superior na prova final ≥70%, com diferença superior−inferior >40 pontos percentuais.

O controle congelado é importante: se ambos os braços mudassem de região, não poderíamos atribuir a reversão à atualização do mapa. Se o braço treinável mudar e o congelado preservar a preferência antiga, teremos evidência de adaptação dependente da atualização, e não apenas exposição ou deriva do controlador.

## Relatórios

- spatial-reward-reversal-persistence-summary.csv: métricas por seed/condição.
- spatial-reward-reversal-persistence-maps.csv: grades após aquisição inicial e após reversão.
- spatial-reward-reversal-persistence-trajectory.csv: trajetória amostrada a cada dez passos nas quatro fases.
- Diretório spatial-reward-reversal-persistence-snapshots/: snapshots versionados usados nos ciclos reais de gravação/leitura em disco.

Diretório local: core/neural/build/reports/experiments/.

## Execução

```bash
git pull --ff-only origin feat/neural-plasticity-learning

./gradlew :core:neural:test \
  --tests dev.snnsphere.neural.SpatialRewardPreferenceReversalPersistenceExperimentTest

cat core/neural/build/reports/experiments/spatial-reward-reversal-persistence-summary.csv
```

## Limites interpretativos

Este continua sendo um benchmark externo de aprendizagem por reforço tabular. O mapa TD(0) é o mecanismo que aprende e o controlador externo usa a célula de maior valor para expressar a preferência. Não demonstra que a SNN aprendeu valores, que atividade neural controla a locomoção, que houve plasticidade sináptica ou que o Actor-Critic atual foi corrigido.

A serialização/restauração em arquivo testa persistência de um snapshot experimental do mapa e a igualdade dos dados restaurados em objetos novos. Não testa o formato de checkpoint de produção, CriticStateFileStore, o ciclo Android stop/restart, migração de versões ou recuperação após falha do processo. Não autoriza promover este mapa/controlador ao Runtime.

Um resultado positivo completará a validação comportamental externa das três propriedades: aquisição, retenção entre sessões e reversão com nova retenção. Um resultado negativo deverá ser interpretado pela fase/critério que falhou; não haverá sexto experimento nesta rodada. Depois da análise, consolidaremos as evidências e formularemos no máximo uma ou duas hipóteses para validação futura no Runtime, sem integração automática.

Nenhuma alteração de produção ou integração Android é autorizada por este ensaio.
