# Correções de compilação — integração Beacon

- Data: 2026-12-01
- Branch: `feat/neural-plasticity-learning`
- Base: integração Beacon `bc8ded67eef527d5c0f857535d68e0b2220f19be`

## Falhas reproduzidas pelo mantenedor

A primeira execução local de:

```bash
./gradlew :core:domain:test :core:neural:test :app:assembleDebug
```

reportou duas falhas de compilação:

1. `BeaconExperimentTest.kt` importava `org.junit.Assert` e `org.junit.Test`, mas o módulo `core:domain` declara `testImplementation(libs.kotlin.test.junit5)` e executa testes com JUnit Platform. Os imports não correspondiam à API de teste configurada.
2. `ImmersiveEntityScreen.kt` importava explicitamente `androidx.compose.foundation.layout.weight`. Nesse Compose, `weight` é uma extensão de escopo de `RowScope`/`ColumnScope`; importar o símbolo interno resolvido pelo compilador provocava erro de acesso.

## Correções aplicadas

- Substituídos os imports do teste por `kotlin.test.Test`, `kotlin.test.assertEquals` e `kotlin.test.assertTrue`, compatíveis com a dependência Kotlin Test JUnit 5 já declarada.
- Removido o import explícito de `androidx.compose.foundation.layout.weight`. As chamadas a `Modifier.weight` permanecem dentro dos conteúdos de `Row` e `Column`, onde o escopo Compose disponibiliza a extensão.

## Commits

- `415cf17f351393e5aeb4f7f0992cac2eea6b2de2` — corrige imports dos testes Beacon.
- `fcfdddf1eb3c2affdb760c433912a34b50bf1b88` — corrige import de `weight` na tela imersiva.

## Estado da validação

As correções foram publicadas na branch remota. Não foi possível executar Gradle no ambiente de integração remota; portanto, os testes e o build Android continuam **não verificados após a correção**. A próxima execução local deve repetir o comando completo informado acima. Não há, neste registro, alegação de build bem-sucedido.
