# Sessão 08 — Sala de rede local em menu e tela separados

> **Plano mestre:** [plano-implementacao-pendencias.md](../plano-implementacao-pendencias.md)
> · **Índice das sessões:** [README.md](README.md)

## Objetivo

Separar a **Sala de rede local** da tela do jogo: ela deve aparecer como um
item de menu próprio (grupo `Mermar`) e abrir em uma tela dedicada, mantendo a
tela **Jogo** focada no tabuleiro e nas ações da partida. Na tela **Jogo**:

- a escolha secreta da embarcação deve ser uma aba **Barco** junto das abas
  **Turno**, **Porto**, **Decisão** e **Saque**;
- as abas de ações devem ocupar um **painel lateral fixo com split** para
  redimensionar, em vez do rodapé largo;
- as **informações da partida** devem ser um **painel lateral flutuante**,
  no mesmo padrão das configurações globais.

A sessão de rede e as visões recebidas precisam sobreviver à troca de menu e
à abertura/fechamento dos painéis laterais.

## Escopo

- Novo item de menu e tela dedicada para a sala (`ScreenDefinition` própria).
- Novo controller de tela da sala hospedando o `SalaPanel` existente.
- Remoção do `SalaPanel` embutido da tela `Jogo`.
- Escolha secreta da embarcação (Escuna/Caravela) removida da preparação do
  `SalaPanel` e promovida a aba **Barco** do `AcoesPanel`, junto de **Turno**,
  **Porto**, **Decisão** e **Saque**.
- `AcoesPanel` exibido em painel lateral fixo (`SidePanelMode.DOCKED`, com
  `JSplitPane`/divisória arrastável) na tela `Jogo`, em vez de rodapé sul.
- `InformacoesPanel` exibido em painel lateral flutuante
  (`SidePanelMode.OVERLAY`, como o painel de configurações globais), em vez de
  fixo a leste.
- Rehidratação do estado de sala/partida ao alternar entre as telas e ao
  abrir/fechar os painéis laterais.
- Testes de provider, controllers, painéis laterais e estado compartilhado;
  atualização da documentação de UI.

## Fora do escopo

- Mudanças no mecanismo de painéis laterais do host (`SidePanelProvider`,
  `SidePanelDefinition`, modos `DOCKED`/`OVERLAY`, persistência de largura):
  apenas reutilizá-lo.
- Mudanças nas regras de sala/rede (`SessaoRede`, `ServidorPartida`,
  `ClientePartida`, protocolo, heartbeat, reconexão).
- Conteúdo de cartas/mapa e demais decisões de regra (sessões 00–06).
- UI guiada de ações/validação final (S07), que deve considerar a nova tela e
  a nova disposição dos painéis.

## Pré-requisitos

- Nenhum para a separação estrutural (não depende de conteúdo confirmado).
- Host com `SidePanelProvider`/`SidePanelDefinition` (`DOCKED` e `OVERLAY`) já
  disponível — é o mesmo mecanismo usado pelas configurações globais.
- Recomendado executar **antes da S07** (UI/validação final) e pode rodar em
  paralelo às sessões de conteúdo.

## Estado atual verificado

- `MermarTelaProvider.screens()` contribui **uma única** tela:
  `ScreenDefinition` com `id="mermar.jogo"`, `title="Jogo"`, `group="Mermar"`,
  `order=10` e fábrica `MermarTelaController`. Nenhum `SidePanelProvider` é
  contribuído pelo plugin hoje.
- `MermarTelaController` monta a tela do jogo com `SalaPanel` em
  `BorderLayout.WEST`, `TabuleiroPanel` no centro, `InformacoesPanel` a leste
  (fixo, 340×620) e `AcoesPanel` no sul (fixo, 900×218). No ciclo de vida chama
  `salaPanel.iniciar()` no `@OnInit` e `salaPanel.parar()` no `@OnDispose`,
  além de assinar o `BarramentoRede` para atualizar
  tabuleiro/informações/ações em `ESTADO_PARTIDA`.
