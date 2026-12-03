# Experimento final — dinâmica recorrente e candidatos de amortecimento

- Data: 2026-11-30
- Plataforma: Kotlin/JVM, módulo `:core:neural`
- Teste: `FinalRecurrentDynamicsExperimentTest`
- Origem: CSV único gerado pelo teste e enviado pelo mantenedor
- Arquivo: `core/neural/build/reports/experiments/final-recurrent-dynamics.csv`
- Topologia: 500 neurônios; seeds 91106 e 91107
- Registros: 324 (9 variantes × 2 seeds × 18 janelas por seed/variante)
- Natureza: experimento determinístico de engenharia; não é validação biológica nem benchmark Android

## Validação do mantenedor

No Fedora 44, o mantenedor confirmou:
- `git pull --ff-only`: sucesso, fast-forward até `a14fe37c64d4111fa9564bd814e6285d21538635`;
- teste focal `FinalRecurrentDynamicsExperimentTest`: `BUILD SUCCESSFUL`;
- `:core:domain:test :core:neural:test`: `BUILD SUCCESSFUL`;
- `./gradlew test`: `BUILD SUCCESSFUL` (123 tarefas);
- `./gradlew assembleDebug`: `BUILD SUCCESSFUL`.

O CSV contém 324 linhas de dados, 25 colunas, dois seeds balanceados (162 linhas cada), sem valores ausentes. Todas as 18 execuções de pulso por variante/seed ativaram os alvos excitatórios selecionados.

## Resultados agregados

Médias calculadas sobre as 6 janelas de drive (duas seeds × três janelas) e 24 janelas de pulso (duas seeds × doze janelas) de cada variante.

| Variante | Drive 0.5 Hz | Drive 1.25 Hz | Pulso: taxa média | Pulso: fração ativa | Pulso: fração próxima do teto |
|---|---:|---:|---:|---:|---:|
| Baseline | 0.455 Hz | 1.125 Hz | 332.455 Hz | 1.000 | 0.993 |
| Fração E reduzida | 0.433 Hz | 1.025 Hz | 310.253 Hz | 0.996 | 0.768 |
| Conectividade E reduzida | 0.449 Hz | 1.069 Hz | 312.582 Hz | 0.999 | 0.785 |
| Conectividade I aumentada | 0.436 Hz | 1.055 Hz | 326.583 Hz | 0.999 | 0.938 |
| Peso E reduzido | 0.448 Hz | 1.070 Hz | 296.665 Hz | 0.999 | 0.611 |
| Peso I aumentado | 0.445 Hz | 1.075 Hz | 328.275 Hz | 0.999 | 0.948 |
| Decaimento mais rápido | 0.460 Hz | 1.137 Hz | 322.114 Hz | 1.000 | 0.874 |
| Atraso maior | 0.457 Hz | 1.134 Hz | 331.944 Hz | 1.000 | 0.991 |
| Amortecimento combinado | 0.396 Hz | 0.813 Hz | 0.059 Hz | 0.015 | 0.000 |

Taxas em Hz/neuron. “Próxima do teto” corresponde à métrica do teste baseada no limite refratário configurado.

## Evolução temporal após o pulso

- **Baseline:** as duas seeds começam em aproximadamente 329.5–329.6 Hz na primeira janela e ficam perto de 332.6–332.8 Hz nas janelas seguintes. A fração próxima do teto permanece em 0.99.
- **Redução isolada do peso excitatório:** é a alteração isolada com maior redução da saturação, mas ainda sustenta aproximadamente 297 Hz em média, com fração próxima do teto de 0.611. Não estabiliza a rede.
- **Redução isolada da fração E ou conectividade E:** reduz a atividade extrema, mas ainda mantém cerca de 310–313 Hz e 0.768–0.785 de fração próxima do teto.
- **Aumento isolado da conectividade/peso inibitório, decaimento mais rápido ou atraso maior:** todos mantêm atividade pós-pulso muito alta (aproximadamente 322–332 Hz). Nenhum resolve a saturação.
- **Amortecimento combinado:** em ambas as seeds, a primeira janela após o pulso tem taxa de 0.70–0.71 Hz e as janelas seguintes ficam em zero; nenhum neurônio chega perto do teto. Os 87 alvos excitatórios foram ativados pelo pulso em cada seed. É a única variante testada que interrompeu a propagação autossustentada após a perturbação.

## Interpretação

1. A rede baseline não está simplesmente operando com drive espontâneo excessivo: nos protocolos de drive baixo, suas taxas acompanham a entrada e não saturam. O problema crítico aparece quando uma perturbação breve ativa a dinâmica recorrente.
2. Alterações isoladas nos parâmetros testados reduzem a severidade em graus diferentes, mas não impedem o regime saturado após o pulso.
3. A combinação de menor fração excitatória, menor conectividade E, maior conectividade I, menor peso E, maior peso I, decaimento mais rápido e atraso intermediário conteve a propagação nos dois seeds. É o melhor candidato de estabilização entre os nove cenários testados.
4. O resultado combinado é forte o suficiente para orientar a próxima implementação, mas não demonstra estabilidade universal: foram avaliados apenas dois seeds, uma topologia por seed e uma combinação específica de parâmetros.
5. A variante combinada também reduz as taxas nos protocolos de drive (0.396 Hz a 0.5 Hz e 0.813 Hz a 1.25 Hz). Isso deve ser considerado na implementação: evitar saturação não basta se a rede se tornar pouco responsiva.
6. A taxa de 0.059 Hz na variante combinada é a média de todas as janelas pós-pulso, incluindo a primeira janela que contém a ativação do pulso. As janelas posteriores são silenciosas; não interpretar essa média como atividade contínua residual.

## Direção de implementação

Encerrar a rodada ampla de investigação e implementar a combinação de amortecimento como uma configuração candidata isolada e reversível, sem promovê-la automaticamente ao runtime. Preservar baseline e permitir comparar as duas configurações com os mesmos testes. Validar primeiro o comportamento do core; depois avaliar integração e resposta sensório-motora. A aceitação deve exigir simultaneamente ausência de saturação autossustentada e atividade/responsividade útil nos protocolos de drive e estímulo.

## Limitações

- Duas seeds são uma verificação inicial de sensibilidade, não uma amostra estatística suficiente para generalização.
- Os parâmetros foram alterados em conjunto na variante combinada; este teste não separa a contribuição causal de cada componente nem identifica interações individuais.
- A fração excitatória reduzida altera os tamanhos absolutos das populações E/I.
- O protocolo de pulso é uma perturbação artificial sincronizada de 32 nA, não uma calibração de estímulo sensorial.
- Não foram avaliados outros padrões de estímulo, durações, topologias, tamanhos de rede, desempenho Android, causalidade sensório-motora, aprendizagem ou validade biológica.
- Nenhuma configuração do runtime Android, corrente sensorial, decoder, política motora ou ativação de plasticidade foi alterada nesta bateria.
