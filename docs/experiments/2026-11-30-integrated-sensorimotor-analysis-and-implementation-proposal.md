# Análise integrada sensório-motora e proposta de implementação — 2026-11-30

## Objetivo e estado

Este documento encerra a etapa de reconhecimento estrutural e causal da integração sensório-motora atual. Consolida os dois inventários topológicos, o experimento causal pareado, a bateria de dinâmica recorrente, a observação no Android e a inspeção dos componentes de encoder e decoder.

As mudanças abaixo são propostas de implementação, não uma decisão arquitetural já aplicada. Nenhum código de execução, parâmetro da rede ou estado de plasticidade foi alterado por esta análise.

## Síntese dos resultados

### 1. A topologia alcança as saídas, mas a influência sensorial direta tende a ser inibitória

A auditoria dos alvos contém 11.880 registros: 30 sementes × 99 coortes × quatro populações motoras. Nas 1.440 combinações dos 12 canais com prefixo de oito neurônios e população motora, a soma estrutural assinada média foi de −24,31 nA; 72,85% dos registros apresentaram saldo negativo.

Nas coortes causais POSITION_LEFT e POSITION_RIGHT, cada conjunto de oito alvos continha, em média, 5,4 neurônios excitatórios e 2,6 inibitórios. A soma estrutural assinada média por população motora foi:

| Coorte | LEFT | RIGHT | UP | DOWN |
|---|---:|---:|---:|---:|
| POSITION_LEFT | −26,47 nA | −33,70 nA | −32,20 nA | −30,53 nA |
| POSITION_RIGHT | −32,53 nA | −30,60 nA | −30,67 nA | −31,63 nA |

O saldo foi negativo em 73,3% a 86,7% das sementes, conforme o par coorte/população. Os contrastes estruturais pareados RIGHT−LEFT por população tiveram intervalos amplos que incluíram zero; não aparece uma preferência direcional consistente.

Isso é compatível com os parâmetros de COMBINED_DAMPING: probabilidade de conexão inibitória 0,12 contra 0,06 para excitatórias, e peso inibitório 2 nA contra 1 nA. Em expectativa estrutural, um neurônio-fonte inibitório pode exercer quatro vezes a influência de um excitatório. A mistura de polaridades dentro de um canal, portanto, não é neutra.

**Limite:** a soma estrutural assinada não é corrente efetivamente entregue. Ela supõe disparos simultâneos de todos os alvos e ignora atividade pré-sináptica real, atrasos, decaimento e estado de membrana. É uma indicação de risco estrutural, não uma medição fisiológica.

### 2. A alocação sensorial é acidental em relação à polaridade

Network200Factory embaralha a ordem dos neurônios e das polaridades. O serviço e o experimento causal escolhem os primeiros 96 IDs dessa ordem como sensoriais; cada canal recebe blocos consecutivos de oito. Assim, os neurônios recrutados pelo encoder não têm polaridade definida pelo papel sensorial.

O encoder usa take(N): quando a intensidade cresce, recruta prefixos da população. Com apenas um neurônio recrutado, a primeira célula é inibitória em cerca de 30%–43% das sementes, dependendo do canal. Portanto, o mesmo sinal sensorial fraco pode ter efeitos de sinal oposto conforme a topologia sorteada. Essa variabilidade é especialmente problemática para um código que interpreta a quantidade recrutada como intensidade.

A coorte NON_DIRECTIONAL do experimento causal também não seleciona um neurônio de cada um dos 12 canais. Os índices 0, 12, 24, 36, 48, 60, 72 e 84 correspondem a oito canais específicos: POSITION_LEFT, POSITION_RIGHT, POSITION_BOTTOM, VELOCITY_LEFT, VELOCITY_UP, VELOCITY_DOWN, BOUNDARY_RIGHT e BOUNDARY_TOP. O controle não deve ser interpretado como amostragem uniforme de todas as modalidades espaciais.

### 3. A recorrência motora explica boa parte do alcance, mas não constitui um núcleo associativo

