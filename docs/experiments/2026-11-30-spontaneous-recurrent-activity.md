# Experimento automatizado — drive espontâneo e amplificação recorrente

- Data: 2026-11-30
- Plataforma: Kotlin/JVM, módulo `:core:neural`
- Teste: `SpontaneousRecurrentActivityExperimentTest`
- Origem dos dados: CSV gerado pelo teste e enviado pelo mantenedor
- Topologia: 500 neurônios, seed 91104, probabilidade recorrente 0.08 (quando habilitada)
- Janela: 1.000 passos = 1 s simulado; 4 janelas por condição
- Corrente dos pulsos espontâneos: 32 nA
- Natureza: experimento determinístico de engenharia; não é validação biológica nem benchmark Android

## Resultados por condição

Médias calculadas sobre as quatro janelas de cada condição.

| Condição | Taxa média populacional (Hz/neuron) | Fração média ativa | Fração média >=90% do teto | Maior taxa individual (Hz) | Spikes totais |
|---|---:|---:|---:|---:|---:|
| Recorrência + drive 2 Hz | 326.7025 | 1.0000 | 0.9840 | 334 | 653,405 |
| Recorrência + drive 0.5 Hz | 0.4650 | 0.3645 | 0.0000 | 5 | 930 |
| Recorrência + drive 0 Hz | 0.0000 | 0.0000 | 0.0000 | 0 | 0 |
| Sem recorrência + drive 2 Hz | 2.0165 | 0.8700 | 0.0000 | 9 | 4,033 |

## Dados brutos por janela

| Condição | Janela | Ticks | Spikes totais | Excitatórios | Inibitórios | Taxa populacional (Hz) | Taxa excitatória (Hz) | Taxa inibitória (Hz) | Fração ativa | Fração >=90% teto | Máxima individual (Hz) |
|---|---:|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| Recorrência + 2 Hz | 1 | 0–1000 | 155,634 | 124,441 | 31,193 | 311.268 | 311.1025 | 311.93 | 1.000 | 0.984 | 315 |
| Recorrência + 2 Hz | 2 | 1000–2000 | 165,929 | 132,676 | 33,253 | 331.858 | 331.6900 | 332.53 | 1.000 | 0.984 | 334 |
| Recorrência + 2 Hz | 3 | 2000–3000 | 165,899 | 132,658 | 33,241 | 331.798 | 331.6450 | 332.41 | 1.000 | 0.984 | 334 |
| Recorrência + 2 Hz | 4 | 3000–4000 | 165,943 | 132,686 | 33,257 | 331.886 | 331.7150 | 332.57 | 1.000 | 0.984 | 334 |
| Recorrência + 0.5 Hz | 1 | 0–1000 | 224 | 186 | 38 | 0.448 | 0.4650 | 0.38 | 0.372 | 0.000 | 3 |
| Recorrência + 0.5 Hz | 2 | 1000–2000 | 214 | 170 | 44 | 0.428 | 0.4250 | 0.44 | 0.348 | 0.000 | 3 |
| Recorrência + 0.5 Hz | 3 | 2000–3000 | 239 | 196 | 43 | 0.478 | 0.4900 | 0.43 | 0.364 | 0.000 | 4 |
| Recorrência + 0.5 Hz | 4 | 3000–4000 | 253 | 207 | 46 | 0.506 | 0.5175 | 0.46 | 0.374 | 0.000 | 5 |
| Recorrência + 0 Hz | 1 | 0–1000 | 0 | 0 | 0 | 0.000 | 0.0000 | 0.00 | 0.000 | 0.000 | 0 |
| Recorrência + 0 Hz | 2 | 1000–2000 | 0 | 0 | 0 | 0.000 | 0.0000 | 0.00 | 0.000 | 0.000 | 0 |
| Recorrência + 0 Hz | 3 | 2000–3000 | 0 | 0 | 0 | 0.000 | 0.0000 | 0.00 | 0.000 | 0.000 | 0 |
| Recorrência + 0 Hz | 4 | 3000–4000 | 0 | 0 | 0 | 0.000 | 0.0000 | 0.00 | 0.000 | 0.000 | 0 |
| Sem recorrência + 2 Hz | 1 | 0–1000 | 1,015 | 809 | 206 | 2.030 | 2.0225 | 2.06 | 0.870 | 0.000 | 6 |
| Sem recorrência + 2 Hz | 2 | 1000–2000 | 999 | 816 | 183 | 1.998 | 2.0400 | 1.83 | 0.860 | 0.000 | 8 |
| Sem recorrência + 2 Hz | 3 | 2000–3000 | 1,010 | 832 | 178 | 2.020 | 2.0800 | 1.78 | 0.872 | 0.000 | 8 |
| Sem recorrência + 2 Hz | 4 | 3000–4000 | 1,009 | 807 | 202 | 2.018 | 2.0175 | 2.02 | 0.878 | 0.000 | 9 |

