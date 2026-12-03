# Incidente — regressão de tempo simulado após instrumentação de correntes

**Data:** 2026-12-03  
**Branch:** `feat/neural-observatory-2d`  
**Estado:** regressão observada no Moto G06; causa provável identificada por inspeção estática; correção e validação pendentes.

## Evidência no dispositivo

Após instalar a integração de correntes sinápticas, Sam observou:

- Antes desta implementação, o indicador de tempo real simulado oscilava aproximadamente entre **0,25x e 0,32x**.
- Após a implementação, caiu para aproximadamente **0,05x a 0,06x**.
- A tela do Neural Observatory mostra 50.000 eventos de corrente retidos e **16.228.523 correntes descartadas**.
- A inspeção visual das correntes não foi satisfatória; a captura mostra o buffer saturado e grande quantidade de descartes.
- Topologia exibida: 500 neurônios e 10.570 sinapses.

A queda representa aproximadamente 76%–84% em relação à faixa anterior, tomando os extremos informados. Não há benchmark instrumentado nem execução A/B controlada nesta evidência.

## Achado no código

Em `SpikingNeuralNetwork.advanceStep()`, dentro do loop de integração de cada neurônio, para cada sinapse de entrada com contribuição não nula:

1. instancia-se um `SynapticCurrentEvent`;
2. chama-se `SynapticCurrentObserver.onCurrentApplied()`;
3. o `TemporalRecordingBuffer` executa o método anotado com `@Synchronized`;
4. valida monotonicidade, remove evento antigo se necessário, atualiza contador e insere na `ArrayDeque`.

O scheduler conecta o buffer como observador durante toda a captura temporal ativa. Portanto, a instrumentação executa trabalho síncrono proporcional ao número de contribuições não nulas em cada tick, diretamente no caminho crítico do motor.

Como a corrente residual pode permanecer não nula por múltiplos ticks, uma mesma sinapse pode gerar eventos repetidos em passos consecutivos. O contador de milhões de descartes é coerente com esse padrão.

**Conclusão técnica provisória:** a instrumentação por evento síncrono é a principal hipótese para a regressão. O vínculo causal ainda precisa ser confirmado por comparação controlada com a captura de corrente desativada e ativada sob condições equivalentes. Custos de projeção e renderização também devem ser isolados, mas não explicam por si só o custo síncrono identificado dentro de `advanceStep()`.

## Decisão de engenharia

Não aumentar o limite de 50.000 como correção: isso ampliaria a memória sem eliminar o custo de produção e sincronização dos eventos.

Não alterar equações, pesos, atrasos, decaimento, ordem causal, estímulos, spikes ou plasticidade.

A observabilidade não deve reduzir materialmente o ritmo do motor. O caminho de simulação precisa deixar de criar e sincronizar um objeto por contribuição sináptica a cada tick.

## Plano de investigação e correção

1. Estabelecer uma comparação A/B no Moto G06, com a mesma topologia e condições de estímulo:
   - A: captura de corrente desativada, mantendo gravação temporal de estados/spikes;
   - B: captura de corrente ativada.
   Registrar faixa do indicador de tempo real simulado e duração de execução.
2. Isolar o custo da instrumentação do custo do player/Canvas, comparando também a simulação sem o Observatório aberto, se viável.
3. Redesenhar a coleta para ser compacta e limitada, sem alocação de objeto e lock por contribuição no loop quente. Avaliar amostragem temporal explícita, armazenamento compacto e/ou captura seletiva; preservar a semântica dos valores efetivamente aplicados e expor qualquer perda de resolução/retensão.
4. Tornar o orçamento de dados coerente com a topologia e com a memória disponível no Moto G06; não mascarar saturação.
5. Executar testes de equivalência da dinâmica com observabilidade ligada/desligada e medir custo/capacidade.
6. Só então reinstalar e validar no Moto G06. Não aceitar a trilha visual nem avançar para outra camada enquanto a regressão de desempenho não for resolvida.

## Estado

- Regressão de desempenho: **observada pelo mantenedor**.
- Saturação e descarte massivo da trilha de corrente: **observados no dispositivo**.
- Causa no callback síncrono do loop de integração: **hipótese fortemente sustentada pela inspeção**, ainda sem A/B.
- Correção: **não implementada**.
- Aceitação da instrumentação visual: **suspensa**.

