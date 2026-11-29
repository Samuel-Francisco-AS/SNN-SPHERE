# Desenvolvimento

## Stack de referência

- Kotlin.
- Gradle Kotlin DSL e Version Catalog.
- AndroidX, Jetpack Compose e Material 3.
- Kotlin Coroutines e Flow.
- Hilt para composição de dependências no app.
- Room para dados estruturados e DataStore para preferências.
- JUnit e kotlinx-coroutines-test; Turbine/MockK quando úteis.
- GitHub Actions para validação contínua.

O motor neural será biblioteca Kotlin/JVM pura. Versões concretas serão fixadas na primeira implementação após verificar compatibilidade de JDK, AGP, Kotlin, Compose e SDK. Não copiar automaticamente as versões do My-CT.

## Ambiente

Registrar JDK, Gradle Wrapper, AGP, Kotlin, compileSdk/targetSdk/minSdk, Compose/Material e dependências. Não declarar comando validado sem execução real.

## Convenções

- Kotlin idiomático, nomes claros e APIs pequenas.
- Preferir imutabilidade nos modelos publicados.
- Evitar estado global mutável.
- Injetar relógio, gerador aleatório e parâmetros no motor.
- Não criar objetos de UI no core.
- Não expor arrays mutáveis internos.
- Usar unidades explícitas e documentar equações/hipóteses.

## Estratégia de testes

### Core unitário
Equação LIF, decaimento, limiar, spike, reset, refratário, entradas excitatórias/inibitórias, atraso sináptico se implementado, determinismo e parâmetros inválidos.

### Integração
Propagação, rede com grupos, atividade espontânea + estímulos, pausa/retomada, snapshots/eventos e backpressure.

### Android/UI
Navegação, estado da sessão, renderização dos estados, acessibilidade, atualização sem bloquear runtime, lifecycle e cancelamento.

### Benchmarks
Registrar dispositivo, SO, parâmetros, neurônios, sinapses, passo e duração. Reportar mediana e percentis. Separar cálculo do motor, publicação e renderização.

## Comandos esperados

Os comandos definitivos serão publicados quando o Gradle Wrapper e módulos existirem. Alvos esperados:

~~~bash
./gradlew projects
./gradlew test
./gradlew lint
./gradlew assembleDebug
~~~

## Política de dependências

Antes de adicionar biblioteca, verificar manutenção, compatibilidade, tamanho, custo runtime, licença e alternativas nativas. A escolha da biblioteca 3D permanece pendente de protótipo comparativo.

## Fluxo Git

Branches focadas; commits descritivos; documentação/testes na mesma mudança; sem force-push; sem merge ou release sem autorização.

## Referência visual

My-CT foi consultado como referência de organização de tema, componentes, navegação e Compose. SNN-SPHERE reutilizará princípios, não identidade ou dependências automaticamente. Ver ARCHITECTURE.md.