A auditoria geral encontrou aproximadamente 48 neurônios motores alcançáveis em um salto e outros 53 por menor caminho de dois saltos, em média, chegando a todos os 101 por população em até dois saltos.

A auditoria final de caminhos confirma por outro ângulo que, quando o primeiro intermediário já pertence a uma população motora, os caminhos exatos de dois saltos alcançam aproximadamente 98–99 dos 101 neurônios motores da população de destino para as coortes posicionais. Quando o primeiro intermediário é outro canal sensorial, os conjuntos alcançam aproximadamente 25–30 neurônios motores.

Em três arestas, muitos agrupamentos chegam a praticamente todos os 101 neurônios. Isso é compatível com a propagação por circuitos motores recorrentes: por exemplo, sensor → neurônio motor → outro neurônio motor. Não é evidência de uma camada associativa dedicada. As categorias de primeiro intermediário podem se sobrepor; seus endpoints não devem ser somados como conjuntos independentes.

### 4. As quatro populações motoras são estruturalmente semelhantes em média

Na auditoria de assimetria, as médias por população ficaram próximas:

- Grau de entrada excitatório: aproximadamente 20,88–20,99.
- Grau de entrada inibitório: aproximadamente 17,90–18,04.
- Grau de entrada total: aproximadamente 38,80–38,96.
- Soma média de pesos assinados por neurônio: aproximadamente −14,82 a −15,15 nA.

A dispersão entre neurônios individuais continua relevante: o desvio-padrão médio da soma assinada por população foi aproximadamente 9,17 nA. Portanto, não há assimetria média clara entre LEFT/RIGHT/UP/DOWN, mas isso não significa que cada neurônio tenha entradas equivalentes.

### 5. O teste causal não detectou transmissão direcional na saída agregada

Com 30 sementes e quatro condições pareadas, os contrastes informados foram:

| Contraste | Média | IC 95% |
|---|---:|---:|
| RIGHT − CONTROL | 0,0079 Hz | [−0,0194; 0,0352] |
| LEFT − CONTROL | 0,0026 Hz | [−0,0213; 0,0266] |
| RIGHT − LEFT | 0,0053 Hz | [−0,0278; 0,0384] |
| NON_DIRECTIONAL − CONTROL | −0,0182 Hz | [−0,0305; −0,0058] |

Os três contrastes direcionais incluem zero. O efeito não direcional é pequeno e nominalmente negativo; como foram examinados quatro contrastes, não deve ser tratado isoladamente como prova de inibição generalizada sem correção de comparações múltiplas. Entre dois e oito dos oito alvos dispararam no passo do pulso, portanto a ausência de resposta direcional não se explica simplesmente por os alvos nunca dispararem.

O experimento usa taxas agregadas das quatro populações. Ele não exclui a possibilidade de informação estar presente em padrões individuais de disparo que a média populacional elimina. Também não mede o deslocamento físico do habitat.

### 6. A codificação de velocidade tem um limiar de quantização incompatível com o movimento observado

SpatialPerceptionEncoder calcula floor(intensidade × 8) por canal. A velocidade observada no dispositivo foi aproximadamente 0,006–0,008 unidades normalizadas por segundo, diante de uma velocidade máxima configurada de 0,42. Isso corresponde a uma intensidade aproximada de 0,014–0,019; multiplicada por oito, permanece abaixo de um neurônio recrutado. O truncamento para inteiro produz zero.

Isso coincide com os diagnósticos: os canais de velocidade permaneceram zerados, enquanto posição e proximidade das bordas foram recrutadas. Perto de x/y = 0,80, os canais de borda direita/inferior chegam à saturação do encoder. Assim, o circuito recebe informação persistente de posição/borda, mas perde justamente a informação de movimento lento que poderia distinguir deslocamento, desaceleração e imobilidade.

### 7. A observação no aparelho não demonstra aprendizagem ou navegação

