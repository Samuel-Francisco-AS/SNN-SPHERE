# Plano de validação do aprendizado no Runtime

**Data:** 2026-12-01  
**Estado:** auditorias adicionais 1/7–7/7 encerradas; Incremento A implementado e validado localmente pelo mantenedor; Incremento B (memória espacial contextual) em implementação e aguardando validação local  
**Escopo:** transformar as evidências históricas das rodadas 1/5–5/5 e das auditorias adicionais 1/7–7/7 em hipóteses verificáveis no Runtime Android. As duas séries têm objetivos e numeração distintos.

## 1. Decisão e princípio

As cinco rodadas históricas de bancada (1/5–5/5) estão encerradas. As auditorias adicionais do Runtime constituem uma série separada, autorizada em até sete rodadas. Os resultados históricos justificam a validação integrada, mas não demonstram que a SNN atual aprende preferências espaciais nem que o Runtime expressa essas preferências de forma autônoma.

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

**Limites e interpretação:** esta é uma política explícita de exploração basal, não aprendizagem e não uma demonstração de que a rede neural, sozinha, sustenta locomoção. A composição preserva influência do decoder neural, mas a contribuição de 65/35 ainda precisa ser medida. A memória contextual de experiências, a influência da recência e a preferência espacial não foram implementadas. **Validação local reportada pelo mantenedor em 2026-12-02:** `:core:domain:test --tests dev.snnsphere.domain.ExploratoryMotorControllerTest --tests dev.snnsphere.domain.SphereMotorTest` concluiu com `BUILD SUCCESSFUL`; em seguida, `:core:domain:test :app:compileDebugKotlin` também concluiu com `BUILD SUCCESSFUL`. Essa validação cobre o segundo incremento e a compilação do app naquele commit; não substitui a validação das mudanças posteriores desta rodada 1/7.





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

## 10. Nova trilha autorizada — auditoria, pesquisa e experimentação (até 7 rodadas)

Em 2026-12-02, o mantenedor autorizou uma trilha separada de **até sete rodadas** de auditoria, pesquisa técnica e experimentação com testes automatizados antes das duas etapas de implementação. Essa autorização não reabre nem altera os cinco experimentos históricos já encerrados; trata-se de uma nova trilha focalizada no Runtime e na preparação dos mecanismos de interação e atividade neural.

### 10.1 Decisões funcionais aprovadas para a futura interação com Beacons

O mantenedor confirmou:

- Beacon positiva: mantém influência de área; quando o ponto de contato corporal for alcançado, produz um pulso positivo de contato muito mais intenso que o estímulo máximo de área e é removida do habitat, liberando a possibilidade de colocar outra Beacon.
- Beacon negativa: mantém influência de área; ao contato, produz um pulso negativo de contato muito mais intenso que o estímulo máximo de área, mas **permanece no habitat**. Depois do contato, o usuário pode movê-la ou desativá-la pelas operações já disponíveis.
- Ambas as valências devem apresentar estímulo de área progressivo: a intensidade aumenta à medida que a distância diminui dentro de um raio de influência.
- O ponto de contato deve usar um centro lógico definido no corpo da Sphere e a geometria corporal/da Beacon, não apenas a coincidência dos centros gráficos.
- O pulso de contato deve ser claramente superior ao estímulo de área. A razão numérica, duração do pulso, raio de influência e função radial ainda não foram definidos.
- O evento de contato deve ser discreto e não pode gerar pulsos repetidos enquanto a Sphere permanecer encostada. Uma nova experiência exige uma nova ocorrência de contato após separação/reaproximação ou outra regra de rearmamento explicitamente validada.
- A linguagem “dopamina” é uma analogia funcional: os sinais implementados serão sinais computacionais de valência/recompensa, não uma alegação de reprodução da neurobiologia dopaminérgica.

**Distinção entre requisito e comportamento atual:** o código atual ainda não implementa consumo automático da Beacon positiva, gradiente radial de estímulo ou pulso neural de contato. A UI permite ao usuário mover, desativar, alterar valência/intensidade e remover Beacons; BeaconExperimentController limita o habitat a duas Beacons. A futura remoção automática da positiva e a persistência da negativa após contato são requisitos aprovados, ainda não implementados.

### 10.2 Objetivo de participação neural

O mantenedor estabeleceu como objetivo de investigação aumentar substancialmente a participação funcional da rede de 500 neurônios, com uma referência desejada de aproximadamente 150–200 neurônios participantes.

Esse número ainda não deve ser interpretado como exigência de 150–200 disparos simultâneos em um único tick. A avaliação deve separar explicitamente:
- neurônios únicos que dispararam em uma janela temporal definida;
- neurônios que disparam simultaneamente por tick;
- taxa média e distribuição de disparos por neurônio/população;
- participação sensorial, associativa e motora;
- estabilidade, seletividade, resposta a estímulos e sinais de saturação.

A janela temporal que dará significado operacional ao alvo 150–200 será definida depois da medição da baseline. O objetivo não autoriza reduzir limiares ou aumentar correntes sem controle de seletividade, estabilidade e distribuição populacional.

### 10.3 Sequência proposta das sete rodadas

| Rodada | Foco | Entrega/critério |
|---|---|---|
| 1 | Auditoria da semântica das métricas e baseline da topologia Runtime; comparação de ausência de fundo, fundo espontâneo e canais sensoriais positivos/negativos | CSV reproduzível, telemetria de neurônios únicos por população e identificação das lacunas atuais |
| 2 | Análise dos CSVs e logs reais do dispositivo; replicação da participação em janelas temporais e populações | Distinguir contagem instantânea, participação temporal e comportamento de dispositivo |
| 3 | Curva de resposta do neurônio LIF isolado a corrente, duração, limiar, constante de membrana e refratariedade | Mapear a excitabilidade sem ainda alterar o Runtime |
| 4 | Sensibilidade da rede a excitabilidade e força de entrada em múltiplas seeds | Identificar regiões de parâmetros que recrutam mais neurônios sem saturação |
| 5 | Auditoria de equilíbrio excitação/inibição, conectividade e recrutamento entre populações | Determinar se a baixa participação decorre de drive, inibição, topologia ou isolamento de populações |
| 6 | Comparação controlada de homeostase de atividade com a baseline sem homeostase | Verificar se ajustes graduais estabilizam participação útil e preservam seletividade; sem promoção automática ao Runtime |
| 7 | Normalização adaptativa por baseline motor pareado no mesmo ensaio, com seeds novas e controles/ablações | Verificar se a subtração da atividade basal por população melhora a separação sem elevar falsas ações; não promover parâmetros automaticamente |

As rodadas podem ser encerradas antes da sétima se as evidências forem suficientes; o limite de sete é um teto, não uma obrigação de executar sete variações redundantes. Cada rodada deve declarar hipótese, controle, seed(s), métricas, critérios, resultado e limitações. Não alterar várias famílias de parâmetros simultaneamente sem um desenho capaz de isolar seus efeitos.

### 10.4 Duas etapas de implementação posteriores à trilha

**Etapa A — interação com Beacons:** implementar gradiente de estímulo por distância, contato baseado no centro lógico/geometria do corpo, pulso positivo e consumo da Beacon positiva, pulso negativo com permanência/movimentação/desativação da Beacon negativa, e prevenção de múltiplos eventos de contato contínuo.

**Etapa B — participação/excitabilidade neural:** aplicar somente os mecanismos apoiados pelas rodadas (ou menos, se houver evidência suficiente). Não há meta fixa de 150–200 neurônios ativos: o mantenedor esclareceu em 2026-12-02 que essa faixa era exploratória e não deve enviesar decisões. A instrumentação integrada já reportou mais de 400 neurônios únicos em uma janela; isso, isoladamente, não demonstra participação funcional. A implementação deverá priorizar seletividade, propagação útil, estabilidade e consequência comportamental, mesmo que isso não exija alterar a excitabilidade global.

As duas etapas permanecem separadas da rodada de auditoria: adicionar testes e telemetria não significa que o gradiente/consumo ou uma nova política de excitabilidade já tenham sido implementados.

## 11. Rodada 1/7 — auditoria de atividade neural e semântica de valência

**Estado:** implementada no repositório em 2026-12-02; execução local e leitura dos resultados ainda pendentes.

### 11.1 Evidência observacional registrada pelo mantenedor

O relato de sessões de aproximadamente 20 minutos, seguido de observação adicional prolongada, contém os seguintes sinais comportamentais exploratórios:

- Sem Beacons, a Sphere estabeleceu uma rotina de circulação predominantemente na região inferior, alternando entre lados do habitat e orbitando pontos sem estímulo visível.
- A Beacon positiva colocada na parte superior, inicialmente com intensidade crescente de 0,5 a 1,0, não produziu reação imediata durante cerca de três minutos.
- Com Beacon positiva superior e negativa inferior, houve inicialmente circulação próxima da negativa; após aproximadamente dois minutos surgiram deslocamentos (“saltos”) entre regiões. Após cerca de quatro a cinco minutos, a Sphere foi observada na região superior, muito próxima da Beacon positiva.
- Após desativar as duas Beacons, a Sphere permaneceu circulando na região superior, aproximadamente onde a positiva havia estado.
- Duas Beacons positivas na parte inferior não deslocaram imediatamente a Sphere da região superior.
- Ao inverter as valências (negativa superior/positiva inferior), a Sphere passou a visitar e circular na região inferior. Ao restaurar positiva superior/negativa inferior, retornou à rotina superior mais rapidamente, em aproximadamente um minuto.- Desativadas novamente as duas Beacons, a rotina superior persistiu.
- Em observação posterior, a Beacon superior foi alterada de positiva para negativa e permaneceu isolada por aproximadamente cinco minutos sem afastamento claro. Com a Beacon inferior positiva ativada, a Sphere fez visitas breves à região inferior, retornou e permaneceu perto da antiga Beacon positiva, agora negativa, por aproximadamente dez minutos. O mantenedor observou contatos ocasionais da extremidade do corpo com a Beacon negativa. Mais tarde começaram novos deslocamentos em direção à Beacon positiva inferior.

**Interpretação limitada:** os relatos são compatíveis com aproximação positiva e persistência de tendência espacial, mas ainda não demonstram aprendizagem causal nem aversão negativa funcional. A permanência junto à Beacon que mudou de positiva para negativa pode refletir uma preferência espacial/hábito anterior que supera a nova contingência, ou ausência de uma resposta aversiva efetiva. O contato ocasional observado não prova, por si só, que tenha ocorrido um evento de interação pelo critério geométrico atual. A assimetria positiva/negativa permanece hipótese para teste, não conclusão.

### 11.2 Achados de auditoria no código atual

1. **Métrica de “neurônios ativos” era instantânea.** NetworkSnapshot.firingNeuronCount deriva de spikesThisStep; o scheduler publica um snapshot com os spikes do último tick, embora SimulationFrame.spikesInWindow retenha os spikes de toda a janela de observação. A tela imersiva mostrava esse valor como “Neurônios ativos”. Portanto, a contagem visual de 0–4 (ou 3–10) relatada pelo mantenedor não representa neurônios únicos participantes ao longo de segundos; representa eventos de spike no último tick do snapshot. Isso não prova que a rede tenha participação ampla: apenas mostra que a métrica exibida não era apropriada para concluir isso.
2. **Baseline de dinâmica:** o serviço usa 500 neurônios, COMBINED_DAMPING, topologia SPHERE_SENSORIMOTOR_DIRECTIONAL_V3, layout direcional, STDP e modulação por recompensa. O factory fornece drive espontâneo padrão de 2 Hz por neurônio, com pulsos de 32 nA. Os parâmetros LIF padrão são repouso/reset −70 mV, limiar −55 mV, constante de membrana 20 ms, resistência 10 MΩ e refratariedade 2 ms.
3. **Homeostase não está habilitada no Runtime:** HomeostasisConfig existe na rede, mas a criação da rede no serviço não fornece homeostasisConfig. Isso é um candidato de investigação, não prova de causa da baixa participação e não justifica ativá-la sem comparação controlada.
4. **Valência sensorial é codificada por identidade de neurônio, não por sinal de corrente de sinal oposto.** Para a primeira Beacon, os dois neurônios de contexto positivo (IDs 076–077) e os dois negativos (078–079) pertencem à população sensorial e são excitadores no layout atual. O serviço aplica corrente externa positiva de 32 nA aos alvos sensoriais recrutados, independentemente da valência. Logo, a valência negativa não equivale hoje a uma entrada elétrica inibitória.
5. **Recompensa negativa não é um comando motor aversivo direto.** O evento de interação produz recompensa escalar; o Critic processa o erro TD e o serviço encaminha o sinal de recompensa para a plasticidade por elegibilidade. A aplicação atual modifica pesos sinápticos elegíveis (somente sinapses excitatórias no mecanismo existente); o valor do Critic não entra diretamente na seleção feita pelo decoder motor. Portanto, o Runtime não contém atualmente uma via direta de “Beacon negativa → comando de afastamento”.
6. **Não existe ainda influência de área com gradiente de distância.** BeaconSensorEncoder normaliza o vetor de bearing para preservar a direção e recruta canais direcionais/valência; a quantidade de alvos não aumenta progressivamente com a proximidade. StimulusBeacon possui interactionRadius, usado como zona de interação, não um raio separado de influência com gradiente. BeaconInteractionTask emite um evento ao entrar nessa zona, não uma corrente de contato intensa. Também não remove automaticamente a Beacon positiva: a remoção atual é uma ação explícita do usuário.

Esses fatos tornam plausível que a Sphere esteja recebendo pistas sensoriais de valência sem possuir um mecanismo motor aversivo explícito, e que o efeito das Beacons não cresça como o gradiente agora solicitado. Ainda é necessário validar a resposta dinâmica real das populações com testes e logs.

### 11.3 Instrumentação implementada

- O campo firingNeuronCount foi documentado como contagem de spikes no último tick, não como total de neurônios ativos em janela.
- A interface de diagnóstico passou a rotular esse valor como “Disparos no último tick”.
- SpatialDiagnostics e o log SPATIAL_DIAG agora informam neurônios únicos que dispararam desde o diagnóstico anterior e a contagem por população.
- A instrumentação usa a janela agregada existente e não registra cada spike individual em produção.

### 11.4 Experimento automatizado criado

Foi adicionado Sphere500RuntimeActivityAuditExperimentTest, que usa a topologia direcional de 500 neurônios e os parâmetros centrais da criação de rede do Runtime, com pesos iniciais novos (sem restaurar o arquivo aprendido específico do dispositivo). Compara quatro condições:

- baseline sem Beacon, com drive espontâneo de 2 Hz;
- controle sem entrada externa e com drive espontâneo desligado;
- estímulo sensorial positivo estável de 32 nA nos três neurônios de bearing à direita e dois neurônios de contexto positivo;
- o mesmo estímulo espacial e magnitude nos neurônios de contexto negativo.

Para cada condição, coleta três janelas de um segundo: spikes totais, taxa média por neurônio, neurônios únicos ativos, fração de participação, pico simultâneo por tick e spikes/neurônios únicos por população. O CSV é gravado em core/neural/build/reports/experiments/sphere500-runtime-activity-audit.csv.

**Limitações:** a experiência é uma reprodução determinística de uma rede recém-criada com parâmetros centrais idênticos aos do Runtime; não importa pesos consolidados restaurados no dispositivo, não reproduz a trajetória corporal real e mantém fixos os cinco alvos sensoriais durante o estímulo. É uma auditoria de recrutamento de circuito, não um benchmark de comportamento ou uma prova de aprendizagem. Os resultados do CSV ainda dependem da execução local.

### 11.5 Pesquisa técnica que orienta as próximas rodadas

A literatura de homeostase neural não recomenda simplesmente maximizar disparos. Mecanismos homeostáticos podem regular taxas, excitabilidade intrínseca e propriedades dinâmicas como burstiness; também podem agir sobre força sináptica e equilíbrio excitação/inibição. Por isso, as próximas rodadas devem buscar uma faixa de participação distribuída que mantenha seletividade e estabilidade, e não simplesmente elevar correntes/baixar limiares.

