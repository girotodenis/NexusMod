# Plano — Seleção de Capitão em Lote (alternativa ao sorteio direto) — plugin-mermar

> **Natureza:** plano de implementação. Nada foi alterado no código.
> **Referência visual:** [`arte/selecao_capitaes.png`](arte/selecao_capitaes.png)
> (tela "SELEÇÃO INICIAL: CAPITÃO & EMBARCAÇÃO").
> **Planos irmãos (mesmo padrão de tela dedicada):**
> [plano-tela-combate.md](plano-tela-combate.md),
> [plano-tela-resolver-rumor.md](plano-tela-resolver-rumor.md),
> [plano-tela-resolver-missao.md](plano-tela-resolver-missao.md) e
> [plano-tela-resumo-turno.md](plano-tela-resumo-turno.md).
> **Escopo:** plugin `plugin-mermar` (servidor autoritativo em `Preparacao` /
> `Partida`, cliente Swing/Java2D recebendo `ESTADO_PARTIDA` pelo
> `BarramentoRede`, configuração global via `SettingsContributor`).
> **Regra de conclusão (obrigatória):** a implementação só é considerada
> finalizada quando **todos os testes passarem** (`mvn -pl plugin-mermar test`)
> e for criado o **commit local** (nunca `git push`). Ver §12.

## 1. Objetivo

Criar uma **opção alternativa de distribuição de capitães**, escolhida pela
**configuração global** do plugin, mantendo o comportamento atual como
**padrão**:

| Modo | Configuração global | Comportamento |
| --- | --- | --- |
| `SORTEIO_DIRETO` (**padrão**) | chave ausente ou `false` | Comportamento atual: na `Preparacao` cada jogador recebe **1 capitão aleatório**; os demais ficam na reserva global; a sucessão sorteia da reserva global. Tela de seleção **não** aparece. |
| `LOTE_ESCOLHA` (alternativa) | chave `true` | Na `Preparacao` os capitães são **embaralhados e divididos por igual** entre os jogadores (sobra vai para a reserva). Depois de a partida iniciar, abre a **Tela de Seleção de Capitão & Embarcação**: o jogador vê **todos os capitães do seu lote**, escolhe 1 e escolhe a embarcação inicial (escuna ou caravela). Na **morte** ou **aposentadoria**, a mesma tela reabre para o jogador escolher entre os capitães **que sobraram do lote dele** e a embarcação; só ele pode usar o próprio lote. |

Escopo funcional (UC-15 — Seleção de capitão em lote):

- **Ator:** cada jogador da sala (escolha própria); na sucessão, o jogador
  afetado (morte ou aposentadoria).
- **Pré-condições (`LOTE_ESCOLHA`):** a partida iniciou; o servidor divide os
  capitães do catálogo em lotes iguais (`floor(N / P)`) e publica o modo.
- **Pós-condições:** jogador confirma 1 capitão do lote + escuna/caravela;
  depois de todos confirmarem a preparação é revelada como hoje; na sucessão,
  o capitão escolhido assume no próximo turno com o navio escolhido.
- **FA1 (resto da divisão):** capitães que sobram da divisão (`N mod P`) ficam
  na reserva global e **não** entram em nenhum lote (não são escolhíveis nesse
  modo; ver §10).
- **FA2 (lote esgotado):** na morte/aposentadoria sem capitães restantes no
  lote, a partida encerra por "sem capitão substituto" como hoje.
- **RN01:** o modo vem do **anfitrião** (configuração global do host); os
  convidados seguem o estado publicado pelo servidor, nunca a própria
  configuração local.
- **RN02:** no modo lote o capitão do jogador só pode sair do lote dele; não se
  escolhe capitão de outro lote nem o resto da reserva global.
- **RN03:** no modo lote a sucessão **não é sorteada** — é escolhida pelo
  jogador na tela, com embarcação (escuna/caravela).
- **RN04:** a escolha inicial já confirmada não pode ser trocada enquanto a
  preparação não for revelada (mesma regra de `escolherNavio` atual).
- **RN05:** em `SORTEIO_DIRETO` nada muda (sorteio direto, sucessão
  automática, sem nova tela) — os testes existentes permanecem válidos.

## 2. Estado atual do código (o que já existe e será reutilizado)

