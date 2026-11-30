# ADR-0018 — Decodificação de atividade neural para comandos motores

- Estado: Aceito
- Data: 2026-11-30
- Decisores: mantenedores do SNN-SPHERE

## Contexto

O motor 2D da Sphere já aceita comandos contínuos independentes da rede neural. A próxima etapa requer uma interface explícita entre disparos da SNN e os dois eixos do atuador, sem acoplar o motor físico ao núcleo neural.

## Decisão

- O scheduler inclui em cada SimulationFrame todos os disparos ocorridos na janela de observação.
- Um NeuralMotorDecoder em :core:domain recebe IDs de neurônios em disparo e duração simulada da janela.
- Os neurônios são distribuídos deterministicamente, em round-robin, por quatro populações oponentes: esquerda, direita, cima e baixo.
- O decoder calcula taxas por neurônio em cada população, suaviza exponencialmente em tempo simulado e converte diferenças entre populações em comandos contínuos limitados.
- O serviço Android conecta o decoder ao SphereMotor; a física, os limites e a integração temporal continuam pertencendo ao motor.
- Ao pausar ou sair do estado RUNNING, o decoder é reiniciado e o comando retorna ao neutro.

## Alternativas consideradas

- Fazer a SNN importar SphereMotor: rejeitado por acoplamento e inversão de dependências.
- Usar somente os spikes do último tick: rejeitado por perder a maior parte dos eventos entre observações.
- Converter um spike individual diretamente em impulso: rejeitado por gerar movimento excessivamente abrupto e sensível a eventos isolados.
- Introduzir uma política aleatória fora da rede: rejeitado por mascarar a origem neural dos comandos.

## Consequências e limites

- A rede neural passa a influenciar diretamente o movimento da entidade.
- A interface permanece testável sem Android e sem alterar a física do motor.
- A atribuição de populações é uma codificação experimental, não uma alegação de organização motora biológica.
- A atividade espontânea/recurrente pode causar deslocamento exploratório, mas não implica intenção, percepção espacial ou navegação.
- STDP, homeostase e modulação por recompensa continuam desativadas no runtime Android; aprendizagem motora e feedback espacial são etapas futuras.
- Os parâmetros de suavização e ganho exigem validação funcional no Fedora e no Moto G06.

## Validação

Em 2026-11-30, o mantenedor confirmou que os testes após a correção de ganho e a build passaram no Fedora; o app foi instalado e aberto no Moto G06. Foi observado deslocamento lento na diagonal inferior direita, seguido de repouso durante o período observado. O fator de tempo real permaneceu aproximadamente entre 0,08× e 0,11×. A integração está funcionalmente validada no dispositivo, mas a diversidade e a causa do repouso ainda não foram caracterizadas.


## Nota de calibração após teste inicial

A primeira execução do teste revelou saturação da função de saída com o ganho inicial de 1.5. O ganho padrão foi ajustado para 0.01, e a cobertura exige agora que uma taxa finita não sature imediatamente o comando e que a saída caia de forma visível quando os disparos cessam. A correção foi validada pelo mantenedor no Fedora em 2026-11-30; o teste focal, os testes e a build foram aprovados antes da observação no dispositivo.


## Atualização — readout explícito adotado em ADR-0026 (2026-11-30)

A decisão histórica de particionar IDs em round-robin foi substituída para o runtime Sphere 500. O decoder agora exige `MotorNeuronPopulations`, com listas distintas para LEFT, RIGHT, UP e DOWN. IDs sensoriais, associativos, inibitórios ou desconhecidos não participam do comando motor. As taxas continuam normalizadas pelo tamanho de cada saída e suavizadas em tempo simulado.

O runtime constrói essas listas a partir de `NetworkPopulationLayout.sphere500()`; cada saída possui 28 neurônios excitatórios. Esta mudança não organiza ainda as projeções sinápticas nem determina associações de estímulo→ação. A topologia funcional permanece etapa 2 da trilha de ADR-0026. A validação dos novos testes e build está pendente do mantenedor.
