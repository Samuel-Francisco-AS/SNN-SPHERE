# Neural Observatory — reforço visual dos pulsos sinápticos

**Data:** 2026-12-03  
**Branch:** `feat/neural-observatory-2d`  
**Estado:** implementação publicada; validação local e no Moto G06 pendentes.

## Motivação

Na inspeção das amostras temporais, Sam não percebeu com clareza o overlay sináptico anterior. A implementação anterior alterava discretamente a opacidade e a espessura das conexões, e ainda restringia a maior parte dos destaques a zoom de detalhe ou a conexões selecionadas. Embora vinculada a eventos reais, a representação era pouco perceptível.

Foi aprovada uma revisão visual para tornar a transmissão observada evidente sem transformar a visualização em uma animação fictícia.

## Representação implementada

- Cada contribuição registrada é apresentada como uma conexão luminosa de alto contraste: halo externo, traço central brilhante e um núcleo circular luminoso que percorre a aresta.
- O núcleo percorre a conexão da origem para o destino. Sua posição é calculada a partir da diferença entre o cursor temporal e o timestamp original do evento, normalizada pelo intervalo entre amostras de estado adjacentes.
- Como o movimento deriva exclusivamente do cursor de reprodução, avançar faz o pulso progredir e retroceder faz o pulso recuar. O passo discreto usa os mesmos timestamps gravados.
- A intensidade visual considera a magnitude absoluta da corrente registrada, normalizada dentro do intervalo selecionado e com um piso de visibilidade para que contribuições menores não desapareçam.
- Ciano identifica contribuições excitatórias; âmbar identifica contribuições inibitórias.
- Em zoom intermediário e de detalhe, as sinapses individuais com eventos no intervalo são destacadas quando possuem endpoint visível ou estão selecionadas.
- Na visão geral, os eventos são agregados por população de origem, população de destino e polaridade. O brilho representa a soma das magnitudes absolutas registradas nesse grupo; um evento representativo fornece a posição temporal do pulso. Essa camada é explicitamente agregada, não uma sinapse individual.

## Integridade temporal e isolamento

A apresentação usa somente `NeuralTemporalSynapticCurrentEvent` já gravado. Não cria correntes, não infere transmissão a partir de spikes, não interpola valores e não extrapola decaimento. A duração visual do percurso é derivada da distância temporal entre amostras adjacentes, evitando assumir que cada amostra sempre corresponde a exatamente 20 ms.

Nenhuma alteração foi feita no motor neural, scheduler, ticks, correntes, pesos, atrasos, estímulos ou comportamento motor. A mudança é restrita à projeção temporal e ao Canvas do observatório.

## Arquivos alterados

- `feature/neural/src/main/kotlin/dev/snnsphere/feature/neural/NeuralObservatoryScreen.kt`
- `feature/neural/src/main/kotlin/dev/snnsphere/feature/neural/NeuralTemporalPlaybackControls.kt`

## Validação pendente

Sam ainda precisa atualizar a branch, executar os testes/compilação focalizados e gerar/instalar APK Debug após os gates locais. No Moto G06, verificar:
1. pulso perceptível em visão geral, zoom intermediário e detalhe;
2. cores excitatória/inibitória e intensidade;
3. progressão durante reprodução para frente e recuo durante reprodução reversa;
4. comportamento com `− Amostra` e `+ Amostra`;
5. seleção e painel de inspeção de sinapses;
6. ausência de regressão perceptível no fator de tempo real e na navegação pan/zoom.

A Etapa 2 do Neural Observatory continua pendente de validação funcional. A oscilação da câmera e as microengasgadas em zoom-out permanecem como dívida técnica previamente deferida.


## Evidência de validação local — Fedora (2026-12-03)

Sam atualizou a branch local por fast-forward de `a457cc0` para `9a46867` e executou:

| Gate | Resultado reportado |
|---|---|
| `./gradlew :core:domain:test --tests dev.snnsphere.domain.NeuralTemporalRecordingTest` | **BUILD SUCCESSFUL**, 1 s; 4 tarefas acionáveis, todas up-to-date |
| `./gradlew :feature:neural:compileDebugKotlin :feature:entity:compileDebugKotlin :app:compileDebugKotlin` | **BUILD SUCCESSFUL**, 3 s; 60 tarefas acionáveis, 4 executadas e 56 up-to-date |

A atualização Git foi concluída em fast-forward até `9a46867`. Os testes focais de domínio e a compilação Kotlin dos três módulos passaram. Isso não valida visualmente o Canvas, não substitui testes instrumentados/da suíte neural e não confirma desempenho no dispositivo.

**Próximo gate:** gerar e instalar APK Debug no Moto G06; avaliar pulsos em visão geral, zoom intermediário e detalhe; progressão e recuo temporal; cores e intensidade; stepping discreto; seleção/painel da sinapse; e manutenção do desempenho da captura compacta. A etapa permanece pendente até essa observação.


## Correção após observação no Moto G06 — fronteira de amostras (2026-12-03)

