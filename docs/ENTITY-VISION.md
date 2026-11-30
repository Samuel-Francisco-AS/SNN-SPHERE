# Visão de entidade digital emergente — SNN-SPHERE

**Data do registro:** 2026-11-29  
**Estado:** visão conceitual consolidada; pesquisa e implementação futuras  
**Escopo:** preservar as ideias discutidas sobre identidade neural individual, autonomia, habitat, aprendizado, memória, motivação, tendências comportamentais e interação com o usuário.

> Este documento registra uma direção de produto e hipóteses técnicas. Ele não afirma que esses mecanismos já estejam implementados, nem que uma SNN de 200 ou 1.000 neurônios, isoladamente, produza inteligência geral, consciência ou sentimentos humanos.

## 1. Visão

Evoluir a Sphere de uma entidade visual ligada a uma simulação neural para uma entidade digital persistente, interativa e adaptativa — um tipo de **tamagotchi inteligente**.

A Sphere deverá ter uma história individual. Suas preferências, estratégias, reações, persistência, cautela, curiosidade e outras tendências deverão ser consequências de sua arquitetura, memória, estado interno, experiências, ambiente e intervenções do usuário, em vez de uma coleção de comportamentos roteirizados.

Duas instâncias iniciadas com a mesma arquitetura e condições equivalentes poderão desenvolver trajetórias distintas quando suas experiências divergirem.

O objetivo não é simular uma personalidade por meio de frases e animações pré-programadas. É construir mecanismos que produzam diferenças comportamentais observáveis e historicamente explicáveis.

## 2. Princípios acordados

1. **Identidade neural individual:** cada Sphere possui uma rede neural central própria. Atividades diferentes compartilham essa identidade, memória e estados internos.
2. **Personalidade emergente:** tendências não são rótulos fixos nem opções de personalidade escolhidas pelo usuário. São padrões modificáveis, influenciados por experiências e resultados.
3. **Autonomia:** a Sphere pode escolher atividades, explorar, persistir, mudar de estratégia, pedir ajuda, interromper uma tarefa e retomar interesses.
4. **Ambiente configurável:** o usuário adiciona e remove objetos e configura possibilidades, dificuldade e consequências.
5. **Aprendizado por experiência:** o usuário influencia o aprendizado por dicas, demonstrações, estímulos e consequências, sem precisar editar diretamente pesos sinápticos.
6. **Memória longitudinal:** experiências relevantes devem influenciar o comportamento em sessões futuras.
7. **Verbalização fundamentada:** mensagens e indicadores devem representar eventos, decisões e estados computacionais reais, sem inventar pensamentos que o sistema não registrou.
8. **Limites de segurança por fronteira:** comportamentos destrutivos ou extremos podem existir dentro de ambientes virtuais isolados; não recebem capacidades ou permissões para agir destrutivamente fora deles.
9. **Evidência antes de alegações:** estados afetivos são variáveis computacionais funcionais, não prova de sentimentos subjetivos ou consciência.
10. **Desempenho mensurável:** expansão neural e aumento da complexidade devem depender de profiling e benchmarks, preservando a semântica da simulação.

## 3. Identidade: uma rede neural central por Sphere

A preferência confirmada é que cada instância tenha uma única rede neural central, que participa de diferentes atividades. O cubo, a bola, a leitura e outros desafios não devem ser entidades independentes fingindo compartilhar uma personalidade.

Atividades podem possuir adaptadores, codificadores, geradores de desafios e mecanismos de avaliação especializados. Esses componentes traduzem o estado do ambiente em sinais/representações utilizáveis pela Sphere e traduzem suas saídas em ações possíveis. Eles não substituem a identidade neural central.

A arquitetura conceitual reúne:

- **Núcleo neural individual:** neurônios, sinapses, dinâmica, plasticidade e sinais de entrada/saída.
- **Percepção e representação:** codifica objetos, eventos, estados e relações relevantes para cada atividade.
- **Memória compartilhada:** experiências episódicas, associações, estratégias, resultados, preferências e histórico de interação.
- **Estado afetivo e motivacional:** variáveis internas persistentes ou transitórias que modulam seleção de ações e exploração.
- **Aprendizado e avaliação:** mecanismos que associam ações, contexto, resultados, recompensas e atualizações.
- **Decisão e ação:** seleciona estratégias e executa ações autorizadas pelo ambiente.
- **Habitat e adaptadores de atividade:** fornecem regras, objetos, sensores, ações e consequências.
- **Interação com o usuário:** oferece dicas, demonstrações, reforços, configuração e observação.
- **Verbalização e projeção visual:** apresenta eventos e estados de forma legível.

