# ADR-0037 — Vias associativas com preservação direcional

- Estado: Executado e analisado; transmissão direcional isolada validada; avaliação comportamental pendente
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

Relatório gerado em core/neural/build/reports/experiments/directional-pathway-architecture.csv. Preservar o CSV em docs/experiments/data/directional-pathway-architecture/ no próximo commit do mantenedor.

## Histórico

- 2026-12-01 — adicionados layout V2, projeções direcionais, testes estruturais e experimento comparativo pareado. Revisão de grau sináptico: probabilidade de entrada e recorrência ×4 nas populações reduzidas e fan-out motor total ×4, mantendo o número esperado de conexões por fonte comparável à V1. Validação Gradle e resultados experimentais aguardam execução no Fedora.


## Resultados — execução comparativa (2026-12-01)

O mantenedor executou os testes estruturais e o experimento comparativo no Fedora; ambos terminaram com BUILD SUCCESSFUL.

Nas 24 condições V2 (seis seeds × quatro direções):
- 24/24 produziram balanço motor positivo no eixo e sentido esperados;
- 0/24 produziram balanço oposto;
- 0/24 foram nulas;
- a população motora correspondente foi a única população motora com disparos em cada condição;
- a atividade associativa fora do canal correspondente foi zero nas 24 condições;
- todos os 24 casos produziram disparos motores.

A V1, nas mesmas condições, manteve o resultado da auditoria anterior: 6/24 balanços corretos, 7/24 opostos e 11/24 nulos. A V2, portanto, valida que o roteamento dedicado remove a mistura direcional observada na V1 sob este protocolo isolado.

A atividade associativa no canal correspondente da V2 variou de aproximadamente 44,06 a 80,46 Hz. O total de disparos motores V2 foi 3.957, contra 426 na V1. Esse aumento expressivo não deve ser interpretado automaticamente como melhora: apesar da normalização do grau esperado por fonte, a partição do núcleo e a concentração das projeções alteram a dinâmica coletiva e a distribuição efetiva das conexões. O próximo teste deve avaliar estabilidade e comportamento, não buscar maximizar disparos.

## Interpretação e decisão

O resultado demonstra transmissão direcional confiável em circuito isolado, mas a seletividade é imposta explicitamente pela topologia: cada canal experimental é ligado a uma via associativa dedicada e cada via só alcança a saída motora correspondente. Portanto, 24/24 não é evidência de que a rede aprendeu a distinguir direções; é evidência de que o circuito arquitetural preserva e transmite a identidade do canal conforme projetado.

O experimento também não usa plasticidade, drive espontâneo, corpo motor, recompensa ou feedback ambiental. Não demonstra navegação, alcance do alvo ou aprendizagem comportamental.

**Decisão:** aceitar V2 como avanço arquitetural experimental e manter V1 como baseline. Não habilitar V2 no runtime Android ainda. Próximo gate implementado: DirectionalTargetReachingComparisonTest compara V1/V2 em malha fechada, sem plasticidade, com seis seeds × quatro direções, mesma tarefa, duração, decoder e parâmetros físicos. Registrar sucesso, distância final, caminho, comandos e atividade motora. Se V2 não melhorar o comportamento apesar da transmissão isolada, investigar a interface entre codificação de alvo e controle fechado; não iniciar varredura de ganhos nesta etapa.

- 2026-12-01 — testes estruturais e experimento V1/V2 executados com sucesso pelo mantenedor; resultados 24/24 corretos para V2, zero opostos/nulos, zero atividade associativa fora do canal. V2 aceita como arquitetura experimental; validação comportamental pendente.


### Protocolo comportamental fechado adicionado

O teste DirectionalTargetReachingComparisonTest foi adicionado para o próximo gate. Ele executa 48 episódios independentes (seis seeds × quatro direções × V1/V2), sem plasticidade e sem drive espontâneo, com 2.000 passos máximos por episódio. Mantém o encoder de alvo, decoder, smoothing, ganho, corrente sensorial, dinâmica e motor iguais entre topologias. Gera directional-target-reaching-comparison.csv com sucesso, distância final, caminho, disparos motores e comandos médios. A execução local ainda está pendente.


## Resultados — Target Reaching fechado V1 × V2 (2026-12-01)

O mantenedor executou `DirectionalTargetReachingComparisonTest` no Fedora com `BUILD SUCCESSFUL`. Foram 48 episódios (6 seeds × 4 direções × 2 topologias), todos com 2.000 passos máximos e sem plasticidade ou drive espontâneo.

**V1:** 0/24 sucessos; distância final média de aproximadamente 0,500 (praticamente igual à distância inicial de 0,5), com comandos fracos e atividade frequentemente distribuída entre populações motoras incompatíveis.

