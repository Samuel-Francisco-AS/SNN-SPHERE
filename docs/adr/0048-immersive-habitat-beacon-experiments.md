# ADR-0048 — Habitat imersivo e experimentos interativos com Beacons

- Estado: Decidido; layout imersivo e integração inicial dos Beacons implementados; validação Gradle/dispositivo e ensaios controlados pendentes
- Data: 2026-12-01
- Relacionado: ADR-0047 — integração online Actor–Critic–STDP

## Contexto

A primeira execução integrada no dispositivo apresentou deslocamento entre alvos: a Sphere alcançou a região superior direita, permaneceu ali e depois se deslocou para a região superior esquerda. Isso demonstra que o Runtime está produzindo movimento observável, mas não demonstra, isoladamente, aprendizagem nem comportamento dirigido por recompensa.

É necessário um ambiente experimental controlável para apresentar estímulos externos com posição e contingência de recompensa conhecidas, permitindo observar aproximação, evitação, discriminação e reversão de preferência.

O habitat também ocupava uma fração pequena da tela, enquanto cartões de telemetria competiam visualmente com a entidade.

## Decisões

### Habitat e navegação

1. A tela principal será dedicada ao habitat, usando toda a área útil entre as barras do sistema.
2. O corpo visual da Sphere será ampliado e sua posição será limitada ao interior da área do habitat, evitando clipping nas bordas.
3. Os cartões de atividade, percepção espacial e profiling serão movidos para uma página Diagnósticos separada.
4. A tela de habitat manterá somente estado da sessão, posição resumida e controles essenciais.
5. Os controles experimentais de Beacon deverão ser compactos/contextuais e não reduzir permanentemente a área do habitat.

### Modelo experimental de Beacon

1. Serão permitidos inicialmente até dois Beacons simultâneos.
2. Cada Beacon terá identidade estável, posição normalizada no habitat, raio de interação, intensidade, estado ativo e valência configurável.
3. Valências iniciais: positiva e negativa (penalidade). A intensidade define a magnitude da recompensa/penalidade.
4. A posição relativa do Beacon será codificada como entrada sensorial. A valência não será exposta ao encoder sensorial: ela só será revelada como consequência após interação.
5. A cor será apenas uma apresentação visual e poderá ser mantida enquanto a valência é invertida, para impedir que a cor revele a resposta correta.
6. Quando pelo menos um Beacon estiver presente, o Runtime suprime os canais sensoriais direcionais do alvo automático e zera a recompensa dessa tarefa; os canais de velocidade permanecem. Assim, o ensaio passa a ser Beacon-driven. Sem Beacons, a tarefa-alvo original continua ativa.
7. Eventos de percepção, entrada no raio, recompensa, TD error e aplicação de plasticidade serão registrados com timestamp e identidade do Beacon.
8. O controlador deverá permitir criar, reposicionar, ativar/desativar e remover Beacons sem reiniciar a rede nem alterar diretamente o estado físico da Sphere.

## Sequência experimental

1. Um Beacon positivo: aquisição de aproximação.
2. Um Beacon negativo: observar se o agente aprende a evitar a interação.
3. Dois Beacons simultâneos, um de cada valência: discriminação.
4. Reversão das valências sem alterar aparência ou posição: adaptação à contingência invertida.
5. Período sem recompensa: retenção/extinção, interpretado com cautela.
6. Comparação com condição sem aprendizagem e controle de política para separar adaptação de exploração aleatória ou viés motor pré-existente.

## Métricas mínimas

- tempo até primeira interação;
- distância e comprimento de trajetória;
- frequência de aproximação/interação por valência;
- escolha relativa entre Beacons;
- recompensa ambiental acumulada por origem;
- TD error e valor estimado;
- sinapses modificadas por evento;
- mudança de preferência após reversão;
- condição de controle sem atualização de aprendizagem.

## Limites de interpretação

Movimento, aproximação isolada ou atividade neural não demonstram compreensão. A evidência de aprendizagem exige mudança comportamental replicável, dependente da contingência, que acompanhe reversões e supere controles apropriados. O mecanismo não atribui consciência ou entendimento sem evidência independente.

## Implementação e validação

- 2026-12-01: introduzida a tela imersiva de habitat e página separada de diagnósticos.
- Domínio, codificação sensorial, interação/recompensa e controles iniciais implementados; telemetria CSV dedicada e ensaios controlados permanecem pendentes.
- Build Gradle e validação visual no dispositivo ainda precisam ser executados pelo mantenedor.


### Emenda — escala visual da Sphere (2026-12-01)

A decisão inicial de ampliar o corpo visual foi corrigida após esclarecimento do mantenedor: somente o habitat deve ocupar a área expandida. A Sphere deve conservar exatamente a escala visual anterior à mudança de layout. As escalas de apresentação `0.5f` nos eixos X e Y foram restauradas em `SphereHabitat`; a expansão do habitat e os limites de posicionamento permanecem. Essa alteração é exclusivamente visual e não modifica a escala do agente no domínio ou sua dinâmica motora.


## Implementação inicial dos Beacons (2026-12-01)

