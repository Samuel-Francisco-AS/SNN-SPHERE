# ADR-0034 — Benchmark comportamental de alcance de alvo

- Estado: Executado e analisado; resultado comportamental negativo
- Data: 2026-11-30

## Contexto

As etapas anteriores demonstraram atividade sensorial e associativa, dependência causal da projeção associativo→motor, alterações sinápticas por STDP e aplicação serializada de recompensa. Ainda não existe evidência de aprendizagem comportamental.

A próxima avaliação precisa fechar o ciclo ambiente→percepção→rede→ação→ambiente e derivar recompensa exclusivamente do resultado da tarefa. A infraestrutura atual fornece SphereMotor, NeuralMotorDecoder, SpatialPerceptionEncoder, SPHERE_SENSORIMOTOR_V1, STDP e modulação por elegibilidade.

A inspeção do encoder de produção revelou uma lacuna: ele representa posição corporal relativa ao centro do habitat, velocidade e proximidade das bordas, mas não representa a posição relativa de um alvo arbitrário. Alimentar o encoder de produção sem corrigir essa lacuna faria a tarefa parecer observável quando não é.

## Decisão

Adotar o benchmark headless Target Reaching: a Sphere começa fora da região-alvo, recebe informação direcional relativa ao alvo, move-se por SphereMotor e encerra o episódio ao entrar no raio do alvo ou atingir o limite de passos.

A primeira entrega implementa a fundação independente de plataforma em :core:domain:

- HabitatPoint: coordenadas normalizadas e validadas.
- TargetReachingTask: estado de episódio, distância euclidiana, progresso, sucesso e timeout.
- TargetReachingStep: resultado de uma transição, incluindo recompensa de progresso e recompensa terminal.
- TargetReachingTaskConfig: raio, limite de passos, escala de progresso, bônus de sucesso, penalidade de timeout e margem do habitat.
- TargetDirectionEncoder: codificador específico do benchmark que representa o deslocamento alvo−Sphere em quatro canais direcionais.

O codificador de alvo utiliza os quatro primeiros grupos de oito neurônios sensoriais já reservados no layout Sphere-500. Esse mapeamento é exclusivo do benchmark; não altera SpatialPerceptionEncoder, layout, topologia nem runtime Android. O encoder preserva pulse-density/error diffusion e rotação circular dos neurônios recrutados.

A recompensa de progresso é proporcional à redução da distância euclidiana entre observações consecutivas, normalizada e limitada. A recompensa terminal é positiva ao alcançar o alvo e negativa ao esgotar o tempo. O ambiente não lê spikes, pesos ou estado interno da rede, e não escolhe comandos motores.

## Protocolo experimental executado

O harness `TargetReachingBehaviorExperimentTest` comparou, com três seeds pareadas e quatro direções cardinais:

1. Controle sem plasticidade.
2. STDP sem modulação por recompensa.
3. STDP com modulação por recompensa derivada da tarefa.

Treinamento e avaliação foram fases separadas. Cada condição executou quatro episódios de treino; os pesos foram exportados e restaurados em uma nova rede sem plasticidade para quatro episódios de avaliação. O teste verificou que os pesos não mudaram durante avaliação. Foram gerados `target-reaching-episodes.csv` (72 episódios) e `target-reaching-weights.csv` (18 agregados por seed, condição e polaridade). O mantenedor confirmou `BUILD SUCCESSFUL` no teste focal em 2026-12-01.

## Critérios de aceitação

- O ambiente calcula recompensa apenas a partir de progresso geométrico e desfecho.
- Alcançar o alvo e timeout são terminais e impedem observações adicionais até reset.
- O codificador distingue esquerda/direita/cima/baixo sem recrutamento cruzado entre canais.
- Recompensa não é injetada como corrente neural.
- A comparação de aprendizagem deve usar episódios pareados e avaliação sem plasticidade.
- Nenhum mecanismo de plasticidade é habilitado no serviço Android de produção.

## Limites e estado

O harness foi executado com sucesso e os CSVs foram versionados em `docs/experiments/data/target-reaching/`. Resultado agregado:

| Fase | Condição | Sucessos | Distância final média | Percurso médio |
| --- | --- | ---: | ---: | ---: |
| Treino | Controle | 0/12 | 0,50110 | 0,01333 |
| Treino | STDP | 0/12 | 0,50024 | 0,00582 |
| Treino | STDP + recompensa | 0/12 | 0,50054 | 0,00588 |
| Avaliação | Controle | 0/12 | 0,50110 | 0,01333 |
| Avaliação | STDP | 0/12 | 0,49963 | 0,00466 |
| Avaliação | STDP + recompensa | 0/12 | 0,49970 | 0,00432 |

A distância inicial de todos os episódios era 0,5. Todos os 72 episódios atingiram o limite de 2.000 passos; nenhum alcançou o alvo. As distâncias finais permaneceram essencialmente iguais às iniciais e os percursos foram muito pequenos. A recompensa acumulada média na avaliação foi −0,25155 (controle), −0,24948 (STDP) e −0,24958 (STDP + recompensa), compatível com timeout em todos os episódios e progresso geométrico desprezível.

A STDP modificou em média 99,96% das sinapses excitatórias, com variação média de peso −0,04401 nA; STDP + recompensa modificou 100%, com variação média −0,03918 nA. Sinapses inibitórias não mudaram e o controle preservou os pesos. A modulação por recompensa reduziu modestamente a depressão média, mas isso não produziu benefício comportamental. Portanto, houve plasticidade sináptica, mas não aprendizagem funcional demonstrada.

A saída motora foi insuficiente para a tarefa. O resultado é coerente com evidências anteriores: a topologia atual não preserva uma associação direcional explícita entre canais sensoriais e populações motoras, e o fan-out associativo para as quatro saídas é estruturalmente equilibrado. Essa coerência sugere um gargalo arquitetural, mas os CSVs não isolam causalmente topologia, ganho do decoder e dinâmica neural; não atribuímos o resultado a um único parâmetro.

**Decisão:** encerrar esta rodada como resultado nulo. Não iniciar varredura de hiperparâmetros nem ativar plasticidade no runtime Android. Uma eventual continuação deve começar por uma proposta arquitetural delimitada para preservar informação direcional até as saídas motoras, acompanhada de uma verificação independente da faixa dinâmica do decoder. Só depois faria sentido repetir um benchmark comportamental.

## Consequências

- O benchmark tem uma definição geométrica reproduzível, desacoplada do Android.
- A informação de alvo é explícita e não é confundida com a percepção corporal de produção.
- O ambiente pode ser testado independentemente da SNN.
- A fundação pode ser reutilizada por futuros experimentos sem ativar aprendizado no runtime.