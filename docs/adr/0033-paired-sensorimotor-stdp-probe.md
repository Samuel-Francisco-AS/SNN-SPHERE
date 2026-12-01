# ADR-0033 — Sonda pareada de STDP na Sphere 500

- **Estado:** Implementado; validação local e análise dos relatórios pendentes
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

## Histórico

- 2026-11-30: implementada a sonda pareada STDP vs baseline e geração de relatórios de atividade e pesos; validação local pendente.
