# ADR-0014 — Snapshot versionado do estado aprendido

- **Estado:** Aceito
- **Data:** 2026-11-29

## Contexto

A rede mantém pesos sinápticos efetivos em memória, separados da configuração estrutural de cada sinapse. A aprendizagem precisa sobreviver à reconstrução da instância neural, mas o motor não pode depender de Android, Room, arquivos ou serializadores de plataforma.

Também é necessário impedir que pesos sejam restaurados sobre uma topologia incompatível, que dados corrompidos alterem parcialmente a rede ou que uma versão futura seja interpretada silenciosamente como a atual.

## Decisão

1. `SpikingNeuralNetwork` expõe `exportLearnedState()` e `restoreLearnedState(...)` como fronteira explícita de exportação/restauração.
2. `LearnedNetworkState` é um DTO imutável, versionado e independente de plataforma, contendo o fingerprint da topologia, a lista de pesos efetivos por ID de sinapse e um checksum SHA-256.
3. O fingerprint considera IDs de neurônios e a estrutura das sinapses: ID, origem, destino, polaridade, atraso e constante de decaimento. Pesos iniciais não fazem parte da identidade estrutural.
4. A restauração valida versão, topologia, checksum, cobertura exata de IDs, unicidade, finitude e limites de todos os pesos antes de alterar qualquer valor. A aplicação é atômica em relação a entradas inválidas.
5. O snapshot representa aprendizado consolidado (pesos efetivos). Potenciais de membrana, correntes, filas, estímulos agendados, relógio, rastros STDP, homeostase transitória e elegibilidade de recompensa não são persistidos nesta versão.
6. `reset()` continua preservando pesos. Exportar e restaurar são operações separadas e explícitas.
7. Armazenamento durável e política de salvamento pertencem a uma futura camada de dados/Android. O núcleo neural não executa I/O nem escolhe quando salvar.

## Alternativas consideradas

- Persistir o objeto inteiro da rede: rejeitada por acoplar detalhes internos, filas e estado transitório ao formato durável.
- Salvar apenas uma lista posicional de doubles: rejeitada porque não detecta topologia divergente e depende da ordem interna de inserção.
- Confiar somente em IDs de sinapses: rejeitada porque origem, destino, polaridade e dinâmica da conexão também definem a compatibilidade.
- Fazer o motor escrever diretamente em Room/DataStore: rejeitada para preservar Kotlin/JVM puro e testabilidade determinística.

## Consequências

- O aprendizado pode ser transferido entre instâncias equivalentes mesmo que os pesos iniciais sejam diferentes.
- Alterações estruturais ou limites de aprendizagem incompatíveis impedem a restauração.
- O checksum detecta corrupção acidental; não é autenticação criptográfica nem proteção contra adulteração maliciosa.
- Migrações futuras deverão ser explícitas por versão, com testes de compatibilidade; versões desconhecidas são rejeitadas.
- Esta decisão entrega o contrato de snapshot, não o armazenamento físico. O próximo incremento deverá escolher armazenamento atômico, serialização, frequência de salvamento e recuperação no ciclo de vida Android.
