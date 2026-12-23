# Plano — Executar Combate (Naval e de Tripulação) — Tela de Combate — plugin-mermar

> **Natureza:** plano de implementação. Nada foi alterado no código.
> **Referência visual:** [`arte/ataque_naval.jpeg`](arte/ataque_naval.jpeg).
> **Planos irmãos:** [plano-tela-resolver-rumor.md](plano-tela-resolver-rumor.md),
> [plano-tela-resolver-missao.md](plano-tela-resolver-missao.md) e
> [plano-tela-resumo-turno.md](plano-tela-resumo-turno.md) (mesmo padrão de
> tela dedicada, `EstiloComercioPorto`, `BarramentoRede` e desenho Java2D).
> **Escopo:** plugin `plugin-mermar` (servidor autoritativo em `Partida`,
> cliente Swing/Java2D que recebe `ESTADO_PARTIDA`/`RESULTADO_COMANDO` pelo
> `BarramentoRede`).
> **Regra de conclusão (obrigatória):** a implementação só é considerada
> finalizada quando **todos os testes passarem** (`mvn -pl plugin-mermar test`)
> e for criado o **commit local** (nunca `git push`). Ver §12.

## 1. Objetivo

Criar o fluxo **Executar Combate (Naval e de Tripulação)**: a partir do
rastreamento bem-sucedido contra outro jogador ou NPC, abrir a **Tela de
Combate** para agressor, defensor (ou jogador que assumiu o controle do NPC),
conduzir declaração de ações, janela de Cartas de Glória, teste de Navegação,
ganchos, resolução de impactos simultâneos com escolha de local/armas
especiais, combate de Tripulação por abordagem, saque e retorno ao mapa.

Escopo funcional do UC:

- **Agressor:** jogador que concluiu **Rastrear** com sucesso contra alvo
  inimigo (jogador ou NPC) e iniciou o combate.
- **Defensor:** o jogador alvo ou um jogador sorteado para controlar o NPC
  (com aviso no topo, sem acesso ao próprio inventário).
- **Sistema:** valida ações legais, sorteia/reatribui controlador do NPC,
  rola dados, aplica danos simultâneos, entrega espólios/morte/sucessão e
  devolve todos ao mapa.
- **Pré-condição:** rastreamento bem-sucedido em zona marítima com alvo
  inimigo; navios com atributos atuais carregados (sem regra nova de bloqueio).
- **Pós-condição:** combate encerrado, consequências aplicadas
  (`concederGloriaCombate`, saque, prêmio de pirata, recompensa nacional,
  morte/sucessão, missões de combate), resumo confirmado e retorno ao mapa.

## 2. Estado atual do código (o que já existe e será reutilizado)

### 2.1 Domínio de combate (regras já implementadas; não mudam)

| Regra | Implementação |
| --- | --- |
| Ações legais por rodada (1.ª só `ATIRAR`; depois `ATIRAR`/`ABORDAR`/`FUGIR`; mastros destruídos só `ATIRAR`; tripulação zero bloqueia `ABORDAR`) | `Combate.acoesLegais` / `Combate.acaoPermitida` |
| Agressor declara primeiro | `Combate.proximoDeclarante` + `Partida.abrirJanelaDeclaracaoCombate` |
| Teste de Navegação: +1 dado se manobrabilidade ≥ +2, 1 dado se mastros destruídos | `Combate.executarTesteNavegacao`, `Combate.bonusManobrabilidade` |
| Empate por sucessos → soma das faces numéricas; sem sucessos = ninguém vence | `Combate.compararTestes`, `Rolagem.somaNumerica` (faces de sucesso valem 0) |
| Tiros: vencedor = 1 impacto por canhão; perdedor/empate que escolheu atirar = 1 por sucesso (limitado aos canhões) | `Combate.impactosDeTiro` |
| Dupla fuga encerra sem rolagem; fuga bem-sucedida/bloqueada | `Partida.ambosEscolheramFugir`, `ResultadoRodadaNaval.fugaBemSucedida/fugaBloqueada` |
| Abordagem: impactos antes; cancelada se abordador afundou ou perdeu tripulação; vitória por abordagem | `Abordagem`, `Partida.processarPosImpactos`, `iniciarCombateTripulacaoPorAbordagem` |
| Localização de dano: faces numéricas antes da caveira; caveira = alvo escolhe entre 5 locais; local destruído → casco; exceção de armas | `LocalizacaoDano`, `Partida.rolarLocalizacoesPendentes`, `processarFilaImpactos`, `aplicarImpacto` |
| Armas especiais: Ganchos (repetir dados ao abordar), Corrente/Estilhaços (redirecionar sucessos), Pua, Casco Reforçado, habilidade de capitão | `ArmasEspeciais`, `Partida.prepararOportunidadesGanchos`, `processarProximaArmaEspecial`, `processarProximaPua`, `abrirJanelaCascoReforcado`, `abrirJanelaMudarLocalImpacto` |
| Combate de Tripulação: Liderança simultânea, dano limitado à tripulação antes da rodada, perda simultânea/desempate | `Tripulacao`, `Tripulacao.calcularRodada`, `Partida.executarRodadasTripulacao` |
| Consequências: glória por combate vencido, morte/sucessão, prêmio de NPC pirata, recompensa por derrota de NPC naval, saque, missões | `Partida.finalizarCombateAtual`, `finalizarConsequenciasCombate`, `processarMorteJogador`, `processarDerrotaNpc`, `concederGloriaCombate`, `Saque`, `Captura`, `Sucessao` |
| Saque por comando | `Partida.executarSaque` (`APLICAR_SAQUE`, modos `TUDO`/`CAPTURAR`/`NENHUM`/`SELECAO`), `lerEscolhaSaque`, `aplicarSaque` |
| Controle de NPC em combate | `ControleNpc`, `Partida.garantirControladorNpcEmCombate`, `designarControleNpc`, `marcarControladorNpcDesconectado`, `reconectarControladorNpc` |
| Reconexão durante decisão | decisão fica em `decisaoPendente`; reanexar visão não rerrola nem duplica (`Partida.aplicarComando` idempotente por sequência) |

### 2.2 Fluxo do servidor (como o combate realmente caminha hoje)

1. `Partida.concluirRastreio`: sucesso de `RASTREAR` contra `JOGADOR`/`NPC`
   chama `abrirCombateInterno(jogadorId, alvo, avancarTurnoSeSemAcoes)` — não
   há passo separado de “declarar ataque”.
2. `prepararCombateNaval`: cria `Combate`, define `contextoUso =
   COMBATE_NAVAL`, `garantirControladorNpcEmCombate` e registra evento público.
3. `continuarCombate` percorre as etapas (`EtapaCombate`):
   `DECLARACAO → PUAS → NAVEGACAO → GANCHOS → RESOLUCAO → EVITAR_IMPACTO →
   ARMA_ESPECIAL → IMPACTOS → POS_IMPACTOS` (e hoje `iniciarCombateTripulacaoPorAbordagem`
   roda a Tripulação de forma síncrona dentro de `POS_IMPACTOS`).
4. Cada parada abre uma `JanelaSuspensao` (`decisaoPendente`) para um único
   responsável (`donoDecisaoParticipante` — o jogador ou o controlador do NPC).
   O cliente responde com `{acao:"RESOLVER_DECISAO", decisaoId, opcao, dados?}`.
5. Ao encerrar, `finalizarCombateAtual` aplica `finalizarConsequenciasCombate`
   uma única vez, limpa `contextoUso`, executa `aoTerminarCombate`
   (`avancarTurnoSeSemAcoes` quando veio de rastreio) e chama
   `encerrarTurnoSeJogadorMorto`.
6. `visaoPublica.combate` = `Combate.paraJson()` (agressor, defensor, tipos,
   rodada, declarações, testes, última rodada, histórico, desfecho, vencedor);
   `visaoPublica.combateTripulacao` = `Tripulacao.paraJson()` enquanto
   `tripulacaoCombateAtual != null`; `visaoPrivada.decisaoPendente` só para o
   responsável; `visaoPrivada.saquePendente` só para o vencedor;
   `visaoPrivada.sucessaoPendente` para o capitão morto.

### 2.3 UI atual

- **Não existe tela de combate.** O mapa continua visível; a decisão aparece
  apenas na aba **Decisão** do `AcoesPanel` (combo de opções e lista de dados
  selecionáveis) e o histórico em `InformacoesPanel`.
- `TelaAtaqueMercante` é a única tela de combate existente e cobre **apenas** o
  ataque a mercador (`decisaoId` com prefixo `MERCANTE_`); `MermarTelaController`
  só abre tela dedicada para `MERCANTE_*`.
- `TelaRelatorioMissao`, `TelaResolucaoRumor` e `TelaResolucaoMissao` são o
  padrão recente de tela dedicada (troca de `TabuleiroPanel`, listener no
  `BarramentoRede`, botão de confirmação, pintura Java2D, getters de teste).
- `DesenhoRelatorio` já centraliza `desenharDado`, `desenharPips`,
  `desenharCaveira` e `quebrarTexto` (dados com caveira/pips usados em
  relatórios); `TelaAtaqueMercante` tem `pintarFundoMar`,
  `desenharEspadasCruzadas`, `desenharDado` próprios e privados.
- `ArtesMermar` já fornece `navio(corJogador, tipo)`, `spriteNpc(categoria,
  nacao, embarcacao)`, `retratoCapitao`, `tokenCarga`, `tokenModificacao`,
  `tokenArmaEspecial`; `EstiloComercioPorto` fornece placas, madeira,
  pergaminho, cartão escuro, moeda, bandeira, `BotaoPorto`.
