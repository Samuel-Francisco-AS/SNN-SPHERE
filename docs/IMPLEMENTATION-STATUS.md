

### Decisão revisada: preservar prioridade por atividade (2026-12-04)

A pedido do mantenedor, a seleção espacialmente distribuída em grade 8×8 foi revertida. O orçamento visual volta a priorizar as sinapses com maior número de contribuições efetivas na janela temporal representada, com ordenação determinística por contagem decrescente e ID como desempate. A sinapse inspecionada continua reservada mesmo quando não está entre as 128 primeiras. Esta decisão substitui exclusivamente a estratégia de distribuição espacial descrita no registro anterior.

Permanecem os refinamentos puramente visuais: marcador pequeno, cauda curta e halo discreto; remoção do núcleo branco grande e do anel de chegada; ausência de pulsos quando ambos os extremos não estão visíveis/selecionados; traço estrutural sutil sob a atividade. O objetivo é destacar a atividade sináptica efetivamente mais intensa na janela, sem retornar ao estilo visual exagerado anterior.

Código: `e3d7c80`. Testes, compilação e validação do novo APK ainda pendentes.
