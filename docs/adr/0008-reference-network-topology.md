# ADR-0008 — Topologia inicial configurável de 200 neurônios

- Estado: Aceito
- Data: 2026-11-29

## Contexto

É necessário sair de uma rede vazia para uma configuração experimental concreta, mantendo a possibilidade de reproduzir e variar experimentos.

## Decisão

- Disponibilizar Network200Factory no módulo Kotlin/JVM.
- Criar 200 neurônios por padrão, identificados de forma estável.
- Usar 80% de neurônios excitatórios e 20% inibitórios por padrão.
- Gerar conexões direcionadas aleatórias, sem autoconexões, com probabilidade padrão de 0,08.
- A polaridade das sinapses de saída segue a classe do neurônio pré-sináptico.
- Controlar topologia por uma semente e atividade espontânea por outra semente derivada, com streams independentes.
- Expor parâmetros de quantidade, proporção excitatória, probabilidade de conexão, peso, atraso, decaimento e taxa/pulso espontâneo.

## Alternativas consideradas

- Topologia fixa codificada manualmente: rejeitada por dificultar experimentos.
- Conectividade total: rejeitada como padrão por custo e falta de justificativa.
- Divisão em regiões cognitivas nomeadas: adiada até existirem hipóteses funcionais e métricas que as justifiquem.

## Consequências

A rede é uma linha de base de engenharia, não um microcircuito biologicamente validado nem uma arquitetura cognitiva. A conectividade exata depende da semente. O número real de sinapses deve ser observado após a construção e medido em benchmarks no ambiente Fedora antes de otimizações ou alegações de escala.


## Evolução — população experimental de 500 neurônios (2026-11-29)

A decisão original de 200 neurônios como padrão permanece válida. A implementação atual mantém `DEFAULT_NEURON_COUNT = 200` e adiciona `LARGE_NETWORK_NEURON_COUNT = 500` como tamanho de experimento, aproveitando o parâmetro `neuronCount` já suportado pela factory. Com conectividade dirigida de 8%, o valor esperado é aproximadamente 19.960 sinapses. O teste `Network500ExperimentTest` verifica a configuração e uma execução curta com STDP + homeostase; sua validação no Fedora ainda está pendente. Esta evolução não autoriza alterar o runtime padrão: benchmark sustentado de CPU/memória no Moto G06 e o gate de desempenho em `docs/PERFORMANCE.md` continuam obrigatórios.
