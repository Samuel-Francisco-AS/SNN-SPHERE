# ADR-0023 — Investigação final de estabilização da dinâmica recorrente

- Estado: Aceito — experimento implementado, executado e analisado
- Data: 2026-11-30
- Decisores: mantenedores do SNN-SPHERE

## Contexto

As investigações anteriores demonstraram amplificação recorrente abrupta e atividade autossustentada após um pulso breve, mas o estado persistente medido foi quase totalmente saturado. O mantenedor solicitou uma última bateria automatizada antes de encerrar a fase de experimentação e passar à implementação de soluções. O resultado deve ser consolidado em um único arquivo para reduzir o custo de coleta e envio.

## Decisão

Adicionar `FinalRecurrentDynamicsExperimentTest` em `:core:neural`. O teste executa todos os cenários sequencialmente e grava uma única tabela CSV em:

`core/neural/build/reports/experiments/final-recurrent-dynamics.csv`

A bateria usa 500 neurônios e duas seeds (91106 e 91107), com três protocolos por variante:

1. Drive espontâneo de 0.5 Hz/neuron, três janelas de 1.000 passos.
2. Drive espontâneo de 1.25 Hz/neuron, três janelas de 1.000 passos.
3. Drive zero e um pulso externo de 32 nA por um passo em 25% da população excitatória, seguido por 12 janelas de 250 passos.

Variantes avaliadas:
- baseline: 80% excitatórios, conectividade E/I de 0.08, pesos E/I de 1.5 nA, decaimento de 5 ms e atraso de um passo;
- fração excitatória reduzida para 0.7;
- conectividade excitatória reduzida (0.06);
- conectividade inibitória aumentada (0.12);
- peso excitatório reduzido (1.0 nA);
- peso inibitório aumentado (2.0 nA);
- decaimento sináptico mais rápido (3 ms);
- atraso sináptico maior (3 passos);
- combinação de amortecimento: fração E 0.7, conectividade E/I 0.06/0.12, pesos E/I 1.0/2.0 nA, decaimento 3 ms e atraso 2 passos.

Para permitir a comparação controlada, `Network200Factory` agora aceita probabilidades de conexão e magnitudes de peso independentes para fontes excitatórias e inibitórias. Os parâmetros antigos continuam compatíveis: quando os novos argumentos são omitidos, ambos herdam os valores genéricos anteriores.

Cada linha do CSV registra seed, variante, protocolo, parâmetros, janela/ticks, spikes totais e por classe, taxas populacional/E/I, fração ativa, fração próxima do teto refratário, maior taxa individual e contagem de alvos/spikes do pulso inicial.

## Interpretação pretendida

A bateria não presume que alguma variante seja estável. Ela mede como cada alteração desloca atividade e persistência. As duas seeds fornecem uma verificação inicial de sensibilidade à topologia, não uma análise estatística ampla. O protocolo de pulso testa se cada configuração sustenta atividade após uma perturbação, mas não equivale a memória funcional ou aprendizagem.

## Limites

- Apenas duas seeds e um conjunto discreto de parâmetros; os resultados não definem uma solução universal.
- Variar fração excitatória altera também o tamanho absoluto das populações.
- Probabilidades e pesos por classe são independentes, mas a topologia continua sendo aleatória e dirigida.
- O pulso é uma perturbação artificial sincronizada, não um estímulo sensorial calibrado.
- O experimento não mede causalidade sensório-motora, comportamento no Android, desempenho ou validade biológica.
- Não altera parâmetros do runtime Android, corrente sensorial de 32 nA, decoder, política motora ou regras de aprendizagem.
- Nenhuma variante deve ser promovida ao runtime sem analisar o CSV e validar testes/build.

## Validação e resultado

O mantenedor executou no Fedora 44 o teste focal, os testes `:core:domain:test :core:neural:test`, a suíte completa (`123 actionable tasks`) e `assembleDebug`; todos reportaram `BUILD SUCCESSFUL`. O CSV único contém 324 registros, dois seeds balanceados e nenhuma célula ausente. Os 87 ou 100 alvos de cada protocolo de pulso foram ativados conforme a fração excitatória de cada variante.

A baseline sustenta aproximadamente 332.5 Hz após o pulso, com 100% da população ativa e 99.3% próxima do teto refratário. As alterações isoladas reduzem a saturação, mas nenhuma a elimina. A combinação de amortecimento (fração E 0.7, conectividade E/I 0.06/0.12, pesos E/I 1.0/2.0 nA, decaimento 3 ms e atraso 2 passos) apresenta aproximadamente 0.70 Hz na primeira janela pós-pulso e silêncio nas janelas seguintes, em ambas as seeds. É a única variante testada que impede a propagação autossustentada; também reduz as taxas nos protocolos de drive para 0.396 Hz (0.5 Hz de drive) e 0.813 Hz (1.25 Hz de drive).

O relatório detalhado, com médias por variante, evolução temporal, interpretação e limitações, está em [experimento final](../experiments/2026-11-30-final-recurrent-dynamics.md). O resultado seleciona a combinação como candidata para implementação controlada, não como configuração universal ou automaticamente aprovada para o runtime. A rodada ampla de experimentação está encerrada; a próxima fase é implementar e validar a solução candidata, verificando tanto ausência de saturação quanto responsividade útil. Nenhuma configuração do runtime Android foi alterada nesta bateria.


## Encaminhamento após a investigação

A bateria foi concluída e validada pelo mantenedor em 2026-11-30. Sua conclusão foi implementada como perfis explícitos e reversíveis em ADR-0024: `BASELINE` preserva os defaults históricos e `COMBINED_DAMPING` encapsula a combinação candidata. A validação comparativa do perfil e qualquer promoção ao runtime permanecem pendentes; a configuração Android não foi alterada.
