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

13. Corrigido o diagnóstico do decoder competitivo para expor/consumir a atividade das populações motoras também no agregador de telemetria.
14. Alinhada a telemetria sensorial aos oito canais realmente codificados pelo Actor: quatro erros relativos ao alvo e quatro velocidades. Os canais de fronteira não são reportados como estímulos ativos nesta integração.
15. Adicionada seleção defensiva do próximo alvo: o ciclo ignora qualquer alvo que coincida com a posição terminal atual dentro do raio da tarefa.

- `d35ccf7116bc9e82cd43189ba8ff3758a6e6d261`: expõe atividade populacional no decoder competitivo para telemetria.
- `b9db6aae0e19ccc666b05fb34d00cb7e6d9eb1ac`: telemetria alinhada à codificação alvo-relativa efetivamente estimulada.
- `53760fc50fbe8bffc06f82f13b9fdc1184f84ea7`: remove estado obsoleto do encoder espacial legado.
- `79f0f0ad0e699b4464d754cb35560063eb197af5`: seleção defensiva de alvos após término de episódio.

16. Promovida a topologia direcional V2 no Runtime: `sphere500Directional()` + `SPHERE_SENSORIMOTOR_DIRECTIONAL_V2`. A codificação dos quatro erros de alvo passa, assim, pelas quatro vias associativas/motoras correspondentes, em vez de compartilhar o núcleo associativo V1.
17. Separados os arquivos de persistência sináptica e do Critic para a identidade direcional V2; snapshots V1 não serão restaurados inadvertidamente numa topologia incompatível.
- `e2ac7791cdeb01ae098ea7194654cfc6ada30ee3`: ativa topologia direcional V2 e isola persistência por versão topológica.

18. Reduzido o custo/ruído operacional: comandos de recompensa com TD error numericamente nulo são omitidos e logs de aprendizagem em DEBUG são limitados a uma emissão por segundo, exceto eventos terminais.
- `bd8d7188c2577430fcbc080786ad497cb0e2d336`: limitação de telemetria e omissão de recompensas TD nulas.
- `4922b817ae704d3b610c135e1b28ba406bbafc15`: simplifica a condição de throttling dos logs.

19. Revisada a posição do novo teste de restauração do Critic: o caso foi inserido dentro da classe de testes existente antes do fechamento da classe.
- `68ed94b4f8afa3dd361773406ffcbbf93c58e9f4`: corrige o escopo do teste de persistência do Critic.

## Nova intervenção — habitat imersivo e experimento Beacon

### Evidência inicial em dispositivo (relatada pelo mantenedor)

- A Sphere deixou de permanecer imóvel no canto.
- Foi observada deslocando-se para a região superior direita, permanecendo ali por algum tempo e depois deslocando-se para a região superior esquerda.
- Isso confirma movimento observável no Runtime integrado, mas não demonstra por si só aprendizagem, intenção, compreensão ou resposta causal à recompensa.

### Decisão

Criado o ADR-0048 para orientar uma interface experimental com habitat imersivo e Beacons de estímulo/recompensa.

### Alterações de interface publicadas

1. EntityRoute passa a encaminhar para ImmersiveEntityScreen.
2. A tela foi dividida em duas páginas: Habitat e Diagnósticos.
3. O habitat ocupa a área flexível principal da tela; os cartões de atividade, percepção espacial e profiling deixam de competir com o habitat e passam à página Diagnósticos.
4. A representação visual da Sphere foi ampliada removendo a escala artificial de 50%.
5. O posicionamento visual foi ajustado para manter o corpo dentro dos limites do habitat, inclusive próximo às bordas.
6. Os controles essenciais de sessão permanecem em uma faixa compacta abaixo do habitat.

### Plano original da etapa Beacon (implementação inicial registrada abaixo)

- Até dois objetos simultâneos, com identidade, posição, raio, intensidade, valência e estado ativo.
- Encoder sensorial recebe posição relativa, mas não recebe valência.
- Quando há Beacon, a recompensa da tarefa automática é suprimida; o log separa targetReward e beaconReward para confirmar a fonte ativa.
- UI inicial permite adicionar, mover, ajustar intensidade, inverter valência, ativar/desativar e remover Beacons.
- Telemetria registra interações, recompensa, TD error e plasticidade.
- Experimentos incluem aproximação, evitação, discriminação, reversão de valência e período sem recompensa, com controles para separar aprendizagem de exploração ou viés motor.

