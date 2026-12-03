# Proposta — gravação temporal e reprodução desacoplada no Neural Observatory

**Data:** 2026-12-03  
**Branch:** `feat/neural-observatory-2d`  
**Status:** direção arquitetural aprovada; **próxima prioridade de implementação**, conforme repriorização explícita do mantenedor em 2026-12-03. A dívida de estabilidade de câmera/zoom-out foi adiada e não bloqueia o início deste trabalho.

## Motivação

Durante a validação da Etapa 2, o mantenedor confirmou os halos de spikes no Moto G06 e relatou microengasgadas e oscilação espontânea da câmera em zoom-out. Em 2026-12-03, decidiu manter esses sintomas como dívida técnica e avançar com gravação/reprodução temporal.

O objetivo é gravar aproximadamente dez segundos de atividade neural, pausar a simulação e navegar/reproduzir o registro em velocidades diferentes, futuramente incluindo correntes sinápticas excitatórias e inibitórias.

## Princípio central: dois relógios independentes

A velocidade de reprodução pertence exclusivamente ao observador. Ela não pode alterar:
- delta temporal ou frequência do scheduler;
- tick ou tempo físico/simulado da rede;
- ordem de integração, disparos ou atrasos sinápticos;
- entradas sensoriais, dinâmica motora, Actor, Critic, plasticidade ou pesos.

O registro conserva timestamps/ticks originais. O player apenas escolhe em que ritmo apresenta esses dados. 0,1x significa dez vezes mais lento na tela; não significa desacelerar a SNN. Reprodução reversa e busca temporal também são operações somente de leitura.

## Experiência proposta

1. **Captura limitada:** manter uma janela circular dos últimos ~10 segundos de tempo simulado enquanto a captura estiver habilitada. A duração é configurável futuramente, mas dez segundos é o primeiro alvo.
2. **Congelamento:** ao pausar a simulação, congelar a janela capturada e permitir inspeção sem que a reprodução solicite novos passos ao motor.
3. **Linha do tempo:** mostrar início/fim, tick e tempo simulado; permitir arrastar o cursor, avançar/retroceder e saltar para eventos relevantes.
4. **Velocidade de reprodução:** oferecer 0,1x, 0,25x, 0,5x e 1x inicialmente. A velocidade altera somente o relógio do player. A interface pode interpolar apenas propriedades contínuas quando isso for semanticamente seguro; eventos discretos como spikes e chegadas sinápticas devem manter seus timestamps e não ser inventados.
5. **Modos de inspeção:** atividade por neurônio, spikes, potencial/refratariedade e, quando houver instrumentação real, eventos de corrente nas sinapses.
6. **Comparação:** permitir retornar ao instante anterior/posterior e inspecionar um neurônio ou sinapse ao longo da mesma gravação.

## Modelo de dados e fidelidade

### Estado neural

Cada amostra temporal deve preservar, no mínimo, tick, tempo simulado e os estados de membrana/refratariedade dos neurônios observados. Spikes devem ser eventos discretos com identidade do neurônio e timestamp/tick real, não apenas um booleano acumulado numa janela, se o objetivo for reprodução fiel.

### Eventos sinápticos

A representação de corrente chegando a um neurônio exige instrumentar o ponto real de entrega/aplicação da corrente no motor. Um evento deve carregar, conforme os dados efetivamente disponíveis:
- tick e timestamp de chegada;
- sinapse e neurônios de origem/destino;
- polaridade excitatória/inibitória;
- corrente efetivamente aplicada (unidade explícita);
- peso e atraso observados, se disponíveis naquele ponto.

Não inferir uma chegada simplesmente desenhando uma partícula sempre que o neurônio pré-sináptico dispara: atrasos, estado da sinapse, peso e condições do motor precisam ser respeitados. A animação deve ser uma reprodução visual do evento registrado, não uma nova simulação.

## Arquitetura sugerida

- Separar captura, armazenamento temporário e reprodução em componentes próprios, sem dependência do Compose.
- Capturar no caminho do scheduler com custo previsível e mínimo. Evitar bloquear o passo neural ou executar serialização pesada na thread de integração.
- Usar buffer circular limitado por tempo e/ou orçamento de memória; nunca uma fila ilimitada.
- Considerar amostragem/decimação explícita para estados densos e registro esparso para eventos. Preservar eventos discretos sem coalescê-los silenciosamente.
- Transportar lotes imutáveis para o observador por canal limitado. Definir política explícita de backpressure/perda e contabilizar amostras/eventos descartados.
- O player deve consumir a gravação congelada e ser independente do estado RUNNING/PAUSED do scheduler.
- Não persistir automaticamente arquivos completos em disco na primeira versão. Primeiro validar memória, latência e fidelidade em buffer local; exportação pode ser uma evolução separada.