| Peça | Onde | Situação |
| --- | --- | --- |
| Distribuição de capitães | `dominio/Preparacao.sortearCapitaes()` (`Preparacao.java:241-257`) | Embaralha `catalogo.capitaes()`, dá 1 por jogador e o resto vai para `capitaesReserva`. Preenche `capitaes` e `posicoes`. |
| Reserva global (sucessão) | `Preparacao.retirarCapitaoReserva / devolverCapitaoReserva / capitaesReservaRestantes` | FIFO global usada por `Partida.sortearSucessor()` (`Partida.java:10459-10477`). |
| Substituição do capitão | `Preparacao.definirCapitao(jogadorId, capitao)` | Troca capitão e posição inicial na sucessão. |
| Escolha de embarcação inicial | `Preparacao.escolherNavio(jogadorId, tipo)` + `escolherNavio` (`revelar()` quando todos escolhem) | Gera `ResultadoEscolha(aplicado, duplicado, revelou)`. |
| Comando de preparação | `Partida.ACAO_ESCOLHER_NAVIO` (`Partida.aplicarComandoPreparacao`, `Partida.java:7263-7303`) | Lê `navio`/`tipoNavio`, chama `preparacao.escolherNavio`, publica `revelada`. |
| Criação da preparação | `ServidorPartida.tratarIniciar` (`ServidorPartida.java:311-320`) | `new Preparacao(catalogo, sala.idsParticipantes(), aleatoriedade)`. |
| Jogador passivo (testes de rede) | `ServidorPartida.proximoComandoJogadorPassivo` (`ServidorPartida.java:373-410`) | Envia `ESCOLHER_NAVIO` com `ESCUNA`. |
| Sucessão | `Partida.SucessaoPendente` (`Partida.java:536-550`), `processarMorteJogador` (`Partida.java:10370-10405`), `executarAposentadoria` (`Partida.java:10625-10662`), `aplicarSucessaoPendente` (`Partida.java:10506-10546`), `iniciarTurno` (`Partida.java:7021-7024`) | Na morte/aposentadoria sorteia da reserva, registra `SucessaoPendente` e aplica no início do próximo turno. |
| Vista privada de sucessão | `Partida` (`Partida.java:7711-7719`) | Publica `sucessaoPendente` (`motivo`, `capitao`, `portoOrigem`, `navio`). Hoje sem consumo na UI. |
| Retirada | `Partida.ACAO_APOSENTAR` (`Partida.java:47, 836`) | Chamada pelo botão "Aposentar capitão" em `AcoesPanel.java:704-705` (painel de ações). |
| Preparação na UI | `AcoesPanel.atualizarBarco()` (`AcoesPanel.java:811-818`) e `CartasJogadorPanel.java:545-548, 677` | Botões de escuna/caravela no painel de ações. |
| Telas dedicadas | `MermarTelaController` (`atualizarVisaoPartida`, `abrirTela*`, `voltarAoTabuleiro`) + `EstiloComercioPorto` + `BarramentoRede` | Padrão a seguir (ex.: `TelaCombate`, `TelaResumoInicioTurno`). |
| Configuração global | `SettingsContributor` / `SettingsField.bool(...)` + `PluginServices.settings().get("mermar", chave, "false")` | Já exposto ao plugin; `plugin-mermar` ainda **não** contribui seção. |
| Rede/sala | `SessaoRede.hospedar(...)` → `ServidorPartida`; `ConfiguracaoRede` (de `mermar/rede.properties`) | Parâmetros de rede; não precisa mudar. |

## 3. Configuração global do modo

### 3.1 Contribuição da seção

Novo `MermarSettingsContributor` anotado com `@Extension` (o
`pf4j-maven-plugin`/`ExtensionAnnotationProcessor` já está no `pom.xml` e gera
`META-INF/extensions.idx`; o `HostBootstrap` registra todo
`SettingsContributor` no `SettingsService`):

```java
@Extension
public class MermarSettingsContributor implements SettingsContributor {
    public static final String ID = "mermar";                         // == plugin.id
    public static final String CHAVE_MODO_CAPITAES = "preparacao.capitaesPorLote";

    @Override public String id() { return ID; }
    @Override public String title() { return "Mermar"; }
    @Override public List<SettingsField> fields() {
        return List.of(SettingsField.bool(CHAVE_MODO_CAPITAES,
                "Distribuir capitães em lotes e permitir que cada jogador escolha o seu (tela de seleção)",
                false));
    }
}
```

- **Padrão `false`** → `SORTEIO_DIRETO` (comportamento atual).
- `SettingsField` só suporta `BOOLEAN`/`TEXT`; por isso a chave é booleana
  (`"true"` → `LOTE_ESCOLHA`, qualquer outro valor → `SORTEIO_DIRETO`).
