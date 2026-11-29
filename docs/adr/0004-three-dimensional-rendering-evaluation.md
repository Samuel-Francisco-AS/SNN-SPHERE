# ADR-0004 — Avaliação técnica do renderizador 3D

- Estado: **Aceito como processo; biblioteca ainda não selecionada**
- Data: 2026-11-29

## Contexto

A esfera tridimensional é requisito central. A escolha de renderizador afeta compatibilidade, consumo, tamanho do app, integração Compose e manutenção.

## Decisão

Não fixar dependência 3D antes de protótipo comparativo. Avaliar SceneView/Filament e alternativas compatíveis com fidelidade pretendida.

O protótipo demonstrará esfera realmente tridimensional, iluminação, material, olhos/boca, ciclo de vida e integração Compose. Medir tamanho do APK, CPU/GPU, memória, fluidez e compatibilidade em dispositivos de referência.

Compose seguirá responsável pela UI geral; renderizador será adaptador isolado.

## Alternativas

- Canvas/gradientes Compose: simples, mas pode não atingir volume 3D desejado.
- SceneView/Filament: candidato, sujeito a avaliação de manutenção, API e custo.
- Renderizador customizado: não escolher sem evidência de que solução mantida não atende.

## Consequências

Preserva requisito visual sem assumir dependência prematuramente. A fase de renderização não será concluída enquanto o volume 3D não for demonstrado e validado em dispositivo.
