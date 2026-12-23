# Plano — UC-10 Exibir Resumo de Feedback no Início do Turno — plugin-mermar

> **Natureza:** plano de implementação. Nada foi alterado no código.
> **Referência visual:** [`arte/feedback.jpeg`](arte/feedback.jpeg).
> **Planos irmãos (mesmo padrão de tela):**
> [plano-tela-resolver-rumor.md](plano-tela-resolver-rumor.md) e
> [plano-tela-resolver-missao.md](plano-tela-resolver-missao.md).
> **Escopo:** plugin `plugin-mermar` (Swing + Java2D; servidor autoritativo;
> cliente recebe `ESTADO_PARTIDA`/`RESULTADO_COMANDO` pelo `BarramentoRede`).
> **Regra de conclusão (obrigatória):** a implementação só é considerada
> finalizada quando **todos os testes passarem** (`mvn -pl plugin-mermar test`)
> e for criado o **commit local** (nunca `git push`). Ver §11.

## 1. Objetivo

Apresentar ao jogador, **no início do seu turno**, um **Resumo do Turno —
Início da Sua Vez** consolidando o que aconteceu desde o seu último turno:

1. **Eventos da Mesa & Tabuleiro** (evento ativo, trocas de demanda, NPCs,
   missões reveladas);
2. **Ações dos Outros Jogadores** (lista cronológica/agrupada por capitão, só
   ações públicas);
3. **Status da Sua Embarcação** (posição, casco, tripulação, carga, ouro,
   glória e alertas como missão ativa).

O modal é informativo, **não consome ação** e é exibido **uma vez por turno**;
ao clicar em **OK / Voltar ao Tabuleiro**, o resumo é marcado como lido e o
mapa é liberado com **3/3 ações**.

Escopo funcional (UC-10):

- **Ator:** jogador da vez (início do turno).
- **Pré-condições:** turno anterior concluído; motor avançou para o próximo
  jogador ativo; histórico de ocorrências entre o fim do último turno do
  jogador e o início do atual registrado.
- **Pós-condições:** jogador ciente das mudanças globais/locais; ao confirmar,
  modal fechado, histórico daquele turno marcado como lido e turno iniciado
  com **3/3** ações disponíveis.
- **FA1:** primeiro turno da partida sem histórico → bloco de outros jogadores
  exibe "Nenhuma ação registrada ainda" (mostra eventos iniciais e status).
- **FA2:** nenhum evento relevante da mesa → "Sem alterações na mesa desde o
  seu último turno".
- **RN01:** visualizar/confirmar não consome nenhuma das 3 ações.
- **RN02:** sumário dos outros jogadores só com **ações públicas** (sem
  conteúdo de carta de rumor, mão, alvo oculto etc.).
- **RN03:** exibição única por turno; após OK não reaparece automaticamente
  naquele turno mesmo fechando/reabrindo menus.

## 2. Estado atual do código (o que já existe e será reutilizado)

### 2.1 Dados e eventos disponíveis no servidor