- Rótulo final em português: "Distribuir capitães em lotes e permitir que cada
  jogador escolha o seu (tela de seleção de capitão e embarcação)".

### 3.2 Leitura e propagação (servidor autoritativo)

1. `MermarEstadoJogo` guarda os `PluginServices` recebidos em
   `publicarNaSessao(...)`/`obter(services)` e expõe
   `ModoCapitaes modoCapitaes()` que lê
   `services.settings().get("mermar", CHAVE_MODO_CAPITAES, "false")`.
   Ler **na hora de hospedar/iniciar**, não no `start()` do plugin, para que
   alterar a configuração valha sem recarregar o plugin.
2. `SessaoRede.hospedar(...)` recebe `ModoCapitaes` e repassa ao
   `ServidorPartida` (novo campo/parâmetro; sobrecargas existentes assumem
   `SORTEIO_DIRETO` para não quebrar testes).
3. `ServidorPartida.tratarIniciar` cria
   `new Preparacao(catalogo, sala.idsParticipantes(), aleatoriedade, modo)`.
4. O modo é **publicado** no estado (`preparacao.publica.modoCapitaes`) e
   também em `ESTADO_SALA` (informativo, opcional: "Modo de capitães: Lote /
   Sorteio"). O cliente **não** lê a configuração local para decidir a tela —
   apenas o payload do servidor (RN01).
5. Congelado por partida: alterar a configuração exige hospedar de novo.

## 4. Domínio — `Preparacao`

### 4.1 Novo enum

`dominio/ModoCapitaes.java`:

```java
public enum ModoCapitaes { SORTEIO_DIRETO, LOTE_ESCOLHA }
```

### 4.2 Distribuição

`Preparacao` ganha o campo `modo` (construtores atuais → `SORTEIO_DIRETO`).

- Embaralha `disponiveis = catalogo.capitaes()` como hoje
  (`aleatoriedade.embaralhar`), valida `exigirConteudo("capitães", N, P)`.
- `SORTEIO_DIRETO`: exatamente o código atual (1 por jogador + `capitaesReserva`).
- `LOTE_ESCOLHA`:
  - `porJogador = N / P` (piso); cada jogador recebe `porJogador` capitães
    consecutivos da lista embaralhada → `lotes.put(jogador, List.copyOf(bloco))`;
  - o resto `N % P` (0..P-1) vai para `capitaesReserva` (não escolhível);
  - `capitaes` e `posicoes` ficam **vazios** até a escolha;
  - valida `validarCapitaoNoMapaConfirmado` em todos, como hoje.
- Com `N = 16` (catálogo oficial) e `P = 4` → 4 por jogador, 0 na reserva;
  `P = 5` → 3 por jogador, 1 na reserva; `P = 3` → 5 por jogador, 1 na reserva.

### 4.3 Escolha inicial (capitão + embarcação)

Novo método `Preparacao.escolherInicial(String jogadorId, String capitaoId,
TipoNavio tipo)` reaproveitando `ResultadoEscolha`:

- `SORTEIO_DIRETO`: delega a `escolherNavio(jogadorId, tipo)` (ignora
  `capitaoId`/exige que seja o sorteado se informado).
- `LOTE_ESCOLHA`:
  - fase tem que ser `ESCOLHA_NAVIO` (`REVELADA` → `DECISAO_INVALIDA`);
  - `capitaoId` obrigatório e pertencente a `lotes.get(jogadorId)`;
  - se o jogador já confirmou: mesma dupla → `ResultadoEscolha(false, true, false)`;
    diferente → `DECISAO_INVALIDA` (RN04);
  - registra `capitaes.put(jogadorId, capitao)`,
    `posicoes.put(jogadorId, new PosicaoInicial(capitao.portoOrigem(), zonaDoPorto(porto)))`
    e `escolhas.put(jogadorId, tipo)`;
  - remove o capitão escolhido de `disponiveisSucessao` do jogador;
  - quando todos escolheram → `revelar()` (que já usa `capitaes.get(jogador)`
    e `escolhas.get(jogador)`; nenhum ajuste necessário).
- `escolherNavio(jogadorId, tipo)` permanece para `SORTEIO_DIRETO`.

### 4.4 Lote para sucessão

Novos campos: `lotes` (lote original, para exibição) e
`disponiveisSucessao` (cópia de `lotes` menos o capitão ativo e menos os já
usados em sucessão).

APIs novas:

- `ModoCapitaes modo()`
- `List<Capitao> loteDe(String jogadorId)` (para a visão privada)
- `int capitaesRestantesNoLote(String jogadorId)` — em `LOTE_ESCOLHA`:
  `disponiveisSucessao.size()`; antes da escolha inicial = `lote.size()`
  (a UI mostra `lote.size() - 1` quando há cartão selecionado, como no mockup).
- `boolean temCapitaoNoLote(String jogadorId)`
- `Optional<Capitao> escolherCapitaoSucessor(String jogadorId, String capitaoId)`
  — valida pertencimento a `disponiveisSucessao`, remove e retorna o capitão
  (erro `SUCESSAO_INVALIDA` se não pertence).
- `retirarCapitaoReserva / capitaesReservaRestantes` continuam apenas para
  `SORTEIO_DIRETO`. Em `LOTE_ESCOLHA` a reserva global não é consumida (RN02).

### 4.5 Visões (contrato — §7)

- **Pública** (`preparacao.publica`), sempre:
  - `"modoCapitaes": "SORTEIO_DIRETO" | "LOTE_ESCOLHA"`;
  - em `LOTE_ESCOLHA` e antes de revelar: `"capitaesPorJogador": 4`,
    `"capitaesNaReserva": 0`, `"jogadores": 4` (com `P = 5`: 3, 1, 5)
    (contador global do mockup no canto superior direito);
  - depois de revelar: `capitaes`, `navios`, `posicoes`, `primeiroJogador`
    como hoje.
- **Privada** (`preparacao.privada`), em `LOTE_ESCOLHA` e antes de revelar:
  - `"modoCapitaes": "LOTE_ESCOLHA"`;
  - `"loteCapitaes": [capitaoJson...]` — o lote inteiro do jogador
    (reaproveita `capitaoJson`, com nome, nacionalidade, porto, perícias e
    habilidade);
  - `"capitaesRestantesNoLote": 2` — capitães que sobrarão para sucessão;
  - `"decisaoPendente"`: `{ "id": "PREPARACAO_ESCOLHA_CAPITAO_NAVIO",
    "jogador": "...", "descricao": "Escolher 1 capitão do lote e a embarcação inicial",
    "opcoes": ["ESCUNA","CARAVELA"], "capitaes": ["CAP-03","CAP-07","CAP-11"] }`;
  - `"escolhaNavio"`/`"capitao"` quando já confirmado (como hoje para `navio`).

## 5. Domínio — sucessão em `LOTE_ESCOLHA`

### 5.1 Morte (`processarMorteJogador`)

- `SORTEIO_DIRETO`: inalterado (`sortearSucessor` → `SucessaoPendente` com
  capitão, evento, `portoOuroEnterrado`).
- `LOTE_ESCOLHA`:
  - se `!preparacao.temCapitaoNoLote(jogadorId)` → `encerrarSemSubstituto()`
    (FA2), como hoje quando a reserva acaba;
  - senão cria `SucessaoPendente(jogadorId, MORTE, null, null)`
    (**capitão ainda não escolhido**), registra evento público "Capitão de X
    morreu; escolha o próximo capitão do lote" e **não** define
    `portoOuroEnterrado` ainda (só ao aplicar, com `novo.portoOrigem()`).

### 5.2 Aposentadoria (`executarAposentadoria`, comando `APOSENTAR`)

- `SORTEIO_DIRETO`: inalterado.
- `LOTE_ESCOLHA`: mesma regra; o retorno do comando passa a levar
  `"escolhaSucessorPendente": true` (sem `"sucessor"`/`"portoOrigemSucessor"`)
  e o evento público "Capitão aposentou-se; escolha o sucessor do lote". A
  tela abre **imediatamente** após o `APOSENTAR` (o painel de ações envia o
  comando e o estado atualizado traz `sucessaoPendente` com escolha pendente).

### 5.3 Comando de escolha do sucessor

Novo `Partida.ACAO_ESCOLHER_SUCESSOR = "ESCOLHER_SUCESSOR"`:

```json
{ "acao": "ESCOLHER_SUCESSOR", "capitao": "CAP-07", "navio": "ESCUNA" }
```

- Processado no início de `aplicarComando` (depois do bloco da preparação,
  **antes** do portão de `decisaoPendente`, como `ACAO_CONFIRMAR_RESUMO`),
  somente quando existe `sucessoesPendentes.get(jogadorId)` com capitão nulo;
  caso contrário → rejeição `SUCESSAO_INVALIDA` (inclui `SORTEIO_DIRETO`).
- Valida `capitao` via `preparacao.escolherCapitaoSucessor(jogadorId, id)`
  (só do próprio lote) e `navio` via `TipoNavio.escolhaInicial()` (escuna ou
  caravela; reaproveita validação de `definirNavioSucessao`).
- `definirNavioSucessao` deixa de ser código morto: o comando reutiliza a
  lógica de validação.
- Grava `SucessaoPendente.capitao` e `navioEscolhido`, incrementa `versao`,
  devolve `ResultadoComando` com `aplicado`, `capitao`, `navio`.
- `iniciarTurno(jogadorId)`: se há `sucessaoPendente` com capitão nulo →
  **não** aplica; abre `decisaoPendente` (`ID_DECISAO_SUCESSAO_LOTE`,
  jogador, opções = ids do lote restante) e mantém o turno bloqueado até
  `ESCOLHER_SUCESSOR` (o comando é aceito mesmo com `decisaoPendente` aberta;
  ao resolver, limpa `decisaoPendente`, aplica a sucessão via
  `aplicarSucessaoPendente` e monta o resumo do turno normalmente).
- `aplicarSucessaoPendente`: inalterado no `SORTEIO_DIRETO`. Em
  `LOTE_ESCOLHA`, se `pendente.capitao == null` → retorna sem remover a
  pendência; com capitão escolhido, aplica exatamente como hoje (capitão,
  navio `navioEscolhido`, ouro/ouro enterrado, cartas de glória iniciais,
  posição no porto de origem, limpeza de `capitaesMortos`, eventos).
- `sucessaoPendente` na vista privada (`Partida.java:7711-7719`) passa a
  incluir:
  - `"escolhaPendente": true|false` (capitão nulo);
  - `"lote": [capitaoJson...]` (disponíveis deste jogador) quando pendente;
  - `"capitaesRestantesNoLote": n`;
  - mantém `motivo`, `capitao`, `portoOrigem`, `navio`.

> Observação: `partida` já publica `capitaesEmSucessao` na visão pública
> (`Partida.java:7452`); nada muda aí.

## 6. Rede e servidor

- `ServidorPartida`: campo `ModoCapitaes modo` (parâmetro novo; construtores
  atuais usam `SORTEIO_DIRETO`), usado em `tratarIniciar`.
- `SessaoRede.hospedar(...)`: sobrecarga recebendo `ModoCapitaes`; o modo é
  lido de `MermarEstadoJogo.modoCapitaes()` na chamada da sala
  (`SalaPanel` / `MermarSalaController`).
- `ServidorPartida.proximoComandoJogadorPassivo`: em `LOTE_ESCOLHA` enviar
  `{ "acao": "ESCOLHER_NAVIO", "capitao": "<1º do lote>", "navio": "ESCUNA" }`;
  e, havendo sucessão pendente sem capitão, enviar `ESCOLHER_SUCESSOR` com o
  primeiro do lote e `ESCUNA` (mantém os testes de partida completa em rede).
- `ClientePartida`: nova conveniência
  `escolherCapitaoInicial(String capitaoId, TipoNavio navio)` e
  `escolherSucessor(String capitaoId, TipoNavio navio)` (montam o `COMANDO`;
  `escolherNavio(TipoNavio)` continua igual para `SORTEIO_DIRETO`).
- Nenhuma nova `TipoMensagem`: usa `COMANDO`/`RESULTADO_COMANDO`/
  `ESTADO_PARTIDA` existentes.

## 7. Tela `TelaSelecaoCapitaes` (Swing/Java2D)

Novo painel seguindo o padrão de `TelaCombate`/`EstiloComercioPorto` (desenho
Java2D, sem depender de `EstiloComercioPorto` para a lógica) — referência
visual [`arte/selecao_capitaes.png`](arte/selecao_capitaes.png).

Dois modos:

| Modo | Título | Fontes de dados |
| --- | --- | --- |
| `INICIAL` | "SELEÇÃO INICIAL: CAPITÃO & EMBARCAÇÃO" | `preparacao.privada` (`loteCapitaes`, `decisaoPendente`), `preparacao.publica` (`modoCapitaes`, `capitaesPorJogador`, `capitaesNaReserva`) |
| `SUCESSAO` | "SUCESSÃO DE CAPITÃO & EMBARCAÇÃO" | `sucessaoPendente` (`motivo`, `lote`, `capitaesRestantesNoLote`, `escolhaPendente`) |

Layout (espelha o mockup):

- **Cabeçalho:** título, faixa "PARTIDA INICIADA • SEU LOTE EXCLUSIVO: N
  CAPITÃES DISTRIBUÍDOS • ESCOLHA 1 CAPITÃO E 1 NAVIO" (no modo `SUCESSAO`:
  "CAPITÃO MORTO/APOSENTADO • ESCOLHA 1 CAPITÃO DO SEU LOTE E 1 NAVIO").
