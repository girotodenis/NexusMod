# 14 — Validação final e entrega

**Objetivo:** comprovar que o jogo base completo funciona do início ao fim em rede local. **Pré-requisitos:** etapas 01–13 concluídas e pendências de conteúdo e direitos resolvidas.

## Casos de uso

### UC-14.1 — Jogar partida completa
Como grupo de jogadores, queremos criar uma sala, preparar capitães, jogar rodadas e concluir uma partida, para usar o produto sem árbitro manual.

**Aceite:** executar uma partida real em dispositivos distintos, com o número de participantes permitido e conexão local, da sala ao resultado. Registrar evidências das escolhas, do processamento correto e do vencedor; validar novamente qualquer defeito corrigido.

### UC-14.2 — Cobrir caminhos alternativos
Como responsável pela qualidade, quero verificar situações que uma única partida talvez não alcance.

**Aceite:** executar cenários controlados de comércio, rastreio, mercante, missões, rumores, eventos, NPC, combate, saque, morte, aposentadoria, todas as condições de encerramento e desempate. Incluir interações entre cartas, habilidades, modificações e regras locais; rastrear todos os componentes do catálogo a evidências de cobertura.

### UC-14.3 — Verificar consistência na rede
Como jogador, quero que falhas de conexão não corrompam a partida nem exponham meus segredos.

**Aceite:** desconectar e reconectar durante escolha de preparação, turno, reação e combate; confirmar retomada exata, aplicação única das ações e visualizações autorizadas. Verificar efeitos da perda do anfitrião e abandono de acordo com a decisão aprovada na etapa 03. Se a capacidade não estiver implementada, documentar a limitação real e não afirmar que está coberta.

### UC-14.4 — Entregar e operar
Como anfitrião, quero instruções para instalar, iniciar, conectar jogadores e diagnosticar falhas comuns na rede local.

**Aceite:** fornecer documentação compatível com a tecnologia aprovada, instruções de teste, lista de conteúdo e direitos autorizados, requisitos e limitações conhecidas. Não distribuir PDFs ou outros recursos protegidos sem autorização.

## Critérios finais

- [ ] Todos os casos de uso das etapas anteriores aprovados, incluindo testes de fronteira e regressão.
- [ ] Mapa, baralhos, fichas e efeitos conferidos contra o inventário; nenhuma regra obrigatória usa conteúdo fictício.
- [ ] Nenhuma pendência de regras, licença, conexão ou recuperação é ocultada; bloqueios que afetem o escopo impedem a declaração de produto completo.
- [ ] Uma partida completa em rede local foi observada do início ao resultado.
- [ ] Instruções de instalação e execução foram experimentadas em ambiente limpo compatível com a plataforma definida.
