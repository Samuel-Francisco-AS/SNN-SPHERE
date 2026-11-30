# Auditoria estrutural dos alvos sensoriais — 2026-11-30

## Objetivo

Esta é a segunda e última rodada de reconhecimento estrutural da integração sensório-motora atual. O teste complementa a auditoria estrutural geral e a bateria causal pareada, sem alterar topologia, parâmetros, código de execução do aplicativo ou estado de plasticidade.

A auditoria responde a quatro perguntas:

1. Qual é a composição excitatória/inibitória dos neurônios efetivamente recrutados pelo encoder espacial, considerando os prefixos de 1 a 8 neurônios por canal?
2. Qual é a conectividade direta excitatória/inibitória desses alvos para cada população motora?
3. Quais populações aparecem como primeiro intermediário em caminhos dirigidos de dois e três saltos até neurônios motores?
4. Como a distribuição de graus de entrada excitatórios/inibitórios varia entre os neurônios de cada população motora e entre as sementes?

## Reprodução

Na branch `feat/neural-plasticity-learning`:

```bash
./gradlew :core:neural:test --tests dev.snnsphere.neural.SensorimotorTargetStructuralAuditTest
```

O teste usa as mesmas 30 sementes (91201–91230), a rede de 500 neurônios e o perfil `COMBINED_DAMPING` usados na investigação causal. A geração é determinística por semente e não avança a simulação: inspeciona apenas a topologia imutável produzida pela fábrica.

## Coortes instrumentadas

- `ENCODER_<CANAL>_PREFIX_<N>`: para cada um dos 12 canais espaciais, mede os primeiros N neurônios da população, para N de 1 a 8. Isso reproduz a regra de recrutamento por prefixo de `SpatialPerceptionEncoder`.
- `POSITION_LEFT`: os oito neurônios do primeiro canal, conforme o experimento causal.
- `POSITION_RIGHT`: os oito neurônios do segundo canal, conforme o experimento causal.
- `NON_DIRECTIONAL_EXACT_INDEX_STRIDE_12`: os oito alvos exatos selecionados pelo protocolo causal, nos índices `0, 12, 24, 36, 48, 60, 72, 84` da lista sensorial ordenada.

**Correção importante de interpretação:** a condição `NON_DIRECTIONAL` não seleciona um neurônio de cada um dos 12 canais. Como os canais são blocos contíguos de oito neurônios, o passo de índice 12 seleciona células dos canais 0, 1, 3, 4, 6, 7, 9 e 10. O CSV de coortes registra essa composição em `target_channel_mix`, além da polaridade exata dos alvos.

## Arquivos CSV gerados

Os três arquivos são escritos em `core/neural/build/reports/experiments/`:

- `sensorimotor-target-structural-audit.csv`: uma linha por semente, coorte e população motora. Registra polaridade dos alvos, mistura de canais, sinapses diretas por tipo, soma de pesos assinados e número de neurônios motores alcançáveis em um salto.
- `sensorimotor-target-path-audit.csv`: endpoints motores únicos alcançáveis em exatamente dois ou três saltos, agrupados pela população do primeiro neurônio intermediário. Um endpoint pode aparecer em mais de uma categoria quando há caminhos distintos.
- `sensorimotor-motor-input-asymmetry.csv`: distribuição, por semente e população motora, dos graus de entrada excitatórios, inibitórios e totais, além da soma de pesos assinados por neurônio.

## Limites de interpretação

- Contagem de sinapses e soma de pesos assinados são propriedades estruturais. Não representam corrente efetivamente entregue durante a simulação.
- A soma assinada supõe, apenas como referência estrutural, que todos os alvos relevantes disparem; não considera atividade pré-sináptica, atraso, decaimento, estado de membrana ou coincidência temporal.
- Alcance em dois ou três saltos não demonstra transmissão funcional, preservação de identidade sensorial ou influência causal sobre o decoder.
- Os endpoints de caminhos por população intermediária podem se sobrepor; as categorias não devem ser somadas como se fossem conjuntos disjuntos.
- As 30 sementes são unidades independentes de replicação da topologia. Neurônios, sinapses, canais e populações dentro de uma mesma semente são medidas aninhadas, não réplicas independentes.
- A auditoria não ativa STDP, homeostase ou modulação por recompensa e não modifica a configuração Android.

## Próxima etapa após esta auditoria

Depois de executar e consolidar estes resultados junto às evidências anteriores, a investigação exploratória será encerrada. A etapa seguinte será uma análise integrada orientada a implementação: selecionar mudanças práticas e mínimas no aplicativo, explicitar os mecanismos que cada mudança pretende corrigir e validar o resultado com testes automatizados e observação no dispositivo. Não se presume de antemão que uma nova camada associativa, mudança de decoder ou ajuste de pesos seja necessária; a decisão deve decorrer do conjunto das evidências.