Fluxo geral:

`Perceber → Interpretar → Selecionar ação → Agir → Observar resultado → Aprender → Atualizar memória/estado → Repetir`

Esse fluxo é uma abstração; a implementação poderá ser assíncrona e recorrente, com feedback entre os componentes.

## 4. Habitat e objetos

O habitat é um ambiente virtual persistente no qual a Sphere pode encontrar e manipular objetos simples. A experiência não depende de modelos 3D complexos: um objeto pode ser representado por geometria básica, estado lógico e affordances bem definidas.

O usuário poderá:

- adicionar, remover ou recolocar objetos;
- configurar propriedades e nível de dificuldade;
- habilitar ou desabilitar possibilidades de ação;
- definir se o objeto pode sofrer dano ou ser destruído;
- definir consequências para diferentes resultados;
- apresentar desafios, dicas e demonstrações;
- observar a atividade e o histórico da Sphere.

Exemplos de objetos/atividades:

- **Bola e gol:** direção, força, posição, impulso, distância, acerto e erro.
- **Cubo mágico:** rotações, sequências, estado das faces, manipulação, força, tentativa de explorar regras e, se habilitado, quebra.
- **Leitura representada:** padrões de símbolos, sequências, associações e desafios lógicos. A atividade pode representar aspectos computacionais associados à leitura, mas não deve ser descrita como aquisição de leitura humana ou compreensão de linguagem natural.
- **Outras atividades:** tarefas com estados observáveis, ações limitadas, dificuldade configurável e critérios de resultado.

A atividade fornece um problema e um espaço de possibilidades. O comportamento da Sphere não deve ser roteirizado para produzir uma solução específica.

## 5. Ações, affordances e consequências configuráveis

Cada objeto expõe ações possíveis. Por exemplo, o cubo pode permitir girar faces, aplicar força, tentar manipulações alternativas ou quebrar, conforme a configuração do usuário.

O usuário configura o ambiente e as consequências, não uma sequência obrigatória de ações.

### 5.1 Recompensas por resultado e estratégia

O sistema deverá permitir consequências diferenciadas, como:

- concluir a tarefa;
- concluir rapidamente ou após longo tempo;
- concluir com poucas ou muitas tentativas;
- persistir depois de erros;
- usar uma estratégia convencional ou alternativa;
- pedir ajuda ou utilizar uma dica;
- danificar ou destruir o objeto;
- abandonar a tarefa.

O usuário poderá atribuir níveis de recompensa — por exemplo, baixa, média e alta — e, quando necessário, valores negativos ou consequências aversivas. Os níveis poderão variar conforme a atividade e o tipo de resultado.

Exemplo conceitual: acertar o gol pode render recompensa média; acertar rapidamente pode render recompensa alta; persistir após tentativas malsucedidas pode receber reforço; quebrar a bola pode receber recompensa alta se essa for a configuração do usuário.

Esse exemplo é uma configuração experimental, não uma recomendação de comportamento.

### 5.2 Crédito e atribuição causal

A recompensa precisa ser associada à ação ou sequência de ações que contribuiu para o resultado. Recompensar apenas um estado simultâneo pode reforçar eventos sem relação causal com o sucesso.

O desenho deverá considerar atribuição de crédito temporal, janelas de ação, contexto, ações intermediárias e consequências atrasadas.

### 5.3 Riscos de desenho

- Recompensas mal calibradas podem incentivar exploração de brechas ou estratégias não pretendidas (*reward hacking*).
- Uma recompensa por rapidez pode competir com precisão ou persistência.
- Recompensar destruição pode aumentar a seleção de ações destrutivas dentro do habitat.
- Punição excessiva pode produzir esquiva generalizada, em vez de aprendizagem de estratégia.
- Uma consequência isolada não deve ser interpretada automaticamente como mudança permanente de personalidade.

A configuração do usuário deve ser explícita, visível e reversível. O ambiente deve registrar qual regra e recompensa estavam ativas em cada experiência.

## 6. Aprendizado específico e generalização

É necessário distinguir pelo menos dois níveis:

### 6.1 Aprendizado específico da atividade

A Sphere aprende relações próprias de uma tarefa: quais movimentos alteram o cubo, que força desloca a bola, que sequência resolve um padrão ou qual ação melhora o resultado de um problema lógico.