Referências consultadas:
- Niemeyer, Schleimer & Schreiber (2021), “Biophysical models of intrinsic homeostasis: Firing rates and beyond”, *Current Opinion in Neurobiology* 70:81–88. https://doi.org/10.1016/j.conb.2021.07.011
- Wen & Turrigiano (2024), “Keeping Your Brain in Balance: Homeostatic Regulation of Network Function”, *Annual Review of Neuroscience* 47:41–61. https://doi.org/10.1146/annurev-neuro-092523-110001
- “Homeostatic plasticity and excitation-inhibition balance: The good, the bad and the ugly” (2022). https://pmc.ncbi.nlm.nih.gov/articles/PMC9477500/

**Próximo passo da rodada 1:** o mantenedor executa o teste, envia o CSV e, idealmente, coleta uma sessão curta em Android com a nova linha uniqueActiveNeurons/activeByPopulation. Só então interpretaremos o tamanho real da participação neural e decidiremos a pergunta específica da rodada 2.

### 11.6 Resultados da execução local — 2026-12-02

O mantenedor executou o teste Sphere500RuntimeActivityAuditExperimentTest e a compilação de :core:domain:test, :feature:entity:compileDebugKotlin e :app:compileDebugKotlin; ambos os comandos Gradle terminaram com BUILD SUCCESSFUL.

Resumo das três janelas de um segundo por cenário:

| Cenário | Spikes totais (média/s) | Neurônios únicos (média/s) | Fração única | Pico simultâneo por tick |
|---|---:|---:|---:|---:|
| Fundo espontâneo 2 Hz | 862 | 411,0 | 82,2% | 5–6 |
| Sem fundo/entrada | 0 | 0 | 0% | 0 |
| Drive sensorial positivo | 4.926 | 422,7 | 84,5% | 14–17 |
| Drive sensorial negativo | 5.122 | 415,0 | 83,0% | 16–18 |

Distribuição média aproximada de neurônios únicos por janela:
- Baseline: sensorial 86; canais associativos direcionais somados 244; motores somados 81.
- Drive positivo: sensorial 86,7; canais associativos direcionais somados 262; motores somados 74.
- Drive negativo: sensorial 87; canais associativos direcionais somados 254,3; motores somados 73,7.

**Correção importante de leitura do CSV:** a coluna associative_spikes (e sua coluna de neurônios únicos) é zero porque o layout direcional não atribui neurônios ao enum legado ASSOCIATIVE; ele divide os 292 neurônios associativos entre ASSOCIATIVE_LEFT/RIGHT/UP/DOWN. A atividade associativa real está nas quatro colunas direcionais, não no bucket legado vazio.

### 11.7 Interpretação e consequência para a rodada 2

O resultado invalida a hipótese simplista de que apenas 3–15 neurônios participam da rede. Em uma janela de um segundo, 411 neurônios em média já disparam sob o drive espontâneo de 2 Hz. Isso ultrapassa o alvo exploratório inicial de 150–200 neurônios únicos por janela.

Contudo, **não demonstra recrutamento funcional coordenado de 411 neurônios**. O drive espontâneo é aplicado por neurônio e, para uma taxa nominal de 2 Hz, a probabilidade de cada neurônio receber pelo menos um evento em um segundo é alta; assim, a contagem de neurônios únicos fica dominada pelo fundo estocástico. O controle sem drive fica completamente silencioso. A métrica de neurônios únicos, isolada, não separa participação evocada de atividade espontânea.

Os drives sensoriais aumentam fortemente a quantidade de spikes (aproximadamente 5,7–5,9 vezes o baseline), mas elevam a média de neurônios únicos apenas de 411 para 423 no caso positivo e 415 no negativo. Portanto, o aumento observado é sobretudo de frequência/repetição nos neurônios já recrutados, não de expansão equivalente do conjunto de participantes. O pico simultâneo aumenta de 5–6 para 14–18 spikes/tick, mas continua muito abaixo de 150–200 simultâneos.

Os dois canais de valência geram volumes totais parecidos e ambos recrutam fortemente o canal associativo RIGHT no estímulo de bearing utilizado. Este ensaio mantém a geometria/bearing fixa e não mede afastamento, aproximação, seleção motora causal ou aprendizagem; não se pode inferir aversão/atração a partir dele.

**Revisão do alvo 150–200:** não devemos mais usar “neurônios únicos por segundo” como alvo de implementação. Essa métrica já excede o alvo por causa do drive de fundo e satura perto do total da rede. Também não devemos converter 150–200 em disparos simultâneos sem justificativa funcional. Na rodada 2, precisamos definir participação útil como atividade evocada acima da baseline, com seletividade direcional/valência e propagação entre populações, usando controles pareados com e sem estímulo e quantificando:
- diferença de spikes e neurônios ativos entre estímulo e baseline pareada;
- taxa por neurônio/população e dispersão entre neurônios;
- coincidência temporal e persistência de recrutamento associativo/motor após a entrada sensorial;
- resposta ao retirar o estímulo e estabilidade da atividade;
- resultados com drive espontâneo separado, reduzido e desligado.

A próxima análise deve também incorporar a sessão Android real, porque o teste usa uma rede recém-criada e pesos iniciais, não o estado consolidado carregado no dispositivo. O log de SPATIAL_DIAG solicitado ao mantenedor ainda não foi fornecido; até recebê-lo, não devemos afirmar que a atividade observada no aparelho coincide com esta simulação determinística.


## 12. Rodada 2/7 — dinâmica temporal evocada e propagação entre populações

**Estado:** teste automatizado adicionado em 2026-12-02; execução local e interpretação dos CSVs pendentes.

### 12.1 Pergunta experimental

Quando uma Beacon é codificada como entrada sensorial, a atividade adicional permanece restrita à população sensorial e ao canal associativo correspondente, ou é acompanhada por uma alteração temporal mensurável nas populações associativas direcionais e motoras? A resposta persiste brevemente depois da retirada da entrada? A valência positiva e negativa, mantendo bearing e magnitude iguais, produzem perfis distintos?

A rodada não presume que a atividade motora seja uma decisão funcional: mede disparos nas populações motoras como indicador intermediário. Não mede saída do decoder, movimento do corpo, aquisição de preferência nem causalidade da seleção de ação.

### 12.2 Desenho automatizado

Foi adicionado `Sphere500BeaconEvokedPropagationExperimentTest` em:

`core/neural/src/test/kotlin/dev/snnsphere/neural/Sphere500BeaconEvokedPropagationExperimentTest.kt`

O ensaio cruza:
- oito seeds fixas (98201–98208);
- drive espontâneo desligado (0 Hz) e configuração nominal do Runtime (2 Hz);
- controle sem Beacon, Beacon positiva e Beacon negativa;
- dez bins consecutivos de 100 ms com condição ativa;
- cinco bins de 100 ms após retirar a entrada Beacon, sem novos estímulos externos.

O estímulo positivo e negativo usa o mesmo bearing à direita, a mesma corrente sensorial de 32 nA e a mesma topologia Sphere-500 V3. O controle percorre os mesmos intervalos sem Beacon. Cada bin registra spikes por população: sensorial, quatro associativas direcionais e quatro motoras. O relatório é gravado em:

`core/neural/build/reports/experiments/sphere500-beacon-evoked-propagation.csv`

### 12.3 Métricas e leitura prevista

A análise deve comparar, por seed e nível de drive espontâneo:
- spikes sensoriais, associativos direcionais e motores por bin;
- diferença entre cada valência e o controle sem Beacon;
- seletividade do canal associativo RIGHT frente aos três canais associativos não-alvo;
- distribuição entre as quatro populações motoras;
- evolução temporal durante a entrada e depois da retirada do estímulo;
- diferença entre drive espontâneo desligado e nominal de 2 Hz.

A hipótese de propagação recebe suporte observacional se a entrada sensorial for seguida por resposta adicional consistente em populações associativas e/ou motoras, acima do controle pareado e replicada entre seeds. Uma diferença apenas sensorial indicará que a codificação alcança a entrada, mas não fornece evidência de propagação downstream. Persistência pós-retirada será descrita como dinâmica residual, não como memória aprendida.

### 12.4 Limitações e critérios de cautela

- O ensaio usa redes recém-criadas e pesos iniciais; não carrega estado aprendido/restaurado do Android.
- O bearing é fixo à direita; a rodada não é uma varredura espacial completa.
- O estímulo é aplicado diretamente aos alvos produzidos pelo encoder, com semântica de corrente agendada por tick; não simula ainda o gradiente radial de influência ou o pulso de contato aprovado para a futura Etapa A.
- A atividade em populações motoras não demonstra que o decoder seleciona uma ação, nem que a ação move o corpo.
- A retirada do estímulo mede somente a persistência espontânea da dinâmica da rede; não é teste de retenção de preferência.
- O relatório e as conclusões quantitativas permanecem pendentes até o mantenedor executar o teste e fornecer o CSV.

**Comando de execução local:**

```bash
./gradlew :core:neural:test \
  --tests dev.snnsphere.neural.Sphere500BeaconEvokedPropagationExperimentTest
```

A validação no Moto G06 foi deliberadamente adiada para o encerramento da trilha automatizada, conforme decisão do mantenedor. Nenhuma alteração de parâmetros ou comportamento de produção foi feita nesta rodada.

## 13. Rodada 3/7 — caminho associativo→motor e decisão do decoder

**Estado:** teste executado pelo mantenedor; CSV analisado e evidência registrada em 2026-12-02.

### 13.1 Pergunta experimental

A atividade evocada pela Beacon atravessa a projeção associativa→motora, altera as taxas das quatro populações motoras e produz uma ação selecionada pelo `CompetitiveMotorDecoder`? A remoção seletiva da projeção associativa→motora correspondente reduz a resposta motora e/ou elimina a seleção coerente, mantendo o restante da rede e a entrada sensorial?

### 13.2 Desenho automatizado

Foi adicionado `Sphere500AssociativeToMotorActionAuditExperimentTest` em:

`core/neural/src/test/kotlin/dev/snnsphere/neural/Sphere500AssociativeToMotorActionAuditExperimentTest.kt`

O teste cruza:
- oito seeds fixas (98301–98308);
- controle sem Beacon;
- estímulo Beacon positivo em cada um dos quatro bearings cardinais;
- topologia V3 intacta versus ablação estrutural apenas da projeção associativa→motora do canal correspondente;
- dez bins de 100 ms por condição;
- drive espontâneo desligado, para isolar a resposta evocada.

Em cada bin, registra spikes sensoriais, associativos direcionais e motores por canal, ação selecionada pelo decoder, comando contínuo X/Y e pontuação do canal esperado frente ao maior concorrente. O decoder usa as configurações atuais de produção para evidência, margem e ganho, mas sem inibição por velocidade (velocidade corporal nula), isolando a leitura neural.

O CSV é gravado em:

`core/neural/build/reports/experiments/sphere500-associative-motor-action-audit.csv`

### 13.3 Interpretação causal

A comparação intacto/ablado é a intervenção causal principal. O factory preserva a sequência de seleção dos alvos estruturais durante a ablação e omite somente as arestas da população associativa escolhida para sua população motora correspondente. A entrada sensorial, recorrência associativa e outras três projeções associativas→motoras permanecem.

- Se a ablação reduzir especificamente os spikes da população motora correspondente e a seleção da ação esperada, haverá evidência de necessidade daquela projeção para a resposta observada.
- Se a atividade associativa permanecer, mas a saída motora/ação desaparecer, o gargalo estará na projeção ou no acúmulo downstream.
- Se spikes motores direcionais existirem, mas o decoder retornar NEUTRAL ou selecionar ação inconsistente, a investigação deverá focar competição, normalização, suavização e limiares do decoder.
- Se a ablação não alterar a resposta, não se deve concluir que a projeção é dispensável sem verificar se a condição intacta realmente gerou uma resposta acima do controle.

### 13.4 Limitações

- Redes recém-criadas com pesos iniciais; não carrega estado aprendido do Android.
- O estímulo é um drive sensorial de bearing constante, não a interação física, gradiente radial ou pulso de contato da futura Etapa A.
- O teste mede ação selecionada pelo decoder, não deslocamento corporal nem aprendizagem.
- O resultado agregado deve ser analisado por seed e por direção; médias globais podem ocultar assimetrias.
- O ensaio não testa valência negativa nem aquisição/reversão de preferência.
- Nenhum parâmetro de dinâmica, topologia de produção ou comportamento do Runtime é alterado; a ablação existe apenas na configuração experimental.

**Comando de execução local:**

```bash
./gradlew :core:neural:test \
  --tests dev.snnsphere.neural.Sphere500AssociativeToMotorActionAuditExperimentTest
```

A rodada 3 não pressupõe que o aumento de atividade global seja desejável. A decisão sobre excitabilidade, participação ou topologia será guiada pela seletividade e pelo efeito causal sobre a ação, não por uma contagem-alvo de neurônios.


### 13.5 Resultados da execução local — 2026-12-02

O mantenedor executou `Sphere500AssociativeToMotorActionAuditExperimentTest` com sucesso e forneceu o CSV completo (720 linhas: oito seeds, nove condições e dez bins por condição).

A análise foi refeita diretamente das colunas de ação selecionada e da direção codificada no nome da condição. A direção esperada foi mapeada explicitamente (`RIGHT_*` → RIGHT, `LEFT_*` → LEFT, `UP_*` → UP, `DOWN_*` → DOWN); a taxa de acerto publicada em um resumo exploratório anterior não foi reutilizada, pois seu script inferia incorretamente a direção esperada a partir da própria saída.

| Condição intacta | Ação correta | NEUTRAL | Ação incorreta |
|---|---:|---:|---:|
| RIGHT | 71,25% | 28,75% | 0% |
| LEFT | 43,75% | 56,25% | 0% |
| UP | 66,25% | 33,75% | 0% |
| DOWN | 76,25% | 23,75% | 0% |

Nas condições de ablação correspondentes, todas as janelas ficaram NEUTRAL, com zero spikes motores e comando de magnitude zero. O controle sem Beacon também ficou NEUTRAL em todas as janelas.

A atividade associativa permaneceu igual entre as condições intactas e ablacionadas de cada bearing, enquanto a resposta motora desapareceu na ablação. Isso reforça a evidência de que as projeções associativas→motoras testadas são necessárias para a resposta motora evocada nesse ensaio. Não demonstra aprendizagem, deslocamento corporal ou preferência.

A resposta é seletiva quando ocorre: não houve ação direcional incorreta nas janelas intactas; a limitação observada foi a frequência de NEUTRAL. A robustez variou entre seeds e bearings, com LEFT particularmente inconsistente. DOWN apresentou maior taxa de spikes motores e maior comando médio, indicando assimetria entre canais ainda não explicada.

**Correção metodológica:** as taxas acima foram recalculadas a partir do CSV bruto. O resumo anterior que mostrava `expected_action_rate` não é fonte válida para acurácia, porque inferia a ação esperada a partir da primeira ação selecionada. A documentação registra aqui somente a reanálise com mapeamento independente da condição.

## 14. Rodada 4/7 — sensibilidade do decoder motor por replay

**Estado:** teste executado com sucesso pelo mantenedor; 34.560 linhas de replay e 432 agregados analisados em 2026-12-02.

### 14.1 Pergunta experimental

A frequência de respostas NEUTRAL da rodada 3 decorre dos limiares de evidência/margem e da suavização do `CompetitiveMotorDecoder`, ou a atividade motora gravada permanece insuficiente mesmo sob configurações menos conservadoras?

A rodada mantém fixa a resposta neural de entrada e altera somente parâmetros do decoder. Não modifica pesos, excitabilidade, topologia, dinâmica neural ou parâmetros de produção.

### 14.2 Desenho automatizado

Foi adicionado `Sphere500MotorDecoderSensitivityAuditExperimentTest` em:

`core/neural/src/test/kotlin/dev/snnsphere/neural/Sphere500MotorDecoderSensitivityAuditExperimentTest.kt`

O teste lê o relatório bruto da rodada 3:

`core/neural/build/reports/experiments/sphere500-associative-motor-action-audit.csv`

