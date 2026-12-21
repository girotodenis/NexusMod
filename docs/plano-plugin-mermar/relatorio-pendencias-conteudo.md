# Relatório de pendências de conteúdo — Fase 02

> Registrado em 21/12/2026 durante a implementação da fase 02. Este relatório
> não resolve pendências: apenas evidencia o que está em placeholder, a origem
> das quantidades e o que bloqueia uma partida fiel ao jogo base.

## Situação dos catálogos

Os recursos em `plugin-mermar/src/main/resources/mermar/catalogos/` contêm
somente exemplos marcados com `data-placeholder="true"` e as quantidades
oficiais do manual (p. 2). O `Catalogo` gera uma entrada placeholder
identificada para cada item faltante e registra cada uma em log (`WARN`). O
plugin carrega o catálogo ao iniciar e expõe `conteudoCompleto() == false`
enquanto houver placeholders.

| Família | Quantidade oficial (manual p. 2) | Itens placeholder gerados | Situação / bloqueio |
| --- | ---: | ---: | --- |
| Capitães | 16 | 16 (`CAP-PLACEHOLDER-01..16`) | Atributos, habilidades, nacionalidades e direitos pendentes de conferência. |
| Embarcações | 20 | 20 (`NAV-PLACEHOLDER-01..20`) | Os cinco tipos e atributos de `navios.md` não foram incorporados como conferidos; distribuição por carta e miniaturas pendentes. |
| Eventos | 34 | 34 (`CARTA-EVENTO-PLACEHOLDER-01..34`) | Textos e efeitos individuais não resolvidos. |
| Glória | 70 | 70 (`CARTA-GLORIA-PLACEHOLDER-01..70`) | Textos e efeitos individuais não resolvidos. |
| Missões | 25 | 25 (`CARTA-MISSAO-PLACEHOLDER-01..25`) | Textos, requisitos e pendências individuais não automatizados. |
| Rumores | 25 | 25 (`CARTA-RUMOR-PLACEHOLDER-01..25`) | Textos e efeitos individuais não resolvidos. |
| Carga | 64 | 64 (`CARTA-CARGA-PLACEHOLDER-01..64`) | Inventário integral das cartas de carga ainda ausente. |
| Modificações de embarcação | 16 | 16 (`CARTA-MODIFICACAO-PLACEHOLDER-01..16`) | Efeitos individuais e exceções locais pendentes. |
| Armas especiais | 12 | 12 (`CARTA-ARMA_ESPECIAL-PLACEHOLDER-01..12`) | Efeitos individuais pendentes. |
| Fichas de demanda | 24 | 24 (`FICHA-DEMANDA-PLACEHOLDER-01..24`) | Valores e distribuição não conferidos. |
| Fichas de mercador | 17 | 17 (`FICHA-MERCADOR-PLACEHOLDER-01..17`) | Nacionalidades e efeitos não conferidos. |
| Fichas de recompensa | 20 | 20 (`FICHA-RECOMPENSA-PLACEHOLDER-01..20`) | Trilhas e valores não conferidos. |

Total: 343 itens oficiais, todos em placeholder nesta fase. `TipoFicha`
mantém `MODIFICACAO` e `ARMA_ESPECIAL` para as fichas de porto das fases
seguintes; a contagem oficial desses componentes está em `cartas.xml` para não
duplicar a família.

## Mapa

- Existem **17 zonas marítimas**, mas adjacências, direções, portos,
  nacionalidades, efeitos locais e a identificação da zona sem porto ainda não
  foram inventariados de forma legível e conferida.
- O domínio fornece apenas o esqueleto `Nacao`, `ZonaMaritima` e `Porto`.
- A tela atual continua usando o mapa placeholder de 17 zonas da fase 01; ele
  não deve ser apresentado como mapa oficial.

## Pendências que bloqueiam a partida fiel completa

1. Catálogo autorizado e conferido de mapa (zonas, adjacências, portos,
   nacionalidades e efeitos locais).
2. Cartas de carga integralmente inventariadas e confirmação individual dos
   efeitos de todas as cartas, modificações, armas e fichas.
3. Atributos e habilidades dos 16 capitães, nacionalidades e regras ambíguas
   apontadas em `capitaes.md`.
