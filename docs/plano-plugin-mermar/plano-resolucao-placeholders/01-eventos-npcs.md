# 01 — Eventos e NPCs

> **Status:** base provisória implementada com decisões provisórias
> documentadas abaixo. Este arquivo registra o estado atual e o que ainda
> depende de confirmação de regra; nenhuma carta deixou de ser placeholder.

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

## Decisões provisórias aplicadas

- **Clemência:** durante o próprio turno, enquanto a carta está ativa, cada
  capitão pode pagar 5 ouros por um único perdão por carta. A nação escolhida
  precisa ter **no máximo uma** recompensa do capitão (incluindo zero, que não
  altera a trilha); com duas ou mais o perdão é recusado. O pagamento consome o
  uso mesmo quando não há recompensa a remover.
- **Muito quieto:** compra e resolve os dois eventos seguintes na ordem. Um
  `MUITO_QUIETO` comprado por outro `MUITO_QUIETO` resolve recursivamente suas
  próprias compras até o baralho esgotar. Se as duas cartas forem tempestades
  de intensidades diferentes, somente a maior aplica o efeito; em empate as
  duas são aplicadas (a intensidade efetiva continua sendo o máximo). Se o
  baralho esgotar entre as compras, resolve o que foi possível comprar e
  registra o esgotamento, sem inventar carta.
- **Praga:** duração até o fim da rodada; as fichas de demanda sorteadas saem
  da reserva durante o efeito e retornam embaralhadas para a reserva quando o
  evento é descartado. Capitão em porto bloqueado com tripulação já destruída
  não reduz abaixo de zero e registra o impacto sem efeito adicional.
- **Tempestade:** a condição “no mar” é avaliada no início do turno para a
  perda de ação e no fim do turno para os impactos fora de porto; os impactos
  são sorteados uniformemente entre os quatro locais, desviando para o casco
  quando o local sorteado já está destruído. Sucessos de Navegação reduzem um
  impacto cada. Imunidades dependem da família 06 (`CAP-14`
  `IGNORAR_TEMPESTADES`).
- **Ataque em San Juan:** o controle do porto sorteado dura até o fim da
  rodada e então é restaurado; capitães no porto são deslocados para o mar no
  início do próprio turno e podem retornar no mesmo turno. Capitães já no mar
  e NPCs não são alterados.
- **NPCs:** a pilha preserva a zona anterior para retorno após derrota; o NPC
  naval usa no rastreio o maior valor entre Rastrear e a recompensa do alvo
  pela nação. A guerra sincroniza a embarcação do naval ativo e também das
  entradas preservadas na pilha; novas entradas navais em guerra seguem como
  Man-o-War.
- **Guerra e paz:** sem guerra sorteia duas nações e converte os navais ativos
  e da pilha; com guerra encerra todos os pares existentes e reverte os navais.
  A carta não altera o controle dos portos, que mantêm a nacionalidade atual.

## Decisões ainda abertas

- **Clemência:** interação com outros perdões de cartas (famílias 05/06).
- **Tempestade:** imunidades específicas dependem da contribuição da família
  06 (`CAP-14`), e os locais oficiais de impacto continuam em confirmação.
- **Ataque em San Juan:** recompensas e efeitos oficiais sobre NPCs e capitães
  já no mar seguem sem regra própria.
- **NPCs:** momento oficial de retorno após derrota e pilha definitiva.
- **Guerra e paz:** navios ausentes/capturados e efeitos concorrentes além dos
  pares de guerra atuais.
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
