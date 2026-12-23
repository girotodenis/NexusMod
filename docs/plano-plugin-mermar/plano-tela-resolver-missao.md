# Plano — UC-09 Resolver Missão (Cumprir Contrato Ativo) — plugin-mermar

> **Natureza:** plano de implementação. Nada foi alterado no código.
> **Referência visual:** [`arte/resolver_missao.jpeg`](arte/resolver_missao.jpeg).
> **Plano irmão:** [plano-tela-resolver-rumor.md](plano-tela-resolver-rumor.md)
> (mesmo padrão de tela, mesmo tratamento de gating e de desfecho).
> **Escopo:** plugin `plugin-mermar` (Swing + Java2D; servidor autoritativo;
> cliente recebe `ESTADO_PARTIDA`/`RESULTADO_COMANDO` pelo `BarramentoRede`).
> **Regra de conclusão (obrigatória):** a implementação só é considerada
> finalizada quando **todos os testes passarem** (`mvn -pl plugin-mermar test`)
> e for criado o **commit local** (nunca `git push`). Ver §11.

## 1. Objetivo

Criar o fluxo **Resolver Missão (Cumprir Contrato Ativo)**: validar a missão
ativa no Tabuleiro do Jogador, executar o teste de perícia exigido, abrir o
relatório **Resolução de Missão** (carta ativa · teste de perícia · veredito)
e aplicar o desfecho (conclusão com recompensas ou falha sem recompensas),
voltando ao mapa pelo botão **Reivindicar Recompensas & Voltar ao Mapa**.

Escopo funcional (UC-09):

- **Ator:** jogador no turno ativo, no local exigido pela missão.
- **Pré-condições:** missão ativa face para cima no Tabuleiro do Jogador;
  embarcação no porto/zona indicado em *Requisito / Lugar*; sessão/ação
  válida no turno (Aportar ou Rastrear, conforme a carta).
- **Pós-condições:** sucesso → recompensas creditadas, carta removida do
  Tabuleiro do Jogador (salvo exceção da carta), retorno ao mapa; falha →
  sem recompensas, carta mantida ativa (salvo efeito contrário da carta),
  nova tentativa conforme restrição de turno/porto.

## 2. Estado atual do código (o que já existe e será reutilizado)

### 2.1 Domínio — conclusão de missão (já implementado; regras não mudam)

| Forma de conclusão (`TipoConclusaoMissao`) | Onde acontece hoje | Comando / gatilho |
| --- | --- | --- |
| `ACAO_PORTO` | `Partida.concluirMissaoPorto` (efeitos `INTIMIDAR_ESTALEIRO` via `concluirIntimidarEstaleiro`, `CARGA_PRECIOSA`, `POSTOS_COMERCIAIS_HOLANDESES` via `POSTOS` + `CONCLUIR`) | `{acao:"PORTO", atividade:"MISSAO", operacao:"CONCLUIR", missao:"<id>"}` |
| `TRANSPORTE_ENTRE_PORTOS` | `concluirMissaoPorto` (exige `local-conclusao`; `CARGA_PRECIOSA` aceita porto francês) | idem |
| `SEQUENCIA_DE_TESTES` | `concluirMissaoPorto` → `concluirSequenciaTestes` (Rastrear + Influência; falha → `falharMissao` descarta) | idem |
| `PROGRESSO_EM_PORTOS` | `executarProgressoMissao` (`POSTOS`, 4 postos) + `concluirMissaoPorto` | `{... operacao:"PROGRESSO" ...}` / `CONCLUIR` |
| `RASTREAR_NO_MAR` | `executarRastrear` (conclusão automática na `conclusao-zona`; `SIGA_O_CAMINHO` por alvo pirata) | `{acao:"RASTREAR"}` |
| `ATAQUE_MERCANTE` | `executarAtaqueMercante` | ataque mercante |
| `VENDA` | `executarVenda` (`O_PERITO`, `CONTRATADOR_DE_NAVIO`) | venda no porto |
| `DERROTAR_EMBARCACAO`, `DERROTAR_PIRATA`, `COMBATE_TRIPULACAO` | combates (parcialmente implementados; `mensagemConclusaoForaDoPorto` descreve as lacunas) | combate |

Recompensas e estado (já existentes):

- `aplicarConclusaoMissao(missao, jogadorId, ouroRecebido)` → credita ouro,
  `missao.concluir()` (sai do slot ativo), `sincronizarMissoes()`,
  `concederGloriaPublica(jogadorId, MotivoGloria.MISSAO_CONCLUIDA)` (+1 ponto
  de glória + carta de glória se o baralho permitir; pode abrir
  `DESCARTE_GLORIA_*` quando a mão excede o limite 4).
- `preencherConclusaoMissao` → `missao`, `missaoConcluida`, `ouroRecebido`,
  `gloriaGanha`, `ouro`.
