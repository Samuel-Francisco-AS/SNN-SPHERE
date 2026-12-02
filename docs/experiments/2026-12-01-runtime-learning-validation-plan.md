# Plano de validação do aprendizado no Runtime

**Data:** 2026-12-01  
**Estado:** contrato comportamental aprovado pelo mantenedor; implementação da etapa integrada autorizada, começando por observabilidade e caminho causal de decisão  
**Escopo:** transformar as evidências da rodada experimental 1/5–5/5 em hipóteses verificáveis no Runtime Android, sem abrir um sexto experimento de bancada.

## 1. Decisão e princípio

A rodada experimental está encerrada. Os resultados justificam avançar para planejamento de validação integrada, mas não demonstram que a SNN atual aprende preferências espaciais nem que o Runtime expressa essas preferências de forma autônoma.

Princípio orientador:

> A Sphere deve saber agir, mas não deve chegar sabendo o que desejar.

A competência locomotora basal deve permitir movimento sustentado e exploração sem impor região, destino ou trajetória preferida. Preferências devem surgir das consequências das interações e permanecer modificáveis pela experiência posterior.

Este documento não autoriza alterações em produção, no Android Runtime, no modelo neural ou no mecanismo de persistência. Qualquer implementação depende de aprovação explícita do mantenedor.

## 2. Evidências que condicionam o plano

- Experimento 1/5: ablação seletiva demonstrou que a projeção associativa→motora correspondente é necessária para a resposta de spikes motores a Beacon natural nas condições em que a resposta ocorre. Não demonstrou movimento nem aprendizagem.
- Experimento 2/5: o Actor-Critic testado não adquiriu aproximação comportamental útil; contexto+neural teve resultado tardio inferior aos controles. Esse resultado negativo permanece válido.
- Experimento 3/5: controlador motor pré-configurado produziu locomoção sustentada e exploração ampla sem recompensa ou preferência espacial.
- Experimentos 4/5 e 5/5: mapa TD(0) externo demonstrou aquisição, reversão e persistência de preferência espacial, inclusive após serialização/restauração. O controlador externo recebeu a célula de maior valor para orientar a órbita. Não houve aprendizagem pela SNN.

Essas evidências estabelecem requisitos e um benchmark comportamental, não uma arquitetura a ser copiada obrigatoriamente.

## 3. Auditoria focal do Runtime atual

A leitura do código na branch `feat/neural-plasticity-learning` identificou os seguintes fatos:

### 3.1 Caminho sensorial e recompensa

- `NeuralSimulationService` constrói `BeaconSensorEncoder`, `BeaconInteractionTask` e `SensorimotorTdCritic`.
- O encoder de Beacon recruta entradas sensoriais direcionais; o serviço agenda esses estímulos na rede.
- `BeaconInteractionTask` emite recompensa positiva/negativa na entrada/saída da região de interação, evitando farm contínuo por permanecer dentro da Beacon.
- O Critic recebe posição corporal indiretamente apenas por meio do estado construído pelo serviço.

### 3.2 Lacuna de representação espacial

Em modo Beacon, o serviço define `criticTarget = currentPosition` para suprimir a pista automática de alvo. Consequentemente, `targetErrorX` e `targetErrorY` ficam aproximadamente zero. O vetor de features de `SensorimotorCriticState` contém erro relativo ao alvo, velocidade, alinhamento, bearing, distância e valência da Beacon, mas **não contém coordenadas absolutas da Sphere nem uma representação explícita persistente de região do habitat**.

Isso significa que o Critic atual não tem uma feature explícita que diferencie, por si só, “estar na parte superior” de “estar na parte inferior” quando as demais features forem iguais. O canal direcional da Beacon pode representar de onde vem um estímulo presente; não equivale a uma memória do valor de uma região depois que a Beacon desaparece.

### 3.3 Lacuna entre valor e seleção motora

