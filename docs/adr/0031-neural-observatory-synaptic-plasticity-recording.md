# ADR-0031 — Registro temporal e comparação da plasticidade sináptica

- **Estado:** Contrato aceito; captura integrada e primeira fatia de playback visual publicada; comparação A/B pendente
- **Data:** 2026-12-05
- **Relacionado:** ADR-0013 (estado sináptico mutável e aprendizagem), ADR-0028 (Neural Observatory 2D), ADR-0030 (estatísticas agregadas por janela)

## Contexto

A Etapa 2 do Neural Observatory estabeleceu gravação temporal limitada, reprodução independente da simulação e inspeção de estatísticas agregadas de correntes. A Etapa 3 precisa tornar observáveis as mudanças reais dos pesos sinápticos e permitir duas leituras complementares da mesma história: reprodução temporal da transformação e comparação entre dois instantes/estados.

O motor já mantém pesos efetivos mutáveis em armazenamento primitivo, expõe `SynapseStateSnapshot` e implementa mecanismos opcionais de STDP, homeostase e modulação por recompensa. Esses mecanismos permanecem opt-in; o runtime Android não deve ser considerado plasticamente ativo apenas porque a observabilidade existe. A elegibilidade é um estado transitório separado do peso consolidado.

O registro atual não contém uma história temporal de pesos. Um snapshot final não permite reconstruir as mudanças intermediárias nem atribuir sua origem com segurança.

## Decisão

### 1. Autoridade e não interferência

1. `SpikingNeuralNetwork` continua sendo o único proprietário dos pesos efetivos e a única autoridade que confirma uma mutação.
2. A observabilidade é somente leitura: não altera pesos, elegibilidade, parâmetros, estímulos, relógio, scheduler, topologia ou comportamento.
3. A captura é opcional e desabilitada quando não há gravação ativa. Nenhuma alocação de evento, callback ou coleção por atualização deve ser introduzida no caminho quente quando a captura estiver desligada.
4. Toda mutação efetiva deve passar por um ponto central de registro, inclusive STDP, homeostase e recompensa. Caminhos que alterem o array diretamente devem ser centralizados ou instrumentados antes da ativação do contrato.
5. O observador nunca atribui uma causa inferida. A origem é registrada pelo mecanismo que realizou a mutação.

### 2. Modelo de dados imutável

O contrato público de gravação deverá conter:

- **Topology/weight baseline:** identificação estável da sinapse, peso efetivo no início da captura, peso estrutural inicial quando disponível e polaridade. O baseline é capturado uma vez por sessão/topologia.
- **SynapticWeightChangeEvent:** `simulationTimeMs`, `tick`, `synapseId`, `previousWeightNanoAmps`, `newWeightNanoAmps`, `deltaNanoAmps` assinado e `mechanism`.
- **PlasticityMechanism:** enumeração fechada inicial `STDP`, `HOMEOSTASIS`, `REWARD_MODULATION`. Um mecanismo futuro exige evolução explícita do contrato; não usar rótulos inferidos.
- **EligibilityWindowSnapshot:** janela temporal, ID da sinapse e elegibilidade assinada observada. É um sinal transitório separado, não um peso e não uma mudança consolidada. Registrar apenas valores relevantes/ativos, com política limitada e explícita.
- **Recording metadata:** versão do esquema, identidade/versão da topologia, início/fim da captura e contadores de descarte por tipo de dado.

Os eventos representam somente mudanças efetivas: se o peso anterior e o novo forem iguais, nenhum evento é emitido. Delta é sempre `new - previous`; sinal positivo significa aumento da magnitude do peso, negativo significa redução. Polaridade excitatória/inibitória permanece metadado independente e não é codificada pelo sinal do delta.

### 3. Captura e ordenação temporal

1. Todos os tempos usam o relógio de simulação em milissegundos e ticks inteiros do motor.
2. Eventos preservam a ordem real de mutação. Eventos no mesmo tick podem existir e sua ordem de emissão deve ser estável.
3. Uma sessão começa com baseline consistente e então captura eventos. Não misturar baseline de uma topologia com eventos de outra.
4. A gravação congelada é autossuficiente para reconstruir o peso em qualquer cursor dentro do intervalo coberto: iniciar do baseline e aplicar eventos da sinapse até o instante solicitado.
5. Seek, playback direto/reverso e velocidade não executam novamente regras de aprendizagem; apenas consultam/reconstroem o estado gravado.
6. A captura iniciada após a rede já ter aprendido usa o peso efetivo corrente como baseline. O peso estrutural inicial pode ser mostrado separadamente, mas não deve ser confundido com o início da gravação.

