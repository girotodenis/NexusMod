# Sessão 03 — Capitães, navios e comércio

> **Plano mestre:** [plano-implementacao-pendencias.md](../plano-implementacao-pendencias.md)
> · **Índice das sessões:** [README.md](README.md)

## Objetivo

Incorporar os catálogos de capitães, embarcações, carga, modificações, armas
especiais e fichas de demanda, e concluir as regras de comércio/portos que
dependem deles.

## Escopo

- **CM-02** — capitães (16).
- **CM-03** — embarcações (20).
- **CM-08** — cartas de carga (64).
- **CM-09** — modificações (16) — parte de catálogo/estaleiro; efeitos de
  combate em S06.
- **CM-10** — armas especiais (12) — parte de catálogo/tipo; efeitos de combate
  em S06.
- **CM-11** — fichas de demanda (24).
- **IM-05** — revelação de demanda/modificação.
- **IM-06** — descarte manual de carga excedente.
- **IM-07** — carga/demanda: classificação e esgotamento.
- **IM-08** — modificações: compra/redistribuição/elegibilidade.
- **IM-09** — armas especiais: tipo oficial.
- **IM-10** — navios: excedente de tripulação e valor.
- **IM-11** — recrutamento: tripulantes ao trocar por navio menor.
- **Backlog §7.1 (Capitães)** e **§7.6 (Navios)**.

## Fora do escopo

- Efeitos de combate de modificações/armas (S06).
- Missões, rumores, glória e especialistas (S04).
- Ataque mercante e fichas de mercador (S05).

## Pré-requisitos e bloqueios

- **S00:** decisões DR-01 e DR-04, conferência de CM-02/CM-03/CM-08..CM-11,
  CM-14 (direitos) e CM-15 (identidades).
- **S01:** infraestrutura de metadados/fixtures e isolamento de IM-05, IM-06,
  IM-10, IM-11.
- **S02:** CM-01 (portos/nacionalidades) para mapear `porto-origem`/nacionalidade
  de capitães e efeitos locais das modificações/fichas.

## Planos detalhados

### CM-02 — Capitães (16)

- **Fonte:** relatório §Catálogos (linha Capitães), §"Pendências que bloqueiam"
  item 3; [capitaes.md](../plano-jogo/capitaes.md).
- **Estado atual:** `capitaes.xml` tem 1 exemplo placeholder; `Catalogo` gera
  `CAP-PLACEHOLDER-01..16`; `carregarProvisorio()` atribui `P01..P16` e perícias
  2/2/2/2. `Capitao` já modela `id, nome, nacionalidade, portoOrigem, pericias,
  habilidadeEspecial, placeholder`.
- **Bloqueio/decisão:** os 16 valores existem em `capitaes.md`, mas ainda não
  conferidos; nacionalidade deve derivar do porto confirmado (não da cor da
  carta); 7 habilidades têm ambiguidade de texto (Sikuma, Gaspar de Rivera,
  Frederico de Silva, Alexandre Villon, Nicolas Jaurés, Percival Whitewood,
  Thomas Nelson); direitos pendentes.
- **Plano de implementação:**
  1. Modelar habilidade de capitão como código + parâmetros tipados no catálogo
     (sem texto livre executável) e registrar gancho correspondente em
     `GanchosPartida`/domínio quando a regra for confirmada.
  2. Só após conferência, substituir os placeholders por itens com
     `data-placeholder="false"`, `fonte` e os quatro atributos de `capitaes.md`.
  3. Mapear `porto-origem` para os IDs oficiais do mapa (CM-01) e derivar
     `nacionalidade` de `Porto.nacionalidade` (incluindo os capitães cujo porto
     ainda não tem nacionalidade confirmada — manter `DESCONHECIDA` nesses).
  4. Resolver as 7 ambiguidades com fonte autorizada e registrar decisão em
     `regras-e-mecanicas.md`; não automatizar habilidade sem confirmação.
  5. Restringir `carregarProvisorio()` a testes/perfil explícito; partida padrão
     passa a recusar capitão confirmado sem porto correspondente no tabuleiro.
- **Testes e aceite:** `CatalogoTest` valida 16 itens, limites 1..5, `fonte`
  obrigatório para item não placeholder; teste de derivação porto→zona→nação;
  aliases de tradução (Navegação/Náutica/Marinheiro; Rastrear/Exploração/Espiar)
  permanecem documentados apenas no refrão do catálogo.