| Peça | Onde | Observação |
| --- | --- | --- |
| Histórico público | `Partida.Evento(sequencia, jogadorId, acao, detalhePublico)`, lista `eventos`, `eventosJsonArray()` | Enviado em `visaoPublica.eventos` e no payload raiz. `sequencia` é 0 quando registrado por `registrarEventoPublico` e nos movimentos; **não serve** como marcador — usar índice da lista. |
| Registro de eventos | `Partida.registrarEventoPublico(jogadorId, acao, detalhe)` e `eventos.add(...)` em `aplicarComando` | Códigos existentes: `EVENTO`, `TEMPESTADE`, `NPC_ENTRADA`, `NPC_RETORNO`, `NPC_MOVIMENTO`, `NPC_RASTREIO`, `NPC_CONTROLE`, `MISSAO`, `ATAQUE_MERCANTE`, `MERCANTE`, `HABILIDADE_CAPITAO`, `SAQUE`, `MORTE`, `SUCESSAO`, `APOSENTADORIA`, `GUERRA`, `PREMIO`, `RECOMPENSA`, `PERDAO`, `MALANDRAGEM`, `ATIVIDADE_NAVAL`, `ENTERRO_OURO`, `ESPECIALISTA`, `FIM_DE_JOGO`, `DECLARAR_VITORIA`, além de uma entrada por comando com o `acao` do comando. |
| Evento ativo | `Rodada.eventoJson()` → `visaoPublica.eventoAtual` | `id`, `texto`, `efeitoCodigo`, `momento`, `placeholder`, `detalhes`. Nome da carta no catálogo (`Carta.detalhes().nome()`). |
| Eventos resolvidos | `ResolucaoEvento` (`evento`, `efeito`, `momento`, `aplicado`, `mantido`, `detalhe`, `ativacoes`) → `visaoPublica.eventosResolvidos` | Descreve o que o evento da rodada fez. |
| Demandas | `Tabuleiro.visaoPublicaJson().portos[].demanda` (id, mercadoria, descrição, revelada) | Tokens de demanda são sempre públicos (`Tabuleiro` linha ~160). Troca ocorre em `executarVendaPorto` (`tabuleiro.substituirDemanda`) — hoje só sinalizada em `extra.demandaTrocada`, **sem evento público**. |
| NPCs | `visaoPublica.npcs` + eventos `NPC_*` | Movimento/entrada/retorno registrados por `inserirNpc`/`ativarNpcPorChaveInterno`/`removerNpcDerrotado`. |
| Missões | `visaoPublica.missoes` (status/jogador) + `tabuleiro.missoesReveladas` | `preparacao.revelarMissaoDoBaralho()` em `atribuirMissaoEExporNova` **não** registra evento público de revelação. |
| Glória/recompensas | `visaoPublica.tabuleiro.gloriaPublica`, `trilhaGloria.meta` (`META_GLORIA_PADRAO = 10`), `trilhaRecompensas` | |
| Posições | `visaoPublica.posicoes[jogador]` (`zona`, `porto`, `local`, `emPorto`) | |
| Turno/rodada | `Turno` (`ACOES_PRINCIPAIS = 3`, `acoesRestantes`, `acaoPortoUtilizada`), `visaoPublica.rodada`, `jogadorAtivo`, `acoesRestantes`, `turno` | `turnosJogados` no servidor conta turnos por jogador. |
| Início de turno | `Partida.iniciarTurno(jogadorId)` (chamado em `encerrarTurnoAtual`/`iniciarNovaRodada`) | Ponto natural para montar o resumo. `aplicarInicioDeTurno` aplica efeitos de evento/tempestade. |
| Visão privada | `Partida.montarRecursos`: `capitao`, `navio`, `posicao`, `carga`, `ouro`, `tripulacaoAtual`, `cartasGloria`, `danos`, `missao`, `rumor`, `especialistas`, `modificacoes` | Bloco 3 (status) é derivável daqui + `visaoPublica`. |
| Capitães públicos | `preparacao.publica.capitaes[jogadorId]` (`nome`, `nacionalidade`, `portoOrigem`) | Nomes dos outros capitães após a revelação; fallback: nome da sala (`extrairNomesJogadores`) ou id. |

### 2.2 UI existente a reaproveitar

- `MermarTelaController`: telas dedicadas que substituem o `TabuleiroPanel`
  no `panel` (`telaComercio`, `telaAtaque`, `telaRelatorio`,
  `telaRecrutamento`, `telaResolucaoRumor`, `telaResolucaoMissao`),
  `voltarAoTabuleiro()`, `fecharTelasDedicadas()`, listener `ESTADO_PARTIDA`
  → `atualizarVisaoPartida(payload)`.
- `TelaResolucaoMissao` / `TelaResolucaoRumor` / `TelaRelatorioMissao`: layout
  de 3 colunas, mapa ao fundo, `EstiloComercioPorto` (madeira, placas,
  pergaminho, `BotaoPorto`, `textoCentralizado`, `fonte`, `fonteSans`), rodapé
  com botão único e `Esc` para confirmar.
- `DesenhoRelatorio` (extraído no plano irmão): `quebrarTexto`, desenho de
  dados etc.
- `ArtesMermar`: retratos de capitães (para os ícones da coluna 2) e arte de
  porto/mapa; fallback vetorial.
- `InformacoesPanel.atualizarHistorico`: exemplo de leitura crua de
  `visaoPublica.eventos` (fonte do resumo, mas em formato bruto).
- `MermarCabecalhoPanel`: já indica "Sua vez" e "Ações usadas"; não será
  substituído.

### 2.3 Lacunas identificadas

1. **Sem tela de resumo** no início do turno (o jogador só tem `InformacoesPanel`
   com histórico bruto e mensagens privadas).
