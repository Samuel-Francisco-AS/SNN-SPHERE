# ADR-0036 — Auditoria isolada de transmissão direcional

- Estado: Executado e analisado; ausência de seletividade motora direcional consistente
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

## Resultados da execução (2026-12-01)

O mantenedor executou o teste focal no Fedora com `BUILD SUCCESSFUL`. Foram geradas as 24 linhas esperadas.

- Total de disparos nas quatro populações motoras: 426 em 24 segundos agregados de simulação (média de 17,75 por condição).
- Distribuição por seed: 93101=27; 93102=32; 93103=156; 93104=29; 93105=54; 93106=128. A atividade é fortemente dependente do seed.
- Considerando apenas o eixo esperado para cada entrada cardinal, 6/24 condições apresentaram balanço com sinal correto, 7/24 apresentaram sinal oposto e 11/24 tiveram balanço zero.
- Por direção: RIGHT 1 correta / 4 opostas / 1 zero; LEFT 0 / 2 / 4; DOWN 3 / 0 / 3; UP 2 / 1 / 3.
- A taxa sensorial agregada foi 22,59375 Hz em todas as condições. Isso não significa que o encoder enviou o mesmo canal: os quatro estímulos têm magnitude igual e o relatório soma os 96 neurônios sensoriais, ocultando qual grupo de oito foi recrutado.
- As taxas associativas E/I foram registradas apenas de forma agregada; elas confirmam atividade no núcleo, mas não demonstram se padrões associativos distintos codificaram cada direção.

**Conclusão:** a topologia atual não produziu uma saída motora direcional confiável sob estímulo isolado, sem feedback, drive espontâneo ou plasticidade. A hipótese de perda de seletividade na transmissão é reforçada, e o fan-out associativo simétrico permanece uma limitação estrutural plausível. Entretanto, este relatório não localiza causalmente a perda entre a etapa sensorial→associativa e a associativa→motora, porque não registra atividade sensorial por canal nem assinaturas associativas por direção. Não declarar que a projeção associativo→motor foi isoladamente provada como causa.

**Decisão:** encerrar esta auditoria como evidência de falha de seletividade na saída, sem iniciar varredura de parâmetros. Uma intervenção arquitetural deve preservar explicitamente a identidade dos canais direcionais ao longo do caminho associativo até as saídas motoras. A validação seguinte deve ser um teste focal da nova organização, comparado com esta linha de base; não reabrir ajuste de ganho, dinâmica ou plasticidade.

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

- 2026-12-01 — teste implementado, executado no Fedora e analisado. Resultado: 6/24 sinais motores corretos, 7 opostos e 11 nulos; saída direcional não confiável. Limitação de granularidade documentada.
