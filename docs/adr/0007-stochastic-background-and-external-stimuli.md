# ADR-0007 — Atividade espontânea estocástica e estímulos externos

- Estado: Aceito
- Data: 2026-11-29

## Contexto

A rede precisa combinar atividade espontânea e respostas a estímulos sem acoplar sensores, UI ou relógio de parede ao núcleo neural. A sequência aleatória também precisa ser reproduzível para depuração e experimentos.

## Decisão

- Usar um gerador de eventos de corrente de fundo baseado na probabilidade de evento de um processo de Poisson por passo: p = 1 - exp(-r × Δt).
- Injetar uma semente explícita no gerador; a mesma semente, ordem de neurônios e sequência de passos reproduzem a mesma série.
- Cada evento espontâneo aplica um pulso de corrente de um passo.
- Permitir estímulos externos agendados por tick, direcionados a um ou mais neurônios, com corrente constante e duração inteira em passos.
- Manter também a entrada imediata por passo já existente.
- Separar a semente da topologia da semente da atividade de fundo.
- O método reset() limpa estados e estímulos agendados, mas não reinicia o estado interno do gerador aleatório. Para repetir uma experiência desde o início, criar uma nova rede/instância com as mesmas sementes.

## Alternativas consideradas

- Ruído gaussiano contínuo: adiado; não representa diretamente eventos discretos e exige outra interpretação dos parâmetros.
- RNG global: rejeitado por dificultar reprodutibilidade e isolamento.
- UI escrevendo diretamente em neurônios: rejeitado por violar o limite arquitetural.

## Consequências

O mecanismo é determinístico quando semeado, mas a atividade resultante é estocástica. A aproximação não pretende reproduzir integralmente fontes biológicas de ruído. A taxa de eventos da fonte é expressa em Hz e o pulso em nA; ela não garante a taxa final de disparos, que também depende do estado do neurônio, período refratário e entradas sinápticas.
