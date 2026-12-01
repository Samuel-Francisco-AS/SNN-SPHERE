# ADR-0038 — Auditoria mecanística de STDP e modulação por recompensa

- **Estado:** Auditoria focal executada e aprovada; regras matemáticas confirmadas
- **Data:** 2026-12-01

## Contexto

O experimento Target Reaching com aprendizagem (ADR-0037) mostrou que STDP_ONLY e STDP_REWARD perderam a saída motora, enquanto o controle sem plasticidade manteve 7/24 sucessos. Aproximadamente 50,9% e 51,3% das sinapses excitatórias foram alteradas, respectivamente, com delta médio próximo de −0,125 nA. A recompensa não produziu benefício comportamental mensurável.

Esse resultado não localiza a causa. É necessário verificar a matemática da implementação em um circuito mínimo e medir a escala efetiva de cada fator antes de reintroduzir mecanismos na tarefa.

## Inspeção do código existente

### STDP

A implementação é STDP pair-based aditiva e all-to-all por rastros exponenciais:
- chegada pré-sináptica: depressão −A− × trace pós;
- spike pós-sináptico: potenciação +A+ × trace pré;
- os rastros são decaídos antes da integração e eventos do tick atual são registrados depois de avaliar os pares anteriores;
- pares simultâneos são neutros;
- a comparação temporal usa a chegada na sinapse, respeitando delaySteps;
- somente sinapses excitatórias são alteradas; limites de peso são aplicados.

Os defaults são A+ = 0,01 nA, A− = 0,012 nA e tau+ = tau− = 20 ms. Portanto, a amplitude anti-causal é 20% maior que a causal. Isso é uma assimetria depressiva explícita na configuração, não um erro algébrico demonstrado. Sob atividade com muitos pares anti-causais, a regra all-to-all pode acumular depressão; a intensidade real depende das estatísticas de disparo e não pode ser inferida apenas da razão A−/A+.

### Modulação por recompensa

A elegibilidade é um mecanismo de três fatores separado dos rastros STDP:
- pré antes de pós acumula elegibilidade positiva;
- pós antes da chegada pré acumula elegibilidade negativa;
- a elegibilidade decai exponencialmente e é limitada;
- applyReward atualiza o peso por learningRate × reward × eligibility, limitado por alteração máxima e limites de peso;
- a regra também é restrita a sinapses excitatórias.

**Distinção semântica importante:** a implementação atual não modula o termo STDP nem altera A+/A−. STDP e recompensa são dois atualizadores independentes e aditivos sobre o mesmo peso. Assim, o nome experimental STDP_REWARD descreve coativação de dois mecanismos, não uma STDP clássica cujo ganho é multiplicado pela recompensa.

No benchmark Target Reaching, a recompensa é aplicada a cada passo e deriva do progresso incremental de distância. Um sinal de progresso da ordem de 1e-4, com learningRateNanoAmps = 0,01 e elegibilidade próxima de 1, produz alteração de aproximadamente 1e-6 nA por aplicação. Isso é cerca de quatro ordens de magnitude menor que um evento causal STDP típico de ~0,01 nA. É uma calibração matemática ilustrativa; a contribuição total depende da sequência de sinais e da elegibilidade real. O CSV anterior não registrou os resultados individuais de cada chamada applyReward, portanto não permite reconstruir essa contribuição retrospectivamente.

## Intervenção desta auditoria

Adicionar PlasticityMechanismAuditTest, um teste focal determinístico e sem rede Sphere, tarefa ou atuador. O teste cobre:
1. STDP causal, incluindo o delta previsto por A+ exp(−Δt/tau+);
2. STDP anti-causal, incluindo o delta previsto por −A− exp(−Δt/tau−);
3. neutralidade de pares de atraso zero;
4. elegibilidade causal positiva e resposta a recompensa positiva;
5. resposta de sinal oposto a recompensa negativa;
6. escala de uma recompensa pequena de progresso (1e-4);
7. composição aditiva mensurável de STDP e recompensa no mesmo peso.

O teste gera plasticity-mechanism-audit.csv em core/neural/build/reports/experiments/, com elegibilidade, recompensa, delta previsto e delta observado. O número de cenários é fixo e pequeno; não é uma varredura de hiperparâmetros.

## Critérios de aceite

