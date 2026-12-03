# Neural Observatory — relato de instabilidade durante atividade (2026-12-03)

## Observação do mantenedor

Durante a inspeção da Etapa 2 no dispositivo, o mantenedor confirmou que os halos dos spikes aparecem na rede em atividade. Também relatou:

- engasgadas pontuais ao executar zoom-out;
- a câmera chacoalha mesmo com os dedos completamente fora da tela;
- ao pausar a simulação, a câmera fica estável.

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
- **Chacoalhamento da câmera:** pode ser acoplamento entre atualização de atividade, recomposição e desenho, com quadros perdidos/jitter perceptivo. A inspeção estática ainda não prova que a posição da câmera esteja sendo alterada indevidamente.

As hipóteses não são conclusões. Não alterar a matemática da câmera sem uma reprodução que demonstre deriva ou oscilação causada pelo código.

## Evidência adicional do dispositivo

O mantenedor esclareceu que a instabilidade ocorre quando está em zoom-out enquadrando toda a estrutura ou a maior parte dela. O fenômeno é **intermitente e variável**:

- pode começar logo após enquadrar a estrutura em atividade ou aparecer somente depois de algum tempo;
- a intensidade varia entre uma leve balançada e um chacoalhamento perceptível;
- não acontece de forma contínua nem em todas as ocasiões;
- com a simulação pausada, a câmera permanece estável.

Essa caracterização restringe a condição de ocorrência à visão geral com atividade em execução, mas não demonstra que o limiar exato de 58% seja a causa. A variabilidade temporal também recomenda medir duração/custo dos frames e cadência de atualização, em vez de assumir um gargalo constante.

## Próxima verificação necessária

- [x] câmera chacoalha enquanto os dedos estão completamente fora da tela.
- [x] ocorre ao enquadrar toda ou a maior parte da estrutura em zoom-out; manifestação intermitente, com latência e intensidade variáveis.
- [x] o sintoma desaparece ao pausar a simulação.
- [ ] medir frequência de snapshots de atividade, recomposições/desenhos e duração dos frames.
- [ ] comparar o custo do Canvas em visão geral ativa e pausada.

Priorizar desacoplar o fluxo de atividade do estado/gestos da câmera e reduzir trabalho de desenho no modo overview, preservando os halos reais dos spikes e todos os dados/eventos neurais.

## Estado e restrições

Etapa 2 continua em validação no dispositivo. A presença visual dos halos foi confirmada; fluidez em zoom-out e estabilidade da câmera **não aprovadas**. A evidência atual associa fortemente o sintoma ao caminho de atualização/renderização da atividade em tempo real, especialmente na visão geral, mas a causa-raiz permanece não confirmada. Nenhuma alteração matemática da câmera foi aplicada.

**Próxima intervenção:** instrumentar/inspecionar a cadência efetiva dos frames e reduzir o trabalho de desenho dinâmico no regime de visão geral, mantendo estado neural, scheduler, ticks e semântica dos eventos intocados. Não descartar eventos de spike silenciosamente nem alterar o relógio da simulação. Validar compilação e testes; em seguida, comparar no Moto G06 com a mesma cena e condições: execução ativa em zoom-out, execução pausada e zoom próximo. Se o tremor persistir após aliviar o desenho, investigar separadamente qualquer escrita em `pan`/`zoom`.

A direção de gravação/reprodução temporal foi aprovada pelo mantenedor, mas permanece sequenciada após esta estabilização.