- Extras por caminho: `cargasRecebidas`, `rumor`, `recompensaNacao`, `postos`,
  `beneficio`, `foraDoPorto`, `teste`, `testeRastrear`, `testeInfluencia`.
- Falha de teste: `falharMissao` → `missao.descartar()` + limpa estado;
  `reivindicarMissaoPorto` em falha mantém a missão `DISPONIVEL`
  (`missaoMantidaDisponivel`) e bloqueia nova tentativa no mesmo turno
  (`MISSAO_TENTATIVA_MESMO_TURNO`).
- Reivindicação (`REIVINDICAR`) já tem tela própria:
  `TelaRelatorioMissao` + `MermarTelaController.abrirTelaRelatorioMissao`.
- `recursos.missao` (visão privada) = `Missao.paraJson()`: `id`, `nome`,
  `texto`, `status`, `porto`, `localConclusao`, `conclusao`,
  `requisitoPericia`, `recompensaOuro`, `dadosProvisorios`, `motivoPlaceholder`.
- Público: `visaoPublica.acoesRestantes`, `jogadorAtivo`, `missoes` (status
  público), `posicoes`, `gloriaCausas` (`RegistroGloria.cartaConcedida`).
- Porto privado: `visaoPrivada.porto.atividadesUtilizadas` (inclui `MISSAO`).
- `RecompensasPublicas.rotuloNacao` já traduz `ESPANHA`/`INGLATERRA`/`FRANCA`/`HOLANDESA`.

### 2.2 Lacunas identificadas

1. **Sem opção "Resolver Missão"**: `MenuAcoesFlutuante` só oferece
   `REIVINDICAR MISSÃO` (`ACOES_PORTO`, linha ~302), que lista missões
   **disponíveis** no porto; não há item para a **missão ativa** (`CONCLUIR`)
   nem entrada correspondente no submenu `RASTREAR` (para `RASTREAR_NO_MAR`).
2. **Sem tela de conclusão**: `TelaRelatorioMissao` só processa
   `operacao == "REIVINDICAR"` (linha ~445). Resultados de `CONCLUIR` e de
   conclusões automáticas só viram texto de feedback/mensagens privadas.
   O combo legado `REIVINDICAR | CONCLUIR` em `AcoesPanel` e
   `PainelAcaoPortoModal` envia `CONCLUIR` sem tela.
3. **Dados insuficientes no resultado** para o relatório: não há campo
   `cartaGloriaConcedida`; `recompensaNacao` não é preenchido de forma unificada
   (só em `CARGA_PRECIOSA` opção B e `INTIMIDAR_ESTALEIRO`); não há
   `missaoRemovidaDoTabuleiro`/`missaoMantida`; não há cópia da carta resolvida
   no `extra` (o `recursos.missao` desaparece quando a missão sai do slot);
   `testeRastrear`/`testeInfluencia` não têm campo unificado.
4. **Sem estado de relatório persistido** equivalente a `ResolucaoRumor`
   (`resolucaoRumorPorJogador`): reconexão não reabre o relatório de conclusão.
5. **Sem arte de carta de missão exposta** por `ArtesMermar`
   (`mermar/arte/cartas_missao.jpeg` existe no recurso, mas sem carga).
6. **Divergência UC-09 × domínio** sobre falha da conclusão (detalhada em §4.3
   e §10).

### 2.3 Reaproveitamento

- `TelaRelatorioMissao` (mesmo layout de 3 colunas, mapa ao fundo,
  `EstiloComercioPorto`, `BarramentoRede`, botão único, Esc).
- `EstiloComercioPorto` (madeira, placas, pergaminho/escuro, moeda, âncora,
  `BotaoPorto`).
- `MermarTelaController`: padronagem de tela dedicada (`telaComercio`,
  `telaAtaque`, `telaRelatorio`, `telaRecrutamento`, `voltarAoTabuleiro`,
  `fecharTelasDedicadas`).
- `TabuleiroPanel.atualizarVisaoPublica(visaoPublica, jogadorId, nomes,
  atividadesPortoUtilizadas, visaoPrivada)` — já recebe a visão privada; basta
  ler `recursos.missao` (como `lerTripulacao`).
- `EstiloComercioPorto` + `TelaRelatorioMissao`: extrair os helpers de desenho
  de dados (`desenharDado`, `desenharPips`, `desenharCaveira`) e
  `quebrarTexto` para um utilitário de pacote (ver §5.5).

## 3. Referência visual (`arte/resolver_missao.jpeg`)

- **Topo:** placa `RESOLVER MISSÃO - PORTO DE PORT ROYAL` + cartão
  `CAPITÃO EDWARD TAYLOR / Galeão "Sea Rover"`; à direita
  `OURO DISPONÍVEL: 1.450` e `AÇÕES RESTANTES: 1/3`.