- `CompetitiveMotorDecoder` transforma diretamente a atividade das quatro populações motoras em uma ação competitiva.
- O `SensorimotorTdCritic` atualiza uma função de valor separada.
- O erro TD pode ser enviado a `scheduler.applyReward(RewardSignal(...))`, modulando elegibilidade/plasticidade sináptica.
- Entretanto, o valor do Critic não participa diretamente da seleção da ação do `CompetitiveMotorDecoder`; não há no caminho observado uma política que compare o valor esperado das alternativas motoras e use essa diferença para enviesar a ação.
- O teste de Actor-Critic anterior não demonstrou que as features neurais disponíveis sejam suficientes para aprender uma política útil.

Logo, hoje existem caminhos para sinal sensorial, recompensa, plasticidade e decodificação motora, mas ainda não há evidência de um laço fechado causal que transforme experiência espacial em preferência persistente e a use para escolher ações no Runtime.

### 3.4 Persistência existente e o que ela não cobre

- `LearnedStateFileStore` persiste pesos sinápticos consolidados com escrita atômica, integridade e escopo por topologia.
- `CriticStateFileStore` persiste os pesos do Critic com escrita atômica e checksum.
- O serviço restaura ambos na inicialização e grava em start, pause, stop e checkpoint periódico.
- Isso não demonstra que o estado atual do Critic contenha uma preferência espacial identificável, nem que tal estado influencie a ação.
- Estado transitório — por exemplo, elegibilidade, estado instantâneo dos neurônios, decoder suavizado, estado corporal e ocupação corrente de Beacon — não é equivalente ao estado aprendido consolidado. O plano não deve prometer restauração integral da sessão.

## 4. Hipóteses candidatas

As hipóteses são funcionais, não compromissos com uma arquitetura particular.

### 4.1 Preferência como história acumulada de experiência

A preferência espacial não deve ser criada nem revertida por uma Beacon isolada, por sua simples presença em uma região ou por uma instrução pontual do usuário. Ela deve emergir gradualmente da história de experiências efetivamente vividas pela Sphere ao longo do tempo.

Isso implica que:
- cada interação positiva ou negativa contribui para uma história acumulada, associada ao contexto espacial em que foi vivida;
- a preferência deve refletir a repetição e o balanço dessas experiências ao longo do tempo, com histórias próprias por contexto e influência progressiva da recência, e não apenas a última Beacon observada ou a configuração instantânea do habitat;
- experiências posteriores podem reforçar, enfraquecer ou inverter tendências anteriores; a reversão também deve ser gradual e depender de experiência suficiente;
- a intensidade da preferência deve ser expressa como uma tendência comportamental graduada, não como uma ordem rígida para permanecer em uma região;
- mesmo quando uma região se torna preferida, a Sphere deve poder continuar explorando outras regiões. Uma preferência mais forte pode reduzir visitas ou trânsito por regiões associadas a experiências negativas, sem necessariamente proibi-los por completo.

Exemplos conceituais fornecidos pelo mantenedor (números ilustrativos, não limiares, fórmulas ou parâmetros definidos):
- Três experiências positivas na região superior e uma na inferior poderiam produzir uma tendência moderada à região superior, mantendo visitas à região inferior.
- Dez experiências positivas na região inferior e cinco negativas na superior poderiam produzir uma preferência mais forte pela região inferior e uma redução mais acentuada das visitas à região superior.

Esses exemplos não definem uma regra de contagem simples, uma razão matemática entre Beacons ou uma implementação por mapa. A unidade de experiência, a influência da frequência, duração, recência, contexto e balanço entre valências ainda precisam ser especificadas. Também não está decidido se a memória será episódica, agregada, espacial, neural ou híbrida.

**Requisito comportamental:** a preferência deve ser observável na distribuição de ocupação, nas escolhas de deslocamento e na frequência de visita/transição entre regiões, durante janelas de tempo suficientemente longas. Não deve ser inferida de uma única aproximação, permanência breve ou reação imediata à Beacon. A retirada das Beacons deve revelar a tendência adquirida; a exposição repetida a contingências novas deve poder modificá-la ao longo do tempo.


