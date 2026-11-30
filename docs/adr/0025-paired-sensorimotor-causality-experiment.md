# ADR-0025 — Experimento pareado de causalidade sensório-motora

- Estado: Protocolo implementado; execução e resultados pendentes
- Data: 2026-11-30
- Decisores: mantenedores do SNN-SPHERE

## Contexto

A integração entre percepção espacial e decoder motor está implementada, mas as observações no Moto G06 ainda não demonstraram que estímulos sensoriais específicos causam alterações direcionais nas populações motoras. O perfil `COMBINED_DAMPING` reduziu a atividade recorrente excessiva, mas a Sphere permaneceu praticamente centralizada e as taxas das quatro populações motoras ficaram próximas.

Ativar STDP, homeostase ou modulação por recompensa antes de demonstrar transmissão sensório-motora criaria o risco de reforçar correlações não funcionais. É necessário um teste controlado no core, repetível e independente de observação manual.

## Decisão

Adicionar `SensorimotorCausalityExperimentTest` em `:core:neural`.

O protocolo compara, em 30 seeds pareadas, quatro condições: ausência de estímulo, pulso na população `POSITION_RIGHT`, pulso na população `POSITION_LEFT` e pulso sensorial não direcional. Todas as redes usam 500 neurônios, perfil `COMBINED_DAMPING`, drive espontâneo de 2 Hz e as mesmas sementes dentro de cada bloco pareado.

O estímulo direcional é um pulso de 32 nA por um passo aplicado aos oito neurônios do canal espacial correspondente. O protocolo mede janelas pré e pós-intervenção e calcula taxas motoras, balanços horizontal/vertical, disparos sensoriais e atividade global. Contrastes pareados são reportados com intervalos de confiança aproximados de 95%.

A saída é um CSV único em `core/neural/build/reports/experiments/sensorimotor-causality.csv`.

## Consequências

- A investigação não exige transcrição manual de amostras do Android.
- Nenhum parâmetro de dinâmica, conectividade, peso, decoder ou corrente de runtime é alterado.
- STDP, homeostase e recompensa permanecem desativados.
- O teste não presume resultado positivo: ausência de efeito é um resultado válido.
- Evidência direcional positiva será considerada inicial e limitada ao perfil, seeds e protocolo testados; não comprova percepção, intenção, aprendizado ou validade biológica.
- Execução Gradle, inspeção do CSV e atualização documental com resultados permanecem pendentes do mantenedor.