2. **Sem marcador "desde o último turno do jogador"**: `eventos` não guarda
   por quem/quando foi lido; `sequencia` é 0 em muitos registros.
3. **Sem eventos públicos** para **troca de demanda** (`demandaTrocada`) e para
   **nova missão revelada** (`revelarMissaoDoBaralho`), necessários ao bloco 1.
4. **Sem sanitização/agrupamento** para o bloco 2: `detalhePublico` de alguns
   comandos carrega id/nome de carta (ex.: `Rumor <id> resolvido`) e precisa
   virar frase pública ("Resolveu um rumor") para RN02.
5. **Sem comando de confirmação (ACK)** do resumo para RN03 persistente
   (reconexão/reabertura).
6. Sem `TelaResumoInicioTurno` nem gatilho no controller.

## 3. Referência visual (`arte/feedback.jpeg`)

- **Topo:** placa `RESUMO DO TURNO - INÍCIO DA SUA VEZ`; abaixo
  `CAPITÃO EDWARD TAYLOR • Galeão "Sea Rover" (Havana)`; à direita:
  `OURO: 1.450`, `AÇÕES RESTANTES: 3/3`, `TURNO: 4 / 12`.
- **Painel central** `O QUE ACONTECEU DESDE O SEU ÚLTIMO TURNO`, 3 colunas
  de pergaminho:
  1. `EVENTOS DA MESA & TABULEIRO` com ícones e bullets
     (`EVENTO ATIVO: ...`, `TROCA DE DEMANDA: ...`, `NAVIO NPC: ...`,
     `MISSÃO REVELADA: ...`) e selo `MESA ATUALIZADA`.
  2. `AÇÕES DOS OUTROS JOGADORES`: um item por capitão (retrato + nome/nação +
     texto da ação, ex. `Aportou em Curaçao, vendeu 3 Especiarias e reparou o
     casco.`).
  3. `STATUS DA SUA EMBARCAÇÃO`: bullets
     (`Embarcação: Galeão "Sea Rover" (Intacto • Havana)`,
     `Tripulação: 4 / 4 (Completa)`,
     `Carga: 3 Mercadorias (1 Tabaco, 2 Madeiras)`,
     `Ouro no Baú: 1.450 | Pontos de Glória: 2 / 10`,
     `Notificação: Você tem 1 Missão Ativa em Port Royal`), com pequena
     ilustração de mapa/capitão.
- **Rodapé:** botão único `OK / VOLTAR AO TABULEIRO`.

> Observação: **`TURNO: 4 / 12` não tem regra correspondente no domínio**
> (não existe limite de rodadas; a partida termina por declaração/vitória ou
> encerramento). Mostrar `RODADA N` e/ou `TURNO DO JOGADOR N`; ver §10.

## 4. Fluxo UC-10

### 4.1 Gatilho (quando o modal abre)

O servidor monta o resumo em `Partida.iniciarTurno(jogadorId)` e o expõe em
`visaoPrivada.resumoTurno` enquanto não confirmado. O cliente abre o modal quando:

1. `visaoPrivada.resumoTurno` presente e `lido == false`;
2. `visaoPublica.jogadorAtivo == meuId` e partida não encerrada;
3. não há `decisaoPendente` do jogador (decisões têm precedência; o resumo
   abre quando ela for resolvida);
4. nenhuma tela dedicada está aberta (`telaComercio`, `telaAtaque`,
   `telaRelatorio`, `telaRecrutamento`, `telaResolucaoRumor`,
   `telaResolucaoMissao`, `telaResumo`);
5. o `id` do resumo não é o último já exibido nesta sessão (guarda local
   contra reabertura, RN03).

O gatilho fica em `MermarTelaController.atualizarVisaoPartida(payload)` após
`tabuleiro.atualizarVisaoPublica(...)`: `talvezAbrirResumoInicioTurno(payload)`.
Abrir o modal **não** envia comando; é uma tela de leitura.

### 4.2 Fluxo principal

1. `encerrarTurnoAtual` → `iniciarTurno` (jogador ativo recebe `Turno` novo com
   `acoesRestantes = 3`). O servidor gera `ResumoInicioTurno` (eventos desde o
   marco anterior desse jogador) e grava em `resumoTurnoPorJogador`.
