# ADR-0028 — Neural Observatory 2D: observabilidade visual do core neural

- **Status:** Aprovado para especificação e implementação por fases
- **Data:** 2026-12-03
- **Branch de trabalho:** `feat/neural-observatory-2d`
- **Contexto-base:** `:core:neural`, `:core:domain`, `:app` e `:feature:neural`

## Contexto

A SNN-SPHERE precisa oferecer uma tela dedicada à inspeção da estrutura e da atividade do core neural da Sphere. A tela deverá tornar observáveis, de forma lúdica mas tecnicamente fiel, neurônios, sinapses, populações, spikes, plasticidade, Actor e Critic.

A rede atual é executada fora da UI. O `SimulationScheduler` é proprietário do motor neural, e o serviço Android mantém a sessão independente do ciclo de vida da Activity. O motor já dispõe de snapshots, eventos de spikes em lotes, topologia explícita e consultas de estado sináptico. O domínio publica estado de aplicação por contratos como `SimulationController` e `SimulationDashboard`.

A tela não deve acessar ou modificar diretamente objetos mutáveis do motor. Tampouco pode alterar a cadência, o determinismo ou o resultado da simulação.

## Decisão

Criar a feature `:feature:neural`, inicialmente com uma cena 2D ampla e navegável, renderizada com Jetpack Compose Canvas. A cena não será limitada às dimensões físicas da tela: o usuário poderá deslocar a câmera (pan) e aproximar/afastar (zoom) para explorar regiões da rede.

A visualização será uma projeção de dados reais e imutáveis, nunca uma topologia ilustrativa inventada. A geometria de layout poderá organizar visualmente os elementos, mas não poderá sugerir relações funcionais ou conexões que não existam no modelo. Toda conexão desenhada deverá corresponder a uma sinapse real e preservar origem, destino e polaridade.

### Modelo de observabilidade

Introduzir contratos tipados e imutáveis de observabilidade entre o motor, o domínio e a feature. A API deverá permitir obter:

- **Topologia estrutural:** identificadores estáveis de neurônios e sinapses, origem/destino, tipo excitatório/inibitório, populações e papéis conhecidos.
- **Estado neural:** potencial de membrana, estado refratário e último/recente disparo, conforme disponibilidade real no snapshot.
- **Eventos:** spikes agregados em lotes, com tick e identidade do neurônio, respeitando a semântica de fluxo limitado existente.
- **Plasticidade:** pesos sinápticos e sinais de aprendizagem efetivamente expostos pelo motor, incluindo elegibilidade quando habilitada. Dados não disponíveis devem ser explicitamente apresentados como indisponíveis, não estimados.
- **Actor e Critic:** estado, entradas, saídas, valores e sinais de atualização que estejam realmente presentes nos contratos e no runtime. Não inferir conexões diretas entre estes componentes e neurônios sem evidência no código.

A captura de topologia é predominantemente estática por sessão; os estados dinâmicos serão publicados em cadência controlada. Não enviar a topologia completa em cada atualização. Não fazer uma consulta individual por sinapse no caminho de renderização.

### Isolamento e desempenho

- O scheduler continua sendo o único proprietário do motor.
- A observabilidade é somente leitura e não pode introduzir comandos de mutação.
- A UI consome snapshots agregados e fluxos limitados; não recebe callback por mutação interna ou por cada operação do passo neural.
- A tela fechada, parada ou lenta não pode bloquear o scheduler.
- O consumidor visual deve tolerar eventos perdidos/conflados: a cena representa estado observável recente, não é um instrumento de registro forense de cada spike.
- Frequência visual inicial configurável e limitada, com alvo de referência de 5–10 atualizações por segundo, sujeita a medição no dispositivo.
- Aplicar limites de elementos visíveis, descarte fora da região da câmera (culling), simplificação por nível de zoom (LOD) e agregação de atividade quando necessário.
- Não introduzir OpenGL, runtime 3D ou dependência de renderização externa nesta fase.
- Validar CPU, GPU, memória, fluidez, consumo e temperatura no Moto G06 antes de ampliar densidade ou frequência.

