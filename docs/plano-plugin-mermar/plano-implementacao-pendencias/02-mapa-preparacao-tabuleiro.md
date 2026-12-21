# Sessão 02 — Mapa, preparação e tabuleiro

> **Plano mestre:** [plano-implementacao-pendencias.md](../plano-implementacao-pendencias.md)
> · **Índice das sessões:** [README.md](README.md)

## Objetivo

Incorporar o mapa oficial conferido e substituir a topologia placeholder em
preparação, tabuleiro, visões e trilhas; concluir DR-08 (Port Royal/exceções)
com base no mapa confirmado.

## Escopo

- **CM-01** — mapa oficial (passos 3–6; passos 1–2 vêm da S01).
- **CM-13** — fichas de recompensa (20).
- **IM-01** — topologia oficial no `Tabuleiro`.
- **IM-02** — preparação: distribuição e locais das missões.
- **IM-04** — trilhas de recompensas/mercadores placeholder.
- **IM-19** — recompensas: trilha e nacionalidades de zona.
- **DR-08** — Port Royal e exceções de porto proibido (decisão da S00).
- **Backlog §7.6 — Zonas** (conferência de adjacências/efeitos locais).

## Fora do escopo

- Capitães, navios, cartas e fichas de carga/mercador (S03/S05).
- Prêmios por guerra (DR-05 é decisão da S00; ajustes finos de combate ficam em
  S06).

## Pré-requisitos e bloqueios

- **S00:** conferência do mapa (CM-01) e decisão DR-08; conferência de CM-13.
- **S01:** leitura de `mapa.xml` no `Catalogo`/`Tabuleiro`.
- **S03:** capitães confirmados (para derivar portos/nacionalidades em IM-02).
  Se os capitães ainda não estiverem confirmados, manter os placeholders e
  registrar o bloqueio, concluindo o restante.

## Planos detalhados

### CM-01 — Catálogo oficial do mapa

- **Fonte:** relatório §Mapa, §Preparação, §Tabuleiro, §Rodadas, §Rastreio e
  §Pendências que bloqueiam item 1;
  [zonas-e-vizinhos.md](../plano-jogo/zonas-e-vizinhos.md);
  [regras-e-mecanicas.md](../plano-jogo/regras-e-mecanicas.md) §19 (Mapa).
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
     local) e validar simetria das adjacências nos dois sentidos. *(iniciado/previsto na S01)*
  2. Criar `plugin-mermar/src/main/resources/mermar/catalogos/mapa.xml`
     (`data-placeholder="true"` até conferência, com `fonte` obrigatório ao
     deixar de ser placeholder) e fazer `Catalogo`/`Tabuleiro` consumirem-no.
     *(iniciado/previsto na S01)*
  3. Corrigir/registrar as inconsistências de §2.1 do plano mestre:
     `Trinidade`→`Trinidad`, `Mar do Carige`/`Mar do caribe`→`Mar do Caribe`,
     `Totuga`→`Tortuga`, `Base-Terre`→`Basse-Terre`, linha duplicada em Santo
     Domingo e `Maracaibo` fora das 17 zonas.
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

### IM-01 — Topologia oficial no tabuleiro

- **Fonte:** relatório §05, §Mapa.
- **Estado:** anel placeholder `Z01..Z17` isolado em
  `Tabuleiro.criarTopologiaPlaceholder()`.
- **Plano:** após CM-01, criar `criarTopologiaOficial()` com portos, nações,
  adjacências e efeitos; trocar a chamada padrão; manter placeholder só em
  testes; propagar `mapaPlaceholder` das origens.
- **Aceite:** `TabuleiroTest`/`TabuleiroPanelTest` verdes; UI não exibe marca
  placeholder com mapa oficial.

### IM-02 — Preparação: distribuição e locais das missões

- **Fonte:** relatório §04.
- **Estado:** preparação usa mapa placeholder e não associa locais das missões.
- **Plano:** consumir CM-01/CM-06 para mapear portos e locais; sortear duas
  missões e expor locais estruturados; validar capitães/embarcações contra o
  catálogo confirmado.
