# Fase 12 — Saque e sucessão

**Objetivo:** implementar saque, navio capturado, morte, aposentadoria e
sucessão de capitão.

**Pré-requisitos:** fases 01–11. Referências:
[12-saque-sucessao](/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod/docs/plano-plugin-mermar/plano-jogo/12-saque-sucessao.md),
[regras-e-mecanicas.md](/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod/docs/plano-plugin-mermar/plano-jogo/regras-e-mecanicas.md) (seções 14 e 15).

## Escopo

1. `Saque`:
   - vitória por abordagem contra jogador: saquear ouro, cargas, cartas de
     glória, rumor, armas, especialistas e navio (limites e transferência);
     missão do derrotado descartada; especialistas aceitos sem custo;
   - afundar ≠ vitória por abordagem para saque; prêmio aplicado ao derrotar
     pirata;
   - embarcação naval: comprar 3 cargas, somar saque, descartar 1 carga por
     impacto no local de carga, reivindicar navio se elegível;
   - NPC pirata: sem ouro/carga; prêmio conforme seção 11.
2. `Captura`: vencedor abandona o navio e reivindica o do adversário;
   transferir carga/ouro/armas/cartas nos limites; modificações não transferem
   (salvo regra expressa); nunca dois navios.
3. `Morte`:
   - descartar capitão, cartas, embarcação, posses e recompensas; manter glória
     pública e ouro enterrado (passa ao porto de origem do novo capitão);
   - novo capitão e retorno no próximo turno aplicável; regras de ouro da
     seção 15.1 (10 iniciais / diferença / sem 10 com ≥10 enterrados);
   - sem substituto = fim imediato da partida.
4. `Aposentadoria`: no início do turno em porto, antes de qualquer ação;
   sucessão como na morte; proibido no mar ou após agir.

## Casos de uso

### UC-12.1 — Saquear
**Aceite:** itens permitidos, limites e descartes aplicados; missão do
derrotado descartada; prêmio correto.

### UC-12.2 — Capturar navio
**Aceite:** troca de navio com transferências válidas; modificações não
transferem; nunca dois navios.

### UC-12.3 — Morte e sucessão
**Aceite:** descarte e retorno conforme 15.1; ouro enterrado preservado e
reposicionado; regras de ouro inicial aplicadas; fim imediato sem substituto.

### UC-12.4 — Aposentadoria
**Aceite:** somente no início do turno em porto e antes de agir.

## Verificação

1. Testes de saque (jogador, naval, NPC pirata) e captura de navio.
2. Testes de morte com/sem ouro enterrado e sem substituto.
3. Teste de aposentadoria (porto × mar, antes/depois de agir).

## Commit local

```text
feat(plugin-mermar): fase 12 — saque, captura, morte e sucessão
```

## Armadilhas e notas

- Afundar não é vitória por abordagem para fins de saque (seção 14.1).
- Manter glória pública e ouro enterrado do capitão morto.
