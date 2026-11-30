# ADR-0016 — Habitat visual geométrico da Sphere

- Estado: Aceito
- Data: 2026-11-29
- Decisores: mantenedores do SNN-SPHERE

## Contexto

A interface inicial apresentava somente olhos e boca neon em uma área escura. A próxima atividade planejada é a movimentação autônoma da Sphere, mas a primeira entrega deve estabelecer sua presença visual e um espaço de habitat sem antecipar ou simular decisões motoras.

A implementação anterior de geometria procedural 3D foi simplificada após avaliação no Moto G06. A nova composição deve permanecer leve, nativa de Compose e compatível com a identidade visual aprovada.

## Decisão

- Representar a Sphere como um corpo geométrico 2D arredondado, aproximadamente quadrado, com gradiente azul-escuro e contorno ciano discreto.
- Preservar os olhos e o sorriso neon existentes, reduzidos e renderizados em camada independente do corpo.
- Usar Compose Canvas, sem dependência de renderer 3D externo.
- Permitir uma oscilação vertical muito sutil, exclusivamente decorativa, para comunicar flutuação em repouso.
- Manter o corpo centralizado. Esta decisão não implementa deslocamento, aceleração, velocidade, colisão, percepção espacial ou controle neural.
- Manter o renderer como projeção visual. O futuro sistema motor deverá controlar posição por interface própria, sem misturar física, rede neural e desenho.

## Alternativas consideradas

- Reintroduzir SceneView/Filament: rejeitado nesta etapa por custo e histórico de avaliação visual no dispositivo.
- Manter somente a face sem corpo: rejeitado porque não estabelece uma forma física legível para a futura atividade motora.
- Implementar movimento real junto com o corpo: adiado para preservar a sequência incremental e permitir validar primeiro a identidade visual.

## Consequências

- A Sphere passa a ter uma silhueta corporal reconhecível antes da implementação do sistema motor.
- A face pode evoluir sem acoplar sua geometria à lógica de movimentação.
- O efeito de flutuação não deve ser confundido com comportamento aprendido.
- A validação visual, de acessibilidade e de custo de renderização no Moto G06 permanece necessária.
- As próximas etapas são sistema motor 2D, interface neural, percepção espacial, aprendizado motor e persistência dos padrões aprendidos.
