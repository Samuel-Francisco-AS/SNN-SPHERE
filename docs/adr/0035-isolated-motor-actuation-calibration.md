# ADR-0035 — Calibração isolada da cadeia decoder–atuador

- Estado: Implementado; execução focal pendente
- Data: 2026-12-01
- Escopo: investigação da insuficiência de deslocamento observada no Target Reaching

## Contexto

O benchmark Target Reaching (ADR-0034) produziu deslocamentos muito pequenos em todas as condições. Antes de alterar a topologia neural, é necessário distinguir três hipóteses: (1) ganho/escala do decoder, (2) suavização e amostragem da taxa populacional em passos de 1 ms, e (3) dinâmica física do SphereMotor.

A inspeção do código mostra que o decoder calcula taxa observada como spikes / (tamanho da população × duração da observação), suaviza a taxa com constante temporal configurável e produz comando por tanh(diferença de taxas × outputGain). O harness Target Reaching usa população de 28 neurônios, janela de 1 ms, smoothing de 50 ms e outputGain 0,01. O SphereMotor usa aceleração máxima 1,4, velocidade máxima 0,42 e amortecimento 1,5 s⁻¹. A fórmula é dimensionalmente coerente, mas os efeitos combinados precisam ser medidos sob spikes discretos.

## Decisão

Adicionar `MotorActuationCalibrationTest` em `:core:domain`, sem modificar código de produção. O teste injeta padrões determinísticos e distribuídos de spikes em uma população motora de 28 neurônios, para taxas-alvo de 0, 0,5, 1, 2, 5, 10, 20, 40 e 80 Hz.

O protocolo conserva os parâmetros usados pelo benchmark:
- passo de simulação: 1 ms;
- duração: 2.000 passos (2 s);
- smoothing do decoder: 50 ms;
- outputGain: 0,01;
- SphereMotor com configuração padrão.

O gerador usa acumulador de fase a `taxa-alvo × tamanho da população × dt`, distribuindo cada spike em round-robin entre as 28 células; assim, a taxa configurada é a taxa média por neurônio, não a frequência agregada de eventos. O relatório `motor-actuation-calibration.csv` registra taxa de entrada, quantidade de spikes, taxa suavizada média, comando médio/pico, posição final, deslocamento, percurso e velocidade final. O objetivo é caracterizar a transferência de ponta a ponta do decoder/atuador sob atividade controlada, não escolher parâmetros nem demonstrar uma política neural.

## Hipóteses e interpretação

- Se a taxa suavizada acompanha a taxa-alvo, mas comando e deslocamento permanecem minúsculos, o gargalo está na escala de saída do decoder e/ou na dinâmica do atuador.
- Se a taxa suavizada não acompanha a taxa de entrada, investigar primeiro a discretização e a normalização temporal do decoder.
- Se comandos controlados produzem deslocamento claro e simétrico, o SphereMotor não é o gargalo primário; a investigação deve retornar à geração/transmissão de spikes motores na SNN.
- A calibração não altera topologia, pesos, parâmetros de produção ou runtime Android.

## Critério de encerramento

Executar o teste focal, analisar o CSV e comparar a resposta do atuador controlado com o deslocamento do benchmark. Só então decidir se a próxima etapa deve testar a transmissão neural direcional ou propor uma alteração isolada no decoder. Não abrir varredura ampla de parâmetros.

## Histórico

- `91a901c` — primeira inclusão do teste isolado de calibração.
- `f003050` — taxa suavizada média adotada como métrica para reduzir dependência da fase final do trem de spikes.
- `cf388c0` — corrigida a geração de spikes para respeitar taxa média por neurônio e distribuir eventos entre a população.
- `2026-12-01` — corrigida a chamada ambígua de `assertTrue` identificada na primeira compilação local; cabeçalho CSV alinhado à métrica efetivamente registrada (`mean_smoothed_rate_hz`).
