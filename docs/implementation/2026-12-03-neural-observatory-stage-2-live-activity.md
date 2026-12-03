# Etapa 2 — primeira implementação de atividade neural em tempo real

**Data:** 2026-12-03  
**Branch:** `feat/neural-observatory-2d`  
**Status:** primeira implementação publicada; validação Gradle e Moto G06 pendente.

## Implementado

- Novo contrato de domínio `NeuralActivitySnapshot` e `NeuralNeuronActivity`, read-only por convenção, com validação de valores finitos, IDs únicos e consistência entre eventos de spike e neurônios únicos.
- `SimulationController.neuralActivity` expõe `StateFlow` separado da anatomia.
- `NeuralSimulationService` projeta cada `SimulationFrame` existente para o contrato de atividade. A fonte é o snapshot real de neurônios e a lista `spikesInWindow` do mesmo frame; não é feita uma segunda leitura da rede.
- Estado de ciclo de vida acompanha RUNNING/PAUSED/STOPPED/FAILED mesmo quando a simulação está pausada e não há novos frames.
- Neural Observatory mostra tick, tempo simulado, eventos de spike na janela, neurônios únicos que dispararam e taxa de spikes.
- Neurônios exibem halo quando houve spike na janela e anel âmbar quando estão refratários. O brilho codifica potencial de membrana relativo ao mínimo/máximo observado no frame; não presume limiar ou parâmetros LIF fixos.
- Ao selecionar um neurônio, a inspeção apresenta potencial em mV, tempo refratário e quantidade de eventos na janela.
- A tela coleta atividade somente enquanto o observatório está visível. A anatomia e a topologia não são alteradas.
- Adicionada suíte `NeuralActivitySnapshotTest` para semântica de contagens, consistência e validação.

## Isolamento e desempenho

A UI consome um `StateFlow` de valor mais recente, alinhado aos frames de observação do scheduler. Não coleta diretamente o SharedFlow de lotes, não mantém fila histórica e não cria animações de partículas sem limite. A projeção é limitada ao conjunto de neurônios do snapshot. A escala de potencial e o índice por ID são preparados uma vez por snapshot, não durante pan/zoom.

A visualização de spike representa que o neurônio emitiu um ou mais eventos na janela de observação; não afirma que um spike está propagando por uma sinapse específica. A contagem de eventos é distinta da contagem de neurônios únicos.

## Ainda pendente

- Execução dos testes e compilação Android pelo mantenedor.
- Validação visual e de fluidez no Moto G06 com atividade ligada.
- Verificação de atualização de potencial, spikes e estados de pausa/retomada em uma sessão real.
- Benchmark/instrumentação formal não foi executado; não há alegação de FPS ou custo medido.

## Próximo gate

O mantenedor deve executar `NeuralActivitySnapshotTest`, compilar `:feature:neural`, `:feature:entity` e `:app`, gerar APK Debug e validar a camada de atividade no Moto G06 antes de encerrar a Etapa 2.
