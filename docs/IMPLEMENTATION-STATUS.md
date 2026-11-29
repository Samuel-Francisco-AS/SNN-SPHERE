# Estado da implementação

**Atualizado:** 2026-11-29  
**Branch:** feat/neural-core-foundation  
**Última revisão deste registro:** implementação de atividade estocástica, estímulos externos e fábrica de rede de 200 neurônios.

## Entregue nesta branch

- Estrutura Gradle inicial para projeto Kotlin/JVM e Version Catalog.
- Módulo isolado :core:neural, sem dependência de Android ou Compose.
- Neurônio LIF com parâmetros validados, snapshots imutáveis e integração exponencial exata para corrente constante durante o passo.
- Sinapses direcionadas excitatórias/inibitórias, peso como magnitude não negativa, atraso inteiro e corrente por conexão com decaimento exponencial.
- Rede de passo fixo com corrente de base, entradas externas imediatas, fila causal de spikes, snapshots e reset.
- Gerador de atividade espontânea com processo de eventos tipo Poisson por neurônio, taxa em Hz, pulso em nA e semente injetável.
- Integração do gerador estocástico ao ciclo da rede. Topologia e atividade usam streams aleatórios separados.
- API de estímulos externos agendados por tick, com conjunto de neurônios-alvo, corrente e duração em passos; estímulos simultâneos somam suas correntes.
- Fábrica Network200Factory: 200 neurônios por padrão, proporção configurável (80% excitatórios/20% inibitórios por padrão), conectividade direcionada aleatória esparsa, sem autoconexões, e sementes reproduzíveis.
- ADRs 0007 e 0008 registram as decisões de atividade espontânea, estímulos e topologia de referência.
- Workflow neural-core.yml alterado para execução exclusivamente manual (workflow_dispatch), evitando disparos automáticos enquanto a cota de GitHub Actions estiver indisponível.

## Parâmetros padrão da rede de referência

| Parâmetro | Valor |
| --- | ---: |
| Neurônios | 200 |
| Excitatórios | 160 (80%) |
| Inibitórios | 40 (20%) |
| Probabilidade de conexão direcionada | 0,08 |
| Passo temporal | 1 ms |
| Taxa de eventos espontâneos por neurônio | 2 Hz |
| Pulso espontâneo | 32 nA |
| Peso sináptico | 1,5 nA |
| Atraso sináptico | 1 passo |
| Decaimento sináptico | 5 ms |

A quantidade de sinapses é determinada pela semente e pela amostragem aleatória; não deve ser presumida como constante. A topologia e a atividade espontânea usam sementes independentes. A fábrica permite substituir os parâmetros.

## Semântica e limites conhecidos

- A probabilidade de pelo menos um evento espontâneo em um passo é p = 1 - exp(-r × Δt), com r em eventos/ms. Cada evento aplica um pulso de corrente de um passo. A taxa é da fonte de entrada, não uma garantia da taxa final de disparos do neurônio.
- O gerador percorre os neurônios na ordem recebida; para reprodutibilidade, manter a ordem de IDs estável.
- reset() limpa neurônios, correntes, entregas e estímulos agendados, mas não reinicia o estado interno do RNG. Para repetir uma sequência desde o início, criar uma nova rede com as mesmas sementes.
- Estímulos agendados usam ticks inteiros e duração em passos; estímulos simultâneos são somados.
- A rede de 200 neurônios é uma topologia aleatória experimental, não um microcircuito biologicamente validado nem uma arquitetura cognitiva.
- O modelo sináptico é current-based simplificado, não uma simulação completa por condutância.
- O motor permanece single-thread confined; scheduler e dispatcher continuam externos.
- A rotina de decaimento ainda percorre todas as sinapses a cada passo. Adequada como primeira implementação, mas precisa de benchmark antes de escalar.

## Validação e testes

- Há 19 testes unitários existentes para LIF, sinapses e propagação/reset da rede.
- Os novos mecanismos de atividade espontânea, estímulos agendados e topologia ainda não têm testes automatizados adicionados.
- Nenhum teste foi executado nesta etapa, por decisão explícita de preservar a cota de GitHub Actions. Não declarar build ou testes como aprovados.
- O workflow está configurado para execução manual somente. A validação automatizada e os novos testes ficam adiados até o ambiente Fedora, conforme combinado.
- Antes de integração, executar build e testes locais no Fedora, adicionar cobertura para sementes, soma de estímulos, duração/agendamento, topologia e invariantes de conectividade, e revisar os resultados.

## Ainda não implementado

- Testes específicos dos novos geradores e da fábrica de 200 neurônios.
- Scheduler contínuo, pause/resume/stop e integração com lifecycle Android.
- Métricas por janela e publicação Flow agregada/backpressure.
- Agrupamento funcional de neurônios (populações sensoriais/processamento/saída); não foi inventado um papel cognitivo para os IDs.
- Aplicativo Android/Compose, esfera 3D e tela de inspeção.
- Persistência e experimentos salvos.
- Benchmarks de desempenho e consumo.

## Próximas etapas

1. No Fedora: configurar JDK/Gradle, compilar e executar os testes existentes; adicionar e executar testes dos recursos novos.
2. Corrigir qualquer falha encontrada antes de expandir o runtime.
3. Medir densidade real da topologia, taxa de spikes, duração do passo e memória.
4. Projetar scheduler contínuo e fluxo de snapshots com controle de pausa/retomada.
5. Só então iniciar integração Android/Compose.
