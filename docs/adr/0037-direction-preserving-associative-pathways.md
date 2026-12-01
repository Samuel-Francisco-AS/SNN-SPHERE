# ADR-0037 — Vias associativas com preservação direcional

- Estado: Implementação publicada; validação experimental pendente
- Data: 2026-12-01
- Escopo: alternativa arquitetural opt-in para a rede Sphere-500; sem ativação no runtime Android

## Contexto

O benchmark Target Reaching não alcançou o alvo em 72 episódios. A calibração isolada demonstrou que NeuralMotorDecoder e SphereMotor respondem a taxas controladas. A auditoria de transmissão direcional executou 24 condições na topologia V1 e encontrou apenas 6 balanços motores corretos, 7 opostos e 11 nulos. A resposta foi dependente do seed.

A auditoria não registrou atividade associativa por canal e, portanto, não localizou causalmente a perda de informação. Entretanto, a topologia V1 envia cada fonte associativa às quatro saídas motoras com fan-out igual. Essa organização mistura informação direcional antes da leitura motora e não oferece vias dedicadas para manter a identidade dos quatro canais.

## Decisão

Introduzir uma segunda topologia experimental, SPHERE_SENSORIMOTOR_DIRECTIONAL_V2, e um layout complementar sphere500Directional(). Manter SPHERE_SENSORIMOTOR_V1 e sphere500() inalterados como baseline.

A V2:
- preserva os 500 neurônios, a composição de 350 excitatórios/150 inibitórios e os tamanhos das quatro populações motoras (28 cada);
- divide os 292 neurônios associativos em quatro grupos dedicados, cada um contendo neurônios excitatórios e inibitórios; a distribuição difere no máximo por uma célula por polaridade;
- direciona cada um dos quatro primeiros grupos sensoriais de oito neurônios ao grupo associativo correspondente LEFT/RIGHT/UP/DOWN;
- permite que os oito grupos sensoriais restantes alcancem as quatro vias associativas, mantendo espaço para modalidades adicionais;
- restringe a recorrência associativa ao próprio grupo direcional;
- projeta cada grupo associativo somente à população motora correspondente;
- mantém pesos sinápticos, perfil COMBINED_DAMPING, dinâmica neuronal, decoder, smoothing, ganho, estímulos e seeds do baseline. As probabilidades-base permanecem iguais; nas projeções restritas a um quarto dos alvos, a probabilidade efetiva é multiplicada por quatro (limitada a 1,0) para preservar o grau esperado de entrada/recorrência. A fan-out motora V2 é multiplicada por quatro para manter o mesmo número total de alvos motores por fonte que a V1, agora concentrado somente na saída correspondente.

A implementação valida que a topologia V2 seja usada somente com o layout direcional dedicado. Nenhuma configuração do serviço Android foi alterada.

## Experimento comparativo

DirectionalPathwayArchitectureExperimentTest executa V1 e V2 em condições pareadas:
- seis seeds (93101–93106);
- quatro entradas cardinais;
- 24 condições por topologia, 48 no total;
- rede independente para cada seed/direção/topologia;
- 250 passos de aquecimento e 1.000 passos de registro a 1 ms;
- drive espontâneo zero, sem plasticidade, motor físico, recompensa ou feedback.

O CSV directional-pathway-architecture.csv registra atividade associativa, atividade associativa fora do canal esperado na V2, taxas das quatro saídas motoras, contraste esperado/oponente, comandos médios e total de spikes motores. Para V1, a coluna associative_channel_activity_hz contém a taxa agregada do núcleo compartilhado e não deve ser interpretada como uma medida de canal correspondente.

## Critérios de avaliação

1. A integridade estrutural é obrigatória: nenhum dos quatro canais direcionais pode projetar a uma via associativa ou saída motora incompatível; recorrência V2 não pode cruzar grupos.
2. A atividade associativa V2 deve ser interpretada por canal, não apenas agregada.
3. O resultado motor deve ser comparado por seed e direção com V1, incluindo sinais corretos, opostos e nulos e magnitude do contraste.
4. Maior atividade total, isoladamente, não significa melhor seletividade nem comportamento funcional.
5. Não alterar ganhos, pesos, probabilidades, dinâmica ou plasticidade para favorecer o resultado durante esta rodada.

## Limites e consequências

A correspondência dos quatro primeiros grupos sensoriais com LEFT/RIGHT/UP/DOWN é explícita no adaptador TargetDirectionEncoder do benchmark. A codificação de produção SpatialPerceptionEncoder contém doze canais semânticos diferentes; por isso a nova topologia permanece opt-in e não é selecionada pelo runtime. Uma futura integração de produção exigirá um mapeamento sensorial semântico explícito, não apenas reutilização da ordem dos IDs.

A V2 é uma hipótese arquitetural de preservação de informação, não uma afirmação de que o circuito agora aprende ou controla o corpo. A divisão associativa reduz o tamanho de cada núcleo recorrente, mas a probabilidade efetiva de recorrência é normalizada para manter aproximadamente o mesmo grau esperado por fonte. A distribuição aleatória e os limites de probabilidade ainda podem produzir diferenças de realização; a comparação pareada deve considerar esses efeitos como parte da intervenção.

## Execução

```bash
./gradlew :core:neural:test \
  --tests dev.snnsphere.neural.NetworkPopulationLayoutTest \
  --tests dev.snnsphere.neural.NetworkTopologyProfileTest

./gradlew :core:neural:test \
  --tests dev.snnsphere.neural.DirectionalPathwayArchitectureExperimentTest

cat core/neural/build/reports/experiments/directional-pathway-architecture.csv
```

Após a execução, preservar o CSV em docs/experiments/data/directional-pathway-architecture/ e atualizar este ADR com análise quantitativa e decisão. Não executar varreduras de hiperparâmetros nesta etapa.

## Histórico

- 2026-12-01 — adicionados layout V2, projeções direcionais, testes estruturais e experimento comparativo pareado. Revisão de grau sináptico: probabilidade de entrada e recorrência ×4 nas populações reduzidas e fan-out motor total ×4, mantendo o número esperado de conexões por fonte comparável à V1. Validação Gradle e resultados experimentais aguardam execução no Fedora.
