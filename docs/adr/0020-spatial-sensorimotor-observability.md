# ADR-0020 — Observabilidade do circuito sensório-motor espacial

- Estado: Aceito
- Data: 2026-11-30
- Decisores: mantenedores do SNN-SPHERE

## Contexto

A primeira observação da percepção espacial no Moto G06 mostrou a Sphere repetindo o deslocamento diagonal inferior direito e permanecendo próxima ao limite do habitat. O smoke test confirmou a execução do app, mas não permitiu distinguir entre ausência de estímulo sensorial, estímulo sem resposta das células sensoriais ou atividade sensorial sem influência mensurável na saída motora.

Alterar a corrente de 32 nA, a topologia ou adicionar uma política externa de desvio antes de localizar a falha confundiria o experimento e poderia mascarar a ausência de acoplamento neural efetivo.

## Decisão

- Expor SpatialSensoryEncoding, com conjunto de neurônios recrutados e contagem por cada um dos 12 canais sensoriais.
- Preservar SpatialPerceptionEncoder.encode() como caminho simples usado em builds não-debug; o detalhamento adicional é consultado somente em builds DEBUG.
- Expor MotorPopulationActivity no NeuralMotorDecoder, com contagens de spikes por população (L/R/U/D) e taxas suavizadas em Hz; a coleta é opt-in e ativada pelo serviço somente em builds DEBUG.
- Agregar no serviço Android, em janelas de aproximadamente dez segundos de tempo de parede, recrutamento, estímulos aceitos, alvos neuronais, spikes sensoriais/motores, taxas, posição, velocidade e tick.
- Publicar snapshot agregado no dashboard e uma linha SPATIAL_DIAG por janela, somente em builds DEBUG.
- Tratar aceitação pelo ator como confirmação de agendamento, não como prova de aplicação da corrente.
- Capturar rejeições de estímulos sem cancelar o coletor.
- Não alterar corrente sensorial, topologia, decoder, política motora, STDP, homeostase ou recompensa.

## Consequências e limites

- É possível separar ausência de recrutamento, recrutamento sem estímulo aceito, estímulo aceito sem spikes sensoriais observados e spikes sensoriais sem atividade motora diferencial.
- Correlação temporal não demonstra causalidade.
- Contagens por canal são somas de amostras de recrutamento, não neurônios únicos.
- Instrumentação detalhada e painel são desativados em builds release.
- O comportamento emergente não recebe regra artificial de navegação ou evasão.

## Evidência no dispositivo

Nove amostras do painel DEBUG no Moto G06 estão registradas em [experimento de saturação sensório-motora](../experiments/2026-11-30-spatial-sensorimotor-saturation.md).

O encoder recrutou progressivamente posição direita/inferior e borda direita/inferior conforme a Sphere se aproximou de (0.80, 0.80). O ator aceitou estímulos a partir da terceira amostra. Entretanto, a segunda amostra já registrava 30.086 spikes sensoriais com zero estímulos espaciais aceitos e zero recrutamento. As taxas suavizadas das quatro populações motoras chegaram a aproximadamente 331–333 Hz.

A integração sensorial demonstrou recrutamento e aceitação, mas a eficácia causal sobre a saída motora não foi demonstrada. A atividade basal sensorial elevada e a saturação motora tornam plausível um regime saturado, sem identificar sua causa. A parada no limite pode ser explicada pela restrição mecânica do motor; não é evidência de evasão neural.

## Investigação automatizada

A primeira bateria determinística Kotlin/JVM foi implementada em SpontaneousRecurrentActivityExperimentTest. Ela compara quatro cenários (recorrência com drive de 2 Hz, recorrência com 0,5 Hz, recorrência sem drive e controle desconectado com 2 Hz), usando seed fixa, 500 neurônios, janelas de 1.000 passos e relatório CSV gerado automaticamente. A especificação e os limites estão em [ADR-0021](0021-automated-spontaneous-recurrent-experiment.md).

A execução Gradle e a análise do CSV permanecem pendentes do mantenedor. Não alterar 32 nA, topologia do runtime ou política motora antes de interpretar os resultados controlados.

## Extensão do diagnóstico — perfil e estado global da rede (2026-11-30)

O painel e a linha `SPATIAL_DIAG` agora incluem:
- Perfil efetivamente selecionado no serviço Android (`BASELINE` ou `COMBINED_DAMPING`).
- Taxa populacional média em Hz/neuronio, calculada como total de spikes da janela dividido pelo número de neurônios e pelo tempo de simulação acumulado na janela.
- Fração de neurônios cuja taxa individual na janela alcança pelo menos 450 Hz. O indicador é `SATURATED` quando essa fração é >= 50%, `ELEVATED` quando >= 10% e < 50%, e `NOT_SATURATED` abaixo de 10%. O limiar individual de 450 Hz corresponde a 90% do teto aproximado de 500 Hz imposto pelo período refratário de 2 ms; esses cortes são heurísticas operacionais, não critérios biológicos.
- Estados sensoriais separados: `NO_STIMULI` ou `STIMULI_ACCEPTED`, e `NO_SPIKES` ou `SPIKES_OBSERVED`. Assim, ausência de entrada não é confundida com entrada aceita sem resposta sensorial observada.

A contagem de spikes por neurônio é mantida apenas durante a janela DEBUG de aproximadamente dez segundos e descartada após a publicação. Nenhuma dessas métricas demonstra causalidade nem substitui inspeção do comportamento no dispositivo.
