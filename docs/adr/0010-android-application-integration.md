# ADR-0010 — Integração Android e fronteira de apresentação

- Estado: Aceito
- Data: 2026-11-29

## Contexto

O motor neural e o scheduler já existem como Kotlin/JVM puro. A aplicação Android precisa controlar uma sessão e apresentar estado sem importar tipos internos da rede para a UI, nem permitir que a interface altere neurônios diretamente.

## Decisão

- Adotar módulos Android separados: `:app`, `:core:ui` e `:feature:entity`; manter `:core:neural` como Kotlin/JVM e introduzir `:core:domain` como fronteira de contratos.
- Expor `SimulationController` e `SimulationDashboard` como API de aplicação independente de Android.
- Fazer o adaptador Android compor `Network200Factory` e `SimulationScheduler`; serializar comandos pelo scheduler.
- A feature recebe apenas o contrato de domínio e projeta seu estado por ViewModel/StateFlow.
- Não introduzir Hilt, Room, navegação ou permissões ainda: composição manual é suficiente para uma tela inicial e evita dependências prematuras.
- Centralizar tokens de tema escuro e componentes visuais reutilizáveis em `:core:ui`.
- A primeira tela foi inicialmente implementada com uma ilustração provisória em Compose Canvas. A renderização real foi selecionada posteriormente no ADR-0011 e permanece isolada em :feature:entity, sem alterar os contratos de domínio aqui definidos.

## Alternativas consideradas

- Acesso direto da UI ao scheduler: rejeitado por acoplamento e exposição de API neural.
- Hilt desde a primeira tela: adiado até a composição de múltiplas features justificar DI.
- Introduzir Room/DataStore antes de haver requisitos de persistência: adiado.
- Declarar a esfera Canvas como 3D: rejeitado por não representar geometria/renderização 3D real.

## Consequências

- A interface pode ser desenvolvida sem conhecer neurônios, sinapses ou detalhes do scheduler.
- O adaptador de aplicação concentra a criação da rede e a conversão de métricas para um modelo de apresentação.
- A sessão inicial vive enquanto a Activity/processo permanece ativo; execução garantida em segundo plano não está incluída.
- O desenho inicial em Canvas foi substituído pelo renderer procedural SceneView/Filament definido no ADR-0011; a fronteira de domínio e o ciclo de vida do scheduler permanecem inalterados.
- Build, testes e avaliação visual em dispositivo permanecem pendentes para a etapa final no Fedora/Moto G06.