## Interpretação

1. **A condição recorrente com drive de 2 Hz satura quase toda a população desde a primeira janela.** A taxa média salta de 311.268 Hz na primeira janela para aproximadamente 331.8 Hz nas seguintes. Todos os 500 neurônios disparam em cada janela, e 98.4% ficam acima de 90% do teto teórico calculado pelo período refratário.
2. **O controle sem recorrência não satura.** Com o mesmo drive de 2 Hz e corrente de pulso, a taxa populacional fica entre 1.998 e 2.030 Hz; a maior taxa individual observada é 9 Hz e nenhum neurônio alcança 90% do teto. Em conjunto com a condição recorrente de 2 Hz, isso é forte evidência de amplificação dependente da conectividade recorrente nesta configuração experimental.
3. **Reduzir o drive para 0.5 Hz evita a saturação neste ensaio.** A taxa populacional fica entre 0.428 e 0.506 Hz, com aproximadamente 34.8–37.4% dos neurônios ativos por janela e nenhum próximo do teto. Isso sugere uma transição muito não linear entre as duas intensidades testadas; não localiza o limiar.
4. **Sem drive, a rede permanece silenciosa partindo do repouso.** Isso não testa se uma perturbação externa breve poderia iniciar atividade recorrente sustentada.
5. **Excitatórios e inibitórios saturam juntos na condição 2 Hz recorrente.** As taxas de ambas as classes aproximam-se do teto. O resultado mostra que a dinâmica inibitória presente não contém a saturação neste regime, mas não identifica sozinho o mecanismo sináptico responsável.

## Limites

- O controle sem recorrência remove as sinapses recorrentes; não é uma rede com conectividade pareada alternativa. A comparação isola o papel da recorrência de forma útil, mas não caracteriza quais conexões ou parâmetros geram a amplificação.
- A condição 0 Hz começa sem spikes. É necessário um ensaio de pulso breve seguido de drive zero para medir se a atividade iniciada decai ou persiste.
- Foram testados apenas 0, 0.5 e 2 Hz. Não há dados para estimar um limiar crítico entre 0.5 e 2 Hz.
- O teto teórico é uma referência derivada do passo temporal e período refratário; pequenas ultrapassagens na maior taxa individual (334 Hz versus teto nominal ~333.33 Hz) podem decorrer da contagem em janelas discretas.
- Este teste não mede causalidade sináptica individual, codificação espacial, resposta motora, comportamento no habitat ou desempenho do Moto G06.
- Nenhum parâmetro do runtime Android, corrente sensorial de 32 nA, topologia de produção, decoder, política motora ou regra de aprendizagem foi alterado por este experimento.

## Próxima etapa recomendada

Antes de ajustar o runtime ou a corrente sensorial, executar uma segunda bateria automatizada:
- varrer drive recorrente em valores intermediários entre 0.5 e 2 Hz (por exemplo 0.75, 1.0, 1.25 e 1.5 Hz), com a mesma seed e topologia;
- incluir controles sem recorrência nos mesmos níveis de drive;
- aplicar um pulso externo breve a uma rede sem drive espontâneo e então observar se a atividade decai, permanece ou cresce;
- manter as mesmas métricas por janela e registrar separadamente as classes excitatória/inibitória.

O objetivo é localizar a região de transição e distinguir atividade sustentada por drive externo de amplificação recorrente após uma perturbação inicial. Não adicionar evasão de borda codificada nem aumentar a corrente sensorial com base apenas nestes resultados.

## Proveniência

Os números foram lidos diretamente do arquivo `spontaneous-recurrent-activity.csv` gerado pelo teste e anexado pelo mantenedor em 2026-11-30. Médias e conclusões comparativas foram calculadas a partir das quatro janelas de cada condição; nenhum valor foi interpolado.
