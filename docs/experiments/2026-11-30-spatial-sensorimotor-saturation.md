# Experimento — saturação sensório-motora observada no Moto G06

- Data: 2026-11-30
- Plataforma: Android / Moto G06
- Build: DEBUG com painel de diagnóstico espacial
- Origem dos dados: nove janelas agregadas transcritas pelo mantenedor a partir do painel no dispositivo
- Finalidade: registrar evidência observacional e orientar a próxima investigação controlada
- Natureza: observação exploratória; não é benchmark nem experimento causal

## Dados brutos — métricas por janela

As contagens de spikes e as taxas motoras correspondem à janela de diagnóstico indicada pelo painel. A taxa motora é a estimativa suavizada mais recente, não a média aritmética dos spikes daquela janela.

| Amostra | Tick | Posição (x,y) | Velocidade (x,y) | Estímulos aceitos | Amostras-alvo | Spikes sensoriais | Spikes L/R/U/D | Taxas L/R/U/D (Hz) |
|---:|---:|---|---|---:|---:|---:|---|---|
| 1 | 210 | (0.50, 0.50) | (-0.001, 0.000) | 0 | 0 | 1,317 | 1,374 / 1,359 / 1,368 / 1,376 | 20.04 / 25.78 / 25.92 / 26.09 |
| 2 | 1,150 | (0.53, 0.54) | (-0.006, 0.006) | 0 | 0 | 30,086 | 31,565 / 31,656 / 31,490 / 31,561 | 285.71 / 286.53 / 285.98 / 285.62 |
| 3 | 2,080 | (0.60, 0.62) | (-0.006, 0.008) | 63 | 180 | 29,760 | 31,232 / 31,310 / 31,156 / 31,232 | 325.18 / 326.14 / 324.37 / 325.09 |
| 4 | 3,010 | (0.68, 0.69) | (-0.007, 0.007) | 93 | 875 | 29,760 | 31,233 / 31,310 / 31,157 / 31,233 | 331.34 / 332.31 / 330.52 / 331.24 |
| 5 | 3,870 | (0.75, 0.77) | (-0.008, 0.007) | 86 | 1,423 | 27,514 | 28,886 / 28,944 / 28,812 / 28,889 | 332.36 / 333.06 / 331.45 / 332.31 |
| 6 | 4,740 | (0.80, 0.80) | (~0, ~0) | 87 | 1,992 | 27,840 | 29,217 / 29,290 / 29,145 / 29,218 | 332.51 / 333.23 / 331.61 / 332.49 |
| 7 | 5,510 | (0.80, 0.80) | (~0, ~0) | 77 | 1,848 | 24,649 | 25,857 / 25,925 / 25,804 / 25,865 | 332.49 / 333.29 / 331.80 / 332.63 |
| 8 | 6,400 | (0.80, 0.80) | (~0, ~0) | 89 | 2,136 | 28,477 | 29,888 / 29,971 / 29,806 / 29,876 | 332.47 / 333.44 / 331.62 / 332.37 |
| 9 | 7,300 | (0.80, 0.80) | (~0, ~0) | 90 | 2,160 | 28,800 | 30,225 / 30,300 / 30,150 / 30,225 | 332.47 / 333.45 / 331.62 / 332.37 |

## Recrutamento sensorial por canal

Valores abaixo são somas de amostras de recrutamento ao longo de cada janela, não quantidades de neurônios únicos. Todos os canais não listados tiveram valor zero.

| Amostra | Posição direita | Posição inferior | Borda direita | Borda inferior |
|---:|---:|---:|---:|---:|
| 1–2 | 0 | 0 | 0 | 0 |
| 3 | 45 | 63 | 27 | 45 |
| 4 | 161 | 186 | 243 | 285 |
| 5 | 253 | 278 | 428 | 464 |
| 6 | 348 | 348 | 635 | 661 |
| 7 | 308 | 308 | 616 | 616 |
| 8 | 356 | 356 | 712 | 712 |
| 9 | 360 | 360 | 720 | 720 |

Os quatro canais de velocidade, assim como posição esquerda/topo e borda esquerda/topo, permaneceram em zero nas nove amostras.

## Leitura dos resultados

