# Neural Observatory — encerramento da Etapa 1 e início da Etapa 2

**Data:** 2026-12-03  
**Branch:** `feat/neural-observatory-2d`  
**Decisão do mantenedor:** Etapa 1 aprovada após validação no Moto G06; autorização para iniciar Etapa 2.

## Evidência de encerramento da Etapa 1

O mantenedor confirmou que as correções mais recentes produziram melhora significativa de desempenho no Moto G06, inclusive após as revisões de zoom alto. A etapa anatômica é considerada aceita para avançar. Esta aprovação é baseada em validação prática relatada pelo mantenedor; não equivale a benchmark instrumentado nem a uma medição formal de FPS/CPU/GPU.

A Etapa 1 entregou anatomia 2D baseada nos IDs e conexões reais, seleção, inspeção, pan/zoom e renderização adaptativa com agregação, adjacência e culling. As correções de câmera, continuidade de conexões e desempenho permanecem parte da implementação aceita.

## Escopo iniciado — Etapa 2

Adicionar uma camada de atividade em tempo real sobre a anatomia existente:
- spikes reais por janela de observação, ligados aos IDs reais;
- potencial de membrana e estado refratário por neurônio;
- métricas temporais e agregadas com semântica explícita;
- estados RUNNING/PAUSED/STOPPED/FAILED sem representar ausência de dados como silêncio neural;
- atualização visual limitada e buffers transitórios limitados.

O scheduler já oferece `SimulationFrame` via `StateFlow`, contendo `NetworkSnapshot`, `SimulationMetrics` e `spikesInWindow`. O snapshot contém potenciais e estado refratário. A implementação deve aproveitar esse contrato existente e não introduzir uma segunda coleta concorrente do motor para a UI.

## Restrições

- Nenhuma mudança na topologia, parâmetros LIF, pesos, scheduler, estímulos, política, Actor/Critic ou comportamento da Sphere para fins visuais.
- A UI não acessa a rede ou scheduler diretamente.
- Não manter fila ilimitada de spikes nem animar partículas sem limite.
- Não confundir quantidade de eventos com quantidade de neurônios únicos ativos.
- Não alegar propagação sináptica contínua a partir do simples registro de spikes.
- A camada dinâmica deve preservar a fluidez conquistada na Etapa 1.

## Próximo gate

Implementar contrato de atividade read-only no domínio, projeção dos frames reais pelo serviço, integração da camada dinâmica na tela e testes focais. Em seguida o mantenedor executará testes/compilação/APK e validará a atividade no Moto G06. A Etapa 2 só será encerrada após evidência de fidelidade, isolamento e desempenho no dispositivo.