2. `ESTADO_PARTIDA` chega ao cliente; `atualizarVisaoPartida` detecta o resumo
   pendente e abre `TelaResumoInicioTurno` no lugar do tabuleiro.
3. A tela desenha cabeçalho + 3 blocos (dados de `resumoTurno`, `visaoPublica`,
   `visaoPrivada.recursos`, `capitais` públicos e catálogo).
4. Jogador clica em **OK / VOLTAR AO TABULEIRO** (ou `Esc`):
   - tela chama `aoConfirmar` (controller) → envia
     `{acao:"CONFIRMAR_RESUMO", resumoId:<id>}` (comando livre, §6.3);
   - remove a tela e chama `voltarAoTabuleiro()`;
   - guarda `ultimoResumoMostradoId = id` para não reabrir.
5. Servidor marca `lido = true` e não reexpõe o resumo. Mapa liberado com
   3/3 ações intactas.

### 4.3 Bloco 1 — Eventos da Mesa & Tabuleiro

Fonte: `resumoTurno.mesa[]` (montado no servidor, §6.1) + estado atual.

- **Evento ativo**: item `EVENTO_ATIVO` com nome (catálogo), texto e detalhe
  de `eventosResolvidos` correspondente (se houver).
- **Trocas de demanda**: novos eventos públicos `DEMANDA_TROCADA` (§6.2)
  registrados em `executarVendaPorto` quando `demandaTrocada` (tokens são
  públicos; incluir porto e mercadoria da nova demanda).
- **NPCs**: eventos `NPC_ENTRADA`, `NPC_RETORNO`, `NPC_MOVIMENTO`,
  `NPC_RASTREIO`, `NPC_CONTROLE` do período.
- **Missões reveladas**: novo evento público `MISSAO_REVELADA` (§6.2) em
  `atribuirMissaoEExporNova`/`revelarMissaoDoBaralho` (porto + id público);
  incluir também eventos `MISSAO` (conclusão/fracasso) do período.
- **Eventos resolvidos** (`ResolucaoEvento.detalhe`) do período.
- **FA2**: se nenhum item → "Sem alterações na mesa desde o seu último turno"
  e selo apagado (`SEM ALTERAÇÕES`).
- Selo `MESA ATUALIZADA` quando houver ao menos um item.

### 4.4 Bloco 2 — Ações dos Outros Jogadores

Fonte: `resumoTurno.outrosJogadores[]` (servidor, §6.1).

- Filtro: `evento.jogadorId != destinatário` e índice `>=` marco do jogador.
- Agrupamento: por capitão/outro jogador, preservando a ordem cronológica dos
  eventos; nome exibido = `capitaes[jogadorId].nome` (`preparacao.publica`) +
  `(<Nação>)`; fallback: nome da sala / id.
- **RN02 — allowlist de frases públicas**: cada `Evento` é mapeado para uma
  frase curta por `codigo da ação`, **sem** ids/nomes de cartas, sem mão, sem
  valores/atributos privados. Exemplos de mapeamento:
  - `MOVER` → "Navegou para <zona>" / "Aportou em <porto>" (o detalhe já é
    público: posição pública);
  - `ACAO_PORTO` + `VENDER` → "Vendeu <n> carga(s) em <porto>";
  - `ACAO_PORTO` + `COMPRAR` → "Comprou <n> carga(s) em <porto>";
  - `ACAO_PORTO` + `ESTALEIRO` → "Visitou o estaleiro em <porto>";
  - `ACAO_PORTO` + `RECRUTAR` → "Recrutou tripulação em <porto>";
  - `ACAO_PORTO` + `RUMOR`/`INVESTIGAR_RUMOR` → "Obteve 1 rumor" /
    "Resolveu um rumor" (sem id, sem efeito, sem carta);
  - `ACAO_PORTO` + `MISSAO` → "Cuidou de uma missão em <porto>";
  - `RASTREAR` → "Rastreou na zona <zona>";
  - `ATACAR_MERCANTE`/`MERCANTE`/`SAQUE` → "Atacou um mercador" (o que já
    estiver no `detalhePublico` público, sem dados da mão);
  - `PASSAR` → "Passou a vez";
  - `TEMPESTADE`/`EVENTO`/`HABILIDADE_CAPITAO` → "Sofreu efeito de tempestade"
    / "Teve efeito de evento" (opcional; ou colocar em Mesa);
  - demais códigos → rótulo genérico "Realizou uma ação pública".