- `AcoesPanel` já possui a aba **Saque** (`saquePendente` em `visaoPrivada`) e
  envia `APLICAR_SAQUE` com `modo=SELECAO`; `AcoesPanelTest` cobre essa via
  legada e o teste de decisão `COMBATE_GANCHOS_1`.

### 2.4 Lacunas e divergências UC × código

1. **Sem tela dedicada**: não há `TelaCombate` nem abertura automática em
   `MermarTelaController.atualizarVisaoPartida`; jogador vê combate só pela
   aba **Decisão** e pelo texto de eventos.
2. **Sem dados suficientes no `combate` público para a tela**: não há
   `fase`/etapa atual, papel do observador (`AGRESSOR`/`DEFENSOR`/
   `CONTROLADOR_NPC`/`ESPECTADOR`), participantes com atributos atuais
   (casco/velame/tripulação/canhões), `acoesLegais` por participante,
   impactos pendentes/aplicados, `impactoPendente`, nem indicação de NPC
   controlado por jogador/IA. `Combate.paraJson()` só traz declarações,
   testes e desfecho.
3. **Sem tipo/participante na decisão**: `DecisaoPendente`/`JanelaSuspensao`
   têm `id`, `jogadorId` (responsável), `descricao`, `opcoes` e
   `dadosSelecionaveis`; a tela teria de inferir pelo prefixo do `id`/texto
   qual etapa e qual navio (inclusive NPC controlado) a decisão representa.
4. **Sem janela de Cartas de Glória no combate**: `ACAO_USAR_CARTA_GLORIA` só
   é aceita quando **não** há decisão pendente (`aplicarComando` rejeita
   qualquer comando que não seja `RESOLVER_DECISAO` durante uma janela), e o
   fluxo declara → testa navegação sem abrir janela. Todos os cards de
   glória com `janelas="COMBATE_NAVAL"/"COMBATE_TRIPULACAO"` no catálogo são
   placeholders e `Partida.efeitoGloriaImplementado` só cobre
   `NAVEGAR_PERFEITAMENTE`, `PERDOAR`, `MALANDRAGEM` e `ATIVIDADE_NAVAL`
   (todos `FORA_COMBATE`).
5. **Combate de Tripulação não é interativo**: `iniciarCombateTripulacaoPorAbordagem`
   chama `executarRodadasTripulacao` em laço síncrono; não há janela de
   glória nem pausa entre rodadas, e `finalizarCombateAtual` zera
   `tripulacaoCombateAtual` na mesma chamada — a visão pública chega ao
   cliente com `combateTripulacao = null`.
6. **Sem resumo/resultado persistido**: após `finalizarCombateAtual` o
   `combateAtual` fica encerrado (servidor não limpa), mas não há registro
   `resolucaoCombate` por jogador; reconectar não reabre recompensas/saque,
   e não existe comando de confirmação do resumo.
7. **Sem tela de saque**: o domínio já aplica `APLICAR_SAQUE` (seleção item a
   item, captura, ignorar), mas a UI só oferece a aba legada do `AcoesPanel`.
   O aviso “modificações não são transferidas” não é exibido.
8. **Controlador do NPC não é aleatório e não há reatribuição/IA**:
   `garantirControladorNpcEmCombate` escolhe o **primeiro** jogador diferente
   do oponente (ordem de `jogadores`), não sorteia; `ControleNpc` documenta
   “sem bot ou reatribuição automática”; `ServidorPartida` marca desconectado
   e aguarda indefinidamente; em partida sem outro jogador elegível
   `garantirControladorNpcEmCombate` lança `CONTROLADOR_INVALIDO`.
9. **Isolamento do inventário do controlador de NPC não é garantido**:
   `executarUsoCartaGloria` usa a mão do próprio `jogadorId` sem verificar se
   ele está apenas operando um NPC; a visão privada continua enviando
   `ouro`, `cartasGloria` e `armasEspeciais`; não há aviso de controle no
   topo.
10. **Exceção de arma especial em local já destruído**: `aplicarImpacto`
    impede a transferência ao casco apenas quando o local foi destruído **na
    mesma rodada** (`locaisDestruidosNaRodada`). Se o local já estava
    destruído antes da rodada, o impacto redirecionado por Tiro de Corrente/
    Estilhaços acaba transferido ao casco, contrariando o texto do UC (“sem
    transferir dano excedente para o Casco”).
11. **Divergências de regra (não alterar sem decisão):**
    - UC diz “vitória por afundamento ou tripulação → tela de Recompensas e
      Saque”, mas o domínio segue a seção 14.1: **afundar não permite saque**
      (`Saque.afundarPermiteSaque() == false`; saque exige vitória por
      abordagem e navio não afundado).
    - UC diz “Se o oponente não obteve nenhum sucesso, o combate termina e a
      embarcação escapa”; hoje `fugaBemSucedida` exige que **o vencedor** da
      disputa tenha escolhido `FUGIR` e o oponente tenha 0 sucessos
      (`Combate.resolverRodadaComTestes`). Sem sucessos de ambos os lados,
      não há vencedor e o combate segue para a próxima rodada.
    - UC fala em “rastreamento bem-sucedido e declarou o ataque”; hoje o
      rastreamento bem-sucedido contra alvo hostil já abre o combate.
    - UC chama o espólio de NPC pirata de “cartas de carga ou prêmio em
      ouro”; o domínio entrega prêmio em ouro por tipo do navio
      (`VALOR_PREMIO_NPC_ESCUNA = 5`, `VALOR_PREMIO_NPC_FRAGATA = 15`) e não
      ouro/carga de saque (`Saque.npcPirataPossuiOuroOuCarga() == false`).
    - Nota: “Morte do Capitão … garantindo o mínimo de 10 ouros” já ocorre em
      `Sucessao.ouroInicial`: menos de 10 enterrados → 10 a bordo; ≥ 10
      enterrados → não recebe os 10 iniciais (`ouroABordo=0`).

### 2.5 Reaproveitamento

- `TelaAtaqueMercante`: estrutura de tela (cabeçalho pintado, 3 colunas,
  rodapé com botão primário/secundário, `CardLayout` para subestados, lista
  de opções clicáveis, `pintarFundoMar`, `desenharEspadasCruzadas`,
  `desenharDado`).
- `TelaResolucaoMissao`/`TelaResolucaoRumor`: ciclo de vida `iniciar`,
  `desativar`, `aoVoltar`, getters de teste, `DesenhoRelatorio`,
  `mvn` headless tests.
- `EstiloComercioPorto` e `ArtesMermar` (sem arte nova obrigatória; pode-se
  usar `ataque_naval.jpeg` apenas como referência de composição).
- `RecompensasPublicas` (trilha de recompensas/“bounty”),
  `TokensCarga.nome`, `Catalogo` + `CartasCatalogo` (nomes de cartas/armas/
  especialistas), `Saque.Oportunidade`/`Saque.Resultado`
  (`paraJson` já expõe ouro, cargas, cartas, rumor, armas, especialistas,
  navio e danos).
- `AcoesPanel`: manter a via legada funcionando (testes existentes e
  fallback caso a tela não abra); apenas bloquear “usar carta de glória”
  quando `recursos.inventarioBloqueado == true`.

## 3. Referência visual (`arte/ataque_naval.jpeg`)

- **Topo:** placa `COMBATE NAVAL - MAR DO CARIBE` com ornamento de caveira;
  painel esquerdo vermelho do **agressor** (`JOGADOR 1: CAPITÃO EDWARD
  TAYLOR / Sea Rover · CANHÕES 4 · VELAME 3 · TRIPULAÇÃO 4 · CASCO 4/4`) e
  painel direito azul do **defensor** (`DEFENSOR: NAVIO DE GUERRA REAL (NPC
  INGLATERRA / JOGADOR AZUL) / HMS Defiance · CANHÕES 4 · VELAME 4 ·
  TRIPULAÇÃO 3 · CASCO 3/4`); centro com espadas cruzadas e
  `FASE DE COMBATE: ENCONTRO & RONDAS`.
- **Coluna esquerda:** `SUAS OPÇÕES DE COMBATE` com três cartões de ação
  (ícone + título + descrição + `[SELECIONAR]`):
  `DISPARAR BROADSIDE`, `MANOBRAR / TENTAR FUGIR`, `PREPARAR ABORDAGEM`;
  abaixo `Modificações: …` e `DADOS DE COMBATE` (dados + legenda caveira/
  explosão).
- **Centro:** cena marítima com os dois navios; abaixo de cada um barras
  segmentadas `Casco x/y`, `Velame x/y`, `Tripulação x/y` (vermelho para o
  agressor, azul para o defensor).
- **Coluna direita:** `RECOMPENSAS & CONSEQUÊNCIAS`; `SE VITORIOSO:` (Saque
  de Ouro, Capturar / Afundar Navio, Espólios: N Cartas de Carga, +1 Ponto
  de Glória); `RISCO DE RECOMPENSA (BOUNTY): +1 RECOMPENSA DA INGLATERRA`;
  `STATUS DO DEFENSOR: … Nível de Ameaça: Alto`.
- **Rodapé:** texto de status à esquerda (“Rodada 1: Você interceptou o
  inimigo! Iniciando troca de tiros.”), botão dourado central
  `EFETUAR DISPARO / LANÇAR DADOS`, botão `RETIRADA TÁTICA / FUGIR` à
  direita.

