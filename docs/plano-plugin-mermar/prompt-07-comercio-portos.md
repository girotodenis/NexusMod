# Fase 07 — Comércio e portos

**Objetivo:** implementar as atividades da ação de porto: vender, comprar,
estaleiro, modificações e recrutamento, com validação central no servidor.

**Pré-requisitos:** fases 01–06. Referências:
[07-comercio-portos](/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod/docs/plano-plugin-mermar/plano-jogo/07-comercio-portos.md),
[regras-e-mecanicas.md](/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod/docs/plano-plugin-mermar/plano-jogo/regras-e-mecanicas.md) (seção 8).

## Escopo

1. `AcaoPorto` no servidor com ordem das atividades:
   - **Vender:** 3 ouros/carta; 6 na mercadoria em demanda; troca da ficha de
     demanda após venda em demanda (sem novas vendas no turno); ≥3 cartas da
     mercadoria demandada na mesma venda = 1 glória + 1 carta.
   - **Comprar:** consulta de 6 cartas em segredo (3 no turno subsequente no
     mesmo porto); preço por oferta (3/2/1) — **interpretação pendente**
     (seção 19): implementar com flag e testes que distingam as interpretações;
     descarte do excedente de oferta; carga pode exceder capacidade no porto.
   - **Estaleiro:** tabela de compra/venda de navios; reparos (2/por ponto,
     exceto tripulação); modificações; armas especiais; transferência de
     tripulação; regras de não venda sem compra; Man-o-War incompravel;
     glória na primeira fragata/galeão por capitão.
   - **Modificações:** efeitos da tabela 8.4; limites (≤5); redistribuição ao
     vender/afundar/abandonar (exceções a conferir).
   - **Recrutar:** teste de liderança; sucesso completa; falha cobra
     2/tripulante; respeitar capacidade.
2. Visões: preço/consulta de compra privados; transações públicas anunciadas
   quando a regra exigir (ouro exato normalmente privado).
3. Descarte/embaralhamento de baralhos conforme as regras.

## Casos de uso

### UC-07.1 — Vender e comprar
**Aceite:** preços corretos; venda em demanda troca a ficha e bloqueia novas
vendas no turno; consulta secreta; contagem de oferta conforme interpretação
flagada.

### UC-07.2 — Estaleiro e modificações
**Aceite:** tabela aplicada; reparos excluem tripulação; transferência e
venda/compra de navio em uma operação; limites de 5 respeitados; Man-o-War não
comprado.

### UC-07.3 — Recrutar
**Aceite:** liderança resolvida; sucesso completa até a capacidade; falha
permite 2/tripulante; sem exceder capacidade.

## Verificação

1. Testes unitários de cada atividade com preços/tabela fixos.
2. Testes de fronteira: carga excedente ao sair do porto, glória da venda em
   demanda, navio sem compra possível.
3. Confirmar que consulta de compra não vaza ao adversário.

## Commit local

```text
feat(plugin-mermar): fase 07 — comércio, estaleiro, modificações e recrutamento
```

## Armadilhas e notas

- A divergência de preço (seção 19) deve ficar flagada, com testes para as
  duas interpretações, até confirmação oficial.
- Venda é a primeira atividade da ação de porto, se houver.
