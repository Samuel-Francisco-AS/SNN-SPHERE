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

## Validação

Validação automatizada pendente: testes focais do encoder/decoder, testes core, suíte Gradle e assembleDebug. Após instalar a build DEBUG no Moto G06, observar o painel no app e, se disponível, as linhas SPATIAL_DIAG no Logcat por alguns minutos em repouso no centro e durante aproximação/contato com bordas. Não concluir eficácia comportamental sem observar recrutamento, spikes sensoriais e variação motora em janelas comparáveis.