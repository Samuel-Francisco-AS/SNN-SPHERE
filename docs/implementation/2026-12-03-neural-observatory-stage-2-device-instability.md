# Neural Observatory — relato de instabilidade durante atividade (2026-12-03)

## Observação do mantenedor

Durante a inspeção da Etapa 2 no dispositivo, o mantenedor confirmou que os halos dos spikes aparecem na rede em atividade. Também relatou:

- engasgadas pontuais ao executar zoom-out;
- a câmera chacoalha mesmo com os dedos completamente fora da tela;
- ao pausar a simulação, a câmera fica estável.

Este registro documenta sintomas observados; não há reprodução controlada, perfil de desempenho ou causa-raiz confirmada.

## Inspeção inicial do código

Arquivo analisado: `feature/neural/src/main/kotlin/dev/snnsphere/feature/neural/NeuralObservatoryScreen.kt`.

1. O snapshot de atividade é atualizado em tempo real e usado diretamente pela tela. Cada nova observação atualiza indicadores e invalida o desenho do Canvas, mesmo quando a câmera está parada.
2. A faixa de visão geral (`zoom < 0.58f`) agrega vínculos por população, mas ainda filtra todos os neurônios para obter nós visíveis e desenha nós/indicadores dinâmicos a cada invalidação.
3. O detector de transformação usa `pointerInput(Unit)`; não foi encontrado reset explícito de `pan` ou `zoom` nesta leitura estática.
4. Câmera e atividade compartilham a função composable/Canvas. O acoplamento é um caminho plausível para custo/jitter perceptivo, mas não prova movimento real indevido da câmera.

## Evidência adicional do dispositivo

A instabilidade ocorre em zoom-out, ao enquadrar toda a estrutura ou a maior parte dela. É intermitente e variável: pode começar logo após enquadrar ou algum tempo depois; sua intensidade varia de leve balançada a chacoalhamento perceptível. Não ocorre sempre nem continuamente. Ao pausar a simulação, a câmera fica estável.

A evidência associa o sintoma ao caminho de atualização/renderização em atividade, especialmente na visão geral, mas não comprova a causa-raiz nem que o limiar de 58% seja determinante.

## Dívida técnica e decisão de prioridade — 2026-12-03

O mantenedor decidiu conscientemente **adiar a investigação/correção do tremor e das microengasgadas** para priorizar a gravação e reprodução temporal da atividade neural.

Esta decisão é uma mudança de prioridade, não uma correção nem uma aceitação da qualidade atual. Os sintomas permanecem conhecidos e pendentes. Não alterar a matemática da câmera sem evidência; não ocultar ou descartar spikes para mascarar o custo visual.

Quando a dívida for retomada, medir separadamente frequência de snapshots, recomposições/desenhos e duração dos frames; comparar visão geral ativa/pausada; preservar o estado neural, scheduler, ticks e semântica dos eventos.

## Estado

Etapa 2 continua em validação; halos de spikes foram observados, mas estabilidade da câmera e fluidez em zoom-out não foram aprovadas. A próxima prioridade de implementação é o subsistema temporal descrito em [proposta de gravação e reprodução](../architecture/neural-observatory-temporal-recording-and-playback-proposal.md). A dívida de estabilidade permanece aberta e não bloqueia esse avanço por decisão explícita do mantenedor.