- **Painel central** `RESOLUÇÃO DE MISSÃO: CUMPRINDO O CONTRATO`, 3 colunas:
  1. `CARTA DE MISSÃO ATIVA`: título, ilustração, `REQUISITO: Ir a Port Royal
     & Testar Influência`, `OBJETIVO: ...`, `RECOMPENSA SE CONCLUÍDA: • +8
     Ouro • +1 Ponto de Glória • 1 Carta de Glória • +1 Reputação com a
     Inglaterra`, selo `MISSÃO ATIVA`.
  2. `TESTE DE PERÍCIA: INFLUÊNCIA`: dados com rótulos `SUCESSO`/`FALHA`,
     `Resultado: 2 Sucessos de 4 dados rolados.`,
     `Dificuldade: Necessitava de pelo menos 1 Sucesso.`, rodapé
     `Teste superado com êxito!`.
  3. `VEREDITO: MISSÃO CONCLUÍDA!`: banner `>>> MISSÃO CONCLUÍDA! <<<`, ícones
     (Ponto de Glória, +8 Ouro, Carta de Glória) e lista:
     `Missão cumprida com sucesso!`, `+8 Ouro adicionados ao baú!`,
     `+1 Ponto de Glória conquistado!`, `Ganhou 1 Carta de Glória (Sacada do
     Deck)`, `+1 Reputação com a Marinha Britânica`, `Carta de Missão removida
     do Tabuleiro do Jogador`.
- **Rodapé:** `REIVINDICAR RECOMPENSAS & VOLTAR AO MAPA`.

## 4. Fluxo UC-09

### 4.1 Pré-condições, gating e menu

**Onde a opção aparece:** submenu `PORTO` do `MenuAcoesFlutuante`
(`RESOLVER MISSÃO`) e submenu `RASTREAR` (`RESOLVER MISSÃO — RASTREAR`) quando
a missão ativa exige essa ação. Também no painel **Missão Ativa**
(`CartasJogadorPanel`, aba `Missão`): botão **Resolver Missão** (opcional,
recomendado para descoberta; ver §10).

Condições (calculadas em `TabuleiroPanel.construirContextoMenu` a partir de
`recursos.missao`, da posição e de `atividadesPortoUtilizadas`):

| # | Condição | Dado |
| --- | --- | --- |
| C1 | Existe missão ativa do jogador (`recursos.missao != null`) | visão privada |
| C2 | `missao.conclusao` pertence ao porto (`ACAO_PORTO`, `TRANSPORTE_ENTRE_PORTOS`, `SEQUENCIA_DE_TESTES`, `PROGRESSO_EM_PORTOS`) — ou `RASTREAR_NO_MAR` para o submenu Rastrear | `recursos.missao.conclusao` |
| C3 | Barco no local exigido: atracado no `localConclusao` (ou porto francês quando `CARGA_PRECIOSA` opção B); no mar, `zona == conclusao-zona` | posição + `Missao` |
| C4 | `podeAgir` (minha vez, ações > 0, sem decisão pendente) | `Contexto.podeAgir` |
| C5 | Atividade de porto `MISSAO` não usada no turno (porto) | `atividadesUtilizadas` |
| C6 | `dadosProvisorios == true` (sem placeholder bloqueante) | `recursos.missao` |
| C7 | `POSTOS_COMERCIAIS_HOLANDESES`: postos estabelecidos ≥ `postos` (4) | contador público/privado |

Comportamento (alinhado a FA2 — "bloqueada ou aviso com o que falta"):

- Sem missão ativa (C1 falso) ou conclusão fora do tipo do submenu (C2 falso):
  **não exibir** o item.
- Com missão ativa de conclusão compatível: **exibir** o item; habilitado
  quando C3–C7 passam; caso contrário **desabilitado** com `detalhe` explicando
  o bloqueio (`Concluir em <porto>`, `Atividade de porto já usada`,
  `Estabeleça 4 postos (2/4)`, `Missão sem dados para jogar (placeholder)`,
  `Rastrear exige estar no mar da zona <zona>`).
- O item do porto usa o rótulo `RESOLVER MISSÃO` e o subtítulo com o nome da
  carta (`<nome da missão>`).

`MenuAcoesFlutuante.Ouvinte` ganha `aoResolverMissao()`; `TabuleiroPanel`
repassa ao `MermarTelaController`.

### 4.2 Fluxo principal (caminho feliz)

1. Jogador clica no navio → `PORTO` → **RESOLVER MISSÃO** (ou `RASTREAR` →
   **RESOLVER MISSÃO — RASTREAR**).
2. `MermarTelaController.abrirTelaResolucaoMissao()`:
   - guarda o snapshot de `recursos.missao` (a missão sai do slot quando
     concluída);
   - instala `TelaResolucaoMissao` no lugar do `TabuleiroPanel` (padrão de
     `abrirTelaRelatorioMissao`);
   - envia o comando: `{acao:"PORTO", atividade:"MISSAO", operacao:"CONCLUIR",
     missao:<id>}` (porto) ou `{acao:"RASTREAR"}` (mar);
   - a tela abre em estado `AGUARDANDO RESULTADO` ("Rolando os dados...").