O plano mantém essa composição e a adapta para as fases reais: o painel
esquerdo troca de conteúdo conforme a etapa/decisão; o centro alterna entre
cena naval, resultados de dados, impactos e `Confronto de Liderança`; a
coluna direita alterna entre expectativa de recompensas e resumo final; o
rodapé troca de rótulo e nunca gera comandos inválidos.

## 4. Fluxo do UC e mapeamento para servidor/tela

### 4.1 Abertura e definição do defensor

- **Gatilho:** em `concluirRastreio`, sucesso de `RASTREAR` contra
  `JOGADOR` ou `NPC` mantém `abrirCombateInterno` (sem passo extra de
  “declarar ataque”; ver §11, decisão J1).
- **Defensor jogador:** `combate.agressor = jogador`, `combate.defensor =
  alvo`; ambos recebem `papel` `AGRESSOR`/`DEFENSOR`.
- **Defensor NPC:** `garantirControladorNpcEmCombate` passa a **sortear**
  entre os jogadores elegíveis (não o oponente, não mortos, não
  desconectados, não o controlador anterior) usando `aleatoriedade()`.
  Sem elegíveis → `ControleNpc.automatico` (IA, §7.3). O controlador recebe
  `papel = CONTROLADOR_NPC` e `participanteControlado = <npcId>`.
- **Abertura da tela:** `MermarTelaController.atualizarVisaoPartida` chama
  `atualizarTelaCombate(payload)`, que abre `TelaCombate` apenas para
  `AGRESSOR`, `DEFENSOR` ou `CONTROLADOR_NPC` (ou quando há
  `recursos.resolucaoCombate`/`saquePendente`); `ESPECTADOR` continua no
  mapa. A tela substitui o `TabuleiroPanel` exatamente como
  `TelaAtaqueMercante`/`TelaResolucaoMissao`.
- **Aviso do NPC:** banner fixo no topo da tela quando
  `papel == CONTROLADOR_NPC`: `"Você assumiu o controle do NPC <Navio/Capitão>
  neste combate"`; o painel do jogador controlador é substituído pelo painel
  do NPC, e as seções de inventário pessoal não são exibidas.
- **Isolamento:** `Partida.visaoPrivadaPara` remove
  `ouro`/`cartas`/`cartasGloria`/`armasEspeciais`/`modificacoes`/`especialistas`/
  `carga`/`rumor`/`missao` dos `recursos` enquanto o jogador controla NPC em
  combate ativo e adiciona `recursos.inventarioBloqueado = true` +
  `motivo`; `executarUsoCartaGloria` rejeita com novo código
  `INVENTARIO_BLOQUEADO`; `AcoesPanel` desabilita `usarGloriaButton`.

### 4.2 Declaração de ação da rodada

- **Servidor (já existe):** `abrirJanelaDeclaracaoCombate` abre
  `COMBATE_DECLARACAO_<n>` primeiro para o agressor (`proximoDeclarante`),
  depois para o defensor; opções = `acoesLegaisParticipante` (que respeita
  rodada 1, mastros destruídos, tripulação zero e, para NPC,
  `ControleNpc.podeFugir`). A continuação chama `continuarCombate`.
- **Decisão enriquecida:** `decisaoPendente.tipo = "DECLARACAO"` e
  `participante = <agressor|defensor>` (id do participante, mesmo quando o
  responsável é o controlador do NPC).
- **Tela:**
  - Se a decisão é minha: três cartões `ATIRAR` (**DISPARAR BROADSIDE**),
    `ABORDAR` (**PREPARAR ABORDAGEM**) e `FUGIR` (**MANOBRAR / TENTAR
    FUGIR**); os que não estão em `decisaoPendente.opcoes` aparecem
    desabilitados com motivo (`1ª rodada: só Atirar`, `Mastros destruídos`,
    `Tripulação destruída`, `Fuga indisponível`). O botão principal
    `CONFIRMAR AÇÃO` envia `RESOLVER_DECISAO` com a opção selecionada.
  - Se a decisão é do adversário/controlador: cartões visíveis porém
    desabilitados, aviso **“Aguardando adversário...”** com o nome de
    `aguardandoJogador`/`aguardandoDecisaoDe` e indicação da rodada.
  - O cartão mostra ainda a ação já declarada do outro lado (`combate.declaracoes`),
    quando houver (ex.: `OPONENTE: ATIRAR`).

### 4.3 Janela de Cartas de Glória (antes da rolagem)

- **Infraestrutura nova (obrigatória):** etapa
  `EtapaCombate.CARTAS_GLORIA` entre a última declaração e `NAVEGACAO`
  (depois de `PUAS`, quando houver Pua) e, no combate de Tripulação, entre a
  rolagem de Liderança e a aplicação da rodada. A janela abre **somente se**
  houver pelo menos uma carta jogável para algum dos lados (carta na mão,
  `Gloria.podeSerUsadaEm(contextoUso)`, `efeitoProvisorioAplicavel()` e
  efeito implementado para combate). Sem cartas jogáveis, o fluxo continua
  imediatamente (preserva os testes e o comportamento atual com cartas
  placeholder).
- **Ordem alternada:** agressor primeiro; quem tem a vez recebe
  `COMBATE_GLORIA_<n>` (`tipo = "CARTA_GLORIA"`, `participante`), com
  `opcoes = ["CARTA:<id>", …, "PASSAR"]` (e `dadosSelecionaveis` quando o
  efeito exigir seleção de dados). Jogar uma carta consome-a, aplica o
  efeito e passa a vez; a fase avança quando **ambos passarem seguidamente**.
  Reconexão mantém o `decisaoId` e a vez (sem rerrolar).
- **Efeitos de combate:** todos os cards de combate do catálogo estão hoje
  `placeholder="true" efeito-confirmado="false"` e fora de
  `efeitoGloriaImplementado`; o plano implementa o mecanismo/decisões e
  mantém a regra de não inventar efeitos (ver §11, decisão J2 para
  implementar provisoriamente `RERROLAR_NAVEGACAO`,
  `RERROLAR_CANHAO`, `RERROLAR_COMBATE_DE_TRIPULACAO`, `EVITAR_ABORDAGEM`,
  `TIRO_FROUXO`, `RAJADA_DE_VENTO`).
- **Tela:** painel esquerdo vira `CARTAS DE GLÓRIA` listando nome/texto das
  cartas de `recursos.cartasGloria` cujos ids estão em `opcoes`, botão
  `JOGAR CARTA` + `PASSAR`; quem espera vê “Aguardando adversário…”.
  `CARTA:<id>` é traduzido no envio para o valor exato da opção recebida.

### 4.4 Embate de Navegação

- **Servidor (já existe):** `rolarTestesNavegacao` grava `testeAgressor` e
  `testeDefensor`; `Combate.executarTesteNavegacao` aplica modificadores;
  `Combate.compararTestes` define vencedor/desempate. Em ambos `FUGIR`,
  `continuarCombate` encerra com `FUGA_DUPLA` sem rolar dados. Ganchos são
  oferecidos em `COMBATE_GANCHOS_<n>` (`dadosSelecionaveis`) quando o
  participante escolheu `ABORDAR` e tem Ganchos.
- **Sem sucessos:** `disputa.semVencedor = true`; `processarPosImpactos`
  inicia nova rodada (`COMBATE_NOVA_RODADA`). A tela deve exibir o aviso
  **“Ninguém subjugou o outro — nova rodada”**.
- **Tela (centro):** duas fileiras de dados
  (`AGRESSOR`/`DEFENSOR`), com sucessos (caveira) e falhas (pips), contagem
  de sucessos, soma numérica, modificadores (ex.: `Manobrabilidade superior
  (+2)`, `Mastros destruídos: apenas 1 dado`) e destaque do vencedor/empate.
  Para ganchos, janela com os dados do participante, seleção múltipla
  (`dadosSelecionaveis`) e botões `USAR GANCHOS`/`NÃO USAR`; sem seleção =
  todos (como hoje no servidor).
- **Fuga:** a tela mostra `fugaBemSucedida` (“A embarcação escapou”) ou
  `fugaBloqueada` (“Fuga bloqueada: o oponente obteve sucesso”) e segue o
  resultado do servidor (sem recalcular no cliente).

### 4.5 Execução da ação do vencedor

- **Atirar:** servidor já calcula `impactosAgressor`/`impactosDefensor`
  (`Combate.impactosDeTiro`). A tela exibe `ultimaRodada` com ações,
  vencedor e impactos devidos por lado; o vencedor que atirou dispara todos
  os canhões e o perdedor/empate que também atirou dispara por sucesso
  (limitado ao total de canhões).
- **Fugir:** se `fugaBemSucedida`, `encerrarCombateComFuga` acaba o combate;
  a tela mostra `FUGA` e o resumo vai para o resultado. Se `fugaBloqueada`,
  nova rodada (já implementado).
- **Abordar:** impactos da rodada são enfileirados e aplicados antes de
  `processarPosImpactos`; se `Abordagem.batalhaNavalContinua` (abordador sem
  casco ou tripulação zero) o combate naval continua; caso contrário
  `iniciarCombateTripulacaoPorAbordagem` abre o modo de Tripulação (§4.7).
  A tela destaca a transição `ABORDAGEM → CONFRONTO DE LIDERANÇA`.
- Nenhum cálculo de regra será duplicado no cliente: a tela apenas reflete
  `combate`/`combateTripulacao`/`resolucaoCombate`; o botão de confirmação de
  declaração só envia `RESOLVER_DECISAO`.

### 4.6 Locais de Impacto, armas especiais e dano simultâneo