- **Dependências:** CM-01, CM-14, decisões das habilidades (S00).

### CM-03 — Embarcações (20)

- **Fonte:** relatório §Catálogos (linha Embarcações), §"Pendências que
  bloqueiam" item 4, §07 (Navios); [navios.md](../plano-jogo/navios.md).
- **Estado atual:** `navios.xml` gera `NAV-PLACEHOLDER-01..20`;
  `NaviosIniciais.criarDoTipo` já usa escuna 2/2/2/1/4 e caravela 3/4/1/1/2 (e
  fragata/galeão/Man-o-War de `navios.md`) como placeholder.
- **Bloqueio/decisão:** conferir os 5 tipos/atributos e a correspondência das 20
  cartas com fonte autorizada; confirmar separadamente existência/limite de
  miniaturas (4 cartas por tipo não provam 4 miniaturas); direitos.
- **Plano de implementação:**
  1. Incorporar os 20 itens (4 escuna, 4 caravela, 4 fragata, 4 galeão,
     4 Man-o-War) em `navios.xml` com atributos de `navios.md` e `fonte` após
     conferência; manter `placeholder=true` até lá.
  2. Adicionar metadado opcional de miniaturas/disponibilidade (ex.:
     `miniaturas` no `<item>`/catálogo) para o inventário físico.
  3. Garantir que `NaviosIniciais` e o estaleiro (tabela 8.3) consumam o catálogo
     sem duplicar valores e mantenham limite máximo 5.
- **Testes e aceite:** `CatalogoTest` valida 20 itens/5 tipos e atributos;
  `EstaleiroTest` continua cobrindo preços 10/5 e 35/10 e Man-o-War não
  comprável/vendável.
- **Dependências:** CM-14; DR-02 (manobrabilidade) apenas para o uso em combate
  (S06).

### CM-08 — Cartas de carga (64)

- **Fonte:** relatório §Catálogos (linha Carga), §"Pendências que bloqueiam"
  item 2, §07 (mercadorias de carga/demanda), §09 (ataque mercante), §12
  (saque).
- **Estado atual:** 64 placeholders; `Catalogo` aceita `<mercadoria>` opcional
  (sem classificação, nenhuma carga casa demanda e preço normal 3 prevalece);
  `DetalhesCarta` aceita `saque-ouro`, `fuga`, `impacto-*`; ataque mercante sem
  metadados é bloqueado com `EFEITO_PLACEHOLDER`.
- **Bloqueio/decisão:** inventário integral ausente (nome, mercadoria,
  quantidade/cópias, ícones de impacto/fuga, valor de saque); direitos.
- **Plano de implementação:**
  1. Inventariar as 64 cartas em planilha/catálogo com `mercadoria`, ícones
     (`impacto-casco|carga|mastros|tripulacao|canhoes`), `fuga`, `saque-ouro`
     e multiplicidade.
  2. Classificar as mercadorias (alinhadas às fichas de demanda CM-11) e
     incorporar em `cartas.xml` com `fonte` após conferência.
  3. Ligar compra/venda/ataque/saque aos metadados conferidos; manter bloqueio
     quando faltar classificação.
- **Testes e aceite:** `CatalogoTest` valida 64 itens e classificação; testes de
  comércio com demanda e ataque mercante usam fixture própria e depois o
  catálogo; carga sem metadado continua bloqueada.
- **Dependências:** CM-11, DR-01, IM-07, IM-17 (S05), CM-14.

### CM-09 — Modificações (16)

- **Fonte:** relatório §Catálogos, §07 (Modificações), §11 (Puas e modificações).
- **Estado atual:** 16 placeholders; `TipoModificacao` tem os oito efeitos
  gerais da tabela 8.4; compra é recusada com `MODIFICACAO_PENDENTE` sem
  classificação; `PUAS` já é oferecida após fuga.
- **Bloqueio/decisão:** efeitos individuais e exceções locais das 16 cartas;
  detalhes de `CASCO_REFORCADO`, `CANHOES_GIRATORIOS`, `ARMAS_DE_LONGO_ALCANCE`
  (tratados em S06); critérios oficiais de elegibilidade e redistribuição.
- **Plano de implementação:**
  1. Incorporar as 16 cartas com `<modificacao>` (tipo) e `fonte`; adicionar
     metadados de exceção local quando confirmados.
  2. Implementar os efeitos de combate confirmados (ver IM-23, S06) e o
     critério oficial de redistribuição ao vender/afundar/abandonar.
  3. Manter `MODIFICACAO_PENDENTE` para carta sem classificação.