### Navegação da cena

A cena usa coordenadas lógicas independentes da tela e uma transformação de câmera para converter mundo/tela. Deve oferecer pan por gesto, zoom por gesto e limites seguros de escala. A posição da câmera deve permanecer estável durante atualizações dos dados. O layout espacial será determinístico para a mesma topologia/versão, para que o usuário consiga reencontrar regiões e comparar sessões.

O zoom deverá controlar a densidade visual: em escala distante, priorizar agrupamentos/populações e atividade agregada; em escala próxima, revelar neurônios e sinapses individuais. A seleção de um elemento poderá abrir um painel de inspeção com os dados disponíveis.

## Decisões de produto e experiência

A tela será chamada **Neural Observatory**, dentro da área **Neural Core**. A identidade visual poderá ser lúdica, com nós luminosos e pulsos animados, desde que cor, movimento e geometria comuniquem dados reais e tenham legenda acessível.

Áreas de observação previstas:
- Anatomia/topologia da rede.
- Atividade elétrica e spikes.
- Plasticidade e alterações sinápticas.
- Actor e Critic, apresentados como componentes computacionais conectados à experiência sensorimotora por relações verificadas no código.

A visão futura inclui seleção e rastreamento de neurônio, inspeção de sinapses, linha do tempo de atividade, comparação entre estados antes/depois de uma experiência e correlação temporal entre estímulos, recrutamento neural, decisão do Actor, avaliação do Critic e mudanças de pesos. Esses recursos são objetivos futuros, não alegações de capacidade já implementada.

## Alternativas consideradas

1. **Cena 3D:** rejeitada nesta fase. A complexidade e o custo de renderização não se justificam antes de validar a utilidade e o desempenho de uma representação 2D.
2. **Imagem/diagrama estático:** rejeitada como solução principal. Não representa atividade, eventos ou mudanças de aprendizagem.
3. **Acesso direto da UI ao motor:** rejeitado por violar o isolamento, o confinamento de thread e a propriedade do scheduler.
4. **Publicar a rede inteira a cada passo:** rejeitado por custo de cópia, tráfego e pressão de memória.

## Consequências

Positivas:
- Torna a arquitetura neural inspecionável sem misturar UI e motor.
- Reutiliza snapshots, lotes de spikes, topologia e estados já existentes.
- Cria uma base extensível para auditoria experimental e comparação de aprendizagem.
- Pan/zoom permite explorar redes maiores que a área visível.

Custos e riscos:
- Será necessário formalizar e testar contratos de observabilidade.
- Layout visual determinístico e LOD exigem cuidado para não induzir interpretações falsas.
- A inspeção de pesos e sinais de aprendizagem precisa ser eficiente e coerente com a thread proprietária.
- Desempenho em dispositivo real é um gate, não uma suposição.

## Critérios de aceitação arquitetural

- A UI não possui referência mutável ao motor, scheduler, neurônios ou sinapses.
- Topologia renderizada corresponde à topologia real da sessão.
- Dados indisponíveis são identificados como indisponíveis.
- O pan/zoom opera sobre uma cena maior que a viewport e não reinicia com cada frame.
- Eventos e snapshots têm buffers/cadências limitados e comportamento de consumidor lento documentado.
- Testes demonstram que ativar/desativar o observador não altera os resultados determinísticos da simulação.
- O custo de renderização e coleta é medido no Moto G06.
- A tela permanece funcional sem Actor/Critic ou campos de plasticidade não disponíveis, sem fabricar dados.

## Plano aprovado

A implementação seguirá exatamente as quatro etapas documentadas em [Neural Observatory — plano da fase 2D](../NEURAL-OBSERVATORY-2D-PLAN.md). As quatro etapas são a trilha de implementação; não serão subdivididas em subetapas neste plano.
