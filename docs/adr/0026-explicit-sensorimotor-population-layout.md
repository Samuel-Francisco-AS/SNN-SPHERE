# ADR-0026 — Layout explícito de populações sensório-motoras

- Estado: Aceito
- Data: 2026-11-30
- Decisores: mantenedores do SNN-SPHERE
- Implementação: etapa 1 concluída e validada em testes/build Fedora; etapa 2 detalhada em ADR-0027

## Contexto

As evidências acumuladas em 2026-11-30 mostram que a rede de 500 neurônios possui ampla alcançabilidade topológica, mas não produz resposta sensório-motora direcional detectável no protocolo causal pareado. A auditoria dos alvos encontrou saldo estrutural excitatório/inibitório negativo em 72,85% das 1.440 combinações entre canais sensoriais e populações motoras. A ordem de IDs e a polaridade eram embaralhadas pela fábrica; o serviço selecionava os primeiros 96 IDs como sensoriais, de modo que a polaridade dos alvos variava entre sementes.

O decoder distribuía todos os neurônios não sensoriais em quatro grupos round-robin, sem saber seus papéis ou polaridades. Isso incluía neurônios inibitórios do restante da rede no readout motor. A codificação sensorial por prefixos também tornava a polaridade das células recrutadas dependente da semente.

A análise estrutural, por si só, não mede corrente efetivamente entregue nem transmissão funcional. Esta decisão corrige a ambiguidade de papéis; não afirma que a integração funcional já esteja resolvida.

## Decisão

Adotar um layout explícito e reproduzível para o runtime Android de 500 neurônios, preservando a fábrica genérica e seu padrão legado:

| Papel | Quantidade | Polaridade |
| --- | ---: | --- |
| Sensoriais (12 canais × 8) | 96 | Excitatória |
| Saída motora LEFT | 28 | Excitatória |
| Saída motora RIGHT | 28 | Excitatória |
| Saída motora UP | 28 | Excitatória |
| Saída motora DOWN | 28 | Excitatória |
| Núcleo associativo | 142 | Excitatória |
| Núcleo associativo | 150 | Inibitória |
| **Total** | **500** | **350 E / 150 I** |

1. Atribuir papéis e polaridades por índice estável de neurônio, não por embaralhamento aleatório. As 96 células sensoriais permanecem ordenadas pelos 12 canais já definidos em `SpatialSensoryChannel`, oito IDs consecutivos por canal.
2. Manter conectividade e atividade estocásticas reprodutíveis por seed. Esta etapa não cria ainda projeções específicas entre sensorial, associativo e motor; a topologia continua sendo a atual até a etapa 2.
3. Substituir o particionamento round-robin do decoder por um contrato explícito contendo listas distintas de IDs LEFT, RIGHT, UP e DOWN. Apenas esses IDs podem contribuir para o comando. Células sensoriais e associativas são ignoradas pelo readout.
4. O serviço Android deve construir encoder e decoder a partir do layout retornado pela fábrica, sem reconstituir papéis pela ordem incidental de um mapa.
5. Versionar o arquivo de persistência por perfil e layout. Pesos aprendidos de topologias aleatórias anteriores não devem ser restaurados no layout novo nem apagados; permanecem preservados nos arquivos antigos.
6. Manter STDP, homeostase e modulação por recompensa desativadas no runtime durante a primeira validação da arquitetura.

## Trilha aprovada

1. **Etapa 1 — papéis explícitos e readout motor tipado:** layout de 500 células, polaridades determinísticas, IDs de saída explícitos e decoder restrito às quatro saídas.
2. **Etapa 2 — topologia sensório-associativa-motora:** implementar projeções e recorrência local do núcleo associativo, com conectividade inicial equilibrada entre as saídas. Não programar associações sensoriais→ações direcionais.
3. **Etapa 3 — codificação sensorial contínua:** evitar que velocidades e intensidades pequenas desapareçam pelo truncamento em oito níveis.
4. **Etapa 4 — validação automatizada:** múltiplas seeds, leitura por neurônio e comparação multivariada de padrões; testes de estabilidade e ausência de saturação.
5. **Etapa 5 — validação Android:** observar o circuito fechado no Moto G06 sem interpretar movimento como aprendizagem por si só.
6. **Etapa 6 — aprendizagem gradual:** avaliar STDP, homeostase e sinal de modulação apenas depois de comprovar transmissão funcional e estabilidade.
7. **Trilha separada — desempenho:** retomar profiling e otimização do RTF sem misturá-los à correção funcional da arquitetura.

