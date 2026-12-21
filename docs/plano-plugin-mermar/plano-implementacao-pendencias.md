# Plano de implementação das pendências de conteúdo — Mermar

> **Base:** [relatorio-pendencias-conteudo.md](relatorio-pendencias-conteudo.md) (635 linhas,
> estado pós-fase 14 + controles de jogo) e verificação dos catálogos
> [capitaes.md](plano-jogo/capitaes.md), [eventos.md](plano-jogo/eventos.md),
> [gloria.md](plano-jogo/gloria.md), [missoes.md](plano-jogo/missoes.md),
> [navios.md](plano-jogo/navios.md), [regras-e-mecanicas.md](plano-jogo/regras-e-mecanicas.md),
> [rumores.md](plano-jogo/rumores.md) e [zonas-e-vizinhos.md](plano-jogo/zonas-e-vizinhos.md).
>
> **Natureza deste documento:** plano de execução. Ele **não** declara conteúdo
> conferido, não resolve divergências de regra e não altera o estado de
> placeholder do catálogo. Toda decisão de conteúdo continua exigindo fonte
> autorizada ou decisão explícita do responsável, conforme a seção 19 de
> [regras e mecânicas](plano-jogo/regras-e-mecanicas.md).

## 1. Resumo executivo

- **Estado atual:** 343 itens oficiais estão em placeholder (12 famílias de
  catálogo); o plugin usa `Catalogo.carregarProvisorio()` (portos `P01..P16` e
  perícias 2/2/2/2 não oficiais) para o protótipo. A suíte tem **233 testes
  verdes** e o build/hot deploy passaram.
- **Bloqueios externos (não resolvíveis só com código):** catálogo do mapa;
  conferência autorizada dos catálogos; direitos de uso/distribuição; decisões
  da seção 19 (preço de compra, manobrabilidade, quantidade de jogadores,
  esgotamento/colisão de efeitos) e as ambiguidades individuais das cartas.
- **Trabalho executável no repositório antes dessas confirmações:** ampliar o
  modelo de metadados/fixtures, fechar lacunas de UI/rede sem inventar regra,
  preparar a troca do perfil provisório e a topologia oficial, e consolidar os
  testes de bloqueio (`EFEITO_PLACEHOLDER`, `MODIFICACAO_PENDENTE`, etc.).
- **Ordem recomendada:** (1) decisões e conteúdo autorizado; (2) evolução do
  modelo de catálogo/metadados + fixtures; (3) incorporação por família;
  (4) remoção do perfil provisório; (5) UI restante e validação manual em dois
  dispositivos.

### 1.1 Classes de pendência

| Classe | Significado | Ação típica |
|---|---|---|
| `CONTEUDO` | Falta dado conferido/autorizado (mapa, cartas, fichas, atributos). | Obter/confirmar fonte e incorporar item com `fonte` e `data-placeholder="false"`. |
| `DECISAO` | Regra/produto em aberto (seção 19 ou ambiguidade de carta). | Registrada divergência; responsável decide; documentar em `regras-e-mecanicas.md`. |
| `DIREITOS` | Licença de uso/distribuição não comprovada. | Não incorporar material protegido; registrar autorização. |
| `CODIGO` | Implementável no repositório usando metadados/fixtures, sem inventar regra. | Estender domínio, catálogo, UI, rede e testes. |
| `VALIDACAO` | Depende de ambiente externo (duas máquinas físicas, etc.). | Executar checklist manual e registrar evidência. |

### 1.2 Convenção dos planos

Cada item traz: **Fonte**, **Estado atual**, **Bloqueio/decisão**, **Plano de
implementação**, **Testes e aceite** e **Dependências**. Os caminhos de código
são relativos à raiz do repositório; os testes citados pertencem a
`plugin-mermar/src/test/java/com/dsg/nexusmod/mermar/dominio/` salvo indicação
contrária.

## 2. Verificação dos oito catálogos

| Arquivo | O que contém | Pendências que alimentam o plano |
|---|---|---|
| [capitaes.md](plano-jogo/capitaes.md) | 16 capitães (porto, 4 atributos, habilidade resumida) | Nacionalidade derivada do porto; 7 habilidades ambíguas; direitos; conferência dos 16. |
| [navios.md](plano-jogo/navios.md) | 5 tipos, 20 cartas (4 cada), atributos e preços | Conferência dos tipos/atributos; correspondência das 20 cartas; miniaturas; direitos. |
| [eventos.md](plano-jogo/eventos.md) | 16 eventos (E01–E16) + 18 NPCs (N01–N18) | Pendências por evento (guerra, clemência, San Juan, muito quieto, praga, tempestades); N05/N09 duplicados; "final do turno"; direitos. |
| [gloria.md](plano-jogo/gloria.md) | 70 cartas (54 efeitos + 16 especialistas) | Pendências individuais (G01..G70); Adrien van Obdam em G56/G57; G63; baralho esgotado; direitos. |
| [missoes.md](plano-jogo/missoes.md) | 25 missões | 23 cartas com pendência individual; baralho esgotado; conflitos; direitos. |
| [rumores.md](plano-jogo/rumores.md) | 25 rumores (24 efeitos; R10/R14 repetem Cores falsas) | 23 cartas com pendência individual; contradição símbolo/texto em R20/R21; direitos. |
| [regras-e-mecanicas.md](plano-jogo/regras-e-mecanicas.md) | Regras consolidadas + seção 19 | Decisões de regra (preço, manobra, jogadores, esgotamento, etc.). |
| [zonas-e-vizinhos.md](plano-jogo/zonas-e-vizinhos.md) | 17 zonas, portos, nacionalidades, efeitos parciais | Adjacências/direções não conferidas; efeitos locais faltantes; inconsistências de grafia e Maracaibo. |

### 2.1 Inconsistências já observadas (registrar e confirmar)

1. **Mapa:** `Trinidade`, `Mar do Carige`, `Mar do caribe`, `Totuga`, `Base-Terre`;
   vizinhança `O - Petite Goave` repetida em Santo Domingo; `Maracaibo` aparece
   nos portos espanhóis, mas não entre as 17 zonas da tabela.
2. **Eventos/NPCs:** N05 e N09 têm o mesmo nome "Laurens de Graaf" com locais e
   atributos diferentes.
3. **Glória:** Adrien van Obdam aparece em G56 (comissário) e G57 (médico);
   G63 (carpinteiro Andrew Cobb) descreve repetição de Navegação de mestre em
   velejar; G55/G56 mencionam efeito negativo com negação duvidosa.
4. **Rumores:** R20 e R21 mostram símbolo visual de ação de porto junto de texto
   de Rastrear no mar.
5. **Capitães:** Gaspar de Rivera diverge entre versões ("vantagem" vs
   "recompensas").

## 3. Matriz mestre de pendências

### 3.1 Conteúdo e catálogos

| ID | Pendência | Classe | Fonte principal | Fase afetada |
|---|---|---|---|---|
| CM-01 | Mapa oficial: 17 zonas, adjacências, direções, portos, nacionalidades, efeitos, zona sem porto | `CONTEUDO` | relatório §Mapa; zonas-e-vizinhos.md | 04–06, 09–10 |
| CM-02 | Capitães: 16 atributos/habilidades/nacionalidades | `CONTEUDO`/`DIREITOS` | capitaes.md | 02, 04, 06 |
| CM-03 | Embarcações: 5 tipos, 20 cartas, atributos, miniaturas | `CONTEUDO` | navios.md | 02, 04, 07 |
| CM-04 | Eventos: 34 cartas (16 eventos + 18 NPCs) | `CONTEUDO` | eventos.md | 10 |
| CM-05 | Glória: 70 cartas (54 efeitos + 16 especialistas) | `CONTEUDO` | gloria.md | 08, 11 |
| CM-06 | Missões: 25 cartas | `CONTEUDO` | missoes.md | 08 |
| CM-07 | Rumores: 25 cartas | `CONTEUDO` | rumores.md | 08 |
| CM-08 | Carga: 64 cartas (inventário, mercadoria, saque, ícones) | `CONTEUDO` | relatório §Catálogos, §07, §09 | 07, 09, 12 |
| CM-09 | Modificações: 16 cartas e exceções locais | `CONTEUDO` | relatório §07, §11 | 07, 11 |
| CM-10 | Armas especiais: 12 cartas | `CONTEUDO` | relatório §07, §11 | 07, 11 |
| CM-11 | Fichas de demanda: 24 | `CONTEUDO` | relatório §Catálogos | 05, 07 |
| CM-12 | Fichas de mercador: 17 | `CONTEUDO` | relatório §Catálogos, §09 | 09 |
| CM-13 | Fichas de recompensa: 20 | `CONTEUDO` | relatório §Catálogos, §05, §09 | 05, 09, 11 |
| CM-14 | Direitos de uso/distribuição | `DIREITOS` | relatório §Pendências 5; PDFs | 02, 14 |
| CM-15 | Identidades duplicadas/grafias divergentes | `DECISAO` | capitaes/eventos/gloria/rumores/zonas | 02, 08, 10 |