- **FA1**: lista vazia → "Nenhuma ação registrada ainda".
- O modelo nunca inclui `mensagensPrivadas` nem dados de `visaoPrivada` de
  outros jogadores.

### 4.5 Bloco 3 — Status da Sua Embarcação

Derivado **no cliente** do estado atual (sem campos novos de servidor):

- **Embarcação**: `<tipoRotulo> "<nome/id>"` + estado do casco
  (`recursos.danos`: zero → `Intacto`, senão `Com danos (n)`), posição
  (`zona`/`porto` do `recursos.posicao` ou `posicoes[meuId]`, nome via
  catálogo);
- **Tripulação**: `<recursos.tripulacaoAtual>/<recursos.navio.tripulacao>`
  (`Completa` quando igual; `Reduzida` caso contrário);
- **Carga**: `<total> Mercadoria(s)` + agrupamento por mercadoria
  (`1 Tabaco, 2 Madeiras`), usando `recursos.carga[].mercadoria`;
- **Ouro no Baú**: `recursos.ouro`; **Pontos de Glória**:
  `tabuleiro.gloriaPublica[meuId]` / `tabuleiro.trilhaGloria.meta`;
- **Notificações/alertas**: missão ativa (`recursos.missao.nome` + porto),
  rumor ativo (`recursos.rumor`), cartas de glória na mão, decisão pendente,
  recompensas ativas (`trilhaRecompensas`).
- Fallbacks quando faltar dado: `—` / "Sem dados".

### 4.6 Cabeçalho, rodapé e regras

- **Cabeçalho**: título `RESUMO DO TURNO - INÍCIO DA SUA VEZ`; subtítulo
  `CAPITÃO <nome> • <TipoNavio> "<navio>" (<porto ou zona>)`; direita:
  `OURO: <n>`, `AÇÕES RESTANTES: <acoesRestantes>/<Turno.ACOES_PRINCIPAIS>`
  (3/3 no início), `RODADA: <rodada>`.
- **RN01**: `CONFIRMAR_RESUMO` não altera `turnoAtual` nem `acoesRestantes`;
  visualização/confirmação não consome ação.
- **RN03**: guarda local (`ultimoResumoMostradoId`) + `lido` no servidor;
  reabrir menus/telas não reexibe; reconexão com `lido=true` não reexibe.
- **Rodapé**: botão único `OK / VOLTAR AO TABULEIRO` (nome
  `confirmarResumoInicioTurno`); `Esc` confirma; label de feedback (ex.:
  "Resumo lido — bom turno!").
- Enquanto o resumo está aberto, a interação com o mapa fica indisponível
  porque o tabuleiro está substituído pela tela (padrão das telas dedicadas).
  Ações pelo painel lateral (`AcoesPanel`) permanecem possíveis apenas se o
  jogador agir por lá; ver decisão §10 (bloquear ou não).

## 5. Especificação da tela `TelaResumoInicioTurno`

Arquivo novo:
`plugin-mermar/src/main/java/com/dsg/nexusmod/mermar/TelaResumoInicioTurno.java`
(`final class extends JPanel`), modelada em `TelaResolucaoMissao`.

- Construtor: `(Catalogo catalogo, Runnable aoConfirmar, BarramentoRede barramento)`;
  `iniciar(JsonObject payload)` (último estado), `desativar()` (remove ouvinte),
  `onConfirmar` disparado pelo botão/Esc.
- Recebe `ESTADO_PARTIDA` (atualiza os blocos e o status em tempo real se
  chegar outro estado enquanto aberto).
- Layout: `setBorder(EmptyBorder(72, 24, 14, 24))`, `preferredSize` ~`1180x760`,
  mínimo ~`980x640`; `painelConteudo` com `GridLayout(1,3,14,0)`, borda/gradiente
  de madeira e placa `O QUE ACONTECEU DESDE O SEU ÚLTIMO TURNO`.
- Fundo `paintComponent`: `mermar/arte/arte_tabuleiro.jpeg` escurecido (fallback
  `EstiloComercioPorto.pintarFundoMadeira`); cabeçalho desenhado com
  `pintarPlacaTitulo`/texto.
- **Painel 1** (`EVENTOS DA MESA & TABULEIRO`): `pintarCartaoPergaminho`;
  ícones vetoriais (bússola, token de demanda, navio, pergaminho) +
  `quebrarTexto`; selo `MESA ATUALIZADA` (ou `SEM ALTERAÇÕES`) com forma
  circular/ovóide e tinta vermelha.