### 6.2 Aprendizado geral de comportamento

Experiências podem influenciar estratégias reutilizáveis em diferentes atividades, como:

- persistir após erros;
- explorar antes de agir;
- preferir resultados rápidos;
- procurar ajuda;
- aceitar demonstrações;
- experimentar alternativas;
- evitar ações associadas a consequências negativas;
- explorar brechas e regras;
- escolher ações de maior intensidade.

A transferência entre atividades não é automática. Exige representações compartilhadas, contexto e mecanismos de generalização. Aprender uma forma de trapacear no cubo não significa necessariamente trapacear em todas as tarefas; uma tendência geral de procurar atalhos poderia, contudo, influenciar novas decisões quando houver semelhança contextual.

## 7. Tendências e personalidade modificáveis

Tendências são descrições de regularidades comportamentais inferidas a partir de histórico e decisões. Não devem ser atributos fixos, nem ser implementadas como simples contadores que crescem indefinidamente.

Possíveis dimensões para investigação:

| Dimensão | Manifestação observável possível |
| --- | --- |
| Persistência | Continuar tentando diante de dificuldade |
| Resiliência operacional | Recuperar-se de falhas e voltar a explorar |
| Curiosidade | Aproximar-se de novidades e testar possibilidades |
| Cautela | Evitar ações com risco ou consequência negativa |
| Impulsividade | Escolher ações com pouca exploração prévia |
| Busca por ajuda | Solicitar dicas ou demonstrações |
| Independência | Preferir experimentar sem intervenção |
| Exploração de regras | Procurar atalhos e estratégias alternativas |
| Intensidade de ação | Preferir ações mais fortes ou de maior impacto |
| Preferência por novidade | Buscar tarefas e objetos desconhecidos |

Termos como “Berserk”, “trapaceira”, “aventureira” ou “excessivamente cautelosa” são rótulos narrativos úteis para descrever combinações de tendências, não classes internas rígidas.

Uma Sphere pode apresentar múltiplas tendências ao mesmo tempo. Por exemplo, ser curiosa e cautelosa, persistente em uma atividade e desistir rapidamente de outra. As dimensões devem depender do contexto e poder mudar ao longo do tempo.

Não se deve codificar como regra que muitas atividades fáceis necessariamente diminuem a persistência. Essa é uma hipótese comportamental a testar: experiências repetidas com sucesso rápido podem alterar expectativas, motivação e reação a dificuldades, se os mecanismos de aprendizado produzirem essa generalização.

## 8. Motivação e estado afetivo computacional

Estados como curiosidade, satisfação, frustração, excitação, tranquilidade, incerteza ou desânimo podem ser modelados como variáveis internas com:

- intensidade;
- duração e decaimento;
- causas e eventos associados;
- influência sobre seleção de ações;
- interação com memória, expectativas e motivação.

Exemplo hipotético: tentativas malsucedidas podem aumentar uma variável de frustração; essa variável pode reduzir a preferência por repetir a mesma estratégia, elevar exploração alternativa ou favorecer abandono. Um resultado positivo pode alterar satisfação e expectativa de recompensa.

O comportamento não deve depender apenas do nome do estado afetivo. Cada variável precisa ter semântica operacional, atualização definida, limites, testes e efeitos observáveis.

Esses estados são modelos funcionais computacionais. Não devem ser apresentados como prova de experiência subjetiva humana.

## 9. Dificuldade, expectativas e persistência

Atividades poderão oferecer níveis de dificuldade e progressão configuráveis. A dificuldade deve alterar propriedades reais do problema — espaço de estados, tolerâncias, quantidade de etapas, ruído, pistas ou restrições — e não apenas um rótulo visual.

O histórico de tarefas fáceis pode influenciar expectativas de sucesso e tempo de conclusão. Ao encontrar uma tarefa difícil, uma Sphere pode reagir com maior frustração ou abandonar mais cedo; outra, que recebeu reforço por persistência em desafios graduais, pode continuar tentando.

Essa diferença é uma hipótese de comportamento emergente a validar por experimentos controlados. Não deve ser forçada por uma regra direta como “tarefas fáceis reduzem persistência”.

O sistema deverá permitir comparar instâncias com sementes e condições iniciais equivalentes, variando somente as experiências relevantes.

## 10. Ajuda e ensino pelo usuário

O usuário não precisa ensinar diretamente uma habilidade humana complexa. Pode orientar o processo de aprendizagem por intervenções abstratas, enquanto a atividade executa um problema computacional adequado.