- **Servidor (já existe):** `rolarLocalizacoesPendentes` rola um dado por
  impacto e ordena numéricos antes de sucessos; `processarFilaImpactos`
  percorre a fila; caveira (`precisaEscolha`) abre `COMBATE_LOCAL_<n>` para
  `donoDecisaoParticipante(alvo)` com as 5 opções (`CASCO`, `CARGA`,
  `MASTROS`, `TRIPULACAO`, `CANHOES`); `abrirJanelaCascoReforcado` e
  `abrirJanelaMudarLocalImpacto` abrem janelas próprias; `aplicarImpacto`
  aplica dano, redireciona local destruído ao casco e descarta carga
  excedente aleatoriamente; `processarPosImpactos` só decide afundamento
  **depois** de toda a fila (dano simultâneo preservado).
- **Armas especiais:** `processarProximaArmaEspecial` abre
  `COMBATE_ARMA_<n>` com opções `<idArma>`/`NAO_USAR` quando há sucesso e
  arma de corrente/estilhaços; a continuação marca `redirecionadoPorArma` e
  `localArma`. Pua e Ganchos têm janelas próprias.
- **Correção alinhada ao UC:** em `aplicarImpacto`, para impacto
  `redirecionadoPorArma`, tratar como excedente também o local que já estava
  destruído **antes** da rodada (não só `locaisDestruidosNaRodada`) e anular
  o impacto em vez de transferi-lo ao casco; ajustar o teste existente de
  mesma rodada e adicionar cenário de local previamente destruído (ver §11,
  decisão J6).
- **Tela:**
  - Centro mostra os impactos aplicados da rodada (`combate.impactos`) na
    ordem em que foram aplicados: origem → local final; notas
    `(redirecionado ao casco)`, `(absorvido pelo casco reforçado)`,
    `(anulado por arma especial)`; caveira/dado de localização na origem.
  - `combate.impactoPendente` (novo) identifica o impacto atual, o alvo, a
    face/local rolado e se aguarda escolha; a tela destaca o navio alvo e,
    quando `escolhaDoAlvo`, exibe os 5 locais como cartões; locais já
    destruídos aparecem em **vermelho** com aviso `Destruído → Casco`
    (ou `Impacto anulado pela arma especial` quando a exceção se aplicar).
  - Janela `COMBATE_ARMA_<n>`: lista de armas possuídas elegíveis (nome do
    catálogo + tipo `Ganchos`/`Tiro de Corrente`/`Tiro de Estilhaços`) e
    `NÃO USAR`; `COMBATE_CASCO_<n>` e `COMBATE_HABILIDADE_<n>` seguem o
    mesmo padrão de cartões.
  - Barra de cada navio (`Casco`, `Velame`, `Tripulação`, `Canhões`) é
    atualizada por `combate.participantes`; `Casco 0` mostra `AFUNDADO`.

### 4.7 Combate de Tripulação (quando houver Abordagem)

- **Servidor (hoje):** `iniciarCombateTripulacaoPorAbordagem` cria
  `Tripulacao` com liderança e tripulação atuais, executa todas as rodadas
  em `executarRodadasTripulacao`, aplica tripulação final e encerra com
  `VITORIA_TRIPULACAO` (ou `SEM_VENCEDOR`). `Tripulacao.calcularRodada`
  limita impactos à tripulação antes da rodada, trata perda simultânea e
  desempata por sucessos/soma.
- **Mudança necessária (janela + tela):** transformar o laço em estado
  retomável (`EtapaCombate.TRIPULACAO`) com `continuarCombateTripulacao`:
  1. se não houver carta de glória jogável, mantém o laço síncrono atual
     (todos os testes atuais continuam passando e o estado final chega
     pronto ao cliente);
  2. se houver, rola a rodada pendente e abre `COMBATE_GLORIA_TRIPULACAO_<n>`
     para cada lado (ordem: agressor da abordagem primeiro); após ambos
     passarem, aplica a rodada (`Tripulacao.aplicarRodada`), registra o
     evento `COMBATE_TRIPULACAO` e prossegue;
  3. ao terminar, aplica tripulação aos participantes, `encerrarCombate`
     (`VITORIA_TRIPULACAO`) e deixa `continuarCombate` finalizar as
     consequências (saque por abordagem, glória, morte).
- **Exposição:** manter `combateTripulacao` público enquanto houver combate
  de tripulação em andamento e acrescentar `combate.abordagemTripulacao` (ou
  expor a última `Tripulacao` do combate) para que a tela de resultado ainda
  mostre as rodadas após `finalizarCombateAtual` zerar
  `tripulacaoCombateAtual`.
- **Tela:** modo `TRIPULAÇÃO` no centro: título `CONFRONTO DE LIDERANÇA`,
  contagem de tripulação dos dois lados, dados de Liderança por rodada
  (com modificadores), histórico `rodadas` com `tripulacaoAntes/Depois` e
  `impactos`, banner do vencedor; rodapé aguarda o processamento (não há
  declaração de ação neste modo).
- Missões/rumores que chamam `iniciarCombateTripulacao` avulso continuam
  fora do fluxo da tela (auto-resolvidos); o modo de tela cobre a abordagem
  do combate naval.

### 4.8 Desfecho, saque e retorno ao mapa

- **Servidor (já existe):** `finalizarConsequenciasCombate` concede glória
  (`COMBATE_VENCIDO`), processa morte do perdedor (`processarMorteJogador`:
  cartas/carga/armas/especialistas/missão descartados, glória pública e
  ouro enterrado preservados, `sucessoesPendentes`, `capitaesMortos`),
  `processarDerrotaNpc` (prêmio pirata `concederPremioDerrotaNpcPirata` ou
  recompensa nacional `registrarRecompensaPorDerrotaNaval`, além de
  `saquesPendentes` quando `porAbordagem`); `Saque.Oportunidade` é criada
  só para vitória por abordagem com navio não afundado. `aplicarSaque` valida
  ouro, cargas, cartas (limite 4), rumor, armas (tipo único), especialistas
  e captura (`Captura.modificacoesTransferem() == false`), e descarta o que
  não foi reivindicado.
- **Novo `ResolucaoCombate` (persistido por jogador em
  `resolucaoCombatePorJogador`, exposto em `recursos.resolucaoCombate`):**
  preenchido em `finalizarConsequenciasCombate` para cada participante
  jogador e para o controlador do NPC:
  `combateId`, `desfecho`, `vencedor`, `perdedor`, `motivo`, `rodadaFinal`,
  `papel`, `participanteId`, `controlouNpc`, `venceu`, `capitaoMorto`,
  `sucessaoPendente`, `gloriaGanha`, `cartaGloriaConcedida`,
  `ouroRecebido` (inclui prêmio pirata quando houver), `recompensasNacao`,
  `saqueDisponivel` (`saquesPendentes.containsKey(jogador)`), `saqueAplicado`,
  `saqueResultado` (JSON de `Saque.Resultado`), `detalhe`.
  Para o controlador do NPC, `venceu=false`, `controlouNpc=true` e todos os
  ganhos zerados (“não recebe nada”).
- **`ACAO_CONFIRMAR_COMBATE` (novo comando livre):** zera o
  `resolucaoCombate` do jogador e devolve ao mapa; **não** consome ação,
  não entra no histórico público (`eventos`) e é aceito mesmo fora do turno
  (defensor/controlador), após o combate encerrado. Se `saquePendente`
  existir, rejeita com `SAQUE_PENDENTE` até o jogador aplicar o saque ou
  ignorar (`APLICAR_SAQUE modo=NENHUM`).
- **Tela — `PainelSaque`:** aberto automaticamente para o vencedor quando
  `saquesPendente` (`visaoPrivada.saquePendente`) existir e o saque ainda
  não foi aplicado. Lista ouro disponível (campo/valor máximo), cargas
  (id + mercadoria, respeitando capacidade atual do navio), cartas de glória
  (nome do catálogo, limite 4), rumor (checkbox), armas especiais e
  especialistas (ids + rótulos), e `Reivindicar navio` quando
  `podeCapturarNavio` — sempre com o aviso **“Modificações não são
  transferidas; a embarcação atual será abandonada”**. Botões
  `APLICAR SAQUE` (`modo=SELECAO` com
  `{ouro,cargas,cartas,rumor,armas,especialistas,capturarNavio}`), `SAQUEAR
  TUDO` (`TUDO`), `CAPTURAR NAVIO` (`CAPTURAR`, se permitido) e `IGNORAR
  ESPÓLIO` (`NENHUM`). Resultado do comando exibido e incorporado ao resumo.
- **Tela — `PainelResultado`:** banner de resultado conforme
  `resolucaoCombate.desfecho`/`venceu`/`papel`:
  `VITÓRIA!` / `DERROTA` / `FUGA BEM-SUCEDIDA` / `FUGA DUPLA` / `EMPATE` /
  `COMBATE ENCERRADO`; lista de consequências aplicadas (glória, carta de
  glória, ouro/prêmio, recompensa nacional, saque, navio capturado, capitão
  morto + sucessão no próximo turno); para controlador de NPC, aviso
  “Você controlou <NPC> — sem espólios” e retorno direto. Botão único
  `FECHAR RESUMO E VOLTAR AO MAPA` envia `CONFIRMAR_COMBATE` uma única vez;
  quando o servidor publicar o estado sem `resolucaoCombate`/`saquePendente`
  e sem combate ativo, a tela chama `aoVoltar`.
- **Fallback sem `resolucaoCombate`** (payloads legados/testes): derivar o
  banner de `combate.desfecho/vencedor/perdedor` e usar
  `privada.saquePendente` para o painel de saque.

