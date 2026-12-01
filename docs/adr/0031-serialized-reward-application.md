# ADR-0031 — Aplicação serializada de recompensa no scheduler

- **Estado:** Implementado; validação local pendente
- **Data:** 2026-11-30
- **Escopo:** completar a integração da plasticidade modulada por recompensa sem ativá-la no runtime Android.

## Contexto

O motor neural já implementa rastros de elegibilidade excitatórios, decaimento temporal, limites de magnitude e aplicação de recompensa. STDP e homeostase também existem como mecanismos opt-in. Entretanto, a rede é single-thread-confined e o SimulationScheduler é seu único proprietário durante a simulação contínua. Chamar diretamente o motor a partir de UI, sensores ou domínio violaria essa fronteira de concorrência.

A configuração de recompensa permanece opcional e desabilitada por padrão. Não existe ainda uma política comportamental que determine quando a Sphere merece reforço ou punição.

## Decisão

1. Adicionar SimulationScheduler.applyReward(RewardSignal), encaminhando o sinal por um comando do actor.
2. Serializar a aplicação com ticks, estímulos, importação/exportação de pesos e demais comandos de rede.
3. Retornar RewardApplicationResult com quantidade de sinapses modificadas e delta assinado agregado.
4. Permitir aplicação em sessão idle, pausada ou em execução; o actor aplica o sinal no ponto de ordenação em que recebe o comando.
5. Se RewardModulationConfig não estiver habilitada, propagar IllegalStateException ao chamador sem derrubar o actor.
6. A recompensa não injeta corrente, não cria estímulos e não avança o tick neural.
7. Não configurar STDP, homeostase ou recompensa no NeuralSimulationService; não introduzir recompensa automática, política de navegação ou alterações topológicas nesta etapa.

## Validação automatizada adicionada

- Aplicação positiva por meio do scheduler altera somente pesos elegíveis e retorna o resultado.
- O relógio neural não avança em consequência da recompensa.
- A operação pode ser executada em sessão pausada.
- A ausência de configuração propaga erro ao chamador e mantém o actor operacional.
- A execução focal, suíte global e build Android ainda dependem da confirmação local do mantenedor.

## Consequências e limites

A API fecha a fronteira de concorrência necessária para que uma camada superior forneça sinais avaliativos no futuro. Isso não constitui aprendizagem de tarefa: sem uma função de recompensa externa, a rede apenas acumula elegibilidade e aguarda avaliação. O runtime permanece sem plasticidade habilitada. A integração de domínio/UI, desenho de tarefa, atribuição de crédito, persistência do estado de elegibilidade e validação comportamental são etapas futuras.

## Histórico

- 2026-11-30: implementação do comando ApplyReward no actor e testes de integração no scheduler.
