# ADR-0032 — Escala homeostática multiplicativa e não saturante

- **Estado:** Implementado; validação local pendente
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
- Execução Gradle/Fedora após esta alteração pendente de confirmação do mantenedor.

## Consequências e limites

A regra reduz o risco de saturação sistemática causado pelo erro persistente. Não demonstra por si só estabilidade global, aprendizagem útil ou adequação biológica. A taxa-alvo, taxa de aprendizagem e demais parâmetros ainda exigem validação experimental controlada antes de qualquer ativação no runtime.

## Histórico

- 2026-11-30: substituída a aproximação aos limites por escala multiplicativa exponencial; adicionados testes determinísticos.