Após instalar o APK, Sam reportou que ainda não conseguia perceber os pulsos. A inspeção do fluxo temporal identificou uma falha reproduzível por análise: ao posicionar o cursor exatamente no timestamp de uma amostra (como ocorre no stepping discreto), a janela de correntes começava nesse mesmo timestamp. Assim, as contribuições do intervalo recém-concluído ficavam fora da janela e o passo podia mostrar zero eventos, embora existissem contribuições gravadas.

Correção publicada em `NeuralTemporalPlaybackControls.kt`:
- quando o cursor está exatamente em uma fronteira de amostra, selecionar as contribuições reais desde a amostra anterior até o cursor;
- dimensionar a duração do pulso pela duração do intervalo recém-concluído nessa fronteira;
- manter a janela normal (amostra atual até cursor) durante a reprodução contínua dentro do intervalo;
- não inferir correntes, persistência ou decaimento.

**Commit:** `6fd04dc84f1b3683d7330159e222ba9e9c414bf4`.

**Estado:** correção publicada; ainda requer compilação, geração de APK e validação visual no Moto G06. Não declarar os pulsos visualmente validados até Sam confirmar.


## Segunda revisão após validação no Moto G06 — pulso direcional localizado (2026-12-03)

Sam confirmou que, mesmo com os gates de compilação aprovados e o APK instalado, a corrente não era visualmente perceptível: as sinapses pareciam estáticas e não havia um elemento claro percorrendo uma conexão.

A revisão do Canvas identificou um problema de comunicação visual: o desenho do pulso iluminava a aresta inteira com dois traços brilhantes permanentes durante a janela do evento. Isso fazia a conexão parecer apenas uma linha estática; o pequeno núcleo móvel não tinha contraste espacial suficiente para comunicar deslocamento.

Alteração publicada em `NeuralObservatoryScreen.kt`:
- remover o brilho uniforme de toda a aresta do desenho do pulso;
- preservar a linha estrutural separada e discreta;
- representar a corrente como um cometa localizado: núcleo branco/cromático de alto contraste e cauda curta que acompanha a posição temporal;
- deslocar a faixa de percurso para dentro dos extremos da conexão, evitando que os nós cubram o núcleo;
- acrescentar um anel de chegada no destino durante a fase final do percurso;
- manter ciano/âmbar por polaridade e intensidade baseada na magnitude absoluta observada.

A posição continua sendo uma codificação visual do timestamp do evento e do cursor de reprodução. Nenhum valor de corrente é interpolado ou sintetizado; não há mudança no motor neural, no scheduler ou na captura.

**Commit:** `7361f29e06b44d7d5fe430893ccb34c637dfbd90`.

**Validação pendente:** compilação, novo APK e confirmação visual no Moto G06. O teste deve ocorrer com gravação congelada, reprodução em velocidade baixa (0,025x ou 0,05x), zoom de detalhe e uma sinapse selecionada. Confirmar se o núcleo percorre a conexão e se o painel mostra corrente/tick/tempo da sinapse selecionada. Não considerar a representação aceita antes dessa confirmação.


## Evidência visual no Moto G06 e correção de densidade (2026-12-04)

O desenvolvedor relatou que a reprodução não tornou o movimento perceptível. Em duas tentativas, ao posicionar o cursor próximo ao fim (4560/4569 ms, zoom 72%), surgiu uma faixa ciano vertical muito densa; ao voltar ao início, ela desapareceu. A captura mostra a sinapse selecionada com corrente formatada como `0,00000 nA`.

### Diagnóstico estático

No zoom de 72%, a cena está em visão intermediária (`overviewMode == false`, `detailMode == false`). O renderer anterior percorria `latestCurrentBySynapse` inteiro, desenhando um pulso por sinapse para todos os eventos dentro da janela visual recente. Próximo ao fim da gravação, a janela de 240 ms pode conter muitas contribuições reais de sinapses diferentes. Ao atingir o fim, o relógio de playback para, deixando todos esses pulsos congelados simultaneamente. Isso explica a faixa/aglomerado aparecer no final e desaparecer ao retornar ao início; não demonstra uma corrente neural contínua nem um único pulso gigante.

A leitura `0,00000 nA` pode ser apenas arredondamento de uma contribuição não nula muito pequena (o modelo rejeita corrente exatamente zero). A apresentação foi ajustada para notação científica abaixo de `0,00001 nA`.

### Correções aplicadas

- O renderer agora prioriza a sinapse selecionada e conexões incidentes ao neurônio selecionado; os demais eventos são limitados aos maiores valores absolutos.
- Limite de eventos desenhados por quadro: 24 em visão intermediária e 80 em zoom de detalhe. O recorte é calculado fora do Canvas e refeito somente quando eventos, seleção ou zoom mudam.
- A visão geral continua usando agregação por população.
- A corrente muito pequena é exibida em notação científica, evitando que um valor não nulo pareça zero por arredondamento.

