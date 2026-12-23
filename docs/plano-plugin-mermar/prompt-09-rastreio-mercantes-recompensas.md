# Fase 09 — Rastreio, mercantes e recompensas

**Objetivo:** implementar rastreio, ataque mercante, reposição de mercadores,
recompensas por nação e prêmios.

**Pré-requisitos:** fases 01–08. Referências:
[09-mercantes-recompensas](/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod/docs/plano-plugin-mermar/plano-jogo/09-mercantes-recompensas.md),
[regras-e-mecanicas.md](/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod/docs/plano-plugin-mermar/plano-jogo/regras-e-mecanicas.md) (seções 10 e 11).

## Escopo

1. `Rastreio`:
   - escolher alvo na mesma zona (jogador no mar, NPC ou ficha de mercador);
   - teste de Rastrear; falha consome a ação; mesmo alvo não é rastreado 2× no
     mesmo turno; sucesso contra jogador/NPC abre combate (fase 11); sucesso
     contra mercador segue o fluxo abaixo.
2. `AtaqueMercante`:
   - revelar ficha (nacionalidade); alternativa de nacionalidade entre ficha e
     zona, se válida; decidir atacar ou deixar partir (ao deixar partir, a
     ficha permanece revelada na zona; ao atacar, vai à trilha);
   - ataque gera recompensa da nação; bloqueado se algum local do atacante
     estiver destruído;
   - revelar 3 cartas de carga; teste de navegação (cada sucesso: adicionar,
     descartar ou trocar 1 carta); armas especiais convertem falha em sucesso;
   - aplicar ícones de impacto mesmo se o mercador fugir; soma de fuga ≥
     manobrabilidade = escapa;
   - êxito exige mercador não escapar **e** nenhum local destruído; saque em
     ouro + cargas dentro da capacidade; ≥12 ouros = glória.
3. `Mercadores`: trilha/reposição — no início da rodada, antes do evento, com 8
   fichas na trilha, redistribuir 1 por zona (sem olhar).
4. `Recompensa`/`Premio`: trilhas por nação (máx. 5); combate contra não
   pirata/ataque mercante/derrotar naval geram recompensa; prêmios por derrotar
   pirata (5/por nível elegível) e NPC pirata (5 escuna, 15 fragata);
   proibições de porto e exceções (porto de origem, Port Royal).

## Casos de uso

### UC-09.1 — Rastrear
**Aceite:** alvos legais da zona; falha consome ação; alvo não repetido no
turno; fluxo correto por tipo de alvo.

### UC-09.2 — Resolver ataque mercante
**Aceite:** sequência ficha→escolha→recompensa→3 cargas→teste→fuga→impactos→
saque conforme a seção 10.3; glória em saque ≥12.

### UC-09.3 — Recompensas e prêmios
**Aceite:** trilhas por nação máx. 5; recompensas/prêmios calculados
separadamente; proibições de porto aplicadas com exceções confirmadas.

## Verificação

1. Testes do ataque mercante com rolagens controladas (fuga por manobrabilidade,
   êxito, impacto mesmo com fuga).
2. Teste de reposição: 8 fichas → redistribuição no início da rodada, não no
   meio.
3. Testes de recompensa/prêmio (níveis, nação, pirata/não pirata).

## Commit local

```text
feat(plugin-mermar): fase 09 — rastreio, ataque mercante, recompensas e prêmios
```

## Armadilhas e notas

- Êxito exige as **duas** condições (não escapar e nenhum local destruído).
- Reposição ocorre antes do evento e somente com 8 fichas na trilha.
