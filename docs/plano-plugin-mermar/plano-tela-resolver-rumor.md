# Plano — Tela "Resolver Rumor" (plugin-mermar)

> **Natureza:** plano de implementação. Nada foi alterado no código.
> **Referência visual:** [`arte/resolver_rumor.jpeg`](arte/resolver_rumor.jpeg).
> **Regra de conclusão (obrigatória):** a implementação só é considerada
> finalizada quando **todos os testes passarem** (`mvn -pl plugin-mermar test`)
> e for criado o **commit local** (nunca `git push`). Ver §10.
> **Escopo:** plugin `plugin-mermar` (Swing + Java2D, partida autoritativa no
> servidor, cliente recebe `ESTADO_PARTIDA`/`RESULTADO_COMANDO` pelo
> `BarramentoRede`).

## 1. Objetivo

Criar a tela **Resolver Rumor**: um fluxo focado de
**revelação da carta → teste de perícia → desfecho**, disparado quando o
jogador cumpre o requisito do rumor ativo (porto/zona e ação corretos), mantendo
a linguagem visual do plugin (madeira/bronze, pergaminho, mapa ao fundo,
cabeçalho com Capitão/Ouro/Ações).

O item **RESOLVER RUMOR** só aparece no menu flutuante do porto quando o barco
está no local correto do rumor ativo; o mesmo fluxo cobre o rumor de **Rastrear**
(mar), conforme descrito na seção 4.

## 2. Estado atual do código (o que já existe e será reutilizado)

### 2.1 Domínio e regras (já implementados — não mudam de regra)

| Peça | Onde | Observação |
| --- | --- | --- |
| Carta/rumor | `plugin-mermar/src/main/java/com/dsg/nexusmod/mermar/dominio/Rumor.java` | `local`, `acao` (`TipoAcaoRumor`), `pericia`, `recompensaOuro`, `manterVisivelAposInvestigar`, `revelarAoInvestigar`, `permiteOutroRumor`, `efeitoCodigo()`, `metadado()`, `paraJson()`. |
| Fluxo no porto | `Partida.executarRumorPorto` → `executarInvestigarRumorPorto` | Comando: `{acao:"PORTO", atividade:"RUMOR", operacao:"INVESTIGAR"}`. Valida rumor secreto, `acao == PORTO`, `local == portoId`, `ATIVIDADE_INVESTIGAR_RUMOR` não usada no turno. |
| Fluxo no mar | `Partida.executarInvestigacaoRumorNoMar` | Comando: `{acao:"RASTREAR", investigarRumor:true, rumor:<id>}`. Valida `acao == RASTREAR`, `local == zonaId`, barco no mar, `turnoAtual.consumirAcao()`. |
| Teste | `TestePericia` (`dados[{face,sucesso,valorNumerico}]`, `quantidadeDados`, `sucessos`, `somaNumerica`, `pericia`, `valorPericia`, `contexto`) | Já serializado em `resultado.teste`. |
| Resolução | `Partida.resolverInvestigacaoRumor` / `aplicarEfeitoRumor` / `concederGloriaPublica` | Falha: descarta carta, sem glória. Sucesso: aplica efeito, `+1` glória pública (`MotivoGloria.RUMOR_VERDADEIRO`) + carta de glória se o baralho permitir; carta mantida visível quando `manterVisivelAposInvestigar`, senão descartada. |
| Resultado do comando (porto) | `executarInvestigarRumorPorto` | `extra`: `atividade=INVESTIGAR_RUMOR`, `operacao=INVESTIGAR`, `sucesso`, `teste`, `cartaRevelada`, `ouro`, `efeitoCodigo`, `efeitoDetalhe`, `escolhaPendente`. |
| Resultado do comando (mar) | `executarInvestigacaoRumorNoMar` | Mesmos campos de `extra` (sem envelope `extraPorto`). |
| Persistência privada | `Partida.montarRecursos` | `recursos.rumor` (rumor secreto ativo), `recursos.resolucaoRumor` (`ResolucaoRumor`), `recursos.ouro`, `recursos.cartasGloria`, `recursos.capitao`, `recursos.navio`. |
| Estado público | `visaoPublica.acoesRestantes`, `visaoPublica.jogadorAtivo`, `posicoes`. | |
| Publicação de glória | `visaoPublica.gloriaCausas` (`RegistroGloria` com `cartaConcedida`). | |

