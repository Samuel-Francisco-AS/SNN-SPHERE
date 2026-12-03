# ADR-0033 — Sonda pareada de STDP na Sphere 500

- **Estado:** Executado; teste focal validado; suíte global e build Android validados no Fedora; validação combinada dos módulos core interrompida
- **Data:** 2026-11-30

## Contexto

Com a integração serializada de recompensa (ADR-0031) e a correção da homeostase multiplicativa (ADR-0032) validadas, a próxima etapa precisa observar plasticidade em uma configuração realista da Sphere 500 sem ativar mecanismos no serviço Android ou misturar vários mecanismos numa única intervenção.

A evidência sensório-motora anterior mostrou atividade sensorial e associativa, mas saída motora esparsa e insuficiente para afirmar política funcional. Não existe ainda uma tarefa comportamental validada nem uma função de recompensa fundamentada em sucesso/fracasso.

## Decisão

Adicionar `SensorimotorStdpExperimentTest`, uma sonda mecanística pareada que isola STDP excitatória:

- 500 neurônios, layout `sphere500()`, topologia `SPHERE_SENSORIMOTOR_V1` e dinâmica `COMBINED_DAMPING`;
- drive espontâneo de 2 Hz, corrente sensorial de 32 nA, passo de 1 ms;
- seis seeds pareadas (93101–93106);
- condições QUIET, FAST_RIGHT e FAST_LEFT;
- 250 passos de aquecimento e 400 passos de registro por cenário;
- comparação BASELINE (sem plasticidade) vs STDP (somente `StdpConfig()`, usando os defaults já existentes);
- homeostase e modulação por recompensa explicitamente desligadas em ambos os braços.

O teste utiliza o `SpatialPerceptionEncoder` de produção e mantém seed, condição, parâmetros de dinâmica e sequência sensorial iguais entre os braços. A ordem de execução é pareada por seed/condição.

## Métricas e artefatos

Dois CSVs são escritos em `core/neural/build/reports/experiments/`:

- `sensorimotor-stdp-summary.csv`: taxas por população, taxa individual máxima e fração acima do limiar operacional de 450 Hz;
- `sensorimotor-stdp-weights.csv`: distribuição agregada por tipo de sinapse e projeção, peso médio inicial/final, delta médio, maior delta absoluto e fração de conexões alteradas.

O teste verifica invariantes, não uma hipótese de aprendizagem predeterminada: o braço BASELINE deve preservar todos os pesos; o STDP atual não deve alterar pesos inibitórios; todas as métricas devem ser finitas e as frações permanecer em [0,1]. Uma resposta nula de STDP é um resultado válido e deve ser analisada, não transformada em falha artificial.

## Escopo e limites

Esta é uma sonda de mecanismo, não uma demonstração de aprendizagem comportamental. Não há recompensa, tarefa supervisionada, política motora ou critério de sucesso comportamental. A regra STDP atual modifica apenas sinapses excitatórias e não deve ser interpretada como plasticidade inibitória biologicamente completa.

Nenhuma configuração de plasticidade foi habilitada em `NeuralSimulationService`. A topologia, o perfil de dinâmica, o decoder, a corrente sensorial e a política motora de produção permanecem inalterados. A análise deve ser limitada aos relatórios e às seis seeds definidos; não abrir uma varredura ampla de parâmetros nesta etapa.

## Resultados observados (2026-11-30)

O mantenedor executou `./gradlew :core:neural:test --tests dev.snnsphere.neural.SensorimotorStdpExperimentTest`, com `BUILD SUCCESSFUL`.

- Foram geradas 36 observações de atividade (6 seeds × 3 condições × 2 modos) e relatórios de pesos por projeção.
- Nas seis condições QUIET, as taxas por população ficaram idênticas entre BASELINE e STDP, embora o relatório de pesos registre alterações pequenas. QUIET significa ausência de estímulo sensorial dirigido, não silêncio neural: o drive espontâneo de 2 Hz permanece ativo e pode gerar pares pré/pós-sinápticos.
- Nas 12 comparações rápidas (seis seeds × FAST_RIGHT/FAST_LEFT), a taxa associativa foi menor no braço STDP em todas as comparações. Média agregada calculada das linhas do resumo: 10,32 Hz no baseline e 9,57 Hz com STDP (diferença média de -0,75 Hz, aproximadamente -7,2%).
- A taxa sensorial permaneceu idêntica entre os modos em cada par. A taxa individual máxima observada foi 252,5 Hz; a fração de neurônios em ou acima de 450 Hz foi zero em todas as observações.
- Os pesos excitatórios mudaram; as sinapses inibitórias permaneceram inalteradas. As linhas de pesos apresentadas mostram maior alteração média na projeção SENSORY→ASSOCIATIVE; projeções ASSOCIATIVE→MOTOR apresentam deltas médios menores e mistos.
- O efeito consistente sobre a taxa associativa mostra que as alterações sinápticas influenciam a dinâmica, mas não demonstra melhora comportamental, codificação direcional nem aprendizagem de uma política motora. A STDP padrão tem depressão ligeiramente maior que potenciação (`aMinus=0.012 nA`, `aPlus=0.01 nA`), compatível com o viés depressivo observado, sem provar sozinha a causa de cada mudança.

A validação após a inclusão da sonda foi parcialmente concluída no Fedora: `./gradlew test` e `./gradlew assembleDebug` terminaram normalmente com `BUILD SUCCESSFUL`. A execução combinada `./gradlew :core:domain:test :core:neural:test` foi interrompida manualmente pelo mantenedor antes de sua conclusão; portanto, não há resultado final confirmado para esse comando nesta rodada. A interrupção não foi reportada como falha de teste e não invalida o teste focal `SensorimotorStdpExperimentTest`, que já havia concluído com sucesso. Os módulos core precisam apenas de uma reexecução dedicada para fechar esse gate.

## Histórico

- 2026-11-30: implementada a sonda pareada STDP vs baseline e geração de relatórios de atividade e pesos.
- 2026-11-30: teste focal executado com sucesso; resultados iniciais e limites de interpretação registrados.
- 2026-11-30: suíte global (`./gradlew test`) e `assembleDebug` concluídos com sucesso no Fedora; execução combinada dos módulos core interrompida manualmente, sem resultado final.
