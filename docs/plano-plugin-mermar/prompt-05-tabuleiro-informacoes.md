# Fase 05 — Tabuleiro e informações

**Objetivo:** tornar a partida compreensível no tabuleiro Swing/Java2D sem revelar segredos:
zonas, portos, navios e trilhas públicas, com visão privada separada.

**Pré-requisitos:** fases 01–04. Referências:
[05-tabuleiro-informacoes](/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod/docs/plano-plugin-mermar/plano-jogo/05-tabuleiro-informacoes.md),
[regras-e-mecanicas.md](/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod/docs/plano-plugin-mermar/plano-jogo/regras-e-mecanicas.md) (seções 2.1, 3 e 18).

## Escopo

1. `Tabuleiro` (servidor): 17 zonas marítimas com adjacências, portos
   (nacionalidade, demanda, modificação), trilhas de glória/recompensas/
   mercadores e reservas. **Mapa exato pendente** (seção 19): usar uma malha
   placeholder **marcada**, com topologia simples editável, e impedir que
   placeholder seja apresentado como mapa oficial.
2. `VisaoPublica`/`VisaoPrivada` por jogador: o servidor calcula, para cada
   participante, somente o que ele pode ver; envia visões separadas (nunca o
   estado completo do oponente).
3. Camada Swing/Java2D de apresentação:
   - renderizar zonas/portos/navios públicos e a posição do jogador;
   - painel de recursos privados (capitão, navio, danos, ouro, carga, cartas,
     missão, rumor);
   - indicadores de jogador ativo, rodada, ações restantes e decisão pendente.
4. Reconexão: reconstruir a visão autorizada a partir do estado do servidor.

## Casos de uso

### UC-05.1 — Consultar a mesa
**Aceite:** zonas, portos, navios, demanda, missões expostas, recompensas e
glória pública refletem o estado real; navio em porto ≠ navio no mar; jogador
ativo/rodada/ações/decisão pendente visíveis.

### UC-05.2 — Consultar meus recursos
**Aceite:** dados privados aparecem apenas ao dono; ouro exato, mão e rumor
não são revelados automaticamente; enterro é anunciado sem a quantia.

### UC-05.3 — Acompanhar ações e escolhas
**Aceite:** histórico público mostra ações/efeitos públicos; mensagens privadas
revelam só o do destinatário; escolhas de resolução indicam quem deve agir e
só permitem opções legais.

## Verificação

1. Dois clientes comparando visões do mesmo estado: nenhum dado privado aparece
   em interface, histórico ou payload.
2. Atualização correta após movimento, transação, revelação e reconexão.
3. Teste do cálculo de visões no servidor (público × privado).

## Commit local

```text
feat(plugin-mermar): fase 05 — tabuleiro Java2D e visões pública/privada
```

## Armadilhas e notas

- Nunca serializar a visão privada de A no envelope enviado a B.
- O mapa placeholder precisa estar claramente identificado até o catálogo
  oficial chegar.
