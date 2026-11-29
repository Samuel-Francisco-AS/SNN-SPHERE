# Segurança e privacidade

## Escopo

A primeira versão é local e experimental. Não há requisito para contas, backend, telemetria remota ou sincronização em nuvem. Não adicionar esses recursos sem requisito explícito.

## Minimização de dados

- Não coletar dados pessoais por padrão.
- Não transmitir estímulos, sessões ou métricas a serviços externos.
- Não registrar conteúdo bruto de estímulos sem necessidade diagnóstica.
- Preferir métricas agregadas e identificadores locais não sensíveis.
- Não persistir dados neurais completos por padrão.
- Permitir controle de retenção quando persistência for implementada.

## Permissões Android

Evitar permissões desnecessárias. O runtime Android declara `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `POST_NOTIFICATIONS` e `WAKE_LOCK`. O serviço é promovido a foreground apenas quando o usuário inicia a simulação; um partial wake lock é mantido somente no estado RUNNING e liberado em pausa, stop, falha ou destruição. Isso permite continuar a computação com a tela desligada, mas pode aumentar o consumo de bateria. O tipo `specialUse` requer justificativa e revisão das políticas/declarações da Google Play antes de distribuição. Não solicitar microfone, câmera, localização, contatos, sensores ou arquivos até haver funcionalidade definida, justificativa e consentimento.

## Rede e dependências

A simulação inicial funciona offline. Nenhuma conexão de rede é necessária para iniciar o motor. Dependências centrais não devem ser baixadas em runtime.

## Segredos e repositório

Nunca commitar tokens, keystores, senhas, chaves privadas ou configurações locais. Usar placeholders. Não incluir dumps pessoais em issues, commits ou logs. Proteger secrets de CI por escopo mínimo.

## Integridade científica

Parâmetros e resultados devem ser apresentados com contexto. Não converter métricas computacionais em afirmações psicológicas ou biológicas sem evidência. Olhos, boca e animações não comprovam estados subjetivos.

## Relato de vulnerabilidades

Não publicar segredos ou dados sensíveis em issues públicas. Reportar problemas ao mantenedor por canal privado apropriado, com evidência mínima necessária.

## Revisão antes de releases

Revisar permissões, dependências/licenças, segredos, logs, armazenamento, versão e hash do artefato. Distinguir build local de release publicada.
