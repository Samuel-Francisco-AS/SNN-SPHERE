

## Investigação automatizada da saturação — implementação adicionada (2026-11-30)

Para eliminar a transcrição manual do painel Android, foi adicionado o teste determinístico SpontaneousRecurrentActivityExperimentTest em :core:neural. Ele usa 500 neurônios, seed fixa (91.104), 4.000 passos por cenário e quatro janelas de 1.000 passos. Compara:

1. Recorrência + drive espontâneo atual (2 Hz por neurônio).
2. Mesma recorrência + drive reduzido (0,5 Hz).
3. Mesma recorrência sem drive espontâneo (0 Hz).
4. Controle sem conexões recorrentes, mantendo drive espontâneo de 2 Hz.

O CSV é produzido automaticamente em build/reports/experiments/spontaneous-recurrent-activity.csv no diretório de trabalho do projeto Gradle. O output do teste imprime o caminho absoluto e um resumo por cenário. Métricas por janela: spikes totais, excitatórios e inibitórios; taxas populacional/excitatória/inibitória; fração de neurônios ativos; fração com taxa >=90% do teto refratário teórico; maior taxa individual.

O cenário sem drive começa em repouso; portanto, silêncio nesse caso não prova que recorrência não amplifique uma atividade iniciada externamente. O controle sem conexões isola o drive externo, mas não representa topologia pareada equivalente. O experimento não mede causalidade sináptica individual, comportamento no Android ou resposta sensório-motora específica. Nenhum parâmetro do runtime Android, corrente de 32 nA, decoder ou política motora foi alterado.

**Validação pendente:** executar o teste focal, inspecionar o CSV gerado e então rodar testes core, suíte completa e assembleDebug. Nenhum resultado numérico automatizado foi presumido. ADR-0021 registra o desenho e os limites.