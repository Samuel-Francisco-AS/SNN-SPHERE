# ADR-0022 — Varredura do limiar recorrente e persistência após perturbação

- Estado: Aceito — implementado e validado no Fedora 44 (2026-11-30)
- Data: 2026-11-30
- Decisores: mantenedores do SNN-SPHERE

## Contexto

O experimento automatizado anterior encontrou saturação quase populacional com recorrência e drive espontâneo de 2 Hz, enquanto 0.5 Hz permaneceu em atividade baixa. O controle desconectado com 2 Hz não saturou. A bateria não localizou a transição nem testou se uma perturbação externa isolada poderia iniciar atividade persistente.

## Decisão

Adicionar `RecurrentThresholdAndPersistenceExperimentTest` em `:core:neural`, com duas experiências determinísticas e relatório CSV único.

### A — Varredura do drive

- 500 neurônios, seed de topologia 91105, peso inicial 1.5 nA.
- Níveis de drive: 0.5, 0.75, 1.0, 1.25, 1.5, 1.75 e 2.0 Hz por neurônio.
- Para cada nível, executar a topologia recorrente (probabilidade 0.08) e um controle sem sinapses recorrentes (probabilidade 0.0), mantendo seed, corrente de pulso espontâneo (32 nA) e demais parâmetros.
- Três janelas de 1.000 passos por cenário.
- Métricas: spikes totais, excitatórios/inibitórios, taxas populacional e por classe, fração ativa, fração acima de 90% do teto refratário teórico e maior taxa individual.

### B — Persistência após pulso

- Criar redes com drive espontâneo desligado, comparando a topologia recorrente (0.08) com o controle desconectado (0.0).
- Aplicar um único pulso de 32 nA durante um passo temporal a 25% da população excitatória (100 neurônios), com início no tick zero.
- Observar 12 janelas de 250 passos (250 ms por janela; 3 s no total), sem drive espontâneo após o pulso.
- Registrar as mesmas métricas e a quantidade de alvos e spikes no passo inicial.
- Assegurar que o pulso realmente ativa os 100 alvos e que o controle desconectado não produz spikes após a janela inicial. Não exigir persistência na condição recorrente: determinar se ela ocorre é o objeto da experiência.

A varredura escreve `build/reports/experiments/recurrent-drive-threshold-sweep.csv`; o protocolo de pulso escreve `build/reports/experiments/recurrent-pulse-persistence.csv`. Os arquivos são separados para impedir que a execução dos dois testes na mesma tarefa Gradle sobrescreva um dos relatórios. Cada teste imprime o caminho do CSV e resumos por cenário.

## Resultados e validação

Os resultados completos, com médias por condição, evolução por janela, protocolo de pulso e limitações, estão em [experimento automatizado](../experiments/2026-11-30-recurrent-threshold-and-persistence.md).

- A transição recorrente aparece entre 1.25 e 1.50 Hz/neuron nesta seed/configuração. Em 1.50 Hz, a taxa passa de 1.476 Hz na primeira janela para 125.884 Hz na segunda e 331.852 Hz na terceira.
- Os controles desconectados permanecem próximos ao drive externo e não saturam.
- Um pulso de 32 nA por um passo em 100 neurônios excitatórios, com drive espontâneo zero, inicia atividade recorrente que permanece por 3 s em aproximadamente 332 Hz, com 100% da população ativa. O controle desconectado dispara apenas os 100 alvos iniciais e depois permanece silencioso.
- O resultado evidencia persistência recorrente, mas em saturação extrema; não demonstra memória funcional, comportamento adaptativo ou validade biológica.
- O mantenedor confirmou o teste focal, os testes core, a suíte completa (123 tarefas) e `assembleDebug` com `BUILD SUCCESSFUL` no Fedora 44.

## Consequências e limites

- A varredura localiza a faixa de drive em que a atividade se altera, sem presumir antecipadamente um limiar ou uma transição abrupta.
- O controle desconectado é um controle de drive externo, não uma rede topologicamente equivalente.
- A perturbação usa um pulso sincronizado aplicado a uma fração da população excitatória; representa um protocolo experimental artificial, não uma entrada sensorial calibrada.
- Persistência após o pulso indica atividade sustentada no modelo sob essas condições, não consciência, intenção, comportamento adaptativo ou validade biológica.
- A bateria não modifica o runtime Android, a corrente sensorial, o decoder, a política motora ou os parâmetros de aprendizagem.
- A execução e os resultados numéricos permanecem pendentes de validação pelo mantenedor no Fedora 44.
