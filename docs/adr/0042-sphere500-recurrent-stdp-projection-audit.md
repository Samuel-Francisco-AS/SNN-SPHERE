# ADR-0042 — Auditoria recorrente focal da projeção associativo→motora na Sphere-500 V2

- **Estado:** executada e analisada; evidência exploratória com limitação de amostragem
- **Data:** 2026-12-01
- **Escopo:** experimento headless em V2; plasticidade apenas como condição experimental; nenhuma alteração de parâmetros ou runtime Android

## Contexto

A ADR-0041 confirmou que o atualizador STDP reproduz a convenção temporal discretizada por passo, mas não distingue ordenação subpasso. O próximo problema em aberto é saber como a STDP interage com a atividade recorrente real da Sphere-500 V2 e se a depressão observada no Target Reaching aparece numa amostra de conexões associativo→motor quando os eventos efetivos são medidos diretamente.

O experimento deve observar também a condição sem plasticidade. Para isso, o observer de eventos efetivos foi estendido para registrar chegadas pré e spikes pós nas sinapses excitatórias selecionadas independentemente de `stdpConfig`. A sonda permanece nula por padrão e filtra IDs explicitamente selecionados.

## Pergunta

Sob topologia, sementes, estímulos sensoriais e drive espontâneo pareados, como diferem:
1. a atividade recorrente sem plasticidade;
2. a atividade com STDP `ALL_TO_ALL`;
3. a atividade com STDP `NEAREST_NEIGHBOR`;

e como essas condições se relacionam com a contagem de chegadas pré-sinápticas, spikes pós-sinápticos e variação de peso em uma amostra de sinapses excitatórias associativo→motor?

## Protocolo

- Topologia fixa: `SPHERE_SENSORIMOTOR_DIRECTIONAL_V2`, layout Sphere-500 direcional, dinâmica `COMBINED_DAMPING`.
- Seis seeds: 93101–93106.
- Três modos: plasticidade desativada, STDP `ALL_TO_ALL`, STDP `NEAREST_NEIGHBOR`.
- Drive espontâneo fixo: 2 Hz; passo: 1 ms; horizonte: 5.000 passos por condição.
- Entrada sensorial determinística e balanceada: os quatro canais direcionais recebem pulsos de 32 nA em blocos alternados; cada canal usa seus oito neurônios sensoriais correspondentes.
- Seleção: quatro sinapses excitatórias associativo→motor por canal direcional, totalizando 16 sinapses por condição. A seleção é determinística por ID e idêntica entre modos para cada seed.
- Total esperado: 18 condições e 288 linhas no relatório por sinapse.
- O observer é ativado em todos os modos, inclusive no controle sem plasticidade.
- Nenhum reward, homeostase, Target Reaching, decoder ou atuador é usado.

## Métricas e relatórios

1. `stdp-sphere500-recurrent-synapses.csv`: uma linha por sinapse amostrada, com contagens de chegada pré e spike pós, pesos inicial/final/delta e taxas populacionais.
2. `stdp-sphere500-recurrent-conditions.csv`: uma linha por seed/modo, com tamanho da rede, contagens agregadas, sinapses alteradas, delta médio e taxas sensoriais, associativas e motoras.

Os relatórios são gerados em `core/neural/build/reports/experiments/`.

## Protocolo de execução (concluído)

Executar:

```bash
./gradlew :core:neural:test \
  --tests dev.snnsphere.neural.StdpSphere500RecurrentProjectionAuditTest \
  --no-daemon --console=plain
```

Confirmar:
- 18 condições e 288 linhas por sinapse;
- mesmas sinapses amostradas entre os três modos para cada seed;
- observer produz eventos no controle sem plasticidade;
- pesos amostrados permanecem exatamente constantes no controle;
- valores finitos e contagens não negativas;
- comparar taxas e deltas por seed, modo e canal, sem agregar seeds como se fossem ruído neural independente.

