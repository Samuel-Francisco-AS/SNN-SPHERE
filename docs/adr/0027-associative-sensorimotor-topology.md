# ADR-0027 — Topologia associativa sensório-motora

- Estado: Aceito para validação experimental
- Data: 2026-11-30
- Decisores: mantenedores do SNN-SPHERE
- Implementação: etapa 2 na branch `feat/neural-plasticity-learning`

## Contexto

A etapa 1 fixou os papéis e as polaridades das 500 células, mas manteve a conectividade global aleatória. A análise causal anterior mostrou que caminhos topológicos amplos, especialmente via recorrência das próprias populações motoras, não demonstram uma rota associativa funcional. É necessário separar o perfil de topologia do perfil de dinâmica neural e organizar a transmissão sem inserir uma política de navegação.

## Decisão

Introduzir `NetworkTopologyProfile`, independente de `NetworkDynamicsProfile`, e adotar inicialmente `SPHERE_SENSORIMOTOR_V1` apenas quando um `NetworkPopulationLayout` explícito também for fornecido.

A topologia contém exclusivamente:

1. **Sensoriais → associativos:** fontes sensoriais excitatórias projetam estocasticamente para a população associativa; uma fonte sem conexão após a amostragem recebe um alvo associativo de fallback, garantindo entrada para cada célula sensorial.
2. **Recorrência associativa local:** fontes associativas excitatórias e inibitórias projetam para alvos associativos, com probabilidades separadas.
3. **Associativos → saídas motoras:** cada fonte associativa projeta para as quatro populações motoras. O fan-out por fonte é estratificado: a mesma quantidade de alvos é selecionada em cada grupo, com identidades aleatórias por seed.

Não são criadas conexões sensoriais diretas para saídas motoras, conexões entre populações motoras ou feedback motor-associativo nesta versão. O feedback poderá ser avaliado separadamente se os experimentos demonstrarem necessidade.

### Parâmetros iniciais

| Projeção | Probabilidade/fan-out |
| --- | ---: |
| Sensorial → associativo | 0,12 |
| Associativo E → associativo | 0,06 |
| Associativo I → associativo | 0,03 |
| Associativo E → cada saída | 4 alvos por fonte |
| Associativo I → cada saída | 2 alvos por fonte |

Os fan-outs motores decorrem de probabilidades candidatas de 0,15 (E) e 0,08 (I), arredondadas para o tamanho de 28 células por saída. Com os pesos iniciais de 1 nA (E) e 2 nA (I) do perfil COMBINED_DAMPING, isso produz totais de entrada assinados iguais nas quatro saídas e aproximadamente equilibrados entre excitação e inibição. Trata-se de equilíbrio estrutural inicial, não de calibração fisiológica nem garantia de atividade equilibrada durante a simulação.

A seleção de alvos é reproduzível por seed. Nenhuma modalidade sensorial é associada manualmente a uma direção motora.

## Critérios de aceite estrutural

- Toda conexão sensorial termina no núcleo associativo.
- A recorrência fica restrita ao núcleo associativo.
- As quatro populações motoras recebem projeções do núcleo associativo.
- Não existem conexões diretas sensorial-motoras, motor-motor ou motor-associativas nesta versão.
- Fan-out e soma de pesos assinados agregados são idênticos entre as quatro saídas no estado inicial.
- A topologia é determinística para a mesma seed e os mesmos perfis.
- Perfis topológicos explícitos exigem layout explícito; chamadas legadas sem perfil preservam a fábrica aleatória anterior.

## Limites e validação pendente

Os testes estruturais não demonstram que diferentes estímulos produzam padrões distinguíveis, transmissão causal eficaz ou comportamento adaptativo. A validação multivariada por neurônio pertence à etapa 4. A codificação sensorial contínua pertence à etapa 3. STDP, homeostase e modulação por recompensa permanecem desativadas no Android.

A topologia não prescreve respostas a bordas, obstáculos, posições ou velocidades. A simetria dos quatro grupos é apenas uma condição inicial, e a atividade neural pode divergir com a experiência e com a dinâmica estocástica.

## Consequências

- O estado aprendido da topologia anterior não pode ser restaurado sobre este grafo. O serviço Android usa novos arquivos de persistência dedicados à topologia `sphere-500-sensorimotor-topology-v1`; arquivos anteriores permanecem preservados.
- A fábrica genérica e as chamadas sem perfil topológico mantêm o comportamento legado.
- O custo de execução e o RTF não são critérios desta etapa e permanecem em trilha de profiling separada.
