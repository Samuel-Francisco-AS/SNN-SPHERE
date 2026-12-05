

### Decisão revisada: preservar prioridade por atividade (2026-12-04)

A pedido do mantenedor, a seleção espacialmente distribuída em grade 8×8 foi revertida. O orçamento visual volta a priorizar as sinapses com maior número de contribuições efetivas na janela temporal representada, com ordenação determinística por contagem decrescente e ID como desempate. A sinapse inspecionada continua reservada mesmo quando não está entre as 128 primeiras. Esta decisão substitui exclusivamente a estratégia de distribuição espacial descrita no registro anterior.

Permanecem os refinamentos puramente visuais: marcador pequeno, cauda curta e halo discreto; remoção do núcleo branco grande e do anel de chegada; ausência de pulsos quando ambos os extremos não estão visíveis/selecionados; traço estrutural sutil sob a atividade. O objetivo é destacar a atividade sináptica efetivamente mais intensa na janela, sem retornar ao estilo visual exagerado anterior.

Código: `e3d7c80`. Testes, compilação e validação do novo APK ainda pendentes.


### Encerramento da Etapa 2 — baseline funcional aceito (2026-12-05)

O mantenedor confirmou a instalação da versão visual refinada no Moto G06 e considerou o resultado satisfatório como ponto inicial, encerrando esta etapa por ora. Evidências acumuladas: atividade agregada aparece durante a reprodução; a seleção de sinapse apresenta estatísticas coerentes com a janela temporal; os marcadores foram reduzidos e suavizados; a política final preserva prioridade para as 128 sinapses mais ativas da janela, com reserva para a sinapse inspecionada; a atividade permanece vinculada às conexões estruturais visíveis.

**Estado:** Etapa 2 encerrada e aceita como baseline funcional inicial pelo mantenedor. Isso não significa validação exaustiva de todos os cenários de desempenho, zoom, playback reverso, janelas vazias ou execução em segundo plano. Esses casos permanecem como verificações/refinamentos futuros, sem bloquear o encerramento acordado. A Etapa 3 — plasticidade e mudanças causadas pelo aprendizado — pode avançar.

Versão de código visual aceita como baseline: commit `e3d7c80` (seleção por atividade restaurada) e commits de refinamento visual anteriores. Aceitação registrada em 2026-12-05 com base no teste manual do mantenedor.


### Etapa 3 — contrato de observabilidade da plasticidade aprovado (2026-12-05)

O mantenedor aprovou a combinação de reprodução temporal da evolução dos pesos e comparação A/B entre estados antes/depois da experiência. O contrato foi formalizado no ADR-0031. Define baseline de pesos no início da captura, eventos imutáveis de mudança com peso anterior/novo/delta e mecanismo explícito (STDP, homeostase ou recompensa), amostras limitadas de elegibilidade separadas do peso, reconstrução por cursor, comparação por ID estável, limites de memória e contadores explícitos de descarte.

A decisão não habilita mecanismos de plasticidade no runtime Android nem altera regras de aprendizagem. STDP, homeostase e modulação por recompensa continuam opt-in; a interface deverá mostrar ausência de dados quando não estiverem ativos. O próximo trabalho é implementar os contratos/buffers e instrumentar todas as rotas reais de mutação sem interferir na dinâmica neural. Nenhuma implementação ou validação de dispositivo é declarada nesta decisão.
