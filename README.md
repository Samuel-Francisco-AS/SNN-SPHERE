# SNN-SPHERE

**Plataforma experimental de Spiking Neural Networks (SNN) com uma entidade visual interativa para Android.**

> Estado: o runtime Android utiliza a Sphere-500 com layout sensório-motor direcional, encoder Beacon com bearing e contexto de valência, Critic TD(0), STDP modulada por recompensa e persistência de pesos sinápticos/Critic. A validação de aprendizagem comportamental e retenção entre sessões ainda não está demonstrada. A estratégia científica e o plano de auditoria limitado a três rodadas estão em [Estratégia de aprendizagem e auditoria (2026-12-01)](docs/experiments/2026-12-01-sphere-learning-strategy-and-audit.md) e a implementação deve ser lida em conjunto com [estado da implementação](docs/IMPLEMENTATION-STATUS.md), [ADR-0026](docs/adr/0026-explicit-sensorimotor-population-layout.md) e [ADR-0048](docs/adr/0048-immersive-habitat-beacon-experiments.md).

SNN-SPHERE é um projeto de pesquisa e engenharia exploratória para construir, observar e evoluir uma rede neural pulsada. O primeiro ambiente é um aplicativo Android em Kotlin e Jetpack Compose, com um núcleo neural independente da interface e da plataforma.

A direção de longo prazo é evoluir a Sphere para uma entidade digital persistente, com identidade neural individual, memória, motivação, aprendizado e personalidade emergente por experiência. Essa visão é conceitual e ainda não representa funcionalidades implementadas. A documentação separa decisões de direção, hipóteses técnicas, experimentos futuros e estado real do código.

## Objetivos atuais

- Caracterizar e desenvolver uma rede SNN de referência Sphere-500 usada pelo runtime Android (a fábrica mantém configurações menores legadas).
- Usar neurônios LIF (Leaky Integrate-and-Fire), com sinapses excitatórias e inibitórias.
- Combinar atividade espontânea e estímulos externos.
- Validar movimento sustentado, resposta sensorial e aprendizagem de política por experiência, sem confundir esses resultados.
- Avaliar plasticidade, consolidação e retenção de mudanças entre sessões.
- Manter o motor neural independente do Android, da renderização e da persistência.
- Disponibilizar ferramentas para observar a atividade neural e os resultados experimentais.

## Visão de evolução

A Sphere deverá ter uma rede neural central própria, compartilhada entre atividades, e uma história individual construída por memória, experiências, consequências e intervenções do usuário. O habitat poderá conter objetos e desafios configuráveis; o usuário poderá ajustar dificuldade e recompensas, oferecer dicas e demonstrações, e observar as decisões e resultados da entidade.

As tendências comportamentais deverão ser modificáveis e emergir do histórico. Comportamentos extremos poderão ocorrer dentro do habitat virtual, enquanto limites externos de segurança permanecerão independentes do sistema de recompensas. Estados afetivos serão variáveis computacionais operacionais, não alegações de sentimentos ou consciência humana.

**Leia a [Visão de entidade digital emergente](docs/ENTITY-VISION.md)** e a [ADR-0012](docs/adr/0012-emergent-entity-and-shared-neural-identity.md) para os princípios, possibilidades técnicas, riscos, exemplos e experimentos propostos.

## Arquitetura em uma frase

**UI → casos de uso → contratos de domínio → motor SNN**, com persistência e renderização como adaptadores externos. O motor neural não importa Android, Compose, banco de dados ou componentes de interface.

## Documentação

- [Arquitetura](docs/ARCHITECTURE.md) — módulos, limites, fluxo de dados e desenho do motor neural.
- [Visão da entidade emergente](docs/ENTITY-VISION.md) — habitat, autonomia, memória, motivação, aprendizado, recompensas configuráveis, tendências, atividades e roadmap conceitual.
- [Requisitos](docs/REQUIREMENTS.md) — escopo funcional, qualidade e critérios de aceite.
- [Roadmap](docs/ROADMAP.md) — fases de construção e gates de validação.
- [Estratégia científica e auditoria](docs/experiments/2026-12-01-sphere-learning-strategy-and-audit.md) — objetivos, evidências, duas trilhas e plano de até três rodadas.
- [Análise sensório-motora anterior](docs/experiments/2026-11-30-integrated-sensorimotor-analysis-and-implementation-proposal.md) — evidências consolidadas e trilha de arquitetura anterior.
- [Desempenho](docs/PERFORMANCE.md) — meta de 0,50×, hipóteses de gargalo e protocolo de benchmark no Moto G06.
- [Desenvolvimento](docs/DEVELOPMENT.md) — stack, ambiente, convenções e testes.
- [Segurança e privacidade](docs/SECURITY.md) — dados, permissões, logs e limites.
- [Glossário](docs/GLOSSARY.md) — conceitos usados no projeto.
- [ADRs](docs/adr/README.md) — decisões arquiteturais e justificativas.
- [Revisão estática de prontidão](docs/STATIC-READINESS-REVIEW.md) — auditoria e registro das correções.

## Princípios

- **Evidência antes de alegações:** uma simulação neural não demonstra, por si só, inteligência geral, consciência ou sentimentos.
- **Reprodutibilidade:** parâmetros, sementes aleatórias e passos de simulação devem poder ser controlados.
- **Separação de responsabilidades:** UI, motor, persistência e visualização não devem criar dependências circulares.
- **Evolução explícita:** mudanças relevantes devem ser registradas em ADRs.
- **Desempenho mensurável:** otimizações devem partir de medições.
- **Transparência:** documentar o que foi implementado, testado, medido e o que permanece pendente.

## Licenciamento

A licença do SNN-SPHERE ainda não foi definida. Não presuma que a licença do My-CT se aplique automaticamente a este repositório. A escolha deverá ser registrada antes de uma distribuição pública de código ou binários.