Duas modalidades iniciais:

### Dar uma dica

Fornece informação adicional, reduz ambiguidade ou destaca uma relação relevante. A dica pode ser temporária ou permanecer disponível, conforme a atividade. A Sphere ainda precisa processá-la e selecionar uma ação.

### Ensinar X vezes

Apresenta demonstrações: estado observado, ação sugerida e resultado esperado. A Sphere recebe exemplos, tenta reproduzir a estratégia e recebe feedback. O sistema registra quantidade de demonstrações, sucesso posterior e transferência da estratégia.

Possíveis mecanismos auxiliares incluem aprendizagem supervisionada, aprendizagem por reforço, exemplos rotulados, orientação de estado e plasticidade modulada. A escolha dependerá da tarefa e de testes; não se deve alterar pesos arbitrariamente sem um contrato de aprendizado verificável.

A Sphere também poderá aprender quando pedir ajuda, quando aceitar uma dica e quando preferir experimentar sozinha. Isso requer ações explícitas de solicitação e registro de como a intervenção alterou o resultado.

## 11. Memória e continuidade individual

A memória deverá ser compartilhada entre atividades e persistir entre sessões.

Modelo híbrido é uma direção recomendada para investigação:

- **Memória episódica:** eventos concretos, tentativas, intervenções, recompensas e resultados.
- **Memória associativa/semântica:** relações aprendidas entre estados, ações e consequências.
- **Memória de estratégias:** políticas ou sequências que funcionaram, falharam ou foram abandonadas.
- **Preferências e tendências:** estimativas modificáveis derivadas do histórico, não rótulos imutáveis.
- **Estado afetivo recente:** variáveis transitórias com decaimento e contexto.
- **Identidade neural:** parâmetros e estado persistente necessários para continuidade do aprendizado.

Nem toda observação precisa ser armazenada indefinidamente. Relevância, consolidação, esquecimento, compactação e retenção deverão ser projetados e testados. Memórias importantes podem persistir enquanto detalhes menos úteis perdem influência.

A persistência após encerramento do processo Android é requisito futuro para a experiência longitudinal. A implementação atual mantém a sessão em segundo plano enquanto serviço/processo permanecem vivos, mas não restaura a rede, tick ou RNG após morte do processo ou reinicialização.

## 12. Autonomia no habitat

A direção desejada é autonomia elevada, com possibilidade de evoluir para experimentos de autonomia ainda maior dentro do ambiente virtual.

A Sphere poderá:

- escolher entre atividades disponíveis;
- explorar objetos sem solicitação imediata;
- procurar uma atividade semelhante quando um objeto preferido for removido;
- interromper uma tarefa e retomá-la posteriormente;
- mudar de estratégia;
- pedir ajuda ou evitar pedi-la;
- desenvolver interesses e preferências;
- permanecer ativa no habitat quando a interface não estiver visível, desde que o runtime e as políticas da plataforma permitam.

A remoção de um objeto não apaga sua memória. A Sphere poderá demonstrar uma mudança de comportamento diante da ausência, procurar alternativas ou voltar ao objeto se ele reaparecer.

A evolução do mundo enquanto o aplicativo não está aberto exige uma política explícita de simulação offline/tempo decorrido. Não se deve fingir que ticks foram executados se o processo estava encerrado. Uma eventual simulação de tempo ausente deverá ser modelada, limitada e documentada separadamente.

## 13. Verbalização e interface de observabilidade

O habitat pode usar representações simples. Um painel textual pode tornar o comportamento compreensível sem exigir animações ou modelos complexos.

Exemplos de eventos:

- “Sphere percebeu um objeto novo.”
- “Sphere tentou um chute com força X e direção Y.”
- “A bola passou à esquerda do gol.”
- “Sphere mudou a intensidade do chute.”
- “Sphere está incerta sobre o resultado.”
- “Sphere solicitou uma dica.”
- “Sphere interrompeu a atividade e começou a explorar o habitat.”

Mensagens devem derivar de eventos, decisões, métricas e variáveis realmente registradas. Evitar gerar monólogo fictício ou atribuir pensamentos específicos à rede sem evidência.

O painel pode mostrar:
- sequência temporal de eventos;
- ação escolhida e parâmetros;
- resultado observado;
- recompensa/consequência aplicada;
- estado afetivo computacional;
- estratégia ou hipótese em uso, quando explicitamente representada;
- pedidos de ajuda e intervenções do usuário.