3. Servidor valida (missão reivindicada pelo jogador, dados provisórios, tipo
   de conclusão, local, postos, `MISSAO` não usada), executa
   `executarTestePericia` (quando exigido) e aplica `aplicarConclusaoMissao`.
4. Chega `RESULTADO_COMANDO` (`atividade=MISSAO`, `operacao=CONCLUIR` — ou
   `acao=RASTREAR` com `missaoConcluida`/`missaoFalhada`): a tela processa
   teste, veredito e recompensas.
5. Jogador clica **REIVINDICAR RECOMPENSAS & VOLTAR AO MAPA** → tela remove o
   `Ouvinte` e chama `voltarAoTabuleiro()`.
6. O estado consolidado já está no último `ESTADO_PARTIDA` (ouro, glória,
   cartas, missão removida); o mapa é redesenhado sem comando adicional.

### 4.3 Fluxos alternativos e regras de negócio

- **FA1 — Falha no teste:**
  - a tela mostra banner `>>> MISSÃO NÃO CONCLUÍDA <<<` e "Nenhuma recompensa
    atribuída";
  - destino da carta conforme o domínio atual:
    - `reivindicarMissaoPorto` (REIVINDICAR, tela já existente): missão
      permanece `DISPONIVEL`, nova tentativa só no próximo turno
      (`MISSAO_TENTATIVA_MESMO_TURNO`);
    - `concluirSequenciaTestes` e `concluirIntimidarEstaleiro` (CONCLUIR):
      `falharMissao` → `missao.descartar()` (sai do Tabuleiro do Jogador);
    - `RASTREAR_NO_MAR` na `conclusao-zona`: falha → `falharMissao` → descarta.
    - **Divergência com o UC-09** ("a missão permanece ativa, salvo efeito
      contrário da carta"): o plano **não altera a regra**; a tela apenas
      descreve o que o servidor fez (`missaoMantida`/`missaoRemovidaDoTabuleiro`
      vindos do resultado). Decisão registrada em §10.
- **FA2 — Requisito não cumprido (local/ação/carga/postos):** item do menu
  desabilitado com o motivo (nunca rola dados). Se o comando chegar por outro
  caminho (botão legado), o `ERRO` do servidor aparece no 3º bloco
  (`>>> NÃO FOI POSSÍVEL RESOLVER <<<`) e nada é aplicado.
- **RN01 — Sincronia com Aportar:** o comando `CONCLUIR` consome a atividade de
  porto `MISSAO` (`exigirAtividadeNaoUsada`, 1 ação de porto do turno), sem
  custo adicional pela tela. Missões de `VENDA` concluem dentro de
  `executarVenda` (`O_PERITO`, `CONTRATADOR_DE_NAVIO`), preservando a regra de
  ordem da venda. Se o produto quiser que a conclusão não consuma uma atividade
  própria (aproveitando a mesma ação de Aportar), isso é mudança de regra
  (§10).
- **RN02 — Limpeza de estado ao confirmar:** o servidor é autoritativo e aplica
  a conclusão uma única vez no comando (idempotência por sequência;
  `RESULTADO_COMANDO.duplicado` é ignorado). O botão do rodapé só fecha o
  relatório e **não reenvia** o comando. Para reabrir/reconectar, persistir
  `resolucaoMissao` na visão privada (novo mapa análogo a
  `resolucaoRumorPorJogador`; §6). A tela nunca aplica débito/crédito local.
- **Escolha pendente:** `concederGloriaPublica` pode abrir `DESCARTE_GLORIA_*`
  quando a mão ultrapassa 4 cartas; a tela exibe a nota "Descarte obrigatório
  de carta de glória pendente" e o jogador resolve a decisão no painel de
  decisão após voltar ao mapa.

### 4.4 Conclusões automáticas (fora do botão CONCLUIR)

`RASTREAR_NO_MAR`, `ATAQUE_MERCANTE`, `VENDA`, `DERROTAR_*`,
`COMBATE_TRIPULACAO` concluem dentro de outras ações. O plano prevê que, se o
`RESULTADO_COMANDO` trouxer `missaoConcluida`/`missaoFalhada`, o controller
possa abrir a mesma `TelaResolucaoMissao` com o resultado (opcional; decisão em
§10). O mínimo obrigatório é a tela para o caminho explícito `CONCLUIR`.

## 5. Especificação da tela `TelaResolucaoMissao`

Arquivo novo: `plugin-mermar/src/main/java/com/dsg/nexusmod/mermar/TelaResolucaoMissao.java`
(`final class extends JPanel`), modelada em `TelaRelatorioMissao` e
`TelaResolucaoRumor`.

### 5.1 Cabeçalho e contexto

- Placa de título: `RESOLVER MISSÃO - PORTO DE <PORTO>` (conclusão em porto) ou
  `RESOLVER MISSÃO - MAR DE <ZONA>` (conclusão por Rastrear).
- Cartão do capitão: `CAPITÃO <NOME>` + `<TipoNavio> "<NOME DO NAVIO>"`
  (`recursos.capitao`, `recursos.navio`).
- Direita: `OURO DISPONÍVEL: <recursos.ouro>` e
  `AÇÕES RESTANTES: <visaoPublica.acoesRestantes>/<Turno.ACOES_PRINCIPAIS>`.
- Valores sempre do último estado autoritativo (a tela não calcula custo).

### 5.2 Bloco 1 — Carta de Missão Ativa (pergaminho)

- Título (`missao.nome`, fallback `missao.id`).
- Ilustração: área retangular com recorte de `mermar/arte/cartas_missao.jpeg`
  (novo cache em `ArtesMermar`, fallback vetorial: pergaminho + selo).
- `REQUISITO:` — montado de `conclusao`, `localConclusao` e `requisitoPericia`:
  - `ACAO_PORTO`/`TRANSPORTE_ENTRE_PORTOS`: `Ir a <porto> & Testar <Perícia>`
    (ou `Aportar em <porto>` quando `local == localConclusao`);
  - `SEQUENCIA_DE_TESTES`: `Testar Rastrear e Influência em <porto>`;
  - `PROGRESSO_EM_PORTOS`: `Estabelecer <n> postos e concluir em <porto>`;
  - `RASTREAR_NO_MAR`: `Rastrear no mar de <zona>`.
- `OBJETIVO:` — `missao.texto` limpo de `[placeholder]` (como
  `TelaRelatorioMissao.limparPlaceholder`).
- `RECOMPENSA SE CONCLUÍDA:` — linhas derivadas dos metadados da carta:
  `recompensaOuro`/`recompensa-por-sucesso`/`recompensa-por-espaco-carga`,
  `recompensa-carga`, `recompensa-rumor`, `recompensa-opcao-a/b` e nacionais,
  `bonus-*`; sempre `+1 Ponto de Glória` e `Carta de Glória`.
- Selo `MISSÃO ATIVA` (ou `CONCLUÍDA`/`NÃO CONCLUÍDA` quando o resultado chega).
- Missão placeholder: prefixo limpo + nota discreta "conteúdo provisório
  (placeholder)".

### 5.3 Bloco 2 — Teste de Perícia (cartão escuro)

- Título: `TESTE DE PERÍCIA: <PERÍCIA>` (`teste.pericia`; fallback
  `missao.requisitoPericia`).
- Dados: mesmo desenho de `TelaRelatorioMissao` (`SUCESSO`/`FALHA`, pips,
  caveira). Antes do resultado: "Rolando os dados...".
- Casos especiais:
  - **Sem teste** (conclusão direta, ex.: `TRANSPORTE_ENTRE_PORTOS` sem
    perícia): "Nenhum teste era exigido por esta carta. A missão foi concluída
    diretamente." (estilo `TelaRelatorioMissao`).
  - **`SEQUENCIA_DE_TESTES`**: duas fileiras de dados, rotuladas
    `Rastrear` (`testeRastrear`) e `Influência` (`testeInfluencia`), com
    `Resultado` por fileira; sucesso só com ambas.
  - Sucesso por `recompensa-por-sucesso`: mostrar `N sucesso(s) × valor`.
- Rodapé: `Resultado: <sucessos> Sucesso(s) de <quantidadeDados> dados rolados.`,
  `Dificuldade: necessitava de pelo menos 1 Sucesso.` (regra `Rolagem.sucesso`),
  modificadores se houver, e mensagem final
  `Teste superado com êxito!`/`Teste falhou.`.

### 5.4 Bloco 3 — Veredito e Desfecho (cartão escuro)

- Banner (faixa colorida, padrão do `TelaRelatorioMissao.PainelStatus`):
  - `>>> MISSÃO CONCLUÍDA! <<<` (verde);
  - `>>> MISSÃO NÃO CONCLUÍDA! <<<` (vermelho);
  - `>>> AGUARDANDO RESULTADO <<<`;
  - `>>> NÃO FOI POSSÍVEL RESOLVER <<<` (erro).
- Ícones vetoriais (sem inventar arte): estrela/medalhão de Ponto de Glória,
  baú/ouro (`+N Ouro`), pergaminho de Carta de Glória.
- Lista de desfecho (sucesso), derivada apenas dos campos do resultado:
  - `Missão cumprida com sucesso!`
  - `+<ouroRecebido> Ouro adicionados ao baú!` (se > 0)
  - `+1 Ponto de Glória conquistado!` (se `gloriaGanha`)
  - `Ganhou 1 Carta de Glória (Sacada do Deck)` (se `cartaGloriaConcedida`;
    se sem cartas no deck, informar "sem cartas de glória disponíveis")
  - `+<n> Recompensa com a <Nação>` (se `recompensaNacao`; ver §10 sobre
    "Reputação" vs "Recompensa")
  - `Recebeu <n> carga(s): <...>` (`cargasRecebidas`)
  - `Recebeu 1 Rumor` (se `rumor` presente)
  - `Benefício ativo: modificações por 1 ouro` (`beneficio=INTIMIDAR_ESTALEIRO`)
  - `Postos comerciais: <n>/<n>` (se `postos`)
  - `Carta de Missão removida do Tabuleiro do Jogador` (se
    `missaoRemovidaDoTabuleiro`)
  - Nota de escolha pendente (descarte de glória) quando houver.
- Lista de desfecho (falha):
  - `Missão não concluída.`
  - `Nenhuma recompensa atribuída.`
  - `A carta de missão foi descartada.` (se `missaoRemovidaDoTabuleiro` em
    falha) **ou** `A missão permanece no Tabuleiro do Jogador para nova
    tentativa.` (se `missaoMantida`).
- Erro: mensagem do envelope `ERRO` (`codigo: mensagem`).

### 5.5 Rodapé e reutilização de desenho

- Botão único `EstiloComercioPorto.BotaoPorto`:
  `REIVINDICAR RECOMPENSAS & VOLTAR AO MAPA` (name
  `"confirmarResolucaoMissao"`), ligado a `confirmar()` → `desativar()` +
  `aoVoltar.run()`. `Esc` confirma (mesmo `InputMap` de
  `TelaRelatorioMissao`).
- Label de feedback acima do botão ("Rolando os dados...", "Relatório pronto —
  confirme para voltar ao mapa.", erros do servidor).
- **Extrair para utilitário compartilhado** (novo
  `DesenhoRelatorio`/métodos em `EstiloComercioPorto`) os métodos privados de
  `TelaRelatorioMissao`: `desenharDado`, `desenharPips`, `desenharCaveira`,
  `quebrarTexto` — usados por `TelaRelatorioMissao`, `TelaResolucaoRumor` e
  `TelaResolucaoMissao`. Refatoração mecânica, sem mudar o desenho nem os
  testes existentes.
- Fundo: `mermar/arte/arte_tabuleiro.jpeg` escurecido (fallback
  `pintarFundoMadeira`).

### 5.6 Layout

- `GridLayout(1,3)` no `PainelResolucao` (borda, gradiente madeira, placas),
  `preferredSize` ~`1180x760`, mínimo ~`980x640`, `EmptyBorder(72,24,14,24)`.
- Toda a pintura Java2D com `EstiloComercioPorto.preparar(g)` e `g.dispose()`.

## 6. Contrato de dados (extensões aditivas)

Em `Partida`:

- `ResultadoConclusaoMissao` ganha `boolean cartaGloriaConcedida` (último
  `RegistroGloria.cartaConcedida` do motivo `MISSAO_CONCLUIDA`).
- `preencherConclusaoMissao` passa a emitir: `missaoCarta` (`Missao.paraJson()`
  da carta resolvida, para a tela), `missaoRemovidaDoTabuleiro`,
  `missaoMantida`, `cartaGloriaConcedida`, `ouroRecebido`, `gloriaGanha`.
- `concluirMissaoPorto` / `concluirSequenciaTestes` / `concluirIntimidarEstaleiro`:
  garantir `recompensaNacao`, `cargasRecebidas`, `rumor`, `postos`,
  `beneficio`, `teste`/`testeRastrear`/`testeInfluencia` no `extra` (já
  existentes nos respectivos ramos; normalizar).
- `executarRastrear` (ramo de missão), `executarVenda` (missão concluída),
  `executarAtaqueMercante` e conclusões de combate: acrescentar `missaoCarta`,
  `missaoRemovidaDoTabuleiro`, `cartaGloriaConcedida` e `missaoMantida` nos
  resultados `missaoConcluida`/`missaoFalhada`.
- Novo `resolucaoMissaoPorJogador` (mapa `jogadorId → ResolucaoMissao`),
  exposto em `recursos.resolucaoMissao`, com `missaoId`, `nome`, `operacao`,
  `sucesso`, `missaoRemovidaDoTabuleiro`, `missaoMantida`, `ouroRecebido`,
  `gloriaGanha`, `cartaGloriaConcedida`, `cargasRecebidas`, `rumor`,
  `recompensaNacao`, `detalhe`, `testes` — analogamente a
  `ResolucaoRumor` (plano irmão).

Não há comando novo: `CONCLUIR` e `PROGRESSO` já existem em
`executarMissaoPorto`; `RASTREAR` já conclui `RASTREAR_NO_MAR`.

## 7. Mudanças por arquivo

| Arquivo | Mudança |
| --- | --- |
| `plugin-mermar/src/main/java/com/dsg/nexusmod/mermar/TelaResolucaoMissao.java` (novo) | Tela conforme §5; listener `ESTADO_PARTIDA`/`RESULTADO_COMANDO`/`ERRO`; processa `CONCLUIR` (e opcionalmente conclusões automáticas); getters para teste (`textoVeredito`, `dados`, `efeitosRelatados`, `botaoConfirmar`, `operacaoConfirmada`). |
| `.../DesenhoRelatorio.java` (novo) ou métodos em `EstiloComercioPorto` | Extrai `desenharDado`, `desenharPips`, `desenharCaveira`, `quebrarTexto` de `TelaRelatorioMissao`; `TelaRelatorioMissao` passa a chamá-los (sem mudar saída). |
| `.../TelaRelatorioMissao.java` | Só a refatoração de desenho acima (fluxo `REIVINDICAR` intacto). |
| `.../dominio/Partida.java` | Campos aditivos de §6 (`ResultadoConclusaoMissao`, `preencherConclusaoMissao`, `ResolucaoMissao`, `resolucaoMissaoPorJogador`, `recursos.resolucaoMissao`). |
| `.../MermarTelaController.java` | Campo `telaResolucaoMissao`; `abrirTelaResolucaoMissao(...)`; enviar `CONCLUIR`/`RASTREAR`; incluir a tela em `voltarAoTabuleiro`, `fecharTelasDedicadas`, `onChange` e nas trocas de tela; callback `aoResolverMissao()`; `telaResolucaoMissao()` para teste. |
| `.../MenuAcoesFlutuante.java` | `Contexto` ganha `MissaoMenu` (id, nome, conclusao, localConclusao, pericia, `dadosProvisorios`, `postos`, `postosNecessarios`, `motivoBloqueio`, resolvível) + predicados `podeResolverMissaoNoPorto()`, `podeResolverMissaoNoMar()`, rótulo/detalhe; item `RESOLVER MISSÃO` no submenu `PORTO` (habilitado/desabilitado com motivo) e `RESOLVER MISSÃO — RASTREAR` no submenu `RASTREAR`; `Ouvinte.aoResolverMissao()`. |
| `.../TabuleiroPanel.java` | Ler `recursos.missao` em `atualizarVisaoPublica` (como `lerTripulacao`); preencher `MissaoMenu` em `construirContextoMenu`; repassar `aoResolverMissao` ao controller; considerar `atividadesPortoUtilizadas` (`MISSAO`). |
| `.../AcoesPanel.java` | Botão de missão ativa (opcional) e roteamento do combo legado `CONCLUIR` para a nova tela; alinhar habilitação ao mesmo predicado. |
| `.../PainelAcaoPortoModal.java` | Roteirizar `CONCLUIR` do combo legado para a nova tela (ou remover a operação do modal). |
| `.../ArtesMermar.java` | Cache/recorte de `mermar/arte/cartas_missao.jpeg` para a ilustração da carta ativa. |
| `.../CartasJogadorPanel.java` | (Opcional) botão **Resolver Missão** na aba `Missão` quando a missão ativa é concluível no local. |
| `plugin-mermar/README.md` | Listar o fluxo "Resolver Missão (UC-09)" e o botão/relatório. |

## 8. Testes (focados na mudança)

1. **Domínio** (`MissaoTest.java` / `MissaoEfeitosTest.java`):
   - `CONCLUIR` em porto com sucesso: `extra` traz `missaoConcluida`,
     `missaoCarta`, `missaoRemovidaDoTabuleiro`, `ouroRecebido`, `gloriaGanha`,
     `cartaGloriaConcedida`, `teste`; `recursos.missao` fica `null`;
     `gloriaCausas` tem `MISSAO_CONCLUIDA` com `cartaConcedida`.
   - `CONCLUIR` em porto errado → `MISSAO_PORTO_INVALIDO`; `MISSAO` já usada →
     rejeição; missão não reivindicada → `MISSAO_NAO_REIVINDICADA`.
   - `SEQUENCIA_DE_TESTES`: sucesso com `testeRastrear`/`testeInfluencia`;
     falha → `missaoFalhada` e `missaoRemovidaDoTabuleiro=true` (comportamento
     atual).
   - `TRANSPORTE_ENTRE_PORTOS` sem teste: conclusão direta
     (`teste` ausente, `missaoConcluida=true`).
   - `RASTREAR_NO_MAR` na `conclusao-zona`: sucesso conclui; falha
     `missaoFalhada`.
   - `resolucaoMissao` na visão privada persiste os campos.
2. **Menu** (`MenuAcoesFlutuanteTest`):
   - submenu `PORTO` contém `RESOLVER MISSÃO` habilitado quando C1–C7 passam;
   - desabilitado com motivo em porto errado / `MISSAO` já usada /
     `postos` insuficientes / placeholder;
   - **ausente** sem missão ativa ou com missão de conclusão `RASTREAR_NO_MAR`;
   - submenu `RASTREAR` contém `RESOLVER MISSÃO — RASTREAR` só para missão
     `RASTREAR_NO_MAR`, habilitado na zona correta no mar.
3. **Tela** (`TelaResolucaoMissaoTest`, headless, modelado em
   `TelaRelatorioMissaoTest`):
   - `ESTADO_PARTIDA` com `recursos.missao`, `ouro`, `capitao`, `navio`,
     `acoesRestantes` → título, requisito, objetivo e recompensas corretos;
   - `RESULTADO_COMANDO` de sucesso com teste → `textoVeredito()=="SUCESSO"`,
     dados carregados, linhas de efeito (ouro, glória, carta de glória,
     remoção da carta);
   - sucesso sem teste → veredito sem dados ("conclusão direta");
   - `SEQUENCIA_DE_TESTES` → dois conjuntos de dados;
   - falha → `"FALHA"`, "Nenhuma recompensa atribuída", destino da carta;
   - `ERRO` → `"ERRO"` e feedback;
   - `botaoConfirmar` chama `aoVoltar` uma única vez e remove o `Ouvinte`;
   - **não** envia comando ao confirmar (RN02).
4. **Controller** (`MermarTelaControllerTest`):
   - `abrirTelaResolucaoMissao` troca o centro e envia `CONCLUIR` (porto) ou
     `RASTREAR` (mar);
   - confirmar/`voltarAoTabuleiro` devolve o tabuleiro;
     `fecharTelasDedicadas` remove a tela.
5. **Regressão:** `mvn -pl plugin-mermar test` (suite atual verde; inclui
   `TelaRelatorioMissaoTest` para a refatoração de desenho).

## 9. Verificação e commit local

1. `mvn -pl plugin-mermar test` — todos os testes verdes.
2. (Opcional) `mvn -pl plugin-mermar -am clean package -DskipTests`.
3. Commit **local** (nunca `git push`, convenção do plugin), por exemplo:
   `feat(plugin-mermar): tela Resolver Missão (UC-09) — relatório de conclusão de contrato ativo`
   com trailer `Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>`.
4. Atualizar `plugin-mermar/README.md` (telas/fluxos e contagem de testes, se
   citada).

## 10. Decisões em aberto (confirmar antes de codificar)

1. **Falha da conclusão — UC-09 × domínio:** o UC-09 diz que a missão
   permanece ativa em caso de falha "salvo efeito contrário da carta"; hoje
   `falharMissao` (`SEQUENCIA_DE_TESTES`, `INTIMIDAR_ESTALEIRO`,
   `RASTREAR_NO_MAR` na zona) **descarta** a missão. O plano mantém o domínio
   atual e a tela apenas reporta `missaoMantida`/`missaoRemovidaDoTabuleiro`.
   Mudar o domínio exige decisão de regra.
2. **"Reputação" × "Recompensa":** a arte mostra "+1 Reputação com a
   Marinha Britânica"; no domínio, `recompensaNacao` / `adicionarRecompensa`
   são a **trilha de recompensas** (torna o capitão pirata), não reputação.
   O plano usa "Recompensa com a <Nação>" (via `RecompensasPublicas`).
3. **Custo da ação (RN01):** `CONCLUIR` consome a atividade de porto `MISSAO`
   (1 ação de porto do turno); venda/conclusão de `VENDA` já ocorre dentro de
   `executarVenda`. Confirmar se "não consome ação extra" significa apenas
   "a tela não cobra nada além do comando", ou se a conclusão deve deixar de
   consumir uma atividade de porto própria.
4. **Conclusões automáticas:** abrir `TelaResolucaoMissao` automaticamente
   quando `RASTREAR`/`VENDA`/`ATAQUE_MERCANTE`/combate concluírem missão, ou
   manter apenas o fluxo explícito `CONCLUIR` nesta entrega?
5. **RN02:** implementar o relatório persistido `resolucaoMissao` na visão
   privada desde já (reabre após reconexão) ou apenas o relatório de comando
   (sem persistência)?
6. **Botões legados** (`AcoesPanel`, `PainelAcaoPortoModal`, combo
   `REIVINDICAR|CONCLUIR`): rotear para a nova tela ou remover a operação
   `CONCLUIR` do combo?
7. **Painel Missão Ativa:** adicionar botão **Resolver Missão** na aba
   `Missão` de `CartasJogadorPanel` (descoberta) nesta entrega ou só no menu
   flutuante?

## 11. Critérios de conclusão da implementação (obrigatório)

A implementação deste plano **não** está concluída enquanto os dois itens
abaixo não forem cumpridos:

1. **Testes passando:** executar `mvn -pl plugin-mermar test` (ou
   `mvn -pl plugin-mermar -am clean test` em clone limpo) e obter a suíte
   inteira verde — incluindo os novos testes de domínio, menu, tela e
   controller descritos em §8, sem regressão dos testes existentes.
2. **Commit local:** criar o commit **local** no Git com código, testes e
   documentação (`plugin-mermar/README.md`) juntos, usando a mensagem sugerida
   em §9 e o trailer
   `Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>`.
   É proibido `git push` (convenção do repositório: apenas commits locais).

Ao final, reportar: o que foi implementado, os comandos de teste executados e
o resultado, o hash do commit local e o que ficou pendente/bloqueado
(decisões de §10).