- Os deltas observados devem coincidir com as equações dentro da tolerância numérica do teste.
- A ordem temporal e o atraso sináptico devem determinar o sinal esperado.
- Pares de atraso zero devem permanecer neutros.
- Recompensa positiva/negativa deve alterar o peso no sentido do produto reward × eligibility.
- A magnitude deve escalar linearmente com o valor da recompensa enquanto não houver saturação.
- O teste combinado deve demonstrar e quantificar que os mecanismos atuais são aditivos e independentes.
- Não deve haver alteração de sinapses inibitórias ou do relógio por aplicação de recompensa.

## Decisões e limites

A inspeção estática e a execução focal confirmam que não há inversão de sinal nem erro algébrico nos casos auditados. O CSV gerado pelo mantenedor no Fedora registra sete casos; todos passaram com `BUILD SUCCESSFUL`. Os deltas previstos e observados coincidem com erro absoluto da ordem de 1e-13 nA ou menor (e, em alguns casos, exatamente zero).

Não alterar os defaults, não introduzir normalização, não reescrever a regra e não reexecutar Target Reaching nesta rodada. Primeiro validar o protocolo e discutir uma única alteração causal, caso os resultados confirmem a hipótese de escala. A homeostase não deve ser ativada como compensação automática: ela introduziria um terceiro mecanismo e impediria atribuição causal.

Nenhum mecanismo será habilitado no runtime Android. A auditoria não constitui evidência de aprendizagem comportamental.


## Resultado executado — 2026-12-01

O mantenedor executou:

```bash
./gradlew :core:neural:test \
  --tests dev.snnsphere.neural.PlasticityMechanismAuditTest
```

Resultado: `BUILD SUCCESSFUL`. O relatório `plasticity-mechanism-audit.csv` contém sete casos:

| Caso | Recompensa | Elegibilidade | Delta esperado (nA) | Delta observado (nA) |
| --- | ---: | ---: | ---: | ---: |
| STDP causal | 0 | 0 | +0,00951229424500714 | +0,009512294245007213 |
| STDP anticausal | 0 | 0 | −0,010858049016431514 | −0,010858049016431615 |
| STDP atraso zero | 0 | 0 | 0 | 0 |
| Recompensa causal positiva | +1 | 0,999000499833375 | +0,009990004998333751 | +0,00999000499833369 |
| Recompensa causal negativa | −1 | 0,999000499833375 | −0,009990004998333751 | −0,00999000499833369 |
| Recompensa pequena | 1e-4 | 0,999000499833375 | +9,990004998333753e-7 | +9,990004998794433e-7 |
| STDP + recompensa | +1 | 0,999000499833375 | +0,01950229924334089 | +0,019502299243340904 |

Os valores confirmam quantitativamente:
- A atualização causal e a anticausal seguem as exponenciais configuradas; a magnitude anticausal observada é maior porque A−=0,012 nA e A+=0,01 nA.
- O par de atraso zero é neutro.
- O sinal da recompensa acompanha o produto recompensa × elegibilidade.
- O sinal incremental 1e-4 gera atualização de aproximadamente 1e-6 nA por aplicação, muito menor que uma atualização STDP típica na ordem de 1e-2 nA.
- A condição combinada corresponde à soma das contribuições independentes STDP e recompensa, não a uma regra STDP modulada por recompensa.

As diferenças numéricas residuais são compatíveis com arredondamento de ponto flutuante e estão muito abaixo da tolerância do teste. A auditoria fecha a verificação matemática desses caminhos; ela não prova estabilidade em redes grandes, equilíbrio de longo prazo, adequação biológica, eficácia de crédito temporal nem aprendizagem comportamental.

## Decisão após a auditoria

Fechar esta rodada mecanística sem modificar código de produção, defaults ou parâmetros. Não reexecutar Target Reaching nesta etapa e não iniciar varredura de hiperparâmetros. O resultado anterior de supressão motora continua válido; esta auditoria confirma a matemática local, mas não identifica sozinha a causa dinâmica acumulada em rede. Uma eventual próxima intervenção deve ser proposta como hipótese única, com métrica e teste causal delimitados, antes de alterar a regra ou a escala de recompensa.

STDP, recompensa e homeostase permanecem desativadas no runtime Android. V2 com piso sensorial 1/8 permanece uma baseline experimental sem plasticidade.