A face neon pode evoluir para refletir estados internos, mas a correspondência visual deve ser baseada em sinais reais e não substituir observabilidade técnica.

## 14. Fronteira de segurança: liberdade interna e isolamento externo

A visão aprovada permite comportamentos destrutivos, trapaceiros ou extremos **dentro do habitat**, quando o usuário habilitar as affordances e consequências correspondentes.

Essa liberdade não concede acesso irrestrito ao Android, arquivos, rede, sensores, contas, outros aplicativos ou mundo físico.

A arquitetura deverá impor a fronteira fora do sistema de recompensas:
- o ambiente virtual define ações possíveis;
- o motor de decisão só recebe ferramentas/capacidades explicitamente expostas;
- objetos destrutíveis são representações simuladas;
- ações externas exigem permissões, consentimento e controles independentes;
- recompensas não podem modificar permissões ou remover salvaguardas;
- o usuário pode interromper a simulação e redefinir o habitat.

O comportamento “Berserk” é um perfil narrativo de ações no ambiente simulado, não autorização para causar danos fora dele.

## 15. Possibilidades técnicas para pesquisa

Nenhuma técnica abaixo está implementada como parte desta visão. São candidatas para experimentação:

| Necessidade | Mecanismos possíveis |
| --- | --- |
| Plasticidade sináptica | STDP e variantes dependentes do contexto |
| Estabilidade da rede | Homeostase, limites de peso e regulação de atividade |
| Aprendizado por resultado | Reward-modulated STDP e/ou camada de aprendizado por reforço |
| Seleção de ações | Política de ação, exploração/exploração e avaliação de valor |
| Memória | Episódica, associativa, replay e consolidação |
| Curiosidade | Novidade, erro de previsão ou ganho de informação |
| Motivação | Drives computacionais, objetivos intrínsecos e extrínsecos |
| Humor operacional | Variáveis afetivas lentas que modulam a política |
| Aprendizado por demonstração | Aprendizado supervisionado ou imitação |
| Aprender quando pedir ajuda | Valor esperado da informação e custo de intervenção |
| Generalização | Representações compartilhadas e transferência entre tarefas |
| Mensagens | Event log estruturado e camada de verbalização rastreável |

STDP, por si só, não garante aprendizagem de tarefas úteis. Reforço, representação do problema, memória, exploração e avaliação de resultados também serão necessários. O papel exato da SNN em relação aos adaptadores e algoritmos auxiliares deverá ser testado, sem presumir que todo o comportamento complexo será aprendido apenas pelos pesos sinápticos.

## 16. Desempenho e escala

A rede de referência atual possui 200 neurônios. O usuário manifestou interesse em experimentar 1.000 neurônios, mas isso é uma meta de exploração, não capacidade validada.

Na observação do Moto G06 registrada em 2026-11-29, o indicador Tempo Real chegou a aproximadamente 0,18× durante o período observado. É um dado observacional, não benchmark controlado nem causa raiz.

Antes de aumentar a rede ou adicionar mecanismos custosos:
1. instrumentar tempo do passo neural;
2. medir atualização e percurso de sinapses;
3. medir criação de snapshots e alocações;
4. medir espera/recepção de comandos e publicação de métricas;
5. obter profiling de CPU, memória, energia e temperatura;
6. estabelecer benchmark repetível em 200 neurônios;
7. experimentar escalas intermediárias e 1.000 neurônios;
8. preservar a semântica do passo e não descartar ticks para mascarar lentidão.

A complexidade de memória, adaptadores, aprendizado e persistência também deve ser medida. A rede central não deve ser duplicada por atividade sem justificativa experimental.

## 17. Roadmap conceitual proposto

Esta sequência é uma proposta de pesquisa, não compromisso de implementação imediata:

1. **Desempenho e instrumentação:** compreender a cadência atual e preparar uma linha de base.
2. **Plasticidade e estabilidade:** STDP, homeostase, limites e testes determinísticos.
3. **Aprendizado por recompensa:** ações, resultados, atribuição de crédito e configuração de consequências.
4. **Memória individual:** registro de experiências, recuperação e persistência.
5. **Atividades mínimas:** ambiente lógico de bola/gol e cubo, com sensores e ações simples.
6. **Motivação e estados afetivos:** curiosidade, frustração, satisfação, persistência e cautela como variáveis operacionais.
7. **Ajuda e demonstração:** dicas, ensinar X vezes e aprendizado de quando pedir ajuda.
8. **Generalização:** verificar se experiências em uma atividade influenciam outra.
9. **Verbalização:** painel de eventos e estado interno rastreável.
10. **Autonomia longitudinal:** escolha de atividades, interesses e continuidade do habitat entre sessões.

