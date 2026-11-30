# ADR-0013 — Estado sináptico mutável e trilha incremental de aprendizagem

- **Estado:** Aceito
- **Data:** 2026-11-29

## Contexto

A implementação inicial representa cada sinapse como configuração imutável, incluindo o peso inicial. Para suportar plasticidade, o motor precisa alterar pesos durante a simulação sem expor arrays ou referências mutáveis aos consumidores e sem introduzir alocações no caminho quente.

A evolução será feita em etapas: estado mutável, STDP, homeostase, expansão para 500 neurônios, modulação por recompensa, persistência e integração ao domínio.

## Decisão

1. `Synapse` continua descrevendo a configuração estrutural e o peso inicial da conexão.
2. `SpikingNeuralNetwork` é o proprietário exclusivo do peso efetivo durante a execução. O armazenamento usa `DoubleArray` indexado pela posição estável da sinapse.
3. O motor mantém um índice de ID para posição, usado apenas em operações de configuração/inspeção, fora dos loops por tick.
4. Consumidores consultam `SynapseStateSnapshot`, um valor imutável que não expõe o buffer interno.
5. A mutação é feita por `updateSynapticWeight`, com visibilidade `internal`, para que mecanismos do módulo neural possam atualizar pesos sem oferecer edição arbitrária aos módulos consumidores.
6. Pesos permanecem magnitudes finitas e não negativas; a polaridade excitatória/inibitória define o sinal aplicado à corrente.
7. `reset()` limpa estado dinâmico da simulação, filas e correntes, mas preserva os pesos efetivos. Reset de aprendizagem, quando necessário, será uma operação distinta e explícita.
8. A inclusão de sinapses continua suportada durante a simulação; o buffer de pesos cresce geometricamente junto aos demais buffers sinápticos.
9. Esta etapa não implementa regra de aprendizagem, limites biológicos, STDP, homeostase, recompensa, persistência ou mudança de topologia.

## Alternativas consideradas

- Tornar `Synapse.weightNanoAmps` mutável: rejeitada porque mistura configuração estrutural com estado de execução e permite mutação por qualquer detentor da referência.
- Usar `MutableMap<String, Double>` para os pesos: rejeitada no caminho de simulação por custo de lookup/boxing e alocação; o motor já usa índices inteiros e arrays primitivos.
- Expor um setter público: rejeitada para manter a autoridade de atualização dentro do módulo neural.
- Recriar a topologia após cada aprendizagem: rejeitada porque interrompe estado corrente, atrasos pendentes e identidade das conexões.

## Consequências

### Positivas

- O peso efetivo pode mudar sem substituir a sinapse nem alterar seus índices.
- O caminho de entrega consulta o peso atual no momento da chegada, inclusive para eventos que já estavam agendados.
- A API de inspeção publica somente um snapshot imutável.
- O armazenamento permanece compacto e alinhado à estratégia de desempenho existente.
- `reset()` não apaga silenciosamente aprendizagem acumulada.

### Custos e riscos

- A configuração inicial e o peso efetivo passam a ser conceitos distintos; snapshots e futura persistência devem deixar isso explícito.
- O índice de IDs exige manutenção sincronizada com a inclusão de sinapses.
- A mutação interna ainda precisa de política de limites e regras de atualização, entregues nas etapas seguintes.
- Persistir/restaurar pesos requer formato versionado e validação de topologia, ainda não definidos.

## Critérios de saída da etapa 1

- Peso efetivo armazenado separadamente da configuração `Synapse`.
- Leitura externa por snapshot imutável.
- Mutação interna validada para valores finitos e não negativos.
- Entrega sináptica usa o peso efetivo atualizado.
- `reset()` preserva os pesos efetivos.
- Testes cobrem polaridade, atualização, valores inválidos, IDs desconhecidos e preservação após reset.
- Testes Gradle e build Android executados pelo ambiente Fedora antes de considerar a etapa validada.

## Trilha aprovada

1. Estado sináptico mutável.
2. STDP e testes matemáticos.
3. Homeostase e limites de estabilidade.
4. Configuração/validação de 500 neurônios.
5. Aprendizagem modulada por recompensas.
6. Persistência do estado aprendido.
7. Integração com o domínio e atividades futuras.
