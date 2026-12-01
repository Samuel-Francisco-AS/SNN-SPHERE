# ADR-0040 — Auditoria STDP com sequências temporais semeadas e horizonte estendido

- **Estado:** executado e analisado; efeito do pareamento observado, isolamento da ordem temporal inconclusivo
- **Data:** 2026-12-01
- **Escopo:** experimento headless no microcircuito associativo→motor; sem alteração no runtime Android

## Contexto

A ADR-0039 mostrou que a política de pareamento altera o sinal líquido das mudanças de peso no protocolo controlado. Porém, as seis seeds das condições estruturadas geravam a mesma trajetória porque todos os estímulos eram fixos e o drive espontâneo estava desligado. O número de seeds, portanto, superestimava a replicação independente. Além disso, o horizonte de 1.000 passos não permitia avaliar a evolução em uma janela mais longa.

Esta rodada corrige a fonte de pseudorreplicação, manipula explicitamente a ordem temporal dos eventos e estende a observação para 5.000 passos.

## Desenho experimental

### Microcircuito

Mantém-se a projeção excitatória densa 4×4, com quatro neurônios associativos, quatro motores e 16 sinapses iniciadas em 2,5 nA. STDP é a única forma de plasticidade habilitada nas condições correspondentes. Homeostase e recompensa permanecem desligadas.

### Fatores

O fatorial principal combina:
- A−/A+ = 1,2 ou 1,0;
- pareamento ALL_TO_ALL ou NEAREST_NEIGHBOR;
- três padrões temporais.

Padrões temporais:
1. **PRE_THEN_POST:** estímulos associativos em fase aleatória 1–3 e motores em fase 9–11 de cada ciclo de 20 passos.
2. **POST_THEN_PRE:** ordem inversa, com jitter independente nas mesmas janelas.
3. **JITTERED_BALANCED:** fase independente e aleatória entre 1 e 18 para cada neurônio em cada ciclo; cada sinapse recebe uma mistura de ordens pré/pós ao longo do protocolo.

Cada combinação seed/padrão usa um cronograma pseudorrandômico próprio. Comparações entre A−/A+ e pareamento dentro da mesma seed/padrão reutilizam exatamente o mesmo cronograma (common random numbers), evitando confundir o efeito do fator com a diferença de estímulo. O teste registra fingerprint do cronograma, verifica que as seis seeds geram fingerprints distintos e que condições pareadas compartilham o mesmo fingerprint.

Dois controles complementares:
- **NO_SENSORY_INPUT:** sem estímulos estruturados, drive espontâneo de 2 Hz e STDP all-to-all.
- **PLASTICITY_DISABLED:** cronograma JITTERED_BALANCED, mesma rede e estímulos, mas sem STDP; pesos devem permanecer exatamente em 2,5 nA.

Total: 14 condições (12 fatoriais + 2 controles), seis seeds e 5.000 passos de 1 ms por execução.

### Amostragem

A coleta ocorre em 1.000, 3.000 e 5.000 passos. Os intervalos amostrados são, portanto, 1.000, 2.000 e 2.000 passos. Esperam-se 252 linhas (6 × 14 × 3).

Cada amostra registra:
- seed, condição, fatores temporais e fingerprint do cronograma;
- taxa associativa/motora no intervalo e spikes cumulativos;
- média, mínimo, máximo e percentis 10/50/90 dos 16 pesos;
- frações no piso e no teto;
- número de sinapses com delta líquido positivo/negativo e magnitudes líquidas por intervalo.

As contagens de sinapses continuam representando mudanças líquidas por sinapse entre checkpoints, não eventos individuais LTP/LTD. A instrumentação não contabiliza ainda cada par STDP individual.

## Testes de semântica

Foi separado um teste unitário focal para verificar:
- ALL_TO_ALL continua sendo o default histórico;
- NEAREST_NEIGHBOR não reutiliza um evento pré já pareado;
- no modo nearest-neighbor, o tempo pré é medido na chegada sináptica, respeitando o atraso, e não na emissão do spike de origem.