### Commits desta etapa

- 6545037beda26876fa0dfefc5183adf39afd5c1b: roteamento para tela imersiva.
- 0090aafc3a1243a099cb069c1ae1dfc8826af5f5: nova tela com habitat e diagnósticos separados.
- 6a397ae4ef4378c340a36dee0b1377ba3ca89442: correção do escopo Compose do cartão diagnóstico.
- 430a5528778860c861e66a6563d6450a4c146cb0: escala e limites visuais da Sphere.
- a7adb0e21f6c8d28186061f834cc14c6b7a71c49: ADR-0048.
- ca786cb6424ad28fef5d38a3805a2201ae72c3c2: índice de ADRs atualizado.

### Validação

- Não foi executado Gradle nem teste visual em dispositivo nesta etapa remota.
- O mantenedor deve validar ./gradlew :feature:entity:compileDebugKotlin :app:assembleDebug antes da instalação.
- A integração inicial do mecanismo Beacon está registrada na seção posterior; build, validação visual e experimentos permanecem pendentes.


## Correção de escala visual da Sphere

- Solicitação do mantenedor: manter a Sphere no mesmo tamanho visual anterior à expansão do habitat.
- Correção: restauradas as escalas visuais `scaleX = 0.5f` e `scaleY = 0.5f` em `SphereHabitat`; a área do habitat permanece expandida e o posicionamento continua limitado ao espaço disponível.
- Não houve alteração no tamanho físico/lógico do agente, no estado motor ou na dinâmica neural; a mudança é exclusivamente de apresentação.
- Commit: `d79a1deaa4bd347a6c69ed6a69d9a3878c7ae2f0`.
- Validação Gradle e conferência visual em dispositivo ainda pendentes.


## Implementação inicial da trilha Beacon — 2026-12-01

### Componentes entregues

1. `StimulusBeacon`: entidade de domínio imutável com ID, posição normalizada, valência, intensidade (0–1), raio de interação e estado ativo.
2. `BeaconSensorEncoder`: codifica apenas o bearing relativo em 8 canais (2 Beacons × esquerda/direita/cima/baixo), com 4 neurônios por canal. Usa a faixa sensorial 64–95, sem sobreposição com os oito canais sensório-motores existentes (0–63). Valência e intensidade não são codificadas.
3. `BeaconInteractionTask`: emite um evento ao entrar no raio e rearma somente após sair. Valência positiva gera recompensa; negativa gera penalidade. Permanecer dentro do raio não gera recompensa repetida.
4. `BeaconExperimentController`: API integrada ao `SimulationController`, com `StateFlow` observável e operações de criar, atualizar, inverter e remover até dois Beacons.

### Integração Runtime/UI

- A cada janela neural, o Runtime combina os neurônios recrutados pelo encoder sensório-motor com os recrutados pelo encoder Beacon e agenda a corrente sensorial.
- A recompensa do Beacon entra na atualização do Critic TD e na modulação de plasticidade já existente. No modo Beacon, a recompensa automática é zerada.
- Os logs `BEACON_INTERACTION` identificam tick, ID, valência, recompensa e distância. O log `LEARNING` separa `targetReward` e `beaconReward`.
- A tela Habitat oferece seleção de Beacon positivo/negativo, posicionamento por toque, ajuste de intensidade em passos de 0,1, inversão de valência sem alterar identidade/aparência e remoção.
- O limite de dois Beacons é aplicado no Runtime.

### Testes e limitações conhecidas

- Criado `BeaconExperimentTest` para verificar penalidade apenas na entrada/reentrada e independência da codificação sensorial em relação à valência.
- Não foi executado Gradle nem build Android nesta etapa.
- No modo Beacon, os canais direcionais do alvo automático também são neutralizados; canais de velocidade permanecem ativos. O Critic continua com estado sensório-motor limitado, uma limitação a considerar na avaliação causal.
- CSV dedicado de eventos, comparação com política sem aprendizagem e ensaios de reversão permanecem pendentes.


