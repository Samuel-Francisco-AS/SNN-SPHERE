# ADR 0005: Modelo inicial de dinâmica sináptica

- **Status:** Accepted for initial prototype
- **Date:** 2026-11-29
- **Decision owners:** SNN-SPHERE maintainers

## Context

O primeiro motor precisa propagar spikes de forma testável, determinística e barata para uma rede pequena/média. A implementação deve distinguir explicitamente conexões excitatórias e inibitórias, permitir atrasos e manter o núcleo independente do Android.

## Decision

Adotar inicialmente sinapses current-based com uma variável de corrente por conexão:

- Peso é magnitude não negativa em nA.
- Tipo EXCITATORY soma corrente positiva.
- Tipo INHIBITORY soma corrente negativa.
- Spike pré-sináptico agenda entrega após atraso inteiro de pelo menos um passo.
- Na chegada, a magnitude assinada é somada à corrente da conexão.
- A corrente decai exponencialmente com constante de tempo própria: I(t+dt) = I(t) exp(-dt/τsyn).
- O alvo recebe a soma das correntes de todas as sinapses de entrada.
- O scheduler neural entrega eventos no início de cada tick. Spikes gerados durante o tick só podem produzir entregas em ticks futuros.

## Consequences

### Positive

- Modelo explícito e fácil de explicar.
- Polaridade não depende de convenção escondida de sinal do peso.
- Atraso e decaimento podem ser testados separadamente.
- Fila de eventos é determinística e compatível com relógio de passo fixo.
- Cada sinapse tem estado independente.

### Trade-offs

- É uma aproximação current-based; não modela condutância dependente do potencial nem potenciais de reversão.
- Atrasos são quantizados em passos.
- Plasticidade sináptica e STDP ficam fora da primeira versão.
- O peso e a constante de decaimento exigem calibração experimental.

## Revisit when

Revisar ao introduzir validação de dinâmica biologicamente mais detalhada, plasticidade, múltiplas escalas temporais ou benchmark que justifique modelo conductance-based.
