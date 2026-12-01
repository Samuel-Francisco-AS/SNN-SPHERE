# ADR-0039 — Auditoria causal da STDP na projeção associativa→motora

- **Estado:** implementação publicada; execução local e análise dos CSVs pendentes
- **Data:** 2026-12-01
- **Escopo:** experimento focal em circuito de projeção isolado; nenhuma alteração no runtime Android

## Contexto e hipóteses

O experimento Target Reaching com plasticidade mostrou supressão motora sob STDP e STDP+recompensa. A auditoria matemática anterior confirmou os sinais e as magnitudes de pares isolados, mas não mediu a dinâmica acumulada de uma população nem a distribuição temporal dos pesos.

Esta etapa testa três hipóteses concorrentes, sem presumir que alguma delas esteja correta:

1. **Assimetria depressiva:** a razão A−/A+=1,2 produz mais depressão que A−/A+=1,0 sob o mesmo padrão de disparos.
2. **Acúmulo all-to-all:** o pareamento all-to-all produz alterações líquidas maiores que nearest-neighbor sob o mesmo padrão de atividade.
3. **Dependência de atividade:** sem entrada sensorial estruturada, a deriva espontânea é pequena ou inexistente, ou pode surgir da atividade de fundo.

A hipótese de estado absorvente só será considerada apoiada se os pesos se concentrarem empiricamente no limite inferior e a atividade motora cair. Delta médio negativo, isoladamente, não confirma saturação.

## Decisões de desenho

### Projeção isolada

O teste `StdpProjectionCausalityExperimentTest` constrói um circuito mínimo de oito neurônios: quatro fontes associativas e quatro alvos motores, ligados por uma projeção excitatória densa 4×4 (16 sinapses). Todas as sinapses presentes pertencem à projeção associativa→motora; portanto a plasticidade não pode alterar outras famílias de projeção.

As fontes representam a saída de um relé sensorial fixo, sem plasticidade. Pulsos externos são aplicados aos alvos motores antes dos pulsos nas fontes associativas; a projeção também pode provocar atividade motora subsequente. Esse protocolo produz oportunidades de pareamento pré→pós e pós→pré de forma controlada. É uma auditoria temporal da projeção, não uma simulação completa da V2 nem uma tarefa comportamental.

### Fatorial 2×2 e controle

Seis seeds reproduzíveis, 1.000 passos por condição e checkpoints a cada 100 passos:

| Condição | A−/A+ | Pareamento | Entrada estruturada |
| --- | ---: | --- | --- |
| A120_ALL_TO_ALL | 1,2 | All-to-all | Sim |
| A100_ALL_TO_ALL | 1,0 | All-to-all | Sim |
| A120_NEAREST | 1,2 | Nearest-neighbor | Sim |
| A100_NEAREST | 1,0 | Nearest-neighbor | Sim |
| NO_SENSORY_INPUT | 1,2 | All-to-all | Não; drive espontâneo 2 Hz |

A+ permanece em 0,01 nA; A− é 0,012 ou 0,01 nA; ambas as constantes temporais são 20 ms. Os pesos começam em 2,5 nA e o teto STDP é 10 nA. Homeostase e modulação por recompensa ficam desligadas. As condições estruturadas usam somente estímulos externos determinísticos e não usam drive espontâneo. O quinto braço desliga a entrada estruturada e usa drive espontâneo de 2 Hz para observar se atividade de fundo, por si só, produz deriva.

### Pareamento nearest-neighbor

Foi adicionado `StdpPairingMode`:
- `ALL_TO_ALL` permanece como padrão e preserva o comportamento histórico.
- `NEAREST_NEIGHBOR` é opt-in; cada evento pré ou pós pode participar de no máximo um par com o evento oposto mais recente ainda não pareado. Pares no mesmo tick permanecem neutros.

O modo novo tem teste determinístico que verifica potenciação causal, depressão anticausal e que um spike não seja reutilizado em múltiplos pares. A mudança é uma capacidade experimental do core, não uma ativação da plasticidade no aplicativo.

## Métricas e artefato

O teste gera `build/reports/experiments/stdp-projection-causality.csv`, com 300 linhas esperadas (6 seeds × 5 condições × 10 checkpoints). Cada checkpoint registra:
- taxa de disparo das populações associativa e motora;
- média, mínimo, máximo e percentis 10/50/90 dos pesos;
- fração de pesos no piso numérico (≤1e-9 nA);
- número de sinapses com variação líquida positiva/negativa no intervalo;
- soma das variações líquidas positivas e magnitude das negativas.

As contagens de sinapses potenciadas/deprimidas são **mudanças líquidas por sinapse entre checkpoints**, não contagens exatas de eventos LTP/LTD. A instrumentação não atribui cada evento de pareamento individualmente. Como o circuito contém apenas uma família de projeção, o CSV não separa sensor→associativo, recorrência e associativo→motor; essas famílias não existem neste microcircuito.

## Critérios de interpretação

- A comparação A−/A+ mantém o modo de pareamento fixo; a comparação all-to-all/nearest mantém a razão fixa.
- A fração no piso, distribuição e evolução temporal dos pesos são necessárias para avaliar saturação; média líquida não basta.
- Taxas motoras e associativas são observadas em janelas de 100 passos para relacionar alterações sinápticas com atividade.
- O controle sem entrada estruturada mede deriva sob drive espontâneo; não é uma condição de silêncio absoluto.
- O circuito é deliberadamente pequeno e artificial. Resultado positivo ou negativo não localiza sozinho a causa do colapso na rede Sphere-500 nem prova aprendizagem.

## Registro de implementação — 2026-12-01

1. Inspecionada a implementação atual: STDP excitatória aditiva, all-to-all por rastros exponenciais, atraso medido na chegada sináptica; sem homeostase ou recompensa neste protocolo.
2. Adicionado modo nearest-neighbor opcional, preservando `ALL_TO_ALL` como default.
3. Adicionado teste unitário de semântica do nearest-neighbor.
4. Adicionado experimento fatorial 2×2 mais controle sem entrada estruturada, com seis seeds e checkpoints automatizados.
5. Nenhum parâmetro de produção, topologia V2, decoder, encoder ou configuração Android foi alterado.
6. **Validação pendente:** o mantenedor deve executar o teste focal no Fedora e fornecer o CSV. Nenhum resultado empírico, BUILD SUCCESSFUL ou conclusão sobre estado absorvente é declarado nesta atualização.

## Próxima decisão

Após a execução, analisar se a assimetria e/ou o pareamento explicam a deriva no circuito isolado. Se houver saturação, a etapa seguinte será localizar se o fenômeno também ocorre na rede Sphere-500 com plasticidade seletiva apenas em associativo→motor. Se não houver saturação, não ampliar a varredura: revisar as diferenças entre o circuito isolado e o regime de rede do Target Reaching. Não implementar ainda R-STDP, homeostase, plasticidade inibitória ou novas projeções cruzadas.

STDP, recompensa e homeostase continuam desligadas no runtime Android.