### 4.2 Decisão do mantenedor — memória contextual com influência da recência

O mantenedor aprovou combinar memória por contexto (opção C) com influência da recência (opção B).

Contrato conceitual:
- experiências permanecem associadas aos contextos espaciais em que foram vividas; não devem ser reduzidas obrigatoriamente a um único saldo global;
- cada região/contexto conserva uma história própria de experiências positivas e negativas, permitindo comparar contextos distintos;
- experiências recentes podem exercer influência progressivamente maior na preferência atual, sem apagar ou invalidar automaticamente a história anterior;
- a preferência resulta da comparação dinâmica entre histórias contextuais, considerando repetição, valência e recência;
- contingências novas e consistentes podem deslocar gradualmente a preferência, mesmo quando experiências positivas antigas continuam ocorrendo em outra região;
- a memória deve permitir coexistência temporária de tendências concorrentes e transições graduais, em vez de exigir uma troca binária imediata.

Essa decisão é conceitual. Não define ainda a representação de contexto, a função temporal, a janela de memória, o decaimento, os pesos de recência ou qualquer algoritmo específico. Esses elementos permanecem em aberto até a especificação técnica, que deverá preservar evidências históricas suficientes para auditoria e explicação do comportamento.


### 4.3 Contrato comportamental aprovado — experiência, memória e preferência

Em 2026-12-01, o mantenedor aprovou as seguintes definições operacionais conceituais para orientar a implementação. Elas definem o comportamento exigido, não uma arquitetura ou fórmula matemática específica.

#### 4.3.1 Unidade de experiência

- Uma experiência positiva ou negativa corresponde a uma interação efetivamente vivenciada pela Sphere, e não à mera presença, colocação ou visibilidade de uma Beacon.
- A entrada em uma zona de interação pode constituir um evento quando corresponde a uma consequência real definida pelo ambiente.
- A permanência contínua dentro da zona não pode gerar eventos repetidos artificialmente. Uma nova experiência exige uma nova ocorrência observável, não apenas a passagem do tempo.
- Duração, intensidade ou qualidade de uma interação podem ser informações relevantes, mas não devem ser confundidas automaticamente com quantidade de experiências. A forma de incorporá-las permanece uma decisão técnica futura.
- Cada evento deve poder ser rastreado por valência, posição/contexto espacial, instante, sessão, identidade da Beacon e tipo de interação, além de distinguir novo evento de continuidade de um evento já registrado.

#### 4.3.2 Associação espacial

- A memória deve associar a experiência ao contexto espacial em que ela ocorreu.
- A especificação não impõe quadrantes, células ou setores rígidos como representação definitiva.
- A representação deve permitir gradação espacial: contextos próximos podem compartilhar influência e contextos distantes podem manter histórias distintas.
- A escolha entre representação contínua, discretização adaptativa ou outra estrutura permanece aberta à auditoria e à validação técnica.

#### 4.3.3 Organização temporal da memória

- Cada contexto espacial conserva sua própria história positiva e negativa.
- O histórico acumulado deve permanecer conceitualmente distinguível da influência atual desse histórico sobre a decisão.
- Experiências recentes podem exercer influência progressivamente maior, sem apagar ou invalidar automaticamente experiências anteriores.
- A preferência deve resultar da comparação dinâmica entre histórias contextuais, considerando repetição, valência e recência.
- Não está aprovada uma fórmula de contagem simples, saldo global, janela temporal, decaimento ou peso numérico. Esses parâmetros só poderão ser definidos com justificativa técnica e critérios de validação.

#### 4.3.4 Evidência comportamental de preferência

A preferência não pode ser inferida apenas da ocupação espacial. A avaliação deve combinar:
- ocupação e tempo passado em cada contexto;
- número de visitas e retornos;
- transições entre contextos e escolhas de deslocamento;
- aproximação/afastamento e relação entre a tendência aprendida e as ações motoras;
- distância percorrida, tempo em movimento e distribuição da exploração.

