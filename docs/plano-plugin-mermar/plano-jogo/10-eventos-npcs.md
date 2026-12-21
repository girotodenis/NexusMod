# 10 — Eventos e NPCs

**Objetivo:** resolver eventos, criação e perseguição dos capitães não jogadores. **Pré-requisitos:** etapas 01–09 e cartas de evento conferidas. **Fonte:** manual, páginas 7 e 12–13.

## Casos de uso

### UC-10.1 — Resolver evento da rodada
Como jogador, quero que o evento seja revelado e resolvido na ordem prevista.

**Aceite:** verificar reposição mercante antes da compra; ativar os ícones de NPC na ordem da carta antes de resolver seu texto; aplicar efeitos imediatos, durante a rodada ou ao final, conforme cada carta. Registrar duração, guerra, efeitos persistentes e descarte.

### UC-10.2 — Inserir e substituir NPCs
Como jogador, quero que navios navais e piratas entrem e saiam do jogo quando os eventos determinarem.

**Aceite:** respeitar nacionalidade, tipo, local e momento da carta; evitar múltiplos NPCs do mesmo tipo onde proibido; preservar e restaurar capitães anteriores conforme a pilha e o momento previstos pelo manual.

### UC-10.3 — Perseguir e rastrear
Como jogador, quero que NPCs se movam e escolham alvos conforme suas prioridades.

**Aceite:** movimento segue direção do evento e alternativa horária se necessário; alvo elegível na zona ou adjacente altera o destino pela prioridade, desempates e sorteio do manual. NPCs hostis rastreiam nas situações previstas; aplicar exceções de múltiplos NPCs e o maior valor entre perícia naval e recompensa da própria nação. Não revelar ouro secreto ao anunciar escolha de alvo.

### UC-10.4 — Delegar decisões de combate
Como jogador não envolvido, quero controlar as escolhas do NPC no combate, como no jogo físico.

**Aceite:** designar outro participante conforme manual; permitir suas escolhas legais e impedir fuga se o NPC não tiver menos canhões ou tripulação que o oponente. Se o controlador desconectar, aguardar; não criar bot ou reatribuição automática sem decisão aprovada. Restaurar dano de NPC sobrevivente após o combate.

## Verificação da etapa

- Testar ordem dos ícones e efeitos de evento; entrada, substituição e retorno de NPC.
- Testar alvos com prioridades diferentes, empate, jogador no porto e direções indisponíveis.
- Testar exceções para múltiplos NPCs, rastreio, controle por outro jogador e restrição de fuga.
- Cobrir todos os eventos disponíveis e bloquear conclusão se faltarem efeitos ou cartas.
