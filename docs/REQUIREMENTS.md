# Requisitos do SNN-SPHERE

**Estado:** requisitos atualizados em 2026-11-30 para explicitar papéis neuronais, layout sensório-motor de 500 células e readout motor tipado.

## 1. Objetivo

Construir um aplicativo Android experimental que execute uma Spiking Neural Network localmente e apresente seus estados por meio de uma entidade visual e ferramentas de inspeção. O produto é uma plataforma de experimentação em dinâmica neural, não uma alegação de consciência artificial.

## 2. Requisitos funcionais

### Entidade
- **FR-ENT-001:** apresentar esfera tridimensional na tela principal.
- **FR-ENT-002:** incluir dois olhos azuis preenchidos e uma boca simples.
- **FR-ENT-003:** refletir estados semânticos por animações controladas.
- **FR-ENT-004:** usar fundo preto como base visual.
- **FR-ENT-005:** exibir estado operacional sem confundir estado visual com neural.

### Simulação
- **FR-SNN-001:** implementar neurônios LIF como modelo inicial.
- **FR-SNN-002:** suportar sinapses excitatórias e inibitórias.
- **FR-SNN-003:** fornecer topologia de referência com 200 neurônios.
- **FR-SNN-004:** permitir configurar neurônios, parâmetros e conexões sem mudanças na UI.
- **FR-SNN-005:** combinar atividade espontânea e estímulos externos.
- **FR-SNN-006:** permitir parametrizar e isolar cada fonte em testes.
- **FR-SNN-007:** usar passo temporal fixo e explícito.
- **FR-SNN-008:** permitir fonte aleatória injetável e semente determinística.
- **FR-SNN-009:** não executar processamento neural na main thread.
- **FR-SNN-010:** manter a simulação ativa em segundo plano enquanto o processo e o serviço Android em primeiro plano permanecerem ativos, independentemente do ciclo de vida da Activity.
- **FR-SNN-011:** permitir atribuir papéis neuronais explícitos e determinísticos, independentes da ordem de mapas ou de embaralhamento de polaridades.
- **FR-SNN-012:** oferecer o layout Sphere 500 versionado: 96 sensoriais excitatórios; 4 × 28 saídas motoras excitatórias; 292 associativos (142 excitatórios e 150 inibitórios).
- **FR-SNN-013:** exigir IDs explícitos das quatro populações de saída no decoder; neurônios sensoriais, associativos ou desconhecidos não podem ser interpretados como saída motora.

### Inspeção
- **FR-VIS-001:** oferecer tela para visualizar atividade dos neurônios.
- **FR-VIS-002:** distinguir disparando, repouso e período refratário.
- **FR-VIS-003:** exibir métricas agregadas e de desempenho.
- **FR-VIS-004:** inspeção não altera diretamente o motor.
- **FR-VIS-005:** limitar frequência de atualização para preservar fluidez e bateria.

### Controle e ciclo de vida
- **FR-CTL-001:** estados explícitos: não iniciada, inicializando, em execução, pausada, encerrando e erro.
- **FR-CTL-002:** permitir pausar, retomar e encerrar.
- **FR-CTL-003:** tratar lifecycle sem vazamento de coroutine/worker.
- **FR-CTL-004:** manter serviço em primeiro plano com notificação persistente e comando explícito para encerrar; não prometer recuperação de estado após morte do processo ou reboot.

### Dados
- **FR-DAT-001:** separar preferências de dados estruturados.
- **FR-DAT-002:** permitir iniciar simulação sem banco.
- **FR-DAT-003:** não persistir cada passo neural por padrão.
- **FR-DAT-004:** versionar formatos de experimento antes de exportação/compartilhamento.

## 3. Requisitos não funcionais