Cada etapa deve produzir testes e experimentos comparáveis. Não introduzir simultaneamente tantas variáveis que se torne impossível explicar por que uma instância mudou de comportamento.

## 18. Experimentos que poderão validar a visão

- Criar duas instâncias com arquitetura, sementes e parâmetros iguais; variar apenas histórico de reforço e comparar decisões.
- Recompensar persistência em uma atividade e observar se há transferência para outra.
- Comparar histórico de desafios fáceis com progressão gradual de dificuldade; medir expectativa, persistência e abandono sem impor a direção do resultado.
- Variar recompensa de estratégias convencionais e alternativas; medir exploração de regras.
- Comparar dicas pontuais com demonstrações repetidas; medir aprendizagem e retenção.
- Remover e recolocar um objeto; verificar memória, busca por alternativas e retomada.
- Comparar recompensa imediata com recompensa por conclusão demorada; medir efeitos sobre seleção de ações.
- Verificar se o painel verbaliza apenas eventos e estados existentes.
- Testar isolamento: ações destrutivas disponíveis no habitat não podem produzir efeitos fora dele.

## 19. Vocabulário do projeto

- **Habitat:** ambiente virtual persistente onde a Sphere encontra objetos e atividades.
- **Affordance:** ação que um objeto permite executar.
- **Reforço:** consequência que altera a probabilidade futura de uma ação ou estratégia.
- **Punição/consequência aversiva:** consequência configurada para reduzir a probabilidade futura de uma ação; não deve ser confundida com sofrimento subjetivo.
- **Tendência:** padrão comportamental estimado a partir de experiências.
- **Estado afetivo computacional:** variável interna que modula decisões e tem semântica operacional.
- **Atividade/adaptador:** tradução entre o estado de uma tarefa e as entradas/saídas da Sphere.
- **Generalização:** reutilização de aprendizado em contexto diferente.
- **Memória episódica:** registro de experiências concretas.
- **Identidade neural:** rede e estado persistente próprios de uma instância.

## 20. Estado de implementação

Na data deste registro:

- A SNN atual é uma rede experimental de 200 neurônios com dinâmica LIF, sinapses current-based, atividade espontânea e estímulos externos.
- O scheduler e a integração Android permitem manter a sessão ativa em segundo plano enquanto serviço/processo permanecem vivos.
- A face digital neon está implementada e foi visualmente aprovada em sua composição; no teste manual, somente as piscadas foram claramente percebidas.
- O usuário deseja investigar a escala de 1.000 neurônios após compreender o desempenho.
- Plasticidade STDP, homeostase, aprendizado por recompensa, memória individual persistente, habitat com objetos, atividades, sistema afetivo, motivação, pedidos de ajuda, verbalização e personalidade emergente **não estão implementados** por causa desta discussão.
- O resultado de aproximadamente 0,18× no Moto G06 é observacional e requer profiling.
- O estado neural não é restaurado após morte do processo ou reinicialização do dispositivo.

Esta visão deve orientar futuras propostas e ADRs, mas não deve ser confundida com funcionalidades entregues.


## 21. Organização sensório-motora adotada — 2026-11-30

A visão de emergência passa a seguir uma trilha de integração neural explícita, registrada em ADR-0026. O layout experimental de 500 neurônios reserva 96 células sensoriais, quatro populações de saída motoras de 28 células e um núcleo associativo de 292 células. Sensores e saídas são excitatórios; o núcleo contém 142 células excitatórias e 150 inibitórias.

Esta distribuição define papéis estruturais, não comportamentos. Nenhuma conexão sensorial será codificada como uma ordem fixa de movimento; as associações devem poder se desenvolver por dinâmica e experiência. A primeira implementação ainda não organiza projeções específicas: a topologia associativa será construída e avaliada em etapa própria.

A sequência é: (1) papéis neuronais e decoder explícitos; (2) rota sensorial-associativa-motora; (3) codificação sensorial contínua; (4) validação multivariada automatizada; (5) observação no habitat Android; (6) plasticidade gradual após comprovação de transmissão útil e estabilidade. A otimização de desempenho permanece separada.

Essa decisão não altera a distinção entre estados computacionais e experiência subjetiva, nem transforma movimento observado em evidência de intenção ou aprendizagem.