### 2.2 Lacunas identificadas

1. **Sem item de menu**: `MenuAcoesFlutuante` só oferece `OBTER UM RUMOR`
   (`ACOES_PORTO`, linha ~296); não há `RESOLVER RUMOR` condicionado ao local.
2. **Sem tela de resolução**: o desfecho só aparece como texto em
   `CartasJogadorPanel` (aba `Rumor`) e nas mensagens privadas; não há dados,
   veredito e banner.
3. **Dados insuficientes no resultado**: `extra` e `ResolucaoRumor` não informam
   se a carta foi **mantida** ou **descartada**, quanto ouro foi creditado pelo
   rumor, se a carta de glória foi entregue e qual foi a carta resolvida
   (o `rumor` sai de `recursos.rumor` na resolução). A tela precisa desses
   campos para renderizar o desfecho — e para sobreviver a reconexão.
4. **Botões legados** (`AcoesPanel`: `investigarRumorPortoButton`,
   `investigarRumorMarButton`; `PainelAcaoPortoModal`:
   `investigarRumorPortoButton`) enviam o comando sem passar pela nova tela e
   ficam habilitados mesmo no local errado.
5. **Sem arte de carta de rumor exposta** por `ArtesMermar`
   (`mermar/arte/cartas_rumor.jpeg` existe no recurso, mas não há carga
   específica para ilustrar a carta revelada).

### 2.3 Telas e utilitários a reaproveitar (padrão do projeto)

- **`TelaRelatorioMissao`** (`JPanel` que substitui o `TabuleiroPanel` dentro
  de `MermarTelaController.panel`): mesmo desenho de 3 blocos, mapa ao fundo,
  `EstiloComercioPorto` (madeira, placas, cartão pergaminho/escuro, dados com
  caveira/sucesso), rodapé com botão único "CONFIRMAR / VOLTAR AO MAPA",
  `BarramentoRede.Ouvinte`, `voltarAoTabuleiro`.
- **`EstiloComercioPorto`**: `preparar`, `pintarFundoMadeira`,
  `pintarPlacaTitulo`, `pintarCartaoPergaminho`, `pintarCartaoEscuro`,
  `textoCentralizado`, `fonte`, `fonteSans`, `BotaoPorto`.
- **`MermarTelaController`**: padrão de "tela dedicada" (`telaComercio`,
  `telaAtaque`, `telaRelatorio`, `telaRecrutamento`), `voltarAoTabuleiro`,
  `fecharTelasDedicadas`, `acaoPortoMenu` e `aoPorto` do menú flutuante.
- **`PainelTeste` de `TelaRelatorioMissao`**: desenho de dados, resumo
  "Resultado: N Sucessos de M dados rolados." e rótulos `SUCESSO`/`FALHA`.

## 3. Fluxo de uso (novo)

### 3.1 Gatilho e gating

**Porto** (requisito explícito): o item `RESOLVER RUMOR` entra no submenu
`PORTO` de `MenuAcoesFlutuante`, **condicionado** a:

| # | Condição | Origem do dado |
| --- | --- | --- |
| C1 | Existe rumor ativo do jogador (`recursos.rumor != null`) | `visaoPrivada` |
| C2 | `rumor.acao == "PORTO"` (não `RASTREAR`) | `rumor.acao` |
| C3 | Barco **atracado** no porto (`emPorto`) e `portoAtual == rumor.local` | `TabuleiroPanel.construirContextoMenu` (`portoAtualId(navio, emPorto)`) |
| C4 | `podeAgir` (minha vez, ações > 0, sem decisão pendente) | `Contexto.podeAgir` |

Se C1–C3 falham, o item **não aparece** (some do submenu), conforme pedido.
Se C1–C3 passam mas o rumor não pode ser jogado (placeholder/efeito não
implementado) ou a atividade `INVESTIGAR_RUMOR` já foi usada neste turno, o item
**aparece desabilitado** com o motivo em `detalhe` (evita "sumiço" silencioso de
um rumor quebrado).

**Mar** (mesmo fluxo, requisito do rumor `RASTREAR`): item
`RESOLVER RUMOR` no submenu `RASTREAR` quando:
`acao == "RASTREAR"`, barco no mar (`!emPorto`), `zonaAtual == rumor.local`,
`podeAgir` e o rumor ainda não investigado. (Sem alvo escolhido; o comando
`RASTREAR + investigarRumor` não exige `alvo`.)

