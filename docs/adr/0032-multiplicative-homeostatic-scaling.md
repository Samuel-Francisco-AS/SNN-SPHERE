# ADR-0032 — Escala homeostática multiplicativa e não saturante

- **Estado:** Implementado e validado no Fedora 44 pelo mantenedor
- **Data:** 2026-11-30

## Contexto

A implementação anterior calculava uma fração e movia cada peso excitatório diretamente em direção ao limite superior quando a frequência estimada ficava abaixo do alvo, ou ao limite inferior quando ficava acima. Isso transforma os limites de segurança em atratores: qualquer erro persistente pode levar gradualmente os pesos à saturação, em vez de manter uma escala relativa estável.

## Decisão

Aplicar escala multiplicativa exponencial:

`w_novo = clamp(w_atual * exp(eta * erro_normalizado * tempo_decorrido), w_min, w_max)`

O erro permanece limitado a [-1, 1]. A atualização é proporcional ao peso atual e preserva a razão entre pesos que compartilham o mesmo neurônio-alvo, salvo quando uma conexão encontra um limite configurado. Os limites continuam sendo proteções, não alvos dinâmicos.

A regra permanece restrita a sinapses excitatórias de entrada, preservando o escopo anterior. STDP e homeostase continuam desabilitadas por padrão e não são ativadas no serviço Android.

## Validação adicionada

- O teste de neurônio silencioso verifica o fator multiplicativo esperado.
- Um teste com dois pesos de entrada verifica a preservação da razão entre eles e confirma que uma atualização pequena não os empurra diretamente ao limite.
- Os testes existentes de redução em neurônios hiperativos, reset, limites compartilhados e configuração opt-in permanecem aplicáveis.
- Validação local confirmada em 2026-11-30: testes focais de `SpikingNeuralNetworkTest`, `RewardModulationTest` e `SimulationSchedulerTest`; `:core:domain:test :core:neural:test`; suíte completa `./gradlew test`; e `./gradlew assembleDebug`, todos concluídos com `BUILD SUCCESSFUL`.

## Consequências e limites

A regra reduz o risco de saturação sistemática causado pelo erro persistente. Não demonstra por si só estabilidade global, aprendizagem útil ou adequação biológica. A taxa-alvo, taxa de aprendizagem e demais parâmetros ainda exigem validação experimental controlada antes de qualquer ativação no runtime.

## Histórico

- 2026-11-30: substituída a aproximação aos limites por escala multiplicativa exponencial; adicionados testes determinísticos.
- 2026-11-30: mantenedor confirmou no Fedora 44 a aprovação dos testes focais, módulos core, suíte global e build Android. A primeira execução focada foi interrompida manualmente após demora prolongada; a repetição concluiu com sucesso. Uma execução intermediária dos módulos também foi refeita após demora, concluindo com sucesso. As execuções finais de core, suíte global e `assembleDebug` terminaram com `BUILD SUCCESSFUL`.