- **Canto superior direito:** "Jogadores: 4 • Capitães divididos: 3 por
  jogador (4 sobraram na reserva)" (INICIAL) ou "Capitães restantes no lote: N"
  (SUCESSAO).
- **Coluna esquerda — "SEU LOTE DE CAPITÃES (ESCOLHA 1)":** um cartão por
  capitão (`loteCapitaes`/`lote`) com nome, porto de origem + nacionalidade
  (bandeira/rótulo), 4 perícias, habilidade especial; seleção com destaque e
  selo "SELECIONADO".
- **Coluna direita — "ESCOLHA SUA EMBARCAÇÃO INICIAL":** dois cartões
  **ESCUNA (SLOOP)** e **CARAVELA / CARGO (FLUYT)** com atributos de
  `catalogo.navios`/`NaviosIniciais` (casco, carga, tripulação, canhões,
  manobrabilidade, ouro inicial).
- **Rodapé esquerdo:** "Capitães Restantes no Lote: k — Disponíveis para
  substituição futura após morte/aposentadoria"
  (`lote.size() - (capitão selecionado ? 1 : 0)`).
- **Botão principal:** "CONFIRMAR CAPITÃO & EMBARCAÇÃO · INICIAR AVENTURA"
  (INICIAL) / "CONFIRMAR SUCESSOR & EMBARCAÇÃO" (SUCESSAO); habilita só com
  capitão **e** embarcação selecionados.
