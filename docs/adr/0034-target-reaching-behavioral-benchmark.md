# ADR-0034 — Benchmark comportamental de alcance de alvo

- Estado: Ambiente, encoder e harness ponta a ponta implementados; validação experimental pendente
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

## Protocolo experimental planejado

A integração neural posterior deverá comparar, com seeds e episódios pareados:

1. Controle sem plasticidade.
2. STDP sem modulação por recompensa.
3. STDP com modulação por recompensa derivada da tarefa.

Treinamento e avaliação serão fases separadas. Durante avaliação, os pesos serão congelados; os episódios de teste não aplicarão recompensa nem atualizarão pesos. Métricas mínimas: taxa de sucesso, distância final, passos até o alvo, distância percorrida, recompensa acumulada e alterações/distribuição de pesos. Relatórios CSV deverão ser gerados automaticamente.

## Critérios de aceitação

- O ambiente calcula recompensa apenas a partir de progresso geométrico e desfecho.
- Alcançar o alvo e timeout são terminais e impedem observações adicionais até reset.
- O codificador distingue esquerda/direita/cima/baixo sem recrutamento cruzado entre canais.
- Recompensa não é injetada como corrente neural.
- A comparação de aprendizagem deve usar episódios pareados e avaliação sem plasticidade.
- Nenhum mecanismo de plasticidade é habilitado no serviço Android de produção.

## Limites e estado

A fundação de domínio, o encoder e o harness ponta a ponta foram adicionados. `TargetReachingBehaviorExperimentTest` compara três condições (controle, STDP sem recompensa e STDP com recompensa) em três seeds e quatro direções. Cada condição treina em quatro episódios e depois exporta os pesos; a avaliação usa uma nova rede sem mecanismos de plasticidade, restaura o snapshot e verifica que os pesos permanecem congelados. Os relatórios CSV registram métricas por episódio e alterações de pesos. A validação Gradle e os resultados quantitativos ainda dependem da execução local. Portanto, esta entrega ainda não demonstra aprendizagem nem melhoria de desempenho.

A próxima implementação deve ser curta e focada: harness determinístico em :core:neural que execute os três modos, gere relatórios automáticos e mantenha pesos congelados durante avaliação. Se a saída motora não produzir comportamento mensurável, registrar o resultado nulo e encerrar a rodada, sem iniciar uma varredura ampla de hiperparâmetros.

## Consequências

- O benchmark tem uma definição geométrica reproduzível, desacoplada do Android.
- A informação de alvo é explícita e não é confundida com a percepção corporal de produção.
- O ambiente pode ser testado independentemente da SNN.
- A fundação pode ser reutilizada por futuros experimentos sem ativar aprendizado no runtime.