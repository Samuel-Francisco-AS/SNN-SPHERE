# Implementação — núcleo temporal do Neural Observatory

**Data:** 2026-12-03  
**Branch:** `feat/neural-observatory-2d`  
**Status:** primeira fatia implementada no repositório; testes e validação no dispositivo pendentes.

## Escopo publicado

- `TemporalRecordingBuffer`: buffer rolling limitado por 10.000 ms de tempo simulado.
- Captura automática quando o scheduler entra em RUNNING; congelamento em PAUSED e STOPPED.
- Amostras baseadas em `NetworkSnapshot`, preservando tick, timestamp, potenciais de membrana e refratariedade fornecidos pelo snapshot original.
- Spikes preservados como eventos discretos `SpikeEvent`, sem reconstrução a partir de indicadores visuais e sem depender de coletores dos fluxos públicos confláveis/limitados.
- Amostragem de estado desacoplada dos eventos, com intervalo-alvo de 20 ms e limite provisório de 512 snapshots (aproximadamente 10,24 s nessa cadência), além de 50.000 spikes. Os descartes por capacidade são contabilizados em `droppedStateSamples` e `droppedSpikeEvents`; não há descarte silencioso.
- O scheduler não copia o histórico inteiro em cada janela: a cópia imutável é criada sob demanda por `snapshot()`, reduzindo o custo recorrente da captura.
- `TemporalPlaybackClock` independente do scheduler, com busca, direção para frente/para trás e velocidades 0,1x, 0,25x, 0,5x e 1x.

## Integração e isolamento

A captura é alimentada diretamente por `publishWindow()`, no actor do scheduler, usando o snapshot já construído e a lista completa de spikes daquela janela. O recorder mantém apenas uma amostra de estado a cada ~20 ms, mas preserva cada spike observado. O histórico imutável só é copiado quando solicitado, não a cada frame. O endpoint do registro preserva o último tempo observado mesmo quando ele cai entre duas amostras de estado, mantendo eventos recentes navegáveis. O recorder não possui referência à rede e não executa passos, altera relógio, injeta estímulos ou acessa pesos.

A reprodução opera somente sobre um `TemporalRecording` congelado. O relógio do player altera exclusivamente a posição de inspeção.

## Testes adicionados

`TemporalRecordingTest` cobre:
- retenção por janela temporal;
- limites e contadores explícitos de descarte;
- congelamento e retomada da captura;
- monotonicidade dos ticks;
- velocidades, direção reversa e busca no relógio independente;
- congelamento/retomada integrado ao ciclo de vida do scheduler.

**Importante:** os testes foram escritos e publicados, mas ainda não foram executados nesta sessão. Nenhum resultado de Gradle, compilação APK ou teste no Moto G06 é declarado.

## Limitações conhecidas desta fatia

- A captura de estado é feita por janela de observação do scheduler, não em todos os ticks individuais.
- O limite de 512 snapshots pode reduzir a resolução temporal efetiva; a taxa e o custo precisam ser medidos no perfil Sphere-500.
- A capacidade de 50.000 spikes é provisória. Se excedida, o descarte mais antigo fica contabilizado, mas a gravação deixa de ser integral; o player/UX deverá expor essa condição.
- Não há persistência em disco nem controles visuais de timeline/player.
- Chegadas sinápticas excitatórias/inibitórias ainda não foram instrumentadas. Não são inferidas a partir de spikes.

## Próxima validação

Executar `./gradlew :core:neural:test`, corrigir eventuais falhas, depois compilar o APK e validar no Moto G06. Medir o uso de memória e o custo de captura com Sphere-500 antes de aceitar os limites provisórios.
