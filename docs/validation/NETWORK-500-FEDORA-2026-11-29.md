# Validação funcional da rede de 500 neurônios — Fedora 44

**Data:** 2026-11-29  
**Branch:** `feat/neural-plasticity-learning`  
**Commit sincronizado pelo usuário:** `9aa9477fafebbe5a5a1c3542703dc44aa2d93eca`

## Comandos executados

O usuário sincronizou a branch por fast-forward e executou, nesta ordem:

```bash
git pull --ff-only

./gradlew :core:neural:test --tests dev.snnsphere.neural.Network500ExperimentTest

./gradlew :core:domain:test :core:neural:test
./gradlew test
./gradlew assembleDebug
```

Todos os comandos Gradle reportaram **BUILD SUCCESSFUL**:

- Teste isolado `Network500ExperimentTest`: aprovado.
- Testes dos módulos `:core:domain` e `:core:neural`: aprovados.
- Suíte global `test`: aprovada.
- Build Android `assembleDebug`: aprovada.

O pull foi concluído por fast-forward de `3a6260c` para `9aa9477`; nove arquivos foram atualizados, incluindo a factory, o teste de 500 neurônios e a documentação.

## Escopo efetivamente validado

O teste de integração funcional constrói uma rede de 500 neurônios com seed fixa, composição de 400 excitatórios e 100 inibitórios, conectividade dirigida de 8% e sem autossinapses. Verifica IDs únicos, contagem de sinapses dentro da faixa determinística prevista e executa 300 passos com STDP e homeostase ativos. Também verifica atividade não nula, tick final esperado e pesos finitos dentro dos limites configurados de 0,25 a 4,0 nA.

## Limites da evidência

Esta aprovação demonstra construção e execução funcional curta no core, além da compatibilidade com a suíte global e a compilação Android. **Não** demonstra desempenho sustentado, consumo energético, comportamento térmico, ausência de pressão de GC, estabilidade matemática global, aprendizagem de tarefas úteis ou adequação de 500 neurônios como padrão de produção.

A factory e o aplicativo continuam usando 200 neurônios como configuração padrão. A topologia de 500 permanece experimental até benchmark comparativo controlado no Moto G06.

## Próximo gate — profiling comparativo no Moto G06

Comparar 200 e 500 neurônios mantendo iguais seed, parâmetros, estímulos, duração e configuração de plasticidade. Registrar CPU, heap/alocações, frequência e pausas de GC, fator de tempo real por janela (mediana e p10/p90), temperatura e eventual throttling. Separar motor isolado, scheduler/publicação e app completo; incluir execução em primeiro e segundo plano. Não trocar o padrão do runtime antes de avaliar os resultados contra o critério de desempenho documentado em `docs/PERFORMANCE.md`.


## Alteração posterior ao teste funcional — runtime Android em 500 neurônios

Após a aprovação do teste funcional no Fedora, o usuário solicitou que o aplicativo também fosse configurado para 500 neurônios para a validação física. O `NeuralSimulationService` passou a informar `LARGE_NETWORK_NEURON_COUNT` explicitamente à factory. O valor padrão genérico da factory permanece 200. Esta mudança ainda precisa de build/testes Fedora e confirmação no dashboard do Moto G06; não é evidência de desempenho. STDP e homeostase não foram ativadas no runtime Android.
