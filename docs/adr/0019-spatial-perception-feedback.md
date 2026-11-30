# ADR-0019 — Feedback de percepção espacial para a SNN

- Estado: Aceito
- Data: 2026-11-30
- Decisores: mantenedores do SNN-SPHERE

## Contexto

A Sphere já possui estado motor 2D e um decoder que transforma atividade de populações neurais em comandos de movimento. Sem feedback sensorial, porém, a rede não recebe informação sobre posição, velocidade ou proximidade das bordas do habitat. Movimento neural-motor isolado não constitui percepção nem navegação.

## Decisão

- Adicionar `SpatialPerceptionEncoder` ao módulo puro `:core:domain`.
- Reservar 96 neurônios da topologia atual de 500 para 12 populações sensoriais de oito neurônios: posição horizontal (esquerda/direita), posição vertical (topo/base), velocidade horizontal (esquerda/direita), velocidade vertical (cima/baixo) e proximidade de cada uma das quatro bordas.
- Codificar intensidade por recrutamento populacional graduado: cada canal ativa de zero a oito neurônios. A codificação não escolhe movimentos nem calcula trajetórias.
- Excluir os neurônios sensoriais do readout motor direto. Eles continuam conectados à rede e podem influenciar outras populações por suas sinapses recorrentes.
- A cada frame neural, o serviço codifica o estado motor mais recente e agenda um único estímulo externo para os neurônios sensoriais recrutados. O estímulo dura o número de passos neurais transcorridos desde o frame anterior, mantendo o feedback aproximadamente contínuo no relógio simulado e evitando um produtor sensorial de 30 Hz que ultrapassaria a rede no dispositivo.
- O estímulo sensorial usa 32 nA por neurônio recrutado. O valor é uma calibração inicial experimental, não um parâmetro biológico.
- Nenhum alvo, recompensa ou política de navegação é introduzido. A rede recebe sinais sobre o próprio corpo e habitat; a atividade recorrente continua determinando a saída motora.

## Alternativas consideradas

- Injetar o estado diretamente no decoder motor: rejeitado, pois criaria um caminho sensório-motor externo à SNN.
- Usar apenas quatro sinais de borda: rejeitado nesta primeira versão por omitir posição e velocidade.
- Usar um loop sensorial de 30 Hz: rejeitado porque o runtime medido no Moto G06 processa a simulação muito mais lentamente que tempo real e poderia acumular comandos.
- Reservar toda a rede para sensores: rejeitado porque a população motora precisa continuar recebendo atividade de outras regiões da rede.

## Consequências e limites

- A SNN passa a receber feedback fechado do estado corporal e do habitat.
- Os 96 neurônios sensoriais têm atribuições estáveis por ordem da lista de IDs; o restante compõe as quatro populações oponentes do decoder motor.
- Os neurônios sensoriais não são desconectados do restante da topologia. A influência sobre movimento depende das sinapses aleatórias existentes e não é garantida nem direcionada.
- A codificação é uma abstração de engenharia, não um modelo sensorial biologicamente validado.
- STDP, homeostase e modulação por recompensa continuam desativadas no runtime Android. Aprendizado motor permanece etapa posterior.
- O fator de tempo real observado entre 0,08× e 0,11× permanece uma limitação importante; a implementação não tenta otimizar o hot path nesta etapa.

## Validação

Implementação e testes unitários adicionados; validação Gradle no Fedora e observação do feedback sensorial no Moto G06 pendentes.