Arquivar ambos os CSVs em `docs/experiments/data/stdp-sphere500-recurrent-projection-audit/`.

## Critérios de interpretação

- Se a atividade e os eventos diferirem entre modos, isso demonstra associação entre a regra de plasticidade e a dinâmica recorrente neste protocolo, não causalidade comportamental.
- Se STDP alterar pesos sem eventos efetivos observados na amostra, investigar cobertura/semântica da instrumentação antes de interpretar os pesos.
- Se a depressão aparecer apenas em algumas vias ou seeds, preservar a heterogeneidade; não inferir efeito global.
- O controle deve manter os pesos constantes; qualquer alteração invalida a comparação.

## Decisão de escopo

Não alterar A+, A−, taus, defaults, traces, topologia, drive, codificador ou runtime. Não executar varreduras nem Target Reaching nesta etapa. A próxima decisão será tomada após análise dos dois CSVs: encerrar se os dados não apontarem mecanismo claro, ou propor uma intervenção única e focal se houver evidência replicável.

## Registro de implementação — 2026-12-01

- Estendida a observação de chegadas pré-sinápticas para funcionar também sem STDP habilitada.
- Centralizado o registro de spikes pós efetivos antes da aplicação da plasticidade, evitando duplicação e permitindo instrumentar o controle.
- Criado `StdpSphere500RecurrentProjectionAuditTest` com seis seeds, três modos, quatro canais, quatro sinapses excitatórias por canal e 5.000 passos.
- Adicionadas verificações de pesos invariantes no controle e identidade da amostra entre modos.
- Nenhum parâmetro, regra STDP, topologia ou integração Android foi alterado.
- Execução local concluída pelo mantenedor; resultados e limitações registrados abaixo.

## Limitações

- Apenas 16 sinapses excitatórias associativo→motor são amostradas por condição; a seleção pelas primeiras IDs concentra as quatro conexões de cada canal no mesmo neurônio pré-sináptico em cinco seeds (e em dois neurônios no canal DOWN da seed 93106), portanto não é uma amostra representativa por fonte.
- O protocolo usa entrada sensorial artificial e periódica, não o loop comportamental do Target Reaching.
- As seeds alteram conectividade e drive espontâneo; cada condição continua sendo uma simulação determinística dada sua seed.
- Taxas populacionais são agregadas; não substituem análise de distribuição por neurônio.
- STDP é aplicada globalmente às sinapses excitatórias; o observer filtra somente os registros, não a aplicação da plasticidade. Diferenças entre modos podem refletir alterações globais de atividade que retroagem sobre a frequência de eventos; os relatórios não isolam mediação causal local.
- A instrumentação registra eventos efetivos por sinapse selecionada, mas não expõe diretamente cada atualização LTP/LTD individual nem todos os pares internos.


## Registro de correção de compilação — 2026-12-01

- Primeira execução local pelo mantenedor falhou em `compileTestKotlin`: `ExternalStimulus.targetNeuronIds` exige `Set<String>`, enquanto a seleção de neurônios sensoriais fornecia `List<String>`.
- Corrigido o argumento com `.toSet()`; nenhuma alteração no protocolo, topologia, parâmetros ou código de produção.
- Commit de correção: `8de9f9f80655883483d760b99d0f80dd13c98f24`.
- A execução focal subsequente passou; os dois CSVs foram arquivados e analisados na seção de resultados.


## Resultado experimental — 2026-12-01

O mantenedor executou o teste focal com sucesso e arquivou os dois CSVs no caminho previsto. Foram confirmadas 18 condições e 288 linhas por sinapse (96 linhas por modo).

### Integridade do controle e instrumentação

- Controle sem plasticidade: 4.479 chegadas pré e 604 spikes pós observados; 0/96 pesos alterados.
- ALL_TO_ALL: 5.409 chegadas pré e 705 spikes pós.
- NEAREST_NEIGHBOR: 5.556 chegadas pré e 718 spikes pós.
- A amostra de IDs foi idêntica entre os modos para cada seed; o controle manteve todos os pesos exatamente em 1,0 nA.
- As taxas sensoriais médias foram praticamente idênticas entre condições (~18,50 Hz), enquanto a atividade associativa e motora foi maior nos dois modos plásticos do que no controle.

