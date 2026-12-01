# ADR-0036 — Auditoria isolada de transmissão direcional

- Estado: Implementação publicada; execução focal pendente
- Data: 2026-12-01
- Escopo: separar transmissão sensorial→associativa→motora do comportamento em malha fechada

## Contexto

O benchmark Target Reaching (ADR-0034) não alcançou o alvo em nenhum dos 72 episódios. A instrumentação posterior mostrou spikes nas quatro populações motoras, porém comandos médios pequenos e sem alinhamento consistente com a direção do alvo entre seeds. A calibração independente (ADR-0035) demonstrou que o decoder e o SphereMotor respondem a taxas controladas, mas não explica onde a informação direcional se perde dentro da SNN.

O benchmark comportamental combina codificação do alvo, dinâmica recorrente, leitura motora, movimento e feedback sensorial. Essa interação impede atribuir a inconsistência direcional a uma etapa específica.

## Decisão

Adicionar `DirectionalTransmissionIsolationTest` em `:core:neural`, sem alterar código de produção. O teste usa a topologia Sphere-500 atual e executa cada combinação seed/direção em uma instância de rede independente:

- seis seeds (93101–93106);
- quatro entradas cardinais (RIGHT, LEFT, DOWN, UP);
- 24 observações independentes;
- perfil COMBINED_DAMPING e topologia SPHERE_SENSORIMOTOR_V1;
- drive espontâneo desabilitado;
- nenhuma configuração de plasticidade;
- 250 passos de aquecimento e 1.000 passos de registro, com dt de 1 ms;
- entrada direcional constante codificada por TargetDirectionEncoder e aplicada a 32 nA por um passo a cada amostra;
- posição virtual fixa no centro do habitat, sem SphereMotor, ambiente, recompensa ou feedback de movimento.

A rede é observada por população. O CSV `directional-transmission-isolation.csv` registra taxas sensoriais, associativas excitatórias/inibitórias e motoras LEFT/RIGHT/UP/DOWN, balanços direcionais e comandos médios produzidos pelo NeuralMotorDecoder com smoothing de 50 ms e outputGain 0,01.

Cada condição usa uma rede nova para impedir que estímulos anteriores ou estado dinâmico residual contaminem a comparação. A ausência de drive espontâneo remove atividade de fundo; não se aplica ablação nem se altera a conectividade, pesos ou dinâmica.

## Critérios de interpretação

- Se as taxas motoras/balanços variarem de forma consistente com a direção de entrada entre seeds, a informação direcional atravessa a topologia sob estímulo isolado; a falha comportamental deverá ser procurada na interação/feedback ou na dinâmica da tarefa.
- Se a atividade sensorial for observada, mas a atividade associativa não distinguir as direções, a perda ocorre antes ou dentro do núcleo associativo.
- Se a atividade associativa distinguir as entradas, mas os balanços motores não, a evidência aponta para perda de seletividade na projeção associativo→motor.
- Se houver spikes motores, mas sem contraste direcional estável, a simetria do fan-out e a mistura recorrente são candidatas arquiteturais, ainda não uma causa provada.
- A execução não exige que uma direção específica vença; o teste valida integridade dos dados e gera evidência. A conclusão depende da análise do CSV.

## Limites

O protocolo é uma sonda de transmissão com entrada artificialmente mantida e sem realimentação. Não demonstra controle motor, aprendizagem ou comportamento funcional. Como as quatro direções são testadas em redes independentes, diferenças de seed/topologia permanecem uma fonte de variabilidade; a análise deve comparar direções dentro de cada seed e procurar consistência entre seeds. O experimento não altera runtime Android, parâmetros de produção ou topologia.

## Execução

```bash
./gradlew :core:neural:test \
  --tests dev.snnsphere.neural.DirectionalTransmissionIsolationTest

cat core/neural/build/reports/experiments/directional-transmission-isolation.csv
```

Após a execução, preservar o CSV em `docs/experiments/data/directional-transmission-isolation/`, registrar os resultados e encerrar a auditoria com uma decisão arquitetural delimitada. Não iniciar varredura de parâmetros.

## Histórico

- 2026-12-01 — teste implementado com seis seeds, quatro direções, redes independentes e relatório populacional; validação local pendente.
