# Neural Observatory — revisão de renderização e apresentação

**Data:** 2026-12-03  
**Branch:** `feat/neural-observatory-2d`  
**Commit de implementação:** `133d486fa0e01b227c3b4628a1c6839a4bef1b62`

## Objetivo

Melhorar legibilidade e custo de renderização da anatomia estrutural, sem alterar os dados ou a topologia neural.

## Implementação

A cena agora pré-resolve os endpoints das sinapses e constrói agregações por população de origem/destino e polaridade uma única vez por snapshot estrutural. O Canvas escolhe o nível de detalhe conforme o zoom:

- **Abaixo de 58%:** ligações agregadas entre centros de populações. Cada ligação carrega a contagem de sinapses reais daquele par e polaridade.
- **De 58% até menos de 125%:** amostra determinística de até 2.200 sinapses reais para reduzir chamadas de desenho.
- **A partir de 125%:** todas as sinapses individuais são elegíveis para desenho, respeitado o recorte espacial da câmera.

A interface informa o regime ativo. As conexões incidentes ao neurônio selecionado recebem destaque. Uma grade espacial discreta e ajustes de contraste ajudam na orientação visual. Os detectores de gesto usam chave estável, evitando reinicialização a cada mudança de câmera.

## Garantias de integridade

- Nenhum neurônio ou sinapse foi criado, removido ou alterado no modelo estrutural.
- A agregação é derivada das conexões reais e separada por direção entre populações e polaridade.
- A amostra intermediária é somente uma escolha de renderização; não altera o snapshot nem a topologia.
- A representação agregada não afirma que uma ligação de população seja uma sinapse individual.

## Validação pendente

A alteração foi publicada remotamente, mas ainda não foi compilada ou executada pelo mantenedor após este commit. São necessários teste de compilação, APK Debug, inspeção no Moto G06 em zoom distante/intermediário/próximo e medição de fluidez. O comportamento dos detectores de gesto e a seleção também precisam ser revalidados.

**Gate:** a Etapa 1 permanece em revisão; não iniciar a Etapa 2 até a validação no dispositivo.