As sondas de preferência devem ocorrer sem Beacons e sem recompensa presente. Os resultados devem distinguir escolha preferencial de imobilidade, deriva, aprisionamento em bordas ou trajetória repetitiva.

#### 4.3.5 Gradualidade e reversibilidade

- Uma experiência isolada pode contribuir para a memória, mas não deve inverter abruptamente uma preferência consolidada.
- Mudanças devem ser avaliadas em janelas temporais e demonstrar tendência consistente, não apenas flutuação momentânea.
- Repetição de novas contingências deve poder enfraquecer, reforçar ou inverter gradualmente preferências anteriores.
- Histórias concorrentes podem coexistir durante a transição.
- A quantidade de eventos, duração das janelas e limiares de mudança não estão definidos nesta decisão.

#### 4.3.6 Exploração residual e competência motora

- Preferência deve enviesar escolhas, não substituir a capacidade de agir.
- Mesmo sob preferência forte, a Sphere deve continuar locomovendo-se, sair da região preferida e visitar outros contextos.
- Imobilidade, saturação de borda, permanência indefinida ou movimento repetitivo sem exploração não constituem sucesso.
- A competência motora basal deve ser preservada independentemente do estado de preferência.

#### 4.3.7 Prova causal da influência da memória

A validação deve separar a existência da memória de sua influência efetiva sobre o comportamento:
1. adquirir experiências em contextos distintos;
2. retirar Beacons e recompensas presentes e observar a preferência;
3. congelar ou ablar somente a influência da memória aprendida, preservando encoder e competência motora basal;
4. verificar se a preferência diminui ou desaparece sem colapso da locomoção;
5. restaurar a influência e verificar o retorno da tendência;
6. testar posteriormente a reversão por novas experiências.

Correlação entre valor estimado e posição ocupada não é suficiente. É necessário demonstrar que o caminho aprendido participa causalmente da seleção de ações.

#### 4.3.8 Persistência

A persistência após encerramento/recriação do serviço ou processo permanece como validação H2, posterior à demonstração de H1. O estado restaurado deverá recuperar a influência comportamental sem replay das experiências anteriores. A igualdade dos dados persistidos, isoladamente, não comprova recuperação funcional.

### 7.3 Segundo incremento implementado — locomoção exploratória sem alvo

Em 2026-12-01 foi adicionado um controlador de exploração independente em `core/domain`:

- `ExploratoryMotorController` produz um comando de direção com persistência temporal e deriva angular estocástica, sem destino, recompensa, Beacon, mapa de valores ou memória.
- Um campo local de repulsão suave orienta o comando para longe das bordas físicas do habitat. Ele não escolhe uma região ou ponto de destino.
- A semente é reproduzível nos testes e distinta entre sessões do Runtime.
- O Runtime combina inicialmente 65% do comando neural com 35% do comando exploratório. Esses pesos são parâmetros provisórios de integração, não limiares científicos nem uma conclusão sobre a contribuição ideal de cada fonte.
- A sequência automática de quatro alvos e a tarefa `TargetReachingTask` foram removidas do fluxo de sessão. O erro de alvo sensorial passa a ser zero (`criticTarget = currentPosition`); o Critic recebe somente a recompensa ambiental das interações com Beacons, sem recompensa por alcançar waypoints.
- Os diagnósticos periódicos agora incluem comprimento de trajetória, fração de amostras em movimento e fração de amostras próximas às bordas. As métricas são amostradas no ciclo do atuador e o snapshot/reset é sincronizado.

Foi criado `ExploratoryMotorControllerTest` para verificar reprodutibilidade por semente, movimento sustentado e cobertura de múltiplos contextos, repulsão das quatro bordas e limites dos comandos/tempo.