### 4. Memória limitada e perda explícita

1. Reutilizar o horizonte temporal limitado da gravação atual como padrão inicial, com limites de capacidade configuráveis para eventos de plasticidade e amostras de elegibilidade.
2. A captura de peso usa buffers compactos/primitivos no caminho de mutação; materialização de DTOs ocorre fora do hot path, em fronteiras controladas.
3. Ao atingir capacidade, descartar os registros mais antigos dentro da política rolling-window, incrementando contadores explícitos. Nunca alegar que o histórico está completo quando houve descarte.
4. O snapshot imutável deve informar quantos eventos e amostras foram descartados. Comparações que dependam de um baseline/evento ausente devem ser marcadas como incompletas.
5. Não armazenar snapshots completos da topologia a cada tick.

### 5. Elegibilidade

Elegibilidade é um traço transitório que pode decair sem alterar o peso. Não deve ser desenhada como fortalecimento/enfraquecimento. A primeira versão registra elegibilidade em janelas temporais compactas, apenas para sinapses com valor relevante, respeitando orçamento e descarte explícito. A UI deve indicar ausência de dado quando a configuração/mecanismo não estiver ativo; zero observado não pode ser inventado a partir de ausência de captura.

### 6. Reprodução e comparação

- **Reprodução temporal:** no cursor (t), reconstruir o peso efetivo de cada sinapse a partir do baseline e dos eventos até (t). A visualização representa peso/magnitude e mudanças recentes sem confundir polaridade com direção da mudança.
- **Comparação A/B:** selecionar dois instantes da mesma gravação ou dois baselines compatíveis da mesma topologia. Calcular `delta = weight(B) - weight(A)` por sinapse. Exibir fortalecimento, enfraquecimento e estabilidade, além de resumo quantitativo.
- Comparações entre topologias incompatíveis são recusadas ou explicitamente limitadas a IDs comuns; nunca parear conexões por posição de array.
- Mudança de peso não implica criação/remoção de sinapse nem demonstra, por si só, aprendizagem funcional.

### 7. Semântica visual

- Espessura/opacidade podem codificar magnitude do peso dentro de escalas documentadas e normalizadas por população/tipo, sem saturar a cena.
- Cor/indicador de mudança codifica delta recente ou delta A/B; a polaridade continua com sua codificação própria.
- Indicador transitório de alteração desaparece conforme o cursor se afasta do evento; o peso reconstruído permanece.
- Elegibilidade recebe uma camada/indicador separado.
- A cena deve distinguir: peso estrutural inicial, peso no início da captura, peso atual reconstruído e delta entre estados.
- Não afirmar causalidade comportamental nem aprendizagem útil apenas por observar alteração de peso.

## Consequências

### Positivas

- Histórico de pesos reproduzível e comparável sem reexecutar a simulação.
- Proveniência explícita para STDP, homeostase e recompensa.
- Separação semântica entre peso consolidado, elegibilidade transitória, polaridade e delta.
- Base para relatórios experimentais e comparação antes/depois.

### Custos e riscos

- Instrumentar todas as rotas de mutação sem omissões.
- Consumo de memória proporcional à frequência de mudanças; exige limites e contadores.
- Reconstrução de estado em cursor pode custar caro se houver muitos eventos; a implementação poderá adicionar checkpoints/snapshots periódicos compactos, sem mudar a semântica.
- Identidade/versionamento da topologia é necessário para comparação entre sessões.
- Runtime sem mecanismos de plasticidade habilitados mostrará ausência de alterações, não uma rede aprendendo.

## Plano de implementação

1. Introduzir contrato imutável e acumulador/buffer limitado para baseline, eventos e elegibilidade.
2. Instrumentar centralmente mutações reais e propagar origem explícita dos mecanismos.
3. Integrar captura ao scheduler/TemporalRecording sem alterar a dinâmica.
4. Expor reconstrução por cursor e comparação A/B no domínio.
5. Integrar a UI: peso atual, histórico temporal, indicador de mudança, elegibilidade e comparação.
6. Validar testes matemáticos, determinismo, descarte, topologia incompatível, não interferência, custo e dispositivo.