O experimento também verifica a invariância dos pesos no controle sem plasticidade, a finitude das métricas, a faixa das frações no piso/teto, os três checkpoints, a diversidade dos cronogramas entre seeds e a identidade dos cronogramas nas comparações pareadas.

## Critérios de análise e limites

- Comparar primeiro a direção temporal (pré→pós, pós→pré, misto) mantendo A−/A+ e pareamento fixos.
- Comparar ALL_TO_ALL e NEAREST_NEIGHBOR usando o mesmo cronograma.
- Comparar A−/A+ usando o mesmo cronograma e regra de pareamento.
- Avaliar evolução entre 1.000, 3.000 e 5.000 passos, incluindo piso/teto e taxas de disparo; média isolada não basta.
- O braço espontâneo é um controle de deriva de fundo, não silêncio absoluto.
- O microcircuito artificial não prova aprendizagem, não representa toda a Sphere-500 e não localiza sozinho a supressão motora do Target Reaching.
- Cronogramas distintos entre seeds corrigem a repetição determinística, mas não substituem replicação em topologias maiores nem a instrumentação direta de cada evento pareado.

## Registro de implementação — 2026-12-01

1. Expandido o experimento de 1.000 para 5.000 passos.
2. Substituídos os estímulos estruturados de fase fixa por cronogramas pseudorrandômicos semeados, com três padrões temporais explícitos.
3. Adotado desenho pareado por common random numbers: os fatores comparados na mesma seed/padrão recebem cronograma idêntico.
4. Incluídos controles sem entrada estruturada e sem plasticidade.
5. Checkpoints alterados para 1.000, 3.000 e 5.000 passos, com métricas intervalares e cumulativas.
6. Adicionados fingerprints para verificar diversidade entre seeds e equivalência entre condições pareadas.
7. Criado teste unitário dedicado para default, não reutilização de pares e temporização pela chegada sináptica.
8. Nenhum parâmetro de produção, regra default, topologia V2 ou runtime Android foi alterado.

## Gate de validação

Executar os testes focais no Fedora. A análise dos resultados e qualquer conclusão empírica permanecem pendentes até o CSV ser produzido e revisado. Preservar o relatório em `docs/experiments/data/stdp-projection-causality/`.

STDP, recompensa e homeostase continuam desligadas no runtime Android.


## Execução e análise dos resultados — 2026-12-01

O mantenedor executou os testes focais no Fedora com sucesso e arquivou o CSV de 252 linhas em `docs/experiments/data/stdp-projection-causality/`. As seis seeds possuem fingerprints distintos em cada padrão temporal; dentro de cada seed/padrão, as condições fatoriais compartilham o mesmo cronograma. Os controles também passaram: sem plasticidade, os 16 pesos permaneceram exatamente em 2,5 nA; sem entrada estruturada e com drive espontâneo de 2 Hz, a média final foi ≈2,4987 nA, sem deriva relevante.

### Resultados em 5.000 passos

Médias dos 16 pesos, agregadas pelas seis seeds:

| Padrão | Pareamento | A−/A+ | Peso médio final (nA) |
| --- | --- | ---: | ---: |
| PRE_THEN_POST | ALL_TO_ALL | 1,2 | 4,293 |
| PRE_THEN_POST | ALL_TO_ALL | 1,0 | 4,880 |
| POST_THEN_PRE | ALL_TO_ALL | 1,2 | 3,126 |
| POST_THEN_PRE | ALL_TO_ALL | 1,0 | 4,101 |
| JITTERED_BALANCED | ALL_TO_ALL | 1,2 | 2,083 |
| JITTERED_BALANCED | ALL_TO_ALL | 1,0 | 2,828 |
| PRE_THEN_POST | NEAREST_NEIGHBOR | 1,2 | 0,968 |
| PRE_THEN_POST | NEAREST_NEIGHBOR | 1,0 | 1,228 |
| POST_THEN_PRE | NEAREST_NEIGHBOR | 1,2 | 0,584 |
| POST_THEN_PRE | NEAREST_NEIGHBOR | 1,0 | 0,903 |
| JITTERED_BALANCED | NEAREST_NEIGHBOR | 1,2 | 1,555 |
| JITTERED_BALANCED | NEAREST_NEIGHBOR | 1,0 | 1,698 |