Reproduz os bins de cada seed/condição no decoder. Como a implementação atual do decoder agrega spikes por população e normaliza pela quantidade de neurônios em cada população, o replay reconstrói listas de IDs motores com as mesmas contagens por população e os tamanhos de população da topologia Sphere-500 V3. A identidade individual dos neurônios motores não é usada pelo decoder atual; as contagens por população e a sequência temporal dos bins são preservadas.

A grade contém 48 configurações:
- suavização: 20, 50 e 100 ms;
- evidência mínima: 0; 0,25; 0,5 e 1,0 Hz;
- vantagem mínima: 0; 0,25; 0,5 e 1,0 Hz.

O ganho de comando permanece fixo em 0,025 e a inibição por velocidade em zero, como na rodada 3. O ganho não altera a ação discreta selecionada, portanto não é usado como variável para tentar corrigir NEUTRAL; sua consequência é observada apenas na magnitude do comando.

O teste gera:
- `sphere500-motor-decoder-sensitivity-raw.csv`: resultado de cada configuração em cada seed, condição e bin;
- `sphere500-motor-decoder-sensitivity-summary.csv`: taxas de ação correta, incorreta, NEUTRAL e falsa ativação no controle, além de spikes motores, magnitude do comando e scores.

### 14.3 Critérios de interpretação

- Uma configuração só será candidata se elevar a taxa de ação correta sem elevar ações incorretas.
- A condição CONTROL sem Beacon mede falsas ativações no controle silencioso.
- As condições ablacionadas verificam se a redução de limiares faz o decoder inventar ações quando a projeção associativa→motora não produz spikes motores.
- A análise será estratificada por direção e seed; bins da mesma seed não serão tratados como observações independentes.
- A escolha não será feita pela maior taxa de ação isoladamente: uma configuração que converta silêncio em ação será rejeitada.
- Se nenhuma configuração melhorar a resposta sem falsos positivos, a evidência apontará para insuficiência/instabilidade da atividade motora, e não para simples excesso de conservadorismo do decoder.

### 14.4 Limitações

- O replay utiliza os spikes agregados por população exportados na rodada 3, não a identidade individual dos neurônios motores. Isso é equivalente para a implementação atual do decoder, mas não para um futuro readout que dependa da identidade ou correlação entre neurônios.
- O controle da rodada 3 foi executado com drive espontâneo desligado. Portanto, esta rodada mede falsas ativações no controle silencioso e nas condições ablacionadas, mas não certifica robustez do decoder contra o fundo espontâneo nominal de 2 Hz do Runtime.
- A rede não é simulada novamente; nenhuma inferência nova sobre propagação neural é feita.
- Não mede deslocamento corporal, aprendizagem ou preferência espacial.
- Os resultados permanecem pendentes até a execução local e a análise dos dois CSVs.

**Pré-requisito:** o CSV da rodada 3 precisa existir no diretório de relatórios do módulo `:core:neural`. Se o relatório tiver sido removido por uma limpeza do Gradle, execute primeiro a rodada 3 e depois a rodada 4 em comandos separados.

**Comando de execução local:**

```bash
./gradlew :core:neural:test \
  --tests dev.snnsphere.neural.Sphere500MotorDecoderSensitivityAuditExperimentTest
```

Nenhuma configuração da grade é aplicada ao Runtime. O objetivo é localizar o gargalo com replay controlado, não escolher prematuramente novos parâmetros de produção.


### 14.5 Resultados da execução local — 2026-12-02

O mantenedor executou `Sphere500MotorDecoderSensitivityAuditExperimentTest` com sucesso. Os dois CSVs foram publicados no commit `f6d400a` e analisados diretamente da branch. O resumo contém 432 linhas (48 configurações × nove condições); o relatório bruto contém 34.560 linhas (48 × 720 observações originais).

A taxa direcional foi calculada usando a ação esperada derivada da condição (`RIGHT_*`, `LEFT_*`, `UP_*`, `DOWN_*`), nunca da ação selecionada. Cada configuração foi avaliada nas quatro condições intactas, no controle e nas quatro ablações.

**Melhor desempenho entre configurações sem falsas ativações observadas:**

| Direção | Ação correta | NEUTRAL | Incorreta |
|---|---:|---:|---:|
| RIGHT | 87,50% | 12,50% | 0% |
| LEFT | 78,75% | 21,25% | 0% |
| UP | 86,25% | 13,75% | 0% |
| DOWN | 90,00% | 10,00% | 0% |
| **Média macro** | **85,63%** | **14,38%** | **0%** |

Três combinações tiveram esse mesmo resultado:
- suavização 20 ms, evidência mínima 0 Hz, vantagem mínima 0,25 Hz;
- suavização 20 ms, evidência mínima 0,25 Hz, vantagem mínima 0 Hz;
- suavização 20 ms, evidência mínima 0,25 Hz, vantagem mínima 0,25 Hz.

A primeira é a combinação com menor exigência explícita de evidência, mas todas as três mantiveram o controle e as ablações sem ação. Não há motivo para escolher entre elas apenas com este conjunto de dados.

Como referência, a configuração correspondente aos parâmetros usados na rodada 3 (`smoothing=0.05`, `minimumEvidence=0.5`, `minimumAdvantage=1.0`) obteve:
- RIGHT 71,25%;
- LEFT 43,75%;
- UP 66,25%;
- DOWN 76,25%;
- média macro 64,38%;
- zero ações incorretas, controle neutro e ablações neutras.

Assim, a melhor região da grade elevou a taxa média de ação correta em aproximadamente 21,25 pontos percentuais, sem ações direcionais incorretas nas condições intactas e sem falsas ativações no controle silencioso ou nas condições ablacionadas. A melhoria é atribuível à leitura temporal/limiares do decoder no replay, não a uma alteração ou aprendizagem da rede.

**Resultado negativo importante:** as três configurações com evidência mínima 0 e vantagem mínima 0 geraram ações mesmo quando todos os scores eram zero. O decoder desempata a ordenação escolhendo uma população mesmo com empate completo; como os dois limiares aceitam zero, o silêncio vira ação (LEFT) no controle e nas ablações. Essas três configurações devem ser rejeitadas. Isso revela um caso de borda concreto: o decoder precisa exigir vantagem estritamente positiva ou rejeitar explicitamente empates/ausência de evidência, independentemente do limiar configurado.

Das 48 configurações, 45 não produziram falsa ativação no controle silencioso nem nas ablações; três falharam exatamente no caso de empate com limiares zerados. Nas 45 restantes, nenhuma ação incorreta foi registrada nas condições intactas.

A suavização mais rápida foi melhor neste replay: a média macro de ação correta, agregada sobre as combinações de limiar, foi aproximadamente 72,66% para 20 ms, 70,82% para 50 ms e 69,49% para 100 ms. Isso é uma tendência descritiva do conjunto e não uma estimativa independente, pois as mesmas oito seeds e bins são reutilizados em cada configuração.

**Interpretação:** a rodada demonstra que parte substancial da taxa NEUTRAL da rodada 3 era consequência dos critérios e da suavização do decoder, não de ausência total de informação motora. A atividade gravada já continha evidência direcional aproveitável, particularmente quando lida com suavização mais rápida e margem menor. Entretanto, LEFT continua sendo o canal mais fraco e a resposta continua variando entre seeds.

**Limitação crítica:** o controle de origem foi executado com drive espontâneo desligado. Portanto, ausência de falsas ativações neste ensaio não certifica ausência de falsas ativações sob o fundo espontâneo nominal do Runtime (2 Hz). Os resultados são replay offline e não autorizam alterar os parâmetros de produção nem concluir que o movimento corporal sustentado melhorará.

### 14.6 Decisão após a rodada 4

A hipótese de que o decoder estava excessivamente conservador recebe suporte: uma região menos conservadora da grade melhorou a taxa de ação correta em 21,25 pontos percentuais em relação à configuração de referência, sem falsos positivos nos controles disponíveis.

Não se deve, porém, adotar imediatamente essa configuração no Runtime. A próxima investigação deve validar robustez contra atividade espontânea nominal e ruído sem Beacon, preservando as condições ablacionadas como controles negativos. Também deve resolver o caso de empate completo no decoder. A assimetria LEFT e a dependência de seed permanecem abertas.

Nenhum parâmetro de produção foi alterado nesta rodada.


## 15. Rodada 5/7 — robustez do decoder sob atividade espontânea nominal

**Estado:** experimento implementado; aguardando execução local e análise dos relatórios.

### 15.1 Pergunta experimental

As configurações candidatas identificadas na rodada 4 mantêm seletividade direcional quando a rede neural é novamente simulada com o fundo espontâneo nominal de 2 Hz? O fundo, sem Beacon, pode produzir ações espúrias? A ablação da projeção associativa→motora correspondente continua reduzindo a seleção da ação esperada, mesmo quando existe atividade espontânea?

A rodada 5 reexecuta a rede. Não reutiliza os spikes agregados da rodada 3 nem faz replay offline. Assim, a atividade espontânea e a atividade evocada interagem dentro da dinâmica neural durante a simulação.

### 15.2 Desenho automatizado

Foi adicionado:

`core/neural/src/test/kotlin/dev/snnsphere/neural/Sphere500MotorDecoderBackgroundRobustnessExperimentTest.kt`

O teste usa:
- Sphere-500, topologia direcional V3 e dinâmica `COMBINED_DAMPING`;
- fundo espontâneo de 2 Hz, igual ao valor nominal usado nas auditorias anteriores;
- oito seeds novas (98401–98408);
- controle sem Beacon e Beacons positivas nos quatro bearings cardinais;
- condições intactas e ablação seletiva da projeção associativa→motora correspondente para cada direção;
- dez bins consecutivos de 100 ms por condição;
- cinco configurações de decoder, todas recebendo a mesma sequência de spikes motores de cada execução.

Configurações comparadas:
- `runtime_reference`: suavização 50 ms, evidência mínima 0,5 Hz, vantagem mínima 1,0 Hz;
- `candidate_zero_evidence_quarter_margin`: 20 ms, 0 Hz, 0,25 Hz;
- `candidate_quarter_evidence_zero_margin`: 20 ms, 0,25 Hz, 0 Hz;
- `candidate_quarter_evidence_quarter_margin`: 20 ms, 0,25 Hz, 0,25 Hz;
- `adversarial_zero_zero`: 20 ms, 0 Hz, 0 Hz, incluída deliberadamente para reproduzir o caso de empate completo identificado na rodada 4.

O ganho de comando permanece em 0,025 e a inibição por velocidade em zero, para manter a comparação focada na suavização e nos limiares. Cada decoder é reinicializado por condição/seed e recebe os mesmos spikes de cada bin, permitindo comparação pareada.

### 15.3 Relatórios e métricas

O teste gera:
- `sphere500-motor-decoder-background-robustness-raw.csv`: ação selecionada, contagens motoras por direção, magnitude do comando e scores por candidato/seed/condição/bin;
- `sphere500-motor-decoder-background-robustness-summary.csv`: resultados por seed e agregados (`ALL`) para cada candidato e condição.

Nas condições intactas, serão avaliadas ação correta, ação incorreta e NEUTRAL. No controle e nas condições ablacionadas, qualquer ação não neutra será contabilizada como falsa ativação; isso é especialmente importante porque, com fundo espontâneo, ablações podem continuar apresentando spikes motores provenientes de outras fontes. Não se deve exigir zero spikes motores como critério de ablação: o que importa é a perda seletiva da resposta direcional e da ação correspondente.

A análise deve:
- comparar candidatos e referência nas mesmas seeds/condições;
- estratificar por direção e seed, sem tratar bins temporais como amostras independentes;
- verificar falsas ativações no controle sem Beacon e nas quatro condições ablacionadas;
- medir se o estímulo direcional melhora a ação esperada em relação ao controle espontâneo;
- verificar se a combinação adversarial 0/0 reproduz a falha de desempate da rodada 4;
- avaliar a variabilidade entre seeds e a assimetria LEFT/DOWN.

### 15.4 Limitações e decisões preservadas

- O fundo de 2 Hz é aplicado pelo gerador de eventos espontâneos da rede; isso não equivale a reproduzir todos os ruídos, estados ou perturbações do Android Runtime.
- A Beacon é representada por bearing constante e corrente sensorial de 32 nA, não por gradiente radial, geometria corporal de contato ou pulso fásico de consumo. Esses mecanismos pertencem à etapa de interação futura.
- A rede usa pesos iniciais e não carrega estado aprendido do Android.
- O teste mede a ação discreta do decoder, não deslocamento corporal, locomoção sustentada ou aprendizagem.
- A ablação remove uma projeção associativa→motora correspondente, mas o fundo espontâneo e outras populações continuam ativos; falsas ativações devem ser avaliadas pela ação selecionada, não pela contagem total de spikes.
- Nenhum parâmetro do decoder de produção, da topologia ou da dinâmica do Runtime é alterado nesta rodada.

**Comando de execução local:**

```bash
./gradlew :core:neural:test \
  --tests dev.snnsphere.neural.Sphere500MotorDecoderBackgroundRobustnessExperimentTest
```

**Pré-requisito:** nenhum CSV de rodadas anteriores é necessário; a rodada 5 cria novas redes e gera seus próprios dados. Os relatórios ficam em `core/neural/build/reports/experiments/`. Como o diretório `build` é ignorado pelo Git, os dois CSVs devem ser adicionados explicitamente com `git add -f` depois da execução.

A hipótese será considerada apoiada somente se pelo menos uma configuração candidata aumentar a ação correta nas condições intactas em relação à referência, sem elevar falsas ativações no controle e nas ablações. Uma configuração que gere ação sob empate/ausência de evidência será rejeitada, mesmo que apresente alta taxa de acerto nas condições estimuladas.


### 15.5 Resultados da execução local — 2026-12-02

O mantenedor executou `Sphere500MotorDecoderBackgroundRobustnessExperimentTest` com sucesso e publicou os dois relatórios no commit `bfb01d3`. A execução contém 3.600 observações brutas (5 candidatos × 8 seeds × 9 condições × 10 bins) e 405 agregados (5 × 9 condições × oito seeds mais agregado `ALL`).

**Resultado central: nenhuma das configurações candidatas da rodada 4 preservou seletividade aceitável sob fundo espontâneo de 2 Hz.** A redução dos limiares aumentou a ação correta em algumas condições estimuladas, mas converteu atividade espontânea em ações frequentes no controle sem Beacon e nas condições ablacionadas.

Resultados agregados (`ALL`), média macro das quatro condições intactas:

| Decoder | RIGHT | LEFT | UP | DOWN | Média macro correta | Falsas ativações no controle |
|---|---:|---:|---:|---:|---:|---:|
| Referência Runtime (50 ms; 0,5; 1,0) | 46,25% | 67,50% | 28,75% | 62,50% | 51,25% | 16,25% |
| Candidato (20 ms; 0; 0,25) | 51,25% | 75,00% | 50,00% | 68,75% | 61,25% | 77,50% |
| Candidato (20 ms; 0,25; 0) | 52,50% | 75,00% | 60,00% | 68,75% | 64,06% | 97,50% |
| Candidato (20 ms; 0,25; 0,25) | 51,25% | 75,00% | 50,00% | 68,75% | 61,25% | 77,50% |
| Adversarial (20 ms; 0; 0) | 52,50% | 75,00% | 60,00% | 68,75% | 64,06% | 100,00% |

As taxas de ação incorreta nas condições intactas também cresceram com os candidatos mais permissivos. Na configuração de referência, RIGHT/LEFT/UP/DOWN apresentaram respectivamente 6,25%, 0%, 2,50% e 2,50% de ações incorretas; no candidato 20 ms/0,25/0,25, as taxas foram 36,25%, 17,50%, 36,25% e 23,75%. A melhoria aparente em acertos não pode ser interpretada isoladamente: o decoder está emitindo ações com muito mais frequência, inclusive sem Beacon e após ablação.