> Observação de regra: no jogo atual a investigação no porto é a atividade
> `INVESTIGAR_RUMOR` (consome a ação do turno) e no mar é
> `RASTREAR + investigarRumor` (consome 1 ação). A tela e o menu **não**
> mudam esse custo e **não** cobram ação extra; o texto "sem consumir ação
> extra" do pedido é refletido apenas no fato de a tela em si não enviar
> comando adicional nem cobrar custo. Divergência de redação registrada em §9.

### 3.2 Sequência do fluxo

1. Jogador clica no próprio navio → submenu `PORTO` → **RESOLVER RUMOR**
   (ou `RASTREAR` → **RESOLVER RUMOR**).
2. `MenuAcoesFlutuante.Ouvinte` ganha novo callback `aoResolverRumor()`; o
   `TabuleiroPanel` repassa ao `MermarTelaController`.
3. `MermarTelaController.abrirTelaResolucaoRumor()`:
   - monta `TelaResolucaoRumor` (com catálogo, enviador, `barramento`,
     `this::voltarAoTabuleiro`) e a coloca em `panel` no lugar do `tabuleiro`
     (mesmo padrão de `abrirTelaRelatorioMissao`);
   - passa o **rumor atual** (snapshot de `recursos.rumor`) para a tela antes de
     enviar o comando — ele sai de `recursos.rumor` quando o servidor resolve;
   - envia o comando de investigação (porto ou mar) pelo mesmo caminho atual
     (`AcoesPanel`/`estado.rede().enviarComando`);
   - a tela abre em estado "REVELANDO RUMOR..." (carta visível, dados em
     "Rolando os dados...") e se preenche quando chega `RESULTADO_COMANDO`.
4. Chega `RESULTADO_COMANDO` com `resultado.atividade == INVESTIGAR_RUMOR` e
   `resultado.operacao == INVESTIGAR` (e `acao == ACAO_PORTO` ou
   `ACAO_RASTREAR`): a tela processa teste, veredito e desfecho.
   - `ERRO` do servidor (ex.: `RUMOR_LOCAL_INVALIDO`, `RUMOR_ACAO_INVALIDA`,
     `ATIVIDADE_JA_USADA`): a tela mostra o erro no 3º bloco e mantém o botão
     para voltar; nada é aplicado.
5. Jogador clica **CONFIRMAR E RETORNAR AO MAPA**: a tela chama
   `voltarAoTabuleiro` (remove a tela, devolve o `TabuleiroPanel`, retoma a
   animação). O servidor já resolveu o rumor; o `recursos.rumor` ou está
   `null` (descartado) ou o rumor está em `rumoresVisiveis` (mantido), então o
   slot é limpo automaticamente sem comando adicional.

### 3.3 Falha (rumor falso)

- Banner `FALHA` (vermelho).
- Texto: "O rumor era falso. A carta foi descartada e nenhum ponto de Glória foi
  concedido."
- Lista de efeitos: nenhum benefício; carta descartada; `-0` glória.
- Rodapé habilitado.

### 3.4 Sucesso (rumor verdadeiro)

- Banner `SUCESSO` (verde).
- Linhas de desfecho (derivadas do resultado, sem inventar conteúdo):
  - "Teste bem-sucedido! O rumor era verdadeiro."
  - "+1 Ponto de Glória conquistado." (se `gloriaGanha`)
  - "Ganhou 1 Carta de Glória (Sacada do Deck)" → "1 Carta de Glória adicionada
    à sua mão" (`cartaGloriaConcedida`); se a mão exceder o limite (4), mostrar
    "Descarte obrigatório de carta de glória pendente".
  - "Recebeu: <linhas de recompensa>" (`ouroRecebido`, efeito
    `efeitoDetalhe`, metadados da carta como `recompensa-carga`, `opcao-1/2`).
  - Aviso de destino da carta:
    - `manterVisivelAposInvestigar` → "(Efeito Especial: Esta carta permanece
      visível no seu Tabuleiro.)";
    - caso contrário → "A carta foi descartada após a resolução."
  - Se `escolhaPendente`: "Escolha do efeito pendente — retorne ao mapa para
    resolvê-la no painel de decisão." (o botão do rodapé vira
    "RESOLVER ESCOLHA PENDENTE").

### 3.5 Retorno ao mapa e limpeza

