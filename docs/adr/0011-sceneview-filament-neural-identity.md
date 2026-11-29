# ADR-0011 — Tentativa SceneView/Filament para identidade neural procedural

- Estado: **Substituído pela revisão visual de 2026-11-29**
- Data: 2026-11-29
- Substitui: ADR-0004 (gate de seleção do renderizador)

## Contexto

A identidade visual aprovada para a entidade é uma estrutura aproximadamente esférica, orgânica e cuidadosamente distribuída, composta por nódulos esféricos e ligações cilíndricas, com dois olhos azuis simples e animados. Pulsos luminosos percorrem as ligações para representar a propagação de atividade neural. A esfera precisa ter volume tridimensional real e permanecer desacoplada do motor neural.

O projeto utiliza AGP 8.13.2, Kotlin 2.2.20, compileSdk 36 e JVM 17. A atualização de toda a toolchain apenas para acompanhar versões mais recentes do renderer não é desejável nesta fase.

## Decisão

Adotar **SceneView 4.18.0 sobre Google Filament** como integração 3D inicial no Android. SceneView oferece composição declarativa com Jetpack Compose, nós geométricos procedurais e gestão de recursos Filament, preservando o controle direto do motor gráfico sem espalhar APIs da biblioteca pelo aplicativo.

A integração ficará encapsulada em `:feature:entity`, no componente `SphereFace` e em sua camada de rendering. A câmera é fornecida explicitamente pelo componente, posicionada no eixo frontal a 3 unidades da origem e orientada para o centro da entidade. Não será criado um novo módulo apenas para este primeiro renderer.

A primeira composição procedural usa 42 nódulos visuais abstratos (não um mapeamento 1:1 dos 200 neurônios) e conexões em distribuição esférica determinística, olhos azuis independentes, boca minimalista, animação de olhar/piscar e partículas luminosas não iluminadas em quantidade limitada que percorrem conexões. A densidade visual e a intensidade dos pulsos respondem à atividade agregada recebida pela interface.

A implementação inicial **não afirma ainda mapear cada SpikeEvent real a uma sinapse visual específica**. Essa correspondência exige expor eventos/identificadores por um contrato de apresentação apropriado no domínio, sem permitir que a UI acesse o motor diretamente. A implementação deve deixar esse limite explícito até essa integração.

Compose continua responsável por layout, controles, métricas, semântica e acessibilidade. O renderer não controla o relógio neural nem altera a rede.

## Alternativas consideradas

- Filament Android diretamente: oferece controle máximo, mas exige implementar e manter manualmente a ponte de ciclo de vida, surface, câmera, render loop e recursos.
- Compose Canvas: apropriado para overlays 2D, mas não atende ao requisito de geometria e profundidade 3D reais.
- Unity/Godot: adicionariam runtime e complexidade desnecessários para uma única entidade 3D integrada ao app nativo.

## Consequências

- SceneView 4.18.0 é fixado no Version Catalog; os módulos Kotlin/JVM do core usam toolchain/bytecode JVM 17, alinhados aos módulos Android. O JDK usado para executar Gradle/AGP é uma decisão separada. O app declara OpenGL ES 3.0 como requisito de hardware para a renderização Filament.
- A geometria procedural permite iterar a identidade sem depender de um arquivo GLB externo.
- Materiais e recursos Filament precisam ter ciclo de vida explícito e ser liberados com a composição.
- O número de nódulos, conexões e partículas deve permanecer limitado e parametrizado até avaliação no Moto G06.
- Compatibilidade de GPU, fluidez, memória, consumo, temperatura e tamanho do APK permanecem gates de validação física/final.
- Nenhum build, teste automatizado, benchmark ou CI é executado nesta etapa; a validação permanece reservada ao gate final no Fedora e Moto G06.


## Revisão posterior — 2026-11-29

A primeira versão foi compilada, instalada e aberta no Moto G06. O usuário avaliou a composição como visualmente desorganizada, sem leitura esférica e aparentemente chapada. Por decisão explícita, a geometria procedural, nódulos, conexões e partículas foram removidos. A implementação ativa passou a usar Compose Canvas para desenhar somente olhos e boca animados.

Consequentemente, SceneView/Filament foi removido das dependências ativas de `:feature:entity` e do Version Catalog. Esta ADR permanece como registro da decisão e da tentativa técnica, não como orientação para a implementação atual. Uma nova solução 3D exige proposta visual e validação em dispositivo antes de reintroduzir dependências.