# Neural Observatory — auditoria estática da captura e reprodução de correntes (2026-12-03)

## Contexto e evidência do dispositivo

Após as revisões visuais publicadas nos commits `6fd04dc` e `7361f29`, Sam instalou o APK e enviou uma captura do Moto G06 relatando ausência de pulsos perceptíveis.

Indicadores visíveis na captura:
- rede: 500 neurônios e 10.570 sinapses;
- simulação pausada no tick 1.420;
- zoom: 350%;
- gravação: 307 amostras, 7.707 spikes e 42.280 correntes retidas;
- cursor temporal: aproximadamente 1.436 ms de 6.138 ms;
- descartes cumulativos de correntes: 2.926.332;
- janela exibida: 0 eventos de corrente e pico de 0,0000 nA;
- o painel inferior mostra o neurônio `neuron-018`, não uma sinapse individual selecionada.

A captura comprova que a gravação contém correntes em outros instantes, mas não comprova que exista contribuição no intervalo atualmente selecionado.

## Resultado da inspeção estática

Arquivos revisados na branch `feat/neural-observatory-2d`:
- `core/neural/src/main/kotlin/dev/snnsphere/neural/SpikingNeuralNetwork.kt`
- `core/neural/src/main/kotlin/dev/snnsphere/neural/TemporalRecording.kt`
- `core/neural/src/main/kotlin/dev/snnsphere/neural/SimulationScheduler.kt`
- `core/neural/src/main/kotlin/dev/snnsphere/neural/SynapticCurrentEvent.kt`
- `core/domain/src/main/kotlin/dev/snnsphere/domain/NeuralTemporalRecording.kt`
- `app/src/main/kotlin/dev/snnsphere/app/NeuralSimulationService.kt`
- `feature/neural/src/main/kotlin/dev/snnsphere/feature/neural/NeuralTemporalPlaybackControls.kt`
- `feature/neural/src/main/kotlin/dev/snnsphere/feature/neural/NeuralObservatoryScreen.kt`

### 1. Achado principal: amostragem instantânea a cada 20 ticks

Em `SpikingNeuralNetwork.advanceStep`, a captura compacta é habilitada somente quando:

```kotlin
tick % synapticCurrentSampleIntervalTicks == 0L
```

O valor padrão configurado pelo scheduler é 20 ticks. Em cada tick amostrado, o motor percorre as correntes sinápticas ativas, copia apenas as contribuições não nulas para arrays e emite um único `SynapticCurrentSample`. Nos outros 19 ticks, nenhuma contribuição é observada pelo recorder.

Portanto, apesar de o código chamar isso de amostragem compacta, a amostra é uma fotografia instantânea do estado de corrente em um único tick, e não um resumo das contribuições ocorridas durante a janela de 20 ticks. Correntes transitórias que surgem e decaem entre dois ticks amostrados podem desaparecer completamente da trilha visual.

O buffer ainda descarta quadros vazios (`sample.size == 0`). Assim, não existe registro explícito de que um intervalo foi observado e não continha contribuições; existe apenas ausência de eventos. Essa distinção dificulta o diagnóstico e torna a animação dependente de coincidência temporal entre a atividade e o tick amostrado.

**Conclusão:** esta é uma limitação real da resolução temporal da captura e a hipótese técnica mais forte para a ausência intermitente de pulsos. Não é correto tratar o contador global de 42.280 correntes como prova de que todo intervalo de reprodução contém eventos.

### 2. A janela de reprodução é estreita e dependente das amostras de estado

`NeuralTemporalPlaybackControls` seleciona correntes a partir do timestamp da última amostra de estado anterior ou igual ao cursor até o próprio cursor. A exceção para fronteiras exatas inclui o intervalo que acabou de terminar.

Esse recorte é coerente com a semântica de eventos pontuais, mas pressupõe que a captura de correntes tenha resolução suficiente dentro de cada intervalo de estado. Como o recorder só observa um tick em cada grupo de 20, o intervalo pode não conter evento mesmo quando houve atividade entre as amostras.

### 3. A camada visual não mantém um pulso persistente

`NeuralObservatoryScreen` constrói `latestCurrentBySynapse` a partir dos eventos fornecidos para o intervalo atual. O Canvas desenha o cometa somente para sinapses presentes nesse mapa e enquanto a idade do evento estiver dentro da duração visual calculada.