Nas condições ablacionadas, a fração de janelas com alguma ação não neutra foi:
- referência: RIGHT 16,25%; LEFT 23,75%; UP 22,50%; DOWN 16,25%;
- candidato 20 ms/0,25/0,25: RIGHT 81,25%; LEFT 85,00%; UP 87,50%; DOWN 86,25%;
- candidato 20 ms/0,25/0: RIGHT 93,75%; LEFT 93,75%; UP 100%; DOWN 95,00%.

Portanto, a projeção removida já não protege contra seleção da ação correspondente quando o fundo espontâneo e as demais populações motoras permanecem ativos. A ação selecionada pode ser produzida por atividade residual/competidora; a ablação é um controle negativo para causalidade direcional, não uma promessa de silêncio total.

A configuração adversarial 0/0 gerou ação em 100% das janelas do controle e em 100% das janelas de todas as condições ablacionadas, reproduzindo e ampliando o problema de ausência de critério de rejeição. Porém, o problema não se limita ao empate completo: limiares baixos e suavização rápida também são permissivos demais diante da atividade espontânea.

**Interpretação:** a rodada 4 identificou uma região que melhora a leitura de séries com controle silencioso; a rodada 5 mostra que essa região não generaliza para o fundo espontâneo nominal. A referência de Runtime também não é satisfatória (16,25% de falsas ativações no controle), mas é substancialmente mais conservadora que os candidatos. Nenhum dos cinco decoders satisfaz o critério de robustez. A hipótese de que bastaria reduzir suavização e limiares para resolver NEUTRAL é rejeitada como conclusão de produção.

**Limitações:** oito seeds e dez bins por condição fornecem uma auditoria exploratória, não uma estimativa definitiva de desempenho. Os bins da mesma seed são temporalmente relacionados. O ensaio usa Beacon de bearing fixo e pesos iniciais; não mede movimento corporal nem aprendizagem. O fundo estocástico pode produzir atividade em todas as populações, e a avaliação deve considerar simultaneamente acerto, erro e falso acionamento.

### 15.6 Decisão após a rodada 5

- Não adotar nenhuma configuração candidata da rodada 4 no Runtime.
- Não alterar os parâmetros de produção nesta rodada.
- Preservar a referência apenas como baseline comparativo, não como solução já validada: ela também apresentou falsas ativações.
- A próxima pergunta experimental deixa de ser “qual limiar baixo aumenta acertos?” e passa a ser “qual regra de rejeição separa evidência direcional evocada de atividade espontânea/competidora?”.
- A rodada 6 foi especificada como calibração controlada do readout sobre as séries brutas da rodada 5. Seu desenho e critérios executáveis estão registrados na seção 16.
- Se nenhuma região de limiares separar os controles das condições estimuladas, a investigação deverá sair da simples calibração de limiar e examinar representação/população motora, normalização por baseline adaptativo ou um mecanismo explícito de rejeição/abstenção. Não se deve aumentar excitabilidade ou alterar topologia para compensar um readout que confunde ruído com evidência.


## 16. Rodada 6/7 — calibração de evidência absoluta, margem e suavização

**Estado:** experimento automatizado implementado; aguardando execução local e análise dos relatórios.

### 16.1 Pergunta experimental

Existe uma região conjunta de suavização temporal, evidência absoluta mínima e vantagem mínima entre o primeiro e o segundo score que preserve a resposta direcional nas quatro condições intactas e, ao mesmo tempo, rejeite atividade espontânea no controle e atividade residual nas quatro condições ablacionadas?

A rodada 5 mostrou que reduzir limiares melhora a taxa bruta de acerto, mas também aumenta drasticamente falsas ativações. A rodada 6 testa uma grade mais ampla de limiares positivos, em vez de procurar apenas uma configuração mais permissiva. O objetivo primário é rejeitar falsos acionamentos; acerto direcional só será otimizado entre configurações que respeitem os controles negativos.

### 16.2 Desenho automatizado

Foi adicionado:

`core/neural/src/test/kotlin/dev/snnsphere/neural/Sphere500MotorDecoderThresholdCalibrationExperimentTest.kt`

O teste lê o relatório bruto da rodada 5:

`core/neural/build/reports/experiments/sphere500-motor-decoder-background-robustness-raw.csv`

Como as cinco configurações da rodada 5 receberam exatamente a mesma sequência de spikes motores em cada seed/condição/bin, a rodada 6 usa apenas as linhas `runtime_reference` como cópia canônica das janelas neurais. Isso evita duplicar observações e mantém a ordem temporal dos dez bins.

A grade contém 126 configurações:
- suavização: 20, 50 e 100 ms;
- evidência absoluta mínima: 0,25; 0,5; 1; 2; 4; 6 e 8 Hz;
- vantagem mínima: 0,25; 0,5; 1; 2; 4 e 6 Hz.

Uma configuração adversarial adicional (20 ms, evidência zero e margem zero) é mantida como controle de regressão para o defeito de empate completo observado nas rodadas anteriores. Ela não é candidata de produção e deve ser rejeitada.

Para cada configuração, o teste reinicializa o decoder por seed/condição e reproduz os mesmos dez bins de 100 ms. As contagens por população são reconstruídas com IDs sintéticos repetidos, preservando as contagens observadas e os 28 neurônios de cada população motora. Isso é equivalente para o decoder atual, que agrega spikes por população e não usa a identidade individual do neurônio. Nenhum novo sorteio neural é realizado.

### 16.3 Relatórios e métricas

O teste gera:
- `sphere500-motor-decoder-threshold-calibration-raw.csv`: ação selecionada, contagens motoras, score vencedor, segundo score, margem, score esperado e magnitude do comando em cada bin;
- `sphere500-motor-decoder-threshold-calibration-summary.csv`: taxas por seed e agregadas (`ALL`) para cada candidato/condição.

Nas quatro condições intactas, serão avaliadas ação correta, incorreta e NEUTRAL. No controle e nas quatro condições ablacionadas, a métrica de falsa ativação será a fração de bins com qualquer ação não neutra. As ablações não são tratadas como redes silenciosas: o critério é rejeitar seleção motora não sustentada pela projeção direcional removida.

A análise deverá:
- procurar configurações com baixa falsa ativação no controle e em todas as ablações;
- verificar ação incorreta nas quatro condições intactas;
- comparar a ação correta somente entre configurações que satisfaçam os controles negativos;
- estratificar resultados por direção e seed, sem considerar bins temporais correlacionados como réplicas independentes;
- verificar se o controle adversarial 0/0 reproduz a seleção arbitrária;
- relatar explicitamente se nenhuma configuração satisfizer os critérios, sem escolher “a menos ruim” como parâmetro de produção.

### 16.4 Critérios de decisão e limitações

Uma configuração só poderá ser considerada candidata para uma etapa posterior se demonstrar simultaneamente:
1. falsas ativações ausentes ou residuais muito baixas no controle espontâneo e em cada ablação, sem esconder uma direção problemática na média;
2. ausência de ações direcionais incorretas relevantes nas condições intactas;
3. ação correta claramente superior ao acaso/controle nas quatro direções, com consistência entre seeds;
4. vantagem que não dependa de uma única seed ou de poucos bins.

Os limites quantitativos finais serão avaliados sobre a distribuição por seed, não escolhidos depois de observar apenas a média agregada. Se nenhuma configuração atender aos controles, a calibração por limiar será considerada insuficiente. A investigação seguinte deverá avaliar mecanismos de readout distintos — por exemplo, normalização por baseline ou rejeição explícita — sem alterar excitabilidade, topologia ou parâmetros de produção nesta rodada.

Limitações:
- Trata-se de replay offline de spikes motores da rodada 5, não de uma nova simulação neural.
- O replay conserva as contagens e a sequência temporal por população, mas não a identidade individual nem correlações neuronais.
- O corpo permanece com velocidade zero durante o decoder; não há dinâmica corporal ou validação de locomoção.
- Oito seeds constituem evidência exploratória; os bins de cada seed são temporalmente relacionados.
- O fundo espontâneo é o gerador nominal de 2 Hz do ensaio anterior, não toda a variedade de estados do Android Runtime.
- Nenhum parâmetro de produção, peso neural, topologia ou dinâmica do Runtime é alterado.

**Pré-requisito:** o CSV bruto da rodada 5 precisa existir em `core/neural/build/reports/experiments/`. Se tiver sido removido por limpeza do Gradle, execute primeiro a rodada 5 e depois a rodada 6 em comandos separados.

**Comando de execução local:**

```bash
./gradlew :core:neural:test \\
  --tests dev.snnsphere.neural.Sphere500MotorDecoderThresholdCalibrationExperimentTest
```

Os relatórios ficam em `core/neural/build/reports/experiments/`. Como `build/` é ignorado pelo Git, os dois CSVs deverão ser adicionados explicitamente com `git add -f` após a execução.

Nenhuma configuração da grade é aplicada ao Runtime. Esta rodada encerra a pergunta sobre calibração estática de limiares; caso não exista região seletiva, a próxima investigação deverá mudar de hipótese de readout, não ampliar indiscriminadamente a permissividade do decoder.


### 16.5 Resultados observados

**Execução local confirmada pelo mantenedor:** teste concluído com `BUILD SUCCESSFUL`; os dois CSVs foram preservados e enviados ao repositório no commit `accf6e7`.

Relatórios versionados:
- `core/neural/build/reports/experiments/sphere500-motor-decoder-threshold-calibration-raw.csv`
- `core/neural/build/reports/experiments/sphere500-motor-decoder-threshold-calibration-summary.csv`

O replay produziu 91.440 observações (127 configurações × 720 janelas neurais) e 10.287 linhas de resumo (127 configurações × 9 condições × 9 agrupamentos, incluindo `ALL`). Foram preservadas oito seeds independentes; os dez bins de cada seed/condição continuam sendo medidas temporais correlacionadas.

#### 16.5.1 Fronteira entre rejeição e cobertura

A grade encontrou configurações capazes de rejeitar integralmente as janelas negativas observadas, mas somente ao custo de uma cobertura direcional limitada:

- **74/127 configurações** tiveram zero falsas ativações agregadas tanto no controle espontâneo quanto nas quatro ablações.
- A melhor cobertura direcional média dentro desse grupo foi **31,56%**, com **0% de ações incorretas** e **68,44% de janelas NEUTRAL**.
- A configuração de maior cobertura entre as que mantiveram falsa ativação máxima de até 5% foi `s50_e0p25_m2p0`: **44,69%** de acerto macro, **0%** de ação incorreta, **55,31%** NEUTRAL e falsa ativação máxima de **5%**.
- Nessa configuração, falsas ativações foram: controle 0%; RIGHT ablated 5%; LEFT, UP e DOWN ablated 2,5% cada.
- A cobertura direcional dessa configuração foi desigual: RIGHT 37,5%; LEFT 56,25%; UP 22,5%; DOWN 62,5%.

A configuração `s100_e0p25_m4p0` é um exemplo conservador: zero falsas ativações em todas as condições negativas e zero ações incorretas, mas apenas 31,56% de acerto macro. A cobertura por direção foi RIGHT 36,25%; LEFT 32,5%; UP 11,25%; DOWN 46,25%.

Em contraste, a configuração correspondente aos parâmetros de referência da rodada 5 (`s50_e0p5_m1p0`) obteve 51,25% de acerto macro, mas apresentou 16,25% de falsas ativações no controle e entre 16,25% e 23,75% nas ablações. A taxa de acerto maior, portanto, não representa uma solução seletiva.

#### 16.5.2 Variação entre seeds

A cobertura não foi distribuída uniformemente entre as oito seeds. Na configuração `s50_e0p25_m2p0`, por exemplo, a seed 98403 permaneceu NEUTRAL nas quatro condições intactas; a seed 98407 respondeu apenas a RIGHT, enquanto outras seeds sustentaram respostas em direções diferentes. O padrão conservador `s100_e0p25_m4p0` também apresentou uma seed sem resposta direcional em nenhuma condição intacta.

Isso significa que a média agregada esconde uma heterogeneidade relevante: parte das seeds apresenta sinal suficientemente forte para atravessar os limiares, enquanto outra parte quase nunca o faz. O problema não é apenas encontrar um único par de limiares globais.

#### 16.5.3 Interpretação

A hipótese mais forte — de que uma região de limiares estáticos pode fornecer simultaneamente cobertura direcional ampla, rejeição robusta de atividade espontânea e especificidade causal nas ablações — **não foi sustentada**.

Há, contudo, uma fronteira de compromisso mensurável:
- limiares mais conservadores conseguem rejeitar os controles negativos, mas deixam a maior parte das janelas intactas sem ação;
- limiares mais permissivos recuperam parte da cobertura, mas deixam passar atividade de condições ablacionadas e controle espontâneo;
- a cobertura é assimétrica entre direções e varia muito entre seeds.

Portanto, não é correto concluir que “nenhuma configuração separa qualquer sinal”: a grade encontrou separação parcial e seletiva. Também não é correto declarar o decoder validado: a cobertura, a uniformidade direcional e a consistência entre seeds são insuficientes para uso em produção ou para sustentar locomoção autônoma.

#### 16.5.4 Decisão após a rodada 6

1. Não adotar nenhum candidato da grade como parâmetro de produção.
2. Não alterar excitabilidade, topologia, pesos ou parâmetros do Runtime com base nesta calibração.
3. Preservar `s50_e0p25_m2p0` e `s100_e0p25_m4p0` apenas como pontos de referência na fronteira cobertura/rejeição, não como configurações recomendadas.
4. Tratar a heterogeneidade entre seeds e direções como achado central, não como ruído a ser escondido por uma média.
5. Usar a rodada 7 para investigar se a normalização adaptativa por baseline e a evidência relativa à atividade de fundo conseguem melhorar a separabilidade sem perder a rejeição, com novas seeds, baseline pré-estímulo medida na mesma rede e controles negativos equivalentes.
6. A rodada 7 compara a regra atual com duas alternativas normalizadas predefinidas, usando novas seeds, baseline medida antes do estímulo em cada rede e avaliação por seed/controle negativo. Se a alternativa não resolver o compromisso, a conclusão será que a limitação não se resolve com simples subtração da atividade basal.

**Limitações adicionais:** o replay continua offline e usa velocidade corporal zero. A grade foi avaliada sobre as mesmas oito seeds e janelas que motivaram sua calibração; não há conjunto independente de validação, portanto os melhores pontos estão sujeitos a otimismo de seleção. A rodada 7 deverá evitar apresentar uma configuração selecionada sobre estes mesmos dados como generalização confirmada. Nenhum resultado desta rodada comprova aprendizagem, movimento corporal ou preferência espacial.


## 17. Rodada 7/7 — normalização adaptativa por baseline motor

**Estado:** teste automatizado implementado na branch em 2026-12-02; aguardando execução local, publicação dos CSVs e análise. Nenhum parâmetro de produção foi alterado.

### 17.1 Pergunta experimental

A atividade espontânea de cada população motora varia entre redes/seeds e pode deslocar o centro da competição. Estimar a taxa basal de cada população antes da entrada sensorial, na própria rede que será avaliada, e subtraí-la da atividade posterior melhora a identificação da direção evocada sem transformar flutuações do fundo em ações?

Esta rodada testa uma hipótese de readout diferente da calibração estática das rodadas 5–6. Não presume que normalização resolva o problema: a baseline também é uma estimativa ruidosa, pode variar no tempo e pode remover parte do sinal útil se a atividade basal não for estacionária.

### 17.2 Desenho automatizado

Foi adicionado:

`core/neural/src/test/kotlin/dev/snnsphere/neural/Sphere500MotorDecoderAdaptiveBaselineExperimentTest.kt`

O experimento cria redes Sphere-500 V3 novas com dinâmica `COMBINED_DAMPING`, drive espontâneo nominal de 2 Hz e oito seeds inéditas (98501–98508). Cada combinação seed/condição usa uma única rede ao longo de duas fases consecutivas:

1. **Baseline pré-estímulo:** dez bins de 100 ms sem Beacon, após 250 passos de aquecimento. As taxas de LEFT, RIGHT, UP e DOWN são estimadas separadamente a partir da média das contagens de spikes de cada população, normalizada pelo número de neurônios e duração.
2. **Avaliação:** dez bins subsequentes de 100 ms. O controle permanece sem Beacon; as quatro condições intactas recebem Beacon positiva em bearing cardinal; as quatro condições ablacionadas recebem a mesma entrada sensorial, mas têm removida somente a projeção associativa→motora correspondente.

