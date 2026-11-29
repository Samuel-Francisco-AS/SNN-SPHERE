# ADR-0004 — Avaliação técnica do renderizador 3D

- Estado: **Substituído por ADR-0011**
- Data: 2026-11-29

## Registro histórico

Este ADR estabeleceu o gate de avaliação técnica para o renderizador 3D. A decisão foi concluída e substituída pelo ADR-0011, que adota SceneView 4.18.0 sobre Google Filament.

As alternativas históricas foram Compose Canvas, SceneView/Filament e um renderizador customizado. A escolha final considera integração Compose, geometria 3D real, manutenção e isolamento do adaptador em `:feature:entity`.

Consulte [ADR-0011](0011-sceneview-filament-neural-identity.md) para a decisão vigente, implementação procedural, limitações e gates de validação.
