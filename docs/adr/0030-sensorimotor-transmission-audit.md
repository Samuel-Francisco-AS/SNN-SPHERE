# ADR-0030 — Auditoria causal compacta e distribuição sensorial por canal

- Estado: Executado, validado e analisado
- Data: 2026-11-30
- Escopo: rodada limitada de auditoria anterior à plasticidade

## Contexto

A etapa multivariada (ADR-0029) mostrou forte separabilidade sensorial, separabilidade associativa moderada e classificadores motores próximos da chance. A revisão do código revelou duas hipóteses verificáveis sem uma nova varredura ampla:
1. o encoder selecionava sempre o prefixo da população do canal, concentrando pulsos temporais em poucas células;
2. a topologia associativa enviava fan-out idêntico às quatro saídas, sem qualquer projeção sensorial direta ou assimetria direcional.

A auditoria deve distinguir dependência causal da projeção associativo-motora de uma política direcional inexistente, com um protocolo pequeno e reproduzível.

## Decisão

### Correção delimitada do encoder

Manter o acumulador fracionário independente por canal, mas acrescentar um cursor circular independente. Cada recrutamento avança o cursor e seleciona células consecutivas com wrap-around. `reset()` limpa acumuladores e cursores. A intensidade, a quantidade média de pulsos, o contrato de saída e a corrente sensorial não mudam.

Testes adicionais verificam que:
- movimento lento distribui recrutamentos por toda a população de oito neurônios, com diferença máxima de uma ocorrência entre células após 100 amostras;
- intensidade 0,5 recruta quatro células por amostra e, em duas amostras, cobre as oito células;
- testes anteriores de intensidade, independência por canal e reset permanecem aplicáveis.

### Auditoria causal pareada

Adicionar `SensorimotorTransmissionAuditTest` em `:core:neural`. Para seis seeds (93101–93106), cinco condições (repouso, velocidade lenta ±0,006 e rápida ±0,21) e dois modos, são produzidas 60 observações:
- `INTACT`: topologia Sphere-500 completa;
- `ABLATE_ASSOCIATIVE_TO_MOTOR`: mesma topologia, removendo somente as sinapses associativo→motor.

Cada rede é reconstruída com 500 neurônios, o mesmo conjunto de sinapses da seed e drive espontâneo zero. O encoder de produção é usado, com 250 passos de aquecimento, 400 passos de registro, passo de 1 ms e estímulos de 32 nA por um passo. O drive zero isola a contribuição do estímulo e permite a expectativa causal estrita de silêncio motor quando a única família de entrada motora é removida.

O teste verifica repouso silencioso, recrutamento lento não nulo, ausência de disparos motores na condição ablada, inexistência de projeção sensorial direta para motor e igualdade estrutural de entradas excitatórias, inibitórias e soma de pesos assinados entre as quatro populações motoras.

## Métricas e artefatos

- `sensorimotor-transmission-audit-summary.csv`: atividade e balanços por seed, condição e modo de projeção, mais concentração de recrutamento sensorial.
- `sensorimotor-transmission-audit-distribution.csv`: neurônios ativos, spikes, taxa máxima, percentil 95 e fração de spikes concentrada nos 10% mais ativos, por população.
- `sensorimotor-transmission-audit-structure.csv`: entradas E/I, soma de peso assinado e projeções sensoriais diretas para cada saída.\n- `sensorimotor-transmission-audit-directional-contrasts.csv`: contrastes pareados LEFT-input vs RIGHT-input, separados por velocidade, seed e modo de projeção.

A análise estrutural derivada do gerador atual prevê, por população motora, 568 arestas E (142 fontes E × 4 alvos), 300 arestas I (150 fontes I × 2 alvos) e soma de peso assinado de -32 nA (568 × 1 nA − 300 × 2 nA). As quatro populações recebem esses mesmos totais; não há projeção sensorial→motor direta. O teste verifica os valores reais em vez de confiar apenas nessa previsão documental.


## Resultados executados — 2026-11-30

O mantenedor executou no Fedora 44 os testes focais `SpatialPerceptionEncoderTest` e `SensorimotorTransmissionAuditTest`, os módulos `:core:domain:test :core:neural:test`, a suíte `./gradlew test` e `./gradlew assembleDebug`. Todas as execuções terminaram com `BUILD SUCCESSFUL`. Os quatro CSVs foram versionados em `docs/experiments/data/sensorimotor-transmission-audit/`, commit `1108e93`.

### Achados

