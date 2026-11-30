# Documentação

Esta pasta é a fonte de referência para decisões técnicas e requisitos.

## Documentos

- [Arquitetura](ARCHITECTURE.md)
- [Requisitos](REQUIREMENTS.md)
- [Roadmap](ROADMAP.md)
- [Desenvolvimento](DEVELOPMENT.md)
- [Segurança e privacidade](SECURITY.md)
- [Glossário](GLOSSARY.md)
- [ADRs](adr/README.md)
- [Análise integrada sensório-motora e trilha de implementação](experiments/2026-11-30-integrated-sensorimotor-analysis-and-implementation-proposal.md)
- [ADR-0026 — layout explícito de populações](adr/0026-explicit-sensorimotor-population-layout.md)
- [Revisão estática de prontidão Fedora/Moto G06](STATIC-READINESS-REVIEW.md)

## Prioridade atual — 2026-11-30

A prioridade de implementação é a trilha sensório-motora aprovada em ADR-0026: papéis neuronais explícitos, readout motor tipado, núcleo associativo na etapa seguinte, encoder contínuo, validação causal por neurônio e só depois aprendizagem gradual. A otimização de RTF permanece separada.

## Estado documental

Os documentos acompanham a implementação atual e suas decisões. Itens futuros permanecem identificados como planejados; código existente não deve ser descrito como validado até haver resultados de testes, build e evidências de execução.

## Governança

Use um Architecture Decision Record (ADR) quando uma escolha tiver impacto duradouro em módulos, runtime, modelo neural, persistência, renderização, interoperabilidade ou distribuição.

Cada ADR deve conter contexto, decisão, alternativas, consequências e estado. Requisitos novos devem atualizar REQUIREMENTS.md e, quando alterarem o escopo, ROADMAP.md.

## Convenções

- ADRs: NNNN-titulo-curto.md, numeração sequencial.
- Datas: ISO 8601 (YYYY-MM-DD).
- Explicitar unidades e escalas; não misturar tempo biológico simulado com tempo real do dispositivo.