A baseline é medida dentro da mesma instância neural antes da condição ativa, inclusive nas redes ablacionadas. Assim, não se reutilizam as janelas de outras seeds, não se escolhe parâmetro com base nos resultados desta rodada e não se depende dos CSVs das rodadas 5–6. As oito seeds são novas em relação às séries anteriores. Os bins continuam sendo observações temporais correlacionadas; a unidade de replicação principal permanece a seed/rede.

São comparados três readouts predefinidos:
- **Referência sem normalização:** `CompetitiveMotorDecoder` com 50 ms, evidência mínima 0,5 Hz e margem mínima 1,0 Hz.
- **Baseline normalizada, limiar moderado:** subtrai a taxa basal de cada população da taxa observada em cada bin, remove a média comum entre os quatro canais, aplica suavização de 50 ms e exige evidência de 0,25 Hz e margem de 2,0 Hz.
- **Baseline normalizada, limiar conservador:** mesma transformação, com evidência de 0,25 Hz e margem de 4,0 Hz.

Os dois pares de limiares normalizados são referências predefinidas na fronteira identificada na rodada 6, não parâmetros ajustados às novas seeds. A normalização é calculada por um readout experimental isolado; não altera nem estende a API de produção do decoder.

### 17.3 Relatórios e métricas

O teste gera:
- `sphere500-motor-decoder-adaptive-baseline-raw.csv`: ação selecionada por candidato/seed/condição/bin, baseline por população, contagens motoras observadas e scores/margem do readout;
- `sphere500-motor-decoder-adaptive-baseline-summary.csv`: ação correta, incorreta e neutra nas condições intactas; falsa ativação no controle e nas quatro ablações; taxas por seed e agregadas (`ALL`).

O desenho totaliza 8 seeds × 9 condições × 10 bins ativos × 3 readouts = **2.160 observações**, além de 720 bins de baseline usados para estimar as taxas por rede. O resumo contém 3 × 9 condições × 9 agrupamentos (oito seeds e `ALL`) = **243 linhas de dados**.

A análise deverá comparar:
- falsa ativação no controle e em cada ablação, sem esconder uma direção problemática pela média;
- acerto e ação incorreta em cada bearing intacto;
- neutralidade/cobertura e consistência entre as oito novas seeds;
- estabilidade das taxas basais entre populações e sua relação com os scores normalizados;
- diferença entre readout bruto e normalizado, mantendo a mesma sequência de spikes por rede/bin para os três candidatos.

Não se deve tratar os 10 bins de uma seed como dez réplicas independentes nem selecionar retrospectivamente o melhor limiar e apresentá-lo como validação independente. A comparação principal é entre as três regras já fixadas antes da execução.

### 17.4 Critérios de interpretação e limitações

A normalização só recebe suporte se reduzir falsas ativações no controle e nas ablações sem destruir a cobertura das quatro direções, sem aumentar ações incorretas e sem depender de poucas seeds. Se reduzir falsos acionamentos apenas tornando quase tudo NEUTRAL, isso será uma troca de cobertura por rejeição, não uma solução. Se aumentar acertos junto com falsas ativações, repetirá o compromisso das rodadas anteriores.

Limitações:
- O ensaio é uma simulação automatizada com pesos iniciais, não usa pesos consolidados do Android nem reproduz a dinâmica corporal real.
- A baseline é estimada em uma janela curta de um segundo; o teste não demonstra que a taxa basal permaneça estacionária por minutos ou durante mudanças de contexto.
- As condições intactas/ablacionadas usam redes novas por seed/condição, mas cada rede mede sua própria baseline antes do estímulo; não são comparações de trajetórias corporais pareadas.
- A Beacon usa bearing cardinal e corrente sensorial fixa de 32 nA. Não testa gradiente espacial, geometria de contato, pulso fásico, valência negativa, aprendizagem ou preferência.
- O decoder de referência e o readout normalizado recebem a mesma contagem observada por bin; a normalização não altera a rede.
- Nenhum parâmetro de produção, peso neural, topologia, excitabilidade ou comportamento do Runtime é alterado.

**Comando de execução local:**

```bash
./gradlew :core:neural:test --tests dev.snnsphere.neural.Sphere500MotorDecoderAdaptiveBaselineExperimentTest
```

Os relatórios ficam em `core/neural/build/reports/experiments/`. Como `build/` é ignorado pelo Git, após a execução os dois CSVs deverão ser adicionados explicitamente com `git add -f` e preservados no repositório.

**Decisão provisória:** a rodada 7 encerra a trilha de auditoria, não autoriza por si só qualquer mudança de produção. Depois da análise, consolidaremos as evidências e os critérios de aceitação. Se a normalização não resolver o compromisso entre cobertura e rejeição, a recomendação será investigar representação/propagação da saída motora ou um mecanismo de decisão distinto, em vez de continuar ajustando limiares ou aumentar atividade global sem evidência.


### 17.5 Resultados da execução local — 2026-12-02

**Execução local confirmada pelo mantenedor:** `Sphere500MotorDecoderAdaptiveBaselineExperimentTest` concluiu com `BUILD SUCCESSFUL`. Os relatórios foram preservados e enviados ao repositório no commit `14db392`.

Relatórios versionados:
- `core/neural/build/reports/experiments/sphere500-motor-decoder-adaptive-baseline-raw.csv`
- `core/neural/build/reports/experiments/sphere500-motor-decoder-adaptive-baseline-summary.csv`

A coleta contém 2.160 observações de avaliação (8 seeds × 9 condições × 10 bins × 3 readouts) e 243 linhas de resumo, além do cabeçalho. A baseline foi estimada em 720 bins pré-estímulo (8 × 9 × 10). As oito seeds (98501–98508) não foram usadas nas rodadas 5–6.

#### 17.5.1 Comparação agregada

Média macro das quatro direções intactas; cada direção contribui igualmente:

| Readout | RIGHT | LEFT | UP | DOWN | Acerto macro | Ação incorreta macro | NEUTRAL macro |
|---|---:|---:|---:|---:|---:|---:|---:|
| Referência sem normalização | 30,00% | 61,25% | 72,50% | 46,25% | 52,50% | 3,75% | 43,75% |
| Baseline normalizada, margem 2 Hz | 26,25% | 56,25% | 53,75% | 37,50% | 43,44% | 0,00% | 56,56% |
| Baseline normalizada, margem 4 Hz | 17,50% | 50,00% | 48,75% | 25,00% | 35,31% | 0,00% | 64,69% |

Falsas ativações agregadas nas condições negativas:

| Readout | Controle | RIGHT ablated | LEFT ablated | UP ablated | DOWN ablated |
|---|---:|---:|---:|---:|---:|
| Referência sem normalização | 12,50% | 28,75% | 23,75% | 20,00% | 21,25% |
| Baseline normalizada, margem 2 Hz | 0,00% | 0,00% | 0,00% | 0,00% | 1,25% |
| Baseline normalizada, margem 4 Hz | 0,00% | 0,00% | 0,00% | 0,00% | 0,00% |

#### 17.5.2 Interpretação principal

A normalização adaptativa **melhorou fortemente a rejeição de atividade sem suporte direcional** nas novas seeds. A configuração de margem 2 Hz reduziu as falsas ativações de 12,5% no controle e 20–28,75% nas ablações para 0–1,25%, sem produzir ações incorretas nas quatro condições intactas.

Esse ganho teve custo de cobertura: o acerto macro caiu de 52,50% para 43,44%, e a fração NEUTRAL subiu de 43,75% para 56,56%. A configuração de margem 4 Hz foi ainda mais conservadora: zerou as falsas ativações observadas, mas reduziu o acerto macro para 35,31%, com 64,69% de neutralidade.

A comparação entre a referência e a alternativa moderada mostra que o resultado não é simplesmente “o decoder normalizado acerta mais”. Ele acerta menos janelas, mas quase nunca emite uma ação nas condições negativas. Isso é uma melhoria de seletividade/rejeição, não uma solução completa para o readout motor.

A configuração moderada manteve alguma resposta correta em 7/8 seeds, mas apenas uma seed apresentou pelo menos uma resposta correta nas quatro direções intactas. Uma seed não respondeu corretamente em nenhuma direção. A configuração conservadora também teve alguma resposta em 7/8 seeds, mas nenhuma seed respondeu nas quatro direções. Persistem assimetria direcional e heterogeneidade entre redes.

#### 17.5.3 O que a baseline revelou — e o que não revelou

As taxas basais medidas não eram idênticas entre populações ou redes. Considerando os 72 pares seed/condição, as médias por população ficaram aproximadamente entre 1,43 e 1,54 Hz, com valores observados entre 1,00 e 2,79 Hz. Isso confirma que existe variação basal mensurável que a referência bruta não desconta.

A subtração por população ajudou a rejeitar respostas espúrias nas condições negativas, mas não recuperou a cobertura direcional perdida. A evidência motora evocada continua variável entre direções e seeds. A UP foi a direção mais bem reconhecida pela referência bruta (72,50%), enquanto RIGHT foi a mais fraca (30,00%); a normalização moderada não eliminou esse desequilíbrio.

Os resultados da rodada 6 oferecem um contexto útil: a melhor configuração selecionada naquela grade, com falsa ativação máxima de até 5%, teve 44,69% de acerto macro. A alternativa moderada da rodada 7 apresentou 43,44% de acerto e falsa ativação máxima de 1,25% em seeds novas. Como os ensaios usam redes/seeds diferentes e protocolos de leitura diferentes (replay de séries anteriores versus baseline pré-estímulo na própria rede), essa proximidade é descritiva; não deve ser interpretada como comparação pareada ou prova estatística de superioridade.

#### 17.5.4 Decisão após a rodada 7

1. Não promover automaticamente a normalização moderada ou conservadora para o Runtime. A primeira é uma referência experimental promissora de rejeição; a segunda é excessivamente neutra para servir como readout motor geral.
2. Preservar a normalização por baseline como mecanismo útil de rejeição a ser considerado em uma etapa de projeto, mas não como solução suficiente para seleção de ação.
3. Não reduzir limiares para recuperar cobertura sem uma regra independente de rejeição: as rodadas 5–6 demonstraram o custo em falsas ações.
4. Não aumentar excitabilidade ou atividade global para compensar a cobertura insuficiente. Os dados não sustentam essa intervenção.
5. Encerrar a auditoria 7/7 com a conclusão de que a subtração basal melhora a seletividade, mas não resolve a heterogeneidade direcional nem a baixa cobertura.
6. Na consolidação, priorizar investigação de representação e propagação associativa→motora, além de um mecanismo de decisão que separe confiança/abstenção da magnitude do comando. Qualquer mecanismo futuro deverá manter a rejeição negativa demonstrada aqui e recuperar cobertura nas quatro direções, com validação em seeds independentes.

**Limitações:** oito seeds continuam sendo amostra exploratória. Os bins são temporalmente correlacionados e não constituem réplicas independentes. A baseline de um segundo pode não representar a atividade basal durante minutos ou após mudanças de contexto. As condições não medem movimento corporal, aprendizagem, valência negativa, gradiente espacial ou preferência. A evidência não valida ainda a ação do SNN no Runtime Android.

**Conclusão da trilha de auditoria:** as sete auditorias adicionais estão concluídas. Há evidência de que o sinal sensorial alcança populações associativas e motoras, de que projeções direcionais específicas são necessárias para parte da resposta evocada e de que uma normalização basal reduz falsas ativações. Ainda não há evidência suficiente de um readout que combine cobertura motora robusta, seletividade nas quatro direções, consistência entre seeds e controle corporal sustentado. Também não foi demonstrado aprendizado espacial autônomo por recompensa no SNN Runtime. A próxima etapa deve consolidar os critérios e escolher uma intervenção mínima orientada por essas lacunas, não presumir que a arquitetura atual precise apenas de ajustes de limiar.


## 18. Consolidação das evidências e hipótese de implementação — 2026-12-02

**Estado:** síntese concluída; a proposta abaixo é uma recomendação técnica, não uma autorização para alterar produção. Nenhuma alteração de Runtime, topologia, pesos, excitabilidade ou parâmetros do decoder foi feita nesta consolidação.

### 18.1 O que as evidências sustentam

A evidência disponível se organiza em quatro camadas distintas. Elas não devem ser tratadas como se provassem a mesma coisa.

**A. Competência locomotora basal**

- O benchmark motor externo mostrou que um controlador pré-configurado consegue manter movimento e explorar o habitat em múltiplas seeds.
- O ExploratoryMotorController integrado fornece deriva direcional correlacionada e evita bordas sem destino, recompensa ou memória.
- A composição Runtime atual mistura 65% de comando neural e 35% de exploração. Portanto, a locomoção observada não prova que a SNN, isoladamente, sustenta o movimento.
- A experiência manual de aproximadamente vinte minutos mostrou movimento prolongado e padrões espaciais persistentes, mas não teve telemetria sincronizada, condições controladas ou ablação do comando exploratório. É observação qualitativa, útil para formular hipóteses, não evidência causal.

**Conclusão:** existe um caminho prático para preservar movimento enquanto investigamos aprendizagem. A contribuição funcional da SNN para a trajetória corporal ainda precisa ser isolada e quantificada.

**B. Percepção e propagação neural**

- A auditoria de atividade mostrou que o fundo espontâneo nominal de 2 Hz já recruta centenas de neurônios por janela. A contagem de neurônios únicos fica próxima de um teto e não é um bom alvo isolado de otimização.
- A estimulação por Beacon aumenta fortemente a atividade sensorial e associativa, mas a elevação na saída motora é bem menor.
- Respostas agregadas a estímulos positivos e negativos são semelhantes nas condições testadas. Isso não demonstra codificação neural eficaz de valência.
- A retirada do estímulo retorna a atividade próxima do baseline; não foi observada memória persistente nesse ensaio.
- A ablação seletiva da projeção associativa→motora correspondente elimina a resposta motora evocada nas condições em que ela aparece. Isso demonstra necessidade causal dessa projeção para a resposta testada, não suficiência para movimento ou aprendizagem.
- A resposta intacta é assimétrica entre direções e varia entre seeds.

**Conclusão:** existe propagação sensorial→associativa→motora e uma relação causal entre projeções direcionais específicas e parte da resposta motora. O gargalo não parece ser simplesmente falta de atividade neural global. A transmissão até a decisão motora permanece fraca, assimétrica e variável.

**C. Decodificação e seleção de ação**

- A calibração das rodadas 4–6 mostrou que tornar o decoder mais permissivo aumenta a cobertura aparente, mas também provoca ações em controle silencioso e em condições com a projeção relevante ablacionada.
- Configurações conservadoras rejeitam melhor essas condições negativas, mas deixam a maioria das janelas sem ação.
- A rodada 7 demonstrou que subtrair a baseline por população melhora fortemente a rejeição: o candidato moderado reduziu falsas ativações agregadas para 0–1,25% nas condições negativas, sem ações incorretas nas condições intactas. O acerto macro caiu para 43,44%, contra 52,50% da referência, e a neutralidade subiu para 56,56%.
- O candidato conservador zerou as falsas ativações observadas, mas caiu para 35,31% de acerto macro e 64,69% de neutralidade.
- A consistência entre seeds e a cobertura de todas as direções continuam insuficientes. A baseline de um segundo também não prova estacionariedade por minutos.
- O Critic atual recebe features relativas e recompensa, mas não possui uma representação explícita persistente de localização absoluta/contexto espacial. Seu valor não participa diretamente da seleção do CompetitiveMotorDecoder.

**Conclusão:** não há base para promover um conjunto fixo de limiares ao Runtime. O problema é de qualidade e disponibilidade de evidência para a decisão, não apenas de escolher um limiar melhor. Além disso, mesmo um Critic que aprendesse valor não produziria preferência comportamental enquanto seu estado não tivesse um caminho causal até a escolha motora.

**D. Memória e preferência espacial**