- **Painel 2** (`AÇÕES DOS OUTROS JOGADORES`): pergaminho; por capitão um
  retrato (`ArtesMermar` — fallback círculo com iniciais via
  `EstiloComercioPorto.iniciais`) + nome/nação + linhas de ação; rolagem
  visual (limitar linhas e indicar "… e mais N ações") quando exceder a altura.
- **Painel 3** (`STATUS DA SUA EMBARCAÇÃO`): pergaminho; bullets; pequena
  ilustração de mapa/capitão (arte de `arte_tabuleiro.jpeg` recortada ou
  fallback vetorial).
- **Rodapé**: `feedbackLabel` + `BotaoPorto("OK / VOLTAR AO TABULEIRO", true)`;
  `InputMap`/`ActionMap` para `Esc`.
- Getters para teste: `textoEventosMesa()`, `textoOutrosJogadores()`,
  `textoStatus()`, `botaoConfirmar()`, `resumoId()`, `confirmado()`.

## 6. Contrato de dados

### 6.1 Servidor: `ResumoInicioTurno` (visão privada)

Novo mapa `resumoTurnoPorJogador` + `Map<String, Integer> marcoEventosPorJogador`
(índice em `eventos` registrado quando o resumo do jogador é montado). Em
`iniciarTurno(jogadorId)`:

1. `int marco = marcoEventosPorJogador.getOrDefault(jogadorId, 0);`
2. coleta `eventos.subList(marco, eventos.size())`;
3. monta `ResumoInicioTurno` (`id`, `rodada`, `turnoDoJogador`, `lido=false`,
   `mesa[]`, `outrosJogadores[]`);
4. `marcoEventosPorJogador.put(jogadorId, eventos.size())`;
5. `resumoTurnoPorJogador.put(jogadorId, resumo)`.

Em `visaoPrivadaPara(jogadorId)`: se existir resumo **não lido**, incluir
`builder.put("resumoTurno", resumo.paraJson())` (topo da `visaoPrivada`).
Depois de lido, omitir.

JSON proposto (`resumoTurno`):

```json
{
  "id": "R3-J1-T2",
  "rodada": 3,
  "turnoDoJogador": 2,
  "lido": false,
  "mesa": [
    {"tipo": "EVENTO_ATIVO", "evento": "CARTA-EVENTO-07", "texto": "..."},
    {"tipo": "DEMANDA", "porto": "P04", "portoNome": "Port Royal", "texto": "Demanda trocada para Tecidos"},
    {"tipo": "NPC", "npc": "N05", "texto": "Fragata francesa Le Redoutable avistada rumo a Port Royal"},
    {"tipo": "MISSAO", "missao": "CARTA-MISSAO-13", "texto": "Nova missão no porto de Havana"},
    {"tipo": "EVENTO", "texto": "..."}
  ],
  "outrosJogadores": [
    {"jogador": "J2", "capitao": "Van der Meer", "nacao": "HOLANDA",
     "acoes": [{"acao": "ACAO_PORTO", "texto": "Aportou em Curaçao"}, {"acao": "PORTO", "texto": "Vendeu 3 carga(s)"}]}
  ]
}
```

- `mesa[]` e `outrosJogadores[]` são **derivados no servidor** (evita vazar
  dados privados e fixa o marco "desde o último turno").
- `status` não entra no payload: é calculado no cliente (§4.5).
- `id` determinístico: `"R" + rodada + "-" + jogador + "-T" + turnoDoJogador`.

### 6.2 Novos eventos públicos (aditivos)

- `DEMANDA_TROCADA`: registrar em `executarVendaPorto` quando
  `demandaTrocada` (`"Demanda trocada no porto <portoId>: agora <mercadoria>"`).
- `MISSAO_REVELADA`: registrar em `atribuirMissaoEExporNova` /
  `revelarMissaoDoBaralho` quando uma carta de missão é revelada
  (`"Nova missão disponível no porto <porto>"`).
- Os demais já existem (`NPC_*`, `EVENTO`, `TEMPESTADE`, `MISSAO` etc.).

### 6.3 Comando livre de confirmação

