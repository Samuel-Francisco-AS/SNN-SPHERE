

### Decisão revisada: preservar prioridade por atividade (2026-12-04)

A pedido do mantenedor, a seleção espacialmente distribuída em grade 8×8 foi revertida. O orçamento visual volta a priorizar as sinapses com maior número de contribuições efetivas na janela temporal representada, com ordenação determinística por contagem decrescente e ID como desempate. A sinapse inspecionada continua reservada mesmo quando não está entre as 128 primeiras. Esta decisão substitui exclusivamente a estratégia de distribuição espacial descrita no registro anterior.

Permanecem os refinamentos puramente visuais: marcador pequeno, cauda curta e halo discreto; remoção do núcleo branco grande e do anel de chegada; ausência de pulsos quando ambos os extremos não estão visíveis/selecionados; traço estrutural sutil sob a atividade. O objetivo é destacar a atividade sináptica efetivamente mais intensa na janela, sem retornar ao estilo visual exagerado anterior.

Código: `e3d7c80`. Testes, compilação e validação do novo APK ainda pendentes.


### Encerramento da Etapa 2 — baseline funcional aceito (2026-12-05)

O mantenedor confirmou a instalação da versão visual refinada no Moto G06 e considerou o resultado satisfatório como ponto inicial, encerrando esta etapa por ora. Evidências acumuladas: atividade agregada aparece durante a reprodução; a seleção de sinapse apresenta estatísticas coerentes com a janela temporal; os marcadores foram reduzidos e suavizados; a política final preserva prioridade para as 128 sinapses mais ativas da janela, com reserva para a sinapse inspecionada; a atividade permanece vinculada às conexões estruturais visíveis.

**Estado:** Etapa 2 encerrada e aceita como baseline funcional inicial pelo mantenedor. Isso não significa validação exaustiva de todos os cenários de desempenho, zoom, playback reverso, janelas vazias ou execução em segundo plano. Esses casos permanecem como verificações/refinamentos futuros, sem bloquear o encerramento acordado. A Etapa 3 — plasticidade e mudanças causadas pelo aprendizado — pode avançar.

Versão de código visual aceita como baseline: commit `e3d7c80` (seleção por atividade restaurada) e commits de refinamento visual anteriores. Aceitação registrada em 2026-12-05 com base no teste manual do mantenedor.
