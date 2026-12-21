# Sessão 08 — Sala de rede local em menu e tela separados

> **Plano mestre:** [plano-implementacao-pendencias.md](../plano-implementacao-pendencias.md)
> · **Índice das sessões:** [README.md](README.md)

## Objetivo

Separar a **Sala de rede local** da tela do jogo: ela deve aparecer como um
item de menu próprio (grupo `Mermar`) e abrir em uma tela dedicada, mantendo a
tela **Jogo** focada no tabuleiro e nas ações da partida. A sessão de rede e as
visões recebidas precisam sobreviver à troca de menu.

## Escopo

- Novo item de menu e tela dedicada para a sala (`ScreenDefinition` própria).
- Novo controller de tela da sala hospedando o `SalaPanel` existente.
- Remoção do `SalaPanel` embutido da tela `Jogo`.
- Rehidratação do estado de sala/partida ao alternar entre as telas.
- Testes de provider, controllers e estado compartilhado; atualização da
  documentação de UI.

## Fora do escopo

- Mudanças nas regras de sala/rede (`SessaoRede`, `ServidorPartida`,
  `ClientePartida`, protocolo, heartbeat, reconexão).
- Conteúdo de cartas/mapa e demais decisões de regra (sessões 00–06).
- UI guiada de ações/validação final (S07), que deve considerar a nova tela.

## Pré-requisitos

- Nenhum para a separação estrutural (não depende de conteúdo confirmado).
- Recomendado executar **antes da S07** (UI/validação final) e pode rodar em
  paralelo às sessões de conteúdo.

## Estado atual verificado

- `MermarTelaProvider.screens()` contribui **uma única** tela:
  `ScreenDefinition` com `id="mermar.jogo"`, `title="Jogo"`, `group="Mermar"`,
  `order=10` e fábrica `MermarTelaController`.
- `MermarTelaController` monta a tela do jogo com `SalaPanel` em
  `BorderLayout.WEST`, `TabuleiroPanel` no centro, `InformacoesPanel` a leste e
  `AcoesPanel` no sul. No ciclo de vida chama `salaPanel.iniciar()` no
  `@OnInit` e `salaPanel.parar()` no `@OnDispose`, além de assinar o
  `BarramentoRede` para atualizar tabuleiro/informações/ações em
  `ESTADO_PARTIDA`.
- `SalaPanel` (painel lateral de 350×620) concentra criar/entrar em sala, lista
  de participantes, prontidão, início validado, reconexão, saída e escolha
  secreta de embarcação da preparação.
- `MermarEstadoJogo` mantém `Catalogo`, `ConfiguracaoRede` e `SessaoRede` e é
  compartilhado entre telas pela sessão do plugin (`CHAVE_SESSAO =
  "mermar.estado"`, obtido com `MermarEstadoJogo.obter(services)`).
- O host transforma cada `ScreenDefinition` em item de menu (grupo, título,
  ordem) via `AppController.addMenuItem`; ao abrir outra tela,
  `AppController.openScreen`/`showScreen` descarta o controller anterior
  (`onHide` + `onDispose`) e cria um novo na próxima abertura. Portanto, o
  estado exibido **não** pode depender apenas dos campos do controller.
- `SessaoRede` não guarda o último snapshot de sala/partida: depois de uma
  troca de tela não há reenvio automático até a próxima ação/broadcast.

## Plano de implementação

### 1. Registro do menu e das telas

1. Em `MermarTelaProvider.screens()`, manter `mermar.jogo` (`title="Jogo"`,
   `group="Mermar"`, `order=10`) e adicionar:
   - `id="mermar.sala"`;
   - `title="Sala de rede local"` (ou "Sala" se o menu ficar longo);
   - `group="Mermar"`;
   - `order=5` (antes de `Jogo`);
   - `iconDescription` adequado (ex.: `"FileChooser.homeFolderIcon"`);
   - fábrica `MermarSalaController`.
2. A fábrica deve compartilhar o mesmo `MermarEstadoJogo` entre as duas telas:
   usar `MermarEstadoJogo.obter(services)` quando `services` estiver disponível
   e permitir injeção em teste (construtores de pacote).
3. Não alterar `plugin.properties`/id do plugin; os dois itens aparecem no
   grupo `Mermar` do menu lateral.

### 2. Novo controller da Sala (`MermarSalaController`)

1. Criar `com.dsg.nexusmod.mermar.MermarSalaController implements
   ControllerContent<JPanel>`.
2. Montar um `JPanel` (ex.: `BorderLayout`) com `SalaPanel` ocupando o centro
   (remover ou flexibilizar a largura fixa de painel lateral quando exibido em
   tela cheia).
3. Ciclo de vida:
   - `@OnInit`: chamar `salaPanel.iniciar()` e aplicar o estado atual
     (ver item 4);
   - `@OnHide`: não encerrar a conexão; opcionalmente apenas parar animações;
   - `@OnDispose`: chamar `salaPanel.parar()` e liberar ouvintes;
   - expor acessores de pacote (`salaPanel()`, `getPanel()`) para testes.