### 3.2 Decisões de regra (seção 19 e correlatas)

| ID | Pendência | Classe | Fonte |
|---|---|---|---|
| DR-01 | Interpretação do preço de compra (`OFERTA` vs `COMPRA`) | `DECISAO` | regras §19; relatório §07 |
| DR-02 | Manobrabilidade (diferença ≥ 2 provisória) | `DECISAO` | regras §19; relatório §11 |
| DR-03 | Quantidade de jogadores (mín./máx.) | `DECISAO` | regras §19; relatório §03/§04 |
| DR-04 | Esgotamento de baralhos e colisão de janelas/efeitos | `DECISAO` | regras §19; relatório §08–§13 |
| DR-05 | Elegibilidade de prêmio por guerra/nação pagadora | `DECISAO` | relatório §09 |
| DR-06 | Limites de saque e momento do navio do sucessor | `DECISAO` | relatório §12 |
| DR-07 | Limites de gasto do ouro enterrado e exceções locais de enterro | `DECISAO` | relatório §13 |
| DR-08 | Regra exata de Port Royal e exceções de porto proibido | `DECISAO` | relatório §06, §09 |

### 3.3 Pendências de implementação por fase

| ID | Pendência | Classe | Fonte |
|---|---|---|---|
| IM-01 | Topologia oficial no `Tabuleiro` (substituir anel placeholder) | `CODIGO` | relatório §05 |
| IM-02 | Preparação: distribuição inicial e locais das missões | `CODIGO` | relatório §04 |
| IM-03 | Remover perfil provisório (`P01..P16`, 2/2/2/2) | `CODIGO` | relatório §04/§14 |
| IM-04 | Trilhas de recompensas/mercadores placeholder | `CODIGO` | relatório §05/§09 |
| IM-05 | Revelação pública de demanda/modificação ao abrir porto | `DECISAO` | relatório §07 |
| IM-06 | Descarte manual de carga excedente ao sair do porto | `DECISAO` | relatório §06 |
| IM-07 | Carga/demanda: classificação de mercadoria, esgotamento e venda | `CODIGO` | relatório §07 |
| IM-08 | Modificações: classificação, compra, redistribuição, elegibilidade | `CODIGO` | relatório §07 |
| IM-09 | Armas especiais: tipo oficial em vez de id provisório | `CODIGO` | relatório §07/§11 |
| IM-10 | Navios: excedente de tripulação na troca e exceções de valor | `DECISAO` | relatório §07 |
| IM-11 | Recrutamento: tripulantes perdidos ao trocar por navio menor | `DECISAO` | relatório §07 |
| IM-12 | Missões: metadados e automação individual | `CODIGO` | relatório §08 |
| IM-13 | Rumores: metadados e automação individual | `CODIGO` | relatório §08 |
| IM-14 | Glória: metadados e efeitos individuais | `CODIGO` | relatório §08/§11 |
| IM-15 | Especialistas: efeitos, destino da carta e distribuição | `CODIGO` | relatório §08 |
| IM-16 | Limites especiais (ex.: Navio fantasma) e janelas reativas | `CODIGO` | relatório §08 |
| IM-17 | Rastreio/mercantes: fichas placeholder bloqueiam ataque | `CODIGO` | relatório §09 |
| IM-18 | Ataque mercante: escolha manual de cargas excedentes | `DECISAO` | relatório §09 |
| IM-19 | Recompensas: trilha placeholder e nacionalidades de zona | `CODIGO` | relatório §09 |
| IM-20 | Eventos: regras provisórias (6 grupos) | `DECISAO`/`CODIGO` | relatório §10 |
| IM-21 | NPCs: pilha e momento de retorno após derrota | `DECISAO` | relatório §10 |
| IM-22 | ControleNpc: escolha digital, disputa e reconexão | `DECISAO` | relatório §10/§11 |
| IM-23 | Combate: modificações `CASCO_REFORCADO`, `CANHOES_GIRATORIOS`, `ARMAS_DE_LONGO_ALCANCE` | `DECISAO`/`CODIGO` | relatório §11 |
| IM-24 | Combate: repetição parcial de dados na janela digital | `CODIGO` | relatório §11 |
| IM-25 | Combate: cartas de glória reativas específicas | `CODIGO` | relatório §11 |
| IM-26 | Saque: seleção item a item apenas no domínio | `CODIGO` | relatório §12/§14 |
| IM-27 | Vitória: gasto do ouro enterrado por local/tipo e exceções | `DECISAO` | relatório §13 |
| IM-28 | Sala: descoberta automática | `DECISAO` | relatório §03 |
| IM-29 | Sala: perda definitiva do anfitrião (migração) | `DECISAO` | relatório §03/§14 |
| IM-30 | Sala: abandono permanente de jogador | `DECISAO` | relatório §03/§14 |
| IM-31 | Sala: persistência de sessão em disco | `DECISAO` | relatório §03/§14 |
| IM-32 | UI: seleção guiada de alvos/armas/especialistas/saque | `CODIGO` | relatório §14 |
| IM-33 | Validação manual em dois dispositivos físicos | `VALIDACAO` | relatório §14 |

---

## 4. Planos detalhados — conteúdo e catálogos

### CM-01 — Catálogo oficial do mapa

- **Fonte:** relatório §Mapa, §Preparação, §Tabuleiro, §Rodadas, §Rastreio e
  §Pendências que bloqueiam item 1; [zonas-e-vizinhos.md](plano-jogo/zonas-e-vizinhos.md);
  [regras-e-mecanicas.md](plano-jogo/regras-e-mecanicas.md) §19 (Mapa).
- **Estado atual:** `Tabuleiro.criarTopologiaPlaceholder()` (e a topologia em
  anel `Z01..Z17`, portos `P01..P16`, `Z17` sem porto, `Nacao.DESCONHECIDA`,
  fichas `placeholder=true`) é usada em preparação, tabuleiro e visões;
  `VisaoPublica` expõe `mapaPlaceholder=true`/`avisoMapa` e o Java2D exibe
  `MAPA PLACEHOLDER`. O domínio só tem esqueleto `Nacao`/`ZonaMaritima`/`Porto`.
- **Bloqueio/decisão:** faltam as 17 adjacências confirmadas (vizinho por lado,
  letra N/S/L/O impressa, destino da borda), porto/nacionalidade de cada zona,
  efeitos locais e a identificação da zona sem porto. A própria planilha declara
  que a coluna de vizinhos não substitui a leitura do tabuleiro original.
- **Plano de implementação:**
  1. Transformar `zonas-e-vizinhos.md` em fonte estruturada (por zona: `id`,
     nome, porto, nacionalidade, lista `(borda, direcao, zonaVizinha)` e efeito
     local) e validar simetria das adjacências nos dois sentidos.
  2. Criar `plugin-mermar/src/main/resources/mermar/catalogos/mapa.xml`
     (`data-placeholder="true"` até conferência, com `fonte` obrigatório ao
     deixar de ser placeholder) e fazer `Catalogo`/`Tabuleiro` consumirem-no.
  3. Corrigir/registrar as inconsistências de §2.1: `Trinidade`→`Trinidad`,
     `Mar do Carige`/`Mar do caribe`→`Mar do Caribe`, `Totuga`→`Tortuga`,
     `Base-Terre`→`Basse-Terre`, linha duplicada em Santo Domingo e `Maracaibo`
     fora das 17 zonas.
  4. Substituir a topologia placeholder por `Tabuleiro.criarTopologiaOficial()`,
     mantendo a placeholder apenas como fixture de testes; derivar
     `mapaPlaceholder`/`avisoMapa` da origem do catálogo.
  5. Incorporar os efeitos locais já parciais de Nassau, Havana, Old Providence,
     Tortuga e Port Royal e registrar os 12 "não confirmados" até obter fonte.
  6. Fazer `nacaoDaZona`/`definirNacaoZona` e a proibição de porto por recompensa
     consumirem nacionalidades oficiais, mantendo o gancho de exceções.
