# Sessão 07 — Rede, UI e validação

> **Plano mestre:** [plano-implementacao-pendencias.md](../plano-implementacao-pendencias.md)
> · **Índice das sessões:** [README.md](README.md)

## Objetivo

Fechar o produto: remover o perfil provisório quando os catálogos confirmados
estiverem prontos, concluir as pendências de sala/rede, a UI guiada e a
validação manual em dois dispositivos.

## Escopo

- **IM-03** — remover perfil provisório (`P01..P16`, 2/2/2/2).
- **IM-28** — descoberta automática de sala.
- **IM-29** — perda definitiva do anfitrião (migração).
- **IM-30** — abandono permanente de jogador.
- **IM-31** — persistência de sessão em disco.
- **IM-32** — UI: seleção guiada de alvos/armas/especialistas/saque.
- **IM-26 (UI)** — expor seleção item a item de saque no `AcoesPanel`.
- **IM-33** — validação manual em dois dispositivos físicos.
- **CM-14 (revisão final)** — checklist de direitos antes da distribuição.
- Atualização de `README.md`/relatórios de validação.

## Fora do escopo

- Implementação de regras de jogo (sessões 02–06).
- Novos catálogos oficiais que ainda não existam.

## Pré-requisitos e bloqueios

- **S00:** DR-03 (quantidade de jogadores) e decisões de produto para IM-28..
  IM-31; CM-14.
- **S02..S06:** catálogos e regras implementados para remover o perfil provisório
  e validar a partida completa.
- **S08 (recomendado antes desta sessão):** sala de rede local em menu e tela
  separados; a UI guiada e a validação final devem considerar a nova tela.
- **IM-33:** duas máquinas físicas na mesma rede local (validação externa).

## Planos detalhados

### IM-03 — Remover perfil provisório

- **Fonte:** relatório §04/§14 e atualização pós-fase 14.
- **Estado:** `Catalogo.carregarProvisorio()` atribui `P01..P16` e 2/2/2/2 aos
  capitães placeholder; catálogo oficial continua `conteudoCompleto()==false`.
- **Plano:** substituir gradativamente por `Catalogo.carregar()` quando CM-01 e
  CM-02 estiverem confirmados; usar perfil provisório apenas em
  `JogabilidadePlaceholderRedeTest`; atualizar UI/README.
- **Aceite:** partida padrão usa catálogo confirmado; perfil provisório não é
  usado silenciosamente.

### IM-28 — Descoberta automática de sala

- **Fonte:** relatório §03.
- **Estado:** conexão por endereço/porta; descoberta automática não decidida.
- **Decisão necessária:** método/tecnologia de descoberta (ou manter manual).
- **Plano:** se aprovada, definir protocolo na rede local e testes com
  `ServerSocket`/`Socket`; manter conexão manual como fallback documentado.

### IM-29 — Perda definitiva do anfitrião

- **Fonte:** relatório §03/§14.
- **Estado:** servidor é o anfitrião; clientes detectam desconexão e não
  reconectam; sem migração/persistência.
- **Decisão necessária:** política de migração/recuperação.
- **Plano:** após decisão, implementar eleição/migração ou declarar limitação
  definitiva; cobrir `ConsistenciaRedeFase14Test`.

### IM-30 — Abandono permanente de jogador

- **Fonte:** relatório §03/§14.
- **Estado:** após início, jogador permanece como desconectado; turnos/decisões
  aguardam; mesma identidade/token retoma; abandono permanente não decidido.
- **Decisão necessária:** expulsão, substituição ou encerramento.
- **Plano:** após decisão, implementar e testar; até lá, documentar limitação.

### IM-31 — Persistência de sessão em disco

- **Fonte:** relatório §03/§14.
- **Estado:** reconexão preserva identidade/token/sequências na mesma instância;
  reiniciar perde a sessão.
- **Decisão necessária:** necessidade/tecnologia de armazenamento.
- **Plano:** se aprovada, serializar estado canônico e decisões pendentes sem
  segredos alheios; testes de retomada após reinício.

### IM-32 — UI: seleção guiada

- **Fonte:** relatório §14.
- **Estado:** `AcoesPanel` cobre abas Turno/Porto/Decisão/Saque; seleção item a
  item de saque apenas no domínio; seleção guiada de alvos/armas/especialistas
  pendente.
