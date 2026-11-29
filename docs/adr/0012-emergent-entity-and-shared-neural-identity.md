# ADR-0012 — Identidade neural central e personalidade emergente por experiência

- **Estado:** Aceito como direção arquitetural; mecanismos de aprendizado permanecem sujeitos a experimentação
- **Data:** 2026-11-29

## Contexto

A visão do SNN-SPHERE evolui de uma simulação neural visual para uma entidade digital persistente, capaz de participar de atividades em um habitat, acumular experiências, desenvolver preferências e modificar tendências comportamentais ao longo do tempo.

O usuário confirmou que deseja uma rede neural central por Sphere, com memória e estados internos compartilhados entre atividades. Também deseja que comportamentos dentro do habitat possam variar amplamente — inclusive destrutivos ou orientados a explorar regras — conforme affordances, recompensas, punições e histórico.

## Decisão

1. Cada instância da Sphere terá uma identidade neural central própria.
2. Atividades terão adaptadores especializados para percepção, ações, regras e avaliação, mas não redes independentes que substituam a identidade central.
3. Memória, estado afetivo computacional, motivação e tendências serão compartilhados entre atividades, com contexto suficiente para evitar generalização indiscriminada.
4. Personalidade será tratada como conjunto modificável de regularidades comportamentais emergentes da interação entre arquitetura, experiências, memória, recompensas, estado interno e ambiente.
5. O usuário configurará o ambiente, dificuldade, affordances e consequências, e poderá oferecer dicas e demonstrações. Essas intervenções influenciarão o aprendizado, mas não determinarão diretamente cada ação.
6. A liberdade de comportamento destrutivo ou extremo fica confinada ao habitat virtual. Permissões e salvaguardas externas permanecem independentes do sistema de recompensa.
7. Mensagens sobre atividade e estados internos deverão derivar de eventos e variáveis registrados, sem alegações não fundamentadas sobre pensamentos ou sentimentos subjetivos.

## Consequências

### Positivas

- Experiências em uma atividade poderão influenciar outras atividades.
- Instâncias com histórias diferentes poderão desenvolver trajetórias comportamentais diferentes.
- O modelo favorece memória longitudinal, autonomia e aprendizado cumulativo.
- A interface pode permanecer visualmente simples, enquanto o ambiente e o painel de eventos expressam complexidade comportamental.

### Custos e riscos

- Arquitetura mais complexa: atribuição de crédito, memória, estabilidade, generalização e observabilidade precisarão de contratos próprios.
- Recompensas mal calibradas podem gerar exploração de brechas (*reward hacking*) ou comportamentos não pretendidos.
- Tendências compartilhadas exigem contexto e mecanismos de generalização testáveis.
- Persistência individual aumenta requisitos de armazenamento, migração e recuperação.
- Uma rede central não garante, por si só, capacidade de aprender tarefas complexas; adaptadores e mecanismos auxiliares podem ser necessários.
- A escala de 1.000 neurônios não está validada. A observação de aproximadamente 0,18× em 200 neurônios no Moto G06 torna profiling uma etapa anterior à expansão.

## Alternativas consideradas

- Uma rede independente por atividade: rejeitada como direção principal porque fragmenta a identidade e reduz transferência de experiências.
- Comportamentos e personalidades roteirizados: rejeitados porque não atendem ao objetivo de diferenças emergentes baseadas no histórico.
- Usuário editar diretamente pesos sinápticos: não adotado como interação principal; priorizar dicas, demonstrações e consequências interpretáveis.

## Limites da decisão

Este ADR registra uma direção arquitetural, não a implementação de STDP, homeostase, aprendizado por reforço, memória persistente, autonomia ou estados afetivos. A seleção de algoritmos e sua integração deverá ser respaldada por protótipos, testes e medições.

Os estados afetivos são variáveis computacionais funcionais, não afirmações de experiência subjetiva. A autonomia discutida não concede acesso irrestrito ao sistema operacional ou ao mundo externo.
