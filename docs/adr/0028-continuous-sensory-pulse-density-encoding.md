# ADR-0028 — Codificação sensorial contínua por densidade temporal de pulsos

- Estado: Aceito para validação experimental
- Data: 2026-11-30
- Decisores: mantenedores do SNN-SPHERE
- Implementação: etapa 3 da trilha sensório-motora

## Contexto

O encoder espacial convertia cada intensidade normalizada em um número inteiro de neurônios recrutados por canal: `(intensidade × neurôniosPorCanal).toInt()`. Com oito neurônios por canal, qualquer sinal abaixo de 0,125 recrutava zero células. A velocidade observada de 0,006–0,008 unidades normalizadas/s, diante de `maximumSpeed=0,42`, produzia intensidades de aproximadamente 0,014–0,019 e era completamente descartada.

O contrato atual do scheduler agenda um estímulo com uma corrente comum para um conjunto de IDs. Não oferece, neste ponto, uma corrente analógica individual por canal ou por neurônio. Alterar o contrato do motor e aumentar os 32 nA sensoriais ampliaria o escopo e poderia introduzir uma nova variável na dinâmica.

## Decisão

Substituir a quantização truncada por **densidade temporal de pulsos (pulse-density / error-diffusion coding)** no domínio `:core:domain`:

1. Cada canal mantém um acumulador fracionário independente, inicializado em zero.
2. A cada amostra, soma-se `intensidade × neuronsPerChannel` ao acumulador.
3. A parte inteira determina quantas células do prefixo estável da população são recrutadas naquela amostra.
4. A fração restante é carregada para a próxima amostra.
5. `encodeDetailed` também expõe a intensidade normalizada original por canal, sem a quantizar.
6. `reset()` limpa os acumuladores para iniciar uma nova sequência sensorial.

O serviço continua agendando os mesmos estímulos de 32 nA e duração correspondente aos ticks observados. A codificação muda a densidade temporal com que as células são recrutadas, não a amplitude da corrente nem o mapeamento sensorial→motor.

## Propriedades esperadas

- A soma do erro de quantização por canal permanece limitada a menos de uma célula em qualquer prefixo temporal, desde que as amostras sejam processadas em ordem.
- Sinais menores que 1/8 deixam de ser permanentemente descartados: acumulam fração e produzem recrutamento esparso ao longo das amostras.
- Canais não compartilham acumuladores; atividade em uma modalidade não consome o orçamento de outra.
- A intensidade contínua permanece disponível para análise e diagnósticos, independentemente do número inteiro recrutado em uma amostra.
- O padrão de recrutamento continua determinístico para a mesma sequência de estados.

## Alternativas consideradas

- **Arredondamento imediato:** reduz o limiar, mas cria saltos e viés de quantização próximo aos pontos médios; não preserva bem a média temporal.
- **Corrente proporcional à intensidade:** seria uma codificação analógica direta, mas exige estender o contrato de estímulos para correntes por alvo/canal e recalibrar a interação com a dinâmica. Fica como alternativa futura.
- **Aumentar a corrente fixa de 32 nA:** rejeitado; não recupera a informação que o encoder descarta e pode aumentar o risco de saturação.
- **Ativar STDP ou recompensa:** fora do escopo; transmissão e estabilidade ainda precisam ser medidas.

## Consequências e limites

- O encoder torna-se stateful e deve ser chamado serialmente na ordem temporal das amostras. O uso atual pelo coletor único do serviço satisfaz essa condição.
- A frequência física dos pulsos depende da cadência de amostragem do serviço e do RTF. O teste de domínio valida preservação matemática da média, não a taxa efetiva de transmissão na rede Android.
- A primeira célula do prefixo continua sendo recrutada com maior frequência que as demais em sinais muito fracos. O layout garante que a população sensorial seja excitatória, mas a etapa 4 ainda deve avaliar padrões por neurônio e possíveis vieses.
- O método não prova que a rede responde ao sinal nem que diferencia velocidades em atividade associativa/motora.
- A corrente sensorial fixa, a topologia, os perfis de dinâmica, o decoder e os mecanismos de plasticidade não foram alterados.