## Critérios de aceite da etapa 1

- O layout cobre exatamente 500 IDs, sem duplicidade ou ausência.
- Quantidades por papel e polaridade correspondem à tabela acima.
- As 96 células sensoriais e as 112 células motoras são excitatórias.
- Cada população motora contém exatamente 28 IDs exclusivos.
- O decoder aceita somente as listas explícitas; spikes desconhecidos, sensoriais ou associativos não alteram os comandos.
- A mesma seed e o mesmo layout produzem a mesma atribuição e a mesma topologia.
- Layout e IDs de persistência são versionados para impedir restauração cruzada de pesos incompatíveis.
- Testes focais, testes dos módulos, suíte completa e assembleDebug passam antes da validação no dispositivo.

## Alternativas consideradas

- **Continuar escolhendo os primeiros 96 IDs do mapa embaralhado:** rejeitado; polaridade e papel sensorial mudam entre seeds.
- **Manter o decoder round-robin:** rejeitado; o readout não distingue saídas motoras de outros papéis e pode contar neurônios inibitórios como atividade motora.
- **Aumentar corrente sensorial ou conectividade global:** rejeitado; as evidências não sustentam falta de caminhos e aumento indiscriminado pode amplificar saturação.
- **Programar respostas fixas de afastamento de borda:** rejeitado; mascararia a origem neural do comportamento e contrariaria a meta de associações emergentes.
- **Ativar plasticidade nesta etapa:** rejeitado; ainda não foi demonstrada transmissão sensorial direcional funcional.

## Consequências e limites

- O layout nomeia papéis e fixa polaridades, mas não torna as sinapses seletivas. Até a etapa 2, o gerador ainda conecta a rede conforme seu perfil global.
- O rótulo “núcleo associativo” nesta etapa é uma reserva de papel/população; não implica que já exista circuito associativo funcional.
- O encoder espacial continua usando a representação atual. A correção da quantização de baixa velocidade permanece na etapa 3.
- A alocação 350 E / 150 I acompanha a fração de 70% do perfil `COMBINED_DAMPING`; é uma escolha experimental de engenharia, não uma alegação de proporção biológica ideal.
- A alteração de layout muda a identidade estrutural da rede. O serviço deve usar arquivo de persistência novo e versionado; os arquivos anteriores permanecem intactos, mas não são importados.
- Não se afirma que esta etapa, isoladamente, produzirá movimento direcional ou aprendizagem.


## Registro de implementação — 2026-11-30

A etapa 1 foi publicada na branch `feat/neural-plasticity-learning`:
- `NetworkPopulationLayout.sphere500()` e `NetworkNeuronPopulation` em `:core:neural`;
- overload de `Network200Factory.create(..., populationLayout)`, IDs em ordem estável e agrupamento por papel;
- `MotorNeuronPopulations` e `NeuralMotorDecoder` com quatro listas explícitas;
- integração do serviço Android com encoder sensorial e saídas obtidos do layout;
- caminhos de persistência distintos por perfil e layout versionado;
- testes para composição, unicidade, determinismo, polaridades e exclusão de IDs não motores no readout.

Commits principais: `7b01b290`, `bc81bb02`, `39c6ffc1`, `bd4438bd`, `1f67b8da`, `dcf2a731`; revisão final de comentário de persistência e asserções de ordenação sensorial: `292698a8`, `0ba4baaa`, `2ade8b33`, `cb39f28f`.

**Validação Fedora confirmada pelo mantenedor em 2026-11-30:** testes focais `NetworkPopulationLayoutTest` e `NeuralMotorDecoderTest`, testes core, suíte completa e `assembleDebug` concluídos com `BUILD SUCCESSFUL`. A observação comportamental no Moto G06 com a topologia revisada permanece pendente. A organização de projeções foi deliberadamente separada e registrada em ADR-0027.
