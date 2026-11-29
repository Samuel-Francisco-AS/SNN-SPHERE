# Desenvolvimento

## Stack de referência

- Kotlin.
- Gradle Kotlin DSL e Version Catalog.
- AndroidX, Jetpack Compose e Material 3.
- Kotlin Coroutines e Flow.
- Composição manual no `NeuralSimulationService` hospedeiro; Hilt permanece uma opção futura, caso a quantidade de módulos justifique.
- Room para dados estruturados e DataStore para preferências.
- JUnit e kotlinx-coroutines-test; Turbine/MockK quando úteis.
- SceneView 4.18.0 sobre Google Filament para a entidade 3D, isolado em :feature:entity (ADR-0011).
- GitHub Actions com workflow manual, mantido sem disparo automático enquanto a cota estiver indisponível.

O motor neural será biblioteca Kotlin/JVM pura, com bytecode alinhado a JVM 17. O runtime Gradle/AGP pode exigir JDK 17 ou 21 conforme a matriz de compatibilidade. Versões iniciais estão fixadas no Version Catalog: Kotlin 2.2.20, AGP 8.13.2, Compose BOM 2025.10.00, Lifecycle 2.9.4 e Coroutines 1.10.2. O app declara compileSdk/targetSdk 36 e minSdk 26. A compatibilidade efetiva ainda não foi validada por build; não copiar automaticamente versões do My-CT.

## Ambiente

Registrar JDK, Gradle, AGP, Kotlin, compileSdk/targetSdk/minSdk, Compose/Material e dependências. O Gradle Wrapper oficial 8.14 está versionado (`gradlew`, `gradlew.bat`, `gradle-wrapper.properties` e JAR). A primeira execução ainda deverá validar download, permissões e integridade no Fedora. Não declarar comando validado sem execução real.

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

Os módulos Android e JVM já existem, e o Gradle Wrapper 8.14 está incluído. Nenhum comando de build foi executado. Os comandos da etapa final no Fedora serão:

~~~bash
./gradlew projects
./gradlew test
./gradlew lint
./gradlew assembleDebug
~~~

Os comandos acima são alvos planejados, não resultados validados. Não executar antes do gate final definido no projeto.

## Política de dependências

Antes de adicionar biblioteca, verificar manutenção, compatibilidade, tamanho, custo runtime, licença e alternativas nativas. A biblioteca 3D está selecionada: SceneView 4.18.0 sobre Google Filament. Manter a dependência encapsulada, revisar ciclo de vida de materiais/engine e não atualizar a toolchain apenas para acompanhar releases mais recentes. Compatibilidade e desempenho permanecem pendentes de validação final no dispositivo.

## Fluxo Git

Branches focadas; commits descritivos; documentação/testes na mesma mudança; sem force-push; sem merge ou release sem autorização.

## Referência visual

My-CT foi consultado como referência de organização de tema, componentes, navegação e Compose. SNN-SPHERE reutilizará princípios, não identidade ou dependências automaticamente. Ver ARCHITECTURE.md.
