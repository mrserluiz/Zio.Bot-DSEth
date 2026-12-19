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


## V5.6 — Livro Guardião (19/12/2026)
Cadastro web e participação em eventos não dependem de identidade Minecraft. Nick desconhecido não bloqueia cadastro nem é apagado. Mostrar: “Não vejo este nome no registro de aventureiros. Se você ainda não entrou nas terras Etherias, venha nos visitar e vamos registrar seu nome no Livro Guardião, e vamos te dar um código único para poder receber recompensas do nosso portal.”
Catalogar nome exato e UUID somente após autenticação completa; PlayerJoinEvent isolado não comprova login AuthMe. Consultar biblioteca de APIs antes de implementar adapters. Código aleatório de alta entropia, sem expiração, revogável, uso único, privado, vinculado ao UID web e UUID catalogado. Ativação exige sessão autenticada correspondente; transação Firestore deve conferir código, UID, UUID e índice reverso, consumir código e confirmar identidade atomicamente. Não confiar no minecraftNick editável para entregas. Mudança de nick não altera UUID confirmado. Lembretes privados até confirmação. Não apagar históricos de testes anteriores.
Recompensas ficam reservadas sem validação; durante evento, após validar, caixa na árvore; após encerramento, entrega no inventário quando online e com espaço. Ledger durável e revisão de estados ambíguos, sem reentrega automática insegura.
Site: regras iniciais e solicitação de código no perfil já publicadas no GitHub; publicação Firebase e testes não confirmados. Serviço Java, catálogo, integração AuthMe/Floodgate, transação e build V5.6 pendentes. Não ativar entrega oficial antes da homologação.
