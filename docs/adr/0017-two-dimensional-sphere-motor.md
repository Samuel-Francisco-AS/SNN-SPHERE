# ADR-0017 — Sistema motor bidimensional da Sphere

- Estado: Aceito
- Data: 2026-11-29
- Decisores: mantenedores do SNN-SPHERE

## Contexto

A Sphere agora possui um habitat visual e precisa de uma dinâmica motora que possa ser validada antes de conectar saídas neurais. Física, renderização e rede neural não devem compartilhar responsabilidades ou depender diretamente umas das outras.

## Decisão

- Implementar `SphereMotor` em `:core:domain`, Kotlin/JVM puro.
- Usar `MotorCommand` com componentes horizontal/vertical finitos e limitados a [-1, 1].
- Representar `MotorState` com posição normalizada do centro e velocidade por eixo.
- Integrar aceleração vetorial, normalizar comandos diagonais, limitar velocidade total e aplicar amortecimento exponencial.
- Manter margem corporal no habitat e refletir a velocidade nas bordas com restituição configurável.
- Exigir delta temporal positivo e limitado (50 ms por padrão); o motor não possui relógio próprio.
- O serviço Android é proprietário da instância e avança a dinâmica a 30 Hz enquanto a sessão está em execução. Publica estado pelo contrato `SimulationController`; Compose somente renderiza a posição.
- Manter comando neutro até a próxima etapa conectar explicitamente a saída neural ao contrato motor.

## Alternativas consideradas

- Colocar física no Compose: rejeitado por acoplar estado e tempo à renderização.
- Fazer `:core:neural` importar o motor: rejeitado por inverter fronteiras e tornar a rede dependente da atividade.
- Adicionar política autônoma provisória ou movimentos aleatórios: rejeitado para não mascarar a futura aprendizagem neural com comportamento artificial.
- Usar coordenadas em pixels: rejeitado por acoplar estado persistível e testes ao tamanho físico da tela.

## Consequências

- A dinâmica é determinística, isolada e testável sem Android.
- O motor pode receber comandos de diferentes fontes no futuro, incluindo a SNN, sem mudar sua física.
- A posição pode ser renderizada em diferentes tamanhos de habitat por coordenadas normalizadas.
- Nesta etapa a Sphere ainda não se move autonomamente, pois o comando é neutro. Interface neural, percepção espacial, aprendizado motor e persistência do estado motor continuam pendentes.
- Parâmetros físicos são valores iniciais experimentais e exigem avaliação no Moto G06; não representam propriedades biológicas.
