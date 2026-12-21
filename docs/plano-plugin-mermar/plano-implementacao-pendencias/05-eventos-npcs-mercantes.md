# Sessão 05 — Eventos, NPCs e mercantes

> **Plano mestre:** [plano-implementacao-pendencias.md](../plano-implementacao-pendencias.md)
> · **Índice das sessões:** [README.md](README.md)

## Objetivo

Incorporar as cartas de evento e de capitães NPC, as fichas de mercador e
concluir o fluxo de rastreio/ataque mercante e as regras de eventos/NPCs.

## Escopo

- **CM-04** — eventos (34: 16 eventos + 18 NPCs).
- **CM-12** — fichas de mercador (17).
- **IM-17** — fichas de mercador e ataque mercante.
- **IM-18** — escolha manual de cargas excedentes.
- **IM-20** — eventos: regras provisórias (6 grupos).
- **IM-21** — NPCs: pilha e momento de retorno após derrota.
- **Backlog §7.2 (Eventos)**.

## Fora do escopo

- Controle de NPC em combate/rede (IM-22 → S06).
- Resolução de combate e saque (S06).
- Batalhas criadas por missões/rumores (S04) e eventos (S06).

## Pré-requisitos e bloqueios

- **S00:** decisões DR-04 e DR-05; conferência de CM-04/CM-12; CM-14 (direitos)
  e CM-15 (N05/N09 e nome de NPCs).
- **S01:** metadados/fixtures de evento e NPC, isolamento de IM-18.
- **S02:** mapa oficial (`CM-01`) para zonas de entrada/movimento dos NPCs e
  nacionalidades.
- **S03:** catálogo de carga/armas e comércio usados no ataque mercante.

## Planos detalhados

### CM-04 — Eventos (34)

- **Fonte:** relatório §Catálogos, §10 (Eventos implementados e bloqueios);
  [eventos.md](../plano-jogo/eventos.md).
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

### IM-17 — Fichas de mercador e ataque mercante

- **Fonte:** relatório §09; CM-12, CM-08.
- **Estado:** ficha placeholder encontrada por rastreio vai à trilha sem abrir
  ataque; ataque sem metadados é bloqueado.
- **Plano:** após conteúdo confirmado, liberar ataque com ícones/valores oficiais
  e nacionalidade; manter bloqueio para placeholder.
- **Aceite:** `RastreioMercanteTest`.

### IM-18 — Escolha manual de cargas excedentes

- **Fonte:** relatório §09.
- **Estado:** ordem das cartas usada como padrão determinístico.
- **Decisão necessária:** regra de escolha manual das cargas que excedem a
  capacidade (S00).
- **Plano:** aplicar a decisão no ponto isolado na S01; abrir janela de escolha
  quando confirmado e cobrir teste; enquanto isso, manter padrão documentado.

### IM-20 — Eventos: regras provisórias

| Subitem | Pendência (fonte/estado) | Plano de implementação | Teste/aceite |
|---|---|---|---|
| IM-20.1 `GUERRA_E_PAZ` | Tratamento de navios ausentes, capturados, mudança de controle de porto e efeitos concorrentes | Confirmar regra; estender `Partida`/`Npc`/porto; cobrir fixture do evento | `EventoNpcTest`: guerra/desguerra, fragata↔Man-o-War, portos proibidos |
| IM-20.2 `CLEMENCIA` | Momento exato do pagamento, condição para zero recompensa, interação com perdões de cartas | Confirmar e ajustar `pagarPerdao`; cobrir cenários | Teste de pagamento por nação, 0/1/2 recompensas e recurso já usado |
| IM-20.3 `ATAQUE_SAN_JUAN` | Duração do controle, recompensas, efeitos em capitães já no mar e NPCs | Confirmar duração/efeitos; estender efeito e estado do porto | Teste de deslocamento, retorno no turno e fim de controle |
| IM-20.4 `MUITO_QUIETO` | Comparação de tempestades iguais, eventos aninhados, esgotamento do baralho entre compras | Confirmar regras; tratar aninhamento/empate/baralho | Teste de dois eventos, tempestades iguais e baralho vazio |
| IM-20.5 `PRAGA` | Duração, tratamento das fichas sorteadas, capitão em porto bloqueado com tripulação destruída | Confirmar; ajustar bloqueio de porto e dano de tripulação | Teste de 4 fichas, porto inacessível e início de turno |
| IM-20.6 `TEMPESTADE` | Momento de avaliar "no mar", localização aleatória oficial, habilidades de imunidade × redução por sucessos | Confirmar; centralizar cálculo de intensidade/impactos | Teste de intensidades 1–5, Navegação e imunidade (Tortuga/Christian Marquis) |

- **Fonte comum:** relatório §10; [eventos.md](../plano-jogo/eventos.md).
- **Estado comum:** eventos implementados com regras provisórias; sem metadados
  confirmados permanecem placeholder.
- **Dependências:** CM-04, CM-01, CM-02 (habilidades), DR-04.

### IM-21 — NPCs: pilha e retorno após derrota

- **Fonte:** relatório §10.
- **Estado:** `Npc` limitado a 1 naval/nação + escuna e fragata piratas;
  entradas/substituições empilham capitão anterior (`pilhaNpc`); retorno usa zona
  preservada como padrão provisório; entrada agendada para fim da rodada
  indicada (padrão atual); naval vira Man-o-War em guerra.
- **Decisão necessária:** pilha oficial e momento de retorno após derrota
  (S00).
- **Plano:** após decisão, ajustar `Npc`/`Partida` e testes `EventoNpcTest`.

## Backlog de conferência — Eventos (§7.2)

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

## Critérios de pronto da sessão

- [ ] CM-04 e CM-12 incorporados com `fonte` e `data-placeholder="false"` só
      para itens conferidos.
- [ ] IM-17/IM-18 liberam o ataque mercante confirmado e mantêm bloqueio para
      placeholder.
- [ ] IM-20 (6 grupos) e IM-21 concluídos conforme decisões, com
      `EventoNpcTest`/`RastreioMercanteTest` verdes.
- [ ] N05/N09 e demais divergências registradas até decisão.
- [ ] `mvn -pl plugin-mermar test` verde.

## Encerramento da sessão (obrigatório)

1. **Testar:** `mvn -pl plugin-mermar test`.
2. **Revisar:** `git status` e `git diff`; sem artefatos de build/logs/banco.
3. **Commit local:** adicionar os arquivos da sessão e criar commit local
   (`feat(plugin-mermar): ...`). Nunca executar `git push`.
4. **Registrar bloqueios:** anotar no relatório o que continuar pendente de
   conteúdo/decisão.