**Limites e interpretação:** esta é uma política explícita de exploração basal, não aprendizagem e não uma demonstração de que a rede neural, sozinha, sustenta locomoção. A composição preserva influência do decoder neural, mas a contribuição de 65/35 ainda precisa ser medida. A memória contextual de experiências, a influência da recência e a preferência espacial não foram implementadas. A compilação e os testes deste incremento ainda precisam ser executados localmente pelo mantenedor.





### H1 — Experiência espacial altera causalmente a seleção de ações

Com a competência motora basal mantida e sem alvo espacial pré-programado, a história acumulada de experiências positivas/negativas distribuídas no habitat deve alterar gradualmente a distribuição de ações da Sphere. O efeito deve refletir repetição e balanço das experiências ao longo do tempo, não a presença isolada de uma Beacon ou uma reação pontual. A intensidade da preferência deve ser graduada e compatível com exploração residual. Após remover todas as Beacons, a tendência adquirida deve persistir por uma janela de observação, sem um controlador externo receber a célula ótima ou coordenadas-alvo.

**Predições observáveis:**
- exposição repetida a experiências positivas/negativas gera mudança gradual e cumulativa na preferência espacial; uma experiência isolada não deve determinar a preferência;
- a força da tendência varia com a história acumulada e pode preservar exploração residual, em vez de impor permanência absoluta;
- a preferência continua sem Beacons e sem recompensa presente;
- congelar o estado aprendido ou remover o caminho de influência do aprendizado elimina ou reduz especificamente a preferência adquirida;
- inverter as contingências muda a preferência na direção oposta;
- locomoção geral continua ativa, sem colapsar em imobilidade ou saturação de borda.

**Critério de causalidade:** ablação do caminho aprendido deve remover a preferência mantendo intactos o encoder sensorial, a competência motora basal e as condições ambientais. Uma correlação entre valor estimado e posição ocupada não basta.

### H2 — Estado aprendido é consolidado e recuperado pelo ciclo real do Runtime

O estado responsável pela preferência deve ser salvo de forma atômica, validado por versão/identidade semântica e restaurado após encerramento/recriação do serviço ou processo. Depois da restauração, sem reapresentar o histórico de Beacons, o estado recuperado deve continuar influenciando a seleção de ações. Novas contingências devem poder modificar esse estado após a restauração.

**Predições observáveis:**
- snapshot restaurado equivale exatamente ao snapshot gravado dentro da tolerância/formato definido;
- o comportamento pós-restauração é equivalente ao comportamento pré-encerramento, dentro de margens previamente definidas;
- estado ausente, corrompido ou incompatível não causa crash nem restauração silenciosamente incorreta;
- atualização posterior é persistida e substitui o estado anterior de maneira atômica;
- reiniciar o processo não exige replay das Beacons anteriores.

**Critério de causalidade:** comparar a condição restaurada com uma condição de estado neutro e com uma condição de estado congelado. A restauração exata dos bytes/parâmetros é necessária, mas não suficiente: o comportamento também deve ser recuperado.

## 5. Plano de validação proposto — gates, não um sexto experimento de bancada

### Gate 0 — Aprovação e contrato

Antes de qualquer código:
- o mantenedor aprova explicitamente as hipóteses, o escopo e o dispositivo-alvo;
- congelar a baseline do Runtime e identificar versão de rede/topologia, decoder, parâmetros de motor e arquivos de estado;
- definir orçamento de CPU, memória, latência, energia e taxa de atualização;
- definir política de reset, backup, migração e rollback do estado aprendido.

### Gate 1 — Contrato de comportamento e observabilidade

Definir métricas e logs estruturados sem depender da UI:
- posição, velocidade, comando motor e ação discreta selecionada;
- atividade por população motora e entradas Beacon recrutadas;
- recompensa recebida, estado/valor aprendido e atualização efetivamente aplicada;
- ocupação espacial por região, tempo em movimento, distância percorrida e fração em zona de borda;
- identificador de sessão, versão do estado aprendido, motivo de restauração e resultado de checksum.

Instrumentação deve ser amostrada e limitada; não registrar cada spike individual em produção.