### 4.9 Situações de exceção

- **Controlador do NPC desconecta:** `ServidorPartida.atualizarControlesNpc`
  continua marcando `controladorDesconectado` (a decisão pendente fica
  suspensa sem avançar/rerrolar). O servidor agenda uma verificação após
  `timeoutReatribuicaoNpcMs` (novo parâmetro de `ConfiguracaoRede`, padrão
  sugerido 15 s). Se o controlador não reconectou e ainda há combate ativo:
  - escolher aleatoriamente outro jogador **conectado** elegível (≠ oponente,
    ≠ antigo controlador, ≠ morto) e chamar
    `Partida.reatribuirControleNpc(npcId, candidatos)`, que troca o
    `ControleNpc`, reatribui a `decisaoPendente` (mesmo id/descrição/opções,
    novo `jogadorId`) e registra evento público;
  - se não houver elegível (solo/automático), ativar
    `ControleNpc.automatico` (IA) mantendo rodada, danos e decisão; em seguida
    a decisão pendente é respondida pela política automática.
  - reconexão antes do timeout cancela a reatribuição (task verifica
    `controladorDesconectado`).
- **Sem outros jogadores (solo):** `garantirControladorNpcEmCombate` deixa de
  lançar `CONTROLADOR_INVALIDO`: escolhe IA automática. `ControleNpc` ganha
  `automatico` e `controladorId = "AUTOMATICO"` (sentinela que **nunca**
  passa por `validarJogador`). Na IA, cada método de abertura de janela
  verifica `controleAutomatico(participante)` e responde sem abrir
  `decisaoPendente`:
  - **declaração:** `ATIRAR` na 1.ª rodada; depois, se `canhões == 0` e
    casco restante ≤ 1 e `FUGIR` legal → `FUGIR`; senão `ATIRAR` se legal;
    senão `ABORDAR` se legal; senão a primeira ação legal;
  - **caveira/local:** escolher por tabela fixa `CASCO → TRIPULACAO →
    MASTROS → CANHOES → CARGA` (sempre o primeiro destino permitido);
  - **janelas opcionais** (Pua, Ganchos, arma especial, casco reforçado,
    habilidade): escolher `NAO_USAR`/`PASSAR` quando existir a opção;
  - **cartas de glória:** `PASSAR`.
- **Item próprio no NPC:** bloqueado no servidor
  (`ACAO_USAR_CARTA_GLORIA` → `RegraJogoException.INVENTARIO_BLOQUEADO`) e
  escondido na UI (`recursos.inventarioBloqueado`); o inventário do
  controlador permanece intacto e volta a aparecer quando o combate
  termina. O NPC não possui cartas de glória do jogador controlador.

## 5. Especificação da tela `TelaCombate`

Arquivo novo:
`plugin-mermar/src/main/java/com/dsg/nexusmod/mermar/TelaCombate.java`
(`final class extends JPanel`), modelada em `TelaAtaqueMercante` (cabeçalho
pintado, três colunas, rodapé) e nas telas de resolução recentes (ciclo de
vida e listeners).

### 5.1 Ciclo de vida e comandos

- Construtor `(Catalogo, Enviador, BarramentoRede, Runnable aoVoltar)`; o
  `Enviador` é `estado.rede()::enviarComando` (como nas telas irmãs).
- `iniciar(JsonObject estadoInicial)`: idempotente (`iniciado`), registra
  ouvinte e chama `atualizar(estadoInicial)`. **Não envia comando** ao
  abrir.
- `desativar()`: remove ouvinte.
- `aoReceber(Envelope)`:
  - `ESTADO_PARTIDA` → `atualizar(payload)`; se não houver combate ativo,
    `resolucaoCombate` nem `saquePendente` e a tela já estiver iniciada sem
    estar voltando → fecha e chama `aoVoltar` (padrão
    `TelaAtaqueMercante.concluirEVoltar`).
  - `RESULTADO_COMANDO` → feedback de `detalhe`/duplicado; em erro mantém
    a tela e mostra mensagem.
  - `ERRO` → mostra `codigo: mensagem` no rodapé, sem fechar.
- `confirmar()` do resultado: envia `{acao:"CONFIRMAR_COMBATE"}` uma única
  vez (botão desabilitado); a saída ocorre quando chegar o estado
  consolidado (ou `RESULTADO_COMANDO` aplicado, com fallback local seguro).
  Nunca envia comando de combate durante `Esc` com combate ativo.
- Envio de decisão: `{acao:"RESOLVER_DECISAO", decisaoId:<id>, opcao:<op>,
  dados:[...] }` somente quando `decisaoPendente` pertence a `meuId` e o
  tipo/etapa corresponde ao botão clicado; os valores de `opcao` são sempre
  os recebidos do servidor (inclusive `CARTA:<id>` e `PASSAR`).

### 5.2 Cabeçalho e contexto

- Placa de título: `COMBATE NAVAL - MAR DE <ZONA>` (ou `- ZONA <id>` se o
  nome não vier do tabuleiro); nome da zona derivado de `publica.posicoes`
  do agressor e `publica.tabuleiro.zonas`.
- Painel esquerdo (agressor, tint vermelho) e direito (defensor, tint azul):
  sprite (`ArtesMermar.navio` para jogador, `spriteNpc` para NPC; fallback
  vetorial), `JOGADOR: <nome>`/`CAPITÃO <nome>`, tipo do navio e
  `CANHÕES / VELAME / TRIPULAÇÃO / CASCO` a partir de
  `combate.participantes[id]`.
- Centro do cabeçalho: espadas cruzadas + `FASE DE COMBATE: <rótulo>` e
  `RODADA <n>` (`combate.fase`, `combate.rodada`).
- Banner de controle: quando `papel == CONTROLADOR_NPC`, faixa no topo
  `Você assumiu o controle do NPC <nome> neste combate`; substitui o painel
  do jogador pelo painel do NPC controlado e oculta o inventário pessoal.
- Ouro/ações do agressor/defensor não são exibidos como dados privados do
  adversário; quando o jogador é participante, pode mostrar seu próprio
  ouro/ações no rodapé (recursos privados permitidos); para o controlador de
  NPC, nenhum recurso próprio é exibido (`inventarioBloqueado`).

### 5.3 Coluna esquerda — `SUAS OPÇÕES DE COMBATE`

- Renderizada em `PainelOpcoes` (cartão escuro, lista rolável de cartões
  clicáveis, como `TelaAtaqueMercante.PainelOpcoes`), com título dinâmico:
  - `DECLARACAO`: três cartões de ação (ícone de canhão/vela/prancha),
    seleção única, botão principal `CONFIRMAR AÇÃO`.
  - `CARTA_GLORIA`/`CARTA_GLORIA_TRIPULACAO`: cartões com nome/texto da
    carta, `JOGAR CARTA` + `PASSAR`.
  - `GANCHOS`: seleção múltipla de dados do teste de Navegação do
    participante (valores/cavejas) + `USAR GANCHOS`/`NÃO USAR`.
  - `LOCAL_IMPACTO`: cinco cartões de local, com `destruído` em vermelho e
    nota de redirecionamento; `CONFIRMAR LOCAL`.
  - `ARMA_ESPECIAL`: cartões das armas elegíveis + `NÃO USAR`.
  - `PUAS`/`CASCO_REFORCADO`/`HABILIDADE`: cartões das opções recebidas
    (rótulos amigáveis para `USAR_*`/`NAO_USAR` e para locais de habilidade).
  - Sem decisão minha (aguardando): mostra “Aguardando adversário…” e o
    nome de quem decide; botões desabilitados.
- Rodapé do painel: `Modificações:` (do participante; para controlador de
  NPC, `—`) e `DADOS DE COMBATE:` (quantidade de dados de Navegação/Liderança
  do lado correspondente + modificadores).

### 5.4 Centro — cena, dados, impactos e Tripulação

- `PainelCena` pinta fundo marítimo (`pintarFundoMar` extraído/compartilhado),
  sprites dos dois navios, barras segmentadas (`Casco`, `Velame` =
  `MASTROS`, `Tripulação`, com 5 segmentos e cor vermelha/azul), e o
  conteúdo da fase:
  - **Declaração:** badges `ATIRAR`/`ABORDAR`/`FUGIR`/`?` de cada lado.
  - **Navegação/ganchos:** duas fileiras de dados usando
    `DesenhoRelatorio.desenharDado` (sucesso = caveira, falha = pips/valor),
    contagem de sucessos, soma, modificadores e destaque do vencedor; aviso
    de empate sem sucesso; janela de ganchos com dados selecionáveis.
  - **Impactos:** lista de `combate.impactos` aplicados e do
    `combate.impactoPendente`; face de localização, origem/alvo, local
    final e notas de redirecionamento/absorção/anulação; destaque em
    vermelho de locais destruídos; alerta de navio afundado.
  - **Tripulação:** título `CONFRONTO DE LIDERANÇA`, placar de tripulação,
    dados de Liderança das rodadas (`combateTripulacao.rodadas`), impactos e
    vencedor; modo evita os cartões de declaração.
- Mostra também as últimas ações da rodada (`ultimaRodada.impactosAgressor/
  Defensor`) para a legenda do rodapé (“Rodada N: …”).

### 5.5 Coluna direita — `RECOMPENSAS & CONSEQUÊNCIAS`

