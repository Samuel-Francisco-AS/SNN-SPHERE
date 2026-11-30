## Investigação automatizada da saturação — implementada e validada (2026-11-30)

O teste determinístico `SpontaneousRecurrentActivityExperimentTest` em `:core:neural` substitui a transcrição manual do painel Android. Usa 500 neurônios, seed fixa (91104), 4.000 passos por cenário e quatro janelas de 1.000 passos. Compara recorrência + drive de 2 Hz, recorrência + 0.5 Hz, recorrência sem drive (0 Hz) e controle sem conexões recorrentes com drive de 2 Hz.

O mantenedor confirmou `BUILD SUCCESSFUL` no teste focal no Fedora 44 e forneceu o CSV gerado em `build/reports/experiments/spontaneous-recurrent-activity.csv`. Os resultados completos estão em [relatório automatizado](experiments/2026-11-30-spontaneous-recurrent-activity.md).

**Resultado central:** recorrência + 2 Hz levou a taxa populacional média a 326.7025 Hz, com 100% dos neurônios ativos e 98.4% acima de 90% do teto refratário em todas as janelas. O controle sem recorrência e com o mesmo drive ficou em 2.0165 Hz, sem células próximas do teto. Com recorrência + 0.5 Hz, a média foi 0.465 Hz e não houve saturação. Sem drive, partindo do repouso, a rede permaneceu silenciosa.

A evidência aponta para amplificação recorrente muito intensa na configuração de 2 Hz e comportamento não linear entre 0.5 e 2 Hz. Não identifica o mecanismo sináptico exato nem localiza o limiar. O silêncio em 0 Hz não testa resposta a uma perturbação inicial; o controle desconectado não é topologicamente equivalente. Não foram alterados parâmetros do runtime Android, corrente sensorial de 32 nA, decoder ou política motora.

**Próxima investigação:** varrer valores intermediários de drive com controles desconectados pareados e testar um pulso externo breve seguido de drive zero para medir persistência/decadência da atividade. A investigação continua no core automatizado, sem exigir transcrição manual do dispositivo. ADR-0021 registra decisão, validação e limites.


## Segunda investigação automatizada — limiar e persistência (implementada; validação pendente)

Adicionado o teste `RecurrentThresholdAndPersistenceExperimentTest` em `:core:neural`, sem alterar o runtime Android.

**Varredura de drive:** 0.5, 0.75, 1.0, 1.25, 1.5, 1.75 e 2.0 Hz por neurônio, cada nível comparando a mesma seed e parâmetros numa rede recorrente (p=0.08) e num controle sem sinapses recorrentes (p=0). Cada cenário tem três janelas de 1.000 passos.

**Persistência após perturbação:** compara redes com drive espontâneo desligado, aplicando um pulso de 32 nA por um passo a 100 neurônios excitatórios (25% da população excitatória), seguido por 3 segundos sem drive. Acompanha a atividade em 12 janelas de 250 passos. O controle desconectado deve cessar os disparos depois da janela inicial; a rede recorrente não tem resultado presumido.

A varredura escreve `build/reports/experiments/recurrent-drive-threshold-sweep.csv` e o protocolo de pulso escreve `build/reports/experiments/recurrent-pulse-persistence.csv`, em arquivos separados para evitar sobrescrita ao executar ambos os testes na mesma tarefa Gradle. Métricas incluem spikes totais e por classe, taxas populacional/excitatória/inibitória, fração ativa, fração próxima do teto e máxima taxa individual. ADR-0022 documenta protocolo e limitações.

**Validação pendente:** executar o teste focal no Fedora 44, inspecionar o CSV e depois executar os testes core, suíte completa e `assembleDebug`. O experimento não altera parâmetros do aplicativo, corrente sensorial, decoder ou política motora.