## Orçamento e desempenho

Dez segundos não definem sozinhos o custo: ele depende da frequência de amostragem, do número de neurônios, da densidade de eventos e do volume de eventos sinápticos. Antes de implementar, medir tamanho por amostra e estimar o pior caso no perfil Sphere-500. Definir orçamento de memória e frequência máxima de captura com base em medições no Moto G06.

A reprodução deve ter cadência visual limitada e independente da taxa de captura. Mudanças de velocidade não podem causar recomposição de toda a anatomia ou reconstrução de índices estruturais. A câmera deve manter seu próprio estado estável, embora a dívida de estabilidade existente não bloqueie o desenvolvimento temporal.

## Testes e critérios de aceitação propostos

- Provar por teste que mudar a velocidade do player não altera ticks, tempo, estado, saídas ou pesos do scheduler.
- Verificar ordem e timestamps ao reproduzir para frente, para trás e ao buscar posições arbitrárias.
- Verificar que spikes e chegadas sinápticas não são duplicados, inventados ou perdidos silenciosamente.
- Testar wrap-around do buffer, pausa, retomada, captura desabilitada e snapshots incompletos.
- Medir custo de captura e reprodução, memória máxima e fluidez no Moto G06 com a rede ativa.
- Verificar que zoom/pan e atividade temporal não compartilham estado mutável nem introduzem oscilação adicional da câmera.

## Sequenciamento de implementação

1. Definir contratos temporais e instrumentação observacional de spikes/estados neurais com tick e timestamp reais.
2. Medir tamanho por amostra e custo de captura; estabelecer orçamento de memória para Sphere-500/Moto G06.
3. Implementar buffer temporal limitado de aproximadamente dez segundos e congelamento do registro.
4. Implementar linha do tempo, busca para frente/para trás e player com velocidades desacopladas.
5. Instrumentar chegadas de corrente sináptica excitatória/inibitória no ponto real de aplicação e adicionar a camada visual.
6. Validar fidelidade, custo, memória e não interferência no dispositivo.

A investigação do tremor da câmera e das microengasgadas permanece como dívida técnica separada, documentada em `docs/implementation/2026-12-03-neural-observatory-stage-2-device-instability.md`.

## Decisões ainda abertas

- Frequência de amostragem de estado neural e política final de retenção de eventos, a calibrar com medições.
- Orçamento de memória no Moto G06.
- Se a gravação congelada será apenas em memória ou poderá ser exportada.
- Quais grandezas de corrente o motor consegue expor sem alterar o caminho crítico.

**Decisão inicial de implementação (2026-12-03):** captura rolling automática durante RUNNING, congelada em PAUSED/STOPPED; sem botão de iniciar/parar na primeira versão. O primeiro buffer usa janela temporal de 10.000 ms, amostragem de estado em intervalo-alvo de 20 ms, limite de 512 snapshots (cobertura aproximada de 10,24 s nessa cadência) e limite de 50.000 spikes, com contadores explícitos de descarte por capacidade. A cópia imutável do histórico é feita sob demanda, não em cada janela do scheduler. Esses limites são provisórios e ainda precisam de validação de memória/desempenho no Moto G06.

## Estado

O mantenedor aprovou a direção arquitetural e, em 2026-12-03, definiu esta proposta como próxima prioridade de implementação. O núcleo temporal e a primeira integração visual já foram publicados: buffer rolling limitado, amostras `NetworkSnapshot`, preservação dos `SpikeEvent` com ticks/timestamps originais, congelamento no pause/stop, DTO temporal no domínio, relógio independente e controles visuais de busca/reprodução/reverso/velocidade. O scheduler ancora a gravação no estado basal do tick 0. O serviço apenas marca captura ativa em start/resume; em pause/stop/falha, projeta o histórico para o DTO em `Dispatchers.Default`, evitando cópia no caminho de cada frame e bloqueio da thread chamadora. A tela reproduz eventos de spike pelos timestamps originais e mantém o último estado amostrado até a amostra seguinte; não há interpolação de potencial nem instrumentação de chegadas sinápticas. Compilação, testes locais e validação no Moto G06 desta integração permanecem pendentes.

A dívida de estabilidade da câmera/zoom-out foi explicitamente adiada. A aprovação não altera o plano fixo de quatro etapas nem declara a Etapa 2 concluída. A implementação temporal ainda depende de testes Gradle e validação de memória/desempenho no Moto G06.