- Os benchmarks externos demonstraram que uma memória espacial baseada em recompensa pode adquirir, reverter e preservar preferências, mas usaram um controlador externo que recebia diretamente a região de maior valor. Isso é referência de comportamento, não prova de aprendizagem pela SNN.
- O Runtime atual registra eventos reais de interação com posição, instante, identidade e valência, mas ainda não transforma esse histórico em memória espacial usada na ação.
- O Actor-Critic previamente testado não adquiriu comportamento de aproximação útil. Não devemos simplesmente repetir a mesma arquitetura ou supor que mais atividade resolverá o resultado negativo.
- As observações manuais sugeriram aproximação e permanência perto de uma antiga Beacon positiva, inclusive após sua retirada ou alteração de polaridade. Também houve demora ou ausência de afastamento visível de uma Beacon negativa. Como não houve confirmação de entrada na zona de interação pelo centro corporal, nem telemetria de ações/contatos e ablação da exploração, essas observações não permitem concluir aquisição, reversão ou aversão aprendida.

**Conclusão:** ainda não existe demonstração de preferência espacial autônoma aprendida pela SNN no Runtime. A lacuna mais importante é a ausência de uma cadeia completa e mensurável: experiência real → memória contextual → influência na escolha → ação corporal → nova experiência.

### 18.2 Hipótese central

**Hipótese de trabalho:** o principal bloqueio atual não é recrutamento neural insuficiente nem ausência de movimento basal. É a falta de uma representação espacial persistente de valor ligada causalmente à seleção de ações, combinada com um readout neural direcional cuja relação sinal/fundo ainda é inconsistente entre canais e seeds.

Em outras palavras, o sistema já consegue mover-se e responder a estímulos, mas ainda não demonstrou como transformar consequências vividas em uma tendência espacial que persista sem o estímulo e altere escolhas futuras.

A hipótese gera quatro previsões testáveis:

1. Se a Sphere receber experiências positivas/negativas reais em contextos distintos, um estado contextual separado deverá mudar gradualmente, mantendo histórias positivas e negativas e influência progressiva da recência.
2. Com todas as Beacons removidas, esse estado deverá enviesar escolhas de deslocamento, sem gerar um destino rígido nem interromper a exploração.
3. Ao ablar somente a influência desse estado na decisão, a preferência deverá diminuir ou desaparecer, enquanto a locomoção basal permanece.
4. Novas contingências deverão alterar gradualmente a tendência anterior; persistência após restauração do serviço/processo será validada separadamente em H2, sem replay das experiências.

**Alternativa que precisa permanecer aberta:** se a memória mudar mas não houver efeito comportamental, a falha estará na ponte memória→ação; se a ação mudar sem memória contextual consistente, poderá haver efeito residual do decoder, do corpo ou do controlador exploratório. Os instrumentos devem distinguir esses casos.

### 18.3 Arquitetura de implementação recomendada

Recomenda-se uma arquitetura híbrida em etapas, com fronteiras explícitas e ablações possíveis. A memória contextual proposta inicialmente será um mecanismo funcional de referência para fechar e testar o laço causal; ela não deverá ser apresentada como prova de que a plasticidade sináptica da SNN aprendeu a preferência. A integração neural poderá evoluir depois, quando a representação e o readout demonstrarem capacidade suficiente.

**Camada 1 — interação ambiental verificável**

Implementar primeiro a semântica física das Beacons:
- influência sensorial espacial com gradiente contínuo, aumentando à medida que a Sphere se aproxima;
- zona de contato calculada pela geometria do corpo, e não apenas pela distância do centro, com evento inequívoco registrado;
- Beacon positiva consumida/removida após contato válido;
- Beacon negativa permanece ativa após contato, aplica pulso negativo fásico forte e breve, e pode ser movida ou desativada pelo usuário;
- pulso de contato com magnitude comparável entre valências opostas, duração limitada e deduplicação por evento, sem saturar continuamente elegibilidade/plasticidade;
- telemetria de entrada/saída da zona, distância mínima, posição, instante, valência, intensidade e identificador.

Não converter a simples presença ou visibilidade de uma Beacon em experiência. O evento de aprendizagem deve corresponder ao contato/resultado ambiental efetivamente vivido.

**Camada 2 — memória contextual espacial explícita**

Criar um componente de domínio independente do decoder, por exemplo SpatialExperienceMemory, com contrato testável:
- registrar cada evento com posição, instante monotônico de simulação, valência, magnitude, Beacon e sequência;
- preservar trilhas positivas e negativas separadas por contexto, em vez de reduzir tudo imediatamente a um único saldo global;
- usar uma representação espacial contínua ou suavemente interpolada, sem quadrantes fixos. Uma primeira candidata simples é uma coleção limitada de traços/eventos espaciais com influência local decrescente com a distância; a recência altera progressivamente a influência, sem apagar o histórico;
- expor consultas separadas para histórico acumulado e tendência atual, para não confundir memória armazenada com influência decisória;
- não atualizar memória por mera exposição, permanência contínua no raio ou repetição artificial do mesmo contato;
- tornar a política temporal, a escala espacial e os limites de memória configuráveis e observáveis, sem fixar valores definitivos antes dos testes de sensibilidade.

A estrutura exata de interpolação e recência deve ser isolada atrás de uma interface e validada por testes de aquisição, concorrência de contextos, reversão gradual, ruído, ausência de experiência e repetição de contato. Não usar a memória externa como atalho para declarar que a SNN aprendeu.

**Camada 3 — ponte causal memória→ação, com exploração preservada**

Introduzir uma composição de comando separável, com fontes diagnosticáveis:
- comando neural decodificado;
- comando exploratório basal atual;
- viés espacial derivado do gradiente local da tendência aprendida.

O viés espacial deve ser limitado, suave e dependente da confiança/quantidade de experiência. Deve orientar a escolha localmente para contextos de maior valor esperado, não fornecer uma coordenada-alvo, não teletransportar a Sphere e não substituir a locomoção. A contribuição deve ser limitada para que a exploração continue capaz de levar a Sphere para fora da região preferida.

A subtração de baseline da rodada 7 deve permanecer como candidato experimental de rejeição, não como parâmetro de produção já aprovado. A ponte deve ter um interruptor de ablação que remova exclusivamente o viés de memória, preservando o decoder neural e o controlador exploratório. Deve ser possível medir separadamente a contribuição dos três comandos e o comando final.

**Distinção científica obrigatória:** a primeira versão desta ponte demonstraria que uma memória contextual de experiências altera causalmente o comportamento do Runtime. Não demonstraria, por si só, aprendizagem espacial codificada nos pesos da SNN. Para reivindicar aprendizagem neural, uma etapa posterior precisará mostrar que a informação de valor é armazenada/atualizada pela rede e que a ablação seletiva dessa representação neural elimina a preferência mantendo as demais capacidades.

### 18.4 Ordem de implementação e experimentos

**Incremento A — contato e consequência ambiental**
1. Corrigir geometria de contato e telemetria.
2. Implementar gradiente sensorial contínuo.
3. Implementar consumo da Beacon positiva e persistência/movimentação/desativação da negativa.
4. Validar eventos únicos, entrada/saída, reentrada, contato pela borda do corpo, pulso fásico e ausência de farm por permanência.
5. Não misturar ainda aquisição de preferência com alterações no decoder.

**Incremento B — memória contextual isolada**
1. Implementar SpatialExperienceMemory no domínio, com testes unitários determinísticos.
2. Executar experimentos automatizados sem Android para aquisição em dois contextos, histórias positivas/negativas concorrentes, influência da recência e reversão.
3. Testar retirada de todas as Beacons: memória não deve desaparecer nem gerar movimento quando o viés decisório estiver desligado.
4. Validar ablação/freeze e serialização em memória de teste, sem afirmar ainda H2 do Runtime.

**Incremento C — influência motora controlada**
1. Integrar o gradiente da memória como viés limitado na composição de comandos.
2. Comparar, com as mesmas seeds e condições: exploração isolada; neural + exploração; neural + exploração + memória; e ablação da memória após aquisição.
3. Medir ocupação, visitas, retornos, transições, distância, velocidade, fração em movimento, distribuição espacial, saturação de borda, repetição de trajetória e escolha direcional.
4. Executar sondas sem Beacons/recompensa e reversão com novas contingências.
5. Somente depois de resultados robustos, decidir se a informação deve ser migrada para uma representação/plasticidade neural e como.

### 18.5 Critérios de aceitação propostos para H1

Os valores numéricos finais devem ser pré-registrados antes da execução, usando a distribuição basal observada para dimensionar janelas e efeitos mínimos. Os critérios funcionais são:

- aquisição gradual replicada em seeds independentes, sem uma única interação dominar a tendência;
- preferência mensurável em sondas sem Beacons/recompensa, por escolhas e transições, não apenas por ocupação;
- história contextual positiva e negativa preservada separadamente e mudança gradual sob contingências novas;
- exploração e locomoção mantidas: a Sphere continua saindo da região preferida, percorre o habitat e não fica imobilizada ou presa às bordas;
- ablação do viés de memória remove a preferência, mas não a competência motora basal; reativação recupera a tendência;
- ausência de preferência espúria no controle sem experiências e ausência de preferência quando a memória está congelada desde o início;
- resultado reproduzido em várias seeds e comparado com controles de mesma duração, mesma posição inicial e mesma contribuição neural/exploratória.

**H1 só será considerada demonstrada quando a influência da memória sobre a ação for causal.** Persistência de dados ou correlação entre posição e valor não é suficiente.

**H2 permanece posterior:** checkpoint, encerramento e recriação real do serviço/processo, restauração sem replay e recuperação da preferência em sonda sem Beacons. A memória só deve ser integrada ao formato persistente consolidado depois de H1.

### 18.6 O que não recomendo fazer agora

- Não aumentar excitabilidade, taxa global de spikes ou recrutamento como objetivo em si.
- Não escolher o decoder de menor falsa ativação se ele neutraliza a maior parte das ações, nem o mais permissivo se ele age sem projeção direcional.
- Não continuar ajustando limiares sobre as mesmas seeds e janelas.
- Não reintroduzir alvos fixos ou recompensas por waypoint para criar aparência de preferência.
- Não adotar quadrantes fixos ou um único saldo global de valência como memória final.
- Não chamar aproximação, órbita ou permanência perto de uma antiga Beacon de aprendizagem sem telemetria, sonda sem Beacon e ablação causal.
- Não afirmar que a SNN aprendeu enquanto a influência decisória vier de uma memória externa explícita.

### 18.7 Decisão recomendada

A recomendação é iniciar pelo **Incremento A — interação ambiental verificável**, seguido de B e C em mudanças pequenas e auditáveis. Isso corrige a ambiguidade mais básica dos dados de experiência (especialmente contato pela borda do corpo) antes de construir memória sobre eventos que talvez não tenham ocorrido. Em paralelo, manter o decoder neural sem alterações de produção e preservar a possibilidade de ablação de cada fonte de comando.

O caminho proposto é deliberadamente híbrido e incremental: primeiro demonstrar que experiência real pode ser convertida em memória contextual e que essa memória altera causalmente escolhas sem destruir exploração; depois investigar como fazer a própria SNN assumir esse armazenamento e essa influência. Isso evita confundir um comportamento útil do Runtime com uma alegação ainda não demonstrada de aprendizagem neural.

**Autorizado pelo mantenedor em 2026-12-02.** A implementação do Incremento A está registrada na seção 19; os Incrementos B e C permanecem fora do escopo desta entrega.


## 19. Implementação do Incremento A — interação ambiental verificável — 2026-12-02

**Estado:** código implementado na branch `feat/neural-plasticity-learning`; validação automatizada local ainda pendente. Os commits foram publicados incrementalmente. Nenhum resultado de teste é declarado como aprovado até que o mantenedor execute a suíte no ambiente Fedora.

### 19.1 Mudanças implementadas

**Modelo de Beacon — `StimulusBeacon.kt`**

- Adicionado `influenceRadius`, com padrão inicial de **0,84** em coordenadas normalizadas do habitat. O valor corresponde ao limite de distância já usado pelo Runtime para normalizar a distância de Beacon no Critic; é um ponto inicial explícito, não um raio calibrado experimentalmente.
- O `interactionRadius` passa a representar a folga entre a superfície aproximada do corpo e o Beacon, e não mais a distância entre os dois centros.
- Os dois parâmetros são validados e continuam preservados em operações de cópia/movimentação/alteração de polaridade.

**Geometria e eventos de contato — `BeaconInteractionTask.kt`**

- A colisão é calculada usando a distância entre o centro da Sphere e o Beacon, subtraindo um raio corporal configurável. O contato começa quando a distância restante até a superfície do corpo é menor ou igual ao `interactionRadius` do Beacon.
- O raio padrão do corpo é **0,17** em coordenadas normalizadas. É uma aproximação circular derivada da dimensão atual do corpo renderizado e do espaço de movimento; não é uma colisão exata com o retângulo arredondado da UI. A calibração visual no dispositivo continua necessária antes de tratar o valor como geometria física definitiva.
- A observação agora distingue entrada e saída, incluindo saída por afastamento e indisponibilidade/desativação/remoção do Beacon.
- Cada entrada gera um único evento. Permanecer em contato não repete recompensa; sair e entrar novamente pode gerar novo evento.
- Durante o contato são acumuladas a menor distância centro–Beacon e a menor distância superfície–Beacon. A saída registra essas mínimas, além da posição e do tempo de simulação.
- O evento de entrada preserva valência, intensidade, recompensa assinada, posição, distância ao centro, distância à superfície e raio corporal.

**Gradiente sensorial — `BeaconSensorEncoder.kt`**

- A direção continua codificada nos quatro canais direcionais de cada Beacon; a valência continua em populações separadas.
- O recrutamento agora é multiplicado pela intensidade e por uma função de proximidade contínua baseada em *smoothstep cúbico*: a influência cresce suavemente conforme a Sphere se aproxima e cai a zero no limite externo.
- A influência é aplicada tanto aos canais direcionais quanto aos canais de contexto de valência.
- O recrutamento fracionário é acumulado entre chamadas, distribuindo neurônios ao longo dos passos sem introduzir amostragem aleatória.
- Os acumuladores são reiniciados quando a identidade ou qualquer propriedade do conjunto ativo muda (incluindo posição, intensidade e valência), evitando transportar resíduos fracionários após consumo, movimentação ou alteração de contingência.

**Consequências de contato — `BeaconExperimentController.kt` e `NeuralSimulationService.kt`**

- O contato positivo consome/remove a Beacon após registrar o evento. A remoção libera a vaga correspondente no limite atual de duas Beacons.
- O contato negativo não remove nem desativa a Beacon. Ela permanece disponível para contatos futuros; a deduplicação impede pulsos repetidos enquanto a Sphere permanece dentro da zona.
- A UI já oferecia mover, ativar/desativar e inverter a polaridade; esses controles foram preservados.
- No contato, o Runtime aplica uma única operação de modulação com o valor assinado da própria Beacon. Assim, positivos e negativos usam magnitudes simétricas para a mesma intensidade, sem deixar a magnitude depender do valor momentâneo do erro TD.
- Fora de um evento de contato, o caminho de modulação por erro TD existente permanece inalterado. O Critic continua recebendo a recompensa do contato e sendo atualizado.
- A chamada de recompensa é uma operação fásica única sobre a elegibilidade acumulada; não injeta corrente sensorial nem avança o relógio da simulação.

### 19.2 Telemetria adicionada

O Runtime registra:

- `SPATIAL_CONTACT_ENTRY`: sessão, sequência, tick, tempo de simulação, Beacon, valência, distância centro–Beacon, distância superfície–Beacon, raio corporal, intensidade e raio de interação;
- `SPATIAL_CONTACT_EXIT`: tick, tempo, Beacon, motivo da saída, distância no instante da saída e distâncias mínimas observadas durante o contato;
- `SPATIAL_EXPERIENCE`: recompensa assinada, posição e distâncias no início da experiência;
- `BEACON_CONSUMED`: identificação da Beacon positiva removida;
- `BEACON_RETAINED`: identificação da Beacon negativa preservada após contato;
- `BEACON_REWARD_PULSE`: registro não amostrado de cada aplicação fásica de recompensa por contato, incluindo valor assinado e sinapses modificadas;
- `LEARNING`: diagnóstico periódico do valor aplicado e origem (`CONTACT` ou `TD`), além das métricas já existentes.

