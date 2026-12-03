# Neural Observatory 2D — registro de implementação da Etapa 1

**Data:** 2026-12-03  
**Branch:** `feat/neural-observatory-2d`  
**Plano:** [Neural Observatory — fase 2D](../NEURAL-OBSERVATORY-2D-PLAN.md)  
**ADR:** [ADR-0028](../adr/0028-neural-observatory-2d.md)

## Objetivo

Estabelecer a primeira fronteira de observabilidade estrutural e apresentar a anatomia neural real em uma cena 2D navegável, sem publicar objetos mutáveis do motor e sem alterar a dinâmica da simulação.

## Evidência arquitetural encontrada

- `SpikingNeuralNetwork` mantém os mapas e buffers internos de neurônios e sinapses privados.
- `NetworkSnapshot` e `NeuronSnapshot` são snapshots imutáveis de estado, mas não carregam a topologia completa.
- `Network200Factory` já retorna IDs ordenados, polaridades, agrupamento por população e a lista de sinapses efetivamente criada.
- `SimulationScheduler` é o actor proprietário da rede e publica frames por `StateFlow` e lotes de spikes por `SharedFlow` limitado.
- `SimulationController` era a fronteira pública do domínio e não expunha anatomia estrutural.

## Alterações registradas

- Adicionado `NeuralStructureSnapshot` ao domínio, com descritores de neurônios e sinapses direcionadas.
- A fábrica de snapshot valida IDs únicos e referências de origem/destino existentes, além de copiar as coleções recebidas.
- `SimulationController.neuralStructure` publica a estrutura estática da sessão como `StateFlow`.
- O serviço constrói esse contrato usando somente os metadados retornados pela fábrica (`Network200`); a UI não recebe referência à rede, ao scheduler, a neurônios ou a sinapses mutáveis.
- Criado o módulo `:feature:neural` e a primeira cena Compose Canvas 2D, com posições determinísticas por população, arestas direcionadas, polaridade visual, pan, zoom e seleção de neurônios.
- A tela da entidade recebeu uma entrada para abrir o Neural Observatory.
- Adicionados testes de domínio para cópia das coleções, preservação de direção, rejeição de endpoints desconhecidos e identidades duplicadas.

## Limites deliberados desta etapa

A cena representa anatomia estrutural estática. O valor sináptico é o valor inicial fornecido pela fábrica, não um peso vivo após aprendizagem. Não são exibidos potenciais, spikes, elegibilidade, mudanças de plasticidade, Actor ou Critic nesta etapa. Não foi criado canal de comandos a partir da UI.

## Validação

**Ainda não executada nesta alteração remota.** A implementação precisa passar pelos testes de domínio e pela compilação Android/Compose em ambiente local. Também depende de inspeção visual e medição no Moto G06. Não declarar a Etapa 1 concluída até que esses gates sejam avaliados.

Comandos focais sugeridos:

```bash
./gradlew :core:domain:test --tests dev.snnsphere.domain.NeuralStructureSnapshotTest
./gradlew :feature:neural:compileDebugKotlin :feature:entity:compileDebugKotlin :app:compileDebugKotlin
./gradlew :app:assembleDebug
```
