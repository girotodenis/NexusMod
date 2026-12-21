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
>
> **Sub-planos por sessão:** [`plano-implementacao-pendencias/README.md`](plano-implementacao-pendencias/README.md).
> Os planos detalhados foram divididos em arquivos por sessão; este arquivo
> mantém a visão geral, as matrizes, o sequenciamento, os riscos e a
> rastreabilidade.

## 1. Resumo executivo

- **Estado atual (pós-Sessão 07):** 343 itens oficiais estão em placeholder
  (12 famílias de catálogo); o fluxo padrão usa `Catalogo.carregar()` e o
  perfil provisório `Catalogo.carregarProvisorio()` ficou restrito a testes
  explícitos. A UI guiada e o saque item a item estão implementados; a suíte
  tem **293 testes verdes** e o build (`mvn clean install`) passou. A
  validação em dois dispositivos físicos segue bloqueada externamente.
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

Ao concluir cada fase/onda, rodar os testes aplicáveis e criar um **commit
local** no git (nunca `git push`, conforme a convenção do plano do plugin).
Detalhes em §8.1.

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

## 4. Sub-planos detalhados (por sessão)

> A numeração mantém as seções originais: as antigas seções 4–7 foram movidas
> para os arquivos de sessão, por isso o documento segue em §8.

Os planos detalhados (antigos §4–§7) foram divididos em arquivos de sessão na
pasta [`plano-implementacao-pendencias/`](plano-implementacao-pendencias/README.md).
Cada sessão é autocontida (objetivo, escopo, pré-requisitos, plano, critérios
de pronto e encerramento com testes + commit local).

| Sessão | Arquivo | Escopo (IDs) | Pré-requisitos |
|---|---|---|---|
| 00 | [Decisões e conferência](plano-implementacao-pendencias/00-decisoes-e-conferencia.md) | DR-01..DR-08, CM-14, CM-15, conferência CM-01..CM-13 | nenhum |
| 01 | [Infraestrutura de catálogo e fixtures](plano-implementacao-pendencias/01-infra-catalogo-fixtures.md) | CM-01 (passos 1–2), IM-05, IM-06, IM-10, IM-11, IM-18, IM-27 | nenhum (paralelo à 00) |
| 02 | [Mapa, preparação e tabuleiro](plano-implementacao-pendencias/02-mapa-preparacao-tabuleiro.md) | CM-01, CM-13, IM-01, IM-02, IM-04, IM-19, DR-08 | S00 + S01 |
| 03 | [Capitães, navios e comércio](plano-implementacao-pendencias/03-capitaes-navios-comercio.md) | CM-02, CM-03, CM-08..CM-11, IM-05..IM-11 | S00 + S01 + S02 |
| 04 | [Missões, rumores, glória e especialistas](plano-implementacao-pendencias/04-missoes-rumores-gloria-especialistas.md) | CM-05, CM-06, CM-07, IM-12..IM-16 | S00 + S01 + S02 + S03 |
| 05 | [Eventos, NPCs e mercantes](plano-implementacao-pendencias/05-eventos-npcs-mercantes.md) | CM-04, CM-12, IM-17, IM-18, IM-20, IM-21 | S00 + S01 + S02 + S03 |
| 06 | [Combate, saque e vitória](plano-implementacao-pendencias/06-combate-saque-vitoria.md) | IM-22..IM-27, DR-02, DR-06, DR-07, combate de CM-09/CM-10 | S00 + S03 + S04 + S05 |
| 07 | [Rede, UI e validação](plano-implementacao-pendencias/07-rede-ui-validacao.md) | IM-03, IM-28..IM-33, CM-14 (revisão) | S00 + S02..S06 + S08 (recomendado) |
| 08 | [Sala de rede local em menu/tela separados](plano-implementacao-pendencias/08-sala-rede-menu-tela-separada.md) | Separar a sala em item de menu e tela dedicada; rehidratar estado ao alternar telas; tela Jogo com abas (Turno/Porto/Decisão/Saque/Barco) em painel lateral fixo e informações em painel flutuante | nenhum (recomendado antes da S07) |

O **backlog de conferência por carta** (antigo §7) foi distribuído nas sessões
correspondentes: capitães em S03; eventos em S05; glória, missões e rumores em
S04; navios/zonas em S03/S02.

> Ao iniciar uma sessão, ler o
> [índice dos sub-planos](plano-implementacao-pendencias/README.md) e o arquivo
> da sessão. Ao final, obedecer ao encerramento obrigatório (§8.1): testes
> aplicáveis + commit local (nunca `git push`).

## 8. Sequenciamento recomendado

> Cada onda corresponde a uma ou mais sessões da pasta
> [`plano-implementacao-pendencias/`](plano-implementacao-pendencias/README.md).