- **Janela modal no painel do jogo** (substitui o tabuleiro, como
  `TelaResumoInicioTurno`); não oferece "Voltar": a escolha é obrigatória.
- **Envio:** `ESCOLHER_NAVIO` com
  `{ "acao":"ESCOLHER_NAVIO", "capitao":"CAP-xx", "navio":"ESCUNA" }`
  (INICIAL) ou `ESCOLHER_SUCESSOR` com `{ "acao":"ESCOLHER_SUCESSOR",
  "capitao":"CAP-xx", "navio":"ESCUNA" }` (SUCESSAO), via
  `estado.rede()::enviarComando`.
- **Rejeição/duplicado:** mostra feedback na tela e reabilita os controles
  (mesmo padrão de `TelaCombate`/`TelaResumoInicioTurno`); o estado continua
  pendente e a tela permanece aberta.
- **Atualização em tempo real:** assina `BarramentoRede` enquanto ativa para
  refletir `ESTADO_PARTIDA` (ex.: revelação da preparação → callback
  `aoConcluir` fecha a tela e volta ao tabuleiro).

## 8. Integração no `MermarTelaController`

- Novo campo `TelaSelecaoCapitaes telaSelecaoCapitaes`.
- Em `atualizarVisaoPartida(payload)` chamar
  `talvezAbrirTelaSelecaoCapitaes(payload)` **antes** de
  `talvezAbrirResumoInicioTurno`:
  - **INICIAL:** `preparacao.publica.modoCapitaes == "LOTE_ESCOLHA"`,
    `revelada == false`, `privada.decisaoPendente.id ==
    "PREPARACAO_ESCOLHA_CAPITAO_NAVIO"` e `jogador == meuId`.
  - **SUCESSAO:** `privada.sucessaoPendente.escolhaPendente == true`
    (o objeto só vem para o próprio jogador) — cobre morte e aposentadoria.
