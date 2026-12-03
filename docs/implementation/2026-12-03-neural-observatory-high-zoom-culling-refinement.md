# Neural Observatory — refinamento do culling em zoom alto

**Data:** 2026-12-03  
**Branch:** `feat/neural-observatory-2d`  
**Commit:** `450bfe40286ca7f4487593d9cb0ed80cf41ff92c`

## Sintoma

Mesmo após trocar a varredura global por listas de adjacência, o mantenedor ainda percebe atraso de pan entre 120% e 350% de zoom.

## Causa adicional identificada

A margem de overscan usada para manter nós conectados era expressa em unidades do mundo e permanecia fixa. Ao aumentar o zoom, essa margem ocupava uma área de tela cada vez maior, elevando o número de nós candidatos e suas listas de adjacência. Além disso, segmentos longos eram enviados para desenho mesmo quando estavam totalmente fora da viewport, deixando o clipping para o Canvas.

## Correção

- A margem de overscan agora representa pixels de tela (96 px durante seleção; 32 px sem seleção) e é convertida para unidades do mundo dividindo por zoom.
- Antes de desenhar uma aresta, um teste de interseção entre seu bounding box e a viewport expandida por 12 px descarta segmentos claramente fora da tela.
- Arestas selecionadas com ambos os endpoints fora do conjunto de nós visíveis continuam desenhadas se seu bounding box alcançar a viewport.

O teste de bounding box é conservador: pode manter algumas linhas que não cruzam realmente a tela, mas evita descartar linhas que cruzam. A estrutura neural original não é alterada.

## Validação necessária

Executar compilação e APK Debug e testar no Moto G06 pan contínuo em 120%, 200%, 275% e 350%, com e sem seleção. Registrar percepção e, se possível, perfil de frames. Esta alteração ainda não está validada no dispositivo.
