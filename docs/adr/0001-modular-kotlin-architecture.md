# ADR-0001 — Arquitetura modular com motor Kotlin/JVM isolado

- Estado: **Aceito**
- Data: 2026-11-29

## Contexto

O SNN-SPHERE será inicialmente Android, mas o motor neural deverá evoluir independentemente da interface e poderá ser reutilizado em outros ambientes. Acoplar simulação ao Android/Compose dificultaria testes determinísticos, benchmarks e reutilização.

## Decisão

Adotar Kotlin como linguagem principal e manter o motor neural em módulo Kotlin/JVM puro. Separar domínio, motor, dados, UI compartilhada e features. Usar Gradle Kotlin DSL e Version Catalog.

O processamento ocorrerá fora da main thread e publicará eventos/snapshots imutáveis por contratos explícitos.

## Alternativas

- Um único módulo Android: rejeitado por acoplamento e testabilidade inferior.
- C++/NDK desde o início: adiado; interoperabilidade e manutenção não se justificam antes de medir gargalos.
- Python dentro do app: rejeitado para o runtime Android inicial por empacotamento e integração complexos.

## Consequências

**Positivas:** testes JVM rápidos, separação de responsabilidades, reutilização e menor risco de UI bloquear a simulação.

**Custos:** contratos entre módulos e cuidado para não criar abstrações excessivas. Modularidade deve acompanhar fronteiras reais.