- **Aceite:** `PreparacaoTest`/`PreparacaoRedeTest` cobre distribuição no mapa
  oficial e locais de missão.
- **Dependências:** CM-01, CM-02 (capitães/portos), CM-06 (locais de missão —
  pode permanecer pendente se as missões não estiverem confirmadas).

### IM-04 — Trilhas de recompensas/mercadores placeholder

- **Fonte:** relatório §05/§09.
- **Estado:** trilha de recompensas `placeholder=true`; fichas de mercador
  viradas para baixo com reservas oficiais.
- **Plano:** após CM-12/CM-13, remover marcações placeholder e consumir valores
  confirmados na visão/tabuleiro; manter avisos enquanto houver pendência.
- **Aceite:** `TabuleiroTest`/`PartidaVisaoTest`.
- **Dependências:** CM-13 (feito aqui) e CM-12 (S05); se CM-12 não estiver
  confirmado, marcar apenas a parte de recompensas e registrar o bloqueio.

### IM-19 — Recompensas: trilha e nacionalidades de zona

- **Fonte:** relatório §09; CM-13, CM-01.
- **Estado:** nacionalidade de zona derivada do porto e ajustável;
  `placeholder=true` na trilha.
- **Plano:** após CM-01/CM-13, usar dados confirmados; cobrir
  `RecompensaPremioTest` e `TabuleiroTest`.
- **Dependências:** DR-05 (decisão da S00), CM-01, CM-13.

### DR-08 — Port Royal e exceções de porto proibido (implementação)

- **Fonte:** relatório §06 e §09.
- **Decisão:** confirmada na S00.
- **Plano:** com o mapa oficial (CM-01), substituir o reconhecimento heurístico
  de Port Royal por efeito local confirmado; aplicar as demais exceções
  confirmadas e cobrir em `MovimentoTest`/`Porto`/`RecompensaPremioTest`.
- **Aceite:** proibição de porto por recompensa usa nacionalidade oficial e
  exceções confirmadas; teste cobre Port Royal e porto de origem.

## Backlog de conferência — Zonas (parte de §7.6)

- **Zonas (CM-01):** conferir as 17 adjacências/direções e portos; efeitos
  locais confirmados só em Nassau, Havana, Old Providence, Tortuga e Port Royal
  (parcial); 12 zonas "não confirmadas"; corrigir grafias e Maracaibo (§2.1 do
  plano mestre).
- Detalhar cada zona com: vizinhos por lado, letra N/S/L/O em cada borda, zona
  alcançada ao sair pela borda, porto associado e nacionalidade. A ausência ou
  ilegibilidade bloqueia o fechamento, sem preencher lacuna por suposição.

## Critérios de pronto da sessão

- [ ] `mapa.xml` com os dados conferidos e `fonte`; `Tabuleiro` usa
      `criarTopologiaOficial()` e a UI não mostra `MAPA PLACEHOLDER`.
- [ ] Zona sem porto identificada e nacionalidades oficiais aplicadas.
- [ ] CM-13 incorporado e `trilhaRecompensas.placeholder` atualizado conforme o
      estado real.
- [ ] IM-02 usa mapa/capitães/missões confirmados (ou bloqueio registrado).
- [ ] DR-08 aplicado com teste.
- [ ] `mvn -pl plugin-mermar test` verde.

## Encerramento da sessão (obrigatório)

1. **Testar:** `mvn -pl plugin-mermar test` (e `mvn clean install` se alterar
   empacotamento/host).
2. **Revisar:** `git status` e `git diff`; sem artefatos de build/logs/banco.
3. **Commit local:** adicionar os arquivos da sessão e criar commit local
   (`feat(plugin-mermar): ...`). Nunca executar `git push`.
4. **Registrar bloqueios:** anotar no relatório o que dependeu de conteúdo
   não confirmado.