- **Testes e aceite:** `EstaleiroTest` cobrindo compra/venda/redistribuição e
  `CombateNavalTest` para as modificações de combate implementadas.
- **Dependências:** CM-01 (exceções locais), IM-08, IM-23 (S06), CM-14.

### CM-10 — Armas especiais (12)

- **Fonte:** relatório §Catálogos, §07, §09 (ataque mercante), §11 (armas).
- **Estado atual:** 12 placeholders; id da carta funciona provisoriamente como
  tipo; `ArmasEspeciais` classifica por código/id/texto confirmado (ganchos,
  correntes, estilhaços); efeitos individuais pendentes.
- **Bloqueio/decisão:** nomes, tipos e efeitos individuais oficiais; direitos.
- **Plano de implementação:**
  1. Inventariar as 12 armas (nome, tipo/efeito, custo, janela, restrições) e
     incorporar em `cartas.xml`/`fichas.xml` com `fonte` após conferência.
  2. Trocar o id provisório por tipo oficial em `ArmasEspeciais` e no
     estaleiro/porto.
  3. Implementar os efeitos confirmados nas janelas de combate/ataque mercante
     (combate em S06; ataque mercante em S05).
- **Testes e aceite:** `ArmasEspeciais` e `CombateNavalTest`/ataque mercante com
  fixtures; genérica continua só com conversão falha→sucesso.
- **Dependências:** CM-08 (ataque mercante), IM-09, CM-14.

### CM-11 — Fichas de demanda (24)

- **Fonte:** relatório §Catálogos (linha Fichas de demanda), §07 (mercadorias de
  carga e demanda).
- **Estado atual:** 24 fichas `FICHA-DEMANDA-01..24` ainda placeholder, com
  `<mercadoria>` provisória (3 cópias de cada uma das 8 mercadorias de carga,
  alinhada aos tokens de `carga.jpeg`); demandas sempre públicas no
  `plugin-mermar`; venda em demanda já casa mercadoria.
- **Bloqueio/decisão:** valores/posições oficiais e confirmação das mercadorias
  das 24 fichas; direitos.
- **Plano de implementação:**
  1. Inventariar as 24 fichas (mercadoria, valor, posição/distribuição) e
     preencher `<item>` com `<mercadoria>` e `fonte` após conferência.
  2. Ligar demanda à compra/venda e aos efeitos locais (ex.: Havana 7 ouros,
     Petite Goave, etc. quando confirmados).
- **Testes e aceite:** `CatalogoTest` valida 24 fichas; testes de comércio
  usando fixture com mercadoria artificial continuam passando.
- **Dependências:** CM-08, DR-01, IM-07, CM-14.

### IM-05 — Revelação de demanda/modificação

- **Fonte:** relatório §07.
- **Estado:** atracar no porto e abrir ação de porto revelam a modificação
  publicamente para todos os jogadores; a demanda é revelada ao abrir a ação.
  Pendência: confirmar se demanda deve permanecer oculta até a venda.
- **Decisão necessária:** regra de revelação (S00).
- **Plano:** aplicar a política confirmada no ponto isolado na S01 e testar as
  duas hipóteses; ajustar visão privada/pública.
- **Aceite:** teste cobre revelação/mantida oculta conforme decisão.

### IM-06 — Descarte manual de carga excedente

- **Fonte:** relatório §06.
- **Estado:** ao sair do porto, descarta automaticamente o excedente mantendo as
  primeiras cartas; escolha manual pendente.
- **Plano:** aplicar a regra confirmada; substituir descarte automático por
  janela de decisão quando a regra confirmar escolha manual; enquanto isso
  manter o padrão determinístico.
- **Aceite:** `MovimentoTest` cobrindo limite e ordem.

### IM-07 — Carga/demanda: classificação e esgotamento

- **Fonte:** relatório §07.
- **Estado:** compra consulta 6 cartas secretas (3 no turno seguinte no mesmo
  porto), substitui cartas em demanda, revela só ao comprador e não pode
  ultrapassar a capacidade disponível do navio; venda em demanda
  troca ficha pela reserva e bloqueia novas vendas no turno; reserva esgotada
  deixa porto sem demanda (regra pendente); cargas vendidas/não compradas vão
  ao descarte e embaralham quando acaba.