**V2:** 0/24 sucessos, mas todos os 24 episódios produziram comando no eixo e sentido esperados, com atividade motora restrita à população correspondente. A distância final média foi 0,41173 (progresso médio de 0,08827 unidades normalizadas); a melhor condição terminou a 0,26457 do alvo e a pior a 0,48710. O caminho percorrido confirma deslocamento físico real, mas ainda insuficiente para entrar no raio de sucesso 0,04.

**Interpretação:** a V2 converte a transmissão direcional arquitetural em movimento coerente em malha fechada, mas isso não demonstra convergência, alcance ou aprendizagem. A dispersão entre seeds é relevante. O resultado negativo em sucesso após 2.000 passos não justifica alterar ganho ou plasticidade sem primeiro observar a evolução temporal.

## Investigação ampliada — horizonte de 10.000 passos (2026-12-01)

A hipótese investigativa prioritária é que a intensidade sensorial proporcional ao deslocamento até o alvo diminui conforme a Sphere se aproxima, podendo reduzir a atividade associativa/motora e criar um ponto de equilíbrio antes do raio de sucesso. Uma hipótese secundária é que a variabilidade entre seeds produza velocidades de aproximação muito diferentes.

Para discriminar essas hipóteses, `DirectionalTargetReachingComparisonTest` foi ampliado para 10.000 passos máximos, preservando V1/V2, seis seeds, quatro direções, dinâmica, topologia, encoder, decoder, motor, ganho e ausência de plasticidade. O relatório passa a ser `directional-target-reaching-extended.csv` e inclui distâncias nos passos 2.000 e 5.000, distância mínima, recrutamento sensorial médio e comando ortogonal absoluto médio, além das métricas anteriores. Checkpoints posteriores ao encerramento terminal permanecem vazios; a distância final registra o desfecho real.

**Gate atual:** execução e análise do teste estendido no Fedora. Nenhuma intervenção em dinâmica, decoder, encoder, topologia ou plasticidade foi feita nesta fase. Após analisar o CSV, formular hipótese causal mais específica e aprovar uma única intervenção focal. Somente depois dessa validação comportamental será aberto o experimento de aprendizagem com V2, STDP e modulação por recompensa ativos. O runtime Android continua inalterado.


## Resultado — Target Reaching estendido a 10.000 passos (2026-12-01)

O mantenedor executou o benchmark estendido com sucesso (48 episódios; 6 seeds × 4 direções × V1/V2). V1 permaneceu com 0/24 sucessos. V2 alcançou **6/24 sucessos (25%)**, em 3.646–9.017 passos. As seis condições bem-sucedidas foram: seed 93102 DOWN/UP, 93103 DOWN, 93104 RIGHT/LEFT e 93105 UP. A distância final média da V2 foi aproximadamente 0,1243; a mediana, 0,0838. O melhor resultado foi 0,03994, dentro do raio de sucesso 0,04.

Nos 18 episódios V2 sem sucesso, a distância mínima registrada coincide com a distância final; não há evidência nesses dados de aproximação seguida de afastamento/overshoot. Há, porém, grande variação entre condições: alguns episódios chegam muito perto do alvo, enquanto outros terminam entre ~0,11 e ~0,42. Os comandos ortogonais médios permanecem zero na V2, e a saída é direcionalmente coerente.

**Revisão da hipótese:** a ausência de sucesso em 2.000 passos era em parte efeito de horizonte insuficiente. O teste de 10.000 passos refuta a hipótese forte de que o circuito não consegue alcançar o alvo. A codificação sensorial é linear em relação ao offset: perto do alvo, o número esperado de neurônios sensoriais recrutados por passo cai abaixo de um por canal. Isso pode contribuir para os casos que terminam pouco fora do raio de sucesso, mas não explica sozinho os casos que permanecem distantes. A variabilidade da resposta entre seeds e direções também é relevante. O CSV atual não registra séries temporais completas de comando/recrutamento, portanto não permite atribuir causalidade definitiva.

## Intervenção focal — piso mínimo de entrada sensorial (2026-12-01)

Foi implementada uma condição experimental adicional, mantendo intacta a codificação original como baseline: `DIRECTIONAL_V2_MINIMUM_INPUT`. Nela, sinais direcionais não nulos recebem intensidade mínima de `1/8`, equivalente a um neurônio sensorial esperado por direção por passo na população de oito neurônios. Sinais de direções não ativas continuam exatamente zero. Topologia V2, dinâmica, corrente sensorial, decoder, ganho motor, seeds, tarefas e horizonte de 10.000 passos permanecem iguais.

O teste agora compara SHARED_V1, DIRECTIONAL_V2 baseline e DIRECTIONAL_V2_MINIMUM_INPUT, gerando `directional-target-reaching-intervention.csv`. Essa intervenção testa especificamente se a atenuação do sinal em pequenos offsets explica parte dos quase-sucessos. Ela não pretende corrigir por si só os episódios de baixa resposta em grandes distâncias. Execução local pendente.

