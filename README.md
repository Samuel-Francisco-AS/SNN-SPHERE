# SNN-SPHERE

**Plataforma experimental de Spiking Neural Networks (SNN) com uma entidade visual interativa para Android.**

> Estado: motor neural, scheduler e primeira integração Android/Compose implementados na branch `feat/neural-core-foundation`. A Activity apresenta uma entidade ilustrada em Canvas e controles ligados à simulação; o renderer 3D real, navegação e inspeção ainda estão pendentes. Testes, build de validação e avaliação física foram deliberadamente adiados para a etapa final no Fedora e Moto G06. Consulte [estado da implementação](docs/IMPLEMENTATION-STATUS.md).

SNN-SPHERE é um projeto de pesquisa e engenharia exploratória para construir, observar e evoluir uma rede neural pulsada. O primeiro ambiente será um aplicativo Android em Kotlin e Jetpack Compose, com um núcleo neural independente da interface e da plataforma.

A identidade visual aprovada é uma estrutura neural aproximadamente esférica, orgânica e procedural, composta por nódulos e ligações 3D, dois olhos azuis animados e pulsos luminosos. A integração inicial usa SceneView 4.18.0 sobre Google Filament, encapsulada em :feature:entity. Os pulsos desta primeira etapa respondem à atividade agregada; o mapeamento individual de SpikeEvents para conexões visuais permanece como evolução. A rede combinará atividade espontânea com respostas a estímulos externos. O aplicativo exibirá a entidade e uma visualização de sua atividade neural.

## Objetivos iniciais

- Implementar uma SNN reproduzível e observável, começando com uma configuração de referência de 200 neurônios.
- Usar neurônios LIF (Leaky Integrate-and-Fire), com sinapses excitatórias e inibitórias.
- Combinar atividade espontânea e estímulos externos.
- Manter o motor neural independente do Android, da renderização e da persistência.
- Apresentar uma entidade em esfera 3D, com estados visuais derivados de sinais do sistema.
- Disponibilizar uma tela de inspeção para observar neurônios, disparos, conexões e métricas.

## Visão da primeira versão

1. **Entidade:** esfera tridimensional escura, olhos azuis preenchidos e boca simples.
2. **Atividade:** simulação contínua enquanto a sessão do aplicativo estiver ativa.
3. **Dinâmica:** atividade espontânea e estímulos externos coexistem.
4. **Inspeção:** visualização de disparos e estados neurais sem bloquear a simulação.
5. **Interface:** tema escuro, fundo preto, hierarquia clara e componentes Compose reutilizáveis.

“Contínua” nesta etapa significa execução durante a sessão ativa do aplicativo. Execução garantida em segundo plano, com o aplicativo fechado ou após reinicialização do dispositivo, não faz parte do escopo inicial.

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

Os próximos passos são refinar a correspondência entre eventos neurais reais e pulsos visuais, concluir navegação/inspeção neural e validar o renderer no gate final. A validação automatizada no Fedora, a compilação do APK e a avaliação física no Moto G06 ficam reservadas à etapa final.
