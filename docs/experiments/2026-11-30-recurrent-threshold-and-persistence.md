# Experimento automatizado — limiar recorrente e persistência após pulso

- Data: 2026-11-30
- Plataforma: Kotlin/JVM, módulo `:core:neural`
- Teste: `RecurrentThresholdAndPersistenceExperimentTest`
- Origem: CSVs gerados pelo teste e enviados pelo mantenedor
- Topologia: 500 neurônios, seed 91105, peso sináptico inicial 1.5 nA
- Varredura: três janelas de 1.000 passos por cenário
- Persistência: 12 janelas de 250 passos (3 s totais)
- Natureza: experimento determinístico de engenharia; não é validação biológica nem benchmark Android

## A — Varredura do drive espontâneo

Cada nível compara a topologia recorrente (probabilidade 0.08) com controle desconectado (0.0), usando a mesma seed e os mesmos demais parâmetros.

Médias calculadas sobre as três janelas:

| Drive (Hz/neuron) | Recorrente: taxa média (Hz/neuron) | Recorrente: fração ativa | Recorrente: fração >=90% teto | Desconectada: taxa média | Desconectada: fração ativa |
|---:|---:|---:|---:|---:|---:|
| 0.50 | 0.4427 | 0.3573 | 0.000 | 0.4773 | 0.3813 |
| 0.75 | 0.6580 | 0.4893 | 0.000 | 0.7260 | 0.5220 |
| 1.00 | 0.9000 | 0.5900 | 0.000 | 0.9920 | 0.6267 |
| 1.25 | 1.1620 | 0.6873 | 0.000 | 1.2747 | 0.7207 |
| 1.50 | 153.0707 | 0.9267 | 0.328 | 1.5207 | 0.7780 |
| 1.75 | 271.2753 | 1.0000 | 0.656 | 1.7573 | 0.8220 |
| 2.00 | 290.5340 | 1.0000 | 0.656 | 1.9947 | 0.8600 |

### Evolução temporal na faixa de transição

| Drive recorrente | Janela 1 (Hz) | Janela 2 (Hz) | Janela 3 (Hz) | Fração próxima ao teto por janela |
|---:|---:|---:|---:|---|
| 1.25 Hz | 1.194 | 1.118 | 1.174 | 0 / 0 / 0 |
| 1.50 Hz | 1.476 | 125.884 | 331.852 | 0 / 0 / 0.984 |
| 1.75 Hz | 150.192 | 331.802 | 331.832 | 0 / 0.984 / 0.984 |
| 2.00 Hz | 207.884 | 331.812 | 331.906 | 0 / 0.984 / 0.984 |

**Resultado central:** a transição aparece entre 1.25 e 1.50 Hz para esta seed e configuração. Em 1.50 Hz, a primeira janela permanece em atividade baixa, a segunda sobe para 125.884 Hz e a terceira chega a 331.852 Hz. Em 1.75 e 2.00 Hz, a escalada começa já na primeira janela. Portanto, o comportamento não é uma relação linear entre drive e taxa: há uma região de amplificação recorrente abrupta.

Os controles desconectados permanecem próximos do drive externo em todos os níveis (médias de 0.477 a 1.995 Hz) e não apresentam neurônios próximos do teto. Isso reforça a dependência da recorrência nesta configuração. O controle sem sinapses, porém, não é uma rede topologicamente equivalente.

Na condição recorrente de 1.50 Hz, as taxas excitatória e inibitória médias foram 152.992 e 153.387 Hz, respectivamente. Em 1.75 Hz foram 271.138 e 271.827 Hz; em 2.00 Hz, 290.378 e 291.160 Hz. As duas classes amplificam em conjunto; estes dados não isolam o mecanismo pelo qual a inibição deixa de conter a atividade.

## B — Persistência após pulso isolado

O drive espontâneo ficou em 0 Hz. Um pulso de 32 nA por um passo foi aplicado a 100 neurônios excitatórios (25% da população excitatória), no tick zero.

| Condição | Janela 1 (Hz) | Janela 2 (Hz) | Janela 12 (Hz) | Spikes totais em 12 janelas | Fração ativa após início |
|---|---:|---:|---:|---:|---:|
| Recorrente após pulso | 328.896 | 331.992 | 331.768 | 497,583 | 1.000 em todas as janelas |
| Desconectada após pulso | 0.800 | 0.000 | 0.000 | 100 | 0.000 após a janela inicial |