- `voltarAoTabuleiro()` já limpa todas as telas dedicadas; incluir
  `telaResolucaoRumor` em `voltarAoTabuleiro`, `fecharTelasDedicadas`,
  `abrirTelaRelatorioMissao`, `mostrarTelaComercio`, `abrirTelaRecrutamento`
  (onde hoje as outras telas são removidas) e expor `telaRumor()` para testes.
- O slot de rumor do jogador no "Tabuleiro do Jogador"
  (`CartasJogadorPanel`, aba `Rumor`) continua lendo `recursos.rumor`; ao
  retornar, mostra vazio ou `resolucaoRumor` (já existente).

## 4. Especificação da tela `TelaResolucaoRumor`

Arquivo novo: `plugin-mermar/src/main/java/com/dsg/nexusmod/mermar/TelaResolucaoRumor.java`
(`final class extends JPanel`, `serialVersionUID`), modelada em
`TelaRelatorioMissao` (mesmo pipeline de eventos e mesmo rodapé de confirmação).

### 4.1 Cabeçalho e contexto (topo)

- Faixa superior (desenhada em `paintComponent`, como em `TelaRelatorioMissao`):
  - placa de título: `PORTO DE <NOME> - RESOLVER RUMOR` (rumor de porto) ou
    `MAR DE <ZONA> - RESOLVER RUMOR` (rumor de rastrear);
  - linha do capitão: `CAPITÃO <NOME>` + `NAVIO <TIPO> "<NOME>"` (lendo
    `recursos.capitao.nome`, `recursos.navio`);
  - à direita: `OURO DISPONÍVEL: <n>` (`recursos.ouro`, formatado com
    `EstiloComercioPorto.numero`) e
    `AÇÕES RESTANTES: <acoesRestantes>/<Turno.ACOES_PRINCIPAIS>`
    (`visaoPublica.acoesRestantes`).
- Nenhum custo extra: a tela não envia comando ao abrir além do comando de
  investigação; os valores do cabeçalho vêm do último estado autoritativo.

### 4.2 Bloco 1 — Carta do Rumor Revelado (pergaminho)

- Título da carta (`rumor.nome`; fallback `rumor.id`).
- Ilustração: recorte/área retangular com a arte de `mermar/arte/cartas_rumor.jpeg`
  (novo método em `ArtesMermar`, com cache, e fallback vetorial: pergaminho,
  selo de cera, anel de ouro). Nenhum texto novo é inventado.
- Campos (estilo `TelaRelatorioMissao.PainelCarta`, `desenharCampo`):
  - `REQUISITO:` — montado de `acao` + local + `pericia`:
    - porto: `Aportar em <porto> & Teste de <Perícia>`;
    - mar: `Rastrear no mar de <zona> & Teste de <Perícia>`;
    - usar os rótulos `Influência`/`Rastrear` como em
      `TelaRelatorioMissao.rotuloPericia`;
  - `RECOMPENSA SE VERDADEIRO:` — linhas derivadas de `rumor` (ver §5.2);
  - `NOTA:` — `NÃO descartar se bem-sucedido` quando
    `manterVisivelAposInvestigar`, senão `Descartar após resolver`.
- Selo `REVELADO` sobre a carta quando o resultado chegou; antes, mostrar
  "REVELANDO RUMOR...".
- Rumor placeholder: `rumor.texto` já traz `[placeholder]`; limpar o prefixo
  como `TelaRelatorioMissao.limparPlaceholder` e exibir uma linha discreta
  "conteúdo provisório (placeholder)" — não bloquear a tela (o servidor já
  recusa rumores sem dados mínimos).

### 4.3 Bloco 2 — Teste de Perícia (cartão escuro)

- Título: `TESTE DE PERÍCIA: <PERÍCIA>` (`teste.pericia`; fallback
  `rumor.pericia`).
- Área de dados: reutilizar o desenho compartilhado extraído de
  `TelaRelatorioMissao` (`DesenhoRelatorio`: `desenharDado`/`pips`/`caveira`,
  ver §6) com os `dados` do `teste`; cada dado rotula `SUCESSO`/`FALHA`; antes
  do resultado, "Rolando os dados...".
- Rodapé do bloco:
  - `Resultado: <sucessos> Sucesso(s) de <quantidadeDados> dados rolados.`
  - `Dificuldade: necessitava de pelo menos 1 Sucesso.` (constante do jogo:
    sucesso = ao menos 1 dado de sucesso, `Rolagem.sucesso()`).
  - Se houver modificadores, listar `teste.modificadores` (`descricao`, `valor`).
