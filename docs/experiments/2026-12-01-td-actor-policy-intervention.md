# Intervenção experimental — Actor–Critic com política treinável por erro TD

- Data: 2026-12-01
- Estado: implementação isolada publicada; execução local pendente
- Runtime Android: **inalterado**

## Motivação

O runtime já possui um decoder competitivo (Actor/readout), um Critic TD(0) e encaminha o erro TD para modulação de elegibilidade/STDP. Porém, essa ligação não significa que o Critic altere diretamente a distribuição de ações: o decoder continua escolhendo com base nas taxas motoras, e os pesos do Critic não entram na seleção. O ensaio anterior demonstrou valor, não política.

## Decisão desta fatia

Adicionar `TdActorPolicy` em `:core:domain` como mecanismo experimental separado. Ele mantém preferências lineares por ação cardinal sobre as 13 features do estado do Critic e seleciona ações por uma distribuição softmax amostrada. Após a consequência ambiental, recebe o erro TD escalar e atualiza os parâmetros por gradiente de log-política com traços de elegibilidade:

`e_t = gamma * lambda * e_(t-1) + grad log pi(a_t|s_t)`

`theta <- clamp(theta + alpha * delta_t * e_t)`

O sinal TD positivo reforça a ação selecionada relativamente às alternativas; sinal negativo a enfraquece. A valência só aparece como uma feature contextual. Não existe regra codificada valência→ação, nem preferência motora inicial: a política começa uniforme.

O Actor possui snapshot/restauração em memória e limpa os traços transitórios ao restaurar. Isso não é ainda persistência em disco.

## Teste focal

`TdActorPolicyTest` usa um contextual bandit sintético determinístico (seed fixa). O ambiente fornece consequências distintas por contexto/ação; a política não conhece essa tabela. O ensaio verifica:
- distribuição inicial uniforme;
- aquisição de preferências por ação em dois contextos;
- redução de probabilidade após TD negativo;
- restauração exata do snapshot em memória;
- reversão das preferências após inversão da contingência.

O ambiente sintético não é a SNN nem o habitat físico. Um resultado positivo validará a regra de atualização e a capacidade de aprender uma política contextual neste harness, não a integração com o decoder spiking, a trajetória da Sphere ou a retenção entre reinicializações.

## Próxima integração, condicionada aos resultados

Após o teste focal passar, o passo seguinte é um harness fechado com Sphere-500 V3, Actor spiking, Critic TD e ambiente Beacon. A saída neural deve continuar sendo evidência observada; o Actor aprendido deve modular a escolha, sem substituir o sinal sensorial nem injetar comandos direcionais. Comparar Actor congelado versus treinável, múltiplas seeds, aquisição e reversão, e registrar probabilidades, ações, TD error, distância, recompensa e alterações de pesos.

A integração Android permanece bloqueada até evidência de ganho comportamental pareado e estabilidade. A persistência do Actor só deve ser conectada depois de sua política ser demonstrada no harness fechado.


## Correção de compilação (2026-12-01)

A primeira execução local reportou que o tamanho do snapshot estava declarado como constante usando `MotorAction.entries.size`, que não é uma expressão constante Kotlin. Corrigido para calcular `weightCount` a partir da quantidade de ações da instância. Nenhuma regra de aprendizagem foi alterada. A validação local deve ser repetida após atualizar a branch; ainda não há resultado de teste aprovado para esta intervenção.


## Correção do teste focal (2026-12-01)

A compilação seguinte identificou uma segunda falha introduzida no teste: a sequência literal `\\n` ficou dentro do comentário da chamada `resetEligibility()`, comentando inadvertidamente o bloco de reversão e provocando erros sintáticos em cascata. Corrigido o separador para uma quebra de linha real. Trata-se de defeito no código de teste, sem alteração na implementação do Actor. A execução do teste focal e da suíte do domínio continua pendente de confirmação local.


## Ajuste da validação de snapshot (2026-12-01)

A execução do teste focal passou pelas duas verificações de aquisição e falhou na comparação de probabilidades após snapshot/restauração. A causa foi um teste inconsistente: a instância restaurada usava temperatura softmax 0,25, enquanto a instância original usava 2,0. O snapshot contém os pesos aprendidos, não hiperparâmetros; temperaturas diferentes produzem probabilidades diferentes mesmo com pesos idênticos. A instância restaurada agora usa a mesma configuração da original. A falha não indicou defeito na aquisição nem corrupção do snapshot. A reversão ainda precisa ser validada após esta correção.