A telemetria permite distinguir uma aproximação visual de um contato físico reconhecido pelo modelo de domínio. O raio corporal continua sendo uma aproximação e deverá ser confrontado com o corpo renderizado na validação Android posterior.

### 19.3 Testes adicionados ou atualizados

- Contato pela borda do corpo sem sobreposição dos centros.
- Limite exato entre contato e não contato considerando raio corporal mais folga do Beacon.
- Deduplicação durante ocupação contínua e novo evento após saída/reentrada.
- Saída por desativação e reativação.
- Menor distância centro–Beacon e superfície–Beacon durante o intervalo de contato.
- Consumo de Beacon positiva e persistência de Beacon negativa.
- Separação entre canais direcionais e de valência.
- Aumento de recrutamento conforme a distância diminui.
- Ausência de recrutamento fora do raio de influência.
- Preservação da codificação direcional e do uso simultâneo de duas Beacons.

### 19.4 Limites desta entrega

- O raio corporal de 0,17 e o raio de influência de 0,84 são parâmetros iniciais explícitos. Os testes automatizados validam a semântica matemática, não a correspondência perfeita com pixels do Moto G06.
- A função de gradiente altera o conjunto de neurônios-alvo recrutados ao longo dos passos; ela não demonstra, por si só, que o decoder transforma esse sinal em aproximação ou afastamento corporal.
- O pulso negativo agora é inequívoco no evento de contato e permanece fásico; ainda não foi demonstrado que a Sphere aprenda aversão espacial a partir dele.
- A remoção da Beacon positiva e a persistência da negativa são regras ambientais do Runtime, não aprendizagem.
- Não houve alteração no `CompetitiveMotorDecoder`, na topologia, na excitabilidade, na mistura 65% neural / 35% exploração, no controlador exploratório, na memória espacial ou no formato de persistência.
- Esta entrega não demonstra aquisição de preferência, reversão, H1, H2 ou aprendizagem espacial autônoma pela SNN.

### 19.5 Validação pendente pelo mantenedor

Executar na cópia local, após sincronizar a branch:

```bash
git pull --ff-only origin feat/neural-plasticity-learning

./gradlew :core:domain:test

./gradlew :app:compileDebugKotlin
```

Se a suíte de domínio e a compilação Android forem aprovadas, registrar os resultados antes de avançar. A validação visual no Moto G06 permanece adiada para a etapa de validação integrada, conforme a ordem experimental; não é necessária para concluir esta primeira rodada automatizada.


### 19.6 Primeira validação e correção do aviso — 2026-12-02

O mantenedor sincronizou a branch até `36d9253` e executou:

- `./gradlew :core:domain:test` — **BUILD SUCCESSFUL** (30 s; 4 tarefas executadas).
- `./gradlew :app:compileDebugKotlin` — **BUILD SUCCESSFUL** (12 s; 47 tarefas, 3 executadas e 44 atualizadas).

A compilação de domínio emitiu dois avisos equivalentes na linha 97 de `BeaconInteractionTask.kt`: a condição `centerDistance != null` era redundante dentro do ramo em que `stillInside` já a implica. A condição redundante foi removida no commit `e7ed0992d51751dc9ebf452be4bd3b3d70c00205`; a documentação dessa correção foi registrada em `3f5ad85f5379eacd546563f439674161ef0712ec`.

### 19.7 Revalidação e encerramento do Incremento A — 2026-12-02

O mantenedor sincronizou a branch até `3f5ad85` e repetiu os dois comandos:

- `./gradlew :core:domain:test` — **BUILD SUCCESSFUL** (4 s; 4 tarefas acionáveis, 3 executadas e 1 atualizada).
- `./gradlew :app:compileDebugKotlin` — **BUILD SUCCESSFUL** (2 s; 47 tarefas acionáveis, todas atualizadas).

Nenhum aviso ou erro foi apresentado. Assim, a limpeza foi revalidada e o Incremento A está **encerrado e validado** no ambiente local do mantenedor. A validação visual no Moto G06 continua deliberadamente adiada para a etapa integrada; os testes não demonstram preferência ou aprendizagem.


## 20. Implementação do Incremento B — memória espacial contextual — 2026-12-02

**Estado:** primeira fatia de domínio e ingestão no Runtime validada localmente; telemetria viva de memória adicionada e aguardando validação local. Não há influência da memória sobre o movimento.

### 20.1 Decisões técnicas desta primeira fatia

A decisão conceitual aprovada (histórias contextuais separadas, influência progressiva da recência e gradação espacial contínua) foi convertida em uma representação explícita e auditável:

- Cada experiência é um evento imutável com `sessionId`, sequência monotônica, `beaconId`, valência, recompensa assinada, posição real de contato e tempo de simulação.
- A unidade de registro continua sendo o evento de entrada em contato já deduplicado pelo `BeaconInteractionTask`. A memória não observa mera presença, visibilidade, colocação ou proximidade de Beacon.
- Eventos positivos e negativos são mantidos separadamente; não são colapsados em um único contador ou saldo global.
- A associação espacial usa um kernel Gaussiano contínuo sobre coordenadas normalizadas do habitat. Não há quadrantes nem fronteiras rígidas.
- A influência temporal usa meia-vida exponencial: eventos recentes pesam mais, mas eventos antigos permanecem no histórico bruto e podem continuar contribuindo.
- A estimativa consultável expõe evidência positiva, evidência negativa, tendência normalizada em [-1, 1] e contagens históricas por valência. O histórico bruto e a estimativa atual são interfaces distintas.

Parâmetros iniciais explícitos, ainda **provisórios e não calibrados**:
- `spatialSigma = 0.18` unidade normalizada do habitat;
- `temporalHalfLifeMs = 300000` ms de tempo de simulação.

A influência de cada evento é o produto de três fatores transparentes: magnitude absoluta da recompensa, proximidade Gaussiana e recência exponencial. A tendência é a diferença entre evidência positiva e negativa dividida por `1 + evidência positiva + evidência negativa`. O termo constante preserva a magnitude da evidência: uma região com suporte espacial quase nulo não recebe preferência saturada. Sem evidência, a tendência é zero. Recompensa zero é registrada como contato vivido, mas não cria evidência de preferência.

### 20.2 Código e integração

Novo arquivo `core/domain/.../SpatialExperienceMemory.kt`:

- `SpatialExperience` valida identidade, sequência, valência, recompensa, posição e tempo.
- `SpatialExperienceMemory.record` rejeita duplicata da chave sessão/sequência e exige sequência e relógio monotônicos dentro de cada sessão.
- `history(sessionId)` retorna uma cópia imutável da história da sessão.
- `evaluate(sessionId, position, simulationTimeMs)` calcula evidência positiva/negativa e tendência contextual em qualquer ponto do habitat.
- `clear()` limpa eventos e bookkeeping para permitir uma nova sessão/teste.
- A memória é sincronizada para acesso consistente entre ingestão e futuras consultas.

Em `NeuralSimulationService.kt`, cada `BeaconInteraction` real é convertido em `SpatialExperience` usando a mesma sessão, sequência, posição e tempo registrados na telemetria. O Runtime emite `SPATIAL_MEMORY_RECORDED` para confirmar a ingestão. Nenhuma memória é criada para Beacons apenas visíveis ou ativos sem contato.

### 20.3 Testes e probes automatizados

Adicionados:

- `SpatialExperienceMemoryTest`: memória vazia; histórias positivas/negativas separadas; influência espacial contínua; recência sem apagar histórico; deduplicação; sequência/tempo monotônicos; isolamento de sessões; limpeza; contato de intensidade zero.
- `SpatialExperienceMemoryExperimentTest`: aquisição local após experiências positivas repetidas; coexistência de contextos positivos e negativos; reversão gradual da tendência no mesmo contexto após contingência negativa recente.

Esses testes são determinísticos e executados no módulo de domínio. Eles verificam o comportamento matemático da memória externa explícita; **não** demonstram aprendizagem sináptica pela SNN, influência motora, aquisição autônoma no Android ou H1.

### 20.4 Limites deliberados desta etapa

- A memória é volátil e limitada à sessão atual. Não foi conectada ao armazenamento persistente; H2 permanece posterior.
- A memória recebe experiências reais do Runtime, mas ainda não é consultada para selecionar ações nem modifica `CompetitiveMotorDecoder`, mistura neural/exploratória, excitabilidade ou topologia.
- Não há ainda ablação comportamental da influência da memória porque essa influência motora será implementada e testada na etapa seguinte do plano.
- O histórico cresce com o número de contatos durante a sessão. Política de compactação/limite só deve ser introduzida após medir volume e custo, sem descartar evidência silenciosamente.
- `spatialSigma` e meia-vida são parâmetros de engenharia para a primeira prova determinística, não valores biológicos nem parâmetros aprovados para produção.

### 20.5 Registro de commits desta fatia

- `c511692` — modelo de domínio da memória espacial contextual.
- `7fcba88` — testes unitários da memória.
- `1389e0c` — primeiro probe determinístico de aquisição, contextos concorrentes e reversão.
- `df3b537` e `c5785c0` — refinamento do probe de reversão no mesmo contexto.
- `61ac57e` — ingestão das experiências de contato no `NeuralSimulationService`.
- `444bb1c` e `d3dae17` — compatibilidade com Beacon de intensidade zero e teste correspondente.
- `c0ebedb` — probe final confirma que uma experiência negativa isolada não inverte a tendência acumulada, enquanto experiências negativas consistentes revertem a tendência.
- `4a82a0c` — remove atribuição de sequência sem uso no probe de contextos concorrentes.
- `d9fafa5` e `380c5e1` — consolidação e atualização do registro documental.

### 20.6 Validação local inicial — falhas identificadas

Após sincronizar a branch, executar:

```bash
git pull --ff-only origin feat/neural-plasticity-learning

./gradlew :core:domain:test

./gradlew :app:compileDebugKotlin
```

A primeira execução revelou duas falhas, analisadas e corrigidas na seção 20.7. A compilação Android passou na primeira tentativa. A validação definitiva está registrada na seção 20.8.


### 20.7 Diagnóstico e correções da primeira validação — 2026-12-02

O mantenedor sincronizou a branch até `14d1ae9` e executou os testes de domínio e a compilação Android:

- ` :core:domain:test ` — **falhou**, com 2 testes falhos em 90.
- ` :app:compileDebugKotlin ` — **BUILD SUCCESSFUL**.

Investigação das falhas:

1. `recent experience gains influence without deleting older history`: o próprio teste fornecia recompensa `+1.0` para uma experiência de valência negativa. O contrato de `SpatialExperience` corretamente exige sinal compatível com a valência. O dado do teste foi corrigido para `-1.0`; não houve relaxamento da validação de domínio.
2. `repeated positive experience creates no Beacon probe preference`: a fórmula inicial `(positive - negative) / (positive + negative)` saturava em `+1` em qualquer posição com apenas evidência positiva, mesmo quando o peso espacial Gaussiano era praticamente zero. Isso apagava a intensidade absoluta da evidência na estimativa de preferência e não representava uma tendência espacial útil.

Correção matemática:

```
preference = (positiveEvidence - negativeEvidence) /
             (1 + positiveEvidence + negativeEvidence)
```

A fórmula mantém o sinal, é limitada a [-1, 1], retorna zero sem evidência e preserva a magnitude: evidência espacial fraca produz tendência fraca; evidência acumulada forte produz tendência maior. O histórico bruto e as evidências positiva/negativa continuam separados.

Commits corretivos:
- `8415d4f` — preserva a magnitude da evidência espacial na tendência.
- `649d1f6` — corrige o sinal da recompensa no teste de recência.

**Estado naquela execução:** correções publicadas; reexecução pendente. O resultado final está registrado abaixo.


### 20.8 Revalidação local e fechamento da primeira fatia de B — 2026-12-02

Após os commits corretivos, o mantenedor sincronizou a branch de `14d1ae9` até `9e7897f` e repetiu:

- `./gradlew :core:domain:test` — **BUILD SUCCESSFUL** (4 s; 4 tarefas acionáveis, todas executadas).
- `./gradlew :app:compileDebugKotlin` — **BUILD SUCCESSFUL** (1 s; 47 tarefas acionáveis, 2 executadas e 45 atualizadas).

As duas falhas foram eliminadas. A fórmula corrigida e o teste de sinal negativo foram compilados e exercitados pelo conjunto completo de 90 testes de domínio. A compilação Kotlin Android também passou.

**Conclusão:** a primeira fatia do Incremento B — modelo de memória contextual, ingestão de contatos reais e probes determinísticos — está **validada localmente** no commit `9e7897f`. Isso confirma o contrato matemático e a integração de compilação, mas ainda não confirma aquisição durante uma sessão real do Runtime, influência sobre escolhas motoras, ablação comportamental ou persistência. O Incremento B permanece em andamento; o Incremento C (viés motor) não deve começar antes de uma auditoria explícita da memória viva e de sua telemetria.


## 21. Incremento B — telemetria viva da memória contextual — 2026-12-02

**Estado:** implementação publicada no commit `c57a469`; validação local pendente.

Após validar o modelo e a ingestão de eventos, a próxima necessidade é observar se a memória está sendo consultada coerentemente durante a sessão real, antes de qualquer ligação com o controlador motor.

### 21.1 Instrumentação

No ciclo de diagnóstico espacial (janela de 10 segundos), o `NeuralSimulationService` consulta `SpatialExperienceMemory.evaluate` na posição atual da Sphere e no tempo atual da simulação. A linha `SPATIAL_DIAG` agora inclui:

- `memoryPreference`: tendência contextual local, limitada a [-1, 1];
- `memoryPositiveEvidence` e `memoryNegativeEvidence`: evidências separadas;
- `memoryExperienceCounts`: contagens de experiências positivas e negativas da sessão.

A contagem é histórica por sessão, enquanto as evidências e a tendência são ponderadas pela posição e pelo tempo da consulta. Portanto, uma contagem positiva não implica preferência positiva na posição atual.

### 21.2 Isolamento causal

Esta consulta é exclusivamente observacional. O resultado **não** alimenta `CompetitiveMotorDecoder`, `motorCommand`, exploração, Critic ou pesos sinápticos. Não altera movimento nem aprendizado. A finalidade é verificar, com o APK, se:

1. sem contatos registrados, as evidências e a tendência permanecem zero;
2. contatos positivos elevam a evidência positiva em regiões próximas;
3. contatos negativos elevam separadamente a evidência negativa;
4. ao deslocar a Sphere para longe de uma região vivida, a influência local diminui continuamente;
5. a passagem do tempo reduz a influência de eventos antigos sem apagar as contagens/histórico.

A observação móvel real é necessária porque os testes de domínio não substituem a confirmação do caminho de ingestão e consulta no Runtime Android.

### 21.3 Validação pendente

Executar:

```bash
git pull --ff-only origin feat/neural-plasticity-learning

./gradlew :core:domain:test

./gradlew :app:compileDebugKotlin
```

Se os comandos passarem, a próxima verificação integrada poderá ser feita no momento de validação Android já planejado. Não ativar viés motor antes de revisar a telemetria e confirmar que a estimativa é coerente com contatos e deslocamentos reais.


### 21.4 Validação local da telemetria — 2026-12-02

O mantenedor sincronizou a branch até `4f86949` e executou:

- `./gradlew :core:domain:test` — primeira invocação exibiu `BUILD SUCCESSFUL`, seguida de estado `WAITING/IDLE`; para eliminar qualquer dúvida sobre a conclusão, o comando foi executado novamente.
- Segunda execução de `./gradlew :core:domain:test` — **BUILD SUCCESSFUL** (1 s; 4 tarefas acionáveis, todas atualizadas).
- `./gradlew :app:compileDebugKotlin` — **BUILD SUCCESSFUL** (4 s; 47 tarefas acionáveis, 1 executada e 46 atualizadas).

