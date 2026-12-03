# Neural Observatory — correções de câmera e continuidade de seleção

**Data:** 2026-12-03  
**Branch:** `feat/neural-observatory-2d`

## Problemas relatados

1. O zoom deslocava a câmera horizontalmente, com deriva oposta ao aproximar e afastar.
2. O culling de nós dificultava acompanhar as sinapses de um neurônio selecionado quando os destinos/origens saíam da região visível.

## Alterações

### Zoom ancorado

O gesto agora usa o centroide fornecido por `detectTransformGestures`. Primeiro calcula o ponto no espaço do mundo sob o centroide usando a escala anterior; em seguida aplica a nova escala e compensa a translação para manter esse ponto sob os dedos, somando o pan manual do gesto.

### Continuidade das sinapses selecionadas

- Criado índice de adjacência por neurônio a partir das arestas estruturais reais.
- Sinapses incidentes ao neurônio selecionado ignoram a amostragem visual intermediária e o culling comum.
- Na visão geral agregada, as sinapses individuais do neurônio selecionado são sobrepostas às relações agregadas.
- Nós conectados recebem destaque e uma margem espacial maior durante a seleção, entrando na viewport progressivamente conforme a câmera se move.
- A geometria permanece nas coordenadas verdadeiras da cena e o Canvas continua recortando o que está fora da viewport.

## Integridade

Nenhuma sinapse, neurônio, polaridade, identidade ou endpoint foi alterado. O índice de adjacência e as regras de desenho são auxiliares de visualização.

## Validação pendente

A alteração foi publicada remotamente, mas ainda requer compilação local, geração do APK e confirmação no Moto G06. Verificar:
- zoom in/out sem deriva em relação ao ponto de pinça;
- pan contínuo após zoom;
- seleção em zoom distante, intermediário e próximo;
- destaque de todas as sinapses incidentes do neurônio selecionado;
- entrada progressiva dos neurônios conectados ao mover a câmera ao longo das arestas;
- ausência de regressão de fluidez.