- **Testes e aceite:** `TabuleiroTest` cobre simetria de adjacências, zona sem
  porto, direção↔vizinho, nacionalidade e efeitos locais; `CatalogoTest`
  continua gerando placeholder quando faltar fonte/confirmação; UI só mostra
  `MAPA PLACEHOLDER` enquanto houver placeholder.
- **Dependências:** conferência visual do tabuleiro; alimenta CM-02 (portos),
  IM-01, IM-02, IM-19 e DR-08.

### CM-02 — Capitães (16)

- **Fonte:** relatório §Catálogos (linha Capitães), §"Pendências que bloqueiam"
  item 3; [capitaes.md](plano-jogo/capitaes.md).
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
- **Dependências:** CM-01, CM-14, DR-xx das habilidades.

### CM-03 — Embarcações (20)

- **Fonte:** relatório §Catálogos (linha Embarcações), §"Pendências que
  bloqueiam" item 4, §07 (Navios); [navios.md](plano-jogo/navios.md).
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
- **Dependências:** CM-14; DR-02 (manobrabilidade) apenas para o uso em combate.

### CM-04 — Eventos (34)

- **Fonte:** relatório §Catálogos, §10 (Eventos implementados e bloqueios);
  [eventos.md](plano-jogo/eventos.md).
- **Estado atual:** 34 cartas (16 eventos + 18 NPCs) em placeholder;
  `DetalhesCarta`/`EventoDetalhes` já aceitam metadados opcionais (`momento`,
  `manter`, `<ativacao>`, `<npc>`, `<parametro>`), usados só em fixtures.
- **Bloqueio/decisão:** conteúdo autorizado das 34 cartas; pendências por efeito
  (ver IM-20); N05/N09 duplicados; "final do turno" da carta = final da rodada
  (confirmar); grafia de nomes; direitos.
- **Plano de implementação:**
  1. Consolidar um schema de fixture por carta com os campos já lidos
     (`efeito`, `momento`, `manter`, ativações ordenadas, `entradaNpc` com
     capitão/categoria/navegação/rastrear/liderança/zona/rodada/embarcação).
  2. Incorporar E01–E16 (efeito, ativações da esquerda para a direita) e
     N01–N18 (capitão, embarcação, zona, atributos) em `cartas.xml` com `fonte`
     e `data-placeholder="false"` somente após conferência; registrar a
     divergência N05/N09 até decisão.
  3. Adicionar ao catálogo o metadado de tempo oficial quando confirmado
     ("final do turno" vs "final da rodada") e ajustar `MomentoEvento`.
  4. Implementar os efeitos listados em IM-20 conforme as decisões.
- **Testes e aceite:** `EventoNpcTest` cobrindo cada carta confirmada e cada
  bloqueio de placeholder; teste de ativação ordenada; teste de entrada de NPC
  no fim da rodada indicada; `CatalogoTest` para 34 itens/famílias.
- **Dependências:** IM-20, IM-21, CM-15, CM-14.

### CM-05 — Glória (70)

- **Fonte:** relatório §Catálogos, §08 (Glória/Especialistas), §11 (cartas de
  reação); [gloria.md](plano-jogo/gloria.md).
- **Estado atual:** 70 placeholders; única carta com efeito individual
  implementado é `NAVEGAR_PERFEITAMENTE` (fixture); demais usam
  `EFEITO_PLACEHOLDER` ou `EFEITO_NAO_IMPLEMENTADO`; limite de mão 4 e janelas
  de uso já validados.
- **Bloqueio/decisão:** 54 efeitos + 16 especialistas individuais; ambiguidades
  individuais (G01, G02, G03, G04, G05/G09, G07, G08, G11, G13/G19,
  G17/G18/G21, G23, G28/G30, G37/G40, G42, G43, G48, G50/G51, G55/G56, G63,
  G67/G68, G69/G70); G56/G57 (Adrien van Obdam); G63; esgotamento de baralho;
  direitos.
- **Plano de implementação:**
  1. Para cada carta, preencher metadados já suportados (`janelas`, `efeito` +
     `efeito-confirmado`, `revelar`, `manter-visivel`, `especialista`,
     `impactos`, `saque-ouro`) e, quando faltar campo, estender `DetalhesCarta`.
  2. Implementar os efeitos em código por código de efeito (um handler por
     efeito confirmado), sem fallback para placeholder.
  3. Incorporar as 70 cartas ao `cartas.xml` (efeito/ texto resumido/ fonte)
     somente após conferência; manter as ambiguidades bloqueadas.
  4. Registrar em `gloria.md`/`regras-e-mecanicas.md` a decisão de cada
     ambiguidade antes de automatizar.
  5. Implementar `baralho/descarte` esgotados conforme DR-04.
- **Testes e aceite:** `GloriaEspecialistaTest` e novos testes por efeito
  confirmado (janelas, alvo, custos, escolhas); carta sem metadados continua
  retornando `EFEITO_PLACEHOLDER`.
- **Dependências:** DR-04, IM-14, IM-15, IM-25, CM-14.

### CM-06 — Missões (25)

- **Fonte:** relatório §Catálogos, §08 (Missões); [missoes.md](plano-jogo/missoes.md).
- **Estado atual:** 25 placeholders; `Partida` já valida porto/perícia
  confirmados, tentativa frustrada, nova tentativa, missão simultânea, revelação
  e conclusão confirmada; `TipoConclusaoMissao` só tem `ACAO_PORTO`.
- **Bloqueio/decisão:** 23 das 25 cartas têm pendência individual (lista no
  §6.3); conferência de títulos/requisitos/recompensas/cópias; baralho esgotado
  e conflitos; direitos.
- **Plano de implementação:**
  1. Ampliar o modelo de missão (`Missao`/`DetalhesCarta`/`TipoConclusaoMissao`)
     conforme as decisões de cada carta (ex.: etapas, prazo em ações, bônus de
     corso, ataques mercantes especiais, remoção de recompensa).
  2. Preencher `local`, `pericia`, `conclusao`, `recompensa-ouro` etc. com os
     valores conferidos e implementar handlers por missão confirmada.
  3. Incorporar as 25 cartas em `cartas.xml` com `fonte`; até conferência,
     continuar bloqueando com `EFEITO_PLACEHOLDER`.
  4. Definir tratamento de baralho de missões esgotado e conflitos (DR-04).
- **Testes e aceite:** `MissaoTest` cobre cada missão implementada e cada
  pendência bloqueada; teste de baralho esgotado; teste de fluxo completo por
  carta em fixture.
- **Dependências:** CM-01 (locais), DR-04, IM-12, CM-14.

### CM-07 — Rumores (25)

- **Fonte:** relatório §Catálogos, §08 (Rumores); [rumores.md](plano-jogo/rumores.md).
- **Estado atual:** 25 placeholders; `Rumor`/`TipoAcaoRumor` já cobrem obtenção
  (2 ouros, Influência, segredo), investigação por ação/local/perícia, falha
  descarta falso, sucesso concede glória/carta, limite 1 rumor com escolha;
  `permiteOutroRumor` para Navio fantasma.
- **Bloqueio/decisão:** 23 cartas com pendência individual (§6.4); contradição
  símbolo/texto em R20/R21; baralho esgotado; direitos.
- **Plano de implementação:**
  1. Incorporar as 25 cartas com `local`, `acao`, `pericia`, `revelar`,
     `manter-visivel`, `permite-outro-rumor`, `efeito` confirmados por carta.
  2. Implementar handlers individuais para os efeitos confirmados (tesouros,
     combates de tripulação, recompensas, bônus de venda, especialistas,
     persistência visível, ouro enterrado etc.).
  3. Resolver R20/R21 (texto de Rastrear no mar vs símbolo de porto) e demais
     ambiguidades antes de automatizar.
  4. Tratar baralho de rumores esgotado/limite com DR-04.
- **Testes e aceite:** `RumorTest` para cada carta confirmada e bloqueios;
  preservar informação privada e registro de fim de efeitos persistentes.
- **Dependências:** CM-01, DR-04, IM-13, CM-14, CM-15.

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
- **Dependências:** CM-11, DR-01, IM-07, IM-17, CM-14.

### CM-09 — Modificações (16)

- **Fonte:** relatório §Catálogos, §07 (Modificações), §11 (Puas e modificações).
- **Estado atual:** 16 placeholders; `TipoModificacao` tem os oito efeitos
  gerais da tabela 8.4; compra é recusada com `MODIFICACAO_PENDENTE` sem
  classificação; `PUAS` já é oferecida após fuga.
