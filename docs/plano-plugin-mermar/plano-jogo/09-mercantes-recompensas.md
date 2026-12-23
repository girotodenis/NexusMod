# 09 — Rastreio, mercantes e recompensas

**Objetivo:** permitir pirataria e suas consequências. **Pré-requisitos:** etapas 01–08. **Fonte:** manual, páginas 7 e 10–12.

## Casos de uso

### UC-09.1 — Rastrear um alvo
Como capitão, quero gastar uma ação para tentar encontrar jogador, NPC ou mercante na mesma zona marítima.

**Aceite:** validar presença e elegibilidade do alvo, inclusive restrições de porto; impedir nova tentativa contra o mesmo alvo no mesmo turno, sem impedir alvos distintos. Sucesso encaminha ao fluxo correto; falha consome a ação.

### UC-09.2 — Resolver ataque mercante
Como capitão, quero decidir atacar um mercante encontrado e resolver o saque.

**Aceite:** revelar a nacionalidade da ficha e oferecer escolha válida entre ela e a nacionalidade da zona conforme o manual; permitir deixar o mercante partir, mantendo a ficha revelada na zona para todos os jogadores. Ao atacar, remover a ficha para a trilha, aplicar recompensa e validar que nenhum local está destruído. Revelar três cargas, testar navegação, permitir gastar sucessos para comprar, descartar ou trocar cartas e usar armas especiais permitidas. Resolver danos e fuga; se tiver sucesso, atribuir ouro e cargas conforme capacidade e glória a partir de 12 ouros.

### UC-09.3 — Recompensas e prêmios
Como jogador, quero que minha condição de procurado e seus efeitos sejam calculados automaticamente.

**Aceite:** atribuir recompensa à nação apropriada nos momentos previstos, inclusive por iniciar combate contra não pirata e por derrotar embarcação naval; limitar cada trilha a 5. Aplicar acesso a portos, hostilidade e perdão conforme regras e cartas. Prêmios de alvos elegíveis respeitam nação, guerra e condição de pirata.

### UC-09.4 — Repor mercantes
Como jogador, quero que os marcadores de mercante voltem ao tabuleiro no momento correto.

**Aceite:** verificar a trilha no início da rodada, antes do evento; quando tiver oito marcadores, redistribuir conforme manual. Não fazer reposição imediatamente ao atingir oito no meio da rodada.

## Verificação da etapa

- Testar rastreio repetido e alvos diferentes; desistência após descoberta.
- Testar ataque com 11 e 12 ouros, fuga, dano e local destruído; assegurar aplicação de dano mesmo com fuga.
- Testar prêmio elegível e não elegível, limite de recompensa e momento de reposição.

**Nota da Sessão 05 (CM-12/IM-17):** as 17 fichas de mercador seguem sem
inventário de nacionalidade, efeitos/valores, distribuição e ícones, mantidas
como placeholders bloqueados. Ataque mercante confirmado por fixture segue
liberado; ficha ou cartas de carga em placeholder não abrem nacionalidade/ataque.
