# Zio Labs • Natal coletivo

Requer zioia.admin, autenticação, events.debug-enabled e event.debug.allow-date-simulation. A janela de entrega oficial tem prioridade. Use em área de teste com a árvore carregada.

1. Confira o lote no site. A leitura do Firestore é refeita ao iniciar. Os números seguem a ordem dos IDs e podem mudar entre consultas.
2. No jogo execute `/zioia evento lote iniciar`. Aceita até 24 participantes com pares recíprocos ou reserva confirmada da Zio. São três representações por pessoa (picareta, espada e pá). O plugin usa baús visuais temporários na região configurada, sem criar móveis permanentes, recompensas ou itens. Se faltar espaço, reverte a tentativa.
3. Use `/zioia evento lote status` e clique com o botão direito nas caixas usando a conta que iniciou. Cada clique válido remove uma caixa.
4. Use `/zioia evento lote limpar` para remover somente os objetos desta simulação. Expira em dez minutos ou se o administrador sair.

O teste cobre ocupação e retirada simulada. Não valida texturas CraftEngine, propriedade de itens reais, inventário ou entrega posterior. Não reinicie o laboratório individual.