## Critérios de aceitação

- Cada mutação real é registrada exatamente uma vez com peso anterior/novo/delta e mecanismo correto.
- Nenhuma mutação sem alteração produz evento.
- Baseline mais eventos reconstrói o peso de qualquer cursor dentro do histórico completo.
- Reprodução reversa e seek não alteram o motor.
- Comparação A/B retorna deltas corretos por ID estável.
- Polaridade, delta e elegibilidade são semanticamente independentes.
- Limites e descartes são explícitos e testados.
- Captura desabilitada não adiciona alocação por mutação nem muda resultados neurais.
- STDP, homeostase e recompensa desabilitados não geram atividade fictícia.
- Testes core/domain, compilação e build Android; validação de desempenho e semântica visual no Moto G06 antes do aceite.

## Fora de escopo

- Habilitar automaticamente STDP, homeostase ou recompensa no runtime.
- Alterar parâmetros de aprendizagem a partir do observatório.
- Inferir sucesso comportamental a partir de alterações de peso.
- Persistência de longo prazo/arquivamento permanente; o primeiro contrato cobre gravação temporal limitada em memória.
- Alteração de topologia, criação ou remoção de sinapses por plasticidade.


## Primeira entrega de core — 2026-12-05

Implementados os contratos de baseline/evento/mecanismo, buffer circular primitivo limitado com descarte explícito, handle opt-in no motor e instrumentação dos caminhos efetivos STDP, homeostase e recompensa. A reconstrução por cursor aplica eventos até o instante solicitado e rejeita descontinuidade da cadeia. Foram adicionados testes para descarte/ordenação, reconstrução e histórico inconsistente.

A captura ainda não está integrada ao `TemporalRecordingBuffer` nem ao scheduler/domain/app; elegibilidade ainda não possui amostragem temporal. Não declarar integração da Etapa 3 concluída. Testes e compilação pendentes de execução no ambiente Fedora do mantenedor.


## Segunda entrega — integração com gravação temporal — 2026-12-05

A captura passou a compartilhar o ciclo de vida do SimulationScheduler e do TemporalRecordingBuffer. O baseline é criado no início da gravação; eventos são retidos no handle durante toda a sessão, inclusive entre pause/resume, e o handle é fechado em Stop, Shutdown ou falha. O buffer temporal publica baseline, eventos e contador de descarte no snapshot. Elegibilidade não nula é materializada em fronteiras de observação, com capacidade limitada independente e contador de descarte.

Os tipos foram projetados no módulo domain e transportados pelo serviço Android. Foi adicionado teste de integração para baseline, mutação por recompensa, elegibilidade e congelamento. Esta entrega ainda aguarda execução dos testes pelo mantenedor e não inclui interface, playback de pesos ou comparação A/B. Não habilita nem altera mecanismos de aprendizagem.



## Primeira fatia de UI — reprodução temporal dos pesos — 2026-12-05

O domínio agora reconstrói o peso no cursor aplicando os eventos retidos ao baseline por ID estável. Cadeias descontínuas são omitidas. Quando houve descarte de qualquer evento no buffer global, a reconstrução de pesos é desabilitada para toda a gravação. Como os IDs descartados não são retidos, não é possível excluir uma sequência perdida que tenha retornado ao peso do baseline.

O Neural Observatory reutiliza o cursor da gravação congelada para apresentar a camada de plasticidade. Até 128 sinapses com maior variação absoluta desde o baseline são destacadas; verde representa aumento e rosa redução, sem reutilizar a codificação de polaridade. A inspeção exibe peso do baseline, peso reconstruído, delta e último mecanismo; elegibilidade permanece separada. A reconstrução/atualização visual foi limitada a 20 Hz.

Testes de domínio foram adicionados para reconstrução temporal, preservação do baseline, mecanismo mais recente, descontinuidade e descarte. Esta entrega aguarda execução local dos testes/build e validação no Moto G06. Comparação A/B entre cursores ainda não foi implementada.