- **Bloqueio/decisão:** efeitos individuais e exceções locais das 16 cartas;
  detalhes de `CASCO_REFORCADO`, `CANHOES_GIRATORIOS`, `ARMAS_DE_LONGO_ALCANCE`;
  critérios oficiais de elegibilidade e redistribuição.
- **Plano de implementação:**
  1. Incorporar as 16 cartas com `<modificacao>` (tipo) e `fonte`; adicionar
     metadados de exceção local quando confirmados.
  2. Implementar os efeitos de combate confirmados (ver IM-23) e o critério
     oficial de redistribuição ao vender/afundar/abandonar.
  3. Manter `MODIFICACAO_PENDENTE` para carta sem classificação.
- **Testes e aceite:** `EstaleiroTest` cobrindo compra/venda/redistribuição e
  `CombateNavalTest` para as modificações de combate implementadas.
- **Dependências:** CM-01 (exceções locais), IM-08, IM-23, CM-14.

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
  3. Implementar os efeitos confirmados nas janelas de combate/ataque mercante.
- **Testes e aceite:** `ArmasEspeciais` e `CombateNavalTest`/ataque mercante com
  fixtures; genérica continua só com conversão falha→sucesso.
- **Dependências:** CM-08 (ataque mercante), IM-09, CM-14.

### CM-11 — Fichas de demanda (24)

- **Fonte:** relatório §Catálogos (linha Fichas de demanda), §07 (mercadorias de
  carga e demanda).
- **Estado atual:** 24 placeholders; `fichas.xml` sem `<mercadoria>`; nenhuma
  demanda casa com carga; preço normal 3 prevalece.
- **Bloqueio/decisão:** valores/posições e mercadorias das 24 fichas; direitos.
- **Plano de implementação:**
  1. Inventariar as 24 fichas (mercadoria, valor, posição/distribuição) e
     preencher `<item>` com `<mercadoria>` e `fonte` após conferência.
  2. Ligar demanda à compra/venda e aos efeitos locais (ex.: Havana 7 ouros,
     Petite Goave, etc. quando confirmados).
- **Testes e aceite:** `CatalogoTest` valida 24 fichas; testes de comércio
  usando fixture com mercadoria artificial continuam passando.
- **Dependências:** CM-08, DR-01, IM-07, CM-14.

### CM-12 — Fichas de mercador (17)

- **Fonte:** relatório §Catálogos, §09 (rastreio/mercantes).
- **Estado atual:** 17 placeholders; `Ficha` ganhou `Nacao nacionalidade`
  opcional; ficha placeholder encontrada por rastreio só vai à trilha marcada
  como pendente, sem abrir ataque.
- **Bloqueio/decisão:** nacionalidades, efeitos, distribuição e ícones das 17
  fichas; direitos.
- **Plano de implementação:**
  1. Inventariar as 17 fichas (nacionalidade, efeitos/valores, distribuição) e
     preencher `<nacionalidade>` e `fonte` após conferência.
  2. Liberar o fluxo de encontro/ataque conforme CM-08 e IM-17.
- **Testes e aceite:** `RastreioMercanteTest` para fichas confirmadas e
  placeholder; teste de nacionalidade ficha vs zona.
- **Dependências:** CM-01, CM-08, IM-17, CM-14.

### CM-13 — Fichas de recompensa (20)

- **Fonte:** relatório §Catálogos, §05 (tabuleiro), §09 (recompensas e prêmios).
- **Estado atual:** 20 placeholders; trilha pública por nação com máximo 5,
  marcada `placeholder=true`; valores/posições oficiais pendentes.
- **Bloqueio/decisão:** trilhas e valores das 20 fichas; direitos.
- **Plano de implementação:**
  1. Inventariar as 20 fichas (nação, níveis/valores, posições) e incorporar
     com `fonte` após conferência.
  2. Remover `trilhaRecompensas.placeholder=true` quando o catálogo estiver
     confirmado; ajustar prêmios (DR-05) e proibição de porto.
- **Testes e aceite:** `RecompensaPremioTest` cobrindo níveis 0–5, remoção e
  prêmios; `TabuleiroTest` para a trilha pública.
- **Dependências:** DR-05, CM-01, CM-14.

### CM-14 — Direitos de uso e distribuição

- **Fonte:** relatório §"Pendências que bloqueiam" item 5, §02 e §14; §19
  "Conteúdo protegido"; `01-analise-e-fontes.md` item 6.
- **Estado atual:** nenhum PDF/conteúdo protegido foi embutido no JAR; nomes e
  textos resumidos permanecem placeholders no catálogo oficial.
- **Bloqueio/decisão:** os PDFs disponíveis não comprovam licença.
- **Plano de implementação:**
  1. Manter a regra de não incorporar PDFs nem reproduções/ilustrações das
     cartas no JAR.
  2. Registrar, por família/itens, a autorização de uso/distribuição (nome,
     texto resumido, dados) com data e escopo.
  3. Antes de publicar, revisar `README.md` e os recursos para garantir que só
     há conteúdo autorizado ou próprio.
- **Testes e aceite:** checklist de direitos anexado ao relatório de validação;
  nenhum arquivo protegido no JAR (`jar tf` inspecionado).
- **Dependências:** nenhuma; bloqueia CM-02..CM-13 para distribuição.

### CM-15 — Identidades duplicadas e grafias

- **Fonte:** §2.1 deste plano; [eventos.md](plano-jogo/eventos.md) §4.2;
  [gloria.md](plano-jogo/gloria.md) §4; [zonas-e-vizinhos.md](plano-jogo/zonas-e-vizinhos.md).
- **Estado atual:** N05/N09 "Laurens de Graaf" com locais/atributos diferentes;
  Adrien van Obdam em G56/G57; G63 diverge do tipo; typos do mapa/Maracaibo.
- **Bloqueio/decisão:** confirmação com fonte autorizada.
- **Plano de implementação:**
  1. Registrar cada divergência em `regras-e-mecanicas.md` ou no relatório de
     pendências com IDs afetados e alternativa.
  2. Após decisão, corrigir nomes/atributos no catálogo e nos testes de fixture.
- **Testes e aceite:** nenhum item confirmado mantém grafia divergente sem
  registro de decisão.
- **Dependências:** fonte autorizada.

---

## 5. Planos detalhados — decisões de regra

### DR-01 — Preço de compra (`OFERTA` vs `COMPRA`)

- **Fonte:** relatório §07; [regras-e-mecanicas.md](plano-jogo/regras-e-mecanicas.md)
  §19.
- **Estado atual:** `InterpretacaoPrecoCompra` com `OFERTA` como padrão e
  `COMPRA` como alternativa; `Partida.definirInterpretacaoPrecoCompra` testável;
  fixture distingue 1 de oferta 3 (custa 1 em `OFERTA`, 3 em `COMPRA`).
- **Decisão necessária:** confirmar interpretação oficial do manual.
- **Plano:** manter as duas leituras e os testes até a decisão; ao confirmar,
  fixar o padrão no catálogo/constante e documentar; remover/ajustar o switch
  apenas se acordado.
- **Testes/aceite:** testes existentes continuam distinguindo as duas leituras
  e a partida usa o padrão confirmado.

### DR-02 — Manobrabilidade

- **Fonte:** relatório §11; regras §19; `01-analise-e-fontes.md` item 4.
- **Estado atual:** diferença ≥ 2 usada como referência provisória para dado
  adicional.
- **Decisão necessária:** confirmar a leitura da página 4 ("duas ou mais vezes")
  vs página 14 (diferença de 2 ou mais) e erratas.
- **Plano:** isolar a regra em um único ponto de cálculo (`Combate`) e teste;
  após decisão, alterar apenas a constante/regra e documentar.
- **Testes/aceite:** `CombateRegrasTest`/`CombateNavalTest` cobrindo o limiar.

### DR-03 — Quantidade de jogadores

- **Fonte:** relatório §03 e §04; regras §19.
- **Estado atual:** intervalo provisório configurável em
  `plugin-mermar/src/main/resources/mermar/rede.properties`
  (`mermar.sala.minJogadores`, `mermar.sala.maxJogadores`,
  `mermar.sala.intervaloConfirmado=false`), padrão 2–5; início recusado fora do
  intervalo.
- **Decisão necessária:** confirmar mínimo/máximo do manual.
- **Plano:** após decisão, fixar ou manter configurável com
  `intervaloConfirmado=true`; atualizar UI/mensagens e testes.
- **Testes/aceite:** `SalaTest`/`PreparacaoRedeTest` cobrindo recusa fora do
  intervalo e aceite dentro do confirmado.