1. **A codificação espacial apresenta resposta coerente à posição.** À medida que x e y se aproximam de 0.80, aumentam os recrutamentos de posição direita/inferior e de proximidade das bordas direita/inferior. Os estímulos começam a ser aceitos na amostra 3, quando a Sphere já saiu da região central.
2. **A atividade sensorial elevada antecede a entrada espacial observada.** A amostra 2 registra 30,086 spikes sensoriais com zero estímulos espaciais aceitos e zero recrutamento nos canais. Logo, a atividade sensorial de base não pode ser atribuída somente aos estímulos espaciais medidos.
3. **As quatro populações motoras aproximam-se do teto de disparo.** O modelo usa passo de 1 ms e período refratário de 2 ms. Sob essa convenção, o menor intervalo entre spikes é 3 ms e o teto teórico é aproximadamente 333.33 Hz. Nas amostras 5–9, as quatro taxas ficam entre aproximadamente 331.45 e 333.45 Hz; pequenas diferenças entre estimativa suavizada e teto teórico são possíveis pela janela/estimador.
4. **A saída motora tem pouca diferenciação observável nesse regime.** Na amostra 9, direita-esquerda é cerca de 0.98 Hz e baixo-cima cerca de 0.75 Hz, apesar das quatro taxas estarem próximas do teto. Isso é compatível com o viés diagonal inferior direito observado, mas não demonstra uma resposta organizada à borda.
5. **A Sphere permanece em (0.80, 0.80) com velocidade aproximadamente nula.** Isso é compatível com a restrição mecânica do motor no limite do habitat. Não deve ser interpretado como evasão neural ou resposta sensorial.
6. **Os canais de velocidade não recrutaram células.** As velocidades observadas (~0.006–0.008 frações de habitat/s) são pequenas em relação ao máximo configurado (0.42). Com apenas oito células por canal e recrutamento quantizado, o sinal pode ficar abaixo do primeiro degrau. Isso aponta uma limitação de resolução/sensibilidade, não prova defeito de integração.

## Conclusão e limites

Os dados sustentam que o encoder produz recrutamento espacial coerente e que o ator aceita estímulos. Também mostram atividade sensorial intensa antes dos estímulos espaciais e atividade motora próxima ao limite imposto pelo período refratário. **Não demonstram que os estímulos sensoriais causam alteração da atividade motora nem que a rede aprendeu a evitar bordas.**

A hipótese prioritária é que a dinâmica basal/recorrente esteja levando a rede a um regime de atividade saturada, reduzindo a faixa dinâmica disponível para distinguir entradas sensoriais. Essa hipótese ainda precisa ser testada; os dados do dispositivo, isoladamente, não identificam a causa da saturação.

Não alterar por enquanto a corrente sensorial de 32 nA, a topologia, o ganho do decoder ou a política motora. Não adicionar evasão de borda codificada fora da SNN.

## Próxima investigação — automatizada no core, sem transcrição manual

A próxima bateria deve ser executada como experimento determinístico em testes Kotlin/JVM, com topologia e seed fixos e condições pareadas. O teste deve calcular e imprimir um relatório estruturado (CSV ou JSON) diretamente a partir dos eventos da rede, sem depender do painel Android ou de digitação manual.

Condições mínimas:
- controle com atividade espontânea e recorrência, sem estímulos sensoriais;
- recorrência sem atividade espontânea, mantendo a mesma topologia/seed sempre que a API permitir;
- atividade espontânea reduzida, com recorrência mantida;
- controle de referência com drive e parâmetros atuais, registrando a evolução temporal.

Métricas automatizadas por janela:
- taxa média da população e distribuição por neurônio;
- fração de neurônios acima de 90% do teto refratário;
- frações excitatória e inibitória separadas;
- atividade nas populações sensoriais e motoras;
- spikes por janela, mínimo/máximo/média das taxas;
- pesos sinápticos e valores não finitos;
- recrutamento/estímulos sensoriais, quando a condição incluir entrada espacial.

Critério: separar atividade basal já saturada, saturação dependente de recorrência e saturação dependente de drive espontâneo. Manter as condições comparáveis e não inferir causalidade de simples correlação. O relatório deve ser salvo como artefato do teste e/ou emitido em formato fácil de anexar; a validação Android será apenas complementar, não exigindo coleta manual campo a campo.

## Proveniência

Os valores acima foram fornecidos pelo mantenedor a partir de nove snapshots do painel DEBUG no Moto G06 em 2026-11-30. Nenhuma amostra foi reconstruída ou interpolada. As interpretações e o teto teórico são análises derivadas desses valores e das convenções de integração documentadas no modelo neural.