- `SE VITORIOSO:` bullets derivados de `Saque.Oportunidade` quando
  `saquePendente` existir (ou de `combate`/catálogo antes do saque):
  `+1 Ponto de Glória`, `Saque de Ouro: +<ouroDisponivel>`, `Espólios: <N>
  carga(s)`, `Capturar / Afundar Navio`; contra NPC pirata, `Prêmio:
  +<valor por embarcação>`; contra NPC naval, `Recompensa com a <Nação>`;
  aviso de que **afundar não gera saque** (regra 14.1) e que modificações
  não são transferidas na captura.
- `RISCO DE RECOMPENSA (BOUNTY):` usa `RecompensasPublicas.doJogador` e
  `descrever`; exibe a recompensa do jogador (ou “Nenhuma”).
- `STATUS DO DEFENSOR:` categoria/nacionalidade/nível para NPC (quando
  disponível) ou capitão/navio/glória pública para jogador.
- Estado sem `saquePendente` (ex.: afundamento ou derrota): exibe
  `Sem espólios disponíveis` e o motivo (`navio afundado`, `derrota`,
  `controle de NPC`).

### 5.6 Modo `SAQUE` (Recompensas e Saque)

- `PainelSaque` em `CardLayout` no centro (ou substituindo o centro e a
  coluna direita) com:
  - alvo (`saquePendente.alvo`, `tipoAlvo`, `porAbordagem`,
    `navioAfundado`), valores disponíveis (`ouroDisponivel`, `cargas` com
    `id`/`mercadoria`, `cartasGloria`, `rumor`, `armas`, `especialistas`,
    `podeCapturarNavio`, `navio` e `danosNavio`);
  - componentes com nomes estáveis para teste: `saqueOuroField`,
    `saqueCargasList`, `saqueCartasList`, `saqueArmasList`,
    `saqueEspecialistasList`, `saqueRumorCheck`, `saqueCapturarCheck`,
    botões `saqueAplicarButton`/`saqueTudoButton`/`saqueCapturarButton`/
    `saqueIgnorarButton`;
  - rótulos de catálogo: nome das cartas via `Catalogo.cartas()` (tipo
    `GLORIA`), nome das armas via `CartasCatalogo.rotuloArmaEspecial` ou
    `ArmasEspeciais`, mercadorias via `TokensCarga.nome`;
  - aviso de limite de carga/mão de glória e de que modificações não são
    transferidas; validação local básica (não envia seleção vazia quando o
    modo exigir escolha; o servidor continua autoritativo).
- Comando de seleção: `APLICAR_SAQUE` com `modo:"SELECAO"` e os campos
  aceitos por `Partida.lerEscolhaSaque` (`ouro`, `cargas`, `cartas`,
  `rumor`, `armas`, `especialistas`, `capturarNavio`); atalhos `TUDO`,
  `CAPTURAR`, `NENHUM`.

### 5.7 Modo `RESULTADO`

- Ativado quando `resolucaoCombate` existe (ou quando o combate encerrou sem
  resumo legado): banner e lista de consequências; `saque` aplicado é lido de
  `resolucaoCombate.saqueResultado` (ou do último `RESULTADO_COMANDO`).
- Casos de texto:
  - vencedor jogador: `VITÓRIA!`, `+1 Ponto de Glória`, saque/prêmio,
    recompensa nacional, glória/carta concedida;
  - perdedor jogador: `DERROTA`, `Capitão morto — novo capitão assumirá no
    próximo turno` (quando `capitaoMorto`/`sucessaoPendente`), sem recompensas;
  - controlador de NPC: `Você controlou <NPC> — sem espólios` (não recebe
    nada) e retorno imediato;
  - fuga dupla/bem-sucedida/empate: mensagem do `desfecho`/motivo.
- Botão `FECHAR RESUMO E VOLTAR AO MAPA` (name `confirmarCombate`) só fica
  habilitado sem `saquePendente`; caso contrário direciona para o painel de
  saque ou oferece `IGNORAR ESPÓLIO`.

### 5.8 Rodapé, teclado e acessibilidade

- `feedbackLabel` à esquerda (status da rodada, “Rolando os dados…”,
  erros do servidor); botão primário central com texto por fase
  (`CONFIRMAR AÇÃO`, `JOGAR CARTA`, `USAR GANCHOS`, `CONFIRMAR LOCAL`,
  `APLICAR SAQUE`, `FECHAR RESUMO E VOLTAR AO MAPA`); botão secundário à
  direita (`PASSAR`/`NÃO USAR`/`FUGIR` quando legal/`IGNORAR ESPÓLIO`).
- `Esc`: em resultado sem saque pendente confirma como o botão; em combate
  ativo não encerra nem envia comando (apenas feedback “Resolva a ação
  pendente para continuar”).
- Todos os componentes com `name` estável para os testes headless
  (`botaoPrincipalCombate`, `botaoSecundarioCombate`, `confirmarCombate`,
  `opcaoCombate:<opcao>`, etc.).

### 5.9 Layout, desenho e reutilização

- `setPreferredSize(1180×760)`, mínimo `980×640`, borda superior de 148 px
  para o cabeçalho pintado, três colunas com larguras aproximadas
  `348 / 420 / 320` (ou proporcional como `TelaAtaqueMercante`).
- Reutilizar `EstiloComercioPorto.preparar`, `pintarCartaoEscuro`,
  `pintarPlacaTitulo`, `BotaoPorto`, `fonte`, `fonteSans`,
  `textoCentralizado`, `textoQueCabe`; `DesenhoRelatorio` para dados e
  quebra de linha; `ArtesMermar` para sprites; `RecompensasPublicas` para
  bounty. Não é necessário copiar `ataque_naval.jpeg` para `resources`: a
  arte é referência de composição, como nas telas irmãs.
- Extrair de `TelaAtaqueMercante` (se necessário) um utilitário de pacote
  `DesenhoCombate` com `pintarFundoMar`, `desenharEspadasCruzadas` e
  `desenharDado` para não duplicar código, mantendo o desenho atual intacto.

## 6. Contrato de dados (extensões aditivas)

### 6.1 `DecisaoPendente` / `JanelaSuspensao`

- `Partida.DecisaoPendente` ganha `String tipo` e `String participante`
  (default `""`, com construtores sobrecarregados para preservar as chamadas
  atuais). `paraJson()` só acrescenta as chaves quando não vazias.
- `JanelaSuspensao` ganha os mesmos campos opcionais com construtores
  compatíveis; `decisaoPendente()` os repassa.
- Tipos usados na tela: `DECLARACAO`, `PUAS`, `GANCHOS`, `ARMA_ESPECIAL`,
  `LOCAL_IMPACTO`, `HABILIDADE`, `CASCO_REFORCADO`, `CARTA_GLORIA`,
  `CARTA_GLORIA_TRIPULACAO`; `participante` = id do participante no combate
  (jogador ou NPC), mesmo quando o responsável (`jogadorId`) é o controlador.

### 6.2 `visaoPublica.combate` (objeto `combate`, complementar a `Combate.paraJson()`)

Campos adicionais (todos derivados de `Partida`, sem alterar `Combate`):

| Campo | Conteúdo |
| --- | --- |
| `fase` | `DECLARACAO`, `CARTAS_GLORIA`, `PUAS`, `NAVEGACAO`, `GANCHOS`, `RESOLUCAO`, `EVITAR_IMPACTO`, `ARMA_ESPECIAL`, `IMPACTOS`, `POS_IMPACTOS`, `TRIPULACAO` ou `ENCERRADO` |
| `papel` | `AGRESSOR`, `DEFENSOR`, `CONTROLADOR_NPC` ou `ESPECTADOR` (por destinatário) |
| `participanteControlado` | id do NPC quando `papel == CONTROLADOR_NPC`, senão `""` |
| `participantes` | mapa por id: `tipo` (`JOGADOR`/`NPC`), `papel`, `nome`, `capitaoNome`, `nacao`, `categoriaNpc`, `navioTipo`, `navioNome` (quando houver), `canhoes`/`canhoesMax`, `velame`/`velameMax` (local `MASTROS`), `tripulacao`/`tripulacaoMax`, `casco`/`cascoMax`, `manobrabilidade`, `navegacao`, `lideranca`, `controlador`, `controladorDesconectado`, `automatico`, `acoesLegais`, `podeFugir`, `afundado`, `destruidos` (lista de locais destruídos) |
| `impactos` | lista de `ImpactoCombate.paraJson()` aplicados na rodada atual |
| `impactoPendente` | objeto (ou vazio) com `ordem`, `origem`, `alvo`, `face`, `localRolado`, `escolhaDoAlvo`, `localFinal`/`destinos` e `aguardandoEscolha` |
| `impactosPendentesRestantes` | inteiro (quantidade restante na fila) |
| `abordagemTripulacao` | `Tripulacao.paraJson()` da abordagem atual/última do combate (para o resultado após `tripulacaoCombateAtual` ser limpo) |
| `cartasGloriaJanela` | lista (somente na fase de cartas) com `participante`, `jogador`, `cartas` (id, nome, texto, efeito) — nunca cartas de outros jogadores fora da própria janela |

- `participantes` não inclui mãos, ouro, carga alheia nem mensagens privadas.
- `acoesLegais` por participante é calculado com `Combate.acoesLegaisPara` e
  `podeFugirParticipante`; para NPC usa `ControleNpc.podeFugir`.

### 6.3 Visão privada

- `recursos.resolucaoCombate`: `ResolucaoCombate.paraJson()` (ver §4.8),
  presente enquanto o jogador não confirmar; removido por
  `CONFIRMAR_COMBATE`.
