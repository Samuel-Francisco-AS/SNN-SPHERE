# ADR-0024 — Perfis selecionáveis para dinâmica recorrente

- Estado: Em validação experimental no Android — 2026-11-30
- Data: 2026-11-30
- Decisores: mantenedores do SNN-SPHERE

## Contexto

A bateria final (ADR-0023) mostrou que a configuração baseline pode entrar em atividade autossustentada próxima do teto refratário após um pulso breve. A combinação de amortecimento — fração excitatória 0.7, conectividade E/I 0.06/0.12, pesos E/I 1.0/2.0 nA, decaimento 3 ms e atraso de dois passos — extinguiu a atividade após o pulso em duas seeds. Entretanto, também reduziu a taxa de disparos nos protocolos de drive de 0.5 e 1.25 Hz.

A evidência é promissora, mas limitada a duas topologias semeadas e aos protocolos medidos. A configuração não deve substituir silenciosamente os parâmetros históricos. A ativação no Android será temporária e explicitamente destinada à validação de responsividade no Moto G06.

## Decisão

Introduzir `NetworkDynamicsProfile` no módulo `:core:neural`, com dois perfis nomeados:

- `BASELINE`: reproduz os parâmetros históricos da fábrica (fração E 0.8; conectividade E/I 0.08/0.08; pesos E/I 1.5/1.5 nA; decaimento 5 ms; atraso 1 passo).
- `COMBINED_DAMPING`: representa a combinação candidata observada na bateria final (fração E 0.7; conectividade E/I 0.06/0.12; pesos E/I 1.0/2.0 nA; decaimento 3 ms; atraso 2 passos).

`Network200Factory.create(seed, profile, ...)` cria redes a partir desses perfis. A sobrecarga de baixo nível existente permanece disponível para experimentos com parâmetros individuais, e as chamadas antigas mantêm exatamente o comportamento baseline por padrão.

A bateria automatizada `NetworkDynamicsProfileTest` verifica:
1. equivalência estrutural e de pesos entre a criação histórica padrão e o perfil BASELINE;
2. equivalência entre COMBINED_DAMPING e seus parâmetros explícitos;
3. comparação determinística em duas seeds: pulso de um passo com drive zero e três segundos de observação, além de resposta a drives de 0.5 e 1.25 Hz.

Critérios do teste: a baseline reproduz atividade persistente elevada após o pulso; COMBINED_DAMPING extingue os disparos após a janela inicial; e o perfil candidato mantém taxa populacional de pelo menos 0.2 Hz nos dois níveis de drive, abaixo de 10 Hz e sem neurônios próximos do teto refratário.

## Consequências

- A seleção de perfil é explícita e reversível no core.
- O perfil baseline continua sendo o padrão de compatibilidade.
- O `NeuralSimulationService` seleciona temporariamente `COMBINED_DAMPING` para validação no Moto G06; a factory e as chamadas legadas continuam com `BASELINE` como padrão.
- STDP, homeostase e modulação por recompensa permanecem independentes e inalterados.
- O teste usa seeds e critérios fixos; sucesso não constitui validação biológica nem garantia para todas as topologias.
- A seleção Android é reversível em um único ponto de composição. O perfil deve ser revertido para `BASELINE` se a validação não demonstrar atividade útil e responsividade sensorial.
- A persistência de pesos é isolada por perfil: `BASELINE` mantém o arquivo legado `learned-network-state.bin`; `COMBINED_DAMPING` usa `learned-network-state-combined-damping.bin`. Assim, snapshots de topologias diferentes não são restaurados entre si e o estado baseline existente não é sobrescrito.
- O serviço registra no Logcat o perfil efetivamente selecionado. A validação de build/testes e o comportamento no dispositivo ainda precisam ser confirmados pelo mantenedor.