A Sphere deslocou-se para a região inferior-direita e permaneceu próxima dali. Os diagnósticos mostraram atividade sensorial e taxas motoras muito semelhantes entre as quatro populações, chegando aproximadamente a 332–333 Hz nos registros mais tardios. O motor físico também impõe limites e amortecimento. A observação é compatível com deriva inicial, atividade recorrente e estabilização mecânica na borda; não demonstra reconhecimento de obstáculo, intenção ou aprendizagem.

### 8. O perfil de dinâmica resolve um problema, mas não valida sozinho a integração sensorial

Na bateria de dinâmica, BASELINE saturou após pulsos em ambas as sementes examinadas. COMBINED_DAMPING evitou a saturação sustentada, mas apresentou respostas baixas ao drive espontâneo: aproximadamente 0,396 Hz com drive de 0,5 Hz e 0,813 Hz com drive de 1,25 Hz nos protocolos medidos. É um regime mais estável, porém possivelmente demasiado inibitório para a rota sensorial atual.

O RTF observado no dispositivo, aproximadamente 0,08–0,12, continua sendo uma limitação separada. A otimização de desempenho foi deliberadamente adiada e não deve ser misturada com a primeira correção funcional da arquitetura.

## Diagnóstico integrado

O problema não é ausência de caminhos. É a combinação de:

1. alocação aleatória de polaridade nas populações sensoriais;
2. perfil de recorrência cuja influência inibitória é estruturalmente forte;
3. conectividade global pouco seletiva, com recorrência ampla entre neurônios usados como saída;
4. ausência de uma população associativa explicitamente reservada;
5. decoder que trata todo disparo dos 404 neurônios restantes como atividade motora, sem distinguir polaridade ou papel funcional;
6. perda da informação de velocidade em baixas amplitudes por quantização em oito níveis.

Esses pontos explicam por que a atividade chega aos sensores e se espalha pela rede, mas não produz um contraste motor direcional detectável.

## Proposta de implementação

### Fase 1 — Separar papéis neuronais e definir saídas motoras reais

Introduzir um layout explícito de populações, em vez de inferir papéis pela ordem aleatória do mapa de polaridades.

Uma divisão inicial candidata para 500 neurônios é:

| Papel | Quantidade | Polaridade candidata |
|---|---:|---|
| 12 canais sensoriais × 8 | 96 | excitatória |
| 4 populações de saída × 28 | 112 | excitatória |
| Núcleo associativo | 292 | 142 excitatórios + 150 inibitórios |
| **Total** | **500** | **350 excitatórios + 150 inibitórios** |

Esta é uma alocação de partida para testes, não uma afirmação de que esses números sejam biologicamente ideais. Ela preserva o total de neurônios e a proporção E/I global aproximada do perfil de 500 células, enquanto garante que entradas sensoriais e saídas motoras tenham polaridade e papel conhecidos.

NeuralMotorDecoder deve receber IDs explícitos das quatro populações de saída, não todos os neurônios que não forem sensoriais. Os neurônios inibitórios do núcleo modulam a rede, mas seus disparos não devem, por si só, contar como comando motor positivo.

### Fase 2 — Criar uma rota sensório-associativa-motora

Introduzir um perfil topológico separado do perfil de dinâmica:

- sensoriais → núcleo associativo;
- recorrência local dentro do núcleo associativo;
- núcleo associativo → populações motoras de saída;
- feedback motor limitado para o núcleo associativo, se necessário;
- sem projeção sensorial direta para as saídas motoras na primeira versão;
- sem conectividade recorrente densa entre as quatro populações motoras.

As quatro saídas devem receber conectividade inicial estatisticamente simétrica. Não devemos definir pesos direcionais como POSITION_LEFT → RIGHT ou BOUNDARY_RIGHT → LEFT. A arquitetura organiza o processamento, mas a associação entre experiência sensorial e ação precisa surgir da atividade e da aprendizagem, não de uma política de navegação programada.

### Fase 3 — Corrigir a codificação de baixa intensidade

