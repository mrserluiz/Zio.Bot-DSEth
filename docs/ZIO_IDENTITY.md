# ZioIdentity — requisitos aprovados

## Identidade e apresentação pública
- Exibir somente **Identidade verificada** no perfil. Não atribuir a verificação à Zio, Zio BOT ou a sistemas administrativos.
- A Zio mantém sua identidade pública de aventureira. Suas funções administrativas, automações, diagnósticos e integrações são reservados à administração; ações públicas, quando necessárias, devem ser coerentes com a lore, sem revelar a infraestrutura.
- Lembretes de vinculação devem ser neutros, privados e sem expor a atuação administrativa da Zio. Não ocultar do jogador a finalidade da vinculação ou os dados necessários para confirmá-la.

## Fluxo aprovado
1. Jogador informa nickname no perfil do site.
2. Zio consulta registros do servidor e resolve o UUID; se inexistente, aguarda conexão.
3. Confirmação por código individual dentro do jogo, sem expiração temporal; permanece pendente entre sessões e dias.
4. Lembrar ao entrar e periodicamente enquanto pendente; cessar após confirmação. Intervalo configurável; 30 minutos é proposta, não requisito fixo.
5. Firebase registra vínculo verificado entre conta do site e UUID. Um UUID por conta e uma conta por UUID; validar propriedade pelo jogador autenticado no servidor, inclusive Java/Bedrock.

Código de uso único, revogável ou substituível, com limite de tentativas. Nickname sozinho não prova propriedade. Preferir confirmação privada e evitar exposição do código no chat/logs. Operações administrativas independentes do Llama.

## Estado
Planejamento para ZioIdentity (V5.6 proposta). Não implica implementação, publicação de regras ou testes. V5.5.1 permanece dedicada aos fluxos experimentais de presentes.