**Gate:** avaliar se o piso melhora a taxa de sucesso e a distância final sem introduzir atividade fora do eixo ou degradar as condições que já alcançam o alvo. Se o resultado não for consistente, não aumentar o piso nem abrir varredura; revisar a hipótese com os dados. STDP/recompensa permanecem desativados até concluir essa comparação.


## Resultado — intervenção de piso sensorial (2026-12-01)

O mantenedor executou `DirectionalTargetReachingComparisonTest` no Fedora; `BUILD SUCCESSFUL`. O CSV `directional-target-reaching-intervention.csv` foi preservado no repositório. Foram 72 episódios: seis seeds × quatro direções × três condições (V1 compartilhada, V2 original e V2 com piso sensorial), todos com horizonte máximo de 10.000 passos e sem plasticidade ou drive espontâneo.

**Resultados:**
- SHARED_V1: 0/24 sucessos.
- DIRECTIONAL_V2: 6/24 sucessos.
- DIRECTIONAL_V2_MINIMUM_INPUT: 7/24 sucessos.
- Os seis episódios bem-sucedidos na V2 original também foram bem-sucedidos com o piso. O tempo de conclusão caiu em todos: seed 93102 DOWN 5.265→5.209; UP 5.270→5.248; seed 93103 DOWN 9.017→6.875; seed 93104 RIGHT 3.646→3.637 e LEFT 6.221→6.076; seed 93105 UP 7.059→6.357 passos.
- Um sucesso adicional ocorreu em seed 93104 UP: a V2 original terminou a 0,04702 do alvo; com piso, alcançou o raio de sucesso em 8.930 passos.
- A seletividade da V2 foi preservada: comando ortogonal médio zero e atividade restrita à população motora correspondente. Não houve perda de nenhum sucesso anterior.
- Os checkpoints de distância em 2.000 e 5.000 passos são idênticos entre V2 original e piso em todas as condições. Em muitos episódios, os resultados finais também são idênticos; o piso só pode atuar quando um canal ativo cai abaixo de 1/8, portanto seu efeito aparece na fase de aproximação final, não corrige a baixa resposta inicial nem os casos de progresso insuficiente.

**Interpretação:** a intervenção tem efeito favorável, porém localizado e de magnitude limitada. Os dados apoiam a hipótese de que a atenuação sensorial perto do alvo contribui para alguns quase-sucessos, mas não explicam as falhas distantes nem a variabilidade entre seeds/direções. Não demonstram causalidade geral ou aprendizagem. Não aumentar o piso e não iniciar varredura de valores.

**Decisão:** aceitar `minimumActiveIntensity = 1/8` somente como configuração fixa do benchmark experimental V2. Manter V1 como baseline histórico e não ativar a V2 ou o piso no runtime Android. O gate da intervenção está concluído; avançar para a etapa de aprendizagem controlada com V2 e piso fixo, comparando controle sem plasticidade, STDP isolada e STDP + recompensa. Treino e avaliação devem permanecer separados; avaliação em rede nova com pesos restaurados e plasticidade desligada. Medir sucesso por seed/direção, progressão, recompensa e alterações de pesos. Não presumir que plasticidade produza aprendizagem funcional.


## Etapa de aprendizagem — experimento implementado (2026-12-01)

Após a conclusão do gate de piso sensorial, foi adicionado `DirectionalTargetReachingLearningExperimentTest` em `:core:neural`. O teste usa exclusivamente a topologia direcional V2 e mantém fixos o piso sensorial 1/8, `COMBINED_DAMPING`, corrente de 32 nA, smoothing de 50 ms, ganho motor 0,01, passo de 1 ms e drive espontâneo zero.

O desenho compara três condições em seis seeds × quatro direções:
- CONTROL: sem STDP e sem modulação por recompensa;
- STDP_ONLY: STDP ativa, sem recompensa;
- STDP_REWARD: STDP e modulação por recompensa derivada do resultado do Target Reaching.

Cada condição treina em uma rede persistente ao longo dos quatro episódios direcionais. Após o treino, os pesos são exportados e restaurados em uma nova rede V2 criada sem plasticidade. Os quatro episódios de avaliação usam essa rede com pesos congelados; o teste compara o estado dos pesos antes/depois da avaliação e exige igualdade. O controle passa pelo mesmo ciclo de exportação/restauração.

São gerados:
- `directional-target-reaching-learning-episodes.csv`: sucesso, passos, distância final, caminho, recompensa acumulada, spikes motores e estatísticas de comando por seed/modo/fase/direção;
- `directional-target-reaching-learning-weights.csv`: fração de sinapses alteradas, delta médio e delta absoluto máximo, por seed/modo/tipo sináptico.

