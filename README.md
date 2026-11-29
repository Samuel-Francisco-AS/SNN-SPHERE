# SNN-SPHERE

**Plataforma experimental de Spiking Neural Networks (SNN) com uma entidade visual interativa para Android.**

> Estado: motor neural, scheduler e primeira integração Android/Compose implementados na branch `feat/neural-core-foundation`. A Activity conecta-se a um serviço Android em primeiro plano, que mantém o actor e a rede neural independentes do ciclo de vida da interface. A entidade visual está em revisão após a primeira instalação no Moto G06; a versão atual exibe uma face digital minimalista azul neon — olhos em barras luminosas e boca em traço expressivo — enquanto navegação e inspeção neural continuam pendentes. Testes, build de validação e avaliação física foram deliberadamente adiados para a etapa final no Fedora e Moto G06. Consulte [estado da implementação](docs/IMPLEMENTATION-STATUS.md).

SNN-SPHERE é um projeto de pesquisa e engenharia exploratória para construir, observar e evoluir uma rede neural pulsada. O primeiro ambiente será um aplicativo Android em Kotlin e Jetpack Compose, com um núcleo neural independente da interface e da plataforma.

A direção visual atual é a de um personagem digital minimalista, sem realismo anatômico: dois olhos como barras arredondadas azul neon e uma boca curva também neon, desenhados em Compose Canvas. Olhar sutil, piscadas e brilho são animados; a curvatura e abertura da boca respondem à atividade neural agregada. A antiga composição procedural de nódulos, conexões e partículas foi removida após a primeira avaliação no Moto G06. A reconstrução de uma esfera 3D fica suspensa até que exista uma proposta visual validada. A rede combinará atividade espontânea com respostas a estímulos externos. O aplicativo exibirá a entidade e uma visualização de sua atividade neural.

## Objetivos iniciais

- Implementar uma SNN reproduzível e observável, começando com uma configuração de referência de 200 neurônios.
- Usar neurônios LIF (Leaky Integrate-and-Fire), com sinapses excitatórias e inibitórias.
- Combinar atividade espontânea e estímulos externos.
- Manter o motor neural independente do Android, da renderização e da persistência.
- Apresentar uma entidade digital expressiva, com estados visuais derivados de sinais do sistema; uma representação volumétrica 3D permanece como possibilidade futura.
- Disponibilizar uma tela de inspeção para observar neurônios, disparos, conexões e métricas.

## Visão da primeira versão

1. **Entidade:** personagem digital minimalista sobre fundo escuro, com olhos e boca azul neon animados.
2. **Atividade:** sessão neural mantida por serviço Android em primeiro plano, inclusive quando a Activity não está visível.
3. **Dinâmica:** atividade espontânea e estímulos externos coexistem.
4. **Inspeção:** visualização de disparos e estados neurais sem bloquear a simulação.
5. **Interface:** tema escuro, fundo preto, hierarquia clara e componentes Compose reutilizáveis.

A execução em segundo plano é mantida por um serviço Android em primeiro plano com notificação persistente e comando explícito de encerramento. Durante o estado RUNNING, um partial wake lock mantém a CPU ativa mesmo com a tela desligada; ele é liberado ao pausar ou encerrar, e seu impacto na bateria será medido no Moto G06. O sistema ainda pode finalizar o processo; não há recuperação durável do estado neural após morte do processo ou reinicialização do dispositivo. A distribuição pela Play Store também deverá declarar e justificar o tipo `specialUse` do serviço.

## Arquitetura em uma frase

**UI → casos de uso → contratos de domínio → motor SNN**, com persistência e renderização como adaptadores externos. O motor neural não importa Android, Compose, banco de dados ou componentes de interface.

## Documentação

- [Arquitetura](docs/ARCHITECTURE.md) — módulos, limites, fluxo de dados e desenho do motor neural.
- [Requisitos](docs/REQUIREMENTS.md) — escopo funcional, qualidade e critérios de aceite.
- [Roadmap](docs/ROADMAP.md) — fases de construção e gates de validação.
- [Desenvolvimento](docs/DEVELOPMENT.md) — stack, ambiente, convenções e testes.
- [Segurança e privacidade](docs/SECURITY.md) — dados, permissões, logs e limites.
- [Glossário](docs/GLOSSARY.md) — conceitos usados no projeto.
- [ADRs](docs/adr/README.md) — decisões arquiteturais e justificativas.
- [Revisão estática de prontidão](docs/STATIC-READINESS-REVIEW.md) — auditoria e registro das correções estruturais.

## Princípios

- **Evidência antes de alegações:** uma simulação neural não demonstra, por si só, inteligência geral, consciência ou sentimentos.
- **Reprodutibilidade:** parâmetros, sementes aleatórias e passos de simulação devem poder ser controlados.
- **Separação de responsabilidades:** UI, motor, persistência e visualização não devem criar dependências circulares.
- **Evolução explícita:** mudanças relevantes devem ser registradas em ADRs.
- **Desempenho mensurável:** otimizações devem partir de medições.
- **Transparência:** documentar o que foi implementado, testado, medido e o que permanece pendente.

## Licenciamento

A licença do SNN-SPHERE ainda não foi definida. Não presuma que a licença do My-CT se aplique automaticamente a este repositório. A escolha deverá ser registrada antes de uma distribuição pública de código ou binários.

## Próximos passos

Os próximos passos são validar a nova expressão minimalista no Moto G06, concluir navegação/inspeção neural e decidir posteriormente como retomar uma representação volumétrica. A validação automatizada no Fedora e a compilação do APK permanecem gates obrigatórios para esta revisão.