- **Plano:** ampliar `AcoesPanel`/`MermarTelaController` para seleção de alvos,
  armas e especialistas, reutilizando decisões pendentes da visão privada;
  cobrir com `AcoesPanelTest` e teste de rede.
- **Também:** expor a seleção item a item de saque (IM-26) conectada ao domínio
  da sessão 06.

### IM-33 — Validação manual em dois dispositivos físicos

- **Fonte:** relatório §14.
- **Estado:** testes com sockets reais passaram; não houve segundo dispositivo
  físico.
- **Plano:** preparar checklist de partida completa (sala → preparação →
  rodadas → combate/evento → vitória), executar em duas máquinas na mesma rede e
  anexar evidência ao relatório de validação; registrar limitações reais.
- **Aceite:** checklist assinado/evidência anexada e limitações registradas no
  [relatório de validação](../relatorio-validacao-fase-14.md) ou novo relatório.

### CM-14 — Revisão final de direitos

- **Plano:** revisar o checklist de direitos (S00), conferir `README.md` e
  inspecionar o JAR (`jar tf`) para garantir que só há conteúdo autorizado ou
  próprio; nenhum PDF/ilustração embutido.
- **Aceite:** checklist atualizado e anexado; JAR inspecionado.

## Registro de execução (21/12/2026)

Executada em 21/12/2026 conforme o protocolo. A Sessão 08 (sala em menu/tela
separados) não foi executada nesta rodada — é recomendação, não pré-requisito
bloqueante —, então a UI guiada foi integrada à tela `mermar.jogo` existente.

### IM-03 — perfil provisório removido do fluxo padrão

- `MermarPlugin.start()`, `MermarEstadoJogo.obter()` e o construtor padrão de
  `MermarTelaController` passaram a usar `Catalogo.carregar()`; o plugin não
  aplica `Catalogo.carregarProvisorio()` silenciosamente.
- O perfil provisório permanece como recurso explícito para testes
  (`Catalogo.carregarProvisorio()` em `JogabilidadePlaceholderRedeTest` e no
  teste do próprio catálogo), sem afirmar valores oficiais.
- **Bloqueio de conteúdo preservado:** CM-01/CM-02 ainda não confirmados; os
  343 itens e o mapa continuam marcados como placeholder e
  `conteudoCompleto() == false`.

### IM-28..IM-31 — decisões de produto pendentes (limitações documentadas)

- **IM-28 (descoberta automática):** não decidida; conexão manual por
  endereço/porta permanece como único fluxo.
- **IM-29 (perda do anfitrião):** sem migração/eleição; o cliente detecta a
  desconexão e não reconecta (limitação definitiva registrada na documentação e
  coberta por `ConsistenciaRedeFase14Test.perdaDoAnfitriaoEncerraConexaoSemMigracaoNemReconexao`).
- **IM-30 (abandono permanente):** sem expulsão/substituição/encerramento; o
  assento permanece desconectado, a decisão pendente aguarda e a mesma
  identidade/token retoma (limitação coberta por
  `ConsistenciaRedeFase14Test.abandonoMantemAssentoEDecisaoAguardandoEAceitaRetornoComIdentidade`).
- **IM-31 (persistência em disco):** não decidida nem implementada; reiniciar a
  aplicação perde identidade/token/sequências da sessão em memória.
- Nenhuma regra nova foi inventada para esses itens; o comportamento atual foi
  revalidado na suíte completa.

### IM-32 e IM-26 (UI) — seleção guiada e saque item a item

- **`AcoesPanel`** agora recebe o catálogo do `MermarEstadoJogo` e oferece:
  - **Alvos:** lista guiada da visão pública com jogadores no mar da zona
    atual, NPCs da zona e ficha de mercador local (`MERCADOR-<zona>`), além da
    opção sem alvo;
  - **Armas especiais:** combo com as cartas `ARMA_ESPECIAL` do catálogo na
    compra e com as armas possuídas (`recursos.armasEspeciais`) na venda;
  - **Especialistas:** combo filtrado pelo porto atual da ação de porto
    (`privada.porto.porto`), exibindo nome e placeholder;
  - **Decisões pendentes:** o painel de Decisão também lê
    `visaoPrivada.decisaoPendente` quando o payload só traz a decisão na visão
    privada;
  - **Saque:** além de `TUDO`/`CAPTURAR`/`NENHUM`, a aba envia
    `APLICAR_SAQUE` com `modo=SELECAO` e os campos escolhidos (`ouro`,
    `cargas`, `cartas`, `rumor`, `armas`, `especialistas`,
    `capturarNavio`), com listas de seleção múltipla e validação local mínima.