4. Conferência dos cinco tipos de embarcação, quantidades por carta e
   disponibilidade de miniaturas.
5. Autorização de uso/distribuição de textos, nomes e imagens; nenhum PDF ou
   conteúdo protegido foi embutido no JAR.
6. Demais decisões registradas na seção 19 de
   [regras e mecânicas](plano-jogo/regras-e-mecanicas.md).

## Sala e rede local (fase 03)

- A **quantidade de jogadores** continua pendente (seção 19). A sala usa um
  intervalo **provisório configurável** em
  `plugin-mermar/src/main/resources/mermar/rede.properties`
  (`mermar.sala.minJogadores`, `mermar.sala.maxJogadores`,
  `mermar.sala.intervaloConfirmado=false`). O início é recusado fora desse
  intervalo; a interface e as mensagens de recusa deixam claro que o intervalo
  ainda não foi confirmado. O valor padrão 2–5 apenas parametriza o teste.
- A comunicação usa somente `java.net.Socket`/`ServerSocket`, com framing de
  4 bytes big-endian + envelope JSON próprio, servidor autoritativo, heartbeat
  ping/pong, reconexão com identidade/token e sequências idempotentes por
  jogador. Visões privadas são geradas por destinatário; tokens e segredos de
  outros jogadores não entram no snapshot nem na visão enviada.
- Decisão pendente aguarda sem avançar automaticamente; a reconexão restaura a
  visão autorizada e o comando repetido não é aplicado duas vezes.
- Continuam **não decididos e não implementados** nesta fase: descoberta
  automática de sala, perda definitiva do anfitrião, abandono permanente de
  jogador e persistência da sessão em disco.

## Preparação da partida (fase 04)

- A **quantidade de jogadores** segue pendente (seção 19). A fase 04 reutiliza
  o intervalo configurável de `rede.properties` e continua recusando início
  fora dele, sem inferir limites pela quantidade de cartas, fichas ou outros
  componentes.
- A distribuição inicial usa o **mapa placeholder** da fase 01: 17 zonas
  (`Z01..Z17`) e 16 portos provisórios (`P01..P16`), ficando `Z17` como zona
  sem porto. A identificação real dos portos, zonas e locais das missões
  permanece dependente do catálogo oficial do mapa.
- Os atributos iniciais de escuna e caravela usados na preparação vêm de
  `navios.md` (escuna 2/2/2/1/4; caravela 3/4/1/1/2 para rigidez, carga,
  tripulação, canhões e manobrabilidade) e continuam marcados como
  placeholder até a conferência autoritativa das embarcações. O catálogo de
  capitães, cartas e fichas também permanece integralmente em placeholder.
- As duas missões reveladas são sorteadas do baralho, mas seus **locais
  indicados** ainda não são associados porque dependem do conteúdo estruturado
  das cartas e do mapa confirmado.
- A aleatoriedade de produção (`ThreadLocalRandom`) é separada da aleatoriedade
  injetada nos testes. O sorteio do primeiro jogador é registrado no estado da
  preparação, e a revelação de capitães e embarcações só ocorre quando todos
  concluem a escolha secreta.

## Tabuleiro e informações (fase 05)

- O **mapa oficial continua pendente** (seção 19): `Tabuleiro` usa uma topologia
  placeholder em anel com as 17 zonas (`Z01..Z17`), 16 portos provisórios
  (`P01..P16`, `Z17` sem porto), nacionalidade `DESCONHECIDA` e todas as fichas
  marcadas com `placeholder=true`. A malha fica isolada em
  `Tabuleiro.criarTopologiaPlaceholder()` para troca futura; a visão pública
  expõe `mapaPlaceholder=true` e `avisoMapa`, e o tabuleiro Java2D exibe a marca
  `MAPA PLACEHOLDER` — o mapa nunca é apresentado como oficial.
- Demandas e modificações por porto permanecem **viradas para baixo** até uma
  revelação explícita no servidor (`revelarDemanda`/`revelarModificacao`); os
  identificadores e textos ocultos não entram na visão pública.