### Onda 0 — Decisões e conteúdo (bloqueia o restante) — Sessão 00
1. Obter/conferir mapa oficial (CM-01) e conteúdo autorizado das famílias
   (CM-02..CM-13); registrar direitos (CM-14) e divergências (CM-15).
2. Obter decisões de regra (DR-01..DR-08) e quantidade de jogadores (DR-03).

### Onda 1 — Infraestrutura de catálogo e fixtures (pode iniciar já) — Sessão 01
1. Estruturar `mapa.xml` e leitura no `Catalogo`/`Tabuleiro` (CM-01 passo 1–2).
2. Ampliar metadados necessários (habilidades, missões, rumores, carga, carta)
   e testes que mantêm placeholder bloqueado.
3. Fechar IM-05, IM-06, IM-10, IM-11, IM-18, IM-27 como decisões de
   comportamento (isolar pontos de troca).

### Onda 2 — Incorporação por família (após conferência) — Sessões 02..05
1. Mapa → preparação/tabuleiro (CM-01, CM-13, IM-01, IM-02, IM-04, IM-19,
   DR-08) — Sessão 02.
2. Capitães/navios/comércio (CM-02, CM-03, CM-08..CM-11, IM-05..IM-11) —
   Sessão 03.
3. Missões/rumores/glória/especialistas (CM-05..CM-07, IM-12..IM-16) —
   Sessão 04.
4. Eventos/NPCs/mercantes (CM-04, CM-12, IM-17, IM-18, IM-20, IM-21) —
   Sessão 05.

### Onda 3 — Combate, saque e vitória — Sessão 06
1. Armas/modificações de combate e janelas reativas (CM-09, CM-10, IM-22..
   IM-25).
2. Saque/sucessão e ouro enterrado (DR-02, DR-06, DR-07, IM-26, IM-27).

### Onda 4 — Produto, UI e validação — Sessões 07 e 08
1. **Sessão 08 (recomendada antes da 07):** separar a Sala de rede local em
   item de menu (`mermar.sala`) e tela dedicada, removendo-a da tela Jogo e
   mantendo a rehidratação do estado compartilhado ao alternar telas; na tela
   Jogo, mover as abas (Turno/Porto/Decisão/Saque/Barco) para painel lateral
   fixo com split e exibir as informações da partida em painel lateral
   flutuante (OVERLAY, como as configurações globais).
2. Sala/rede (IM-28..IM-31 conforme decisões).
3. UI guiada (IM-32, IM-26).
4. Remover perfil provisório (IM-03) e atualizar README.
5. Validação manual em dois dispositivos (IM-33), CM-14 (revisão) e atualização
   dos relatórios.

### 8.1 Encerramento obrigatório de cada fase/onda

Ao final de cada fase (ou de cada onda concluída neste plano):

1. **Testar:** rodar a suíte aplicável — `mvn -pl plugin-mermar test` para
   mudanças do plugin e, quando houver alteração no host ou no empacotamento,
   `mvn clean install` (ou o menor comando que cubra o que mudou). Não avançar
   com testes vermelhos.
2. **Revisar:** verificar `git status` e `git diff` para confirmar que só há
   mudanças da fase (sem artefatos de build, logs, banco ou segredos).
3. **Commit local:** adicionar somente os arquivos da fase e criar um commit
   local no git, com mensagem no padrão do repositório (por exemplo,
   `feat(plugin-mermar): ...`, `fix(plugin-mermar): ...` ou
   `docs(plugin-mermar): ...`). Nunca executar `git push`.
4. **Registrar bloqueios:** se a fase depender de conteúdo/decisão externa,
   registrar o que ficou bloqueado no relatório de pendências/validação e
   commitar apenas o que foi efetivamente validado.

Exemplo:

```bash
mvn -pl plugin-mermar test
git status
git diff
git add <arquivos-da-fase>
git commit -m "feat(plugin-mermar): <resumo da fase>"
```

## 9. Riscos e armadilhas

- **Não inventar conteúdo/regra:** qualquer item sem fonte confirmada permanece
  placeholder e bloqueado (`EFEITO_PLACEHOLDER`, `MODIFICACAO_PENDENTE`,
  `placeholderBloqueado`); não criar fallback silencioso.
- **Não confundir quantidade com fidelidade:** as contagens oficiais do manual
  não provam que os PDFs/edições traduzidas correspondem ao jogo base.
- **Direitos:** não incorporar PDFs, ilustrações ou reproduções das cartas no
  JAR; registrar autorização antes de distribuir.
- **Regressão:** preservar os 293 testes verdes a cada família; usar a menor
  suíte aplicável (`mvn -pl plugin-mermar test`) e depois a suíte completa.
- **Commits locais:** encerrar cada fase/onda com testes verdes e um commit
  local no git (nunca `git push`); não misturar mudanças de fases diferentes no
  mesmo commit.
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