## Incremento diagnóstico publicado — captura de correntes desativada (2026-12-03)

Foi adicionado `SimulationSchedulerConfig.captureSynapticCurrents` (padrão `true`) para permitir bypass explícito do observador no caminho crítico. A configuração do `NeuralSimulationService` foi temporariamente definida como `false`: o motor continua integrando as mesmas correntes e executando a dinâmica original, mas não instancia `SynapticCurrentEvent` nem chama o buffer por contribuição. A gravação temporal de estados e spikes permanece ativa.

Foi adicionado teste de scheduler que verifica que, com a opção desativada, amostras de estado e spikes continuam sendo gravados, enquanto a lista de correntes permanece vazia e o contador de descarte fica em zero.

**Validação local e no Moto G06 pendente.** Este commit apenas prepara a compilação diagnóstica; não há ainda evidência de recuperação do fator de tempo real. Não considerar a regressão resolvida até Sam comparar a faixa no dispositivo sob condições equivalentes.

## Resultado A/B no Moto G06 — bypass confirma a regressão (2026-12-03)

Sam instalou o APK diagnóstico com `captureSynapticCurrents = false` e informou que o fator de tempo real simulado voltou a oscilar entre **0,25x e 0,30x**. A faixa é compatível com a observação anterior à instrumentação (0,25x–0,32x) e muito superior à faixa com captura ativa (0,05x–0,06x).

**Conclusão:** evidência A/B de dispositivo fortemente confirma que a coleta de eventos de corrente no caminho crítico causou a regressão observada. O teste foi reportado pelo mantenedor; não temos ainda benchmark automatizado nem duração/condições quantitativas controladas. A dinâmica sináptica permaneceu ativa no APK diagnóstico; apenas a observação/registro de eventos foi desativada.

A opção diagnóstica permanece desligada na aplicação. Não reativar captura por evento síncrono. Próxima implementação deve remover alocação e sincronização por contribuição do loop de integração, ter orçamento de dados/resolução explícitos e demonstrar recuperação de desempenho antes de voltar ao dispositivo. A interface atual de correntes permanece sem dados nesse APK e não está aceita.

## Redesenho da instrumentação — amostragem compacta publicado (2026-12-03)

Implementado caminho alternativo para remover alocação/lock por contribuição do loop quente:

- amostragem a cada 20 ticks por padrão (20 ms com passo de 1 ms), configurável no scheduler;
- arrays primitivos pré-alocados no motor para índice da sinapse, corrente aplicada e peso vigente;
- uma chamada em lote após a integração dos neurônios e antes do decaimento;
- buffer limitado a 512 quadros e 50.000 contribuições, com descarte contabilizado por quadro;
- materialização de eventos com IDs e metadados da topologia apenas em `snapshot()`, fora do loop de integração.

A aplicação foi reconfigurada para usar a captura compacta. O bypass continua disponível para comparação. A resolução da trilha passa a ser amostrada, não tick-a-tick. Testes direcionados foram adicionados, mas **execução local, compilação e validação no dispositivo ainda pendentes**. Não considerar regressão resolvida antes de nova medição no Moto G06.

## Revisão de implementação compacta — limites e equivalência (2026-12-03)

A implementação foi refinada para copiar somente a região ativa dos arrays pré-alocados, validar apenas os índices efetivamente preenchidos e podar quadros também quando avança a janela temporal mesmo que não haja uma nova amostra de corrente. Foram adicionados testes para: amostragem nos ticks configurados; retenção limitada por quadros e por número total de contribuições; e igualdade de snapshots neurais entre execução sem observador e execução com amostragem compacta.

Esses testes estão publicados, mas ainda **não foram executados localmente**. A captura compacta está habilitada na aplicação com intervalo de 20 ticks. O desempenho ainda não foi validado com a nova captura ativa no Moto G06.

## Correção de compilação após primeiro pull do amostrador (2026-12-03)

