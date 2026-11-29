# ADR 0006: Ordem determinística dos passos da rede

- **Status:** Accepted for initial prototype
- **Date:** 2026-11-29

## Decision

Cada chamada de step avança exatamente um Δt fixo. A ordem lógica é:

1. Validar as correntes externas do passo.
2. Entregar eventos sinápticos agendados para o tick atual.
3. Somar corrente de base, corrente externa e correntes sinápticas de entrada.
4. Integrar cada neurônio uma vez.
5. Registrar spikes emitidos no fim do intervalo.
6. Agendar entregas futuras segundo delaySteps.
7. Decair as correntes sinápticas.
8. Avançar o relógio simulado e publicar snapshot imutável.

Nenhum spike pode propagar para outro neurônio no mesmo tick. O menor atraso é um passo. A ordem de inserção não pode alterar a causalidade.

## Rationale

Evita que o resultado dependa da ordem de iteração dos neurônios e simplifica reprodutibilidade, testes e inspeção temporal.

## Consequences

- Tempo simulado é inteiro em ticks; conversão para ms é tick × Δt.
- Atrasos são discretos.
- O scheduler externo pode controlar wall-clock sem alterar o resultado matemático de um número fixo de passos.