- Abrir com `new TelaSelecaoCapitaes(...)`, `tabuleiro.pararAnimacao()`,
  remover o tabuleiro do `panel`, adicionar a tela e `iniciar(payload)`
  (mesma sequência de `abrirTelaResumoInicioTurno`/`abrirTelaCombate`).
- `voltarAoTabuleiro`, `fecharTelasDedicadasExcetoResumo`, `onInit`/`onChange`
  e `talvezAbrirResumoInicioTurno` passam a considerar
  `telaSelecaoCapitaes` (fechar/descartar ao sair da tela).
- Em `SORTEIO_DIRETO` nada é aberto e o fluxo atual do `AcoesPanel`
  (botões escuna/caravela) continua valendo. Em `LOTE_ESCOLHA` o painel de
  ações não deve oferecer a escolha de embarcação da preparação (a tela é a
  única via); os botões ficam desabilitados enquanto a preparação não revelar.
- Aposentadoria: o botão "Aposentar capitão" (`AcoesPanel.java:704`) continua
  igual; o `APOSENTAR` atualizado traz `sucessaoPendente` com
  `escolhaPendente: true` → a tela abre pelo caminho de `SUCESSAO`.

## 9. Mudanças por arquivo

| Arquivo | Mudança |
| --- | --- |
| `dominio/ModoCapitaes.java` (novo) | Enum `SORTEIO_DIRETO`, `LOTE_ESCOLHA`. |
| `dominio/Preparacao.java` | Campo `modo`; distribuição em lotes; `escolherInicial`; lote/`disponiveisSucessao`; APIs de lote; visões com `modoCapitaes`, `loteCapitaes`, contadores e `decisaoPendente`. |
| `dominio/Partida.java` | `ACAO_ESCOLHER_SUCESSOR`, `ID_DECISAO_SUCESSAO_LOTE`; ramificação por modo em `processarMorteJogador`, `executarAposentadoria`, `sortearSucessor`, `aplicarSucessaoPendente`, `iniciarTurno`, `aplicarComando`; `aplicarEscolhaSucessor`; `sucessaoPendente` com `escolhaPendente`/`lote`. |
| `MermarSettingsContributor.java` (novo) | `@Extension SettingsContributor` com `preparacao.capitaesPorLote` (bool, padrão `false`). |
| `MermarEstadoJogo.java` | Guardar `PluginServices`; `modoCapitaes()` lendo `settings().get(...)`; expor para hospedagem. |
| `MermarPlugin.java` | Passar `services` ao estado (já ocorre em `publicarEstadoNaSessao`; garantir `obter(services)`). |
| `rede/SessaoRede.java` | `hospedar(..., ModoCapitaes)`; repassar ao `ServidorPartida`. |
| `rede/ServidorPartida.java` | Campo/construtor `ModoCapitaes`; `tratarIniciar`; `proximoComandoJogadorPassivo` (lote e sucessão). |
| `rede/ClientePartida.java` | `escolherCapitaoInicial` e `escolherSucessor`. |
| `MermarSalaController.java` / `SalaPanel.java` | Hospedar com `estado.modoCapitaes()`; opcional: mostrar o modo ativo na sala. |
| `TelaSelecaoCapitaes.java` (novo) | Tela INICIAL/SUCESSAO (Swing/Java2D, `EstiloComercioPorto`, `BarramentoRede`). |
| `MermarTelaController.java` | Abrir/fechar e rotear a tela; ajustes de `voltarAoTabuleiro`/`fecharTelasDedicadasExcetoResumo`/`onInit`/`onChange`. |
| `AcoesPanel.java` | Em `LOTE_ESCOLHA`, não exibir/desabilitar os botões de escolha de embarcação da preparação (a tela é a via). |
| `docs/plano-plugin-mermar/arte/selecao_capitaes.png` | Referência visual deste plano (já adicionada). |

