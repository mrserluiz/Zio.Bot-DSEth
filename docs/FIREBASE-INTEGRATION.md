# Integração EtherCraft Web + Firebase

Status: proposta aprovada para planejamento; implementação pendente.

Site: https://mrserluiz.github.io/EtherCraft/index.html

## Arquitetura
Firebase como cadastro central; SQLite local com fila persistente, operações idempotentes e retry. Confirmar se o site utiliza Firestore ou Realtime Database antes de definir schema final. GitHub Pages não armazena credenciais administrativas. Plugin autentica em backend restrito ou identidade de serviço com privilégios mínimos; painel usa Firebase Auth e autorização administrativa verificada no servidor/regras.

## Dados propostos
players: ID interno, Discord ID, nick declarado, edição, tipo de conta, origem, faixa etária opcional, estado de cadastro, timestamps. Vincular UUID Minecraft apenas após desafio de uso único autenticado no jogo. Não usar nick como prova de identidade. Separar chamados, auditoria e estatísticas agregadas. Sem senhas, tokens, telefone ou data de nascimento. Acesso privado, retenção e exclusão configuráveis.

## Painel
Cadastros, chamados, atendimentos, status, relatórios, conhecimento e auditoria. Rádio e autonomia em módulos futuros. Ações críticas exigem aprovação humana; nunca aceitar comandos arbitrários via Firebase.

## Aceite V3
Identificar projeto Firebase e regras existentes; preservar site e dados; testar em ambiente isolado; negar acesso não autorizado; testar sincronização offline, duplicatas, exclusão e vinculação de contas. Não publicar chaves de serviço ou registros pessoais. Não alterar regras de produção sem revisão.