Na rede recorrente, os 100 alvos produziram os 100 spikes iniciais esperados. A primeira janela de 250 passos já acumulou 41,112 spikes e as 11 janelas seguintes permaneceram entre aproximadamente 331.768 e 332.232 Hz. A fração de neurônios ativos foi 100% em todas as janelas e 98.6% ficaram acima de 90% do teto de referência.

No controle desconectado, os mesmos 100 alvos dispararam na janela inicial; as 11 janelas posteriores registraram zero spikes. O contraste demonstra que a persistência observada depende da conectividade recorrente neste protocolo.

**Interpretação:** um pulso muito breve inicia atividade autossustentada por pelo menos os 3 segundos observados, sem drive espontâneo contínuo. Contudo, a dinâmica não se estabiliza em um regime moderado: entra quase imediatamente em saturação populacional. Isso demonstra persistência de atividade no modelo, não memória funcional, representação, consciência, intenção ou comportamento adaptativo.

## Conclusões e implicações

1. Para a topologia, pesos, seed e dinâmica testados, a faixa de transição está delimitada entre 1.25 e 1.50 Hz/neuron. Não é um limiar universal; outras seeds, topologias, pesos ou parâmetros podem deslocá-la.
2. A rede pode manter atividade após uma perturbação única com drive espontâneo zerado, mas o estado persistente medido é saturado.
3. A recorrência é o fator diferenciador nos controles pareados disponíveis; o controle desconectado não permite atribuir o efeito a uma classe específica de conexão ou a um mecanismo sináptico isolado.
4. Excitatórios e inibitórios saturam juntos. A presença de atividade inibitória, por si só, não garante contenção neste regime.
5. O resultado torna plausível que a atividade excessiva observada no dispositivo esteja relacionada a amplificação recorrente, mas não prova que a dinâmica do Android seja idêntica ao protocolo de teste. A configuração de drive, distribuição temporal de estímulos, agenda do serviço e execução real podem diferir.

## Limites

- Uma seed e uma topologia por condição; não é uma análise estatística entre redes independentes.
- O pulso é sincronizado e artificial, aplicado a 25% da população excitatória; não equivale a uma entrada sensorial espacial.
- A primeira janela do teste de pulso inclui o passo de aplicação inicial. As janelas seguintes demonstram claramente a persistência depois desse passo.
- A contagem de spikes em janelas discretas pode produzir taxas individuais ligeiramente acima da referência teórica nominal.
- Não foram medidos padrões temporais finos, ondas, ensembles, informação codificada, causalidade por sinapse ou diversidade de estados.
- O experimento não mede causalidade sensorial-motora nem comportamento no Moto G06.
- Nenhum parâmetro do runtime Android, corrente sensorial de 32 nA, decoder, política motora ou regra de aprendizagem foi alterado.

## Próxima etapa recomendada

Não aumentar a corrente sensorial nem introduzir evasão de borda codificada com base nestes resultados. A prioridade científica agora é investigar como sair do regime saturado sem simplesmente eliminar a recorrência: examinar separadamente ganho e distribuição de pesos excitatórios/inibitórios, atraso e decaimento sináptico, drive espontâneo e mecanismos de estabilização. Os próximos testes devem comparar múltiplas seeds e registrar séries temporais mais finas, mantendo os controles automatizados e os relatórios CSV.

## Validação

Em 2026-11-30, o mantenedor confirmou no Fedora 44:
- teste focal `RecurrentThresholdAndPersistenceExperimentTest`: `BUILD SUCCESSFUL`;
- `./gradlew :core:domain:test :core:neural:test`: `BUILD SUCCESSFUL`;
- `./gradlew test`: `BUILD SUCCESSFUL` (123 actionable tasks);
- `./gradlew assembleDebug`: `BUILD SUCCESSFUL`.

Os CSVs `recurrent-drive-threshold-sweep.csv` e `recurrent-pulse-persistence.csv` foram inspecionados e os resultados acima foram calculados diretamente deles.
