# ADR-0040 — Auditoria STDP com sequências temporais semeadas e horizonte estendido

- **Estado:** implementado; execução local pendente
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