- Nenhum teste exigido (`dados` vazio, ex.: efeitos que dispensam Influência):
  "Nenhum teste era exigido por esta carta.".

### 4.4 Bloco 3 — Veredito e Desfecho (cartão escuro)

- Banner grande com faixa colorida (mesmo padrão do `PainelStatus`):
  - `>>> RUMOR VERDADEIRO! <<<` (`verdadeiro == true`);
  - `>>> RUMOR FALSO! <<<` (`verdadeiro == false`);
  - `>>> AGUARDANDO RESULTADO <<<`;
  - `>>> NÃO FOI POSSÍVEL RESOLVER <<<` (erro).
- Ícones/realces: medalhão de Ponto de Glória e pergaminho de Carta de Glória
  quando `gloriaGanha`/`cartaGloriaConcedida` — desenhados vetorialmente em
  `EstiloComercioPorto` (sem inventar arte).
- Lista de linhas de desfecho (§3.3/§3.4), com quebra de texto igual ao
  `PainelStatus`.

### 4.5 Rodapé

- Botão único `EstiloComercioPorto.BotaoPorto`:
  `CONFIRMAR E RETORNAR AO MAPA` (nome `"confirmarResolucaoRumor"`), ligado a
  `confirmar()` → `desativar()` (remove o `Ouvinte`) + `aoVoltar.run()`.
- Esc também confirma (copiar o `InputMap`/`ActionMap` de
  `TelaRelatorioMissao`).
- Label de feedback acima do botão: "Rolando os dados...", "Relatório pronto —
  confirme para voltar ao mapa.", erros do servidor.
- Fechar por X não se aplica (não é `JDialog`).

### 4.6 Paleta, fontes e arte

- Usar apenas `EstiloComercioPorto` (`MADEIRA_*`, `OURO`, `CREME`, `TINTA`,
  `PERGAMINHO`, `CARTAO_ESCURO`, `VERDE_OK`, `VERMELHO_ERRO`) e `fonte`/`fonteSans`.
- Fundo: `mermar/arte/arte_tabuleiro.jpeg` escurecido (igual a
  `TelaRelatorioMissao`), com fallback `pintarFundoMadeira`.
- Se a arte do mapa/carta não carregar, cair para os desenhos vetoriais.

### 4.7 Layout e redimensionamento

- `GridLayout(1,3)` dentro de um `PainelResolucao` com bordas (mesmo desenho de
  `TelaRelatorioMissao.PainelRelatorio`); `preferredSize` ~`1180x760`,
  mínimo ~`980x640`; `setBorder(EmptyBorder(72,24,14,24))`.
- Toda a pintura em `paintComponent` com `EstiloComercioPorto.preparar(g)` e
  `g.dispose()` em `finally`.

## 5. Contrato de dados

### 5.1 Extensões de servidor (aditivas, sem quebrar clientes)

Em `Partida.resolverInvestigacaoRumor` / `executarInvestigarRumorPorto` /
`executarInvestigacaoRumorNoMar`:

- `ResultadoInvestigacao` ganha: `boolean cartaMantida`, `boolean cartaDescartada`,
  `boolean gloriaGanha`, `boolean cartaGloriaConcedida`, `int ouroRecebido`,
  `String rumorNome` (ou o próprio `Rumor`).
- `extra` do comando ganha:
  - `rumor`: `rumor.paraJson()` (carta resolvida, para a tela);
  - `cartaMantida`, `cartaDescartada`;
  - `gloriaGanha` (resultado de `concederGloriaPublica` ou `false` em falha);
  - `cartaGloriaConcedida` (último `RegistroGloria.cartaConcedida` do motivo
    `RUMOR_VERDADEIRO`);
  - `ouroRecebido` (`rumor.recompensaOuro()` creditado).
- `ResolucaoRumor` (persistida em `recursos.resolucaoRumor`) ganha os mesmos
  campos + `rumor` (para reconexão e reabertura da tela sem o `ESTADO_PARTIDA`
  original). `paraJson()` atualizado.

Não há comando novo: a tela usa os comandos existentes
(`PORTO/RUMOR/INVESTIGAR` e `RASTREAR + investigarRumor`).