## 10. Decisões em aberto (confirmar antes de codificar)

1. **Resto da divisão:** manter na reserva global, **não** escolhível em
   `LOTE_ESCOLHA` (padrão proposto, alinhado ao mockup "sobraram na reserva" e
   a RN02). Alternativa: distribuir o resto em rodadas extras (ex.: +1 para os
   primeiros jogadores) — mudaria "dividido por igual".
2. **Lote esgotado na sucessão:** encerrar a partida "sem capitão substituto"
   (padrão proposto, igual ao comportamento atual com reserva vazia).
3. **Troca antes de confirmar:** selecionar/realçar livremente na tela e só
   validar no botão de confirmação (padrão). Depois de confirmado, não troca
   até a revelação (RN04).
4. **Config por partida:** ler na hospedagem e congelar (padrão). Se quiser
   permitir alterar com a sala já aberta, seria necessário reenviar o modo em
   `INICIAR`.
5. **Aparência:** seguir o mockup (cartões com arte dos capitães/navios) ou
   versão simplificada só com texto/atributos na primeira entrega.

## 11. Testes (focados na mudança)

- `PreparacaoTest`:
  - `SORTEIO_DIRETO` (padrão): 1 capitão por jogador, restante na reserva,
    `modoCapitaes == SORTEIO_DIRETO` (regressão).
  - `LOTE_ESCOLHA`: 16 capitães / 4 jogadores → 4 por jogador e 0 na reserva;
    /5 jogadores → 3 e 1; lotes disjuntos e sem repetição; jogadores > capitães
    → `CONTEUDO_INSUFICIENTE`.
  - Escolha: capitão fora do lote → `DECISAO_INVALIDA`; confirmação duplicada
    idêntica → `duplicado`; troca após confirmar → `DECISAO_INVALIDA`; só
    revela quando todos escolherem; `capitao`/`posicao` corretos após revelar.
  - Sucessão: `escolherCapitaoSucessor` só aceita capitães do lote restante e
    remove o escolhido; lote não é contaminado por outro jogador nem pela
    reserva global; `capitaesRestantesNoLote` decresce.