### Pesos observados

Média das 96 sinapses amostradas por modo, com peso inicial de 1,0 nA:

| Modo | Delta médio (nA) | Delta absoluto médio (nA) | Potenciação | Depressão | Sem mudança |
| --- | ---: | ---: | ---: | ---: | ---: |
| ALL_TO_ALL | +0,00868 | 0,01818 | 39 | 43 | 14 |
| NEAREST_NEIGHBOR | +0,01554 | 0,01676 | 73 | 9 | 14 |

ALL_TO_ALL apresentou delta médio positivo em quatro das seis seeds e negativo em duas. NEAREST_NEIGHBOR apresentou delta médio positivo nas seis seeds. Os deltas médios ALL_TO_ALL por seed variaram de −0,00440 a +0,03923 nA; NEAREST_NEIGHBOR, de +0,00514 a +0,03745 nA.

Por canal, NEAREST_NEIGHBOR mostrou potenciação líquida média nas quatro vias amostradas. ALL_TO_ALL foi heterogêneo, com delta médio levemente negativo no canal ASSOCIATIVE_UP e positivo nos outros três. Não se deve generalizar esses valores para toda a projeção.

### Limitações descobertas na revisão dos CSVs e do protocolo

1. **A amostra não é representativa por neurônio pré-sináptico.** A seleção toma as primeiras quatro sinapses por ID em cada canal. Em cinco seeds, as quatro sinapses de cada canal vêm do mesmo neurônio associativo; na seed 93106, o canal DOWN inclui dois neurônios. Portanto, são essencialmente quatro fontes pré-sinápticas por seed, não 16 fontes independentes. Os quatro alvos por fonte não eliminam esse viés.
2. **A plasticidade não foi restrita às 16 sinapses observadas.** StdpConfig foi aplicado à rede inteira; o observer filtra apenas quais eventos/pesos são reportados. Logo, as diferenças de atividade entre modos refletem STDP global em sinapses excitatórias, e os deltas amostrados são observacionais, não uma intervenção seletiva na projeção associativo→motora.
3. O protocolo usa estímulo sensorial artificial e periódico e drive espontâneo; não é o loop comportamental Target Reaching.
4. As seis seeds representam seis conectividades/fluxos semeados, mas não devem ser tratadas como amostras independentes de ruído neural. As métricas por condição são agregadas e não mostram distribuição completa por neurônio.
5. A auditoria não conta pares LTP/LTD individuais por sinapse; observa eventos pré/pós e delta líquido final.

### Interpretação e decisão

Neste protocolo, não se reproduziu a hipótese de depressão líquida generalizada da amostra associativo→motora. NEAREST_NEIGHBOR foi mais consistentemente potenciador que ALL_TO_ALL, e ambos vieram acompanhados de aumento médio de atividade associativa/motora em relação ao controle. Isso não estabelece que NEAREST_NEIGHBOR seja biologicamente superior, nem que a regra resolva a supressão comportamental anterior.

**Decisão:** encerrar ADR-0042 como auditoria exploratória concluída, sem alterar regras STDP, parâmetros, topologia ou runtime Android e sem reexecutar Target Reaching nesta rodada. Não abrir varredura. Se a investigação for retomada, o único próximo experimento justificável é uma auditoria causal corrigida: amostragem estratificada por múltiplos neurônios pré-sinápticos em cada canal e plasticidade seletiva restrita à projeção associativo→motora (mantendo controles globais pareados). Isso permitirá separar efeito local da projeção de mudanças de atividade causadas pela plasticidade no restante da rede. A implementação desse novo protocolo fica como proposta, não como trabalho iniciado.