### DR-04 — Esgotamento de baralhos e colisão de janelas/efeitos

- **Fonte:** relatório §06, §07, §08, §10, §11; regras §19.
- **Estado atual:** casos parciais implementados (descarte de carga embaralhado
  ao acabar; baralho de evento sem carta encerra com `SEM_CARTA_EVENTO`; uma
  decisão pendente por vez).
- **Decisão necessária:** regra confirmada para cada baralho esgotado (evento,
  glória, missão, rumor, carga, modificação, arma), simultaneidade e conflito de
  janelas.
- **Plano:**
  1. Inventariar por baralho o comportamento atual e o que falta.
  2. Para cada caso confirmado, registrar a regra e cobrir com teste.
  3. Manter bloqueio explícito (sem fallback inventado) enquanto não houver
     decisão.
- **Testes/aceite:** um teste por caso de esgotamento/conflito decidido.

### DR-05 — Prêmios e guerra

- **Fonte:** relatório §09; regras §11.3.
- **Estado atual:** regra provisória exclui nações em guerra com a nacionalidade
  do vencedor; `definirGuerra`/`encerrarGuerra`; trilha placeholder.
- **Decisão necessária:** restrições oficiais da nação pagadora e da guerra em
  vigor.
- **Plano:** isolar elegibilidade em método único; após confirmação, atualizar
  regra, testes (`RecompensaPremioTest`) e documentação.

### DR-06 — Saque e navio do sucessor

- **Fonte:** relatório §12; regras §14/§15.
- **Estado atual:** `Saque` preserva oportunidade e aplica limites (capacidade,
  4 cartas de glória, 1 rumor, 1 arma/tipo, 1 especialista/tipo); sucessão usa
  escolha inicial anterior ou `definirNavioSucessao`.
- **Decisão necessária:** limites exatos de escolha/quantidade de itens
  saqueáveis e momento de definir o navio do novo capitão.
- **Plano:** ajustar `Saque`/`Sucessao` e testes (`SaqueSucessaoTest`) após
  decisão; registrar em regras.

### DR-07 — Ouro enterrado: gasto e exceções locais

- **Fonte:** relatório §13; regras §16.
- **Estado atual:** gasto no porto de origem pode consumir ouro a bordo e saldo
  enterrado; fora do porto de origem só a bordo; `fonteOuro=ENTERRADO` opcional.
- **Decisão necessária:** limites por local/tipo de compra e exceções locais de
  enterro (portos especiais citados em fichas de capitão).
- **Plano:** estender `OuroEnterrado`/`Partida` conforme decisão e cobrir com
  `VitoriaEncerramentoTest`; manter bloqueio até confirmação.

### DR-08 — Port Royal e exceções de porto proibido

- **Fonte:** relatório §06 e §09.
- **Estado atual:** proibição usa nacionalidade do porto, com exceção do porto
  de origem e `excecaoPortoProibido`; Port Royal reconhecido por id/nome.
- **Decisão necessária:** regra exata de Port Royal e demais exceções.
- **Plano:** após CM-01, substituir reconhecimento heurístico por efeito local
  confirmado e cobrir em `MovimentoTest`/`Porto`/`RecompensaPremioTest`.

---

## 6. Planos detalhados — implementação por fase

### 6.1 Preparação, tabuleiro e informações

#### IM-01 — Topologia oficial no tabuleiro
- **Fonte:** relatório §05, §Mapa.
- **Estado:** anel placeholder `Z01..Z17` isolado em
  `Tabuleiro.criarTopologiaPlaceholder()`.
- **Plano:** após CM-01, criar `criarTopologiaOficial()` com portos, nações,
  adjacências e efeitos; trocar a chamada padrão; manter placeholder só em
  testes; propagar `mapaPlaceholder` das origens.
- **Aceite:** `TabuleiroTest`/`TabuleiroPanelTest` verdes; UI não exibe marca
  placeholder com mapa oficial.

#### IM-02 — Preparação: distribuição e locais das missões
- **Fonte:** relatório §04.
- **Estado:** preparação usa mapa placeholder e não associa locais das missões.
- **Plano:** consumir CM-01/CM-06 para mapear portos e locais; sortear duas
  missões e expor locais estruturados; validar capitães/embarcações contra o
  catálogo confirmado.
- **Aceite:** `PreparacaoTest`/`PreparacaoRedeTest` cobre distribuição no mapa
  oficial e locais de missão.

#### IM-03 — Remover perfil provisório
- **Fonte:** relatório §04/§14 e atualização pós-fase 14.
- **Estado:** `Catalogo.carregarProvisorio()` atribui `P01..P16` e 2/2/2/2 aos
  capitães placeholder; catálogo oficial continua `conteudoCompleto()==false`.
- **Plano:** substituir gradativamente por `Catalogo.carregar()` quando CM-01 e
  CM-02 estiverem confirmados; usar perfil provisório apenas em
  `JogabilidadePlaceholderRedeTest`; atualizar UI/README.
- **Aceite:** partida padrão usa catálogo confirmado; perfil provisório não é
  usado silenciosamente.

#### IM-04 — Trilhas de recompensas/mercadores placeholder
- **Fonte:** relatório §05/§09.
- **Estado:** trilha de recompensas `placeholder=true`; fichas de mercador
  viradas para baixo com reservas oficiais.
- **Plano:** após CM-12/CM-13, remover marcações placeholder e consumir valores
  confirmados na visão/tabuleiro; manter avisos enquanto houver pendência.
- **Aceite:** `TabuleiroTest`/`PartidaVisaoTest`.

#### IM-05 — Revelação de demanda/modificação
- **Fonte:** relatório §07.
- **Estado:** abrir ação de porto revela demanda e modificação publicamente;
  pendência: confirmar se demanda deve permanecer oculta até a venda.
- **Decisão necessária:** regra de revelação.
- **Plano:** isolar política de revelação em um método e testar ambas as
  hipóteses; aplicar a confirmada.

### 6.2 Rodadas, comércio e portos

#### IM-06 — Descarte manual de carga excedente
- **Fonte:** relatório §06.
- **Estado:** ao sair do porto, descarta automaticamente o excedente mantendo as
  primeiras cartas; escolha manual pendente.
- **Plano:** substituir descarte automático por janela de decisão quando a regra
  confirmar escolha manual; enquanto isso manter o padrão determinístico.
- **Aceite:** `MovimentoTest` cobrindo limite e ordem.

#### IM-07 — Carga/demanda: classificação e esgotamento
- **Fonte:** relatório §07.
- **Estado:** compra consulta 6 cartas secretas (3 no turno seguinte no mesmo
  porto), substitui cartas em demanda, revela só ao comprador; venda em demanda
  troca ficha pela reserva e bloqueia novas vendas no turno; reserva esgotada
  deixa porto sem demanda (regra pendente); cargas vendidas/não compradas vão
  ao descarte e embaralham quando acaba.
- **Plano:** após CM-08/CM-11, aplicar classificação e valores oficiais; definir
  regra de esgotamento; ajustar compra/venda/descarte; cobrir com
  `ComercioPortoTest`.
- **Dependências:** CM-08, CM-11, DR-01, IM-05.

#### IM-08 — Modificações: compra/redistribuição/elegibilidade
- **Fonte:** relatório §07.
- **Estado:** compra por tipo via `<modificacao>`; sem classificação recusa
  `MODIFICACAO_PENDENTE`; redistribuição coloca no primeiro porto sem ficha
  disponível; exceções locais/elegibilidade pendentes.
- **Plano:** após CM-09/CM-01, aplicar exceções locais e critérios oficiais;
  criar teste de redistribuição com múltiplos portos.

#### IM-09 — Armas especiais: tipo oficial
- **Plano:** após CM-10, substituir id provisório por tipo oficial e validar
  limite de uma por tipo; cobrir `EstaleiroTest`.

#### IM-10 — Navios: excedente de tripulação e valor
- **Fonte:** relatório §07.
- **Estado:** venda ajusta +1 por modificação e −1 por dano (exceto tripulação);
  compra de outro navio vende/abandona o anterior e limita tripulação à
  capacidade nova.
- **Decisão necessária:** regra do excedente de tripulação e exceções de valor.
- **Plano:** definir com decisão e cobrir `EstaleiroTest`/`RecrutamentoTest`.

#### IM-11 — Recrutamento: tripulantes ao trocar por navio menor
- **Fonte:** relatório §07.
- **Estado:** sucesso completa tripulação até capacidade sem custo; falha
  contrata 2 ouros por tripulante (vagas restantes), limitado ao ouro e à
  capacidade.