### Ajustes de integração após revisão

- Criada a classe explícita `BeaconExperimentController` no domínio, proprietária do `StateFlow` e das operações sincronizadas de criação, atualização e remoção; o Runtime Android delega nela em vez de manter uma implementação ad hoc.
- Ao existir pelo menos um Beacon, a entrada direcional do alvo automático é neutralizada (os canais de velocidade continuam), e a recompensa da tarefa-alvo é zerada. Isso evita que a tarefa automática concorra silenciosamente com o ensaio Beacon.
- A aparência do marcador é baseada na identidade/ordem estável do Beacon, não na valência. Inverter valência mantém o marcador visual; o controle ↔ altera somente a consequência.
- Incluído reposicionamento: selecionar Mover e tocar no novo ponto do habitat.
- `BeaconInteractionTask` tem operações sincronizadas, pois a UI pode remover Beacons enquanto o coletor de frames observa interações.
- Teste adicional cobre limite de dois Beacons e reversão de valência preservando identidade.


### Alinhamento espacial do habitat e alcance dos Beacons

- A posição normalizada do motor representa o centro da Sphere. O renderer foi alinhado a essa semântica: o centro visual agora coincide com (x × largura, y × altura), mantendo a escala visual original de 50%.
- O controlador limita posições de Beacon ao espaço alcançável pelo motor (0,205–0,795 em cada eixo), evitando colocar estímulos em regiões onde a Sphere não consegue chegar.


## Correção após ausência de resposta aos Beacons — 2026-12-01

### Diagnóstico estrutural

O teste em dispositivo reportou ausência de reação motora observável aos Beacons. A inspeção de `Network200Factory` revelou uma incompatibilidade: o encoder Beacon ocupa os IDs sensoriais 64–95 em oito grupos de quatro neurônios (dois Beacons × quatro direções), mas a topologia direcional V2 encaminhava todos esses neurônios à população associativa ampla. Assim, a informação de bearing era calculada e estimulada, mas não preservava a direção nas vias associativas/motoras.

### Correção aplicada

- Os oito grupos Beacon (64–95) agora são mapeados por direção para as quatro populações associativas direcionais. Os grupos dos dois Beacons compartilham a mesma via correspondente.
- Os quatro grupos alvo (0–31) mantêm o roteamento direcional existente.
- Os canais de velocidade/contexto (32–63) permanecem amplos.
- Adicionado teste de topologia que verifica isolamento direcional de todos os oito grupos Beacon.
- Runtime passa a emitir log DEBUG `BEACON_SENSORY` uma vez por segundo, com Beacons ativos, neurônios recrutados e spikes observados na faixa sensorial Beacon.

### Limitação ainda aberta

O Critic continua recebendo estado sensório-motor sem bearing/distância Beacon explícitos. Portanto, esta correção trata a perda de informação direcional na topologia, mas não prova nem garante aprendizagem condicionada por valência. Os testes e o build desta correção ainda precisam ser executados no ambiente local; nenhuma validação em dispositivo foi realizada após a alteração.


## Correção de visibilidade dos controles da simulação — 2026-12-01

- Relato em dispositivo: os controles para iniciar/pausar/retomar e encerrar a simulação não estavam visíveis após a expansão do habitat.
- Inspeção da tela identificou que as ações estavam posicionadas depois do conteúdo principal, no rodapé da Column, tornando-as vulneráveis à falta de altura disponível em telas menores.
- Reorganizada a composição: ações de estado da sessão, estímulo e encerramento agora ficam em uma faixa compacta fixa logo abaixo do cabeçalho e antes das abas/habitat. O habitat continua usando o espaço restante (weight(1f)); não foi reduzido para acomodar os controles.
- O botão de navegação redundante para Diagnósticos foi removido da faixa de ações, pois as abas Habitat/Diagnósticos já oferecem essa navegação.
- Commit da correção: 291d6b3156e539df9b4b08d640d07f7d777b132d (composição inicial) e d00671b4cbbae16445bf9dc1e1258f9c1b4a8c09 (reposicionamento).
- Build Android e validação visual em dispositivo ainda pendentes.

