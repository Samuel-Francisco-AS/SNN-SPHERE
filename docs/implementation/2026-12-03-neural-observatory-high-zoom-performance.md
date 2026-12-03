# Neural Observatory — otimização de desempenho em zoom alto

**Data:** 2026-12-03  
**Branch:** `feat/neural-observatory-2d`

## Sintoma

Após corrigir o zoom ancorado e a continuidade das sinapses selecionadas, o mantenedor observou que o arraste voltava a apresentar delay conforme aumentava o zoom.

## Causa técnica identificada no caminho de desenho

No modo de detalhe, a implementação percorria a lista completa de sinapses em cada frame e criava um conjunto de pares de IDs para deduplicação, mesmo quando apenas uma pequena região da cena estava visível. Também reconstruía o conjunto de neurônios conectados ao selecionado por meio de `flatMap` durante cada desenho.

## Correção

- O modo de detalhe consulta listas de adjacência apenas dos neurônios visíveis.
- Cada aresta é desenhada uma vez: pelo endpoint de origem se este estiver visível; se a origem estiver fora da viewport, pelo endpoint de destino visível.
- As arestas incidentes ao neurônio selecionado com ambos os endpoints fora da viewport são desenhadas em uma passagem adicional pequena, preservando os segmentos que cruzam a viewport.
- Os IDs dos neurônios conectados a cada neurônio são pré-computados ao construir a cena, fora do Canvas.
- A topologia, as sinapses e seus endpoints permanecem intactos.

## Validação pendente

A alteração foi publicada remotamente, mas ainda não foi compilada pelo mantenedor nem medida no Moto G06. Verificar fluidez em zoom de 150%, 250% e 350%, com e sem seleção, incluindo pan contínuo e acompanhamento de arestas que atravessam a viewport.

Não declarar a regressão resolvida antes desses testes.
