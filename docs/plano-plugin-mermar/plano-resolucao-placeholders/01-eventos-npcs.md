# 01 — Eventos e NPCs

> **Status:** base provisória já implementada. Este arquivo documenta o estado
> atual e o que ainda depende de confirmação de regra, não uma nova
> implementação.

## Estado atual

- **34 cartas** em `cartas.xml`: 16 eventos (`CARTA-EVENTO-01..16`) e 18 NPCs
  (`CARTA-NPC-01..18`), todas ainda `data-placeholder="true"`.
- Metadados estruturados completos: `efeito`, `momento`, `manter`,
  `ativacoes`, `<npc>` e `<parametro>`.
- A resolução provisória já aplica:
  - `GUERRA_E_PAZ`, `CLEMENCIA`, `ATAQUE_SAN_JUAN`, `MUITO_QUIETO`,
    `FORTE_NO_CRIME`, `PRAGA`, `TEMPESTADE` e `NPC_ENTRADA`;
  - ativação de NPCs na ordem dos ícones;
  - entrada de NPC no fim da rodada indicada;
  - efeitos durante o turno (início/fim) e manutenção/descarte ao fim da
    rodada.
- A compra de uma nova carta ocorre no início de cada nova rodada; o teste
  `CatalogoSessao05Test.eventoDoCatalogoOficialAplicaEfeitoProvisorioENovaRodadaCompraOutroEvento`
  cobre a troca de carta.
- `Evento.efeitoProvisorioAplicavel()` distingue carta com dados estruturados de
  carta sem dados; `Partida.resolverEventoDaRodada` registra
  `ResolucaoEvento`.
- `InformacoesPanel` exibe o evento e o detalhe da última resolução provisória.

## Não implementado / decisões abertas

- Confirmar regras individuais marcadas em `confirmacao-pendente`:
  - **Clemência:** pagamento com zero recompensas, limite de cartas e
    interações;
  - **Muito quieto:** eventos aninhados, empate entre tempestades, deck
    esgotado entre compras;
  - **Praga:** duração, tratamento das fichas e porto bloqueado com tripulação
    destruída;
  - **Tempestade:** imunidades, condição “no mar” e locais aleatórios oficiais;
  - **Ataque em San Juan:** duração do controle e recompensas;
  - **NPCs:** pilha, retorno após derrota e regra de rastreio elevado por
    recompensa;
  - **Guerra e paz:** navios ausentes/capturados, mudança de controle de porto
    e efeitos concorrentes.
- UI do catálogo deve continuar exibindo o selo provisório e as pendências de
  conferência, sem transformar placeholder em conteúdo confirmado.

## Critérios de aceite mantenidos

- Evento é comprado na preparação da rodada e nova rodada compra nova carta.
- Efeitos e ativações usam apenas dados estruturados; carta sem dados continua
  registrada como bloqueada.
- Nenhum efeito não implementado cai em fallback inventado.

## Relacionado

- [13-arte-npc-mapa.md](13-arte-npc-mapa.md) — usar `arte_npc.jpeg` para
exibir os NPCs no mapa.

## Testes de referência

- `CatalogoSessao05Test`
- `EventoNpcTest`
- `RodadaTurnoTest`
- `InformacoesPanelTest`
- `rede/TurnoRedeTest`
- `rede/PartidaCompletaRedeTest`
- `rede/ConsistenciaRedeFase14Test`

## Validação e commit local

Após concluir a implementação:

1. Rodar os testes específicos da família:
   `mvn -pl plugin-mermar -Dtest=CatalogoSessao05Test,EventoNpcTest,RodadaTurnoTest,InformacoesPanelTest test`
2. Rodar a suíte do plugin:
   `mvn -pl plugin-mermar test`
   - registrar falhas pré-existentes não relacionadas (por exemplo, divergências
     conhecidas de coordenadas do mapa) sem tentar corrigi-las neste trabalho;
   - não considerar a família concluída se houver falha nova causada pela
     mudança.
3. Revisar `git status` e o diff para garantir que somente os arquivos desta
   família foram adicionados, sem misturar alterações não relacionadas.
4. Com os testes passando, fazer o commit local:
   `git add <arquivos da família>` e
   `git commit -m "feat(plugin-mermar): ajustar resolução provisória de eventos e NPCs"`.
