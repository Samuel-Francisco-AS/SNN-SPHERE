# Neural Observatory — relato de instabilidade durante atividade (2026-12-03)

## Observação do mantenedor

Durante a inspeção da Etapa 2 no dispositivo, o mantenedor confirmou que os halos dos spikes aparecem na rede em atividade. Também relatou:

- engasgadas pontuais ao executar zoom-out;
- em determinado momento, a câmera começou a chacoalhar; em confirmação posterior, o mantenedor esclareceu que o tremor também ocorre com os dedos completamente fora da tela.

Este registro documenta sintomas observados; ainda não há reprodução controlada, perfil de desempenho ou causa-raiz confirmada.

## Inspeção inicial do código

Arquivo analisado: `feature/neural/src/main/kotlin/dev/snnsphere/feature/neural/NeuralObservatoryScreen.kt`.

Pontos relevantes:

1. O snapshot de atividade é atualizado em tempo real e usado diretamente pela tela. Cada nova observação recompõe os indicadores e invalida o desenho do Canvas, mesmo quando a câmera está parada.
2. A faixa de visão geral (`zoom < 0.58f`) desenha os vínculos agregados por população, mas ainda filtra a lista completa de neurônios para obter os nós visíveis e desenha os nós/indicadores de atividade a cada invalidação.
3. O detector de transformação usa `pointerInput(Unit)`, portanto sua identidade não muda com as recomposições. A transformação ancora o ponto sob o centroide e aplica `panChange`; não foi encontrado, nesta leitura estática, um reset explícito de `pan` ou `zoom`. Como o tremor ocorre sem contato, a hipótese de ruído exclusivamente originado pelo gesto não explica o sintoma observado.
4. A câmera e a atividade compartilham a mesma função composable/Canvas. O Canvas lê `pan`, `zoom`, `selectedNeuronId` e a projeção de atividade; novos snapshots atualizam os indicadores e invalidam o desenho mesmo sem interação. Isso é um caminho plausível para custo/instabilidade perceptiva, mas ainda não prova movimento real da câmera.

## Hipóteses a verificar

- **Engasgadas no zoom-out:** aumento súbito do trabalho de desenho quando a transição cruza os limiares entre detalhe, visão intermediária e visão geral; combinado com a invalidação contínua provocada pelos frames de atividade.
- **Chacoalhamento da câmera:** pode ser ruído de gesto/centroide durante transformação multitouch ou acoplamento entre atualização de atividade, recomposição e leitura do estado da câmera. A inspeção estática ainda não permite escolher entre essas causas.

As hipóteses não são conclusões. Não alterar a matemática da câmera sem uma reprodução que demonstre deriva ou oscilação causada pelo código.

## Próxima verificação necessária

Reproduzir no Moto G06 distinguindo:
- [x] câmera chacoalha enquanto os dedos estão completamente fora da tela.
- [ ] ocorre especificamente ao cruzar o limiar de visão geral (aproximadamente 58% de zoom), ou em qualquer zoom-out?
- [ ] o sintoma desaparece ao pausar a simulação?

Em seguida, instrumentar/medir separadamente a frequência de snapshots de atividade, recomposições/desenhos e duração do frame. Priorizar desacoplar o fluxo de atividade do estado/gestos da câmera e reduzir trabalho no modo overview, preservando os halos reais dos spikes.

## Estado

Etapa 2 continua em validação no dispositivo. A presença visual dos halos foi confirmada pelo mantenedor; fluidez em zoom-out e estabilidade da câmera **não aprovadas**. A confirmação de tremor sem toque elimina o gesto ativo como condição necessária, mas não identifica a causa-raiz. Nenhuma alteração matemática da câmera foi aplicada sem evidência. Próximo dado discriminante: verificar se o tremor persiste quando a simulação está pausada. A direção de gravação/reprodução temporal foi aprovada pelo mantenedor, mas permanece sequenciada após esta estabilização.
