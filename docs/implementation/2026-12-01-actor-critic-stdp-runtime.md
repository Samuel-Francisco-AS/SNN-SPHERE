# Registro de implementação — Actor–Critic–STDP no Runtime Android

- Data: 2026-12-01
- Branch: `feat/neural-plasticity-learning`
- Commit-base conhecido antes da intervenção: `8ac249714f930961677a0971a778ebbc0f0cd49f`
- Decisão arquitetural: ADR-0047

## Atividades realizadas

1. Inspecionados o serviço Android, o scheduler neural, os encoders sensório-motores, o decoder competitivo, o Critic TD(0), a tarefa Target Reaching, a configuração STDP e a modulação por recompensa.
2. Confirmado que o serviço usava o decoder motor legado e não enviava transições ao Critic nem recompensa aos traços de elegibilidade.
3. Alterado `NeuralSimulationService` para construir a rede Sphere-500 V2 com `StdpConfig` e `RewardModulationConfig` ativos, ambos com limites de peso.
4. Substituído o readout motor legado por `CompetitiveMotorDecoder`, mantendo as quatro populações motoras explicitamente tipadas.
5. Ligado `SensorimotorStateEncoder` ao estado corporal e a uma sequência determinística de quatro alvos no habitat.
6. Ligada a recompensa derivada de `TargetReachingTask` ao Critic TD(0). O erro TD limitado a [-1, 1] é encaminhado a `SimulationScheduler.applyReward`; não é injetado como corrente.
7. Adicionados logs de diagnóstico de aprendizagem em builds DEBUG, incluindo distância, recompensa, valor, erro TD e número de sinapses modificadas.
8. Evitada a reinicialização concorrente do atuador entre o coletor de frames e o loop motor: episódios avançam para o próximo alvo a partir da posição atual.

## Decisões e limites

- Os parâmetros de plasticidade são conservadores e provisórios; não foram calibrados em dispositivo.
- O Critic ainda não tem persistência própria. Apenas o estado sináptico continua coberto pelo snapshot existente. Isso permanece como pendência explícita.
- O decoder competitivo seleciona ações a partir das taxas das populações motoras; a adaptação ocorre indiretamente pela plasticidade das vias sinápticas.
- Nenhuma alegação de melhoria comportamental é feita nesta etapa.

## Commits desta intervenção

- `09b4eec692cfa65615cadb5fe5f7e9a916825ef5`: primeira ligação Actor–Critic–recompensa–STDP no serviço Android.
- `789ed210cb5520382b57b8a434328d3808e3ea9c`: mantém os episódios contínuos e elimina reset concorrente do atuador.

## Validação pendente

Executar no Fedora:
```bash
./gradlew :core:domain:test :core:neural:test :app:assembleDebug
```

Em seguida, instalar o APK no dispositivo, iniciar o Runtime e observar logs `LEARNING`, estabilidade, atividade motora e checkpoints. O build e a execução em dispositivo não foram executados pela integração remota; dependem do ambiente local do mantenedor.

10. Adicionado `CriticStateFileStore` no app Android: arquivo binário atômico independente, versão explícita, CRC32, validação de tamanho/conteúdo e restauração junto ao estado sináptico.
11. Checkpoints periódicos, pausa e encerramento agora persistem também os pesos do Critic.
12. Corrigido o diagnóstico do Actor para consumir `populationActivity` do resultado competitivo, em vez da propriedade do decoder legado.

## Commits adicionais

- `b1f95e48eabe4a15607b2eadd4e8cc7a840b399f`: snapshot/restore validado e thread-safe do Critic.
- `7fca84440b949a5422a3267157335d59fe0944d1`: teste de restauração e rejeição atômica de snapshots inválidos.
- `61e7bc0cf1952e9a1421c85f5edf206c32fdd6b9`: armazenamento Android atômico do Critic com CRC32.
- `f94c83d6a16d45910ea9074bc9ca8479193e1d88`: restauração e checkpoint do Critic no serviço.
- `d52d6e4c84ff17a30388641946a52dd09fe99fc8`: diagnóstico do Actor adaptado ao decoder competitivo.
