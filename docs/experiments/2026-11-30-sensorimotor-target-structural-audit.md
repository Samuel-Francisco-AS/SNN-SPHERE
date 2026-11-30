# Auditoria estrutural dos alvos sensoriais — 2026-11-30

## Objetivo

Esta é a segunda e última rodada de reconhecimento estrutural da integração sensório-motora atual. O teste complementa a auditoria estrutural geral e a bateria causal pareada, sem alterar topologia, parâmetros, código de execução do aplicativo ou estado de plasticidade.

A auditoria responde a quatro perguntas:

1. Qual é a composição excitatória/inibitória dos neurônios efetivamente recrutados pelo encoder espacial, considerando os prefixos de 1 a 8 neurônios por canal?
2. Qual é a conectividade direta excitatória/inibitória desses alvos para cada população motora?
3. Quais populações aparecem como primeiro intermediário em caminhos dirigidos de dois e três saltos até neurônios motores?
4. Como a distribuição de graus de entrada excitatórios/inibitórios varia entre os neurônios de cada população motora e entre as sementes?

## Reprodução

Na branch `feat/neural-plasticity-learning`:

```bash
./gradlew :core:neural:test --tests dev.snnsphere.neural.SensorimotorTargetStructuralAuditTest
```

O teste usa as mesmas 30 sementes (91201–91230), a rede de 500 neurônios e o perfil `COMBINED_DAMPING` usados na investigação causal. A geração é determinística por semente e não avança a simulação: inspeciona apenas a topologia imutável produzida pela fábrica.

## Coortes instrumentadas

- `ENCODER_<CANAL>_PREFIX_<N>`: para cada um dos 12 canais espaciais, mede os primeiros N neurônios da população, para N de 1 a 8. Isso reproduz a regra de recrutamento por prefixo de `SpatialPerceptionEncoder`.
- `POSITION_LEFT`: os oito neurônios do primeiro canal, conforme o experimento causal.
- `POSITION_RIGHT`: os oito neurônios do segundo canal, conforme o experimento causal.
- `NON_DIRECTIONAL_EXACT_INDEX_STRIDE_12`: os oito alvos exatos selecionados pelo protocolo causal, nos índices `0, 12, 24, 36, 48, 60, 72, 84` da lista sensorial ordenada.

**Correção importante de interpretação:** a condição `NON_DIRECTIONAL` não seleciona um neurônio de cada um dos 12 canais. Como os canais são blocos contíguos de oito neurônios, o passo de índice 12 seleciona células dos canais 0, 1, 3, 4, 6, 7, 9 e 10. O CSV de coortes registra essa composição em `target_channel_mix`, além da polaridade exata dos alvos.

## Arquivos CSV gerados

Os três arquivos são escritos em `core/neural/build/reports/experiments/`:

- `sensorimotor-target-structural-audit.csv`: uma linha por semente, coorte e população motora. Registra polaridade dos alvos, mistura de canais, sinapses diretas por tipo, soma de pesos assinados e número de neurônios motores alcançáveis em um salto.
- `sensorimotor-target-path-audit.csv`: endpoints motores únicos alcançáveis em exatamente dois ou três saltos, agrupados pela população do primeiro neurônio intermediário. Um endpoint pode aparecer em mais de uma categoria quando há caminhos distintos.
- `sensorimotor-motor-input-asymmetry.csv`: distribuição, por semente e população motora, dos graus de entrada excitatórios, inibitórios e totais, além da soma de pesos assinados por neurônio.

## Limites de interpretação

- Contagem de sinapses e soma de pesos assinados são propriedades estruturais. Não representam corrente efetivamente entregue durante a simulação.
- A soma assinada supõe, apenas como referência estrutural, que todos os alvos relevantes disparem; não considera atividade pré-sináptica, atraso, decaimento, estado de membrana ou coincidência temporal.
- Alcance em dois ou três saltos não demonstra transmissão funcional, preservação de identidade sensorial ou influência causal sobre o decoder.
- Os endpoints de caminhos por população intermediária podem se sobrepor; as categorias não devem ser somadas como se fossem conjuntos disjuntos.
- As 30 sementes são unidades independentes de replicação da topologia. Neurônios, sinapses, canais e populações dentro de uma mesma semente são medidas aninhadas, não réplicas independentes.
- A auditoria não ativa STDP, homeostase ou modulação por recompensa e não modifica a configuração Android.

## Próxima etapa após esta auditoria

Depois de executar e consolidar estes resultados junto às evidências anteriores, a investigação exploratória será encerrada. A análise integrada foi concluída em `2026-11-30-integrated-sensorimotor-analysis-and-implementation-proposal.md`. A trilha adotada pelo mantenedor está formalizada em ADR-0026; a investigação exploratória foi encerrada.


## Resultados consolidados — 2026-11-30

O mantenedor executou o teste focal e confirmou `BUILD SUCCESSFUL`. Os três CSVs foram publicados em `docs/experiments/data/sensorimotor-target-structural-audit/`.

- O relatório principal contém 11.880 linhas de coorte: 30 seeds × 99 coortes × quatro populações motoras.
- Considerando os 12 canais com prefixo de oito células (1.440 combinações canal/seed/população motora), a composição média dos alvos foi de 5,59 excitatórios e 2,41 inibitórios.
- A conectividade direta média foi de 33,82 sinapses excitatórias e 29,06 inibitórias por combinação. A soma estrutural assinada média foi −24,31 nA; 72,85% dos registros foram negativos.
- Para as coortes causais POSITION_LEFT e POSITION_RIGHT, a soma estrutural assinada média foi negativa em todas as quatro populações motoras. As diferenças pareadas RIGHT−LEFT por população apresentaram intervalos amplos que incluíram zero.
- A alcançabilidade direta média ficou em torno de 48 dos 101 neurônios por população motora. Caminhos de dois saltos cujo primeiro intermediário já era motor alcançaram cerca de 98–99 endpoints motores; caminhos cujo primeiro intermediário era sensorial alcançaram aproximadamente 25–30. Isso mostra alcance estrutural e recorrência disseminada, não transmissão funcional nem uma camada associativa dedicada.
- As quatro populações motoras tiveram graus médios de entrada total muito próximos (aproximadamente 38,8–39,0), sem assimetria média clara entre LEFT/RIGHT/UP/DOWN. A dispersão entre neurônios individuais permaneceu relevante.

**Limite:** soma de pesos e contagens de caminhos são propriedades estruturais, não corrente entregue ou resposta causal. Os endpoints podem se sobrepor entre categorias e entre caminhos diferentes; não devem ser somados.

A combinação destas evidências com o teste causal e a observação Android fundamentou a ADR-0026. O próximo trabalho deixou de ser reconhecimento estrutural e passou a ser implementação de papéis explícitos, readout motor tipado e, em seguida, rotas associativas seletivas.
