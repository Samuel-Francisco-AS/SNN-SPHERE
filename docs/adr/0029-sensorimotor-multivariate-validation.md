# ADR-0029 — Validação multivariada da cadeia sensório-associativa-motora

- Estado: Executado; resultados analisados em 2026-11-30
- Data: 2026-11-30
- Implementação: etapa 4 da trilha sensório-motora

## Contexto e protocolo

Os testes estruturais da topologia comprovam famílias de projeção, mas não demonstram transmissão. O experimento avaliou a cadeia usando o encoder de produção e o circuito Sphere-500 efetivamente adotado.

Cada cenário criou uma rede fresca com:
- `NetworkDynamicsProfile.COMBINED_DAMPING`;
- `NetworkPopulationLayout.sphere500()`;
- `NetworkTopologyProfile.SPHERE_SENSORIMOTOR_V1`;
- drive espontâneo de 2 Hz por neurônio;
- passo de 1 ms e corrente sensorial fixa de 32 nA.

Foram usadas 12 seeds pareadas e cinco condições no centro do habitat: repouso, velocidade horizontal lenta ±0,006 e rápida ±0,21. Cada condição teve 250 passos de aquecimento e 400 passos de registro. O encoder de produção forneceu os alvos a cada passo.

## Resultados observados

A taxa sensorial média foi 2,08 Hz em repouso, 3,24 Hz nas duas condições lentas e aproximadamente 15,95 Hz nas duas condições rápidas. O recrutamento médio foi 45 amostras/alvos por janela lenta e 1.600 nas condições rápidas.

A atividade associativa respondeu à intensidade: 1,73 Hz em repouso, 1,75–1,76 Hz em movimento lento e 6,77–6,97 Hz em movimento rápido. Nas duas condições rápidas, as taxas associativas E e I aumentaram em todas as 12 seeds em relação ao repouso. A alteração em movimento lento foi pequena, apesar de consistente.

A classificação nearest-centroid com leave-one-seed-out, em cinco classes e chance nominal de 20%, obteve:
- SENSORY: 100% (60/60);
- ASSOCIATIVE_E: 41,7% (25/60);
- ASSOCIATIVE_I: 40,0% (24/60);
- ASSOCIATIVE: 38,3% (23/60);
- MOTOR_ALL: 30,0% (18/60);
- MOTOR_LEFT: 28,3% (17/60);
- MOTOR_RIGHT: 23,3% (14/60);
- MOTOR_UP e MOTOR_DOWN: 21,7% cada (13/60).

As taxas motoras agregadas não acompanharam o aumento associativo. A taxa individual máxima foi 335 Hz; nenhuma célula alcançou o limiar operacional de saturação de 450 Hz. Isso não exclui concentração de atividade em células individuais.

## Interpretação e decisão

A evidência demonstra codificação sensorial e alteração da atividade associativa, principalmente para estímulos rápidos. Não demonstra uma representação motora direcional útil: os classificadores motores ficaram próximos da chance nominal.

A revisão do gerador topológico explica uma parte importante do resultado. Cada fonte associativa contribui exatamente o mesmo fan-out para LEFT, RIGHT, UP e DOWN. A topologia não codifica uma correspondência direcional; portanto, não se deve esperar uma preferência motora direcional confiável antes de existir assimetria funcional aprendida ou explicitamente projetada. A classificação associativa acima da chance não prova aprendizagem nem política de navegação.

A inspeção do encoder também revelou que a seleção `take(recruited)` sempre usava o prefixo de cada canal: no movimento lento, os pulsos repetidos concentravam-se no primeiro neurônio do canal; na condição rápida, somente os quatro primeiros dos oito neurônios eram selecionados. A correção de distribuição circular foi implementada separadamente nesta rodada e documentada em ADR-0030.

## Limites

- Aproximação de passo fixo de 1 ms; não reproduz RTF ou cadência real do serviço Android.
- O drive espontâneo está presente; disparos dos alvos no passo estimulado não são, isoladamente, prova contrafactual de causalidade.
- Doze seeds e 60 amostras por classificador são uma triagem, não uma caracterização estatística definitiva.
- A separabilidade sensorial confirma sobretudo o primeiro estágio; separabilidade associativa é evidência de alteração da representação, não de comportamento.
- O CSV de atividade por neurônio foi preservado no repositório; a auditoria subsequente gera relatórios compactos de distribuição para facilitar a inspeção automatizada.

## Validação local

O mantenedor confirmou no Fedora:
- teste focal `SensorimotorMultivariateExperimentTest`;
- `:core:domain:test :core:neural:test`;
- `./gradlew test`;
- `./gradlew assembleDebug`.

A primeira execução geral aparentou permanecer por longo período no teste experimental e foi cancelada. As execuções subsequentes dos módulos, suíte geral e build concluíram com `BUILD SUCCESSFUL`; a suíte geral foi concluída em aproximadamente 1m29s na execução reportada. Uma repetição completa também passou.

Nenhum mecanismo de plasticidade foi ativado. A conclusão desta etapa é que o encoder e o núcleo associativo respondem, mas o desenho atual de fan-out motor é deliberadamente simétrico e não fornece uma associação direcional aprendida.
