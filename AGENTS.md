# AGENTS.md — SNN-SPHERE

Define as regras de colaboração para agentes e contribuidores. Consulte também a documentação em docs/.

## Mandato

Construir uma plataforma Android experimental de Spiking Neural Networks, com motor neural modular, observabilidade e uma entidade visual. Priorizar clareza científica, reprodutibilidade, baixo acoplamento e evolução sustentável.

## Regras obrigatórias

1. Leia a documentação relevante e o estado atual da branch antes de alterar arquivos.
2. Não trate propostas documentadas como funcionalidades já implementadas.
3. Não introduza dependências, serviços, permissões ou execução em segundo plano sem justificativa.
4. O motor neural não pode depender de Android, Compose, Activity, ViewModel, Room ou APIs de UI.
5. A UI representa o estado publicado pelo domínio; não modifica implicitamente o estado neural.
6. Não afirme que o sistema é consciente, senciente, possui emoções reais ou inteligência humana.
7. Não faça operações destrutivas, force-push ou publicação de release sem autorização.
8. Não registre dados pessoais ou conteúdo sensível de estímulos sem necessidade.
9. Não altere licença, arquitetura ou formato persistido sem decisão documentada.
10. Diferencie build, testes automatizados, benchmark, teste em dispositivo e aceite visual.

## Processo

- Prefira mudanças pequenas, revisáveis e acompanhadas de testes.
- Para mudanças arquiteturais, crie ou atualize um ADR.
- Declare objetivo, arquivos afetados, testes executados, resultados e limitações.
- Avalie manutenção, tamanho, licença, compatibilidade e custo de runtime de novas dependências.
- Não faça merge ou publique release sem autorização específica.

## Definição de pronto

Uma mudança está pronta somente quando o escopo declarado foi implementado, os testes proporcionais foram executados, os resultados estão descritos com precisão e a documentação correspondente está atualizada. Um build bem-sucedido não equivale a aceite visual ou de desempenho em aparelho físico.