- `recursos.inventarioBloqueado` (boolean) + `inventarioBloqueadoMotivo`
  (quando controlando NPC em combate ativo); os campos sensíveis listados em
  §4.1 deixam de ser enviados nesse estado.
- `visaoPrivada.saquePendente` permanece como hoje (`Saque.Oportunidade`
  JSON) e é a fonte do `PainelSaque`.
- `recursos.cartasGloria`, `recursos.armasEspeciais`, `recursos.modificacoes`
  continuam disponíveis quando não há bloqueio (e `AcoesPanel` legado segue
  funcionando).

### 6.4 Comandos e erros

- Novo comando livre `ACAO_CONFIRMAR_COMBATE = "CONFIRMAR_COMBATE"`:
  adicionar à lista de `acaoLivre` em `aplicarComando` (junto de
  `ACAO_DECLARAR_VITORIA`/`ACAO_APLICAR_SAQUE`), executar limpeza do
  `resolucaoCombate` do jogador, retornar `ResultadoComando` sem consumir
  ação, sem encerrar turno e **sem** acrescentar entrada em `eventos`
  (histórico público). Rejeitar com `COMBATE_EM_ANDAMENTO` se o combate
  ainda estiver ativo e com `SAQUE_PENDENTE` se houver saque pendente.
- Novos códigos de erro em `RegraJogoException`: `INVENTARIO_BLOQUEADO` e
  `SAQUE_PENDENTE`.
- `APLICAR_SAQUE` permanece com o contrato atual e atualiza o
  `resolucaoCombate` (`saqueAplicado`, `saqueResultado`).
- `RESOLVER_DECISAO` permanece inalterado; a tela apenas envia os valores de
  `opcoes`/`dadosSelecionaveis` recebidos.

## 7. Regras de servidor a implementar/ajustar

1. **Sorteio do controlador do NPC:** trocar a escolha determinística de
   `garantirControladorNpcEmCombate` por `aleatoriedade().sortear(elegiveis)`;
   manter compatibilidade com os fixtures neutros (o primeiro elegível
   continua sendo J2 quando `proximoInt` devolve 0).
2. **Reatribuição e IA:** adicionar `ControleNpc.automatico`/`redesignar`,
   `Partida.reatribuirControleNpc(npcId, candidatos)`, agendamento em
   `ServidorPartida` (timeout configurável em `ConfiguracaoRede`, com
   construtor retrocompatível) e a política automática descrita em §4.9.
   Nos métodos de combate que abrem `JanelaSuspensao` para participante NPC
   (`DECLARACAO`, `PUAS`, `GANCHOS`, `ARMA_ESPECIAL`, `LOCAL_IMPACTO`,
   `CASCO_REFORCADO`, `HABILIDADE`, `CARTA_GLORIA`), verificar
   `controleAutomatico(participante)` antes de abrir a janela e aplicar a
   escolha da IA diretamente na continuação, sem criar `decisaoPendente`.
3. **Janela de Cartas de Glória:** nova etapa/estado e método
   `abrirJanelaCartasGloria(momento)` executado após declarações (antes da
   navegação) e no combate de Tripulação antes da aplicação da rodada;
   alternância agressor → defensor; `PASSAR`; fecha quando ambos passam
   seguidamente; só abre com carta jogável. Para os efeitos provisórios,
   criar `aplicarEfeitoGloriaCombate` com despacho para os códigos
   aprovados em §11 (decisão J2), sem alterar `executarUsoCartaGloria` fora
   de combate.
4. **Combate de Tripulação retomável:** criar `EtapaCombate.TRIPULACAO` e
   `continuarCombateTripulacao` reutilizando `Tripulacao.calcularRodada`;
   manter o laço síncrono quando não houver janela jogável; expor a última
   `Tripulacao` no JSON do combate (§6.2) e não perder o histórico ao
   finalizar.
5. **Resumo e confirmação:** `ResolucaoCombate`, `resolucaoCombatePorJogador`,
   `recursos.resolucaoCombate`, `ACAO_CONFIRMAR_COMBATE` (§4.8, §6.3, §6.4)
   e atualização do resumo em `executarSaque`/`aplicarSaque`.
6. **Isolamento do inventário:** `controlaNpcEmCombate(jogadorId)`,
   bloqueio em `executarUsoCartaGloria`, sanitização de `recursos` e flag
   `inventarioBloqueado` (§4.1); a janela de Cartas de Glória do
   controlador não oferece a mão do jogador.
7. **Exceção de redirecionamento de arma:** corrigir `aplicarImpacto` para
   considerar local destruído antes ou durante a rodada (§4.6, decisão J6),
   com teste dedicado.
8. **Serialização pública robusta:** `visaoPublicaPara` deve continuar
   devolvendo `combate = null` quando não há combate e preencher os campos
   acima sem alterar os campos existentes; `combateTripulacao` mantém o
   contrato atual.

## 8. Mudanças por arquivo

| Arquivo | Mudança |
| --- | --- |
| `plugin-mermar/src/main/java/com/dsg/nexusmod/mermar/TelaCombate.java` (**novo**) | Tela descrita em §5: cabeçalho, painel de opções/decisões, cena/dados/impactos/Tripulação, recompensas, painel de saque, resultado e rodapé; listener de `ESTADO_PARTIDA`/`RESULTADO_COMANDO`/`ERRO`; getters de teste. |
| `.../dominio/Partida.java` | Campos/tipos de `DecisaoPendente` (§6.1); `combatePublicoJson`/`participantes`/`impactos`/`impactoPendente`/`abordagemTripulacao` e `papel` (§6.2); `ResolucaoCombate` e `CONFIRMAR_COMBATE` (§4.8/§6.3); `inventarioBloqueado` e bloqueio em `executarUsoCartaGloria` (§4.1); sorteio do controlador, reatribuição e IA (§7.2); janela de Cartas de Glória e Tripulação retomável (§7.3/§7.4); atualização do resumo em `executarSaque`/`aplicarSaque`; correção de arma (§7.7). |
| `.../dominio/JanelaSuspensao.java` | Campos opcionais `tipo`/`participante` e construtores compatíveis (§6.1). |
| `.../dominio/ControleNpc.java` | Flag/fábrica de controlador automático, troca de controlador e descrição atualizada (deixa de afirmar “sem reatribuição automática”). |
| `.../dominio/RegraJogoException.java` | Constantes `INVENTARIO_BLOQUEADO` e `SAQUE_PENDENTE`. |
| `.../rede/ServidorPartida.java` | Agendamento da reatribuição/IA quando controlador do NPC desconecta; cancelamento na reconexão; publicar estado após reatribuição. |
| `.../rede/ConfiguracaoRede.java` e `src/main/resources/mermar/rede.properties` | Novo tempo `mermar.rede.timeoutReatribuicaoNpcMs` (padrão 15 s), com construtor retrocompatível. |
| `.../MermarTelaController.java` | Campo `telaCombate`; detecção de combate ativo/resolução/saque em `atualizarVisaoPartida`; `abrirTelaCombate(payload)`; inclusão em `voltarAoTabuleiro`, `fecharTelasDedicadas`, `onInit`/`onChange` e nas trocas de tela; getter `telaCombate()`. |
| `.../AcoesPanel.java` | Ler `emCombate`/`inventarioBloqueado`; desabilitar `usarGloriaButton` quando o inventário estiver bloqueado; manter a via legada de decisão e saque funcional (fallback e testes). |
| `.../TelaAtaqueMercante.java` | Somente extração opcional de helpers de pintura para `DesenhoCombate` (sem alterar comportamento) e inclusão do fechamento da tela se o controller abrir o combate. |
| `.../ArtesMermar.java` | Nenhuma arte nova obrigatória; reutilizar `navio`, `spriteNpc`, `retratoCapitao`, `tokenCarga`, `tokenModificacao`, `tokenArmaEspecial`; opcional: carga de `ataque_naval.jpeg` apenas se for decidido usar como decoração. |
| `plugin-mermar/README.md` | Descrever a **Tela de Combate**, o fluxo de abertura por rastreamento, saque/resultado e a confirmação; atualizar contagem de testes citada (hoje 656) e a lista de “fora do escopo” (bots/combate simplificado) conforme decisões de §11. |

## 9. Testes (focados na mudança)

1. **Domínio (`CombateNavalTest`, `CombateRegrasTest`, `Partida`):**
   - `combate` público com `fase`, `papel` por destinatário, `participantes`
     (atributos atuais depois de dano), `acoesLegais`, `impactoPendente` e
     `impactos`; NPC controlado aparece com `controlador` e
     `controladorDesconectado`; `combateTripulacao`/`abordagemTripulacao`
     preservados no resultado.
   - Sorteio do controlador NPC (usar `AleatoriedadeInversa`/neutra);
     elegibilidade exclui oponente/morto/controlador antigo.
   - `reatribuirControleNpc`: troca o responsável da decisão pendente sem
     rerrolar nem alterar danos; antigo controlador é rejeitado; novo
     controlador recebe o mesmo `decisaoId`; sem candidatos ativa IA.
   - IA: partida solo (apenas um jogador) com NPC não lança
     `CONTROLADOR_INVALIDO`; declara `ATIRAR` na 1.ª rodada; foge com canhões
     zero e casco quase destruído; escolhe local pela tabela fixa; janelas
     opcionais escolhem `NAO_USAR`; combate termina sem decisão humana.
   - Janela de Cartas de Glória: com carta jogável (catálogo de teste),
     abre `COMBATE_GLORIA_`, passa alternando e fecha após dois `PASSAR`;
     sem cartas jogáveis não abre e o fluxo atual permanece (inclui
     `ConsistenciaRedeFase14Test`); efeito provisório aprovado consome a
     carta e repete os dados corretos; reconexão mantém a janela.
   - Tripulação: caminho sem cartas continua síncrono; com janela, a rodada
     só é aplicada depois do `PASSAR` dos dois lados; `desfecho`/histórico
     expostos.
   - Isolamento: controlador de NPC tentando `USAR_CARTA_GLORIA` recebe
     `INVENTARIO_BLOQUEADO`; sua mão/armas/ouro permanecem iguais e
     `recursos` vem sem os campos sensíveis; após o combate são restaurados.
   - `ResolucaoCombate`: criada para vencedor/perdedor/controlador com
     campos corretos (inclui prêmio pirata, recompensa nacional, captura,
     morte/sucessão); `CONFIRMAR_COMBATE` remove a resolução sem consumir
     ação e sem entrar em `eventos`; com saque pendente retorna
     `SAQUE_PENDENTE`; `APLICAR_SAQUE` atualiza `saqueAplicado`/
     `saqueResultado`.
   - Arma especial em local destruído antes da rodada não transfere ao
     casco (novo teste) e continua anulando conforme a exceção.
