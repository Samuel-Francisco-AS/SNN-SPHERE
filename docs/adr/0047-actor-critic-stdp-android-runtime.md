# ADR-0047 — Integração online Actor–Critic–STDP no Runtime Android

- Estado: Implementação em andamento; integração inicial no serviço Android registrada, validação pendente
- Data: 2026-12-01
- Substitui a etapa de integração exclusivamente observacional do ADR-0046 para o caminho de produção

## Contexto

Os mecanismos de rede pulsada, STDP, traços de elegibilidade, modulação por recompensa, decoder competitivo do Actor, Critic TD(0), tarefa de alcance de alvo e persistência de pesos já existiam em módulos separados. O Runtime Android ainda usava o decoder motor legado e não conectava transições ambientais ao Critic nem a recompensa aos traços de elegibilidade.

A sequência de experimentos isolados já forneceu evidências suficientes para iniciar a integração. A ausência de evidência de melhoria comportamental continua sendo uma limitação explícita, mas deixa de ser bloqueio para a implementação integrada.

## Decisão

Conectar os mecanismos no controlador Android, mantendo o scheduler como único proprietário mutável da SNN:

1. Construir a rede Sphere-500 V2 com STDP e modulação por recompensa habilitados, usando limites explícitos de peso e atualização.
2. Usar o decoder competitivo sobre as quatro populações motoras dedicadas como readout do Actor.
3. Codificar erro de posição relativo ao alvo e velocidade nas populações sensoriais dedicadas.
4. Executar episódios contínuos de alcance de alvos em sequência determinística nos quatro quadrantes do habitat.
5. Derivar recompensa exclusivamente da mudança de distância e do resultado terminal da tarefa.
6. Atualizar o Critic TD(0) com a transição observada; usar o erro TD limitado a [-1, 1] como sinal avaliativo para `SimulationScheduler.applyReward`.
7. Aplicar a recompensa somente aos traços de elegibilidade acumulados. Recompensa não é corrente externa nem estímulo neural.
8. Preservar os pesos sinápticos consolidados pelo mecanismo de snapshot existente e continuar os checkpoints periódicos do Runtime.

## Parâmetros iniciais de integração

- STDP: A+ = 0,002 nA; A− = 0,0024 nA; tau+ = tau− = 20 ms; peso máximo = 4 nA.
- Elegibilidade/recompensa: constante temporal = 1.000 ms; taxa = 0,0002 nA; elegibilidade máxima = 2; alteração máxima por aplicação = 0,002 nA; peso máximo = 4 nA.
- Critic: taxa TD = 0,025; desconto = 0,97; pesos do aproximador limitados a ±4.
- Tarefa: quatro alvos fixos em sequência, raio padrão e limite de 1.500 observações por episódio.

Esses valores são parâmetros iniciais de integração, não parâmetros finais validados. Permanecem centralizados no serviço até que a primeira execução integrada produza evidência suficiente para promover uma configuração nomeada.

## Propriedade e concorrência

- O coletor de frames serializa o ciclo de observação, avaliação TD e envio de recompensa.
- A rede e os traços de elegibilidade só são alterados pelo actor interno do scheduler.
- O loop do atuador continua independente e recebe apenas comandos motores limitados.
- A tarefa troca de alvo ao terminar um episódio sem reinicializar o estado físico do atuador, evitando escrita concorrente no motor.

## Limitações conhecidas e trabalho restante

- A integração inicial está escrita, mas ainda precisa compilar e executar no Fedora e no dispositivo Android.
- Os pesos do Critic agora são persistidos em arquivo binário atômico separado, com versão, CRC32, validação de tamanho e validação de limites pelo domínio. A validação de round-trip no Android ainda está pendente.
- O decoder competitivo é o readout do Actor, mas não possui parâmetros próprios persistidos; a adaptação do Actor ocorre indiretamente pela plasticidade das vias sinápticas que alimentam as populações motoras.
- A estabilidade da rede com STDP ativo, a quantidade de sinapses modificadas, o desempenho do dispositivo e a melhoria comportamental ainda não foram medidos.
- Os parâmetros iniciais devem ser revistos se houver saturação, ausência de elegibilidade ou deriva dos pesos.

## Critérios de conclusão

1. Build dos módulos domain, neural e Android aprovado.
2. Testes de integração verificam transição → TD error → aplicação serializada de recompensa.
3. Logs confirmam recompensas não nulas, elegibilidade aplicada e alterações de pesos sob atividade.
4. Checkpoint e restauração dos pesos sinápticos funcionam após reinício.
5. Persistência do Critic implementada e validada em execução Android.
6. Runtime Android executa episódios contínuos sem falha, saturação sustentada ou degradação inaceitável.
7. Uma comparação comportamental curta verifica se o aprendizado altera o resultado, sem pressupor que a alteração seja positiva.

## Histórico

- 2026-12-01: decisão de encerrar a sequência de gates exclusivamente observacionais e iniciar a integração ponta a ponta.
- 2026-12-01: primeira conexão no serviço Android: STDP e modulação por recompensa habilitados; encoder alvo-relativo, decoder competitivo, tarefa de alcance e Critic TD(0) conectados; erro TD encaminhado ao scheduler como sinal avaliativo. Validação local/dispositivo ainda pendente.

- 2026-12-01: adicionado snapshot validado e thread-safe dos nove pesos TD, arquivo Android atômico versionado com CRC32 e restauração junto ao estado sináptico. Teste de domínio cobre round-trip lógico e rejeição atômica de snapshots inválidos; validação Android ainda pendente.