- **Plano:** após CM-08/CM-11, aplicar classificação e valores oficiais; definir
  regra de esgotamento; ajustar compra/venda/descarte; cobrir com
  `ComercioPortoTest`.
- **Dependências:** CM-08, CM-11, DR-01, IM-05.

### IM-08 — Modificações: compra/redistribuição/elegibilidade

- **Fonte:** relatório §07.
- **Estado:** compra por tipo via `<modificacao>`; sem classificação recusa
  `MODIFICACAO_PENDENTE`; redistribuição coloca no primeiro porto sem ficha
  disponível; exceções locais/elegibilidade pendentes.
- **Plano:** após CM-09/CM-01, aplicar exceções locais e critérios oficiais;
  criar teste de redistribuição com múltiplos portos.

### IM-09 — Armas especiais: tipo oficial

- **Plano:** após CM-10, substituir id provisório por tipo oficial e validar
  limite de uma por tipo; cobrir `EstaleiroTest`.

### IM-10 — Navios: excedente de tripulação e valor

- **Fonte:** relatório §07.
- **Estado:** venda ajusta +1 por modificação e −1 por dano (exceto tripulação);
  compra de outro navio vende/abandona o anterior e limita tripulação à
  capacidade nova.
- **Decisão necessária:** regra do excedente de tripulação e exceções de valor
  (S00).
- **Plano:** aplicar a decisão no ponto isolado na S01 e cobrir
  `EstaleiroTest`/`RecrutamentoTest`.

### IM-11 — Recrutamento: tripulantes ao trocar por navio menor

- **Fonte:** relatório §07.
- **Estado:** sucesso completa tripulação até capacidade sem custo; falha
  contrata 2 ouros por tripulante (vagas restantes), limitado ao ouro e à
  capacidade.
- **Decisão necessária:** detalhes de tripulantes perdidos ao trocar por navio
  menor (S00).
- **Plano:** após decisão, ajustar troca de navio e cobrir testes.

## Backlog de conferência — Capitães (§7.1)

| Carta | Pendência a confirmar |
|---|---|
| Sikuma | Abrangência de "piratas" e momento da decisão de repetir dados de Rastrear. |
| Gaspar de Rivera | "Ausência de recompensas" vs "vantagem"; a quem se refere; qual navio espanhol aciona. |
| Frederico de Silva | Se a repetição em Influência cobre todos os dados ou seleção. |
| Alexandre Villon | Resultado de falha no teste de Influência e restrições adicionais. |
| Nicolas Jaurés | Janela exata para ganhar a carta de carga adicional em portos franceses. |
| Percival Whitewood | Interação da carta extra de 1 ouro com oferta e preço das mercadorias. |
| Thomas Nelson | Momento da escolha e interação com o limite de cartas de glória. |

Demais pendências: nacionalidade derivada do porto confirmado e direitos.

## Backlog de conferência — Navios (§7.6)

- **Navios (CM-03):** conferir 20 cartas/5 tipos; confirmar miniaturas e
  direitos. Não há pendência individual de efeito nas cartas.

## Registro de execução (21/12/2026)