- Nova constante `Partida.ACAO_CONFIRMAR_RESUMO = "CONFIRMAR_RESUMO"`.
- Em `aplicarComando`, tratar **antes** do bloco de turno (como
  `ACAO_RESOLVER_DECISAO`), sem entrar em `eventos` nem em
  `turnoAtual.marcarAcaoExecutada()`/`consumirAcao()`:
  - valida `turnoAtual != null && turnoAtual.jogadorId().equals(jogadorId)`
    (ou que o resumo pendente pertence ao jogador), `resumoId` confere;
  - marca `resumoTurnoPorJogador.get(jogadorId)` com `lido = true`;
  - devolve `ResultadoComando` (`aplicado=true`) e atualiza
    `ultimaSequenciaPorJogador`/`resultadosPorJogador` (para manter a
    monotonicidade da sequência) e `versao++`.
  - em duplicidade/redo: retorna `duplicado=true` como os demais comandos.
  - não consome ação (RN01) e não aparece no histórico público.

### 6.4 Payloads consumidos pela tela

`payload.visaoPrivada.resumoTurno` (blocos 1 e 2), `payload.visaoPublica`
(`eventoAtual`, `eventosResolvidos`, `posicoes`, `acoesRestantes`, `rodada`,
`jogadorAtivo`, `tabuleiro`), `payload.visaoPrivada.recursos`,
`payload.preparacao.publica.capitaes` e `payload.sala` (nomes).

## 7. Mudanças por arquivo

| Arquivo | Mudança |
| --- | --- |
| `plugin-mermar/src/main/java/com/dsg/nexusmod/mermar/TelaResumoInicioTurno.java` (novo) | Tela conforme §5; getters para teste; botão/Esc disparam `aoConfirmar`. |
| `.../dominio/Partida.java` | `ResumoInicioTurno` (+ `paraJson`), `resumoTurnoPorJogador`, `marcoEventosPorJogador`, montagem em `iniciarTurno`, exposição em `visaoPrivadaPara`; `ACAO_CONFIRMAR_RESUMO` + handler livre; eventos `DEMANDA_TROCADA` e `MISSAO_REVELADA`. |
| `.../ResumoEventosPublicos.java` (novo, pacote `mermar` ou `dominio`) | Mapeia `Evento` público → frase/resumo e agrupa por jogador; allowlist da RN02 (reutilizada pelo servidor ao montar o resumo). |
| `.../MermarTelaController.java` | Campo `telaResumoInicioTurno`; `talvezAbrirResumoInicioTurno(payload)` em `atualizarVisaoPartida`; `abrirTelaResumoInicioTurno(payload)`; `confirmarResumoInicioTurno()` (envia `CONFIRMAR_RESUMO`, `voltarAoTabuleiro()`); incluir a tela em `voltarAoTabuleiro`, `fecharTelasDedicadas`, `onChange`, `atualizarTelaAtaque` (não abrir decisão por cima); `telaResumo()` para teste. |
| `.../AcoesPanel.java` | (Decisão §10) opcionalmente desabilitar ações enquanto a tela de resumo está aberta (`estado`/flag) para cumprir "antes de liberar a interação no mapa". |
| `.../ArtesMermar.java` | (Se preciso) expor retrato do capitão por id para a coluna 2; senão usar iniciais. |
| `plugin-mermar/README.md` | Documentar o fluxo "Resumo do Turno (início da vez)" e o comando `CONFIRMAR_RESUMO`. |

## 8. Testes (focados na mudança)

1. **Domínio** (`.../dominio/ResumoInicioTurnoTest.java`, novo; usar
   `FixtureFase08`/`FixtureFase06` e padrão de `PartidaTest`):
   - primeiro turno: `resumoTurno` presente para o jogador da vez com
     `lido=false`, `outrosJogadores` vazio e evento ativo em `mesa`;
   - após ações de outro jogador e volta do turno: `outrosJogadores` contém
     somente ações do outro jogador, na ordem; `mesa` contém os eventos do
     período; `marcoEventosPorJogador` avançado;
   - **RN01**: `CONFIRMAR_RESUMO` não altera `acoesRestantes` nem `turno` e
     não cria entrada em `eventos`; `lido=true` e `resumoTurno` some da
     visão privada; reenvio devolve `duplicado`;
   - **RN02**: resumo não contém id/nome de carta de rumor nem conteúdo de
     `mensagensPrivadas`; `Rumor`/`MISSAO` mapeados para frases genéricas;
   - `DEMANDA_TROCADA` emitido na troca de demanda (venda em demanda);
   - `MISSAO_REVELADA` emitido ao revelar nova missão.
