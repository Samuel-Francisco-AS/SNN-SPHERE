# ADR-0002 — Modelo neural inicial e dinâmica de atividade

- Estado: **Aceito**
- Data: 2026-11-29

## Contexto

Precisamos começar com modelo simples o bastante para compreender e testar, mas capaz de demonstrar disparos, propagação sináptica e interação com estímulos.

## Decisão

A primeira versão usará neurônios LIF, sinapses excitatórias e inibitórias e topologia configurável com 200 neurônios como configuração de referência.

A atividade combinará atividade espontânea controlável por parâmetros/semente e estímulos externos entregues por uma API tipada do motor. O passo temporal será fixo e explícito. STDP e outras regras de plasticidade ficam fora da primeira versão.

## Alternativas

- Neurônios binários sem potencial: simples, porém menos úteis para observar integração temporal.
- Modelos biologicamente mais detalhados: custo de implementação e validação desproporcional ao estágio.
- Somente estímulos externos: não demonstra dinâmica espontânea.
- Somente atividade espontânea: não permite estudar resposta controlada.

## Consequências

Modelo compreensível, observável e testável. LIF é abstração simplificada; 200 neurônios não implicam inteligência, consciência ou cognição geral. Grupos e parâmetros serão experimentais, não biologicamente validados.