A função `drawSynapticPulse` possui núcleo branco/cromático, cauda e marcador de chegada. A inspeção estática não encontrou uma falha de compilação ou uma condição geométrica que explique, por si só, a ausência universal do desenho. Entretanto, se a janela selecionada estiver vazia, nenhum desses elementos será desenhado. A melhoria do Canvas não pode compensar uma captura que não forneça eventos.

O uso de `associateBy(synapseId)` também reduz múltiplos eventos da mesma sinapse no intervalo a um único evento representativo. Isso é aceitável para um indicador de pulso por sinapse, mas não deve ser confundido com reprodução integral de todos os eventos.

### 4. Integridade da passagem de dados

A trilha de dados revisada está conectada de ponta a ponta:
1. `advanceStep` coleta arrays compactos de contribuições no tick amostrado;
2. `TemporalRecordingBuffer` copia os arrays e materializa os metadados no snapshot congelado;
3. `NeuralSimulationService.publishTemporalRecording` projeta os eventos para DTOs de domínio;
4. `NeuralTemporalPlaybackControls` seleciona eventos pela janela temporal;
5. `NeuralObservatoryScreen` associa eventos às sinapses e desenha os pulsos.

Não foi encontrada, nesta leitura estática, uma perda sistemática de eventos na conversão de domínio. A principal fragilidade está na resolução/semântica da captura, antes da materialização do histórico.

## Correção arquitetural recomendada

Não aumentar simplesmente a frequência de callbacks por contribuição, pois a instrumentação síncrona anterior causou regressão de desempenho no Moto G06.

Em vez disso, implementar **agregação temporal compacta no próprio motor**, usando buffers primitivos pré-alocados:
- acumular, durante todos os ticks do intervalo, a contribuição por sinapse;
- reter ao menos o pico absoluto observado e o timestamp/tick em que ocorreu (ou outra estatística explicitamente definida);
- emitir um único quadro compacto por intervalo, sem alocação nem callback por contribuição;
- manter identidade, origem, destino, polaridade e peso associados à sinapse;
- distinguir no DTO um evento instantâneo de uma contribuição agregada em janela, sem apresentá-la como valor instantâneo;
- ajustar a reprodução para posicionar o pulso a partir do timestamp real do pico observado e representar a janela agregada com duração claramente definida;
- acrescentar testes determinísticos que produzam uma corrente transitória entre ticks de amostragem e provem que ela não é perdida;
- preservar igualdade da dinâmica neural com captura ligada/desligada e medir novamente o custo no dispositivo.

A escolha entre pico absoluto, média, integral ou múltiplos picos deve ser explícita. Para a primeira correção visual, pico e timestamp do pico oferecem uma representação fiel de que houve contribuição, sem inventar propagação contínua.

## Estado e limites desta auditoria

- **Auditoria estática concluída** sobre os arquivos listados.
- **Achado principal identificado:** amostragem instantânea em 1 de cada 20 ticks, sem agregação do intervalo.
- A auditoria foi seguida pelas correções descritas nesta seção.
- O teste determinístico foi adicionado, mas ainda não foi executado; compilação, APK e validação no Moto G06 permanecem pendentes.
- A captura do dispositivo continua sendo a evidência de runtime fornecida por Sam.
- A Etapa 2 continua não aceita até a visualização de pulsos reais no Moto G06.
- O tremor de câmera e as microengasgadas em zoom-out permanecem como dívida técnica deferida.



## Achado adicional: duração visual não considera a velocidade de reprodução

Em `NeuralObservatoryScreen`, a duração do cometa deriva do intervalo simulado entre amostras. Em uma janela de 20 ms reproduzida a 1,0x, o pulso permanece elegível para desenho por aproximadamente 20 ms de tempo de parede. Em uma tela de 60 Hz isso corresponde a pouco mais de um quadro, insuficiente para comunicar deslocamento com confiabilidade.

A duração de apresentação precisa considerar o fator de velocidade do playback ou adotar uma duração visual mínima em tempo de parede, sem alterar timestamps, valores de corrente ou a ordem dos eventos. O pulso pode permanecer visualmente por mais tempo como representação de um evento já ocorrido, desde que a interface deixe claro que a persistência é um recurso de apresentação, não uma corrente física ainda ativa.

Esse problema é independente da perda de atividade entre ticks não amostrados e deve ser corrigido em conjunto.


