# Fase 06 — Rodadas, ações e movimento

**Objetivo:** controlar a passagem de tempo e as ações básicas do turno
(mover/rastrear/ação de porto), com rolagens de perícia.

**Pré-requisitos:** fases 01–05. Referências:
[06-turnos-movimento](/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod/docs/plano-plugin-mermar/plano-jogo/06-turnos-movimento.md),
[regras-e-mecanicas.md](/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod/docs/plano-plugin-mermar/plano-jogo/regras-e-mecanicas.md) (seções 4, 6 e 7).

## Escopo

1. `Rodada` e `Turno` no servidor:
   - início de rodada: verificar trilha de mercadores (reposição da fase 09) e
     comprar/resolver evento (efeito completo na fase 10; aqui o esqueleto e a
     ordem são respeitados);
   - turno com até **3 ações principais** (mover, rastrear, ação de porto —
     limitada a 1 por turno); passar encerra as ações restantes;
   - ordem dos jogadores; impedir ações fora do turno, exceto reações válidas.
2. `Movimento`: zona adjacente ↔ zona; porto ↔ mar da própria zona; proibições
   de porto por recompensa; custo de 3 ações para porto→mar→zona→porto;
   carga excedente descartada ao sair do porto.
3. `TestePericia`: dados da fase 02; sucesso com ≥1 caveira; quantidade de
   sucessos quando a regra exigir; modificadores; resultados auditáveis.
4. Janelas de suspensão: efeitos que exigem escolha suspendem a resolução no
   ponto correto (infra para as fases 09–11).

## Casos de uso

### UC-06.1 — Resolver rodada e turno
**Aceite:** preparativos e evento resolvidos antes dos turnos; cada turno tem
até 3 ações; passar encerra; outro jogador não age fora do turno sem reação
permitida.

### UC-06.2 — Mover e entrar em porto
**Aceite:** destinos não adjacentes e portos proibidos são recusados; exceções
do manual e limites de carga aplicados; sequência porto→mar→zona→porto custa
3 ações; encontros com NPCs suspendem no ponto certo.

### UC-06.3 — Testar perícias
**Aceite:** quantidade de dados = perícia + modificadores válidos; distinção
entre sucesso, quantidade de sucessos e desempate; resultados exibidos sem
vazar segredos.

## Verificação

1. Testes de rodada/ordem/3 ações/passagem e de proibição fora do turno.
2. Testes de movimento válido, inválido e entrada/saída de porto.
3. Rolagens controladas para sucesso, falha e modificadores (sem fixar
   resultados em partidas reais).

## Commit local

```text
feat(plugin-mermar): fase 06 — rodadas, turnos, movimento e testes de perícia
```

## Armadilhas e notas

- A ação de porto é limitada a uma por turno (seção 6.2).
- Efeitos reativos suspensos devem retomar sem repetir rolagens.