- **`MermarTelaController`** injeta `estado.catalogo()` no `AcoesPanel` e mantém
  o encaminhamento de `ESTADO_PARTIDA`/`RESULTADO_COMANDO` para o painel.
- **Testes:** `AcoesPanelTest` cobre alvos (jogador/NPC/mercador), armas
  (catálogo/possuídas), especialistas por porto, decisão na visão privada e
  seleção item a item do saque; `ConsistenciaRedeFase14Test` cobre seleção
  item a item pela rede (já existente) e um novo caso que confirma, pela rede
  autorizada, os dados públicos/privados usados na seleção guiada (posições,
  NPC na zona, ficha de mercador e armas possuídas).

### IM-33 e CM-14 — validação física e revisão final

- **IM-33:** checklist de partida completa em dois dispositivos preparado no
  [relatório de validação](../relatorio-validacao-fase-14.md#8-sessão-07--rede-ui-e-validação);
  execução física continua **bloqueada** por ausência de segundo dispositivo
  na mesma rede local. Os testes de sockets reais em loopback permanecem
  verdes.
- **CM-14 (revisão final):** JAR reconstruído e inspecionado
  (`jar tf`, 218 entradas): somente classes, os cinco XMLs de catálogo
  placeholder, `mermar/rede.properties`, `plugin.properties` e `META-INF/`;
  nenhum PDF/imagem/texto oficial protegido. `find` confirmou ausência de
  `*.pdf` no repositório. A **autorização por família** segue pendente de
  decisão externa de direitos e permanece bloqueada.
- `README.md` do plugin, `relatorio-pendencias-conteudo.md` e
  `relatorio-validacao-fase-14.md` atualizados com o novo estado.

### Testes e arquivos

- `AcoesPanelTest`: 4 casos novos (seleção guiada de alvos, armas/especialistas
  pelo catálogo/porto, decisão na visão privada e seleção item a item do
  saque).
- `ConsistenciaRedeFase14Test`: 1 caso novo (`visaoAutorizadaDaRedeForneceAlvosEArmasParaSelecaoGuiada`).
- `JogabilidadePlaceholderRedeTest`: usa explicitamente
  `Catalogo.carregarProvisorio()`.
- `MermarPlugin`, `MermarEstadoJogo`, `MermarTelaController`, `Catalogo`
  (Javadoc), `AcoesPanel` e testes ajustados.
- `mvn -pl plugin-mermar test`: **293 testes verdes** (288 anteriores + 5).
- `mvn clean install`: **BUILD SUCCESS** nos 9 módulos; JAR inspecionado.

## Critérios de pronto da sessão

- [x] IM-03: partida padrão usa `Catalogo.carregar()` e não há perfil provisório
      silencioso (permanece apenas como recurso explícito de teste).
- [x] IM-28..IM-31 concluídos conforme decisões ou formalmente documentados
      como limitação (decisões de produto ainda pendentes; comportamento atual
      coberto por testes e documentado).
- [x] IM-32 e IM-26(UI) funcionando com testes de UI/rede.
- [x] IM-33 executado com evidência anexada (ou bloqueio externo registrado) —
      checklist preparado e bloqueio físico registrado no relatório.
- [x] README e relatórios atualizados; CM-14 revisado (autorização por família
      continua pendente de decisão externa).
- [x] `mvn -pl plugin-mermar test` e build completo verdes (293 testes;
      `mvn clean install` com BUILD SUCCESS).

## Encerramento da sessão (obrigatório)

1. **Testar:** `mvn -pl plugin-mermar test` e `mvn clean install` para validação
   completa/empacotamento.
2. **Revisar:** `git status` e `git diff`; sem artefatos de build/logs/banco.
3. **Commit local:** adicionar os arquivos da sessão e criar commit local
   (`feat(plugin-mermar): ...` ou `docs(plugin-mermar): ...`). Nunca executar
   `git push`.
4. **Registrar bloqueios:** anotar no relatório o que dependeu de ambiente
   externo ou decisão de produto.
