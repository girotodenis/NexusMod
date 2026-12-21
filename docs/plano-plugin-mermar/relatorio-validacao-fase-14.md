# Relatório de validação — Fase 14

> Registrado em 21/12/2026. Este relatório registra o que foi executado, as
> evidências automatizadas, as limitações reais e o que permanece pendente.
> **O produto não é declarado completo**: catálogos e mapa continuam em
> placeholder, há decisões de regra em aberto e faltam conteúdo oficial,
> direitos e persistência. Os controles de jogo foram adicionados após a
> validação inicial (ver seção 7). Ver [Definição de pronto](README.md#definição-de-pronto-produto)
> e [pendências de conteúdo](relatorio-pendencias-conteudo.md).

## 1. Ambiente e comandos executados

- Linux, OpenJDK 25.0.4 (Amazon Corretto), Apache Maven 3.9.16.
- `mvn -pl plugin-mermar test` → **225 testes na entrega da fase 14** (233 após a atualização posterior da seção 7), 0 falhas, 0 erros.
- Cache Maven local vazio (`rm -rf /tmp/m2-fase14-clean`):
  `mvn -Dmaven.repo.local=/tmp/m2-fase14-clean -pl plugin-mermar -am clean test`
  → **225 testes na entrega** / 233 após atualização, 0 falhas (instalação reproduzida sem depender do cache da
  máquina).
- `mvn clean install -DskipTests` na raiz → **BUILD SUCCESS** nos 9 módulos,
  com `plugin-mermar-1.0.0.jar` em `dist/target/NexusMod-app/plugins/`.
- Inicialização do host montado (`cd dist && ./executar.sh`): log confirma
  `PluginLoader - install: .../plugin-mermar-1.0.0.jar`,
  `Plugin Mermar iniciado com catálogo placeholder: 343 de 343 itens
  pendentes; conteúdo completo não confirmado` e
  `Registrando menu mermar.jogo (plugin=mermar)`; sem exceções.
- **Hot deploy**: com o host em execução e sem o `.jar` na pasta `plugins/`,
  a cópia do JAR durante a execução gerou
  `install: .../plugin-mermar-1.0.0.jar`, `Plugin Mermar iniciado...` e
  `plugin instalado: mermar` pelo `plugin-monitor`, sem reiniciar o host.
- JAR inspecionado: `plugin.properties` e `META-INF/extensions.idx` presentes;
  nenhum PDF, imagem ou recurso oficial embutido (somente XMLs de catálogo
  placeholder e `mermar/rede.properties`).

## 2. UC-14.1 — Partida completa em rede

**Evidência automatizada (sockets reais, servidor autoritativo):**

- `rede/PartidaCompletaRedeTest.partidaCompletaDaSalaAoResultadoEmRede`:
  cria sala como anfitrião, recebe convidado, valida prontidão, inicia,
  verifica escolha secreta sem vazamento de capitães/navios, revela
  simultaneamente, aplica movimento e passagem de turno de J1 e J2 por
  comandos de rede até a rodada 2, vale-se de glória/ouro enterrado
  injetados pelo teste para atingir a meta rapidamente (o caminho normal de
  obtenção está coberto pelas fases 07–13), envia `DECLARAR_VITORIA`, conclui
  a rodada com os dois jogadores e confirma que **ambos** recebem o mesmo
  `resultado` público (`DECLARACAO_VITORIA`, vencedor, pontuação pública +
  secreta) e que comandos posteriores são recusados com `PARTIDA_ENCERRADA`.
- `rede/PartidaCompletaRedeTest.partidaCompletaEncerraPorAusenciaDeEventoNoInicioDaSegundaRodada`:
  mesma sala/preparação, joga a rodada 1 por comandos de rede (J1 move e
  passa, J2 passa), esgota o baralho de eventos no servidor e confirma que o
  início da rodada 2 encerra por `SEM_CARTA_EVENTO`, com resultado e vencedores
  conjuntos (`VENCEDORES_CONJUNTOS`) publicados aos dois clientes e bloqueio de
  novas ações. Esse encerramento não depende de pontuação injetada.

**Limitações registradas:**

- Não houve segundo dispositivo físico no ambiente de validação; os testes
  abrem `ServerSocket`/`Socket` reais em `127.0.0.1`. O roteiro para duas
  máquinas está no [README do plugin](../../plugin-mermar/README.md#iniciar-e-conectar-na-rede-local)
  e a observação manual em dispositivos distintos permanece pendente.
- Na entrega da fase 14 a janela permitia criar/entrar sala, prontidão,
  início, escolha secreta e visualização do tabuleiro/HUD, sem controles para
  os comandos de jogo; a atualização posterior (seção 7) adicionou o painel
  `AcoesPanel` (Turno/Porto/Decisão/Saque). A partida completa acima comprova
  servidor/protocolo e domínio; a operação humana completa na janela ainda
  depende do conteúdo oficial dos efeitos/cartas.
- Com o catálogo placeholder, a origem do capitão não é um porto do mapa e o
  movimento é recusado como pendente de mapa confirmado.

## 3. UC-14.2 — Caminhos alternativos e cobertura do catálogo

### 3.1 Cenários controlados executados

| Cenário | Testes principais |
| --- | --- |
| Comércio, compra secreta e preços flagados | `ComercioPortoTest`, `ComercioRedeTest` |
| Estaleiro, modificações, armas e redistribuição | `EstaleiroTest` |
| Recrutamento | `RecrutamentoTest` |
| Missões | `MissaoTest` |
| Rumores (verdadeiro/falso/limite) | `RumorTest` |
| Glória, cartas, especialistas e janelas de uso | `GloriaEspecialistaTest` |
| Rastreio e ataque mercante | `RastreioMercanteTest` |
| Recompensas e prêmios | `RecompensaPremioTest` |
| Eventos e NPCs (prioridade, rastreio, controle) | `EventoNpcTest` |
| Combate naval, dano, armas, abordagem e tripulação | `CombateNavalTest`, `CombateRegrasTest` |
| Saque, captura, morte, sucessão e aposentadoria | `SaqueSucessaoTest` |
| Vitória, encerramentos imediatos e desempates | `VitoriaEncerramentoTest` |
| Rodadas, turnos, movimento e perícias | `RodadaTurnoTest`, `MovimentoTest`, `TestePericiaTest` |
| Preparação e distribuição secreta | `PreparacaoTest`, `PreparacaoRedeTest` |
| Sala, protocolo, heartbeat e visões | `SalaTest`, `ProtocoloTest`, `HeartbeatTest`, `ServidorClienteTest`, `TabuleiroRedeTest`, `TurnoRedeTest` |
| Interações entre cartas, habilidades, modificações e regras locais | `GloriaEspecialistaTest` (janelas/efeitos bloqueados), `EstaleiroTest` (modificações + naufrágio/venda), `EventoNpcTest` (Praga, ataque a porto, guerra, clemência, tempestade), `RastreioMercanteTest` (armas em ataque mercante), `CombateNavalTest` (modificações em combate) |

### 3.2 Rastreio catálogo → evidência

Todos os itens reais dos catálogos estão marcados `data-placeholder="true"` e
a auditoria `GloriaEspecialistaTest.auditoriaDeCatalogoClassificaEfeitosComoConfirmadosOuPlaceholder`
confirma que o catálogo oficial carregado é integralmente placeholder
(`conteudoCompleto() == false`). Efeitos não confirmados ficam bloqueados e
identificados em jogo, sem fallback inventado.

| Família / componente | Quantidade oficial | Evidência de teste | Situação |
| --- | ---: | --- | --- |
| Capitães | 16 | `CatalogoTest`, `ModeloDominioTest`, `PreparacaoTest` | Placeholder; atributos/habilidades pendentes |
| Embarcações | 20 | `CatalogoTest`, `EstaleiroTest`, `CombateNavalTest`, `SaqueSucessaoTest` | Placeholder; tipos/regras cobertos por fixtures; catálogo oficial pendente |
| Eventos | 34 | `EventoNpcTest`, `RodadaTurnoTest`, `VitoriaEncerramentoTest` | Placeholder; efeitos confirmados testados, demais bloqueados |
| Glória | 70 | `GloriaEspecialistaTest`, `CatalogoTest` | Placeholder; janelas/hand limit/efeitos bloqueados testados |
| Missões | 25 | `MissaoTest` | Placeholder; reivindicação, tentativa e bloqueio testados |
| Rumores | 25 | `RumorTest` | Placeholder; obtenção, investigação e segredo testados |
| Carga | 64 | `ComercioPortoTest`, `RastreioMercanteTest`, `SaqueSucessaoTest` | Placeholder; limites/descarte/fluxos testados sem inventar ícones |
| Modificações | 16 | `EstaleiroTest`, `CombateNavalTest` | Placeholder; efeitos confirmados e limites testados; restantes pendentes |
| Armas especiais | 12 | `EstaleiroTest`, `CombateNavalTest`, `RastreioMercanteTest` | Placeholder; categorias e efeitos confirmados testados |
| Fichas de demanda | 24 | `ComercioPortoTest`, `CatalogoTest` | Placeholder; venda em demanda e reposição testadas |
| Fichas de mercador | 17 | `RastreioMercanteTest`, `EventoNpcTest` | Placeholder; ataque/cargas bloqueados quando aplicável |
| Fichas de recompensa | 20 | `RecompensaPremioTest`, `EventoNpcTest` | Placeholder; limites e elegibilidade testados |
| Mapa (17 zonas/16 portos) | 17/16 | `TabuleiroTest`, `TabuleiroPanelTest`, `MovimentoTest`, `TabuleiroRedeTest` | Topologia placeholder em anel; `MAPA PLACEHOLDER` exibido |

Fixtures de teste (`FixtureFase*`, `RedeFase14Fixture`) usam dados artificiais
marcados (`fixture-teste-*`) e não substituem o catálogo oficial.

## 4. UC-14.3 — Consistência na rede

**Evidências automatizadas:** `rede/ConsistenciaRedeFase14Test` e os testes de
rede das fases 03–13.

| Situação | Evidência | Resultado observado |
| --- | --- | --- |
| Preparação: desconexão/reconexão durante escolha | `PreparacaoRedeTest.revelacaoSimultaneaNaoVazaSegredosEReconexaoRestauraDecisaoSemDuplicar` | Revelação só ocorre com todos; reconexão restaura decisão/capitão privado; escolha repetida não é reaplicada |
| Turno: desconexão/reconexão e comando repetido | `ConsistenciaRedeFase14Test.reconexaoDuranteTurnoRestauraVisaoEAcaoNaoDuplicada` | Visão privada/pública restaurada, ação contada uma vez, reenvio retorna `duplicado=true` |
| Reação: janela pendente | `ConsistenciaRedeFase14Test.reconexaoDuranteReacaoRestauraDecisaoSemAvancarNemDuplicar` e `ServidorClienteTest.reconexaoRestauraVisaoDecisaoPendenteEAplicacaoUnica` | Decisão aguarda sem avançar, não vaza ao outro jogador, é restaurada e aplicada uma vez |
| Combate: declaração sem rerrolar | `ConsistenciaRedeFase14Test.reconexaoDuranteCombateNaoRerrolaNemDuplicaDeclaracao` e `CombateNavalTest.reconexaoDuranteEscolhaMantemDecisaoEReentregaNaoDuplicaEfeito` | Reconexão restaura declaração, não rerrola dados, duplicata não aplica impacto |
| Visões autorizadas | `ServidorClienteTest.visaoAutorizadaNaoVazaDadosPrivadosDeOutroJogador`, `TabuleiroRedeTest`, `PartidaVisaoTest` | Cada cliente recebe apenas a própria visão privada e a pública comum |
| Perda do anfitrião | `ConsistenciaRedeFase14Test.perdaDoAnfitriaoEncerraConexaoSemMigracaoNemReconexao` | Cliente detecta desconexão e não reconecta; **sem migração/persistência — limitação real** |
| Abandono | `ConsistenciaRedeFase14Test.abandonoMantemAssentoEDecisaoAguardandoEAceitaRetornoComIdentidade` | Assento permanece (sem expulsão/bot), decisão aguarda, outro jogador não resolve; retorno com identidade/token restaura e aplica uma vez; **abandono permanente não implementado** |

Comportamento registrado para a decisão da fase 03 sobre perda do anfitrião
e abandono: **não decididos/implementados**; mantido o comportamento seguro
descrito acima (não expulsar, não substituir por bot, não reiniciar, não
revelar segredos, aguardar decisão pendente), com a limitação documentada no
README do plugin.

## 5. UC-14.4 — Entrega e operação

- [README do plugin](../../plugin-mermar/README.md): instalação, compilação,
  testes, requisitos (JDK 25, sem engine externa), hot deploy no NexusMod,
  início/conexão, conteúdo/ direitos, limitações e pendências.
- Instruções testadas: build do módulo, build completo da aplicação, execução
  do host com o plugin e hot deploy com o host aberto (seção 1).
- Nenhum recurso protegido foi distribuído; catálogos permanecem em
  placeholder e o relatório de pendências foi preservado/atualizado.

## 6. Conclusão

A fase 14 entregou evidências automatizadas de partida completa em rede,
caminhos alternativos, consistência de reconexão, perda do anfitrião/abandono
(documentados como limitação real) e documentação de entrega. **A declaração
de produto completo permanece bloqueada** por: catálogo e mapa em placeholder,
decisões de regra pendentes (seção 19), intervalo de jogadores provisório,
refinamentos de interface, ausência de persistência/migração de
anfitrião/abandono permanente e falta de validação manual em dois dispositivos
físicos.

## 7. Atualização posterior — controles de jogo na janela

Após a validação da fase 14, foi identificado que a janela não exibia ações
após a escolha do barco. Foi adicionado o painel `AcoesPanel` na parte
inferior da tela Mermar, com abas **Turno**, **Porto**, **Decisão** e
**Saque**, ligado ao `SessaoRede` e ao barramento de mensagens:

- Turno: mover, rastrear, investigar rumor no mar, passar, declarar vitória,
  aposentar, usar carta de glória e enterrar ouro;
- Porto: abrir ação de porto, vender, consultar/comprar oferta, estaleiro,
  recrutar, missão, rumor, especialista e enterrar ouro;
- Decisão: botões/opções para qualquer `decisaoPendente` (combate, reação,
  eventos etc.);
- Saque: saquear tudo, capturar navio ou ignorar, usando o novo comando de
  protocolo `APLICAR_SAQUE`.

Também foram ajustados: portos provisórios `P01..P16` nos capitães
placeholder (para posição inicial válida no mapa placeholder), perfil
provisório de perícias 2/2/2/2 (`Catalogo.carregarProvisorio()` usado pelo
plugin, sem afirmar valores oficiais), reconexão/desconexão do controlador de
NPC no servidor e testes de UI/rede. A suíte passou a **233 testes, 0 falhas**.
Os bloqueios de conteúdo oficial, direitos, decisões da seção 19 e limitações
de rede permanecem registrados no [README do plugin](../../plugin-mermar/README.md).

## 8. Sessão 07 — rede, UI e validação

Registro de 21/12/2026, conforme a
[Sessão 07](plano-implementacao-pendencias/07-rede-ui-validacao.md).

### 8.1 Perfil provisório e rede

- O fluxo padrão (`MermarPlugin`, `MermarEstadoJogo.obter`,
  `MermarTelaController`) passou a carregar `Catalogo.carregar()`;
  `Catalogo.carregarProvisorio()` deixou de ser aplicado silenciosamente e
  ficou restrito a testes explícitos (`JogabilidadePlaceholderRedeTest`).
- Os catálogos continuam integralmente placeholder (`343` itens,
  `conteudoCompleto() == false`) porque CM-01/CM-02 seguem sem conferência
  autorizada.
- **IM-28..IM-31 seguem dependentes de decisão de produto:** sem descoberta
  automática de sala, sem migração na perda do anfitrião, sem abandono
  permanente e sem persistência em disco. O comportamento atual foi revalidado
  por `ConsistenciaRedeFase14Test` (perda do anfitrião, abandono/reconexão,
  seleção item a item pela rede e novo caso de dados autorizados para seleção
  guiada).

### 8.2 UI guiada e saque item a item

- **Turno:** `AcoesPanel` lista alvos elegíveis da zona atual a partir da
  visão pública (jogadores no mar, NPCs e ficha de mercador local), mantendo a
  opção sem alvo.
- **Porto:** arma especial escolhida do catálogo na compra e das armas
  possuídas na venda; especialistas filtrados pelo porto atual da ação de
  porto; decisão pendente também é preenchida quando vem apenas da visão
  privada.
- **Saque:** além de `Saquear tudo`, `Capturar navio` e `Ignorar saque`, a aba
  permite selecionar ouro, cargas, cartas, rumor, armas, especialistas e a
  captura do navio, enviando `APLICAR_SAQUE` com `modo=SELECAO`.
- **Evidências:** `AcoesPanelTest` (alvos, armas/especialistas, decisão
  privada e saque item a item) e `ConsistenciaRedeFase14Test`
  (`visaoAutorizadaDaRedeForneceAlvosEArmasParaSelecaoGuiada`).
- A Sessão 08 (sala em menu e tela separados) não foi executada nesta rodada;
  a UI guiada permanece na tela `mermar.jogo` atual.

### 8.3 CM-14 — revisão final do JAR

Verificação de **21/12/2026** após `mvn clean install`:

- [x] `mvn -pl plugin-mermar test` → **293 testes verdes**, 0 falhas.
- [x] `mvn clean install` → **BUILD SUCCESS** nos 9 módulos, com
      `plugin-mermar-1.0.0.jar` em `dist/target/NexusMod-app/plugins/`.
- [x] `jar tf plugin-mermar/target/plugin-mermar-1.0.0.jar` → 218 entradas:
      somente classes compiladas, os cinco XMLs de catálogo placeholder,
      `mermar/rede.properties`, `plugin.properties` e `META-INF/`.
- [x] Nenhum PDF, imagem, ilustração, texto de carta oficial ou
      `docs/plano-plugin-mermar/arte/*.png` no JAR ou no repositório
      (`find . -iname '*.pdf'` sem resultados; filtro de extensões de imagem
      sem resultados).
- [ ] Autorização de uso/distribuição por família (nome, texto resumido e
      dados) com data e escopo — **pendente de decisão externa de direitos**.

**Conclusão do CM-14:** o empacotamento contém apenas conteúdo próprio ou
placeholder e não distribui material protegido; a autorização jurídica por
família continua bloqueada e impede declarar distribuição liberada.

### 8.4 IM-33 — checklist manual em dois dispositivos

**Estado:** checklist preparado e **não executado** nesta rodada por ausência
de segundo dispositivo físico na mesma rede local (bloqueio externo
registrado).

| # | Passo | Resultado esperado | Evidência a anexar | Situação |
|---|---|---|---|---|
| 1 | Preparar duas máquinas na mesma LAN; anotar SO, JDK, host e IPs | Ambientes identificados | Captura/log das versões | [ ] |
| 2 | Anfitrião: criar sala na tela **Sala de rede local** (porta padrão `45213`) | Sala criada e endereços IPv4 exibidos | Captura da tela | [ ] |
| 3 | Convidado: informar IP/porta/nome e entrar | Participante aparece na lista do anfitrião | Captura das duas telas | [ ] |
| 4 | Ambos marcarem pronto; anfitrião iniciar | Início aceito com todos prontos e intervalo 2–5 provisório | Captura/log | [ ] |
| 5 | Escolha secreta de escuna/caravela na aba **Barco**; revelação simultânea | Capitães/navios/posições publicados sem segredo alheio | Captura do tabuleiro | [ ] |
| 6 | Turno: mover, rastrear alvo da lista guiada, abrir porto e consultar oferta | Tabuleiro/visões atualizam; alvo e compra chegam ao servidor | Captura/log | [ ] |
| 7 | Porto: selecionar arma especial e especialista nas listas guiadas | Comandos chegam com os IDs escolhidos; recusas claras | Captura/log | [ ] |
| 8 | Combate/decisão pendente e saque item a item (`Aplicar seleção`) | Decisão resolve uma vez; espólio vai ao vencedor e some ao derrotado | Captura/log | [ ] |
| 9 | Declarar vitória e concluir a rodada (ou esgotar carta de evento) | Resultado público igual nas duas máquinas | Captura das duas telas | [ ] |
| 10 | Desconectar/reconectar o convidado; simular queda do anfitrião | Reconexão preserva identidade/token; queda do anfitrião encerra sem migração | Log | [ ] |
| 11 | Sair da sala e conferir limitações | Sessão encerrada; limitações de abandono/persistência confirmadas | Nota de observação | [ ] |

**Limitações já conhecidas a registrar na execução:** catálogos/mapa em
placeholder (343 itens), efeitos de cartas/fichas bloqueados, intervalo de
jogadores 2–5 provisório, sem descoberta automática de sala, sem migração do
anfitrião, abandono permanente não implementado e sem persistência em disco.

**Conclusão:** validação manual em dois dispositivos permanece **bloqueada
externamente**; a cobertura automatizada de sockets reais em loopback
permanece verde.

## 9. Sessão 08 — sala em menu/tela separados e painéis laterais

Registro de 21/12/2026, conforme a
[Sessão 08](plano-implementacao-pendencias/08-sala-rede-menu-tela-separada.md).

### 9.1 Menu e telas

- O plugin passou a contribuir duas telas no grupo `Mermar`:
  **Sala de rede local** (`mermar.sala`, `order=5`, `MermarSalaController`) e
  **Jogo** (`mermar.jogo`, `order=10`, `MermarTelaController`).
- O `SalaPanel` saiu da tela Jogo e é hospedado em tela cheia pelo
  `MermarSalaController`; a sessão de rede permanece ativa ao alternar de menu.
- A tela Jogo ficou restrita ao tabuleiro central e ao rodapé de status, com
  mensagem neutra orientando a abrir a **Sala de rede local** quando não há
  partida iniciada.

### 9.2 Painéis laterais e escolha da embarcação

- As abas de ações passaram para o painel lateral fixo `mermar.acoes`
  (`SidePanelMode.DOCKED`, com `JSplitPane`/divisória arrastável e largura
  persistida pelo host) e a ordem das abas é **Turno**, **Porto**, **Decisão**,
  **Saque** e **Barco**.
- A escolha secreta de embarcação (Escuna/Caravela) saiu do `SalaPanel` e
  passou para a aba **Barco** do `AcoesPanel`, que envia
  `ESCOLHER_NAVIO` para o servidor.
- As informações da partida passaram para o painel lateral flutuante
  `mermar.informacoes` (`SidePanelMode.OVERLAY`, no mesmo padrão das
  configurações globais), aberto/fechado pelas ações de rodapé **Ações da
  partida** e **Informações da partida**.

### 9.3 Estado compartilhado e listeners

- `MermarEstadoJogo` mantém um ouvinte único do `BarramentoRede` com cache do
  último `ESTADO_SALA`, do último `ESTADO_PARTIDA` (visão pública/privada e
  preparação) e do último estado de conexão/detalhe; o cache é reaplicado ao
  reabrir telas e painéis e é limpo em `limparCache()`/`encerrar()`.
- Cada controller assina o barramento somente enquanto está visível e remove o
  ouvinte ao ocultar/descartar, evitando ouvintes duplicados ou vazamentos ao
  alternar telas e abrir/fechar painéis repetidamente.

### 9.4 Evidências e bloqueios

- `mvn -pl plugin-mermar test` → **308 testes verdes**, 0 falhas (incluindo
  `MermarTelaProviderTest`, `MermarSalaControllerTest`,
  `MermarPainelProviderTest`, `MermarAcoesControllerTest`,
  `MermarInformacoesControllerTest`, `MermarRodapeProviderTest`,
  `MermarTelaControllerTest`, `MermarEstadoJogoTest` e `AcoesPanelTest`).
- A validação manual em dois dispositivos físicos (**IM-33**) permanece
  bloqueada externamente; o checklist da seção 8.4 deve considerar a nova tela
  **Sala de rede local**, a aba **Barco** no painel lateral fixo e o painel
  flutuante **Informações da partida**.
