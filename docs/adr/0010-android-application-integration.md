# ADR-0010 — Integração Android e fronteira de apresentação

- Estado: Aceito
- Data: 2026-11-29

## Contexto

O motor neural e o scheduler existem como Kotlin/JVM puro. A aplicação Android precisa controlar uma sessão e apresentar estado sem importar tipos internos da rede para a UI, nem permitir que a interface altere neurônios diretamente. A sessão também deve continuar quando a Activity não estiver visível, sem depender de `viewModelScope`.

## Decisão

- Adotar módulos `:app`, `:core:ui`, `:feature:entity` e `:core:domain`; manter `:core:neural` como Kotlin/JVM.
- Expor `SimulationController` e `SimulationDashboard` como API de aplicação independente de Android.
- Fazer o `NeuralSimulationService` compor `Network200Factory` e `SimulationScheduler`; o serviço é proprietário do `CoroutineScope` e do actor. Enquanto a Activity está visível, ele é bound; ao receber o comando Start, é promovido a foreground e passa a sobreviver ao unbind da Activity.
- Executar o serviço como foreground service Android do tipo `specialUse`, promovido somente após o comando Start, com notificação persistente e ação explícita para encerrar a sessão. Manter `PARTIAL_WAKE_LOCK` somente enquanto o scheduler estiver RUNNING e liberá-lo em pausa, stop, falha ou destruição.
- A Activity conecta-se ao serviço por Binder e pode ser destruída/recriada ou desanexada sem encerrar o scheduler.
- A feature recebe apenas o contrato de domínio e projeta seu estado por ViewModel/StateFlow; a UI não acessa a rede diretamente.
- O encerramento explícito executa `stop()` e `close()`; pause/resume preservam o estado da sessão.
- Não introduzir Hilt, Room ou DataStore antes de requisitos que justifiquem essas dependências.
- SceneView/Filament permanece isolado em `:feature:entity`, conforme ADR-0011.

## Alternativas consideradas

- Scheduler em `viewModelScope`: rejeitado para a execução em segundo plano, pois atrela o runtime ao ciclo de vida do ViewModel.
- Serviço comum sem foreground: rejeitado, pois o Android pode interromper trabalho de longa duração quando o app fica em segundo plano.
- Acesso direto da UI ao scheduler: rejeitado por acoplamento e exposição de API neural.
- Hilt desde a primeira tela: adiado até a composição de múltiplas features justificar DI.
- Persistência de cada estado neural: adiada; o runtime atual é em memória.

## Consequências

- O serviço mantém actor, scheduler e rede vivos enquanto o processo permanecer ativo, mesmo sem Activity conectada.
- A notificação informa o estado e fornece comando para encerramento explícito.
- O tipo `specialUse` exige revisão das políticas e declaração da Google Play antes de distribuição nessa loja. O partial wake lock permite que a simulação continue com a tela desligada, com custo de bateria que precisa ser medido no Moto G06.
- O serviço usa `START_NOT_STICKY`: morte do processo ou encerramento pelo Android termina a sessão em memória; não há restauração durável do tick, RNG ou estado neural.
- A Activity pode ser recriada sem reconstruir a rede enquanto o serviço continua vivo.
- Build, testes e avaliação visual/física permanecem pendentes para a etapa final no Fedora/Moto G06.