Sam executou os testes direcionados após atualizar a branch e encontrou erro de compilação em `SimulationScheduler.kt`: `TemporalRecordingBuffer` ainda implementava somente o contrato legado `SynapticCurrentObserver`, embora o scheduler o passasse como `SynapticCurrentSampleObserver`. Corrigido em `TemporalRecording.kt`: o buffer agora implementa ambos os contratos e encaminha `onCurrentSample` para o método de retenção compacta. Correção publicada no commit `9634524`.

## Ajuste do teste de amostragem — sincronização com chegada sináptica (2026-12-03)

Na primeira execução local, 13 dos 14 testes direcionados passaram; `compactSamplingCapturesActualAppliedCurrentsAtConfiguredTicks()` falhou porque o fixture usava passo de 1 ms e observava somente seis ticks. Com os parâmetros LIF padrão, o neurônio de origem ainda não havia produzido uma chegada sináptica não nula em nenhum dos ticks amostrados nesse intervalo. Isso era uma insuficiência do cenário de teste, não evidência de falha no caminho de amostragem. O fixture foi alinhado ao cenário já comprovado pelo teste de observação exata: passo de 5 ms, mantendo amostragem a cada dois ticks e verificando os ticks amostrados 2 e 4. Alteração publicada no commit `6ab38a1`.

## Reexecução dos testes direcionados — aprovada (2026-12-03)

Após atualizar a branch até `a457cc0`, Sam executou:

```bash
./gradlew :core:neural:test \
  --tests dev.snnsphere.neural.SynapticCurrentObservationTest \
  --tests dev.snnsphere.neural.TemporalRecordingTest
```

Resultado reportado: **BUILD SUCCESSFUL** em 3 segundos. As suítes direcionadas de observação compacta de correntes e gravação temporal passaram após o ajuste do fixture.

## Compilação integrada do aplicativo — aprovada (2026-12-03)

Após os testes direcionados, Sam executou:

```bash
./gradlew :app:compileDebugKotlin
```

Resultado reportado: **BUILD SUCCESSFUL** em 3 segundos, com 60 tarefas acionáveis (1 executada e 59 atualizadas). Portanto, a integração Kotlin do aplicativo compila com a captura compacta habilitada. Esta verificação não substitui a geração/instalação do APK nem a validação de desempenho e visualização no Moto G06.

**Próximo passo:** gerar o APK de debug e validar no Moto G06, observando (1) se o fator de tempo real permanece próximo da faixa anterior de 0,25x–0,30x com captura compacta ativa e (2) se as amostras reais de corrente aparecem corretamente na reprodução temporal. A resolução permanece a cada 20 ticks por padrão e não deve ser alterada antes dessa validação. A regressão ainda não está considerada resolvida.


## Validação no Moto G06 — desempenho preservado e descarte acumulado (2026-12-03)

Sam compilou o novo APK e testou a captura compacta no Moto G06. Relatou que o desempenho permaneceu no ritmo de tempo simulado anterior, sem queda perceptível. Isso é evidência qualitativa de dispositivo favorável ao redesenho; não foi fornecida uma nova medição numérica do fator de tempo real.

O painel de limites apresentou:

- 0 amostras de estado descartadas;
- 0 spikes descartados;
- 5.193.007 contribuições de corrente descartadas.

Os contadores exibidos são perdas acumuladas, não contagens do conteúdo atualmente retido. O buffer de correntes possui orçamento móvel de 50.000 contribuições e 512 quadros; ao exceder o orçamento, remove quadros antigos e incrementa `droppedSynapticCurrentEvents`. Portanto, um contador alto pode ser esperado durante captura contínua e, isoladamente, não demonstra que o buffer esteja vazio ou que a reprodução falhe.

**Validação ainda incompleta:** não foi informado o total de correntes retidas no cabeçalho da gravação nem se as correntes aparecem ao pausar e percorrer a linha temporal. Próxima verificação no dispositivo: pausar a simulação e conferir o contador de correntes retidas no cabeçalho `GRAVAÇÃO`, depois navegar por amostras recentes e verificar se as contribuições aparecem. Não aumentar os limites antes dessa observação.

**Estado atualizado:** desempenho com captura compacta — qualitativamente preservado no Moto G06; retenção e apresentação visual das correntes — pendentes de confirmação.