2. **Tela** (`TelaResumoInicioTurnoTest`, headless, modelo
   `TelaRelatorioMissaoTest`):
   - `visaoPrivada.resumoTurno` + visões → `textoEventosMesa()` com os itens
     e `textoOutrosJogadores()` agrupado por capitão;
   - FA1 (outros vazio) → "Nenhuma ação registrada ainda";
   - FA2 (mesa vazia) → "Sem alterações na mesa desde o seu último turno";
   - `textoStatus()` com embarcação, casco, tripulação, carga, ouro, glória e
     alerta de missão ativa;
   - botão/Esc chama `aoConfirmar` uma única vez; `confirmado()` true.
3. **Controller** (`MermarTelaControllerTest`):
   - `ESTADO_PARTIDA` com `resumoTurno` para o meu jogador abre a tela e
     substitui o tabuleiro; não abre para turno alheio, com `lido=true`, ou
     com `decisaoPendente` (abre depois);
   - estados repetidos com o mesmo `resumoId` não reabrem (RN03);
   - confirmar envia `CONFIRMAR_RESUMO`, fecha a tela e devolve o tabuleiro;
     `fecharTelasDedicadas` limpa a tela.
4. **Regressão:** `mvn -pl plugin-mermar test` (suíte atual verde).

## 9. Verificação e commit local

1. `mvn -pl plugin-mermar test` — todos os testes verdes.
2. (Opcional) `mvn -pl plugin-mermar -am clean package -DskipTests`.
3. Commit **local** (nunca `git push`, convenção do plugin), por exemplo:
   `feat(plugin-mermar): resumo do turno no início da vez (UC-10)`
   com trailer `Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>`.
4. Atualizar `plugin-mermar/README.md` (fluxo e contagem de testes, se
   citada).

## 10. Decisões em aberto (confirmar antes de codificar)

1. **`TURNO: 4 / 12` da arte:** não existe limite de rodadas no domínio;
   exibir `RODADA <n>` (e/ou `TURNO DO JOGADOR <n>`) sem `/12`, ou confirmar
   se haverá regra de rodadas máxima.
2. **RN03 persistido:** implementar `CONFIRMAR_RESUMO` no servidor (propõe-se
   sim; sobrevive a reconexão) ou só guarda local no cliente (`ultimoResumoMostradoId`)?
3. **Bloqueio do painel lateral:** enquanto o resumo está aberto, desabilitar
   `AcoesPanel` (para garantir "antes de liberar a interação no mapa") ou manter
   apenas a troca do tabuleiro?
4. **Ordem com decisão pendente:** se o turno começa com `decisaoPendente`
   (ex.: descarte obrigatório), abrir o resumo depois da decisão (proposto) ou
   antes?
5. **Conteúdo do bloco 2:** confirmar a allowlist de frases (ex.: mostrar ou
   não valores de ouro em vendas/saques no resumo; mostrar zona exata de
   movimento dos outros, já pública em `posicoes`).
6. **Escopo do bloco 1:** incluir também `eventosResolvidos` do início da
   rodada e eventos `HABILIDADE_CAPITAO`/`TEMPESTADE` ou restringir a evento,
   demanda, NPC e missão?
7. **Novos eventos públicos** (`DEMANDA_TROCADA`, `MISSAO_REVELADA`):
   confirmar que não expõem conteúdo não permitido (demanda é pública; missão
   revelada usa só porto/id público).

## 11. Critérios de conclusão da implementação (obrigatório)

A implementação deste plano **não** está concluída enquanto os dois itens
abaixo não forem cumpridos:

1. **Testes passando:** executar `mvn -pl plugin-mermar test` (ou
   `mvn -pl plugin-mermar -am clean test` em clone limpo) e obter a suíte
   inteira verde — incluindo os novos testes de domínio, tela e controller
   descritos em §8, sem regressão dos testes existentes.
2. **Commit local:** criar o commit **local** no Git com código, testes e
   documentação (`plugin-mermar/README.md`) juntos, usando a mensagem sugerida
   em §9 e o trailer
   `Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>`.
   É proibido `git push` (convenção do repositório: apenas commits locais).

Ao final, reportar: o que foi implementado, os comandos de teste executados e
o resultado, o hash do commit local e o que ficou pendente/bloqueado
(decisões de §10).