Substituir o código que apenas retorna um conjunto de IDs recrutados por uma representação que preserve a intensidade contínua de cada canal. Uma opção é modular corrente em faixa limitada; outra é codificar intensidade por frequência temporal de pulsos. O critério indispensável é que velocidades na ordem de 0,006–0,008 não desapareçam por truncamento.

Não elevar simplesmente os 32 nA atuais. A nova codificação deve usar intensidade limitada e ser calibrada junto da dinâmica da rede, sem transformar todos os alvos ativos em pulsos máximos.

### Fase 4 — Validar transmissão antes de ativar plasticidade no Android

Automatizar testes com múltiplas sementes que registrem atividade por neurônio no núcleo associativo e nas saídas motoras. Além das taxas agregadas, usar a resposta multivariada para verificar se diferentes estímulos sensoriais deixam padrões distinguíveis. Um classificador linear offline pode ser usado apenas como instrumento de avaliação, nunca como controlador do movimento.

Critérios de aceite:
- papéis e polaridades de cada população determinísticos;
- conectividade simétrica entre as quatro saídas no início;
- entrada sensorial alcança o núcleo associativo;
- cada saída recebe caminhos pelo núcleo, sem depender da recorrência entre saídas;
- resposta sensorial mensurável sem saturação global;
- padrões de atividade distinguíveis sob validação por sementes;
- nenhum mapeamento direcional de navegação inserido manualmente.

### Fase 5 — Reintroduzir aprendizagem de forma gradual

Manter STDP, homeostase e modulação por recompensa desativadas no primeiro teste Android da nova topologia. Depois de demonstrar transmissão funcional e estabilidade:

1. testar STDP offline em baixa taxa, observando a evolução de pesos e a separação de padrões;
2. avaliar homeostase para manter atividade útil sem apagar associações;
3. integrar modulação por recompensa somente quando existir um sinal intrínseco definido, por exemplo erro de previsão sensorial ou novidade, com semântica documentada.

A existência das implementações de STDP e RewardModulation não é, por si só, justificativa para ativá-las agora. Sem uma rota funcional e um sinal avaliativo confiável, a plasticidade pode consolidar ruído ou assimetrias aleatórias.

## Ordem recomendada

1. Implementar layout de papéis + decoder de saídas explícitas.
2. Implementar topologia com núcleo associativo e projeções equilibradas.
3. Corrigir a codificação contínua de velocidade e intensidade.
4. Executar testes causais automatizados com leitura por neurônio e análise multivariada.
5. Atualizar o Android e observar a nova dinâmica em circuito fechado.
6. Só então iniciar a ativação gradual de plasticidade.
7. Retomar otimização de RTF em uma trilha separada.

## O que evitar nesta etapa

- Não aumentar a corrente sensorial para compensar uma rota mal organizada.
- Não ativar STDP, homeostase e recompensa em conjunto antes de validar a transmissão.
- Não programar respostas de fuga, desvio de borda ou associações espaciais fixas.
- Não interpretar alcance topológico como transmissão funcional.
- Não misturar a correção da arquitetura com uma nova rodada ampla de otimização de desempenho.

## Referências internas

- ADR-0023 — seleção do perfil de dinâmica recorrente.
- ADR-0025 — experimento causal sensório-motor pareado.
- ADR-0018 — decoder neural-motor.
- ADR-0019 — encoder de percepção espacial.
- ADR-0020 — diagnósticos espaciais.
- docs/experiments/2026-11-30-sensorimotor-causality.md
- docs/experiments/2026-11-30-sensorimotor-target-structural-audit.md
- docs/experiments/data/sensorimotor-structural-audit/
- docs/experiments/data/sensorimotor-target-structural-audit/


## Adoção da trilha pelo projeto — 2026-11-30

