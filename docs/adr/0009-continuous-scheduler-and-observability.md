# ADR-0009 — Scheduler contínuo e observabilidade do runtime

- Estado: Aceito
- Data: 2026-11-29

## Contexto

O motor já executa passos discretos e precisa de uma camada de runtime que avance a rede continuamente sem acoplar o núcleo à UI ou ao Android. Observadores não podem bloquear o processamento neural nem exigir publicação de um objeto por neurônio a cada passo.

## Decisão

- Implementar `SimulationScheduler` em Kotlin/JVM com Kotlin Coroutines.
- O scheduler recebe um `CoroutineScope` externo; o componente que cria o scheduler é responsável pelo ciclo de vida do scope.
- Um único actor é proprietário de todas as chamadas à rede, preservando o contrato single-thread-confined; ele é executado em `Dispatchers.Default`, mesmo que o scope externo carregue outro dispatcher.
- Estados explícitos: IDLE, RUNNING, PAUSED, STOPPED e FAILED.
- Pausa preserva o estado neural, fila de spikes, estímulos agendados e relógio simulado. Retomada continua do mesmo tick.
- Stop é terminal para a sessão e não reinicia nem limpa implicitamente a rede. `close()` encerra o actor; o chamador também deve cancelar o scope que possui.
- Estímulos e correntes imediatas são encaminhados por canal de comandos; correntes imediatas acumuladas antes do passo são somadas.
- A API `scheduleStimulusForNextStep` atribui o tick atual dentro do actor ao processar o comando. Consumidores não precisam derivar o tick de snapshots conflados, evitando agendamento acidental no passado.
- A cadência de parede é configurável e separada do tempo simulado. O scheduler não tenta recuperar atraso com rajadas de passos.
- Snapshots e métricas são publicados juntos em `StateFlow`, com semântica de valor mais recente/conflado.
- Lotes de spikes são publicados em `SharedFlow` com buffer limitado e descarte dos lotes mais antigos quando consumidores não acompanham a produção.
- Métricas incluem duração média/máxima do passo, passos por segundo, spikes por janela, spikes por segundo e fator de tempo real.

## Alternativas consideradas

- A UI executar diretamente `network.step()`: rejeitada por misturar responsabilidades e permitir concorrência indevida.
- Publicar cada potencial de cada neurônio em cada passo: rejeitada por custo de alocação e pressão de recomposição.
- Buffer ilimitado de eventos: rejeitado por risco de crescimento de memória.
- Recuperação agressiva de atraso: rejeitada para evitar rajadas que comprometam responsividade.

## Consequências e limites

O runtime é independente de Android, mas depende de coroutines. O chamador deve observar e encerrar corretamente o scope/scheduler. `StateFlow` pode omitir estados intermediários intencionalmente; `SharedFlow` pode descartar lotes antigos sob pressão. Consumidores que precisem de histórico integral deverão implementar gravação dedicada com limites e política de armazenamento.

Nenhum teste automatizado ou benchmark do scheduler foi executado nesta etapa. A validação fica reservada à etapa final no Fedora, junto ao build do APK e à avaliação física no Moto G06.