- `SaqueSucessaoTest` (e/ou novo `SucessaoLoteTest`):
  - Morte em `LOTE_ESCOLHA`: pendência sem capitão, evento, sem sorteio;
    `ESCOLHER_SUCESSOR` com capitão do lote + `ESCUNA` aplica no próximo turno
    (capitão, navio, ouro, cartas de glória); capitão inválido/navio inválido
    rejeitados; lote esgotado → `MOTIVO_SEM_CAPITAO_SUBSTITUTO`.
  - `APOSENTAR` em `LOTE_ESCOLHA`: retorno `escolhaSucessorPendente`, pendência
    sem capitão e escolha pelo lote; `ESCOLHER_SUCESSOR` sem pendência →
    `SUCESSAO_INVALIDA`; em `SORTEIO_DIRETO` tudo igual a hoje (regressão).
  - Turno iniciado com escolha pendente: `decisaoPendente` bloqueia outras
    ações e `ESCOLHER_SUCESSOR` retoma o turno com resumo.
- `PreparacaoRedeTest` / `PartidaCompletaRedeTest`:
  - host em `LOTE_ESCOLHA` propaga o modo em `ESTADO_PARTIDA`; jogador passivo
    escolhe sozinho (capitão do lote + `ESCUNA`) e a partida completa.
- `MermarSettingsContributorTest` / `MermarEstadoJogoTest`:
  - campo `preparacao.capitaesPorLote` com default `false`;
    `"true"` → `LOTE_ESCOLHA`, ausente/`"false"` → `SORTEIO_DIRETO`.
- `TelaSelecaoCapitaesTest` (padrão `TelaCombateTest`):
  - INICIAL: cartões do lote, botão só habilita com capitão + embarcação,
    clique envia `ESCOLHER_NAVIO` com `capitao` e `navio`, rodapé com
    restantes;
  - SUCESSAO: título/modo, cartões restantes, envio de `ESCOLHER_SUCESSOR`.
- `MermarTelaControllerTest`: abre a tela para pendência inicial em
  `LOTE_ESCOLHA`, **não** abre em `SORTEIO_DIRETO`; abre para
  `sucessaoPendente.escolhaPendente`; fecha ao revelar.

## 12. Verificação e commit local

1. `mvn -pl plugin-mermar -am test` (ou `mvn -pl plugin-mermar test` com o
   host instalado) — toda a suíte do plugin verde, incluindo os testes de rede.
2. Roteiro manual: Configurações → Mermar → marcar a opção; hospedar sala com
   2+ jogadores; iniciar → tela de seleção nos dois clientes; confirmar com
   capitão + escuna/caravela diferentes; verificar revelação;
   `APOSENTAR` em porto → tela reabre com os capitães restantes; simular morte
   em combate → idem; esgotar o lote → encerramento "sem capitão substituto".
3. Desmarcar a opção, hospedar de novo e confirmar o fluxo antigo (sem tela,
   sucessão automática pela reserva).
4. Commit local (sem `git push`), mensagem no padrão do repositório e trailer
   `Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>`.

## 13. Critérios de conclusão da implementação (obrigatório)

- [ ] `MermarSettingsContributor` aparece em Configurações → Mermar com a
      chave `preparacao.capitaesPorLote` (padrão `false`).
- [ ] `SORTEIO_DIRETO` idêntico ao comportamento atual (testes de regressão).
- [ ] `LOTE_ESCOLHA`: divisão igual (`floor(N/P)`), resto na reserva sem
      escolha; tela INICIAL com lote + escuna/caravela; revelação ao
      confirmarem todos.
- [ ] Sucessão em `LOTE_ESCOLHA`: morte e aposentadoria abrem a tela SUCESSAO
      com só os capitães restantes do lote do jogador; escolha do capitão +
      escuna/caravela; lote esgotado encerra a partida.
- [ ] Servidor autoritativo: modo do anfitrião propagado aos convidados;
      jogador passivo dos testes de rede joga em `LOTE_ESCOLHA`.
- [ ] `mvn -pl plugin-mermar test` verde; commit local criado.