### Gate 2 — Caminho causal de decisão (H1)

Em ambiente Runtime controlado:
1. Confirmar baseline de locomoção e exploração sem Beacon, sem preferência direcional.
2. Apresentar contingências espaciais positivas/negativas, mantendo constante a competência motora basal.
3. Remover completamente as Beacons e observar se a seleção de ações continua favorecendo a região de maior valor.
4. Congelar ou ablar somente o estado/caminho de influência aprendido e verificar se a preferência desaparece, sem destruir a locomoção basal.
5. Inverter as contingências e verificar adaptação da preferência.
6. Repetir em múltiplas inicializações/sessões e com controles de exposição pareada.

Não se deve fornecer ao controlador a célula de maior valor, o destino espacial desejado ou um comando de órbita. A decisão deve emergir do caminho de política que estiver sob avaliação.

**Aprovação H1:** preferência pós-retirada e reversão reproduzíveis em seeds/sessões independentes; efeito acima dos controles; locomoção basal preservada; ablação causal elimina a preferência sem eliminar a capacidade geral de movimento.

**Rejeição/inconclusivo H1:** preferência aparece somente com Beacon presente, depende de alvo externo, desaparece ao congelar o aprendizado, ou surge às custas de imobilidade/saturação. Resultado inconclusivo não autoriza alegar aprendizagem.

### Gate 3 — Persistência real (H2)

Somente depois de H1:
1. Consolidar o estado aprendido por meio de um contrato versionado, separado do estado transitório da simulação.
2. Forçar checkpoint, encerrar o serviço e validar restauração após recriação; em etapa posterior, validar morte/recriação do processo.
3. Confirmar integridade, versão, topologia/semântica compatíveis e recuperação de backup em caso de corrupção.
4. Repetir a prova sem Beacon antes e depois da restauração.
5. Aplicar contingência invertida após restauração, salvar novamente e verificar que a preferência revisada também sobrevive.

**Aprovação H2:** igualdade do estado consolidado, comportamento equivalente antes/depois da restauração e atualização posterior persistida; falhas de integridade degradam com segurança para estado neutro/backup conforme política aprovada.

**Rejeição/inconclusivo H2:** restauração de parâmetros sem recuperação comportamental, dependência de replay, corrupção silenciosa ou perda da preferência após reinício.

### Gate 4 — Dispositivo e rollback

- Testar em dispositivo físico representativo, começando por sessão curta e telemetria limitada.
- Verificar temperatura, consumo, fluidez, ANR/crash, latência do ciclo sensório-motor e tamanho dos arquivos.
- Manter feature flag para desabilitar aprendizado online e voltar ao controlador motor basal.
- Preservar o arquivo anterior antes de migrações; não apagar estados antigos até validar a nova versão.
- Interromper imediatamente se o aprendizado comprometer locomoção basal, segurança do estado persistido ou estabilidade do serviço.

## 6. Decisões de arquitetura ainda abertas

Não escolher antecipadamente entre:
- plasticidade sináptica modulada por recompensa;
- estado de valor/associação auxiliar aprendido online;
- política de ação separada que leia evidência neural;
- combinação desses mecanismos.

A escolha deve ser feita somente depois de especificar a interface causal entre experiência, estado aprendido, seleção de ação e atuador. O resultado negativo do Actor-Critic atual impede assumir que basta reutilizá-lo; não impede investigar outra forma de acoplamento.

Uma representação espacial explícita pode ser necessária, mas não deve codificar uma preferência inicial. A representação pode codificar “onde estou”; o valor associado a “onde é melhor estar” deve ser aprendido.

## 7. Escopo da implementação autorizada

O mantenedor aprovou o contrato comportamental da seção 4.3 e autorizou avançar para implementação na etapa integrada do Runtime. A autorização deve ser executada por gates, sem presumir uma arquitetura definitiva.

