# Estado da implementação

**Atualizado:** 2026-11-29  
**Branch:** feat/neural-core-foundation

## Entregue nesta branch

- Estrutura Gradle inicial para projeto Kotlin/JVM.
- Version Catalog para plugin Kotlin e dependências de teste.
- Módulo isolado core:neural.
- Parâmetros validados para neurônio LIF.
- Snapshot imutável e resultado de passo.
- Implementação LIF com integração exponencial exata para corrente constante durante o passo.
- Testes unitários para vazamento, corrente, limiar, disparo, reset, período refratário e parâmetros inválidos.

## Ainda não implementado

- Topologia/rede de múltiplos neurônios.
- Sinapses excitatórias e inibitórias.
- Atividade espontânea estocástica e porta de estímulos externos.
- Scheduler contínuo e lifecycle Android.
- Aplicativo Android/Compose.
- Renderização 3D e tela de inspeção.
- Persistência.

## Validação

O código foi escrito no repositório remoto. A execução de Gradle/testes e benchmark ainda não foi realizada neste ambiente; portanto, nenhum resultado de build ou teste é declarado como aprovado.
