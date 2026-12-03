# Atualização de fase — Neural Observatory 2D (2026-12-03)

**Branch dedicada:** `feat/neural-observatory-2d`  
**Status atual:** Etapa 1 concluída e aprovada pelo mantenedor após validação prática no Moto G06. Etapa 2 com primeira implementação publicada; validação local e no dispositivo pendente. Próxima prioridade: gravação e reprodução temporal da atividade neural.

- [Plano da fase Neural Observatory 2D](NEURAL-OBSERVATORY-2D-PLAN.md): trilha fixa de quatro etapas, sem subetapas.
- [ADR-0028 — Neural Observatory 2D](adr/0028-neural-observatory-2d.md): arquitetura da cena, isolamento e desempenho.
- [ADR-0029 — Atividade neural em tempo real](adr/0029-neural-observatory-live-activity.md): contrato e semântica da camada dinâmica.
- [Aceitação da Etapa 1 e início da Etapa 2](implementation/2026-12-03-neural-observatory-stage-1-acceptance-stage-2-start.md).
- [Primeira implementação da atividade neural em tempo real](implementation/2026-12-03-neural-observatory-stage-2-live-activity.md).
- [Dívida técnica de estabilidade em zoom-out](implementation/2026-12-03-neural-observatory-stage-2-device-instability.md).
- [Proposta de gravação e reprodução temporal](architecture/neural-observatory-temporal-recording-and-playback-proposal.md).
- [Primeiro núcleo temporal: buffer, eventos e relógio independente](implementation/2026-12-03-neural-observatory-temporal-core.md).

## Etapa 1 — concluída e aceita

- Anatomia 2D baseada na topologia real: IDs, populações, polaridades e sinapses direcionadas.
- Seleção, inspeção, pan/zoom e níveis de detalhe com agregação, adjacência e culling.
- Correções de zoom ancorado e continuidade das conexões selecionadas.
- Teste focal `NeuralStructureSnapshotTest`, compilação dos módulos afetados e `assembleDebug` foram executados com sucesso pelo mantenedor durante a validação da etapa.
- O mantenedor confirmou melhora significativa de desempenho após os refinamentos de culling no Moto G06. Aceitação prática registrada; não equivale a benchmark instrumentado.

## Etapa 2 — primeira implementação publicada; validação pendente

- `NeuralActivitySnapshot` e `NeuralNeuronActivity` publicados como contrato read-only de atividade observada.
- `SimulationController.neuralActivity` expõe a projeção por `StateFlow`.
- O serviço projeta `SimulationFrame.snapshot` e `spikesInWindow` existentes, sem segunda leitura da rede.
- A tela apresenta spikes por neurônio, potencial relativo, refratariedade, tick, tempo simulado, taxa e contagens com semântica distinta.
- A coleta de atividade pela tela só ocorre enquanto o observatório está visível; não há histórico ilimitado nem partículas persistentes.
- `NeuralActivitySnapshotTest` adicionado.
- Testes, compilação APK e validação no Moto G06 ainda precisam ser executados pelo mantenedor.

## Prioridade atual — gravação e reprodução temporal

A proposta arquitetural está aprovada e a primeira fatia do núcleo temporal foi publicada. O scheduler alimenta um buffer rolling de 10 segundos com snapshots e spikes reais, preservando tick e tempo simulado; captura inicia em RUNNING e congela em PAUSED/STOPPED. O buffer amostra estados a cada ~20 ms, limita snapshots a 512 e spikes a 50.000, expondo contadores de descarte. O relógio de reprodução oferece velocidades 0,1x, 0,25x, 0,5x e 1x, busca e direção reversa sem dependência ou chamada ao scheduler. Ainda faltam execução dos testes, integração de UI, medição de memória e validação no Moto G06. Ver [proposta arquitetural](architecture/neural-observatory-temporal-recording-and-playback-proposal.md) e [registro de implementação](implementation/2026-12-03-neural-observatory-temporal-core.md).

## Dívida técnica adiada

O tremor intermitente da câmera e as microengasgadas ao enquadrar a estrutura em zoom-out permanecem não resolvidos e não aceitos. Por decisão explícita do mantenedor, a investigação foi adiada para não bloquear o trabalho temporal. Ver [registro de instabilidade](implementation/2026-12-03-neural-observatory-stage-2-device-instability.md).

## Etapas futuras

- Etapa 3: plasticidade e mudanças reais de pesos/sinais de aprendizagem.
- Etapa 4: Actor, Critic e integração cognitivo-sensorimotora.