- `StimulusBeacon` implementado no domínio com identidade, posição normalizada, valência, intensidade, raio de interação e ativação.
- `BeaconSensorEncoder` usa 32 neurônios sensoriais reservados (do índice 64 ao 95 da população sensorial): dois grupos de quatro direções com quatro neurônios por direção. A codificação depende somente da posição relativa; valência e intensidade não entram no sinal sensorial.
- `BeaconInteractionTask` emite recompensa/penalidade uma única vez na entrada no raio; exige saída e reentrada para novo evento, evitando farming enquanto permanece sobre o Beacon.
- `BeaconExperimentController` foi materializado como API de controle do `SimulationController` e estado observável `StateFlow<List<StimulusBeacon>>` no Runtime Android. Limite inicial de dois Beacons.
- A interface permite escolher valência, tocar no habitat para posicionar, ajustar intensidade em passos de 0,1, inverter valência sem trocar a aparência e remover.
- Eventos `BEACON_CREATED`, `BEACON_UPDATED`, `BEACON_REMOVED` e `BEACON_INTERACTION` são registrados no Logcat. O log de aprendizagem discrimina recompensa da tarefa-alvo e recompensa dos Beacons; durante o modo Beacon, targetReward é zero e beaconReward contém os eventos ambientais.
- Com Beacon ativo, a recompensa-alvo automática é suprimida; somente eventos de Beacon alimentam a recompensa ambiental. A transição de modo ressincroniza o estado anterior do Critic para evitar misturar estados do modo de alvo com estados do modo Beacon.
- Testes unitários adicionados para penalidade de entrada/reentrada e independência da codificação sensorial em relação à valência.
- Ainda pendentes: build Gradle, validação visual em dispositivo, CSV dedicado de eventos e ensaios controlados de aquisição/discriminação/reversão.


## Correção de roteamento sensorial Beacon — 2026-12-01

A validação em dispositivo reportou ausência de reação observável a Beacons positivos e negativos. A inspeção da topologia identificou que os neurônios sensoriais 64–95, reservados ao encoder Beacon, eram encaminhados à população associativa ampla. O encoder distinguia oito canais (dois Beacons × quatro direções), mas essa informação não alcançava as vias direcionais LEFT/RIGHT/UP/DOWN.

Correção aplicada em `Network200Factory`:
- Os primeiros quatro grupos de oito neurônios continuam roteados às quatro vias direcionais para a tarefa-alvo.
- Os grupos sensoriais 32–63 (velocidade/contexto) continuam com projeção associativa ampla.
- Os oito grupos Beacon de quatro neurônios em 64–95 agora são roteados às vias associativas direcionais correspondentes. Os dois Beacons compartilham as quatro vias motoras, sem expor valência ao encoder.
- Adicionado teste estrutural para garantir que cada grupo Beacon alcance somente sua via direcional correspondente.

A integração ainda não demonstra aprendizagem por recompensa: o estado do Critic continua sem uma variável explícita de bearing/distância Beacon. A correção restaura o caminho sensorial-motor direcional; aquisição, evitação e reversão precisam ser avaliadas separadamente no dispositivo.


## Intervenção de codificação e Critic Beacon — 2026-12-01

A primeira observação em dispositivo mostrou uma aproximação inicial seguida de desaceleração e interrupção antes do contato. A inspeção confirmou que o encoder usava a magnitude do deslocamento como intensidade direcional; portanto, o sinal diminuía matematicamente à medida que a Sphere se aproximava. Também foi identificado que o Critic recebia erro de alvo zerado no modo Beacon e que terminais da tarefa automática ainda podiam ser encaminhados ao TD update.

Decisões desta intervenção:

1. O encoder Beacon passa a representar somente bearing normalizado. A direção mantém recrutamento estável à medida que a distância diminui; a proximidade é uma variável separada, não uma atenuação da direção.
2. O estado do Critic passa a incluir bearing X/Y, distância normalizada e valência do Beacon ativo mais próximo. O Actor recebe ainda dois neurônios contextuais por Beacon para distinguir valência positiva e negativa; esses neurônios são roteados amplamente às populações associativas e não prescrevem diretamente uma saída motora.
3. Em modo Beacon, terminais/timeout da tarefa automática deixam de ser terminais para o Critic e não provocam reset do ciclo de alvo. A recompensa-alvo permanece zerada.
4. O snapshot do Critic passa a usar arquivo V3, pois a dimensão de pesos mudou de 9 para 13. A topologia neural também passa a V3: cada Beacon usa 12 neurônios direcionais (quatro grupos de três) e quatro neurônios contextuais de valência roteados amplamente. Os arquivos de pesos sinápticos V2 não são reutilizados na topologia V3.
5. Foram adicionados testes de invariância do recrutamento direcional à distância e de separação de estados do Critic com valências opostas.

Limite importante: os canais de valência oferecem contexto sensorial amplo, não uma ação pronta. A aprendizagem ainda precisa associar bearing + contexto de valência + consequência; nenhum comportamento de aproximação/evitação é considerado demonstrado antes dos ensaios no dispositivo. Nenhum comportamento de aproximação/evitação é considerado demonstrado até os ensaios no dispositivo.

Validação: alterações publicadas na branch; testes Gradle e build Android ainda não executados nesta etapa remota.


Refinamento de isolamento: a tarefa automática não é observada enquanto Beacon mode está ativo nem no tick de saída. Ao sair do modo, o episódio automático é reiniciado na posição atual, evitando que passos/timeout acumulados durante o ensaio gerem recompensa-alvo atrasada.
