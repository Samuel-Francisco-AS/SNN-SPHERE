# ADR-0025 — Experimento pareado de causalidade sensório-motora

- Estado: Executado e analisado; evidência direcional não detectada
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
- O mantenedor confirmou o teste focal, os testes dos módulos, a suíte Gradle completa (123 tarefas) e `assembleDebug` com `BUILD SUCCESSFUL` em 2026-11-30.


## Resultados e interpretação — 2026-11-30

Com 30 seeds pareadas, os contrastes reportados foram:

| Contraste | Média | IC 95% |
| --- | ---: | ---: |
| RIGHT − CONTROL | 0,0079 Hz | [−0,0194; 0,0352] |
| LEFT − CONTROL | 0,0026 Hz | [−0,0213; 0,0266] |
| RIGHT − LEFT | 0,0053 Hz | [−0,0278; 0,0384] |
| NON_DIRECTIONAL − CONTROL | −0,0182 Hz | [−0,0305; −0,0058] |

Os três contrastes direcionais incluem zero; o protocolo não detectou resposta motora direcional. Entre 2 e 8 dos 8 alvos dispararam no passo do pulso, mostrando que os alvos podiam ser ativados, sem que isso implicasse uma resposta motora detectável. O contraste não direcional é pequeno e nominalmente negativo; como quatro contrastes foram examinados, deve ser tratado com cautela e não como confirmação isolada de supressão generalizada.

O controle `NON_DIRECTIONAL` usou índices sensoriais 0, 12, 24, 36, 48, 60, 72 e 84; ele não representa um neurônio de cada um dos doze canais. O teste mede taxas agregadas, portanto não exclui informação em padrões individuais que tenham sido apagados pela agregação.

Os dados pertencem à arquitetura anterior, com papéis/polaridades escolhidos pela ordem embaralhada e decoder round-robin. Eles são a linha de base causal para as mudanças de ADR-0026, não uma validação do novo layout.