- **NFR-ARCH-001:** motor Kotlin/JVM puro, sem Android/Compose.
- **NFR-ARCH-002:** módulos com responsabilidades claras e dependências unidirecionais.
- **NFR-TEST-001:** testes controlam tempo, parâmetros e aleatoriedade.
- **NFR-PERF-001:** processamento neural não bloqueia a main thread.
- **NFR-PERF-002:** eventos/snapshots limitados ou coalescidos sob consumidores lentos.
- **NFR-PERF-003:** medir em dispositivo real antes de declarar escala.
- **NFR-UX-001:** tema, tipografia, espaçamento e componentes centralizados.
- **NFR-UX-002:** semântica acessível, contraste e alvos de toque apropriados.
- **NFR-UX-003:** animações não controlam scheduler neural nem forçam recomposição por spike.
- **NFR-PRIV-001:** não coletar/transmitir dados sem necessidade e consentimento.
- **NFR-MAINT-001:** documentar decisões estruturais e formatos persistidos.
- **NFR-MAINT-002:** fixar versões de ferramentas e dependências.

## 4. Integridade científica

- **SCI-001:** distinguir parâmetros simulados de unidades físicas.
- **SCI-002:** documentar equações, convenções e hipóteses LIF.
- **SCI-003:** distinguir atividade espontânea modelada de atividade biológica.
- **SCI-004:** não inferir emoção, intenção ou consciência a partir de spikes sem definição operacional e evidência.
- **SCI-005:** registrar sementes e parâmetros para reproduzir experimentos.

## 5. Critérios de aceite

### Tela da entidade
- Volume 3D perceptível, não apenas círculo plano com gradiente.
- Dois olhos azuis e boca legíveis.
- Fundo preto e contraste consistente.
- Estados visuais derivados de dados reais publicados pelo domínio.
- Animações sem bloqueios ou consumo injustificado.

### Tela neural
- Observar disparos durante execução.
- Legenda explica estados visuais.
- Métricas indicam janela e unidade.
- Inspeção não interfere na simulação.
- Navegar entre telas não reinicia a rede sem motivo explícito.

### Sistema motor 2D
- Receber comandos horizontais e verticais limitados e finitos.
- Integrar aceleração e velocidade com limite vetorial e amortecimento.
- Manter o corpo dentro dos limites do habitat com margem física.
- Publicar estado imutável de posição e velocidade sem expor implementação à UI.
- Separar o contrato de atuação da origem do comando.
- O readout neural recebe quatro listas de IDs explícitas (LEFT/RIGHT/UP/DOWN), normaliza taxas pelo tamanho de cada grupo e ignora neurônios fora dessas listas.
- O layout deve atribuir exatamente um papel e uma polaridade a cada ID, sem duplicidade ou lacunas.

### Motor neural
- O layout Sphere 500 cobre exatamente 500 IDs, sem duplicidade ou ausência.
- As quantidades por papel/polaridade são 96 sensoriais E, 112 motores E e 292 associativos (142 E/150 I).
- As quatro populações motoras são exclusivas, possuem IDs explícitos e não incluem neurônios associativos/inibitórios.
- A mesma seed e layout reproduzem a atribuição e a topologia.
- Testes cobrem integração, vazamento, limiar, disparo, reset e período refratário.
- Testes de sinapse cobrem efeitos excitatórios/inibitórios.
- Testes de rede cobrem propagação e coexistência das duas fontes.
- Mesma semente e parâmetros reproduzem resultados.
- Benchmark registra hardware e tamanho da rede.

## 6. Fora do escopo inicial

Consciência/senciência; chatbot generativo; sensores sem requisito e consentimento; recuperação persistente da sessão após morte do processo ou reboot; nuvem, contas e backend; STDP habilitada por padrão; garantia de escala para milhares de neurônios antes de benchmark; simulação biologicamente fiel de cérebro humano.

## 7. Relato de conclusão

Registrar separadamente build, testes unitários/instrumentados, benchmark, teste em dispositivo, revisão visual/acessibilidade e limitações.
