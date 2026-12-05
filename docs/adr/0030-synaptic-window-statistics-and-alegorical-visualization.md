# ADR 0030 — Agregação estatística sináptica e visualização alegórica

- **Status:** Integração funcional validada parcialmente no Moto G06; refinamento visual em validação
- **Data:** 2026-12-04
- **Escopo:** Neural Observatory — Etapa 2

## Contexto

A captura atual materializa dezenas de milhares de eventos/peaks e a reprodução visual tenta selecionar e desenhar esses registros. No dispositivo, os eventos aparecem concentrados no final da gravação (exemplo observado: 0/0/48.925 por terço), e a captura/visualização contribui para custo perceptível. Os registros existentes são picos amostrados por janela, não uma contagem exata de todas as aplicações efetivas de corrente.

## Decisão

Substituir a reprodução individual de correntes por estatísticas agregadas por sinapse em janelas de 1.000 ms de tempo simulado, com histórico temporal limitado inicialmente a 10 segundos.

Cada sinapse ativa em uma janela terá:
- quantidade de aplicações efetivas de corrente;
- quantidade excitatória e inibitória (mantidas separadas);
- média da magnitude absoluta em nA;
- menor e maior magnitude absoluta em nA.

A contagem refere-se a cada aplicação não nula e acima do piso de observabilidade efetivamente consumida na integração pós-sináptica. Não é contagem de spikes pré-sinápticos nem de amostras de polling. A polaridade e os valores assinados são preservados no motor; estatísticas de magnitude usam valor absoluto.

## Representação visual

A UI exibirá pulsos alegóricos e seletivos, não um pulso por contribuição. O orçamento inicial é de até 128 sinapses ativas simultaneamente; a seleção deve ser determinística, priorizar sinapses ativas e preservar a conexão selecionada. O pulso indica atividade agregada na janela, não um evento físico individual nem propagação contínua reconstruída.

Ao selecionar uma sinapse, o card consultará as estatísticas exatas daquela sinapse na janela temporal sob o cursor. Quando não houver contribuição registrada, a UI deverá declarar ausência de dados na janela, sem inventar animação.

## Arquitetura e restrições

1. Agregação com arrays primitivos pré-alocados no motor; nenhuma alocação de objeto, coleção, callback ou lock por contribuição no hot path.
2. Materialização de DTOs somente no limite da janela (1 s simulado) e na criação do snapshot de gravação.
3. Histórico limitado (10 s) e custo de memória proporcional a sinapses ativas por janela, não ao número bruto de contribuições.
4. Recorder permanece observador: não altera correntes, integração, spikes, scheduler, estímulos, pesos, plasticidade, Actor/Critic ou comportamento motor.
5. Estados e spikes continuam no recorder temporal existente.
6. A antiga captura detalhada por corrente deixa de ser o caminho padrão quando a nova trilha estiver integrada e validada.

## Critérios de aceitação

- Testes determinísticos comprovam contagem, polaridade, média, mínimo, máximo, fronteiras de janela e reset.
- Teste A/B comprova que habilitar observabilidade não altera estado/dinâmica da rede.
- Teste de limite comprova orçamento de 128 pulsos e seleção determinística.
- Testes de playback comprovam consulta correta da janela em avanço, retrocesso e stepping.
- Compilação dos módulos neural/domain/feature/app e APK Debug.
- Validação Moto G06: atividade visível desde o início quando houver dados, card com métricas corretas, nenhuma animação em janela sem atividade.
- Desempenho será medido depois, sem bloquear a correção funcional, mas nenhuma regressão será declarada resolvida sem medição comparável.

## Implementação incremental

1. Modelo e acumulador primitivo isolado, com testes unitários.
2. Integração inicial publicada: o motor registra cada corrente efetivamente consumida; o scheduler fecha janelas de 1.000 ms simulados e fecha janelas parciais ao pausar/parar; o recorder mantém os resumos em histórico limitado; domain/app projetam as estatísticas por ID de sinapse.
3. Pendente: testes de integração e A/B; player consultando a janela sob o cursor; card de inspeção; Canvas com orçamento determinístico de 128 sinapses e representação alegórica; remoção/desativação do caminho antigo somente após validação.

A integração do motor/recorder ainda não foi compilada nem testada após estes commits. O ADR não declara a arquitetura pronta nem a Etapa 2 aceita.


## Evidência parcial no dispositivo e refinamento visual — 2026-12-04

O mantenedor confirmou no Moto G06 uma gravação de aproximadamente três segundos, animação da atividade agregada durante playback e inspeção quantitativa de uma sinapse (198 contribuições na janela 2000–3000 ms). A validação confirma a integração funcional principal, mas não cobre ainda reprodução reversa, janelas vazias, orçamento/seleção em todos os casos nem desempenho. Os critérios de aceitação da Etapa 2 permanecem parcialmente pendentes.

Feedback visual levou a uma revisão da apresentação: marcadores menores e menos luminosos, cobertura espacial determinística do orçamento de 128 sinapses, e prevenção de pulsos sem um extremo visível/selecionado. O traço estrutural sutil sob a atividade explicita a ligação à sinapse real. A implementação visual ainda precisa de testes, compilação e nova validação no dispositivo.


## Revisão da política de seleção visual — 2026-12-04

Por decisão do mantenedor, a distribuição espacial em grade foi revertida. A seleção do orçamento de 128 volta a priorizar as sinapses com maior número de contribuições efetivas na janela de playback, com desempate determinístico por ID e reserva da sinapse inspecionada. Permanecem os marcadores discretos e a exigência de conexão visual com pelo menos um extremo visível/selecionado. A intenção é preservar a prioridade de atividade real sem restaurar o excesso de brilho e tamanho anterior.