1. **Distribuição sensorial corrigida:** nas seis seeds, tanto para movimento lento quanto rápido, os oito neurônios do canal horizontal foram recrutados. Para movimento rápido, a fração do recrutamento atribuída ao neurônio mais recrutado foi 0,125, isto é, distribuição igual entre as oito células. No movimento lento, foram 45 recrutamentos por condição, com fração máxima de 0,1333. A correção circular atingiu o objetivo dentro do canal.
2. **A métrica global de concentração precisa de contexto:** o relatório de distribuição calcula o top 10% sobre os 96 neurônios sensoriais, embora cada condição estimule somente um canal de oito células. Por isso, a fração de spikes do top 10% aparece como 1,0: os dez neurônios mais ativos já abrangem todas as oito células estimuladas. Isso não contradiz a distribuição equilibrada dentro do canal, documentada por `recruited_top_neuron_fraction`. Não interpretar essa métrica global como concentração em um único neurônio.
3. **Limiar de transmissão observado:** movimento lento recrutou os sensores, mas não gerou spikes associativos ou motores. Movimento rápido gerou atividade nas populações associativas E e I em todas as seis seeds. As atividades sensorial e associativa foram iguais entre os modos intacto e ablado, como esperado, pois a ablação remove somente a projeção associativo→motor.
4. **Dependência causal da saída motora:** nas seis seeds, a ablação produziu zero spikes motores. Na topologia intacta, houve 21 spikes motores no total nas 12 observações rápidas (seis seeds × duas direções); quatro seeds apresentaram alguma saída motora e duas permaneceram sem spikes motores. Isso confirma que a família de projeções associativo→motor é necessária para os spikes motores observados neste protocolo.
5. **Sinal direcional fraco, mas não nulo:** os quatro seeds com resposta motora apresentaram separação horizontal compatível com o sentido do estímulo: nos seeds 93101 e 93102, estímulo à esquerda produziu disparos em MOTOR_LEFT; nos seeds 93103 e 93106, estímulo à direita produziu disparos em MOTOR_RIGHT. Não houve disparos motores nas condições lentas. A resposta é esparsa, dependente da seed e não suficiente para demonstrar uma política motora robusta; nos dois seeds com resposta à direita também houve coativação vertical. Portanto, a simetria dos totais estruturais não elimina toda possibilidade de seletividade emergente: a distribuição específica das conexões por seed pode produzir pequenas diferenças, mas ainda sem robustez suficiente.
6. **Estrutura confirmada:** cada população motora recebeu exatamente 568 arestas E, 300 arestas I, soma assinada -32 nA e zero arestas sensoriais diretas.

### Conclusão e decisão

A cadeia sensorial→associativa funciona para estímulos rápidos, e a saída motora depende causalmente das projeções associativo→motor. Há um indício direcional horizontal em quatro de seis seeds, mas com apenas 21 spikes motores no total, sem resposta lenta e com coativação vertical em parte dos casos. O sistema ainda não demonstra controle motor confiável nem navegação aprendida.

A auditoria delimitada está encerrada. Não será aberta outra varredura de parâmetros nesta etapa. A próxima implementação deve avançar para plasticidade de forma controlada, com pesos e mecanismos de aprendizagem instrumentados e reversíveis, mantendo critérios explícitos para evitar saturação e exigindo validação comportamental posterior. A topologia simétrica atual deve ser tratada como baseline experimental; não alterar seus pesos ou fan-out apenas com base nestas amostras esparsas.

## Limites e encerramento

O protocolo mede dependência da projeção, não aprendizagem, intenção ou política de navegação. A ablação remove a família inteira de saída associativa e não localiza quais sinapses individuais são mais relevantes. O drive espontâneo zero é deliberado para o contraste causal e não representa o runtime Android.

Esta é a rodada de auditoria delimitada: seis seeds, cinco condições, duas topologias pareadas e três relatórios compactos. Após execução e análise, a decisão seguinte deve ser tomada a partir dos resultados; não serão adicionadas varreduras de parâmetros sem uma hipótese nova e específica.

Nenhuma topologia, peso, corrente, decoder, perfil de dinâmica ou mecanismo de plasticidade do runtime é alterado nesta implementação. A única alteração de produção é a distribuição circular do recrutamento no encoder.


## Histórico de implementação — 2026-11-30

- `1f5b561a` — cursor circular independente por canal no encoder.
- `577d0b14` — testes de distribuição em baixa e média intensidade.
- `8a4a07fc` — publicação do teste de auditoria causal pareada; `da57be32` — contrastes direcionais pareados por seed.
- `49ae8997` — resultados e interpretação da etapa multivariada em ADR-0029.
- `a29d95d7` — criação deste ADR; `8c55a146` — índice de ADRs.
- `facddc7f` e `43bcfd68` — estado de implementação e roadmap.
- `c7d2c2e7` — atualização de ADR-0028 para documentar o cursor circular.

O código e a documentação foram publicados; a execução e a análise local foram confirmadas pelo mantenedor em 2026-11-30. Os quatro CSVs foram adicionados ao repositório no commit 1108e93.

- `bbc5d772` — correção de compilação após a primeira execução local: `IntRange` não expõe `.size`; os denominadores das taxas populacionais agora usam `count()`. O teste focado precisa ser repetido antes de considerar a auditoria validada.
- `7ffb38fc` — correção complementar: a primeira substituição havia corrigido o cálculo do resumo, mas deixado a segunda ocorrência de `.size` no cálculo dos contrastes direcionais. Todas as referências a `indices.size` foram removidas e substituídas por `indices.count()`.
- `1108e93` — inclusão dos quatro CSVs gerados pela auditoria após validação completa no Fedora 44. A compilação e o teste focado permanecem pendentes de nova execução local.