A correção limita a sobreposição e o custo gráfico, mas ainda precisa ser compilada e validada no aparelho. Não comprova por si só que o pulso individual ficará legível em movimento; esse é o próximo gate de dispositivo.


## Observação Moto G06: pulsos tardios e regressão de desempenho (2026-12-04)

Após a limitação inicial de densidade, o desenvolvedor confirmou que os pulsos finalmente ficaram visíveis, porém apenas em poucos frames próximos ao fim da gravação. Também mediu fator de tempo real de 0,18x–0,22x, contra 0,22x–0,30x antes da alteração visual. A captura estava em zoom 25%, cursor 3980/4038 ms, e o painel da sinapse selecionada mostrava pico de `5,426e-49 nA`.

### Nova análise estática e ajustes

- O recorder compactado ainda aceitava qualquer corrente diferente de zero. Como a corrente exponencial decai assintoticamente, resíduos numéricos minúsculos (como `5,426e-49 nA`) podiam ser registrados como eventos e receber intensidade mínima artificial na visualização.
- Foi introduzido um piso **somente de observabilidade** de `1e-12 nA` no caminho de amostragem. A corrente física continua sendo somada e decaída normalmente; o limite não altera integração, spikes, pesos ou entregas.
- Em zoom de visão geral, o renderer agora evita construir a lista ordenada de pulsos individuais que não é utilizada nesse modo. A agregação por população filtra contribuições abaixo do piso.
- A seleção de pulsos individuais continua limitada e priorizada nos níveis intermediário e de detalhe.

### Validação pendente

Essas mudanças são uma tentativa direcionada de reduzir ruído numérico e trabalho gráfico desnecessário. Ainda não há resultado de compilação, testes ou medição A/B após esta alteração. O relato de 0,18x–0,22x é evidência do usuário para a versão anterior; não atribuir melhora à correção até nova medição no mesmo cenário.


## Investigação da concentração temporal dos pulsos — 2026-12-04

O usuário confirmou que, em uma gravação de 3089 ms, as animações só começam a aparecer por volta de 2680 ms. A prioridade acordada é corrigir a fidelidade/continuidade temporal do observatório antes de voltar à regressão de desempenho (fator reportado de 0,18x–0,22x).

A leitura estática mostra que o playback seleciona correntes pela janela `[cursor - pulseDuration, cursor]` e que o renderer consome eventos nessa janela. Os eventos compactados preservam o tick/tempo exato do pico e também `aggregationWindowEndTimeMs`. A lista de eventos é ordenada por tick ao criar o snapshot. Ainda não há evidência suficiente para afirmar se a concentração começa na captura ou na seleção/renderização.

Foi adicionada instrumentação temporária no controle temporal: histograma de quantidade de eventos nos terços inicial, médio e final da gravação, mais a quantidade de eventos na janela atual do cursor. Isso separa objetivamente:
1. captura realmente concentrada no final;
2. eventos distribuídos, mas janela de playback não os seleciona;
3. eventos selecionados, mas não desenhados devido a zoom/visibilidade/limites.

Próximo gate: executar testes e compilação, gerar APK e enviar os quatro números exibidos (três terços + janela atual) no início, aproximadamente no meio e próximo do fim. Não ajustar o scheduler nem a dinâmica neural enquanto essa origem não estiver identificada. A otimização de desempenho fica explicitamente adiada, conforme prioridade do usuário.


## Correção da instrumentação temporal (2026-12-04)

O usuário observou que o indicador permanecia literalmente como `\${currentTimelineDistribution[0]}...` e não mudava ao mover o cursor. Auditoria do código confirmou dois problemas distintos:
- A string Kotlin havia sido escrita com `\${...}`, escapando a interpolação; portanto, os placeholders eram exibidos como texto literal.
- A distribuição por terços foi calculada com `remember(recording)`, corretamente estática para a gravação inteira, mas o rótulo não deixava claro que era uma distribuição global e não deveria mudar com o cursor.

Correção publicada em `dcaef2f`:
- Corrigida a interpolação Kotlin.
- Separada a distribuição global de eventos por terço (início/meio/fim), que permanece constante.
- Adicionado contador dinâmico de eventos com timestamp até o cursor, no formato `Correntes até o cursor: X / total`.
- Adicionada contagem dinâmica de eventos na janela visual atual.

Esse diagnóstico permite observar se os eventos estão concentrados no terço final e se o cursor está atravessando eventos ao retroceder/avançar. Teste/compilação e validação no aparelho ainda pendentes.


## Correção de compilação do diagnóstico temporal (2026-12-04)

O primeiro commit `dcaef2f` introduziu uma linha `Text(` órfã antes da declaração local `currentsReachedAtCursor`, causando erro de sintaxe e erros derivados de resolução de referência no Kotlin. O usuário executou a compilação e forneceu a saída exata. Removida a chamada órfã em `cc51b34`; a declaração do contador agora está diretamente no escopo da `Column`. Compilação ainda precisa ser repetida pelo usuário para confirmar a correção.
