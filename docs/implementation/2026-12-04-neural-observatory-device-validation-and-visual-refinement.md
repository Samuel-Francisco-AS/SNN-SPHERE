# Neural Observatory — validação no dispositivo e refinamento visual

Data: 2026-12-04  
Branch: `feat/neural-observatory-2d`

## Evidência de validação funcional

Após instalar o APK atualizado, o mantenedor realizou uma gravação de aproximadamente três segundos no Moto G06. Observou os marcadores de atividade sináptica durante a reprodução e confirmou que a seleção de uma sinapse apresenta estatísticas quantitativas da janela temporal.

A captura de tela registra:
- Janela selecionada: 2000–3000 ms.
- Sinapse: `syn-2684`.
- Contribuições efetivas: 198; excitatórias: 198; inibitórias: 0.
- Magnitude média: 0,00017 nA; mínima: 1,188e-12 nA; máxima: 0,00330 nA.

A observação confirma o caminho funcional de gravação, reprodução, visualização agregada e inspeção por sinapse no dispositivo. Não valida ainda reprodução reversa, janelas vazias, todos os limites temporais, seleção fora do top 128 ou desempenho sustentado. Portanto, a Etapa 2 continua em validação parcial.

## Problemas visuais reportados

1. Marcadores de atividade excessivamente grandes e luminosos, dominando a anatomia da rede.
2. Atividade visualmente concentrada em regiões, em parte porque a seleção do orçamento de 128 priorizava globalmente as maiores contagens.
3. Marcadores parecendo desconectados. A renderização permitia desenhar atividade quando o segmento cruzava a viewport mesmo com os dois neurônios fora do conjunto visível, sem necessariamente mostrar o traço estrutural correspondente.

## Refinamento implementado

- Marcador reduzido a um ponto pequeno e uma cauda curta; halo discreto; removidos núcleo branco grande e anel de chegada.
- Seleção determinística espacialmente distribuída em uma grade 8×8, com prioridade preservada para a sinapse selecionada.
- Marcadores só são renderizados quando pelo menos um extremo da conexão está visível ou selecionado.
- Um traço estrutural sutil é desenhado sob o marcador para tornar explícita a conexão real.
- Nenhuma alteração na dinâmica neural, estatísticas gravadas, pesos ou semântica temporal.

## Validação pendente

Executar testes e compilação do módulo neural/feature/app, gerar novo APK e inspecionar no Moto G06: sutileza dos marcadores em zoom intermediário e detalhe; cobertura espacial sem perda da sinapse selecionada; ausência de marcadores soltos; legibilidade de conexões densas; playback direto e reverso; janelas vazias. Desempenho deve ser comparado separadamente em condições equivalentes.