## Recuperação de checkpoint após mudança de topologia — 2026-12-01

- Diagnóstico reportado em dispositivo: a tela abria diretamente em estado `FAILED`, com a mensagem `Learned state belongs to a different neural topology.`.
- Causa: o checkpoint STDP persistido foi produzido antes da alteração de roteamento das vias sensoriais Beacon. A assinatura estrutural mudou; `SpikingNeuralNetwork.restoreLearnedState` corretamente rejeitou a aplicação de pesos incompatíveis.
- Defeito de tratamento: o Runtime tratava essa incompatibilidade estrutural esperada como falha fatal e bloqueava a inicialização, embora a rede já tivesse pesos iniciais válidos.
- Correção: incompatibilidade específica de fingerprint agora é registrada como aviso; a sessão continua com pesos sinápticos iniciais da topologia atual. Erros de leitura, integridade, formato, limites e restauração do Critic continuam sendo tratados como falhas reais.
- O checkpoint antigo não é mesclado nem aplicado à topologia nova. Ao iniciar explicitamente, o Runtime persiste o estado da topologia atual, substituindo o checkpoint incompatível.
- Commit: `c660946c7f487422c45145bf4849afc8eacd0269`.
- Validação Gradle, build APK e confirmação em dispositivo ainda pendentes.


## Intervenção Beacon — bearing estável, Critic contextual e isolamento de terminais (2026-12-01)

- Corrigido BeaconSensorEncoder: o vetor relativo é normalizado antes da codificação. A taxa de recrutamento direcional deixa de cair só porque o agente se aproxima; distância/proximidade é representada separadamente no estado do Critic.
- SensorimotorCriticState ampliado de 9 para 13 features: bearing X/Y, distância Beacon normalizada e valência (-1/0/+1), além do estado sensório-motor existente.
- Runtime escolhe o Beacon ativo mais próximo para construir o estado contextual do Critic. O Actor também recebe dois neurônios contextuais por Beacon para valência positiva/negativa; esses neurônios são roteados amplamente às populações associativas, sem prescrever uma saída motora. O valor TD continua condicionado por bearing, distância e valência.
- Terminais e timeouts da tarefa automática não encerram transições do Critic enquanto houver modo Beacon ativo. A recompensa-alvo permanece zerada e o ciclo de alvo não é reiniciado por esses terminais.
- Arquivo de pesos do Critic versionado para V3 para impedir a restauração de snapshots V2 com dimensão incompatível. A topologia passou a V3, com roteamento contextual de valência, e os arquivos sinápticos também foram isolados em V3; checkpoints antigos não são aplicados à topologia nova.
- Testes adicionados: recrutamento direcional constante ao aproximar-se na mesma direção; Critic atribui valores diferentes a estados Beacon idênticos exceto pela valência.
- A topologia direcional V3 reserva, por Beacon, 12 neurônios para bearing (quatro grupos de três) e quatro neurônios de contexto de valência (dois positivos, dois negativos). Os canais de valência alcançam amplamente as quatro vias associativas, mas não mapeiam diretamente para motores. A discriminação e a aprendizagem ainda precisam ser demonstradas no dispositivo.
- Build, testes e observação no Moto permanecem pendentes; a integração remota não executou Gradle nem gerou APK.

- Refinamento de isolamento: a tarefa automática deixa de receber observações enquanto o modo Beacon está ativo e também no tick de saída; ao sair do modo, seu episódio é reiniciado a partir da posição atual. Isso evita timeout acumulado e recompensa-alvo atrasada após remover o último Beacon.


### Correção de regressão no Critic — 2026-12-01

A primeira execução local após a expansão para 13 features falhou em dois testes TD legados. A causa foi o valor padrão `beaconDistance = 1.0`: estados sem Beacon ganhavam uma segunda feature constante além do bias, duplicando a atualização de valor. O estado sem Beacon agora usa distância neutra `0.0`; o Runtime também emite zero quando não existe Beacon ativo. Foi adicionado teste explícito para esse estado. Nenhum alvo TD nem taxa de aprendizagem foi alterado.