A repetição confirmou que a suíte de domínio termina com sucesso; a compilação Android também passou. Não há falha de teste reportada nesta validação.

**Conclusão:** a telemetria observacional da memória espacial está **validada em compilação e testes automatizados locais**. Ainda não foi verificada visualmente/em execução no Moto G06; essa validação integrada permanece adiada conforme o plano. A memória continua sem influência motora, e nenhuma conclusão sobre preferência aprendida no Runtime real deve ser extraída apenas desses resultados.

### 21.5 Instrumentos visuais da memória espacial — 2026-12-02

A telemetria da memória foi exposta no modelo de diagnóstico e nas duas apresentações da entidade (ImmersiveEntityScreen e EntityScreen). O painel **MEMÓRIA ESPACIAL • OBSERVAÇÃO** agora apresenta:

- contagens históricas da sessão para experiências positivas e negativas;
- evidência positiva e negativa ponderadas na posição atual;
- tendência contextual assinada, no intervalo [-1, 1];
- tempo de simulação e posição atual, para contextualizar a consulta.

Os campos são publicados pelo NeuralSimulationService a partir do mesmo SpatialMemoryEstimate usado na linha SPATIAL_DIAG. Não há uma segunda implementação de cálculo na interface. As contagens são totais da sessão; evidências e tendência são locais e dependem da posição e do tempo da consulta.

O painel inclui uma advertência explícita de que a memória é observacional e não controla o movimento. Nenhum parâmetro de memória, decoder, mistura motora ou peso neural foi alterado.

**Validação pendente:** sincronizar a branch, executar :core:domain:test e :app:compileDebugKotlin, gerar o APK de depuração e conferir no Moto G06 se os valores aparecem e se atualizam. A sessão móvel deverá verificar primeiro valores zero sem contatos, depois a atualização das contagens e das evidências após contatos positivos e negativos, e por fim a diferença entre histórico de sessão e evidência local ao deslocar a Sphere. Ainda não declarar o Incremento B encerrado.


## 21.6 Validação observacional no Moto G06 — encerrada em 2026-12-02

O mantenedor executou uma sessão contínua no APK Debug atualizado. A rodada foi encerrada sem alterar o Runtime para controlar artificialmente a posição da Sphere. Os valores abaixo foram transcritos dos indicadores visuais durante a sessão.

### Sequência observada

| Momento | Contagens (+/-) | Evidência positiva | Evidência negativa | Tendência |
|---|---:|---:|---:|---:|
| Sessão nova, sem contatos | 0/0 | 0.0000 | 0.0000 | +0.0000 |
| Após consumir Beacon positiva (intensidade 1.0) | 1/0 | 0.9904 | 0.0000 | +0.4976 |
| Cerca de 45 s depois, com deslocamento e retornos à região positiva | 1/0 | 0.9253 | 0.0000 | +0.4806 |
| Região superior esquerda, distante do contato positivo | 1/0 | aproximadamente 0.5–0.6 | 0.0000 | positiva e reduzida |
| Canto inferior esquerdo, distante da experiência positiva | 1/0 | 0.0065 | 0.0000 | +0.0065 |
| Após primeiro contato negativo (intensidade 0.5) | 1/1 | 0.0081 | 0.4894 | -0.3214 |
| Após três contatos negativos no total, antes de atravessar a antiga região positiva | 1/3 | 0.0695 | 0.1835 | -0.0909 |
| Durante passagem pela região da antiga experiência positiva | 1/3 | 0.4671 | 0.0856 | +0.2457 |
| Posição final entre as regiões, pendendo para a negativa | 1/3 | 0.0681 | 0.1641 | -0.0779 |
| Após aproximadamente quatro minutos adicionais de movimento | 1/3 | 0.0249 | 0.0734 | -0.0442 |

### Observações qualitativas registradas

- A primeira Beacon positiva foi consumida e removida após contato. O primeiro contato demorou; reposicionar a Beacon mais perto da Sphere facilitou a interação. Isso não é evidência de preferência adquirida.
- A Beacon negativa permaneceu ativa após contato, conforme o contrato ambiental.
- A Sphere saiu e reentrou na zona negativa, produzindo três eventos negativos distintos no total. Isso é compatível com a semântica de entrada/saída do contato; não foi observado farm durante permanência contínua.
- A Sphere percorreu repetidamente as regiões das duas experiências. Ao passar pela região positiva, a evidência positiva subiu e a tendência mudou para positiva; em outra posição intermediária, a evidência negativa predominou.
- Após o período adicional de aproximadamente quatro minutos, ambas as evidências locais estavam menores, mas a Sphere havia mudado de posição diversas vezes.

### Conclusões e limites

**Confirmado nesta sessão:** estado inicial vazio; ingestão de contatos reais; separação positiva/negativa; contagens históricas preservadas; Beacon positiva consumida; Beacon negativa retida; estimativa contextual variando com a posição e com o tempo de simulação.

**Evidência consistente, mas não isolada:** associação espacial contínua e influência da recência/decaimento temporal. Como a Sphere se deslocou durante todos os intervalos, não foi possível separar quantitativamente o efeito da distância do efeito do tempo. Não foi feita uma tentativa de imobilização, pois isso exigiria uma alteração artificial do Runtime e não era necessária para encerrar esta rodada.

**Não demonstrado:** preferência comportamental causada pela memória, aversão motora, aquisição sináptica pela SNN, persistência entre sessões ou reversão comportamental. A memória continuava observacional e não participava da seleção motora.

A rodada observacional do Runtime está encerrada. Os dados justificam avançar para testes automatizados de aquisição e para a prova experimental isolada do caminho memória→comando motor, mas não autorizam declarar H1.

## 22. Continuação do Incremento B — aquisição auditável e ponte motora experimental

**Estado da implementação:** código experimental publicado; testes locais no Fedora pelo mantenedor pendentes. Nenhuma influência de memória foi ligada ao Android Runtime de produção nesta entrega.

### 22.1 B2 — auditoria multi-semente de aquisição e reversão

Novo teste SpatialMemoryAcquisitionAuditExperimentTest executa 16 seeds independentes e verifica:

- controle sem experiência permanece com tendência zero;
- uma experiência positiva tem efeito menor que uma série positiva repetida;
- histórias positivas e negativas em posições diferentes coexistem com sinais contextuais opostos;
- uma contingência negativa consistente no mesmo contexto pode reverter uma tendência inicialmente positiva;
- contagens históricas continuam separadas após a reversão.

O teste exporta:
- core/domain/build/reports/experiments/spatial-memory-acquisition-audit-raw.csv
- core/domain/build/reports/experiments/spatial-memory-acquisition-audit-summary.csv

Esses experimentos validam o modelo externo explícito, não aprendizagem sináptica nem comportamento do Runtime Android.

### 22.2 B3 — ponte experimental de memória para comando motor

Novo arquivo de domínio SpatialMemoryMotorBias.kt implementa uma ponte experimental, ainda não conectada ao serviço Android:

- estima o gradiente espacial da tendência contextual por diferenças finitas em torno da posição atual;
- produz um vetor de viés orientado para aumento da preferência contextual (aproxima regiões positivas e afasta regiões negativas);
- escala suavemente gradientes fracos e limita a magnitude do viés;
- oferece três modos comparáveis: ACTIVE (recência avança), FROZEN (tempo da memória fica fixo, mas a consulta espacial acompanha a posição) e DISABLED (contribuição exatamente nula);
- compõe o viés com o comando basal sem substituir a exploração e limita a magnitude resultante.

O controlador não cria alvos, não teletransporta a Sphere e não altera a memória ou o comando basal. A ponte é deliberadamente mantida fora do NeuralSimulationService até que os experimentos demonstrem efeito útil e preservação locomotora.

Testes unitários em SpatialMemoryMotorBiasTest verificam direção do gradiente, ablação exata, diferença entre recência ativa/congelada, composição neutra e limite de comando.

### 22.3 Experimento fechado em malha — ACTIVE / FROZEN / DISABLED

Novo teste SpatialMemoryMotorCausalExperimentTest executa 16 seeds pareadas. Para cada seed, a mesma semente do controlador exploratório é reutilizada nas três condições. A memória recebe seis experiências positivas em uma região e seis negativas em outra; em seguida, a simulação motora percorre 120 segundos com passo de 50 ms.

Condições:
- ACTIVE: gradiente da memória consulta o tempo corrente;
- FROZEN: gradiente espacial é consultado, mas a idade das experiências fica congelada no instante inicial da sonda;
- DISABLED: nenhum viés de memória é aplicado.

Métricas por seed/condição:
- fração de amostras na região positiva e na região negativa;
- comprimento de trajetória e fração de amostras em movimento;
- fração de amostras próximas às bordas;
- transições entre os lados do habitat;
- magnitude média do viés aplicado.

Relatórios:
- core/domain/build/reports/experiments/spatial-memory-motor-causal-raw.csv
- core/domain/build/reports/experiments/spatial-memory-motor-causal-summary.csv

**Isolamento importante:** a primeira experiência fechada em malha usa o controlador exploratório como comando basal e mantém o drive neural em zero. Isso isola a causalidade da ponte memória→atuador e permite verificar se a ablação remove o viés sem colapsar a locomoção. Não demonstra integração com o decoder neural, aprendizagem da SNN ou H1 no Runtime completo. O resultado é uma prova de mecanismo intermediária.

Os testes exigem locomoção mínima, transições entre regiões e limite de ocupação de borda em todas as condições, além de diferença de ocupação da região positiva entre memória ativa/congelada e memória desabilitada. Se essa hipótese comportamental falhar, não se deve conectar a ponte ao Runtime; os CSVs deverão orientar a revisão do mecanismo ou dos parâmetros experimentais.

### 22.4 Execução local no Fedora

Após sincronizar a branch:

~~~bash
git pull --ff-only origin feat/neural-plasticity-learning

./gradlew :core:domain:test \
  --tests dev.snnsphere.domain.SpatialExperienceMemoryTest \
  --tests dev.snnsphere.domain.SpatialExperienceMemoryExperimentTest \
  --tests dev.snnsphere.domain.SpatialMemoryAcquisitionAuditExperimentTest \
  --tests dev.snnsphere.domain.SpatialMemoryMotorBiasTest \
  --tests dev.snnsphere.domain.SpatialMemoryMotorCausalExperimentTest
~~~

Depois, executar a suíte completa e a compilação Android:

~~~bash
./gradlew :core:domain:test
./gradlew :app:compileDebugKotlin
~~~

Inspecionar os quatro CSVs em core/domain/build/reports/experiments/. Preservar os relatórios no Git conforme o procedimento já usado nas rodadas anteriores, caso os testes sejam aprovados.

### 22.5 Critérios para decidir a integração no Runtime

A ponte só poderá avançar para integração com o Runtime após análise dos resultados:

1. ACTIVE e FROZEN devem produzir mudança direcional em relação a DISABLED, sem depender de uma única seed.
2. O efeito deve aparecer em escolhas/ocupação e transições, não apenas no valor interno do gradiente.
3. Locomoção, trajetória e exploração devem permanecer funcionais nas três condições.
4. A ablação DISABLED deve remover a contribuição da memória sem alterar o controlador exploratório.
5. A recência ativa deve ser mensurável em comparação com a leitura congelada.
6. Nenhuma conclusão sobre SNN learning pode ser feita nesta etapa: o drive neural foi deliberadamente isolado. Uma fase posterior deverá repetir a comparação com o comando neural real mantido idêntico entre condições.

H1 permanece **não demonstrada** até a memória influenciar causalmente a seleção motora no Runtime completo, com comando neural preservado, sondas sem Beacons e resultados replicados em seeds independentes. H2 e persistência continuam fora do escopo desta entrega.


### 22.6 Falha observada e calibração do ganho de memória — 2026-12-02

Na primeira execução local do experimento fechado em malha, 18 testes foram executados e apenas a condição causal multi-semente falhou. O XML identificou a seed 98612, condição ACTIVE:

- ocupação da região positiva: 96,54%;
- ocupação da região aversiva: 0,63%;
- comprimento de trajetória: 6,841;
- fração em movimento: 100%;
- ocupação de borda: 0,33%;
- transições entre lados: 1;
- magnitude média do viés: 0,27494.

A falha ocorreu no critério de transições, não na integridade do movimento. Portanto, a interpretação é confinamento espacial funcional: a Sphere continua se movendo, mas passa quase toda a simulação na região positiva. Isso viola o requisito de preferência com exploração residual e não deve ser corrigido apenas reduzindo o limite de transições exigido.

A inspeção do código revelou que o experimento causal sobrescrevia o limite padrão de viés (0,22) com 0,30 e usava gradientScale=0,12. Com a normalização da direção do gradiente, a força cresce em direção ao limite configurado quando o gradiente é forte. Essa combinação é uma hipótese de ganho agressiva e ainda não calibrada.

Foi adicionado SpatialMemoryMotorBiasCalibrationExperimentTest, uma varredura pareada de 16 seeds, condições ACTIVE/FROZEN/DISABLED e limites de viés 0,05; 0,08; 0,12; 0,16; 0,22; 0,30. A varredura mantém gradientScale=0,20, o mesmo controlador basal e as mesmas histórias contextuais. Ela exporta:

- spatial-memory-motor-bias-calibration-raw.csv
- spatial-memory-motor-bias-calibration-summary.csv

Os resultados incluem ocupação positiva/aversiva, trajetória, movimento, bordas, transições e magnitude média do viés. A varredura não escolhe automaticamente um vencedor nem usa transições como filtro de aprovação: seu objetivo é revelar a curva de compromisso entre aquisição de preferência e exploração. A validação de aceitação original permanece aberta até que os dados sustentem uma configuração que evite confinamento sem apagar o efeito causal.

**Próximo passo:** executar primeiro a varredura de calibração no Fedora, analisar médias e dispersão entre seeds e só então ajustar o ganho/forma de composição. Não integrar a ponte ao Runtime Android nesta fase.


### 22.7 Calibração bidimensional do ganho memória→motor — 2026-12-03

A análise dos CSVs da calibração unidimensional (commit `cd88ee6`) confirmou aumento pareado da ocupação preferida em todos os 16 seeds para cada limite de viés. Também mostrou que a exploração espacial diminui progressivamente nos ganhos maiores. ACTIVE e FROZEN permaneceram quase indistinguíveis nesta configuração. A calibração anterior manteve `gradientScale=0.20), portanto não reproduziu a combinação `maximumBiasMagnitude=0.30` + `gradientScale=0.12` que havia produzido confinamento na experiência causal.

Para separar os dois parâmetros, foi criado `SpatialMemoryMotorBiasGainSurfaceExperimentTest`, com uma varredura fatorial:

- `maximumBiasMagnitude`: 0.08, 0.12, 0.16, 0.22 e 0.30;
- `gradientScale`: 0.12, 0.20 e 0.30;
- condições ACTIVE, FROZEN e DISABLED;
- 16 seeds pareadas (98601–98616);
- 120 segundos simulados por execução, passo de 50 ms;
- mesmas experiências contextuais, controlador exploratório e estado inicial da calibração anterior.

Total: 720 execuções. A varredura inclui explicitamente a combinação agressiva anteriormente associada ao confinamento. As métricas continuam incluindo ocupação positiva/aversiva, trajetória, fração em movimento, ocupação de borda, transições entre lados e magnitude média do viés.

Relatórios gerados:

- `core/domain/build/reports/experiments/spatial-memory-motor-bias-gain-surface-raw.csv`
- `core/domain/build/reports/experiments/spatial-memory-motor-bias-gain-surface-summary.csv`

A experiência é diagnóstica, não uma aceitação automática: não relaxa critérios da experiência causal e não seleciona parâmetros com base apenas na ocupação preferida. A análise deverá considerar efeitos pareados por seed, dispersão, confinamento extremo e preservação de exploração. ACTIVE versus FROZEN permanece uma comparação explícita; sem diferença comportamental replicável, não declarar demonstrado o efeito da recência.

**Escopo preservado:** nenhuma integração da ponte com o NeuralSimulationService, decoder neural ou APK. O drive neural permanece isolado nesta calibração. H1 continua não demonstrada.