Executado conforme o protocolo: S00, S01 e S02 estão concluídas, mas as
decisões DR-01/DR-04/IM-05/IM-06/IM-10/IM-11 seguem formalmente bloqueadas e
CM-02/CM-03/CM-08..CM-11 não foram conferidos/autorizados. Portanto nenhum
item foi marcado `data-placeholder="false"` e os efeitos sem confirmação
seguiram bloqueados. O detalhamento está no
[relatório de pendências](../relatorio-pendencias-conteudo.md#sessão-03--capitães-navios-e-comércio-registro).

### CM-02 — Capitães

- `capitaes.xml` transcreve os 16 capitães de [capitaes.md](../plano-jogo/capitaes.md)
  como placeholder (`CAP-01..16`), com nome, quatro atributos e porto em ids
  `P01..P16` do mapa.
- `Catalogo` resolve `porto-origem` (id/nome) no `MapaCatalogo` e deriva a
  nacionalidade da zona/porto; habilidades viraram `HabilidadeCapitao` com
  `codigo`, parâmetros e `confirmado="false"` (sem gancho/efeito). As 7
  habilidades ambíguas registram `confirmacao-pendente`.
- `carregarProvisorio()` preserva as perícias de `capitaes.md` e só aplica
  2/2/2/2 quando o capitão placeholder está sem perícias.

### CM-03 — Embarcações

- `navios.xml` transcreve os 5 tipos × 4 cartas (20 itens placeholder) com os
  atributos de [navios.md](../plano-jogo/navios.md); `<miniaturas>` não é
  preenchido (quantidade de cartas não prova miniaturas).
- `Catalogo.navioPorTipo` e `NaviosIniciais.criar/criarDoTipo(..., Catalogo)`
  fazem preparação e estaleiro consumirem o catálogo; o fallback fixo ficou
  restrito a NPC/testes e coberto pelos testes.

### CM-08 — Carga (inventário completo)

- [carga.md](../plano-jogo/carga.md) traz as 64 cartas
  (`mercadoria - valor de saque - ícone`); todas foram incorporadas como
  `CARTA-CARGA-01..64` placeholder com mercadoria (`COMIDA`, `ESPECIARIAS`,
  `TECIDOS`, `RUM`, `TABACO`, `CACAU`, `MADEIRA`, `ACUCAR`), `saque-ouro` e
  fuga/impacto (`casto` transcrito como casco).
- Ataque mercante continua bloqueado (`EFEITO_PLACEHOLDER`) para carga não
  confirmada; classificação alinhada às fichas de demanda segue pendente (CM-11).

### CM-09, CM-10, CM-11 e IM-05..IM-11

- **CM-09/CM-11:** modificações (16) continuam placeholder sem classificação
  confirmada (`MODIFICACAO_PENDENTE`); demandas (24) têm mercadoria provisória
  para exibir token/nome e casar demanda, ainda sem confirmação oficial.
- **CM-10/IM-09:** `ArmasEspeciais.classificar` prioriza `arma-tipo` do catálogo
  e o estaleiro compara o tipo classificado (com id provisório como fallback)
  para o limite de uma arma por tipo; nomes/efeitos individuais seguem pendentes.
- **IM-05/IM-06/IM-10/IM-11:** decisões bloqueadas na S00; políticas isoladas e
  testes das hipóteses preservados.
- **IM-07/IM-08:** classificação de carga parcial, regra de esgotamento
  preservada (sem decisão DR-04) e novo teste de redistribuição multi-porto.

### Testes

- `CatalogoSessao03Test` (capitães/porto→zona→nação, embarcações e consumo do
  catálogo, carga parcial, tipo oficial de arma), novos casos em `EstaleiroTest`
  e ajustes em `CatalogoTest`, `CatalogoMetadadosTest`,
  `JogabilidadePlaceholderRedeTest` e `RecompensaPremioTest`.
- `mvn -pl plugin-mermar test`: **264 testes verdes** (257 anteriores + 7).

## Critérios de pronto da sessão

- [ ] `capitaes.xml`, `navios.xml`, `cartas.xml` (CARGA/MODIFICACAO/
      ARMA_ESPECIAL), `fichas.xml` (DEMANDA) incorporam o conteúdo conferido
      com `fonte` e `data-placeholder="false"` — **bloqueado** por S00/CM-14;
      capitães, navios e 17 cargas foram transcritos como placeholder e
      modificações/armas/demandas seguem sem classificação confirmada.
- [x] Nacionalidade/porto de capitães derivados do mapa (provisoriamente a
      partir do `mapa.xml` ainda placeholder; nacionalidade oficial depende de
      CM-01).
- [ ] IM-05..IM-11 aplicados conforme decisões — **bloqueado** por DR-01/DR-04
      e decisões da S00; IM-07/IM-08/IM-09 avançaram no que é executável com
      testes verdes.
- [x] Habilidades/cartas sem confirmação permanecem explicitamente bloqueadas
      (`confirmado="false"`, `data-placeholder="true"` e
      `EFEITO_PLACEHOLDER`/`MODIFICACAO_PENDENTE`).
- [x] `mvn -pl plugin-mermar test` verde (264 testes).

## Encerramento da sessão (obrigatório)

1. **Testar:** `mvn -pl plugin-mermar test`.
2. **Revisar:** `git status` e `git diff`; sem artefatos de build/logs/banco.
3. **Commit local:** adicionar os arquivos da sessão e criar commit local
   (`feat(plugin-mermar): ...`). Nunca executar `git push`.
4. **Registrar bloqueios:** anotar no relatório o que continuar pendente de
   conteúdo/decisão.