### 5.2 Composição de `RECOMPENSA SE VERDADEIRO` (sem inventar conteúdo)

Linhas montadas a partir de `rumor` (`Rumor.paraJson()`):
- `recompensaOuro > 0` → `<n> Ouro`;
- metadado `recompensa-carga` > 0 → `<n> Carta(s) de Carga`;
- metadados `opcao-1`/`opcao-2` (quando existirem) → `Escolha: <opcao1> ou <opcao2>`;
- metadado `efeito` / `texto` → descrição provisória do efeito;
- sempre: `+1 Ponto de Glória` e `Carta de Glória`.

## 6. Mudanças por arquivo

| Arquivo | Mudança |
| --- | --- |
| `plugin-mermar/src/main/java/com/dsg/nexusmod/mermar/TelaResolucaoRumor.java` (novo) | Tela conforme §4; listener de `BarramentoRede` (`ESTADO_PARTIDA`, `RESULTADO_COMANDO`, `ERRO`); processa resultado de `INVESTIGAR_RUMOR`; expõe getters para teste (`textoVeredito`, `dados`, `efeitosRelatados`, `botaoConfirmar`, `operacaoConfirmada`). |
| `.../DesenhoRelatorio.java` (novo) ou métodos em `EstiloComercioPorto` | Utilitário compartilhado com `desenharDado`, `desenharPips`, `desenharCaveira`, `quebrarTexto` extraídos de `TelaRelatorioMissao` (usado por `TelaRelatorioMissao`, `TelaResolucaoRumor` e `TelaResolucaoMissao`). |
| `.../dominio/Partida.java` | Campos aditivos de §5.1 em `ResultadoInvestigacao`, `extra` e `ResolucaoRumor`. |
| `.../MermarTelaController.java` | Campo `telaResolucaoRumor`; `abrirTelaResolucaoRumor(...)`; incluir em `voltarAoTabuleiro`, `fecharTelasDedicadas`, nas trocas de tela; novo callback `aoResolverRumor()` no `Ouvinte`; `telaRumor()` para teste. |
| `.../MenuAcoesFlutuante.java` | `Contexto` ganha `RumorMenu` (id, nome, local, acao, pericia, motivo de bloqueio, resolvível) + predicados `podeResolverRumorNoPorto()`, `podeResolverRumorNoMar()`, rótulo/motivo; item extra `RESOLVER RUMOR` no submenu `PORTO` (só se C1–C3) e no submenu `RASTREAR` (rumor `RASTREAR` na zona); `Ouvinte.aoResolverRumor()`; clique chama o callback. |
| `.../TabuleiroPanel.java` | Guardar `rumorSecreto` (e `resolucaoRumor`) a partir de `visaoPrivada.recursos`; preencher `RumorMenu` em `construirContextoMenu`; repassar `aoResolverRumor` ao controller; manter `atividadesPortoUtilizadas` para desabilitar quando `INVESTIGAR_RUMOR` já foi usado. |
| `.../AcoesPanel.java` | Alinhar os botões legados `investigarRumorPortoButton`/`investigarRumorMarButton` ao mesmo predicado (habilitar só no local correto) e acionar `abrirTelaResolucaoRumor` em vez de enviar direto; opcionalmente, expor `acionarResolverRumor()` para reutilizar o envio. |
| `.../PainelAcaoPortoModal.java` | Substituir/rotear o botão "Investigar rumor (porto)" para o novo fluxo (ou manter só "Obter rumor" e delegar a investigação ao menu). |
| `.../ArtesMermar.java` | Novo cache/recorte para `mermar/arte/cartas_rumor.jpeg` (ilustração da carta), com fallback nulo. |
| `plugin-mermar/README.md` | Listar a nova tela e o fluxo "Resolver Rumor". |

## 7. Testes (focados na mudança)

1. **Domínio** (`.../dominio/RumorTest.java` ou novo `InvestigacaoRumorTest.java`):
   - investigação no porto com sucesso mantém a carta visível quando
     `manter-visivel`, e o `extra` traz `rumor`, `cartaMantida=true`,
     `cartaDescartada=false`, `gloriaGanha=true`, `cartaGloriaConcedida`,
     `ouroRecebido`; a `resolucaoRumor` da visão privada persiste os campos.
   - falha: `sucesso=false`, `cartaDescartada=true`, `gloriaGanha=false`,
     `ouroRecebido=0`.
   - sucesso sem `manter-visivel`: `cartaDescartada=true`.
   - `RUMOR_LOCAL_INVALIDO` no porto errado e `RUMOR_ACAO_INVALIDA` no mar.
