# ADR-0049 — Instrumentação observacional da corrente sináptica aplicada

- Estado: Aceito para implementação incremental
- Data: 2026-12-03

## Contexto

O Neural Observatory já grava amostras do estado neuronal e eventos de spike, e permite reprodução temporal independente do scheduler. Ainda não registra a corrente que atravessa cada sinapse.

O motor é current-based. Em `SpikingNeuralNetwork.advanceStep()`, `deliverArrivalsForCurrentTick()` acumula o peso assinado no buffer da sinapse. Durante a integração, cada neurônio soma os valores atuais de suas sinapses de entrada. Só depois de todos os neurônios serem integrados, `decaySynapticCurrents()` aplica o decaimento exponencial.

Um spike pré-sináptico, isoladamente, não prova que uma corrente foi aplicada naquele tick: há atraso configurável, a chegada ocorre em tick específico e o valor aplicado pode incluir corrente residual decaída de chegadas anteriores.

## Decisão

1. Instrumentar o valor assinado realmente lido e somado para cada sinapse no loop de integração do neurônio pós-sináptico.
2. Capturar somente contribuições não nulas, com tick e tempo simulados do passo de integração.
3. Cada evento preserva ID da sinapse, IDs de origem/destino, polaridade, corrente aplicada em nA, peso vigente em nA e atraso em passos.
4. A instrumentação será opcional e não poderá modificar valores, ordem de soma, atraso, decaimento, ticks, spikes, plasticidade ou scheduler.
5. A captura será limitada por capacidade e horizonte temporal; qualquer descarte será exposto por contador explícito. A retenção de corrente não poderá descartar ou coalescer spikes.
6. O domínio exporá projeções imutáveis sem vazar tipos internos do motor.
7. A reprodução temporal consultará os eventos originais até o cursor e exibirá o último valor aplicado por sinapse. Não haverá interpolação nem eventos sintéticos.
8. A visualização inicial mostrará corrente em arestas individuais na escala de detalhe, com sinal/polaridade e intensidade derivados do valor aplicado. Visão geral agregada será uma etapa separada, condicionada a semântica clara e custo medido.

## Alternativas consideradas

- Inferir corrente a partir de spikes pré-sinápticos: rejeitada, pois ignora atraso, corrente residual e aplicação real.
- Expor apenas peso sináptico: rejeitada, pois peso é parâmetro da conexão, não a corrente instantânea efetivamente aplicada.
- Capturar apenas no momento da chegada: rejeitada como representação completa, pois a corrente persiste e decai, sendo somada ao neurônio em passos posteriores.
- Publicar snapshots completos da rede a cada tick: rejeitada por custo e alocação desnecessários.

## Consequências

- O caminho quente terá um branch opcional para observação; quando desabilitado, não deverá criar eventos nem coleções.
- Quando habilitado, o volume poderá ser alto: um evento por contribuição sináptica não nula e por tick. Limites, descarte e custo deverão ser medidos no Moto G06 antes de ampliar a visualização.
- O buffer terá contador independente de eventos de corrente descartados.
- Testes deverão provar correspondência entre valor registrado e corrente realmente somada, preservação da dinâmica com observador ligado/desligado, atraso, sinal, decaimento e limites de retenção.
- A instrumentação não implica alteração no modelo current-based nem afirmação de realismo biofísico adicional.