2. **Tela (`TelaCombateTest`, headless, modelada em
   `TelaAtaqueMercanteTest`/`TelaResolucaoMissaoTest`):**
   - `iniciar` com payload de combate não envia comando; cabeçalho mostra
     título/zona, capitães, navios e stats; `paint` não lança exceção.
   - Declaração: rodada 1 só habilita `ATIRAR`; `Abordar` bloqueado com
     tripulação zero; mastros destruídos bloqueiam `ABORDAR`/`FUGIR`;
     seleção envia `RESOLVER_DECISAO` com `decisaoId`/`opcao` exatos.
   - Lado que espera: `Aguardando adversário...`, botões desabilitados,
     sem envio.
   - Controlador de NPC: banner de controle, painel do NPC, ausência de
     cartas/ouro/armas próprios; `JOGAR CARTA` não oferta mão própria.
   - Navegação: dados/resultados, modificadores, vencedor, empate sem
     sucesso; ganchos enviam `dados` selecionados.
   - Impactos: `impactoPendente` destaca alvo; locais destruídos em
     vermelho; escolha envia `LOCAL_IMPACTO`; lista de `impactos` aplicados
     e notas de redirecionamento.
   - Tripulação: modo `CONFRONTO DE LIDERANÇA`, tripulação e rodadas;
     janela de cartas de glória de tripulação.
   - Saque: painel só aparece com `saquePendente`; envia `SELECAO`, `TUDO`,
     `CAPTURAR` e `NENHUM`; aviso de modificações não transferidas; resumo
     após `RESULTADO_COMANDO`.
   - Resultado: vitória/derrota/fuga/controlador; `FECHAR RESUMO` envia
     `CONFIRMAR_COMBATE` uma vez, fecha e chama `aoVoltar` quando o estado
     consolidado chega; `Esc` não fecha combate ativo; `ERRO` aparece no
     feedback.
   - Testes de getters/names conforme §5.9.
3. **Controller (`MermarTelaControllerTest`):**
   - `ESTADO_PARTIDA` com `combate` ativo abre `TelaCombate` no lugar do
     `TabuleiroPanel` para agressor/defensor/controlador; espectador não
     abre; `telaCombate()` retorna a instância; atualizações sucessivas não
     duplicam a tela.
   - Combate encerra sem resolução/saque → volta ao mapa; `voltarAoTabuleiro`
     e `fecharTelasDedicadas` removem a tela; reabrir o plugin com estado
     cacheado de combate ativo reabre a tela.
   - Decisão `COMBATE_*` não abre `TelaAtaqueMercante`.
4. **Rede (`ConsistenciaRedeFase14Test`/novos casos):**
   - Reconexão do controlador durante decisão de combate mantém a tela e
     não duplica; timeout de reatribuição (configuração curta em teste)
     reatribui a decisão para outro jogador conectado; sem elegível ativa
     IA.
   - `CONFIRMAR_COMBATE` e `APLICAR_SAQUE` seguem o mesmo contrato de
     visão privada/sequência.
5. **Regressão:** `mvn -pl plugin-mermar test` (suite atual verde; inclui
   `CombateNavalTest`, `CombateRegrasTest`, `ConsistenciaRedeFase14Test`,
   `TelaAtaqueMercanteTest`, `AcoesPanelTest`).

## 10. Verificação e commit local

1. `mvn -pl plugin-mermar test` — todos os testes verdes.
2. (Opcional) `mvn -pl plugin-mermar -am clean package -DskipTests`.
3. Commit **local** (nunca `git push`, convenção do plugin), por exemplo:
   `feat(plugin-mermar): tela Executar Combate (naval e de tripulação) — ação, cartas, impactos, saque e resultado`
   com trailer
   `Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>`.
4. Atualizar `plugin-mermar/README.md` (telas/fluxos, contagem de testes e
   eventuais decisões de escopo).

## 11. Decisões em aberto (confirmar antes de codificar)

1. **J1 — Rastrear × declarar ataque:** manter o comportamento atual
   (rastreio bem-sucedido contra jogador/NPC abre o combate automaticamente)
   ou inserir uma confirmação “atacar / deixar passar” antes de abrir o
   combate? O plano assume **manter** para não quebrar
   `rastreioBemSucedidoContraJogadorAbreCombate...` e o fluxo de rede.
2. **J2 — Efeitos das Cartas de Glória de combate:** as cartas de combate do
   catálogo são placeholder e nenhum efeito de combate está implementado.
   Decidir se esta entrega implementa apenas a **infraestrutura** da janela
   (abre só com carta jogável; hoje nenhuma) ou também efeitos provisórios
   de `RERROLAR_NAVEGACAO`, `RERROLAR_CANHAO`,
   `RERROLAR_COMBATE_DE_TRIPULACAO`, `EVITAR_ABORDAGEM`, `TIRO_FROUXO`,
   `RAJADA_DE_VENTO` conforme o texto provisório do catálogo. O plano
   recomenda entregar a infraestrutura + `RERROLAR_NAVEGACAO` e
   `RERROLAR_COMBATE_DE_TRIPULACAO` como primeiro lote confirmado.
3. **J3 — Saque após afundamento:** o UC pede “Recompensas e Saque” também
   ao afundar, mas a regra 14.1 existente proíbe saque quando o navio
   afunda. O plano mantém a regra (mostra “Sem espólios por afundamento”) ou
   deve alterar a regra? Recomenda-se manter.
4. **J4 — Fuga sem sucessos de ambos:** confirmar se a fuga deve vencer
   quando o Fugitivo escolheu `FUGIR` e ambos tiraram 0 sucessos (texto do
   UC) ou manter a exigência de vencedor na disputa (`fugaBemSucedida` só
   com vencedor) como hoje. O plano não altera a regra sem confirmação.
5. **J5 — Controlador do NPC:** confirmar o sorteio aleatório entre todos os
   elegíveis (incluindo ou excluindo o anfitrião?) e o tempo de
   reatribuição (`timeoutReatribuicaoNpcMs`, sugestão 15 s). Confirmar a
   tabela fixa da IA para caveiras (`CASCO → TRIPULACAO → MASTROS →
   CANHOES → CARGA`) e a regra de “sem canhões e casco ≤ 1 → FUGIR”.
6. **J6 — Exceção das armas de corrente/estilhaços:** corrigir o
   redirecionamento ao casco quando o local já estava destruído antes da
   rodada (recomendado pelo texto do UC) ou preservar a implementação atual
   (só na mesma rodada)? O plano inclui a correção com teste.
7. **J7 — Visão/isolamento do controlador de NPC:** redigir os campos
   sensíveis de `recursos` no próprio servidor (recomendado) ou apenas
   escondê-los na tela e rejeitar `USAR_CARTA_GLORIA`? O plano assume o
   bloqueio no servidor + UI.
8. **J8 — Confirmação do resumo:** criar o comando livre
   `CONFIRMAR_COMBATE` (recomendado, permite reconexão e limpa o resumo) ou
   apenas fechar a tela localmente sem comando? O plano assume o comando.
9. **J9 — Tripulação por rodada:** manter o combate de Tripulação síncrono
   quando não há Cartas de Glória jogáveis (preserva testes e desempenho) ou
   pausar a cada rodada para confirmação do jogador? O plano assume síncrono
   sem cartas e suspenso quando houver janela.
10. **J10 — Espectadores:** manter espectadores no mapa (recomendado) ou abrir
    a tela em modo somente leitura para todos os jogadores? O plano assume
    apenas agressor/defensor/controlador.

## 12. Critérios de conclusão da implementação (obrigatório)

A implementação deste plano **não** está concluída enquanto os dois itens
abaixo não forem cumpridos:

1. **Testes passando:** executar `mvn -pl plugin-mermar test` (ou
   `mvn -pl plugin-mermar -am clean test` em clone limpo) e obter a suíte
   inteira verde — incluindo os novos testes de domínio, tela, controller e
   rede descritos em §9, sem regressão dos testes existentes.
2. **Commit local:** criar o commit **local** no Git com código, testes e
   documentação (`plugin-mermar/README.md`) juntos, usando a mensagem
   sugerida em §10 e o trailer
   `Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>`.
   É proibido `git push` (convenção do repositório: apenas commits locais).

Ao final, reportar: o que foi implementado, os comandos de teste executados e
o resultado, o hash do commit local e o que ficou pendente/bloqueado
(decisões de §11).
