# ADR-0041 — Auditoria dos pares STDP efetivamente observados

- **Estado:** executada e analisada; sem alteração da regra STDP
- **Data:** 2026-12-01
- **Escopo:** instrumentação interna opt-in e experimento headless 1×1; sem alteração de parâmetros, topologia ou runtime Android

## Contexto

A ADR-0040 controlou pulsos externos, mas não registrou os eventos pré-sinápticos na chegada nem os spikes pós-sinápticos efetivamente produzidos. Essa diferença impede atribuir as mudanças de peso à ordem temporal pretendida. Também há uma ambiguidade de relógio no código: chegadas pré são processadas no início do passo corrente, enquanto `SpikeEvent` marca o spike pós no tick seguinte. O atualizador STDP usa traces discretizados por passo; precisamos medir qual convenção temporal reproduz a atualização observada antes de decidir qualquer mudança semântica.

## Hipótese e pergunta

O sinal líquido observado no ADR-0040 pode ser explicado pela diferença entre:
1. o tempo físico do evento: chegada pré em `tick × dt`, spike pós em `SpikeEvent.tick × dt`;
2. o índice de passo legado: chegada pré em `tick`, spike pós associado ao índice do passo de integração (`SpikeEvent.tick - 1`).

O teste não presume que uma convenção é correta. Ele reconstrói pares a partir dos eventos efetivos e compara ambas as convenções com a mudança de peso produzida pelo motor.

## Implementação

1. Adicionado `StdpEventObserver`, uma sonda interna e opt-in, que registra chegadas pré-sinápticas e spikes pós-sinápticos para IDs de sinapse selecionados.
2. A sonda é nula por padrão. A rede verifica o filtro antes de alocar o evento; nenhum evento diagnóstico é criado no caminho normal de produção.
3. Criado `StdpEffectiveEventAuditTest`: circuito mínimo de um neurônio pré, um pós e uma sinapse excitatória.
4. O protocolo injeta pulsos externos independentes nos dois neurônios, usa 20 ciclos por condição e verifica exatamente 20 spikes de cada lado, sem disparos extras.
5. Compara três cronogramas (PRE_THEN_POST, POST_THEN_PRE, JITTERED_BALANCED), seis seeds e os dois modos de pareamento, com cronogramas pareados entre modos: 36 condições.
6. Reconstrói pares all-to-all e nearest-neighbor em duas convenções de relógio e calcula LTP/LTD previsto por par.
7. Compara a previsão do índice de passo legado com a alteração real do peso. A tolerância de reconstrução é 1e-9 nA.
8. Gera `build/reports/experiments/stdp-effective-event-audit.csv`.

## Métricas

O CSV registra seed, padrão, pareamento, fingerprint, contagens reais de chegadas/spikes, pares causais/anticausais/neutros, LTP/LTD previstos em cada relógio, delta de peso observado e resíduos das duas reconstruções.

## Gate de execução

Executar somente:

```bash
./gradlew :core:neural:test --tests dev.snnsphere.neural.StdpEffectiveEventAuditTest
./gradlew :core:neural:test --tests dev.snnsphere.neural.StdpPairingModeSemanticsTest
```

Inspecionar as 36 linhas e confirmar:
- 20 chegadas e 20 spikes pós por condição;
- zero spikes não previstos;
- fingerprints distintos entre seeds e iguais entre os dois modos para o mesmo seed/padrão;
- reconstrução por índice de passo compatível com o delta observado dentro da tolerância;
- diferenças entre relógio físico e relógio legado, especialmente em pares próximos e no mesmo passo.

Arquivar o CSV em `docs/experiments/data/stdp-effective-event-audit/`.

## Decisão de escopo

**Não corrigir ainda** a convenção temporal, os traces, a seleção nearest-neighbor ou qualquer parâmetro. Primeiro revisar o CSV e determinar se a discrepância é apenas uma convenção discreta intencional ou um erro semântico em relação ao tempo físico de chegada/spike.

A etapa seguinte (auditoria recorrente focal na Sphere-500 V2, restrita a uma amostra de projeções associativo→motor) só será especificada após o resultado do microcircuito. Não executar Target Reaching, não fazer varredura, não ativar recompensa/homeostase e não alterar o runtime Android nesta rodada.

## Registro de implementação — 2026-12-01

- Inspecionados os caminhos de entrega de sinapses, integração neuronal, aplicação STDP all-to-all e nearest-neighbor.
- Identificada a necessidade de observar o tick físico do spike pós separadamente do índice de passo usado internamente pelo atualizador.
- Adicionado observer interno filtrável por ID de sinapse e sem alocação no caminho normal quando desativado.
- Adicionado experimento 1×1 com pulsos pré/pós independentes, cronogramas semeados e reconstrução independente dos pares.
- Nenhuma regra STDP, default, peso, constante temporal, topologia ou integração Android foi modificada.
- Execução local e decisão semântica permanecem pendentes do mantenedor.

## Limitações

- O microcircuito 1×1 valida relógio e contabilidade de pares; não representa recorrência nem a dinâmica Sphere-500.
- Os cronogramas semeados variam fases de estímulo, mas a rede permanece determinística.
- O observer é instrumentação interna de teste, não API pública de observabilidade.
- A reconstrução independente reproduz a ordem operacional do atualizador; não é, por si só, uma validação biológica da regra STDP.
