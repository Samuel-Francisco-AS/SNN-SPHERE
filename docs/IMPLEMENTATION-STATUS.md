# Estado da implementação

**Atualizado:** 2026-11-29  
**Branch:** feat/neural-core-foundation

## Entregue nesta branch

- Estrutura Gradle inicial para projeto Kotlin/JVM.
- Version Catalog para plugin Kotlin e dependências de teste.
- Módulo isolado :core:neural.
- Parâmetros validados para neurônio LIF.
- Snapshot imutável e resultado de passo.
- Neurônio LIF determinístico com integração exponencial exata para corrente constante durante o passo.
- Tipos explícitos de sinapse excitatória e inibitória.
- Peso sináptico como magnitude não negativa; o tipo define a polaridade.
- Atraso de transmissão configurável em passos inteiros.
- Corrente sináptica com decaimento exponencial por conexão.
- Rede de passo fixo com entradas externas por neurônio, corrente de base, eventos de spike e snapshots imutáveis.
- Fila determinística de entregas e índice de conexões de entrada/saída.
- Reset de neurônios, correntes, entregas pendentes e relógio simulado.
- Testes unitários para neurônio, polaridade, validação, propagação excitatória, hiperpolarização inibitória, atraso, reset e topologia inválida.

## Modelo de sinapse atual

Modelo current-based simplificado. Quando um spike chega, soma-se à corrente daquela sinapse um pulso assinado de magnitude w. A corrente decai exponencialmente:

I_syn(t + Δt) = I_syn(t) × exp(-Δt / τ_syn)

- Excitatória: corrente positiva.
- Inibitória: corrente negativa.
- Atraso: número inteiro de passos, mínimo de um passo.
- Cada conexão mantém seu próprio estado de corrente.

Este é um modelo computacional inicial e não pretende reproduzir toda a biofísica de sinapses condutoras por canais iônicos.

## Ainda não implementado

- Construtor/configuração declarativa de topologias e grupos.
- Fontes estocásticas de atividade espontânea com semente injetável.
- Scheduler contínuo, pausa/retomada e integração com lifecycle Android.
- Métricas por janela e publicação Flow agregada.
- Aplicativo Android/Compose.
- Renderização 3D e tela de inspeção.
- Persistência.

## Validação

Os testes unitários foram escritos, mas a execução de Gradle e benchmarks ainda não foi realizada neste ambiente. Portanto, nenhum resultado de build ou teste é declarado como aprovado.
