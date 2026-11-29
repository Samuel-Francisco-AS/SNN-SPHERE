# ADR-0003 — Android Compose e identidade visual

- Estado: **Aceito**
- Data: 2026-11-29

## Contexto

O produto será inicialmente Android. A experiência escolhida tem esfera tridimensional com olhos e boca, simulação contínua durante a sessão ativa e atividade espontânea combinada a estímulos externos. A interface deve ter fundo preto e acabamento visual cuidadoso.

My-CT, do mesmo proprietário, é referência madura de Kotlin/Jetpack Compose.

## Decisão

Usar Jetpack Compose e Material 3 para telas, navegação, controles e overlays. Centralizar tema, paleta, tipografia, formas e componentes reutilizáveis. A identidade própria será baseada em preto e azul, com a esfera como foco visual.

Usar My-CT como referência de padrões de engenharia — tema centralizado, componentes, navegação orientada a estado, animações delimitadas e semântica acessível — sem copiar sua identidade visual ou componentes de domínio.

## Alternativas

- Views XML: não escolhidas porque Compose é a stack preferida.
- Reutilizar tema dourado/industrial My-CT: rejeitado para preservar identidade distinta.
- Renderizar todo o aplicativo em cena 3D: rejeitado; Compose é mais apropriado para UI geral e acessibilidade.

## Consequências

UI declarativa e componentes consistentes. Recomposição e frequência de atualização precisam ser controladas. A renderização 3D será isolada e não forçará publicação de cada mutação neural.