O protocolo totaliza 144 episódios (6 seeds × 3 modos × 4 direções × treino/avaliação), com horizonte máximo de 10.000 passos. A implementação foi publicada, mas ainda aguarda execução e validação local pelo mantenedor:

```bash
./gradlew :core:neural:test \
  --tests dev.snnsphere.neural.DirectionalTargetReachingLearningExperimentTest

cat core/neural/build/reports/experiments/directional-target-reaching-learning-episodes.csv
cat core/neural/build/reports/experiments/directional-target-reaching-learning-weights.csv
```

**Critério de interpretação:** alterações de peso demonstram atividade do mecanismo, não aprendizagem. Evidência de aprendizagem exige melhora comportamental em avaliação congelada em relação ao controle pareado, examinada por seed e direção, sem perder seletividade. Resultado nulo encerra a rodada sem varredura de parâmetros. Runtime Android permanece sem V2, STDP, homeostase e recompensa.


## Resultado — aprendizagem controlada V2 (2026-12-01)

O mantenedor executou `DirectionalTargetReachingLearningExperimentTest` com `BUILD SUCCESSFUL`. Os dois relatórios foram preservados em `docs/experiments/data/directional-target-reaching-learning/`: 144 episódios (6 seeds × 3 modos × 4 direções × treino/avaliação) e 36 linhas de estatísticas de pesos (6 seeds × 3 modos × 2 tipos sinápticos).

**Resultados comportamentais:**

| Condição | Treino | Avaliação congelada | Distância final média (avaliação) |
|---|---:|---:|---:|
| CONTROL | 7/24 sucessos | 7/24 sucessos | 0,12358 |
| STDP_ONLY | 0/24 | 0/24 | 0,50000 |
| STDP_REWARD | 0/24 | 0/24 | 0,50000 |

O controle reproduziu exatamente o comportamento de referência do benchmark com piso sensorial 1/8. Os sete sucessos foram mantidos na avaliação após exportação/restauração, sem plasticidade. Em contraste, STDP_ONLY e STDP_REWARD reduziram o movimento já durante o treino: distância final média ≈0,4744 e caminho médio ≈0,0256, contra 0,1236 e 0,3764 no controle. Na avaliação, ambas as condições permaneceram imóveis: distância final 0,5, caminho zero e nenhum spike motor nas 24 tarefas de cada modo.

A degradação ocorreu nas quatro direções, não em um único canal. Portanto, não é evidência de perda seletiva de uma direção; é compatível com supressão global da atividade motora após o treino.

**Efeito sináptico:**
- STDP_ONLY alterou em média 50,87% das sinapses excitatórias; delta médio de peso ≈−0,12490 nA e delta absoluto máximo de 1,0 nA.
- STDP_REWARD alterou em média 51,34% das sinapses excitatórias; delta médio ≈−0,12462 nA e delta absoluto máximo ≈0,9973 nA.
- Sinapses inibitórias permaneceram inalteradas nas duas condições.
- Controle não alterou pesos.
- A recompensa quase não alterou o resultado em relação à STDP isolada: taxas de sucesso e comportamento de avaliação foram idênticos; os deltas excitatórios médios também foram praticamente iguais.

O teste verificou restauração em uma rede nova e congelamento dos pesos durante avaliação. Assim, a ausência de movimento em avaliação não pode ser atribuída a plasticidade continuando ativa nessa fase.

**Interpretação e limites:** o protocolo não demonstrou aprendizagem comportamental. Demonstrou que a STDP configurada modifica amplamente pesos excitatórios, predominantemente por depressão, e que essa alteração acompanha forte perda de excitabilidade/saída motora. Os dados não identificam sozinhos qual componente da regra STDP, escala temporal, elegibilidade ou interação com a recompensa causa a depressão. A recompensa aplicada no protocolo não resgatou o efeito. Não afirmar que o mecanismo de recompensa esteja quebrado; afirmar apenas que não produziu benefício mensurável nesta configuração.

**Decisão:** encerrar esta rodada de aprendizagem com resultado negativo. Não promover STDP/recompensa, não ajustar hiperparâmetros por tentativa e erro, não executar varredura e não habilitar qualquer plasticidade no runtime Android. Manter V2 + piso 1/8 como benchmark de referência sem plasticidade (7/24 sucessos neste conjunto de seeds). Uma futura retomada deve começar por uma auditoria mecanística pequena da regra de plasticidade e da escala dos sinais de recompensa, com testes unitários/isolados que comprovem o sinal e a magnitude de potenciação/depressão antes de voltar ao Target Reaching. Isso é uma nova proposta, não uma etapa automaticamente iniciada.