- **Decisão necessária:** detalhes de tripulantes perdidos ao trocar por navio
  menor.
- **Plano:** após decisão, ajustar troca de navio e cobrir testes.

### 6.3 Missões, rumores, glória e especialistas

#### IM-12 — Missões: metadados e automação individual
- **Fonte:** relatório §08; CM-06.
- **Estado:** validações gerais prontas; missões sem local/requisito/conclusão/
  efeito confirmados ficam placeholder.
- **Plano:** implementar por missão conforme §6.3 (backlog), usando
  `DetalhesCarta` + handlers e fixtures; manter `EFEITO_PLACEHOLDER` para
  pendências.
- **Aceite:** testes por missão confirmada e por bloqueio.

#### IM-13 — Rumores: metadados e automação individual
- **Fonte:** relatório §08; CM-07.
- **Plano:** idem IM-12 para as 25 cartas; validar revelação/manutenção e limite
  de rumor/`Navio fantasma`.

#### IM-14 — Glória: efeitos individuais
- **Fonte:** relatório §08; CM-05.
- **Estado:** `NAVEGAR_PERFEITAMENTE` implementado; outros bloqueados.
- **Plano:** por efeito confirmado, adicionar handler e metadados; validar
  janelas (`ContextoUso`) e limite de mão 4; manter os não implementados
  explícitos.

#### IM-15 — Especialistas
- **Fonte:** relatório §08; CM-05 (G55..G70).
- **Estado:** contratação no local, teste de Liderança, falha permite pagar 2
  ouros ou desistir; especialistas expostos na visão pública com efeito não
  confirmado; tipos diferentes permitidos, dois do mesmo tipo não.
- **Plano:** implementar efeitos individuais confirmados; definir destino da
  carta ao desistir/sem ouro; confirmar distribuição oficial.
- **Aceite:** `GloriaEspecialistaTest`.

#### IM-16 — Limites especiais e janelas reativas
- **Fonte:** relatório §08.
- **Estado:** `permiteOutroRumor` (Navio fantasma) previsto; gatilhos/janelas
  reativas pendentes.
- **Plano:** mapear janelas reativas por carta confirmada (conforme decisões);
  usar `JanelaSuspensao` sem rerrolar nem duplicar efeitos; manter bloqueio sem
  regra confirmada.

### 6.4 Rastreio, mercantes, recompensas e prêmios

#### IM-17 — Fichas de mercador e ataque mercante
- **Fonte:** relatório §09; CM-12, CM-08.
- **Estado:** ficha placeholder encontrada por rastreio vai à trilha sem abrir
  ataque; ataque sem metadados é bloqueado.
- **Plano:** após conteúdo confirmado, liberar ataque com ícones/valores oficiais
  e nacionalidade; manter bloqueio para placeholder.
- **Aceite:** `RastreioMercanteTest`.

#### IM-18 — Escolha manual de cargas excedentes
- **Fonte:** relatório §09.
- **Estado:** ordem das cartas usada como padrão determinístico.
- **Decisão necessária:** regra de escolha manual das cargas que excedem a
  capacidade.
- **Plano:** após decisão, abrir janela de escolha e cobrir teste; enquanto isso,
  manter padrão documentado.

#### IM-19 — Recompensas: trilha e nacionalidades de zona
- **Fonte:** relatório §09; CM-13, CM-01.
- **Estado:** nacionalidade de zona derivada do porto e ajustável;
  `placeholder=true` na trilha.
- **Plano:** após CM-01/CM-13, usar dados confirmados; cobrir
  `RecompensaPremioTest` e `TabuleiroTest`.

### 6.5 Eventos e NPCs

#### IM-20 — Eventos: regras provisórias

| Subitem | Pendência (fonte/estado) | Plano de implementação | Teste/aceite |
|---|---|---|---|
| IM-20.1 `GUERRA_E_PAZ` | Tratamento de navios ausentes, capturados, mudança de controle de porto e efeitos concorrentes | Confirmar regra; estender `Partida`/`Npc`/porto; cobrir fixture do evento | `EventoNpcTest`: guerra/desguerra, fragata↔Man-o-War, portos proibidos |
| IM-20.2 `CLEMENCIA` | Momento exato do pagamento, condição para zero recompensa, interação com perdões de cartas | Confirmar e ajustar `pagarPerdao`; cobrir cenários | Teste de pagamento por nação, 0/1/2 recompensas e recurso já usado |
| IM-20.3 `ATAQUE_SAN_JUAN` | Duração do controle, recompensas, efeitos em capitães já no mar e NPCs | Confirmar duração/efeitos; estender efeito e estado do porto | Teste de deslocamento, retorno no turno e fim de controle |
| IM-20.4 `MUITO_QUIETO` | Comparação de tempestades iguais, eventos aninhados, esgotamento do baralho entre compras | Confirmar regras; tratar aninhamento/empate/baralho | Teste de dois eventos, tempestades iguais e baralho vazio |
| IM-20.5 `PRAGA` | Duração, tratamento das fichas sorteadas, capitão em porto bloqueado com tripulação destruída | Confirmar; ajustar bloqueio de porto e dano de tripulação | Teste de 4 fichas, porto inacessível e início de turno |
| IM-20.6 `TEMPESTADE` | Momento de avaliar "no mar", localização aleatória oficial, habilidades de imunidade × redução por sucessos | Confirmar; centralizar cálculo de intensidade/impactos | Teste de intensidades 1–5, Navegação e imunidade (Tortuga/Christian Marquis) |

- **Fonte comum:** relatório §10; [eventos.md](plano-jogo/eventos.md).
- **Estado comum:** eventos implementados com regras provisórias; sem metadados
  confirmados permanecem placeholder.
- **Dependências:** CM-04, CM-01, CM-02 (habilidades), DR-04.

#### IM-21 — NPCs: pilha e retorno após derrota
- **Fonte:** relatório §10.
- **Estado:** `Npc` limitado a 1 naval/nação + escuna e fragata piratas;
  entradas/substituições empilham capitão anterior (`pilhaNpc`); retorno usa zona
  preservada como padrão provisório; entrada agendada para fim da rodada
  indicada (padrão atual); naval vira Man-o-War em guerra.
- **Decisão necessária:** pilha oficial e momento de retorno após derrota.
- **Plano:** após decisão, ajustar `Npc`/`Partida` e testes `EventoNpcTest`.

#### IM-22 — ControleNpc: escolha digital, disputa e reconexão
- **Fonte:** relatório §10/§11.
- **Estado:** `ControleNpc` designa outro jogador (não o oponente), valida
  escolhas, impede fuga quando NPC não tem menos canhões nem tripulação;
  controlador desconectado mantém decisão aguardando
  (`AGUARDANDO_CONTROLADOR`), sem bot/reatribuição.
- **Decisão necessária:** escolha digital do controlador, tratamento de disputa e
  reconexão em combate (decisão de produto).
- **Plano:** definir fluxo na sala/turno; estender comandos de rede/UI; cobrir
  `ConsistenciaRedeFase14Test` com controlador e desconexão.

### 6.6 Combate

#### IM-23 — Modificações de combate
- **Fonte:** relatório §11.
- **Estado:** `PUAS` implementada; `CASCO_REFORCADO`, `CANHOES_GIRATORIOS` e
  `ARMAS_DE_LONGO_ALCANCE` sem detalhamento confirmado.
- **Plano:** após confirmação (CM-09/DR), implementar efeitos nas janelas de
  combate e cobrir `CombateNavalTest`/`CombateRegrasTest`.

#### IM-24 — Repetição parcial de dados
- **Fonte:** relatório §11.
- **Estado:** `ArmasEspeciais.repetirDados` existe; janela digital oferece
  repetir todos os dados.
- **Plano:** estender janela/UI para selecionar subconjunto de dados; cobrir
  domínio e painel (`AcoesPanelTest`/`ConsistenciaRedeFase14Test`).

#### IM-25 — Cartas de glória reativas específicas de combate
- **Fonte:** relatório §11.
- **Estado:** dependem de conteúdo confirmado (CM-05) e janelas (IM-16).
- **Plano:** implementar por carta confirmada nas janelas
  `COMBATE_NAVAL`/`COMBATE_TRIPULACAO`/`ATAQUE_MERCANTE`; testes específicos.

### 6.7 Saque, sucessão e aposentadoria

