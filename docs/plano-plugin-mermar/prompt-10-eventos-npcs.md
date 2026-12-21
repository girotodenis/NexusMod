# Fase 10 — Eventos e NPCs

**Objetivo:** resolver eventos no início da rodada e o comportamento de NPCs
(perseguição, movimento, rastreio), com controle de combate por outro jogador.

**Pré-requisitos:** fases 01–09. Referências:
[10-eventos-npcs](/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod/docs/plano-plugin-mermar/plano-jogo/10-eventos-npcs.md),
[eventos.md](/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod/docs/plano-plugin-mermar/plano-jogo/eventos.md),
[regras-e-mecanicas.md](/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod/docs/plano-plugin-mermar/plano-jogo/regras-e-mecanicas.md) (seção 12).

## Escopo

1. `Evento`:
   - comprar e ativar no início da rodada, na ordem dos ícones; efeito
     imediato/durante turnos/fim da rodada; manter ou descartar conforme carta;
   - efeitos individuais não confirmados = placeholder bloqueado.
2. `Npc` (naval e pirata):
   - entrada/substituição por evento (máx. 1 naval por nação; 2 piratas NPC:
     1 escuna + 1 fragata), preservando a pilha para retorno;
   - prioridade de perseguição da seção 12.2 (naval: recompensa da própria
     nação → outras → guerra; pirata: ouro → carga → sem nada; desempate
     aleatório);
   - movimento/direção com fallback horário; perseguição priorizada sobre
     direção;
   - rastreio quando jogador entra/inicia turno na zona; maior entre perícia e
     nível de recompensa para naval; restrições de pirata/naval/Man-o-War;
   - ordem aleatória de batalhas quando vários NPCs encontram o mesmo jogador.
3. `ControleNpc`: outro jogador toma as decisões do NPC em combate (regra);
   sistema valida e resolve; sem bot; tratamento de desconexão do controlador
   como pendência de produto registrada.

## Casos de uso

### UC-10.1 — Ativar evento
**Aceite:** compra/resolução no momento certo; efeitos confirmados aplicados;
não confirmados bloqueados e identificados.

### UC-10.2 — Perseguir e rastrear com NPC
**Aceite:** prioridades comparadas com dados reais sem divulgar segredos;
direção/fallback; rastreio nas condições da seção 12.3; ordem de batalhas
aleatória quando aplicável.

### UC-10.3 — Controlar NPC em combate
**Aceite:** decisões do NPC são de outro jogador; sistema valida/resolve;
desconexão do controlador aguarda sem avançar automaticamente.

## Verificação

1. Testes de prioridade de perseguição com empates controlados.
2. Testes de entrada/substituição e limite de NPCs.
3. Teste de rastreio naval usando o maior valor (perícia × recompensa).

## Commit local

```text
feat(plugin-mermar): fase 10 — eventos e comportamento de NPCs
```

## Armadilhas e notas

- Não substituir o controlador humano por bot (seção 12.4).
- Efeitos de evento não confirmados ficam bloqueados, nunca com fallback
  inventado.