A trilha recomendada foi adotada pelo mantenedor. A decisão está registrada em [ADR-0026](../adr/0026-explicit-sensorimotor-population-layout.md). A implementação começa pela etapa 1: layout determinístico de papéis/polaridades e decoder limitado a IDs explícitos de saída. A etapa 1 não organiza ainda as projeções para o núcleo associativo; isso permanece na etapa 2. A alteração de layout exige arquivo de persistência versionado para não restaurar pesos de topologias aleatórias anteriores.


## Implementação da etapa 2 — 2026-11-30

A proposta de topologia sensório-associativa-motora foi materializada na branch `feat/neural-plasticity-learning` e registrada em ADR-0027.

A implementação separa `NetworkTopologyProfile` do perfil de dinâmica e aplica `SPHERE_SENSORIMOTOR_V1` ao runtime Sphere 500. A rota é sensorial→associativa, recorrência local associativa e associativa→quatro saídas. O fan-out motor é estratificado por fonte para manter o mesmo número de conexões por fonte em cada saída. Não há mapeamento de modalidades sensoriais para direções motoras, conexões sensoriais diretas para saídas ou recorrência entre populações motoras.

Os pesos consolidados passam a usar arquivos dedicados à nova topologia; os arquivos anteriores são preservados. Testes estruturais foram adicionados, mas sua execução Gradle e a validação no Moto G06 ainda aguardam o mantenedor. Esta implementação não comprova transmissão causal ou separação multivariada de padrões; isso permanece na etapa 4.


## Implementação da etapa 3 — codificação sensorial contínua (2026-11-30)

A quantização por truncamento do encoder foi substituída por densidade temporal de pulsos com acumuladores fracionários independentes para cada canal. O resultado detalhado preserva também a intensidade normalizada original. Assim, uma velocidade de 0,006 com máximo 0,42, antes convertida em zero neurônios recrutados em toda amostra, passa a gerar recrutamento esparso cuja média representa a intensidade ao longo do tempo.

A decisão foi manter a corrente fixa de 32 nA e o contrato atual do scheduler. Uma corrente proporcional por neurônio exigiria uma ampliação distinta da API de estímulos e uma nova calibração; elevar a corrente fixa não resolveria a perda por truncamento. ADR-0028 registra as alternativas e limites.

Foram adicionados testes para baixa velocidade ao longo de 100 amostras, intensidade não quantizada, independência dos acumuladores e reset. Código e documentação foram publicados na branch `feat/neural-plasticity-learning`. O mantenedor confirmou em 2026-11-30 o teste focal `SpatialPerceptionEncoderTest`, os módulos core, `./gradlew test` e `./gradlew assembleDebug`, todos com `BUILD SUCCESSFUL`. A preservação matemática da média não deve ser confundida com transmissão funcional ou resposta comportamental.


## Protocolo da etapa 4 — validação multivariada na topologia adotada (2026-11-30)

Foi publicado `SensorimotorMultivariateExperimentTest`, que usa o encoder real e a topologia Sphere 500 explícita (COMBINED_DAMPING + layout `sphere500()` + topologia `SPHERE_SENSORIMOTOR_V1`). A bateria prevê 12 seeds pareadas e cinco estados: repouso, movimento lento à direita/esquerda (±0,006) e movimento rápido à direita/esquerda (±0,21). Cada cenário usa 250 passos de aquecimento e 400 passos de amostragem de 1 ms; os alvos retornados pelo encoder recebem 32 nA por um passo.

O experimento exporta atividade por neurônio e resumo por população, incluindo sensoriais, associativos E/I, cada saída motora, balanços direcionais e indicadores de saturação. Inclui classificação offline nearest-centroid com leave-one-seed-out para medir separabilidade das cinco condições em cada população (chance 20%). A classificação não controla a Sphere e não é evidência de aprendizagem.

Arquivos: `sensorimotor-multivariate-summary.csv` e `sensorimotor-neuron-activity.csv`. ADR-0029 registra o protocolo. O teste e a análise dos dados ainda aguardam execução pelo mantenedor; não há resultado presumido. A simulação de passo fixo não reproduz a cadência/RTF do Android.