#### IM-26 — Saque: seleção item a item
- **Fonte:** relatório §12/§14.
- **Estado:** `Partida.aplicarSaque`/`saquearTudo`/`capturarNavio` no domínio;
  UI tem `APLICAR_SAQUE` em `TUDO`/`CAPTURAR`/`NENHUM`.
- **Plano:** expor seleção guiada item a item na UI (alinhada a IM-32), com
  visão privada e validação de limites; cobrir rede/UI e testes de regressão.
- **Dependências:** DR-06, CM-08 (valores de saque).

### 6.8 Vitória e encerramento

#### IM-27 — Gasto do ouro enterrado
- **Fonte:** relatório §13.
- **Estado:** gasto restrito ao porto de origem; `fonteOuro=ENTERRADO` opcional.
- **Plano:** após DR-07, ampliar locais/tipos e exceções locais; cobrir
  `VitoriaEncerramentoTest`; manter regra atual até decisão.

### 6.9 Sala, rede e produto

#### IM-28 — Descoberta automática de sala
- **Fonte:** relatório §03.
- **Estado:** conexão por endereço/porta; descoberta automática não decidida.
- **Decisão necessária:** método/tecnologia de descoberta (ou manter manual).
- **Plano:** se aprovada, definir protocolo na rede local e testes com
  `ServerSocket`/`Socket`; manter conexão manual como fallback documentado.

#### IM-29 — Perda definitiva do anfitrião
- **Fonte:** relatório §03/§14.
- **Estado:** servidor é o anfitrião; clientes detectam desconexão e não
  reconectam; sem migração/persistência.
- **Decisão necessária:** política de migração/recuperação.
- **Plano:** após decisão, implementar eleição/migração ou declarar limitação
  definitiva; cobrir `ConsistenciaRedeFase14Test`.

#### IM-30 — Abandono permanente de jogador
- **Fonte:** relatório §03/§14.
- **Estado:** após início, jogador permanece como desconectado; turnos/decisões
  aguardam; mesma identidade/token retoma; abandono permanente não decidido.
- **Decisão necessária:** expulsão, substituição ou encerramento.
- **Plano:** após decisão, implementar e testar; até lá, documentar limitação.

#### IM-31 — Persistência de sessão em disco
- **Fonte:** relatório §03/§14.
- **Estado:** reconexão preserva identidade/token/sequências na mesma instância;
  reiniciar perde a sessão.
- **Decisão necessária:** necessidade/tecnologia de armazenamento.
- **Plano:** se aprovada, serializar estado canônico e decisões pendentes sem
  segredos alheios; testes de retomada após reinício.

### 6.10 Interface, validação e entrega

#### IM-32 — UI: seleção guiada
- **Fonte:** relatório §14.
- **Estado:** `AcoesPanel` cobre abas Turno/Porto/Decisão/Saque; seleção item a
  item de saque apenas no domínio; seleção guiada de alvos/armas/especialistas
  pendente.
- **Plano:** ampliar `AcoesPanel`/`MermarTelaController` para seleção de alvos,
  armas e especialistas, reutilizando decisões pendentes da visão privada;
  cobrir com `AcoesPanelTest` e teste de rede.

#### IM-33 — Validação manual em dois dispositivos físicos
- **Fonte:** relatório §14.
- **Estado:** testes com sockets reais passaram; não houve segundo dispositivo
  físico.
- **Plano:** preparar checklist de partida completa (sala → preparação →
  rodadas → combate/evento → vitória), executar em duas máquinas na mesma rede e
  anexar evidência ao relatório de validação; registrar limitações reais.

---

## 7. Backlog de conteúdo por carta (origem: oito catálogos)

### 7.1 Capitães — habilidades com pendência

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

### 7.2 Eventos — pendências por carta

| Carta(s) | Pendência a confirmar |
|---|---|
| E01, E02, E04, E08 (Guerra e paz) | Navios ausentes/capturados, alterações de controle de porto, efeitos concorrentes. |
| E03, E16 (Clemência) | Momento do pagamento, condição para zero recompensa, interação com perdões de cartas. |
| E05 (Ataque em San Juan) | Duração do controle, recompensas, efeitos sobre capitães no mar e NPCs. |
| E06 (Muito quieto) | Comparar tempestades iguais, eventos aninhados, esgotamento do baralho entre compras. |
| E09 (Praga) | Duração, tratamento das fichas sorteadas, efeito em capitão em porto bloqueado com tripulação destruída. |
| E11–E15 (Tempestades) | Momento da condição "no mar", locais aleatórios oficiais, imunidades × redução por sucessos. |
| N05, N09 | Nome duplicado "Laurens de Graaf" com locais/atributos diferentes. |
| Todas | Significado temporal de "final do turno" (catálogo usa final da rodada); grafia dos nomes; direitos. |

### 7.3 Glória — pendências por carta

| Carta(s) | Pendência a confirmar |
|---|---|
| G01 | Elegibilidade de efeitos permanentes, custos e escolhas do efeito repetido. |
| G02 | Tratamento dos demais bens e do navio perdido. |
| G03 | Recuperação posterior e interação com efeitos locais. |
| G04 | Momento da perda e se a venda prossegue em falha. |
| G05, G09 | Quais valores entram no limiar e como tratar impossibilidade de pagamento. |
| G07 | Destinatário da recompensa (tradução diz "você" após indicar outro jogador). |
| G08 | Ordem da concessão e efeitos de falha do teste inicial. |
| G11 | Efeito quando não pode pagar e tratamento de atividades pendentes. |
| G13, G19 | Controle do naval, resultados, saque e significado de estar "ocupado" com o alvo. |
| G17, G18, G21 | Se o efeito mercante cancela um impacto ou todos os impactos de tripulação. |
| G23 | Tratamento se o alvo tem menos de 5 ouros; quais reservas podem ser afetadas. |
| G28, G30 | Limites e encadeamento com outras cartas. |
| G37, G40 | Momento do uso, porto inicial e redação contraditória sobre descarte de carta de glória. |
| G42 | Qual participante paga e consequências do encontro. |
| G43 | Consequência sobre recompensa e efeitos já disparados. |
| G48 | Se o descarte inteiro entra no embaralhamento; limite da mão. |
| G50, G51 | Se o NPC precisa ser naval ou pode ser pirata ("navio NPC"). |
| G55, G56 | Negação duvidosa sobre efeitos negativos; bônus por venda ou por carga; imunidade via Malandragem. |
| G63 | Efeito correto do carpinteiro (descrição imprime repetição de Navegação). |
| G67, G68 | Frequência da repetição e alcance da imunidade sobre efeitos de terceiros. |
| G69, G70 | Significado de "cada vez" para múltiplos impactos simultâneos. |
| G56, G57 | Adrien van Obdam aparece como comissário e médico; confirmar identidade. |
| Todas | Baralho/descarte esgotados, simultaneidade, conflitos de janela; direitos. |

### 7.4 Missões — pendências por carta

| Nº | Missão | Pendência a confirmar |
|---:|---|---|
| 1 | Caçado | Qual NPC é criado, como proceder se já em jogo, momento exato da colocação. |
| 3 | Carta holandesa de corso | Alcance de "navios holandeses"; interação do bônus com saque/efeitos. |
| 4 | O pai da desculpa | Posição resultante (porto ou mar); segundo teste ocorre se o primeiro falha. |
| 5 | Contrabando de armas | Destino da missão/armas em falha; pagamento por capacidade atual ou máxima. |
| 6 | Magia negra | Momento do primeiro teste; escolha/armazenamento das cartas e limites de carga/rumor. |
| 7 | Carta francesa de corso | Alcance dos efeitos; bônus com saque. |
| 8 | Data proibida | Tratamento se o jogador não atacar o primeiro mercador ou se o ataque falhar. |
| 9 | Mercadores franceses devem morrer | Se a contagem sobrevive a mudanças de nacionalidade/condição de pirata. |
| 10 | Reunir poder | Identificar "Alerta Pirata"; condições de movimento, controle e expressão de reivindicação. |
| 11 | Carta espanhola de corso | Alcance dos efeitos; bônus com saque. |
| 13 | Reunir informação | Tratamento se o jogador já possui o limite de rumores. |
| 14 | Siga o caminho | Quem luta se o navio espanhol não estiver em jogo; criação/controle da batalha. |
| 15 | Carta inglesa de corso | Alcance dos efeitos; bônus com saque. |
| 16 | Postos comerciais holandeses | Se os quatro portos devem ser distintos; origem dos marcadores; abandono/falha. |
| 17 | Fraude suja | Se os 12 ouros são pagos ou apenas mostrados; empate sem vencedor. |
| 18 | Colonos em perigo | Resultado de combate sem vencedor; ordem exata das atividades de porto. |
| 19 | Carga preciosa | Momento da cobrança do seguro em falha; joias perante capacidade/perda de carga. |
| 20 | Lilly livre | Quantas rodadas de combate são necessárias; detalhes da fuga. |
| 21 | Contratador de navio | Ambiguidade sobre madeira "re-comprada"; interação com troca de demanda. |
| 22 | Transporte de prisioneiro | Frequência, duração, momento da proteção do especialista, custos/limites. |
| 23 | Escolta real | Se a ação de reivindicação entra na contagem de 6 ações; posição em Havana. |
| 24 | Intimidar estaleiro | Ordem entre teste, recompensa, deslocamento e fim da ação; destino da carta em falha. |
| 25 | O perito | Interação com venda de outras cargas na mesma ação e pontuação por demanda. |

