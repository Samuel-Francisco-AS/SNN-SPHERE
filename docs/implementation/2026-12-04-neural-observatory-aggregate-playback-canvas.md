# Neural Observatory — integração do player e Canvas com estatísticas sinápticas

Data: 2026-12-04  
Branch: `feat/neural-observatory-2d`

## Objetivo

Concluir a primeira integração de apresentação da arquitetura aprovada em ADR 0030: estatísticas reais por sinapse, em janelas de 1.000 ms simulados, com visualização alegórica limitada e inspeção quantitativa.

## Alterações

- `NeuralTemporalPlaybackControls` escolhe a janela agregada que contém o cursor. Na fronteira final, seleciona a última janela concluída.
- O callback temporal passa a entregar as estatísticas e os limites da janela à tela do observatório.
- O Canvas usa as estatísticas agregadas, não os eventos amostrados antigos, para compor atividade por população no overview.
- Em zoom intermediário/detalhe, a seleção visual é limitada a 128 sinapses. A ordenação usa contagem decrescente e ID como desempate estável; a sinapse selecionada é sempre incluída.
- O cartão da sinapse apresenta contribuições efetivas, polaridades e magnitude média/mínima/máxima.
- O marcador móvel é uma codificação alegórica da posição do cursor na janela, não uma corrente individual, reconstrução de propagação ou afirmação de corrente contínua.
- A renderização de eventos individuais amostrados foi desativada. Esses dados antigos continuam no recording por compatibilidade, mas não dirigem o overlay.

## Limites e semântica

A unidade temporal da apresentação é a janela estatística selecionada. Janelas sem atividade não produzem pulsos. A contagem é a quantidade de aplicações efetivas acima do piso de observabilidade, consumidas pelo integrador pós-sináptico; não equivale a spikes, amostras de pico ou quantidade de neurônios ativos.

## Validação

Nenhum teste, compilação, APK ou teste em dispositivo foi executado após esta alteração. Isso deve ser feito localmente antes de gerar/instalar APK. A Etapa 2 continua não aceita até validação no Moto G06.
