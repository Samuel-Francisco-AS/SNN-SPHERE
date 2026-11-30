# ADR-0015 — Persistência atômica de pesos aprendidos no Android

- **Estado:** Aceito
- **Data:** 2026-11-29

## Contexto

O núcleo neural já exporta e restaura `LearnedNetworkState`, mas esse contrato não executa I/O. O Android precisa guardar os pesos efetivos sem introduzir dependência de plataforma no módulo neural e sem acessar a rede fora do ator que controla os ticks.

## Decisão

1. A camada `app` usa `android.util.AtomicFile` em armazenamento privado do aplicativo (`filesDir/learned-network-state.bin`). Nenhuma permissão de armazenamento externo é necessária.
2. Um envelope binário explícito contém assinatura, versão própria do contêiner, versão do snapshot, fingerprint, pesos por ID e checksum. Não usamos serialização de objetos Java.
3. O `SimulationScheduler` recebe comandos de exportação/restauração e os executa no ator da rede. A captura nunca lê os buffers neurais em paralelo com `advanceStep()`.
4. A restauração ocorre durante a inicialização do controller e deve terminar antes de `start()`, `resume()` ou estímulo. Uma falha de leitura, versão ou compatibilidade bloqueia o início e é exposta no dashboard; o arquivo não é descartado silenciosamente.
5. Um checkpoint é gravado a cada 30 segundos enquanto a simulação está ativa, e também após pausa e encerramento explícito. A gravação usa `AtomicFile.finishWrite`/`failWrite` para evitar substituir um arquivo válido por uma gravação incompleta.
6. O armazenamento conserva somente pesos sinápticos consolidados. O processo e a sessão de simulação não são retomados: tick, estado dos neurônios, correntes, filas, estímulos e rastros de elegibilidade começam novamente.
7. O contêiner tem sua própria versão, separada da versão do snapshot neural. Mudanças futuras exigem migração explícita e testes; versões desconhecidas são rejeitadas.

## Consequências e limites

- Pesos aprendidos sobrevivem ao encerramento normal e à recriação do processo, com perda potencial limitada ao intervalo desde o último checkpoint em encerramentos abruptos.
- Checkpoints periódicos são serializados pelo ator e gravados em `Dispatchers.IO`; o custo de I/O não bloqueia o tick neural.
- `AtomicFile` protege contra escrita interrompida, enquanto o checksum do snapshot detecta corrupção acidental do conteúdo.
- O checksum não autentica o arquivo contra adulteração intencional.
- A topologia deve continuar compatível. Uma atualização estrutural sem migração bloqueia a inicialização para evitar aplicar pesos à rede errada.
- A etapa não persiste a sessão inteira e não implica que STDP, homeostase ou recompensa estejam ativados na composição Android atual.