- A trilha de glória usa os valores públicos já existentes e a meta padrão 10
  das regras. A trilha de recompensas permanece marcada como placeholder
  (`trilhaRecompensas.placeholder=true`) até valores/posições oficiais; as
  trilhas de mercadores mostram as 17 fichas viradas para baixo e as reservas
  vêm das quantidades oficiais dos catálogos.
- As posições públicas distinguem **porto** (`local=PORTO`, com porto e zona) e
  **mar** (`local=MAR`). Enquanto os capitães estiverem em placeholder, o porto
  de origem não corresponde a um porto do mapa; a posição é exibida como
  pendente, sem inventar uma zona de origem.
- `VisaoPublica` é calculada de forma idêntica para todos os participantes;
  `VisaoPrivada` contém somente os recursos do destinatário (capitão, navio,
  danos/localizações, ouro exato, carga, cartas, missão, rumor, ouro enterrado),
  decisão pendente com opções legais e mensagens privadas. O histórico público
  só recebe ações/efeitos públicos; enterro de ouro é anunciado sem a quantia.
- Após a revelação da preparação, os indicadores públicos exibem rodada 1,
  primeiro jogador sorteado e 3 ações restantes como estado inicial; a transição
  real de rodadas/turnos e o consumo de ações pertencem à fase 06.
- A reconexão reenvia a visão pública e a visão privada autorizada do jogador a
  partir do estado canônico do servidor, sem duplicar ações nem revelar dados
  alheios.
- Continua pendente o catálogo oficial do mapa (adjacências, portos,
  nacionalidades, efeitos locais, locais de missão) e a definição textual das
  trilhas de recompensas/mercadores.

## Rodadas, turnos, movimento e perícias (fase 06)

- O ciclo de rodada executa e registra as etapas na ordem **trilha de
  mercadores → compra do evento → ativação de NPCs → resolução do evento →
  turnos**. Trilha de mercadores, ativação de NPCs e efeito do evento são
  esqueletos via `GanchosPartida` (fases 09–10): a ordem e as janelas de
  suspensão já são respeitadas e testadas. Sem carta de evento no baralho da
  preparação, a partida encerra imediatamente (`motivoEncerramento =
  SEM_CARTA_EVENTO`).
- Cada turno tem até 3 ações principais (mover, rastrear, ação de porto) e a
  ação de porto é limitada a 1 por turno. Passar encerra as ações restantes; ao
  consumir a terceira ação o turno avança automaticamente. A ordem dos turnos
  começa no primeiro jogador sorteado e segue a ordem dos participantes em cada
  rodada.
- O movimento aceita apenas zona adjacente ↔ zona e porto ↔ mar da própria
  zona; porto → mar → zona adjacente → porto consome 3 ações. Com o mapa e os
  capitães ainda em placeholder, as posições iniciais podem ficar pendentes e o
  movimento é recusado com mensagem clara até a confirmação do mapa/origens.
- Proibições de porto por recompensa usam a nacionalidade do porto (hoje
  `DESCONHECIDA` nos portos placeholder) e têm o porto de origem como exceção;
  `Port Royal` e demais exceções/efeitos locais permanecem no gancho
  `excecaoPortoProibido` até confirmação. A trilha de recompensas aceita níveis
  0–5 e será consumida na fase 09.
- Ao sair de um porto, a carga excedente à capacidade atual do navio é
  descartada automaticamente (mantendo as primeiras cartas); a escolha manual
  de qual carga descartar/ordem específica ainda depende da regra aplicável.
- `TestePericia` usa o dado de 6 faces da fase 02 (4 números + 2 caveiras),
  somando valor da perícia e modificadores válidos (fornecidos por ganchos, não
  pelo cliente), com critério explícito de sucesso, quantidade de sucessos e
  desempate por soma numérica. Partidas reais usam `Dado.aleatorio()`; testes
  injetam resultados fixos. O histórico de testes é público e auditável, sem
  dados privados.
- Janelas de suspensão (`JanelaSuspensao`) param a resolução no ponto correto
  (início de rodada, entrada no mar, rastreio) e retomam pela opção escolhida
  sem repetir efeitos/rolagens; decisões reativas podem ser resolvidas por
  jogador fora do turno. A infraestrutura comporta uma decisão pendente por vez
  e servirá às fases 09–11.