2. **Menu** (`MenuAcoesFlutuanteTest`):
   - submenu `PORTO` contém `RESOLVER RUMOR` quando `RumorMenu` casa local/ação;
   - **não** contém quando o rumor é de outro porto/zona, quando `!emPorto` ou
     quando `acao == RASTREAR`;
   - item desabilitado com motivo quando `INVESTIGAR_RUMOR` já usado ou rumor
     placeholder;
   - submenu `RASTREAR` contém `RESOLVER RUMOR` só com rumor `RASTREAR` na zona.
3. **Tela** (`TelaResolucaoRumorTest`, headless — sem `JDialog`/`UiHost`):
   - recebe `ESTADO_PARTIDA` com `recursos.rumor`, `ouro`, `capitao`, `navio`,
     `acoesRestantes` → título, requisito, perícia e cabeçalho corretos;
   - `RESULTADO_COMANDO` de sucesso com teste (`dados`) → `textoVeredito()=="SUCESSO"`,
     `dados` carregados, linhas de efeito contendo glória/carta de glória/destino
     da carta;
   - `RESULTADO_COMANDO` de falha → `"FALHA"`, linha "carta descartada";
   - `ERRO` → `"ERRO"` e feedback;
   - `botaoConfirmar` chama `aoVoltar` uma única vez e remove o `Ouvinte`.
4. **Controller** (`MermarTelaControllerTest`):
   - `abrirTelaResolucaoRumor` troca o centro e envia o comando de investigação
     (porto e mar);
   - confirmar/`voltarAoTabuleiro` devolve o tabuleiro; `fecharTelasDedicadas`
     remove a tela.

## 8. Documentação

- `plugin-mermar/README.md`: seção de telas/fluxos (incluir "Resolver Rumor").
- Comentários javadoc curtos nas classes novas/métodos públicos alterados.
- Não alterar textos de regra em `docs/plano-plugin-mermar/plano-jogo/*`.

## 9. Decisões em aberto (confirmar antes de codificar)

1. **Custo da ação**: o pedido diz "sem consumir ação extra se já estiver dentro
   da sessão de Aportar ou do Rastrear". Hoje no domínio a investigação no porto
   é uma atividade de porto própria (`INVESTIGAR_RUMOR`, consome a ação) e no
   mar consome 1 ação de `Rastrear`. O plano **mantém** as regras atuais e
   apenas não adiciona custo na tela. Se o produto quiser que a investigação use
   a mesma ação do Aportar/Rastrear que a originou, isso é mudança de regra em
   `Partida` (fora deste plano).
2. **Botões legados** (`AcoesPanel` / `PainelAcaoPortoModal`): manter
   (redirecionando para a nova tela) ou remover em favor do menu flutuante?
3. **Entrada pelo mar (Rastrear)**: incluir no mesmo plano (recomendado) ou
   restringir a tela apenas ao porto nesta entrega?
4. **Reabertura/reconexão**: a tela reabre automaticamente ao reconectar com
   `resolucaoRumor` pendente, ou só exibe resumo no `CartasJogadorPanel`?
5. **Texto da recompensa** de cartas placeholder: exibir `[placeholder]` + selo
   "provisório" (proposto) ou ocultar a seção?

## 10. Critérios de conclusão da implementação (obrigatório)

A implementação deste plano **não** está concluída enquanto os dois itens
abaixo não forem cumpridos:

1. **Testes passando:** executar `mvn -pl plugin-mermar test` (ou
   `mvn -pl plugin-mermar -am clean test` em clone limpo) e obter a suíte
   inteira verde — incluindo os novos testes de domínio, menu, tela e
   controller descritos em §7, sem regressão dos testes existentes.
2. **Commit local:** criar o commit **local** no Git com código, testes e
   documentação (`plugin-mermar/README.md`) juntos, por exemplo:
   `feat(plugin-mermar): tela Resolver Rumor — revelação, teste de perícia e desfecho`,
   com trailer
   `Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>`.
   É proibido `git push` (convenção do repositório: apenas commits locais).

Ao final, reportar: o que foi implementado, os comandos de teste executados e
o resultado, o hash do commit local e o que ficou pendente/bloqueado
(decisões de §9).