4. Manter o `SalaPanel` responsável pelos fluxos de criar/entrar/pronto/iniciar/
   reconectar/sair e pela escolha secreta de embarcação.

### 3. Simplificar a tela Jogo (`MermarTelaController`)

1. Remover `SalaPanel` do construtor/layout da tela Jogo:
   - eliminar o campo `salaPanel` e o `panel.add(salaPanel, BorderLayout.WEST)`;
   - remover `salaPanel.iniciar()` do `@OnInit` e `salaPanel.parar()` do
     `@OnDispose`;
   - atualizar o método de acesso usado pelos testes.
2. Manter `TabuleiroPanel` (centro), `InformacoesPanel` (leste), `AcoesPanel`
   (sul) e o rodapé de status.
3. Quando não houver partida iniciada/visão recebida, exibir mensagem neutra
   orientando a abrir a **Sala de rede local** pelo menu — sem exceção nem
   listener duplicado.

### 4. Estado compartilhado e rehidratação entre telas

1. Ampliar `MermarEstadoJogo` (ou criar um colaborador em `mermar`/`rede`, de
   escopo de plugin) para guardar em memória o último estado autorizado do
   cliente:
   - último `SalaSnapshot`/payload de `ESTADO_SALA`;
   - última visão recebida em `ESTADO_PARTIDA` (payload com `visaoPublica` e
     `visaoPrivada` do próprio jogador);
   - último `BarramentoRede.EstadoConexao` e detalhe.
2. Registrar **um único** ouvinte do `BarramentoRede` vinculado ao
   `MermarEstadoJogo` (criado com o estado e removido em `encerrar()`), que
   atualiza o cache no EDT. Nenhum segredo de outro jogador deve ser guardado
   ou repassado: o payload de `ESTADO_PARTIDA` já é a visão autorizada do
   destinatário.
3. Expor ao controller uma forma de aplicar o estado em cache:
   - `MermarSalaController` aplica sala + estado de conexão + preparação ao
     abrir a tela;
   - `MermarTelaController` aplica a última visão pública/privada em
     `tabuleiro`/`informacoesPanel`/`acoesPanel` ao abrir a tela.
4. Cada controller continua assinando o barramento para receber atualizações
   enquanto estiver ativo (`iniciar`/`parar` atuais do `SalaPanel` e ouvinte de
   `MermarTelaController`), evitando ouvintes duplicados ao alternar telas.
5. A troca de menu **não** fecha `SessaoRede`; apenas o plugin stop ou
   "Sair da sala" encerra a sessão. A reconexão continua usando a mesma
   identidade/token em memória.

### 5. Documentação e operação

1. Atualizar `plugin-mermar/README.md` (seção "Iniciar e conectar na rede
   local" / "O que a tela atual faz"): a sala fica no item de menu
   **Sala de rede local**, e **Jogo** exibe tabuleiro/painéis.
2. Atualizar capturas/descrição se existirem referências à sala lateral.
3. Registrar no relatório de validação que a sala deixou de ser painel lateral
   da tela do jogo.

## Testes e aceite

- **`MermarTelaProviderTest`**: `screens()` retorna 2 telas; `mermar.sala`
  (título, grupo `Mermar`, `order=5`, fábrica `MermarSalaController`) e
  `mermar.jogo` (título `Jogo`, `order=10`, fábrica `MermarTelaController`).
- **`MermarSalaControllerTest`** (novo): painel contém `SalaPanel`; `onInit`
  inicia o painel e aplica estado em cache; `onDispose` para o painel; chamadas
  repetidas são idempotentes; sem conexão não lança exceção.
- **`MermarTelaControllerTest`**: tela não contém `SalaPanel`; tabuleiro,
  informações e ações continuam presentes; `onInit`/`onHide`/`onDispose`
  mantêm animação e ouvintes; `ESTADO_PARTIDA` atualiza as visões.
- **Teste de estado compartilhado** (em `MermarEstadoJogoTest` ou novo): cache
  atualiza em `ESTADO_SALA`/`ESTADO_PARTIDA`/`aoMudarEstado`; rehidratação
  sobrevive à recriação do controller; cache é limpo/desligado em `encerrar()`.
- **Regressão de rede/UI**: `AcoesPanelTest`, `JogabilidadePlaceholderRedeTest`
  e `ConsistenciaRedeFase14Test` continuam verdes.
- **Checklist manual**: menu `Mermar` mostra "Sala de rede local" e "Jogo";
  criar sala → pronto → iniciar → alternar para Jogo e ver o tabuleiro →
  alternar de volta para a Sala e ver participantes/preparação atuais →
  desconectar/reconectar sem perder identidade; sair da sala encerra a sessão.

## Critérios de pronto da sessão

- [ ] `mermar.sala` existe no menu do grupo `Mermar` e abre tela dedicada.
- [ ] `SalaPanel` não está mais embutido na tela Jogo.
- [ ] `MermarEstadoJogo` (ou colaborador equivalente) mantém o último estado
      autorizado e rehidrata as telas ao alternar o menu.
- [ ] Nenhum ouvinte duplicado/vazamento ao alternar telas repetidamente.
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