- `SalaPanel` (painel lateral de 350×620) concentra criar/entrar em sala, lista
  de participantes, prontidão, início validado, reconexão, saída e a escolha
  secreta de embarcação da preparação (botões "Escolher Escuna"/"Escolher
  Caravela" dentro do lobby).
- `AcoesPanel` concentra as abas **Turno**, **Porto**, **Decisão** e **Saque**,
  com layout horizontal pensado para o rodapé largo (linhas em `FlowLayout` e
  larguras fixas de 300–520 px).
- O host já expõe `SidePanelProvider`/`SidePanelDefinition`:
  - `SidePanelMode.DOCKED` entra em um `JSplitPane` com divisória arrastável,
    largura persistida e recolhimento;
  - `SidePanelMode.OVERLAY` é o painel flutuante ancorado à direita, desenhado
    sobre o conteúdo com sombra e puxador de fechamento — é o modo usado pelas
    configurações globais (`AppController.SETTINGS_SIDE_PANEL_ID`, `OVERLAY`,
    `preferredWidth=900`, `minWidth=520`).
- Hooks `@OnInit`/`@OnChange` de `ControllerContent` podem receber `UiHost`,
  permitindo abrir/fechar painéis laterais no ciclo de vida da tela; o rodapé
  pode contribuir ações via `FooterActionProvider` (como o ícone que alterna
  as configurações globais).
- `MermarEstadoJogo` mantém `Catalogo`, `ConfiguracaoRede` e `SessaoRede` e é
  compartilhado entre telas pela sessão do plugin (`CHAVE_SESSAO =
  "mermar.estado"`, obtido com `MermarEstadoJogo.obter(services)`).
- O host transforma cada `ScreenDefinition` em item de menu (grupo, título,
  ordem) via `AppController.addMenuItem`; ao abrir outra tela,
  `AppController.openScreen`/`showScreen` descarta o controller anterior
  (`onHide` + `onDispose`) e cria um novo na próxima abertura. Portanto, o
  estado exibido **não** pode depender apenas dos campos do controller.
- `SessaoRede` não guarda o último snapshot de sala/partida: depois de uma
  troca de tela ou de fechar/abrir um painel lateral não há reenvio automático
  até a próxima ação/broadcast.

## Plano de implementação

### 1. Registro do menu, das telas e dos painéis laterais

1. Em `MermarTelaProvider.screens()`, manter `mermar.jogo` (`title="Jogo"`,
   `group="Mermar"`, `order=10`) e adicionar:
   - `id="mermar.sala"`;
   - `title="Sala de rede local"` (ou "Sala" se o menu ficar longo);
   - `group="Mermar"`;
   - `order=5` (antes de `Jogo`);
   - `iconDescription` adequado (ex.: `"FileChooser.homeFolderIcon"`);
   - fábrica `MermarSalaController`.
2. A fábrica deve compartilhar o mesmo `MermarEstadoJogo` entre as telas:
   usar `MermarEstadoJogo.obter(services)` quando `services` estiver disponível
   e permitir injeção em teste (construtores de pacote).
3. Criar `MermarPainelProvider implements SidePanelProvider` (`@Extension`) com
   dois painéis, reutilizando o mecanismo do host:
   - `id="mermar.acoes"`, `title="Ações da partida"`,
     `mode=SidePanelMode.DOCKED`, `preferredWidth=420`, `minWidth=320`,
     `maxWidth=0`, `collapsible=true`, `order=10`, fábrica
     `MermarAcoesController` — é o painel lateral fixo com `JSplitPane`
     (divisória arrastável; largura persistida pelo host);
   - `id="mermar.informacoes"`, `title="Informações da partida"`,
     `mode=SidePanelMode.OVERLAY` (mesmo padrão das configurações globais),
     `preferredWidth=420`, `minWidth=320`, `maxWidth=1600`, `order=20`,
     fábrica `MermarInformacoesController`.
4. Criar uma ação de rodapé (`FooterActionProvider`) "Informações da partida"
   que alterna o painel flutuante via `UiHost.toggleSidePanel
   ("mermar.informacoes")`, como o ícone das configurações globais; se
   necessário, outra ação para expandir/recolher `mermar.acoes`.
5. As fábricas dos painéis devem compartilhar o mesmo `MermarEstadoJogo`
   (via `MermarEstadoJogo.obter(services)` ou construtor de pacote em testes).
6. Não alterar `plugin.properties`/id do plugin; os dois itens aparecem no
   grupo `Mermar` do menu lateral e os painéis pertencem ao plugin.

### 2. Novo controller da Sala (`MermarSalaController`)

1. Criar `com.dsg.nexusmod.mermar.MermarSalaController implements
   ControllerContent<JPanel>`.
2. Montar um `JPanel` (ex.: `BorderLayout`) com `SalaPanel` ocupando o centro
   (remover ou flexibilizar a largura fixa de painel lateral quando exibido em
   tela cheia).
3. Ciclo de vida:
   - `@OnInit`/`@OnChange`: chamar `salaPanel.iniciar()` e aplicar o estado
     atual (ver item 6); fechar painéis laterais `mermar.acoes`/
     `mermar.informacoes` se estiverem abertos;
   - `@OnHide`: não encerrar a conexão; opcionalmente apenas parar animações;
   - `@OnDispose`: chamar `salaPanel.parar()` e liberar ouvintes;
   - expor acessores de pacote (`salaPanel()`, `getPanel()`) para testes.
4. Manter o `SalaPanel` responsável pelos fluxos de criar/entrar/pronto/iniciar/
   reconectar/sair e pelo resumo da preparação.
5. Remover do `SalaPanel` a escolha secreta de embarcação (botões
   "Escolher Escuna"/"Escolher Caravela", flags e ação de envio): a preparação
   permanece apenas informativa e, quando houver escolha pendente, orienta a
   usar a aba **Barco** na tela Jogo.

### 3. Simplificar a tela Jogo (`MermarTelaController`)

1. Remover `SalaPanel` do construtor/layout da tela Jogo:
   - eliminar o campo `salaPanel` e o `panel.add(salaPanel, BorderLayout.WEST)`;
   - remover `salaPanel.iniciar()` do `@OnInit` e `salaPanel.parar()` do
     `@OnDispose`;
   - atualizar o método de acesso usado pelos testes.
2. Remover também `InformacoesPanel` (leste) e `AcoesPanel` (sul) do layout
   fixo: a tela Jogo mantém apenas `TabuleiroPanel` no centro e o rodapé de
   status (mensagem neutra/feedback). O tabuleiro não é redimensionado pelo
   painel flutuante de informações.
3. Ciclo de vida com `UiHost`:
   - `@OnInit(UiHost host)`/`@OnChange(UiHost host)`: iniciar animação do
     tabuleiro, abrir/garantir o painel fixo `mermar.acoes` (DOCKED) e manter
     `mermar.informacoes` (OVERLAY) fechado por padrão (aberto pela ação de
     rodapé);
   - `@OnHide`: parar a animação e fechar os painéis laterais Mermar abertos
     (guardando a referência de `UiHost` recebida nos hooks), sem encerrar
     `SessaoRede`;
   - `@OnDispose`: remover ouvinte do barramento, parar animação e liberar
     recursos do tabuleiro.
4. Aplicar a última visão autorizada em cache ao `TabuleiroPanel` (e em
   `AcoesPanel`/`InformacoesPanel` via seus controllers) ao abrir a tela.
5. Quando não houver partida iniciada/visão recebida, exibir mensagem neutra
   orientando a abrir a **Sala de rede local** pelo menu — sem exceção nem
   listener duplicado.

### 4. `AcoesPanel` em painel lateral fixo com abas — inclui a aba Barco

1. Tornar o `AcoesPanel` conteúdo do painel `mermar.acoes` via
   `MermarAcoesController implements ControllerContent<JPanel>`:
   - `@OnInit`/`@OnChange`: registrar ouvinte do `BarramentoRede` (uma vez) e
     aplicar o último estado autorizado em cache;
   - `@OnDispose`: remover o ouvinte e liberar recursos;
   - expor `acoesPanel()` para testes.
2. Adaptar o layout para o painel lateral estreito: remover o tamanho fixo
   900×218 e o alinhamento horizontal de rodapé; empilhar linhas em vertical,
   envolver cada aba em `JScrollPane` e trocar larguras fixas de 300–520 px por
   dimensões flexíveis (combos/listas acompanham a largura do split). Preservar
   os nomes dos componentes usados em `AcoesPanelTest`.
3. Ordem das abas do `JTabbedPane`: **Turno**, **Porto**, **Decisão**,
   **Saque** e **Barco**.
4. Nova aba **Barco** (escolha secreta da embarcação):
   - botões "Escolher Escuna" e "Escolher Caravela" + texto de status da
     preparação (pendente, aguardando jogadores ou revelada);
   - habilitados somente quando `preparacao.privada.decisaoPendente` existir,
     `preparacao.publica.revelada` for falso e o cliente estiver conectado —
     mesma regra hoje usada no `SalaPanel`;
   - envio por `SessaoRede.escolherNavio(TipoNavio)` (comando
     `{"acao":"ESCOLHER_NAVIO","navio":"ESCUNA|CARAVELA"}`), com feedback no
     `feedbackLabel` e atualização pelo `ESTADO_PARTIDA`;
   - estado lido do payload `preparacao.publica`/`preparacao.privada` e
     reaplicado a partir do cache ao reabrir o painel.
5. O painel DOCKED do host fornece o split (`JSplitPane`) com divisória
   arrastável para redimensionar; a largura é persistida pelo host em
   `sidePanel.<id>.width`.

### 5. `InformacoesPanel` em painel lateral flutuante

1. Criar `MermarInformacoesController implements ControllerContent<JPanel>`
   envolvendo o `InformacoesPanel` existente (sem largura fixa de 340×620).
2. Ciclo de vida:
   - `@OnInit`/`@OnChange`: aplicar a última visão pública/privada/preparação em
     cache e assinar o barramento enquanto o painel estiver aberto;
   - `@OnDispose`: remover o ouvinte (o host descarta controllers `OVERLAY` ao
     fechar e cria outro ao reabrir).
3. Exibir como `SidePanelMode.OVERLAY` (`mermar.informacoes`), ancorado à
   direita sobre o tabuleiro, com sombra/puxador de fechamento e largura
   persistida — mesmo comportamento visual e de operação das configurações
   globais.
4. Abrir/fechar pela ação de rodapé "Informações da partida"
   (`host.toggleSidePanel("mermar.informacoes")`), mantendo o `active()` em
   sincronia com `host.isSidePanelOpen()`/`refreshFooterActions()`.
5. Remover o posicionamento fixo a leste da tela Jogo; nenhum conteúdo secreto
   de outro jogador é exibido (apenas a visão autorizada do destinatário).

### 6. Estado compartilhado e rehidratação entre telas/painéis

1. Ampliar `MermarEstadoJogo` (ou criar um colaborador em `mermar`/`rede`, de
   escopo de plugin) para guardar em memória o último estado autorizado do
   cliente:
   - último `SalaSnapshot`/payload de `ESTADO_SALA`;
   - último payload recebido em `ESTADO_PARTIDA` (visão pública, visão privada
     do próprio jogador e bloco `preparacao` usado pela aba Barco);
   - último `BarramentoRede.EstadoConexao` e detalhe.
2. Registrar **um único** ouvinte do `BarramentoRede` vinculado ao
   `MermarEstadoJogo` (criado com o estado e removido em `encerrar()`), que
   atualiza o cache no EDT. Nenhum segredo de outro jogador deve ser guardado
   ou repassado: o payload de `ESTADO_PARTIDA` já é a visão autorizada do
   destinatário.
3. Expor aos controllers uma forma de aplicar o estado em cache:
   - `MermarSalaController` aplica sala + estado de conexão + preparação ao
     abrir a tela;
   - `MermarTelaController` aplica a última visão ao `TabuleiroPanel`/status;
   - `MermarAcoesController` aplica visões + preparação (aba Barco e demais
     abas) ao abrir/reaplicar o painel;
   - `MermarInformacoesController` aplica a última visão ao abrir o painel
     flutuante.
4. Cada controller assina o barramento para receber atualizações enquanto
   estiver ativo (`iniciar`/`parar` do `SalaPanel` e ouvintes dos controllers
   de painel), evitando ouvintes duplicados/vazamentos ao alternar telas e ao
   abrir/fechar painéis repetidamente. Como o painel DOCKED mantém o controller
   ao fechar/reabrir, a cache é reaplicada também em `@OnChange`.
5. A troca de menu **não** fecha `SessaoRede`; apenas o plugin stop ou
   "Sair da sala" encerra a sessão. A reconexão continua usando a mesma
   identidade/token em memória.

### 7. Documentação e operação

1. Atualizar `plugin-mermar/README.md` (seção "Iniciar e conectar na rede
   local" / "O que a tela atual faz"): a sala fica no item de menu
   **Sala de rede local**; **Jogo** exibe o tabuleiro central, o painel lateral
   fixo com abas Turno/Porto/Decisão/Saque/Barco (redimensionável por split) e
   o painel lateral flutuante **Informações da partida**.
2. Atualizar capturas/descrição se existirem referências à sala lateral, ao
   rodapé de ações ou às informações fixas.
3. Registrar no relatório de validação que a sala deixou de ser painel lateral
   da tela do jogo, que a escolha da embarcação migrou para a aba Barco e que
   as informações da partida passaram a ser painel flutuante.

## Testes e aceite

- **`MermarTelaProviderTest`**: `screens()` retorna 2 telas; `mermar.sala`
  (título, grupo `Mermar`, `order=5`, fábrica `MermarSalaController`) e
  `mermar.jogo` (título `Jogo`, `order=10`, fábrica `MermarTelaController`).
- **`MermarPainelProviderTest`** (novo): 2 painéis; `mermar.acoes` é `DOCKED`
  (título, `order`, largura preferida/mínima, fábrica `MermarAcoesController`);
  `mermar.informacoes` é `OVERLAY` (título, largura, fábrica
  `MermarInformacoesController`).
- **`MermarSalaControllerTest`** (novo): painel contém `SalaPanel`; `onInit`
  inicia o painel e aplica estado em cache; `onDispose` para o painel; chamadas
  repetidas são idempotentes; sem conexão não lança exceção; `SalaPanel` não
  contém mais botões de escolha de embarcação.
- **`MermarTelaControllerTest`**: tela não contém `SalaPanel`, `AcoesPanel`
  fixo nem `InformacoesPanel` fixo; tabuleiro e rodapé de status continuam
  presentes; `onInit`/`onHide`/`onDispose` mantêm animação, ouvintes e
  abrem/fecham os painéis via `UiHost`; `ESTADO_PARTIDA` atualiza as visões em
  cache.
- **`AcoesPanelTest`**: abas **Turno/Porto/Decisão/Saque/Barco** nessa ordem;
  a aba **Barco** habilita "Escolher Escuna"/"Escolher Caravela" somente com
  escolha pendente e envia `ESCOLHER_NAVIO`; o painel não depende mais do
  tamanho fixo 900×218; feedback e atualizações de estado continuam cobertos.
- **`MermarInformacoesControllerTest`** (novo, ou ampliar
  `InformacoesPanelTest`): aplica última visão em cache ao abrir, atualiza em
  `ESTADO_PARTIDA` e remove o ouvinte em `onDispose`.
- **Teste de estado compartilhado** (em `MermarEstadoJogoTest` ou novo): cache
  atualiza em `ESTADO_SALA`/`ESTADO_PARTIDA`/`aoMudarEstado`; rehidratação
  sobrevive à recriação de controllers e à abertura/fechamento de painéis;
  cache é limpo/desligado em `encerrar()`.
- **Regressão de rede/UI**: `AcoesPanelTest`, `JogabilidadePlaceholderRedeTest`
  e `ConsistenciaRedeFase14Test` continuam verdes.
- **Checklist manual**: menu `Mermar` mostra "Sala de rede local" e "Jogo";
  criar sala → pronto → iniciar → alternar para Jogo e ver o tabuleiro com o
  painel lateral fixo (abas Turno/Porto/Decisão/Saque/Barco) redimensionável
  pelo split → durante a preparação, escolher Escuna/Caravela na aba Barco →
  abrir/fechar o painel flutuante "Informações da partida" pela ação de rodapé
  (mesmo padrão das configurações globais) → alternar de volta para a Sala e
  ver participantes/preparação atuais → desconectar/reconectar sem perder
  identidade; sair da sala encerra a sessão.

## Critérios de pronto da sessão

- [ ] `mermar.sala` existe no menu do grupo `Mermar` e abre tela dedicada.
- [ ] `SalaPanel` não está mais embutido na tela Jogo.
- [ ] A escolha da embarcação (Escuna/Caravela) está na aba **Barco** do
      `AcoesPanel`, junto de Turno/Porto/Decisão/Saque, e saiu do `SalaPanel`.
- [ ] As abas de ações ficam em painel lateral fixo (`DOCKED`) com split para
      redimensionar (largura persistida pelo host).
- [ ] As informações da partida ficam em painel lateral flutuante (`OVERLAY`),
      aberto/fechado como as configurações globais.
- [ ] `MermarEstadoJogo` (ou colaborador equivalente) mantém o último estado
      autorizado e rehidrata telas/painéis ao alternar o menu.
- [ ] Nenhum ouvinte duplicado/vazamento ao alternar telas e abrir/fechar
      painéis repetidamente.
- [ ] Documentação de UI atualizada.
- [ ] `mvn -pl plugin-mermar test` verde.

## Encerramento da sessão (obrigatório)

1. **Testar:** `mvn -pl plugin-mermar test` (e `mvn clean install` se a
   alteração afetar empacotamento/host).
2. **Revisar:** `git status` e `git diff`; sem artefatos de build/logs/banco.
3. **Commit local:** adicionar os arquivos da sessão e criar commit local
   (`feat(plugin-mermar): ...`). Nunca executar `git push`.
4. **Registrar bloqueios:** anotar no relatório o que depender de decisão de
   produto ou de conteúdo.