### 7.5 Rumores — pendências por carta

| Carta | Pendência a confirmar |
|---|---|
| R01 | Se as recompensas aplicam-se só à opção de matar; como obter/limitar as 4 cargas. |
| R02 | Efeito de empate sem vencedor; momento de receber o ouro. |
| R03 | Testes e condições da contratação/recrutamento; limites de rumor. |
| R04 | Tipo/estado do navio; condição da opção de 15 ouros; empate. |
| R05 | Alcance dos reparos; escolha das cargas e limites. |
| R06 | Se a ausência de recompensa espanhola é verificada antes da escolha; limite de rumores. |
| R07 | Vínculo com o ouro enterrado no porto de origem; visibilidade e limites de retirada. |
| R09 | Janela exata do descarte; se evita efeitos anteriores ao combate. |
| R10, R14 | O que ocorre se não puder/querer pagar; abrangência da regra de dois sucessos. |
| R11 | Se o bônus é por carta vendida; quais jogadores são beneficiados. |
| R12 | Se o reparo inclui tripulação; desconto × venda/disponibilidade do navio. |
| R13 | Custos/restrições de contratação; conflito com outro especialista do mesmo tipo. |
| R15 | Se recrutamento dispensa teste de Liderança; alcance da gratuidade. |
| R16 | Se custos de obtenção de rumores continuam aplicáveis. |
| R17 | Se o efeito alcança todas as compras permitidas por efeitos excepcionais no turno. |
| R18 | Se as 5 cargas são escolhidas ou sorteadas; custo; reorganização do baralho. |
| R19 | Momento da glória por rumor; destino da carta em falha. |
| R20 | Símbolo de ação de porto vs texto de Rastrear no mar; empate. |
| R21 | Mesma contradição de R20; estado dos demais recursos ao trocar de navio. |
| R22 | Identificar "Alerta Pirata"; momento do rastreio; comportamento se inativo. |
| R23 | Escolha/descarte das demais cartas com Navio fantasma; interação com rumor atual. |
| R24 | Se o teste ocorre antes de concluir a venda; frequência; tipo de especialista. |
| R25 | Se a ação perdida substitui ou soma ao custo normal do movimento; se compra glória. |

### 7.6 Navios e zonas

- **Navios (CM-03):** conferir 20 cartas/5 tipos; confirmar miniaturas e
  direitos. Não há pendência individual de efeito nas cartas.
- **Zonas (CM-01):** conferir as 17 adjacências/direções e portos; efeitos
  locais confirmados só em Nassau, Havana, Old Providence, Tortuga e Port Royal
  (parcial); 12 zonas "não confirmadas"; corrigir grafias e Maracaibo (§2.1).

---

## 8. Sequenciamento recomendado

### Onda 0 — Decisões e conteúdo (bloqueia o restante)
1. Obter/conferir mapa oficial (CM-01) e conteúdo autorizado das famílias
   (CM-02..CM-13); registrar direitos (CM-14) e divergências (CM-15).
2. Obter decisões de regra (DR-01..DR-08) e quantidade de jogadores (DR-03).

### Onda 1 — Infraestrutura de catálogo e fixtures (pode iniciar já)
1. Estruturar `mapa.xml` e leitura no `Catalogo`/`Tabuleiro` (CM-01 passo 1–2).
2. Ampliar metadados necessários (habilidades, missões, rumores, carga, carta)
   e testes que mantêm placeholder bloqueado.
3. Fechar IM-05, IM-06, IM-10, IM-11, IM-18, IM-27 como decisões de
   comportamento (isolar pontos de troca).

### Onda 2 — Incorporação por família (após conferência)
1. Mapa → preparação/tabuleiro (CM-01, IM-01, IM-02, IM-19, DR-08).
2. Capitães/navios/comércio (CM-02, CM-03, CM-08, CM-09, CM-10, CM-11, IM-07..
   IM-11).
3. Missões/rumores/glória/especialistas (CM-05..CM-07, IM-12..IM-16).
4. Eventos/NPCs/mercantes (CM-04, CM-12, CM-13, IM-17, IM-20, IM-21).

### Onda 3 — Combate, saque e vitória
1. Armas/modificações de combate e janelas reativas (CM-09, CM-10, IM-23..
   IM-25).
2. Saque/sucessão e ouro enterrado (DR-06, DR-07, IM-26, IM-27).

### Onda 4 — Produto, UI e validação
1. Sala/rede (IM-28..IM-31 conforme decisões).
2. UI guiada (IM-32, IM-26).
3. Remover perfil provisório (IM-03) e atualizar README.
4. Validação manual em dois dispositivos (IM-33) e atualização dos relatórios.

## 9. Riscos e armadilhas

- **Não inventar conteúdo/regra:** qualquer item sem fonte confirmada permanece
  placeholder e bloqueado (`EFEITO_PLACEHOLDER`, `MODIFICACAO_PENDENTE`,
  `placeholderBloqueado`); não criar fallback silencioso.
- **Não confundir quantidade com fidelidade:** as contagens oficiais do manual
  não provam que os PDFs/edições traduzidas correspondem ao jogo base.
- **Direitos:** não incorporar PDFs, ilustrações ou reproduções das cartas no
  JAR; registrar autorização antes de distribuir.
- **Regressão:** preservar os 233 testes verdes a cada família; usar a menor
  suíte aplicável (`mvn -pl plugin-mermar test`) e depois a suíte completa.
- **Rede/persistência:** não expor segredos alheios em visões ou snapshots ao
  adicionar conteúdo; decisões pendentes e rolagens não podem ser repetidas em
  reconexão.
- **Perfil provisório:** não deixar `carregarProvisorio()` silenciosamente ativo
  fora de testes/protótipo explicitamente identificado.
- **Port Royal/guerra/manobra/preço:** manter os pontos de decisão isolados e
  testados para troca única quando o responsável confirmar.

## 10. Rastreabilidade com o relatório

| Seção do relatório | Itens deste plano |
|---|---|
| Situação dos catálogos (12 famílias, 343 itens) | CM-01..CM-13 |
| Mapa | CM-01, IM-01, IM-02, IM-19, DR-08 |
| Pendências que bloqueiam a partida fiel (1–6) | CM-01..CM-03, CM-08..CM-10, CM-14, DR-01..DR-08 |
| Sala e rede local (fase 03) | DR-03, IM-28..IM-31 |
| Preparação (fase 04) | IM-02, IM-03, CM-01..CM-03, CM-06 |
| Tabuleiro e informações (fase 05) | IM-01, IM-04, CM-01, CM-13 |
| Rodadas, turnos, movimento e perícias (fase 06) | CM-01, CM-02, DR-03, IM-06, DR-08 |
| Comércio e portos (fase 07) | DR-01, IM-05, IM-07..IM-11, CM-08..CM-11 |
| Missões, rumores, glória e especialistas (fase 08) | CM-05..CM-07, IM-12..IM-16, DR-04 |
| Rastreio, mercantes, recompensas e prêmios (fase 09) | CM-08, CM-12, CM-13, IM-17..IM-19, DR-05 |
| Eventos e NPCs (fase 10) | CM-04, IM-20, IM-21, IM-22 |
| Combate (fase 11) | CM-09, CM-10, IM-23..IM-25, DR-02 |
| Saque, sucessão e aposentadoria (fase 12) | DR-06, IM-26, CM-08 |
| Vitória, encerramento e desempates (fase 13) | DR-07, IM-27 |
| Validação final e entrega (fase 14) | IM-03, IM-28..IM-33, CM-14 |
| Atualização pós-fase 14 | IM-03, IM-32, IM-33 |
