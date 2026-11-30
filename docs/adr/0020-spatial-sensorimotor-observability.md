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
- Agregar no serviço Android, em janelas de aproximadamente dez segundos de tempo de parede:
  - amostras de recrutamento por canal;
  - número de estímulos sensoriais aceitos pelo ator da rede;
  - soma de alvos neuronais desses estímulos;
  - disparos observados nas 96 células sensoriais;
  - disparos e taxas suavizadas das quatro populações motoras;
  - posição e velocidade atuais da Sphere e tick da rede.
- Publicar um snapshot agregado no dashboard e emitir uma única linha SPATIAL_DIAG no Logcat por janela, somente em builds DEBUG. Não emitir eventos por tick nem atualizar a UI com cada amostra.
- Tratar a conclusão de scheduleStimulusForNextStep como confirmação de aceitação/agendamento pelo ator, não como prova de que a corrente já foi aplicada. Os disparos sensoriais são uma medida independente da resposta neural.
- Capturar e registrar rejeições de estímulos sensoriais sem cancelar o coletor de frames.
- Não alterar a corrente sensorial, topologia, decoder, política motora, STDP, homeostase ou recompensa nesta etapa.

## Alternativas consideradas

- Aplicar afastamento de borda diretamente ao comando motor: rejeitado por introduzir uma política externa e esconder se a SNN responde ao feedback.
- Aumentar a corrente sensorial de 32 nA: adiado até identificar se o sinal é recrutado, aceito e seguido por atividade sensorial.
- Registrar cada tick ou cada spike: rejeitado pelo volume de logs e custo adicional no dispositivo.
- Usar somente Logcat: insuficiente para o fluxo de validação sem ADB; por isso o mesmo snapshot agregado também é exibido em um painel compacto no app, somente em builds DEBUG.

## Consequências e limites

- É possível separar quatro situações: nenhum canal recrutado; recrutamento sem estímulo aceito; estímulo aceito sem spikes sensoriais observados; spikes sensoriais sem atividade motora diferencial observável.
- Correlação temporal entre atividade sensorial e motora não demonstra causalidade. A topologia recorrente e a atividade espontânea continuam sendo fatores de confusão.
- As contagens por canal são somas de recrutamento ao longo da janela, não contagens de neurônios únicos nem medida direta de corrente integrada.
- As contagens de spikes sensoriais e motoras são agregadas na janela de diagnóstico de aproximadamente dez segundos; as taxas motoras são as estimativas suavizadas mais recentes do decoder.
- Instrumentação detalhada e painel são desativados em builds release. O caminho normal de codificação sensorial permanece.
- O comportamento emergente não recebe regra artificial de navegação ou evasão.

## Validação da instrumentação

O usuário instalou a build DEBUG no Moto G06 e forneceu nove amostras do painel, registradas integralmente em [experimento de saturação sensório-motora de 2026-11-30](../experiments/2026-11-30-spatial-sensorimotor-saturation.md).

Principais evidências:
- O recrutamento de posição direita/inferior e de borda direita/inferior cresce conforme a posição se aproxima de (0.80, 0.80), demonstrando resposta coerente do encoder à posição.
- Estímulos espaciais aceitos aparecem a partir da terceira amostra. Isso confirma aceitação pelo ator, não aplicação causal nem resposta comportamental.
- Na segunda amostra, antes de qualquer estímulo espacial aceito e com recrutamento espacial zero, já foram observados 30.086 spikes sensoriais.
- As taxas suavizadas das quatro populações motoras chegam a aproximadamente 331–333 Hz e permanecem próximas desse patamar nas amostras finais.
- A Sphere permanece no limite inferior direito com velocidade aproximadamente nula. A restrição mecânica do motor é uma explicação suficiente para a parada; não há evidência de evasão neural.
- Os canais de velocidade não recrutaram células, provavelmente por resolução quantizada insuficiente para as velocidades pequenas observadas.

A integração sensorial demonstrou recrutamento e aceitação de estímulos, mas **a eficácia causal da influência sensorial sobre a saída motora não foi demonstrada**. A atividade motora próxima do teto e a atividade sensorial basal elevada tornam plausível um regime de saturação, mas não identificam sua causa.

## Próxima investigação

Automatizar a próxima bateria no módulo Kotlin/JVM, sem depender de coleta manual no aparelho:
- repetir condições determinísticas com seed e topologia fixas;
- comparar rede recorrente com drive espontâneo atual, recorrência sem drive espontâneo e drive espontâneo reduzido;
- medir taxa média e distribuição por neurônio, fração próxima do teto refratário, taxas excitatórias/inibitórias, atividade sensorial/motora e evolução temporal;
- emitir relatório CSV/JSON diretamente do teste, com métricas calculadas a partir dos spikes e pesos efetivos.

O dispositivo será usado como verificação complementar, não como fonte de dezenas de campos transcritos manualmente. Não alterar 32 nA, topologia ou política motora até a investigação controlada separar as fontes de saturação.

## Limites

O teto aproximado de 333.33 Hz decorre do passo de 1 ms e do período refratário de 2 ms (intervalo mínimo entre spikes de 3 ms). Taxas suavizadas do decoder podem diferir ligeiramente do limite nominal. Os dados de dispositivo são observacionais e não substituem um experimento controlado.