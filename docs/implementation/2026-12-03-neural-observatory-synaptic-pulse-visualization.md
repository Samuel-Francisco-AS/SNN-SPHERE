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
