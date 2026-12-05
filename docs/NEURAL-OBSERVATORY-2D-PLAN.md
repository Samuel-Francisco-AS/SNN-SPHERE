# Neural Observatory — plano da fase 2D

**Projeto:** SNN-SPHERE  
**Branch:** `feat/neural-observatory-2d`  
**Data de aprovação:** 2026-12-03  
**ADR:** [ADR-0028 — Neural Observatory 2D](adr/0028-neural-observatory-2d.md)  
**Escopo:** documentação e implementação incremental de uma tela 2D de observabilidade do core neural.

## Objetivo

Criar uma tela dedicada que apresente uma representação visual, navegável e tecnicamente fiel da rede neural e dos componentes computacionais que participam do funcionamento da Sphere. A cena será maior que a viewport e poderá ser explorada com pan e zoom.

O resultado deve servir tanto à compreensão da arquitetura quanto à observação experimental de atividade neural e aprendizagem. A visualização não é uma simulação paralela nem uma animação decorativa: é uma projeção de dados reais do runtime.

## Princípios inegociáveis

- **Fidelidade:** desenhar somente neurônios, sinapses, populações, eventos e relações sustentados pelos dados do sistema.
- **Não interferência:** a observabilidade é somente leitura e não altera a dinâmica da Sphere.
- **Isolamento:** a UI recebe contratos imutáveis; não acessa estruturas mutáveis do motor.
- **Custo limitado:** snapshots agregados, eventos em lotes, buffers limitados, cadência controlada e renderização com culling/LOD.
- **Determinismo visual:** a disposição dos elementos permanece estável para a mesma topologia e versão de layout.
- **Compatibilidade:** Compose Canvas 2D como tecnologia inicial; desempenho deve ser medido no Moto G06.
- **Transparência:** quando um dado não estiver exposto pelo runtime, a interface informa indisponibilidade em vez de inferir ou inventar.

## Escopo visual

A cena principal representa a anatomia neural: neurônios como nós, sinapses como arestas direcionadas, polaridade excitatória/inibitória com codificação visual consistente e agrupamentos correspondentes às populações reais. A cena oferece pan, zoom, seleção e inspeção contextual.

Sobre a anatomia, camadas visuais opcionais apresentam atividade: disparos recentes, potencial de membrana e propagação visual de eventos através de conexões reais. O movimento dos pulsos é uma representação temporal de eventos recebidos, não uma alegação de propagação contínua fora da semântica do motor.

A plasticidade será apresentada como alteração de peso e de sinais de aprendizagem disponíveis. Actor e Critic serão apresentados como componentes funcionais com seus estados e sinais reais, sem inventar sinapses ou ligações anatômicas entre módulos de software.

## Trilha de implementação — quatro etapas, sem subetapas

### Etapa 1 — Contratos de observabilidade e anatomia 2D

Formalizar os contratos imutáveis para topologia, populações, estado neural e metadados da sessão. Implementar a primeira cena 2D com layout determinístico, neurônios e sinapses reais, pan, zoom, seleção e inspeção estrutural. Estabelecer testes de fidelidade da topologia e de isolamento entre observador e motor.

**Resultado esperado:** uma rede estática navegável, estruturalmente fiel e maior que a tela. **Estado:** concluída e aceita pelo mantenedor após validação prática no Moto G06 em 2026-12-03; refinamentos de câmera, seleção, culling e desempenho incorporados.

### Etapa 2 — Atividade neural e spikes em tempo real

Integrar snapshots dinâmicos e lotes de spikes com cadência e buffers limitados. Representar disparos, potenciais e atividade sobre a topologia, mantendo a câmera estável e aplicando culling e níveis de detalhe conforme o zoom. Validar o comportamento sob consumidor lento e com a tela em segundo plano/fechada.

**Resultado esperado:** a cena ganha atividade observável sem interferir na simulação. **Estado:** encerrada e aceita como baseline funcional inicial pelo mantenedor em 2026-12-05, após validação prática no Moto G06: atividade agregada animada durante playback, inspeção quantitativa de sinapse e refinamento visual considerado satisfatório. A seleção visual prioriza as 128 sinapses mais ativas da janela e preserva a sinapse inspecionada. Testes exaustivos de todos os níveis de zoom, playback reverso, janelas vazias e execução em segundo plano permanecem como verificações futuras, mas não bloqueiam este encerramento. Ver ADR-0029 e [registro técnico da Etapa 2](implementation/2026-12-03-neural-observatory-stage-2-live-activity.md).