## Correções aplicadas — agregação de pico e duração visual (2026-12-03)

A auditoria foi convertida em implementação na branch `feat/neural-observatory-2d`.

### Captura compacta

- O motor agora acompanha, em arrays primitivos pré-alocados, o maior valor absoluto observado por sinapse durante a janela de agregação.
- Para cada pico, preserva o sinal, peso, tick e timestamp exatos da integração em que ele ocorreu.
- A posição da sinapse no buffer compacto é mapeada por um array de índices; cada sinapse é inserida no lote apenas uma vez por janela.
- O lote é publicado uma vez por janela configurada e qualquer janela parcial é descarregada ao pausar, parar, encerrar ou falhar a sessão. O scheduler não faz callback nem cria objeto por contribuição individual.
- O buffer copia somente a parte ocupada dos arrays na fronteira de gravação e materializa eventos imutáveis sob demanda.
- O DTO distingue picos agregados de eventos instantâneos com `aggregationWindowEndTimeMs`. O painel os identifica como **Pico observado**, mostrando o tick/timestamp do pico e o fim da janela.
- Reset do motor limpa as posições de agregação pendentes.

### Reprodução e visualização

- A duração visual mínima foi elevada para 240 ms de tempo de parede na velocidade selecionada, convertida para duração no relógio simulado pelo fator de playback.
- Eventos recentes permanecem elegíveis durante toda a janela visual, em vez de desaparecerem assim que o cursor cruza a próxima amostra de estado.
- Reprodução reversa seleciona eventos futuros e percorre o pulso do destino de volta à origem.
- Persistência visual é apenas apresentação de um pico realmente observado; não representa corrente física mantida nem decaimento inferido.

### Teste adicionado

`SynapticCurrentObservationTest.windowAggregationRetainsTransientPeakBetweenSamplingBoundaries` constrói uma corrente com decaimento muito rápido, observada em janela de cinco ticks, e verifica que o pico real no tick 1 é retido com valor de 10 nA e timestamp original, mesmo que a corrente esteja quase extinta no fim da janela. Também verifica o timestamp final da janela de agregação.

### Limites de validação

As alterações foram publicadas no GitHub, mas **ainda não foram compiladas nem executadas localmente nesta sessão**. O teste determinístico foi adicionado, não executado. APK e validação de desempenho/visual no Moto G06 permanecem pendentes.


## Diagnóstico das duas falhas de teste (2026-12-04)

A saída JUnit fornecida pelo desenvolvedor mostrou que os eventos observados foram `[1, 3, 5]`, enquanto a expectativa adicionada anteriormente era `[1, 2, 4]`. A implementação registra `tick` no instante de integração em que a corrente é consumida; a amostragem a cada dois ticks não significa que os picos ocorram em ticks consecutivos ou no próprio limite da janela. A expectativa foi corrigida para os ticks efetivamente observados.

No cenário transitório, o pico foi observado no tick 4, e não no tick 1. O neurônio de origem precisa primeiro atingir seu limiar e emitir o spike; a corrente só é entregue e consumida posteriormente, de acordo com o atraso da sinapse. O evento preserva esse instante real (tick 4 / 4 ms), enquanto `aggregationWindowEndTimeMs` continua identificando o fim da janela (5 ms).

**Correção realizada:** somente as duas expectativas de teste foram alinhadas à semântica real do motor. Nenhum código de integração, captura ou dinâmica neural foi alterado nesta correção. Isso evita introduzir uma alteração funcional desnecessária para satisfazer um teste com premissa temporal incorreta.

**Validação local concluída (2026-12-04):** após atualizar a branch para `a51880f`, o desenvolvedor executou os testes focados `:core:neural:test --tests dev.snnsphere.neural.SynapticCurrentObservationTest --tests dev.snnsphere.neural.TemporalRecordingTest` e `:core:domain:test --tests dev.snnsphere.domain.NeuralTemporalRecordingTest`; ambos finalizaram com `BUILD SUCCESSFUL`. Também passaram `:feature:neural:compileDebugKotlin :feature:entity:compileDebugKotlin :app:compileDebugKotlin` e `:app:assembleDebug`. O APK debug foi gerado. Esta evidência confirma os testes selecionados, compilação Kotlin e empacotamento; não equivale a validação visual/runtime no Moto G06 nem à aceitação da etapa 2.