O padrão mais consistente é a diferença entre os modos de pareamento: ALL_TO_ALL terminou acima do peso inicial nas duas sequências ordenadas; NEAREST_NEIGHBOR terminou abaixo do peso inicial em todos os padrões. A razão A−/A+ = 1,0 reduziu a depressão ou elevou a potenciação em relação a 1,2, mas não mudou o sinal final das condições NEAREST_NEIGHBOR. No padrão jittered, a razão alterou inclusive o sinal líquido do ALL_TO_ALL: 1,2 produziu depressão moderada, enquanto 1,0 produziu potenciação moderada.

Nenhuma condição atingiu o piso ou o teto. No ALL_TO_ALL, as taxas associativas permaneceram próximas de 50 Hz; as taxas motoras foram próximas de 100 Hz nas sequências ordenadas e menores no padrão jittered. No NEAREST_NEIGHBOR, a taxa motora caiu ao longo do tempo e chegou a aproximadamente 50 Hz nas sequências ordenadas. Isso mostra que a mudança de peso também alterou a atividade do microcircuito.

A variação entre as seis seeds foi pequena nas condições ordenadas, embora os fingerprints confirmem cronogramas diferentes. As seeds representam variação de fase do estímulo em um sistema determinístico, não seis réplicas independentes de ruído neural.

### Interpretação e limite causal

O experimento demonstra que, neste microcircuito 4×4, a escolha entre ALL_TO_ALL e NEAREST_NEIGHBOR produz trajetórias de peso muito diferentes e que a razão A−/A+ modula a magnitude. Não demonstra, porém, que a ordem temporal pretendida foi isolada como causa do sinal líquido.

PRE_THEN_POST e POST_THEN_PRE descrevem a ordem dos pulsos de corrente externos, não uma sequência imposta de spikes efetivamente emitidos/chegadas pré e spikes pós. As taxas motoras observadas, por exemplo, excedem a frequência de estimulação direta de 50 Hz em várias condições, evidenciando spikes adicionais gerados pela dinâmica sináptica. Além disso, as constantes de traço de 20 ms são iguais ao período de 20 passos; no ALL_TO_ALL, contribuições de ciclos adjacentes podem se sobrepor. O CSV não registra histogramas de pares efetivos nem contagens individuais de eventos LTP/LTD, apenas deltas líquidos por sinapse entre checkpoints.

Assim, a interpretação de que ALL_TO_ALL potencia mesmo em POST_THEN_PRE e NEAREST_NEIGHBOR deprime mesmo em PRE_THEN_POST não deve ser atribuída diretamente à ordem externa dos pulsos. A discrepância é um limite do protocolo, não evidência de inversão da regra STDP.

### Decisão

1. Encerrar a rodada ADR-0040 como auditoria executada, com evidência forte de sensibilidade ao modo de pareamento, mas resultado inconclusivo quanto ao isolamento causal da ordem temporal.
2. Manter ALL_TO_ALL como default histórico e NEAREST_NEIGHBOR como opção experimental; não declarar nenhum dos dois superior em termos biológicos ou comportamentais.
3. Não alterar parâmetros, topologia, regras de produção ou runtime Android; não executar varredura e não avançar para Sphere-500 com base neste resultado.
4. Se a investigação for retomada, o próximo teste deve ser estritamente focal e instrumentar a sequência real de chegadas pré e spikes pós por sinapse, além de contar pares efetivos LTP/LTD. Deve demonstrar que os padrões de spikes realizados correspondem às ordens pretendidas antes de inferir causalidade temporal.

O resultado não explica sozinho a supressão motora observada no Target Reaching e não constitui evidência de aprendizagem funcional.
