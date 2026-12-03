# Neural Observatory 2D — revisão visual e de desempenho no Moto G06

**Data:** 2026-12-03  
**Branch:** `feat/neural-observatory-2d`  
**Etapa:** 1 — anatomia estrutural 2D  
**Origem da evidência:** duas capturas de tela e relato do mantenedor após instalar o APK Debug no Moto G06.

## Observações no dispositivo

- A tela abriu e apresentou a topologia identificada como `sphere-500-directional-sensorimotor-topology-v3`.
- A interface informou 500 neurônios e 10.570 sinapses.
- Em zoom de 25%, a anatomia completa aparece como oito colunas de nós, mas as arestas sobrepostas formam uma região visual muito densa, dificultando a leitura da organização.
- Em zoom de 350%, a inspeção de um neurônio foi demonstrada visualmente: `neuron-130`, população `MOTOR_RIGHT`, polaridade `EXCITATORY`.
- O mantenedor relatou lentidão perceptível durante pan, especialmente em zoom baixo. Não há medição objetiva de FPS, CPU, GPU, memória ou temperatura nesta evidência.

## Inspeção do caminho de renderização

Na implementação atual de `NeuralObservatoryScreen.kt`:

- O Canvas percorre `structure.synapses` a cada desenho e resolve os dois endpoints via `positionsById`.
- O culling atual mantém uma sinapse quando pelo menos um endpoint está dentro da região expandida da câmera. Em zoom distante, grande parte ou a totalidade dos 500 nós pode estar visível, reduzindo a eficácia do filtro e mantendo milhares de chamadas de desenho.
- Cada atualização de pan/zoom altera estado observado pelo Compose e provoca novo desenho da cena.
- Não há ainda níveis de detalhe (LOD), agregação de conexões por população nem limitação adaptativa da quantidade de arestas individuais desenhadas.

Esses pontos do código são uma explicação técnica plausível para a lentidão relatada. Ainda não existe perfil de execução que quantifique a contribuição de cada operação; a causa deve ser confirmada por medição após a correção.

## Direção de correção aprovada para a revisão da Etapa 1

1. **Zoom distante:** priorizar agrupamentos/populações e relações agregadas por par de populações e polaridade. As agregações devem ser calculadas a partir das sinapses reais e identificadas visualmente como agregadas; não podem ser apresentadas como sinapses individuais.
2. **Zoom intermediário:** revelar nós e conexões em detalhe progressivo, com orçamento explícito de desenho e priorização determinística, sem alterar nem descartar dados da topologia subjacente.
3. **Zoom próximo/seleção:** desenhar sinapses individuais da região visível e, quando aplicável, destacar conexões incidentes ao neurônio selecionado.
4. Pré-computar índices e estruturas de renderização fora do bloco de desenho; evitar buscas por ID e agrupamentos repetidos a cada frame.
5. Revisar o ciclo de vida dos gestos e o estado da câmera para evitar reinicializações desnecessárias de detectores e recomposições além das necessárias.
6. Medir fluidez e custo no Moto G06 antes de considerar a Etapa 1 concluída.

## Estado

**Etapa 1:** teste focal, compilação dos módulos e geração do APK Debug aprovados; inspeção visual no dispositivo realizada; qualidade visual e desempenho **reprovados para aceite final**, exigindo correção. A Etapa 2 (spikes em tempo real) permanece bloqueada até a revisão desta etapa.

Não há evidência para afirmar perda de fidelidade da topologia ou alteração da simulação. A queixa observada é sobre legibilidade e custo da visualização.
