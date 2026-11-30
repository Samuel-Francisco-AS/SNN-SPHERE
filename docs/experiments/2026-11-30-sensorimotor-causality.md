# Experimento de causalidade sensório-motora — 2026-11-30

## Estado

Protocolo automatizado implementado em `:core:neural`; execução local e resultados pendentes de validação pelo mantenedor.

## Pergunta

A ativação controlada de uma população sensorial espacial altera a atividade das populações motoras em comparação com uma condição sem estímulo, mantendo topologia, perfil, seed e drive espontâneo equivalentes?

## Hipótese testada

A hipótese direcional é que estimular a população sensorial `POSITION_RIGHT` desloca o balanço motor horizontal para valores positivos (mais atividade relativa em RIGHT), enquanto estimular `POSITION_LEFT` desloca esse balanço para valores negativos. O experimento não presume que a hipótese será confirmada.

## Implementação

Teste: `SensorimotorCausalityExperimentTest`.

- 500 neurônios.
- Perfil `COMBINED_DAMPING`.
- 30 seeds independentes (91_201–91_230).
- Drive espontâneo de 2 Hz por neurônio, igual ao default atual do serviço Android.
- Quatro condições pareadas por seed: controle sem estímulo, estímulo em `POSITION_RIGHT`, estímulo em `POSITION_LEFT` e controle sensorial não direcional.
- Mesma construção determinística de topologia, ordenação de IDs sensoriais e seleção de neurônios motores usada pelo serviço Android.
- Aquecimento de 250 passos, janela pré-estímulo de 250 passos e janela pós-estímulo de 250 passos.
- Pulso sensorial de 32 nA por um passo aplicado aos oito neurônios da população alvo.
- Plasticidade STDP, homeostase e modulação por recompensa desativadas, sem alterações de pesos ou parâmetros.
- Todas as condições de uma seed usam redes recém-construídas com a mesma seed, garantindo topologia e sequência de drive espontâneo pareadas até a intervenção.

O controle não direcional ativa oito neurônios sensoriais distribuídos por canais espaciais distintos, com o mesmo número de alvos e corrente do pulso direcional.

## Métricas

Por condição e seed:
- Taxa motora total antes e depois do estímulo.
- Balanço horizontal `RIGHT - LEFT` antes e depois.
- Balanço vertical `DOWN - UP` antes e depois.
- Taxa de disparos sensoriais pós-estímulo.
- Taxa global da rede pós-estímulo.
- Número de alvos e quantos dispararam no passo do pulso.

Contrastes pareados:
- `RIGHT_MINUS_CONTROL`: diferença entre as mudanças do balanço horizontal na condição direita e no controle.
- `LEFT_MINUS_CONTROL`: diferença equivalente para a condição esquerda.
- `RIGHT_MINUS_LEFT`: separação direcional entre os dois estímulos.
- `NON_DIRECTIONAL_MINUS_CONTROL`: alteração da taxa motora total para controle de ativação sensorial não direcional.

O CSV inclui observações por seed/condição e médias dos contrastes com intervalos de confiança aproximados de 95% (t de Student, 29 graus de liberdade; valor crítico 2,045).

## Saída

Após executar o teste:

`core/neural/build/reports/experiments/sensorimotor-causality.csv`

O teste imprime o caminho absoluto, número de seeds e contrastes agregados no console.

## Critérios de interpretação

- Um contraste horizontal positivo para RIGHT e negativo para LEFT, com intervalos de confiança que não cruzem zero, seria evidência inicial compatível com transmissão direcional sensório-motora nesta topologia e protocolo.
- Uma alteração semelhante para os estímulos direcionais e não direcionais sugeriria aumento inespecífico de atividade, não codificação direcional.
- Disparos sensoriais sem mudança motora sugeririam que a entrada alcança a população sensorial, mas não demonstrariam transmissão funcional até a saída motora.
- Ausência de efeito não prova impossibilidade arquitetural; pode refletir intensidade/duração, conectividade aleatória, janelas de medição ou baixa potência estatística.
- O experimento mede associação temporal controlada por intervenção, mas não isola cada sinapse nem demonstra percepção, intenção, aprendizado ou comportamento adaptativo.

## Limitações

- Uma única intensidade e duração de pulso (32 nA, um passo); não é uma curva dose-resposta.
- Uma única dinâmica (COMBINED_DAMPING); BASELINE não é comparada nesta etapa.
- 30 seeds aumentam a robustez frente à topologia aleatória, mas não cobrem todas as configurações possíveis.
- O decoder é representado por seu particionamento round-robin atual; a análise utiliza taxas brutas das quatro populações, sem aplicar o suavizador ou a função tanh.
- O teste não executa o motor físico do habitat nem mede deslocamento da Sphere.
- Os resultados ainda precisam ser executados e inspecionados no Fedora 44 pelo mantenedor.

## Próxima decisão

Usar os resultados para decidir se a próxima investigação deve focar em conectividade sensório-motora, intensidade/codificação dos estímulos, organização do decoder ou robustez entre topologias. Não ativar plasticidade com base apenas neste teste.
