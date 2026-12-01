# ADR-0044 — Critic sensório-motor isolado com TD(0)

- Estado: Implementado; validação local pendente
- Data: 2026-12-01

## Contexto

O Actor competitivo (ADR-0043) foi aceito como baseline experimental após superar o decoder legado em benchmark pareado. A próxima etapa da trilha Actor-Critic é introduzir uma estimativa explícita de valor. Os resultados anteriores de STDP + recompensa não demonstraram aprendizagem funcional e mostraram que a recompensa existente não realiza atribuição temporal de crédito eficaz.

O Critic precisa ser validado independentemente antes de influenciar o Actor ou qualquer peso sináptico.

## Decisão

Implementar em `:core:domain` um Critic de valor linear com atualização semi-gradient TD(0):

- Estado de entrada: erro relativo ao alvo em X/Y e velocidade corporal X/Y, todos normalizados em [-1, 1].
- Vetor de características fixo com bias, erros assinados/absolutos, velocidades, distância normalizada e alinhamento erro-velocidade.
- Valor estimado limitado a [-1, 1]; pesos limitados por configuração para estabilidade numérica inicial.
- Alvo TD: recompensa + gamma × V(próximo estado), com bootstrap igual a zero em transição terminal.
- Atualização: w ← w + alpha × deltaTD × features(estado atual).
- Recompensa limitada a [-1, 1]; alpha em (0,1], gamma em [0,1].
- Snapshot defensivo de pesos para diagnóstico e reset explícito.

## Fronteiras

- O Critic não depende de classes da SNN, Actor, atuador ou Android.
- Nenhuma corrente neural, estímulo ou ação motora é produzida pelo Critic.
- Nenhuma plasticidade sináptica, elegibilidade, STDP, recompensa moduladora ou integração runtime é ativada.
- O chamador deve serializar evaluate/update/reset; o componente não promete segurança concorrente.
- A normalização do estado é contrato do chamador e deve permanecer idêntica em treino e avaliação.

## Validação exigida

Testes determinísticos devem cobrir:
1. valor e pesos inicialmente zero;
2. alvo terminal sem bootstrap;
3. bootstrap descontado em transição não terminal;
4. sinais positivos e negativos do erro TD;
5. convergência em direção a retornos terminais consistentes;
6. reset e snapshot defensivo;
7. rejeição de estados/recompensas/configurações inválidos.

A validação local ainda precisa ser executada pelo mantenedor. Nenhum resultado de teste é declarado nesta decisão.

## Próximo gate

Executar `SensorimotorTdCriticTest`. Se os testes passarem, revisar a semântica e aprovar o Critic isolado. Somente depois desenhar um experimento controlado de avaliação de valor/TD no Target Reaching, mantendo o Actor fixo. A integração com elegibilidade e plasticidade será uma etapa posterior e separada.