**Primeira etapa autorizada:**
- auditar novamente os pontos concretos de integração no código atual;
- implementar observabilidade estruturada e limitada para experiência, contexto, memória, ação, movimento e sessão;
- definir e instrumentar a interface causal entre experiência, estado aprendido e seleção de ação;
- preservar uma condição basal de locomoção e controles que permitam isolar a influência aprendida;
- criar testes automatizados focais para o contrato comportamental antes de habilitar aprendizagem online no Runtime.

A implementação deve começar em componentes isoláveis e testáveis. Alterações em comportamento de produção, persistência/migração de estado aprendido, ativação no dispositivo e mudanças irreversíveis permanecem condicionadas à validação dos gates correspondentes e à revisão dos resultados. A arquitetura continua aberta: qualquer proposta deve justificar como satisfaz o contrato e como será causalmente testada.

### 7.1 Primeiro incremento implementado — rastreabilidade de experiências (2026-12-01)

Foi implementado um primeiro incremento restrito à observabilidade, sem ativar memória espacial ou preferência aprendida:

- `BeaconInteraction` agora registra a posição real da Sphere e o relógio de simulação no instante em que a interação começa.
- `BeaconInteractionTask` continua emitindo somente um evento na entrada da zona; permanecer dentro não gera experiências repetidas. Sair e entrar novamente constitui um novo evento observável.
- O `NeuralSimulationService` emite `SPATIAL_EXPERIENCE` com identificador de sessão, sequência do evento, tick, tempo de simulação, Beacon, valência, recompensa, posição e distância.
- O diagnóstico espacial periódico passou a incluir ação motora selecionada, escores das quatro ações e comando enviado ao atuador, mantendo a coleta em baixa frequência.
- Foi criado `BeaconInteractionTaskTest` cobrindo captura de posição/tempo, prevenção de repetição por permanência e novo evento após saída/reentrada.

**Limite deste incremento:** ele torna a experiência observável e auditável; não implementa ainda memória contextual, influência da recência, preferência espacial, modulação da política motora ou persistência dessa memória. Nenhuma alegação de aprendizagem decorre desses logs. A execução local dos testes/build pelo mantenedor ainda é necessária.

### 7.2 Achado de auditoria que condiciona o próximo incremento

O `NeuralSimulationService` ainda mantém uma sequência de quatro alvos espaciais automáticos (`targetSequence`) quando não há Beacons. Durante o modo Beacon, a pista desse alvo é suprimida e o Critic recebe a posição atual como alvo. Portanto, o comportamento sem Beacon hoje não pode ser tratado automaticamente como baseline neutra de exploração: ele inclui uma tarefa de alcance de alvos pré-configurados.

Antes de avaliar preferência aprendida, a próxima etapa deve isolar e validar uma condição de locomoção/exploração sem alvo espacial imposto. A competência motora geral demonstrada no experimento 3/5 é uma referência externa com controlador pré-configurado, não uma prova de que o Runtime atual já oferece essa baseline sem alvo.


## 8. Fora de escopo e restrições preservadas

- Não há sexto experimento de bancada nesta trilha.
- Não há autorização para ignorar os gates de validação ou ativar aprendizagem online sem controles.
- Não há autorização para descartar ou sobrescrever estados anteriores sem backup e política de rollback.
- Não há alegação de aprendizagem pela SNN com base nos benchmarks externos.
- Não há promessa de restauração do estado instantâneo completo da rede.
- Não há decisão arquitetural definitiva.

## 9. Decisão do mantenedor e próximo passo

Em 2026-12-01, o mantenedor aprovou o contrato comportamental da seção 4.3 e autorizou avançar para implementação por etapas. O primeiro trabalho será a auditoria focal do código atual e a implementação de observabilidade/testes do contrato, seguida da definição e instrumentação do caminho causal de decisão. A validação H1 deve preceder a integração da persistência comportamental H2.

**Princípio de encerramento:** a competência inicial deve permitir à Sphere agir; somente a experiência com o usuário deve determinar o que ela passa a preferir.