### Etapa 3 — Plasticidade e mudanças causadas pelo aprendizado

Formalizar o registro temporal das mutações reais de peso e dos sinais de elegibilidade disponíveis, com baseline por sessão, proveniência do mecanismo e histórico limitado. Integrar reprodução temporal da evolução dos pesos e comparação A/B entre dois instantes/estados compatíveis da mesma topologia. Evidenciar fortalecimento/enfraquecimento sem confundir delta com polaridade, elegibilidade ou criação/remoção de conexão. O contrato está definido no ADR-0031; implementação pendente.

**Resultado esperado:** mudanças de aprendizagem tornam-se inspecionáveis e distinguíveis da atividade transitória. **Estado:** contrato aprovado no ADR-0031; captura opt-in de baseline, eventos de mutação e amostras limitadas de elegibilidade integrada ao ciclo de gravação temporal, scheduler, domínio e projeção Android. Testes e compilação dessa integração passaram em 2026-12-05. Primeira fatia de UI publicada: reconstrução do peso por cursor, sobreposição das 128 maiores variações desde o baseline, inspeção de peso/delta/mecanismo e elegibilidade separada. Testes de domínio e validação de compilação desta nova fatia ainda pendentes; comparação A/B e validação manual no Moto G06 continuam pendentes.

### Etapa 4 — Actor, Critic e integração cognitivo-sensorimotora

Integrar os estados e sinais reais do Actor, Critic e dos componentes sensorimotores. Mostrar seleção de ação, avaliação/erro TD e relações temporais com estímulos, populações neurais e comportamento, somente quando sustentadas por dados observáveis. Consolidar a tela como ferramenta de investigação do funcionamento integrado da Sphere.

**Resultado esperado:** uma visão integrada do processamento neural e dos mecanismos de decisão e avaliação.

## Visão futura

Após as quatro etapas, a arquitetura deverá permitir evoluir a tela sem redesenhar o motor:

- Selecionar um neurônio e acompanhar sua atividade ao longo do tempo.
- Inspecionar sinapses de entrada e saída, pesos e histórico de alterações.
- Reproduzir ou percorrer uma linha do tempo de estímulos e spikes, quando houver registros persistidos adequados.
- Comparar a mesma rede antes e depois de uma experiência de aprendizagem.
- Correlacionar estímulo sensorial, recrutamento de populações, saída do Actor, avaliação do Critic e mudanças sinápticas.
- Criar modos de visualização por população, polaridade, atividade, peso e sinal de plasticidade.
- Exportar evidências visuais e métricas para relatórios experimentais.

Esses itens são direção futura e não fazem parte de uma promessa de entrega imediata. A implementação deverá primeiro produzir os dados necessários de forma confiável.

## Gates de validação

A evolução entre etapas exige evidência, não apenas compilação. Os gates gerais são: testes unitários dos contratos e transformações; teste de não interferência/determinismo; fidelidade entre topologia da cena e topologia do motor; medição de CPU, GPU, memória, fluidez, consumo e temperatura no Moto G06; e revisão da semântica visual para evitar inferências falsas.

## Fora de escopo nesta fase

- Renderização 3D, OpenGL ou engine gráfica externa.
- Alterar parâmetros, pesos, neurônios ou comandos da simulação pela tela de observabilidade.
- Persistir automaticamente todos os spikes ou snapshots completos sem desenho específico de armazenamento.
- Apresentar como biologicamente validada a topologia experimental da Sphere.
- Inferir relações causais a partir de mera correlação visual.

## Registro de decisão

A fase foi aprovada pelo mantenedor em 2026-12-03. A cena será 2D, ampla e navegável por pan/zoom. A trilha está fixada nas quatro etapas acima e deverá ser seguida sem introduzir subetapas na documentação de planejamento. O ADR-0028 registra as decisões arquiteturais e seus critérios de aceitação.
