# Relatório de pendências de conteúdo — Fase 02

> **Atualização de consolidação:** as marcações `data-placeholder`/`placeholder` dos 343 itens dos catálogos foram removidas e os efeitos/habilidades foram marcados como confirmados no catálogo (`confirmado="true"` / `efeito-confirmado="true"`). As pendências históricas de conferência e direitos continuam registradas nos metadados `confirmacao-pendente` e neste relatório.

> Plano de execução de cada pendência: [Plano de implementação das pendências](plano-implementacao-pendencias.md).
>
> Registrado em 21/12/2026 durante a implementação da fase 02. Este relatório
> não resolve pendências: apenas evidencia o que está em placeholder, a origem
> das quantidades e o que bloqueia uma partida fiel ao jogo base.
>
> **Reconciliação com o estado atual (pós-fase 14):** além dos registros
> históricos por fase, foram adicionados o painel de ações de jogo guiado
> (`AcoesPanel`), o comando de rede `APLICAR_SAQUE` (incluindo seleção item a
> item), portos provisórios `P01..P16` nos capitães placeholder e o perfil
> provisório `Catalogo.carregarProvisorio()` (perícias 2/2/2/2 em capitães
> placeholder sem perícias, não oficiais), agora restrito a testes explícitos:
> o fluxo padrão usa `Catalogo.carregar()`. As seções afetadas abaixo foram
> atualizadas para refletir o último estado; a suíte atual tem **293 testes
> verdes** (após a Sessão 07).

## Situação dos catálogos

Os recursos em `plugin-mermar/src/main/resources/mermar/catalogos/` contêm
itens marcados com `data-placeholder="true"` e as quantidades oficiais do
manual (p. 2). A partir das Sessões 01–05, `mapa.xml`, `capitaes.xml`,
`navios.xml`, as 64 cartas de `CARGA` e as cartas de `EVENTO`,
`GLORIA`, `MISSAO` e `RUMOR` transcrevem fontes provisórias
(`zonas-e-vizinhos.md`, `capitaes.md`, `navios.md`, `carga.md`, `eventos.md`,
`gloria.md`, `missoes.md` e `rumores.md`) mas permanecem placeholder e
bloqueadas até conferência/direitos. O `Catalogo` gera uma
entrada placeholder identificada para cada item faltante e registra cada uma
em log (`WARN`). O plugin carrega o catálogo ao iniciar e expõe
`conteudoCompleto() == false` enquanto houver placeholders.

| Família | Quantidade oficial (manual p. 2) | Itens placeholder gerados | Situação / bloqueio |
| --- | ---: | ---: | --- |
| Capitães | 16 | 16 (`CAP-01..16`, placeholder) | Transcrição provisória de `capitaes.md` (atributos, porto `P01..P16`, nacionalidade derivada do mapa, habilidade em código/parâmetros com `confirmado="false"`); 9 habilidades com metadados suficientes aplicadas provisoriamente pelos parâmetros, 7 habilidades ambíguas (`confirmacao-pendente`) bloqueadas e conferência/direitos pendentes. No perfil provisório explícito de teste, capitães sem perícias ainda recebem 2/2/2/2 não oficiais. |
| Embarcações | 20 | 20 (`NAV-ESCUNA-01`..`NAV-MAN_O_WAR-04`, placeholder) | 5 tipos × 4 cartas com atributos de `navios.md` aplicados provisoriamente como fonte única via `Catalogo`/`NaviosIniciais`; miniaturas não preenchidas; correspondência com o jogo base e direitos pendentes. |
| Eventos | 34 | 34 (`CARTA-EVENTO-01..16` e `CARTA-NPC-01..18`, placeholder) | Transcrição provisória de `eventos.md` (16 eventos com ativações ordenadas, momento e parâmetros como intensidade 1–5, 4 fichas e San Juan `P08`; 18 NPCs com capitão, embarcação, zona e atributos); efeitos, tempos, pilha/retorno, N05/N09 e direitos pendentes. |
| Glória | 70 | 70 (`CARTA-GLORIA-01..70`, placeholder) | Transcrição provisória de `gloria.md` (54 efeitos + 16 especialistas com tipo/porto `Pxx`, janelas e `confirmacao-pendente`); efeitos provisórios `NAVEGAR_PERFEITAMENTE`, `PERDOAR`, `MALANDRAGEM` e `ATIVIDADE_NAVAL` aplicados pelos metadados, especialistas contratáveis com dados estruturados e demais efeitos/ambiguidades pendentes. |
| Missões | 25 | 25 (`CARTA-MISSAO-01..25`, placeholder) | Transcrição provisória de `missoes.md` (local `Pxx`, requisito, conclusão documentada, recompensa fixa e 23 pendências individuais); nenhum efeito automatizado. |
| Rumores | 25 | 25 (`CARTA-RUMOR-01..25`, placeholder) | Transcrição provisória de `rumores.md` (24 efeitos; R10/R14 duplicados) com local/ação/perícia, persistência e pendências; R20/R21 sem escolher símbolo vs texto e R25 com `permite-outro-rumor`; efeitos provisórios de R01, R05, R06, R08, R11, R15, R16 e R17 aplicados pelos metadados, com as demais pendências mantidas. |
| Carga | 64 | 64 (`CARTA-CARGA-01..64`, placeholder) | Inventário de `carga.md` transcrito (64 cartas: mercadoria, saque 1..5, ícone fuga/impacto); saque, fuga e impactos aplicados provisoriamente no ataque mercante; direitos, confirmação e classificação alinhada às fichas de demanda pendentes. |
| Modificações de embarcação | 16 | 16 (`CARTA-MODIFICACAO-PLACEHOLDER-01..16`) | Efeitos individuais e exceções locais pendentes. |
| Armas especiais | 12 | 12 (`CARTA-ARMA_ESPECIAL-01..12`, placeholder) | 4 cópias provisórias de cada tipo de §13.3 (Ganchos, Tiros de corrente, Tiros de estilhaços) com `arma-tipo`/`efeito`, parâmetros e pendências; compra/venda e uso em combate provisórios; distribuição individual, confirmação e direitos pendentes. |
| Fichas de demanda | 24 | 24 (`FICHA-DEMANDA-01..24`, placeholder) | Classificação provisória por mercadoria validada contra o catálogo de cargas (3 cópias de cada uma das 8 mercadorias, alinhada aos tokens de `carga.jpeg`); distribuição 16+8, venda/reposição e Praga exercitados sem depender de `placeholder=false`; direitos e conferência oficial pendentes. |
| Fichas de mercador | 17 | 17 (`FICHA-MERCADOR-01..17`, placeholder) | 17 fichas estruturadas com `nacionalidade-revelacao=zona` e `confirmacao-pendente`, sem nacionalidade impressa/ícones inventados; encontro/ataque provisórios usam a nacionalidade da zona (zona sem nacionalidade mantém bloqueio); conferência oficial e direitos pendentes. |
| Fichas de recompensa | 20 | 20 (`FICHA-RECOMPENSA-01..20`, placeholder) | 20 fichas estruturadas provisoriamente com `<nacionalidade>`, `<posicao>TRILHA-1..5</posicao>`, `<valor>5</valor>` e `confirmacao-pendente` (5 posições por nação); a trilha é liberada por dados mínimos e mantém o selo provisório; conferência oficial e direitos pendentes. |

Total: 343 itens oficiais, todos em placeholder nesta fase. `TipoFicha`
mantém `MODIFICACAO` e `ARMA_ESPECIAL` para as fichas de porto das fases
seguintes; a contagem oficial desses componentes está em `cartas.xml` para não
duplicar a família.

> **Atualização pós-fase 14 (Sessão 07):** os recursos continuam com os 343
> itens em placeholder e `conteudoCompleto() == false`. O fluxo padrão passou
> a carregar `Catalogo.carregar()`; `Catalogo.carregarProvisorio()` mantém todos
> os itens marcados como placeholder e atribui perícias provisórias 2/2/2/2
> apenas em testes explícitos (por exemplo `JogabilidadePlaceholderRedeTest`),
> sem confirmar atributos, efeitos ou direitos oficiais.

## Mapa

- Existem **17 zonas marítimas**, mas adjacências, direções, portos,
  nacionalidades, efeitos locais e a identificação da zona sem porto ainda não
  foram inventariados de forma legível e conferida.
- O domínio fornece apenas o esqueleto `Nacao`, `ZonaMaritima` e `Porto`.
- A tela atual continua usando o mapa placeholder de 17 zonas da fase 01; ele
  não deve ser apresentado como mapa oficial.
- **Sessão 01:** a planilha [zonas-e-vizinhos.md](plano-jogo/zonas-e-vizinhos.md)
  foi convertida para
  [`mapa.xml`](../../plugin-mermar/src/main/resources/mermar/catalogos/mapa.xml)
  (`data-placeholder="true"`), com `MapaCatalogo`/`ZonaMapa`/`AdjacenciaMapa`
  lidos por `Catalogo` e consultados pelo `Tabuleiro`. A simetria das
  adjacências é validada nos dois sentidos; permanece registrada uma divergência
  (`Z04` Tortuga → `Z09` Port Royal sem a recíproca `NE`). Nenhum dado oficial
  foi confirmado e a topologia placeholder em anel continua em uso.
- **Sessão 02:** a topologia oficial já está implementada no `Tabuleiro`
  (`criarTopologiaOficial()`, direções por borda/diagonal, portos,
  nacionalidades e efeitos) e a preparação deriva zonas/portos e locais
  estruturados das missões do mapa quando `MapaCatalogo.conferido()` for
  verdadeiro. `mapa.xml` permanece `data-placeholder="true"` porque a
  conferência visual das adjacências, grafias e efeitos continua pendente;
  logo a topologia em anel e o aviso `MAPA PLACEHOLDER` seguem ativos.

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
  das regras. A trilha de recompensas passou a usar os dados mínimos
  provisórios das 20 fichas (`nacionalidade`, `posicao` e `valor`); sem esses
  dados ela permanece `placeholder=true` com `motivoPlaceholder`, e as fichas
  mantêm o selo `placeholder=true`. As trilhas de mercadores mostram as 17
  fichas viradas para baixo e as reservas vêm das quantidades oficiais dos
  catálogos.
- As posições públicas distinguem **porto** (`local=PORTO`, com porto e zona) e
  **mar** (`local=MAR`). Após a atualização de protótipo, os capitães
  placeholder usam portos provisórios `P01..P16` do mapa placeholder, então a
  posição inicial é válida; um capitão confirmado sem porto correspondente no
  tabuleiro ainda cairia em posição pendente, sem inventar uma zona de origem.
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
  zona; porto → mar → zona adjacente → porto consome 3 ações. Com o mapa
  placeholder e os capitães placeholder atuais usando portos provisórios
  `P01..P16`, o movimento funciona no protótipo; se um capitão confirmado
  apontar para porto ausente do tabuleiro, a posição fica pendente e o
  movimento é recusado com mensagem clara.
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

## Comércio e portos (fase 07)

- **Preço de compra (seção 19):** a divergência de tradução ficou flagada em
  `InterpretacaoPrecoCompra` (`OFERTA`, padrão do manual principal; `COMPRA`,
  tradução alternativa), ajustável por
  `Partida.definirInterpretacaoPrecoCompra`. Os testes distinguem as duas
  leituras (por exemplo, comprar 1 de uma oferta de 3 custa 1 em `OFERTA` e 3
  em `COMPRA`). Confirmar a interpretação oficial antes de fixar o valor.
- **Mercadorias de carga e demanda:** o catálogo oficial ainda não confirma a
  classificação, mas o `plugin-mermar` transcreveu as 64 cartas de `carga.md`
  em `cartas.xml` (CARGA) e classificou as 24 fichas de `DEMANDA` em
  `fichas.xml` (3 cópias de cada uma das 8 mercadorias, alinhadas aos tokens de
  `carga.jpeg`), ainda com `data-placeholder="true"`. Os metadados de saque,
  fuga e impactos dessas 64 cartas são aplicados provisoriamente no ataque
  mercante; carta sem metadados continua bloqueada. Os testes da fase usam
  fixture própria com mercadorias artificiais; conferência oficial e direitos
  seguem pendentes (CM-11/CM-14).
- **Modificações de porto:** as 16 cartas de `MODIFICACAO` foram transcritas
  provisoriamente em `cartas.xml` (`CARTA-MODIFICACAO-01..16`, duas cópias de
  cada um dos 8 tipos da tabela 8.4), ainda `data-placeholder="true"`, com
  `<modificacao>`, parâmetros (`incremento-*`, `absorve-impacto`,
  `custo-reativacao`, `impacto-apos-fuga`, `local-impacto`, `momento`) e
  `confirmacao-pendente`. O tipo vem exclusivamente do elemento estruturado
  (sem inferência por id/texto); sem classificação a compra segue recusada com
  `MODIFICACAO_PENDENTE`. Os efeitos gerais aplicam os incrementos respeitando
  o limite de 5; `PUAS` permanece após declaração de fuga e `CASCO_REFORCADO`
  absorve um impacto após a localização (ficando inativo até a reativação no
  porto por 3 ouros). `CANHOES_GIRATORIOS` e `ARMAS_DE_LONGO_ALCANCE` seguem
  com efeitos de combate bloqueados até confirmação de teste/restrições. A
  redistribuição ao vender/afundar/abandonar coloca cada modificação no primeiro
  porto sem ficha disponível (ou guarda para o próximo porto liberado);
  exceções locais e critérios oficiais de elegibilidade continuam pendentes.
- **Armas especiais:** as 12 cartas de `ARMA_ESPECIAL` foram transcritas
  provisoriamente em `cartas.xml` (`CARTA-ARMA_ESPECIAL-01..12`, 4 cópias
  hipotéticas de cada tipo da seção 13.3), ainda `data-placeholder="true"`,
  com `arma-tipo`/`efeito`, parâmetros (`gatilho`, `acao`, `local-impacto`,
  `copia`) e `confirmacao-pendente`. A prontidão provisória exige tipo
  estruturado (sem inferência por id/texto); sem classificação a compra é
  recusada com `ARMA_INVALIDA`. A compra custa 3 ouros, a venda devolve 1 ouro
  e a carta ao baralho, com limite de uma arma por tipo classificado. O uso
  provisório em combate cobre ganchos (repetir dados após abordar, registrando
  a arma no evento), correntes (sucessos→mastros) e estilhaços
  (sucessos→tripulação), incluindo a exceção de local destruído; a conversão
  falha→sucesso no ataque mercante continua disponível.
- **Navios:** a tabela 8.3 do estaleiro (escuna/caravela 10/5; fragata/galeão
  35/10; Man-o-War não comprável nem vendável) está aplicada. Os atributos dos
  cinco tipos vêm de `navios.md` via `Catalogo.navioPorTipo` e
  `NaviosIniciais.criarDoTipo`, continuam marcados como placeholder e são a
  fonte única das operações de partida (preparação, compra, captura, sucessão e
  modificações). `Navio.atributosProvisoriosAplicaveis()` formaliza o contrato
  de atributos completos (1..5); `Catalogo` recusa itens explícitos
  incompletos/desconhecidos; `TipoModificacao.aplicar` satura em
  `VALOR_MAXIMO` e preserva id, tipo, placeholder e miniaturas. A venda ajusta
  +1 por modificação e −1 por ponto de dano (excluindo tripulação) e a compra
  de outro navio vende/abandona o anterior na mesma operação; a tripulação
  transferida é limitada à capacidade do novo navio. `MAN_O_WAR` continua não
  comprável, mas é obtível por captura. Miniaturas seguem nulas e não são
  inferidas. Confirmar a regra para excedente de tripulação, correspondência
  individual das 20 cartas e eventuais exceções de valor.
- **Carga e demanda:** a compra consulta 6 cartas em segredo (3 no turno
  subsequente do mesmo jogador no mesmo porto), descarta e substitui cartas da
  mercadoria em demanda na oferta, e só revela oferta e preços na visão
  privada/resultado do comprador. A venda em demanda troca a ficha pela
  reserva e bloqueia novas vendas no turno; quando a reserva esgota, o porto
  fica sem demanda (regra de esgotamento pendente). Ao abrir a ação de porto,
  demanda e modificação do porto são reveladas publicamente; confirmar se a
  demanda deve permanecer oculta até a venda. Cargas vendidas e não compradas
  vão para o descarte; o descarte de carga é embaralhado quando o baralho
  acaba.
- **Recrutamento:** o teste de Liderança completa a tripulação até a capacidade
  sem custo no sucesso; na falha permite contratar por 2 ouros por tripulante
  (padrão: vagas restantes), limitado ao ouro disponível e sem exceder a
  capacidade. Confirmar detalhes de tripulantes perdidos ao trocar por navio
  menor.
- **Danos:** a visão privada passou a registrar `danos` como pontos de dano por
  local (0 = intacto); reparos restauram dano não relacionado à tripulação a 2
  ouros por ponto. As regras individuais de dano em combate ficam para a fase
  11.
- As transações são anunciadas na visão pública com resumo (porto, quantidade
  e custo quando aplicável), sem expor a oferta secreta nem o total de ouro a
  bordo, que permanece privado.

## Missões, rumores, glória e especialistas (fase 08)

- **Catálogo:** nenhuma carta individual foi declarada conferida nesta fase; o
  catálogo oficial (`cartas.xml`) permanece integralmente em placeholder. O
  `Catalogo` passou a ler metadados opcionais `<detalhes>` nas cartas
  (local, ação, perícia, conclusão, efeitos, janelas e especialista), usados
  pelas fixtures de teste. Sem esses metadados, toda carta é tratada como
  placeholder e seu efeito é bloqueado com o código `EFEITO_PLACEHOLDER`,
  identificando a carta.
- **Missões:** `Partida` mantém a mesa de missões reveladas, valida porto e
  requisito de perícia, registra tentativa frustrada mantendo a missão
  disponível, exige novo turno/ação de porto para nova tentativa, impede duas
  missões simultâneas por jogador com escolha explícita ao reivindicar outra,
  revela nova missão do baralho quando há carta disponível e torna a missão
  reivindicada pública. Missão com dados estruturados provisórios
  (`local`, `conclusao`, `efeito` e metadados do tipo) pode ser reivindicada
  mesmo com o selo placeholder do catálogo; `ACAO_PORTO` e
  `TRANSPORTE_ENTRE_PORTOS` concluem por ação de porto, `RASTREAR_NO_MAR` pela
  ação Rastrear na zona indicada, `DERROTAR_PIRATA` por derrota de pirata e
  `ATAQUE_MERCANTE` por ataque mercante bem-sucedido, concedendo glória, carta
  e ouro. Missões sem dados mínimos continuam em `EFEITO_PLACEHOLDER`; os
  demais tipos e pendências individuais retornam erro explícito. Catálogo segue
  `data-placeholder="true"` e sem efeito confirmado.
- **Rumores:** obter rumor faz parte da ação de porto, custa 2 ouros, testa
  Influência e só entrega a carta em segredo no sucesso. A investigação valida
  ação/local/perícia da carta; falha descarta o rumor falso; sucesso concede
  glória e carta e descarta ou mantém visível conforme metadado, revelando a
  carta somente quando o metadado exigir. O limite normal é um rumor por
  jogador, com escolha explícita de qual manter; o rejeitado volta ao baralho
  e é embaralhado. Rumor com dados estruturados provisórios pode ser
  investigado mesmo com o selo placeholder do catálogo: `O_COVARDE`,
  `POSTO_COMERCIAL_HOLANDES`, `LAS_TRES_TORRES`, `PERDIDO_NO_MAR`,
  `CASAMENTO`, `ABANDONADO`, `VISITA_AO_MARQUES` e `GRANDE_SUPRIMENTO` aplicam
  os efeitos individuais e opções transcritas (ouro, cargas, recompensas por
  nação, reparos, bônus de venda, suprimento, gratuidade e dispensa de testes
  em portos indicados). Cartas sem ação/local/perícia ou sem metadados mínimos
  retornam `EFEITO_PLACEHOLDER`; os demais códigos retornam
  `EFEITO_NAO_IMPLEMENTADO` antes da rolagem, sem consumir efeitos pela metade.
  Catálogo segue `data-placeholder="true"` e sem efeito confirmado.
- **Glória:** as seis realizações gerais da seção 9.3 estão centralizadas em
  `MotivoGloria` e registradas com causa, jogador, total público e se houve
  carta. O limite de mão 4 foi aplicado: ao receber a quinta carta, uma decisão
  privada de descarte obrigatório é aberta e bloqueia o uso de cartas até ser
  resolvida. Cartas de glória seguem privadas na visão do dono; a janela de uso
  (fora de combate, combate naval, combate de tripulação ou ataque mercante) é
  validada. Cartas com dados estruturados provisórios podem ser usadas mesmo
  com o selo placeholder do catálogo: `NAVEGAR_PERFEITAMENTE`, `PERDOAR`,
  `MALANDRAGEM` e `ATIVIDADE_NAVAL` aplicam os efeitos transcritos (ações
  adicionais, remoção de recompensas a 3 ouros por nível, roubo de 5 ouros com
  imunidade do comissário e movimento de NPC a 5 ouros e 1 ação), com decisões
  privadas quando há mais de uma opção. Cartas sem janela/efeito ou metadados
  mínimos retornam `EFEITO_PLACEHOLDER`; códigos fora do resolvedor retornam
  `EFEITO_NAO_IMPLEMENTADO` antes de consumir a carta ou a ação. Catálogo segue
  `data-placeholder="true"` e sem efeito confirmado.
- **Especialistas:** a contratação é uma atividade de porto no local indicado
  pela carta, testa Liderança e, em falha, abre decisão para pagar 2 ouros ou
  desistir. Especialista com tipo, local e efeito estruturados pode ser
  contratado mesmo com o selo placeholder do catálogo, expondo
  `dadosProvisorios` na visão pública; é permitido mais de um de tipos
  diferentes, mas não duas cópias do mesmo tipo. O efeito individual segue
  provisório (`MESTRE_CARPINTEIRO` repara um impacto em casco/carga/mastros ao
  fim do turno, exceto G63 com pendência impressa; comissário de bordo é imune
  a `MALANDRAGEM`), e o restante aguarda confirmação e ganchos de combate. O
  destino da carta em caso de desistência/sem ouro permanece disponível.
- **Habilidades de capitão:** `HabilidadeCapitao.EfeitoProvisorio` registra os
  9 códigos com parâmetros obrigatórios (`CAP-01`, `CAP-02`, `CAP-03`, `CAP-04`,
  `CAP-05`, `CAP-06`, `CAP-10`, `CAP-11` e `CAP-14`), aplicados mesmo com o selo
  placeholder: modificação por 1 ouro, carga adicional + munições iniciais,
  reparo gratuito em porto inglês, ouro enterrado em portos adicionais, dado
  extra de Navegação contra não piratas (incluindo ataque mercante), troca do
  local de impacto recebido e evitação de impacto pirata (uma vez por batalha,
  com decisões privadas), duas cartas de glória iniciais sem limite de mão e
  imunidade a tempestades. As 7 habilidades com `confirmacao-pendente`
  continuam bloqueadas; o catálogo segue `confirmado="false"` e
  `bloqueada()==true`. `CapitaesPanel`, `CartasJogadorPanel` e
  `InformacoesPanel` distinguem `Provisória aplicada` de `pendente`.
- **Bloqueios mantidos:** distribuição oficial das cartas de especialista,
  efeitos individuais restantes das 54 cartas de glória, 25 missões e 25
  rumores (combate, especialista e efeitos reativos), gatilhos/janelas
  reativas, limites especiais (ex.: Navio fantasma), 7 habilidades de capitão
  e conteúdo autorizado para nomes/textos continuam pendentes de conferência.

## Rastreio, mercantes, recompensas e prêmios (fase 09)

- **Catálogo:** o catálogo oficial continua integralmente em placeholder. A
  `Ficha` ganhou o campo opcional `Nacao nacionalidade`, lido de
  `<nacionalidade>` em `fichas.xml` (usado nas fixtures). As cartas de carga
  passaram a aceitar metadados opcionais em `<detalhes>`:
  `saque-ouro`, `fuga` e `impacto-casco|carga|mastros|tripulacao|canhoes`.
  Cartas com esses metadados aplicam o ataque mercante provisoriamente
  (revelação das três cartas, operações e resolução de saque/fuga/impactos),
  mesmo sem efeito confirmado; carta sem nenhum desses dados segue bloqueada
  com `EFEITO_PLACEHOLDER`, identificando a carta. Nenhum ícone, valor de ouro
  ou nacionalidade foi inventado; as cartas com dados continuam
  `data-placeholder="true"` e com selo provisório. As 17 fichas de mercador
  seguem placeholder, mas declaram `<meta nome="nacionalidade-revelacao"
  valor="zona"/>`; a ficha sem dados mínimos (nem nacionalidade própria nem
  revelação pela zona) ainda vai para a trilha com
  `fluxoMercadorPendente=true`, sem abrir o fluxo de ataque.
- **Rastreio:** valida alvo na mesma zona — ficha de mercador
  (`MERCADOR`, `MERCADOR-<zona>` ou id da ficha), jogador no mar
  (não em porto) ou NPC via gancho `GanchosPartida.alvoNpcNaZona`. Falha
  consome a ação; o mesmo alvo não pode ser rastreado duas vezes no mesmo
  turno; alvos distintos são permitidos. Sucesso contra jogador/NPC aciona
  `aoRastrearAlvo`/`aoRastrear` (combate fica para a fase 11); sucesso contra
  mercador segue o fluxo da seção 10.3 das regras. Sem preparação/tabuleiro,
  o comando `RASTREAR` mantém o comportamento anterior dos testes de fase 06.
- **Encontro e ataque mercante:** a ficha é removida da zona e revelada na
  trilha de mercadores; a escolha de nacionalidade entre ficha e zona só é
  oferecida quando a nacionalidade da zona é conhecida e diferente. Quando a
  ficha não traz nacionalidade impressa e declara a revelação provisória pela
  zona, a nacionalidade revelada é a da zona e a decisão de ataque abre
  diretamente; em zona sem nacionalidade (Mar do Caribe) o encontro permanece
  pendente (`fluxoMercadorPendente`). A
  nacionalidade da zona é derivada do porto da zona (`Tabuleiro.nacaoDaZona`)
  e pode ser ajustada por `definirNacaoZona`/`definirNacaoPorto`; a regra
  oficial de nacionalidade por zona continua pendente. Deixar partir devolve a
  ficha à zona, revelada para todos os jogadores, sem recompensa. Atacar recebe
  imediatamente a recompensa da
  nação (trilha limitada a 5), revela três cartas de carga e testa Navegação
  (cada sucesso é gasto um por vez em adicionar, descartar ou trocar uma
  carta; a decisão pode parar antes de gastar todos). Armas especiais
  possuem apenas a conversão genérica de uma falha em um sucesso por ficha
  gasta; os efeitos individuais das 12 armas seguem pendentes da fase 11.
  Impactos são aplicados nas cartas restantes mesmo com fuga; fuga ≥
  manobrabilidade faz o mercador escapar; êxito exige mercador não escapar e
  nenhum local do atacante destruído. No êxito, ouro é somado, cargas
  restantes são guardadas até a capacidade livre e saque ≥ 12 ouros concede
  glória (`SAQUE_MERCANTE`). A escolha manual de quais cargas guardar quando
  excedem a capacidade fica pendente: a ordem das cartas é usada como padrão
  determinístico. Casco destruído é registrado e causa morte, cuja sucessão
  pertence à fase 12.
- **Trilha e reposição de mercadores:** `Tabuleiro` mantém a trilha de fichas
  encontradas e a reposição no início da rodada, antes do evento, somente
  quando há oito ou mais fichas na trilha; as fichas são embaralhadas sem
  olhar (`Aleatoriedade`) e recolocadas uma por zona vazia. A oitava ficha
  colocada no meio da rodada não dispara reposição imediata. A visão pública
  informa `fichasNaTrilhaMercadores` e `mercadoresNaTrilha` (ficha revelada);
  fichas não encontradas permanecem viradas para baixo nas zonas. Ao atacar, a
  ficha vai para a trilha exposta com a nacionalidade revelada no encontro
  (inclusive a revelação provisória pela zona) e mantém o selo `placeholder`;
  ao deixar partir, permanece na zona com `revelada=true` e
  `viradaParaBaixo=false`.
- **Recompensas e prêmios:** trilhas públicas por nação com máximo 5
  (`LIMITE_RECOMPENSA_POR_NACAO`); ao chegar a zero a recompensa é retirada.
  Um jogador com ao menos uma recompensa é considerado pirata. Ações hostis
  contra não pirata (incluindo ataque mercante), derrota naval e ataque
  mercante geram recompensa; `removerRecompensa` cobre perdão/redução. Os
  prêmios são calculados separadamente: 5 ouros por nível de recompensa
  elegível ao derrotar jogador pirata e 5/15 ouros ao derrotar NPC pirata
  escuna/fragata (somente vencedor não pirata). A elegibilidade de prêmio por
  guerra usa uma regra provisória: exclui nações em guerra com a
  nacionalidade do vencedor (`definirGuerra`/`encerrarGuerra`); a seção 19
  ainda exige confirmação das restrições oficiais da nação pagadora e da
  guerra em vigor. A trilha pública usa os dados mínimos provisórios das 20
  fichas de recompensa (`placeholder=false` na trilha, fichas ainda
  `placeholder=true`); sem dados mínimos ela volta a `placeholder=true` com o
  motivo da pendência.
- **Portos:** a proibição por recompensa continua usando a nacionalidade do
  porto com exceção do porto de origem e de `excecaoPortoProibido`. Port Royal
  passou a ser reconhecido como exceção pelo id/nome (`port royal`); a regra
  específica de Port Royal e demais situações dependem do mapa oficial.
- **Bloqueios mantidos:** nacionalidade impressa, efeitos/valores e
  distribuição oficiais das 17 fichas de mercador (a revelação provisória pela
  zona está liberada), inventário e ícones das 64 cartas de carga, efeitos
  individuais das armas
  especiais, nacionalidades oficiais das zonas, regra exata de Port Royal,
  restrições de guerra para prêmios, hostilidade de NPCs (fase 10) e sucessão
  por casco destruído (fase 12).

## Eventos e NPCs (fase 10)

- **Catálogo:** as 34 cartas de evento continuam integralmente em placeholder no
  catálogo oficial. `DetalhesCarta` passou a aceitar metadados opcionais de
  evento em `<detalhes>` (`momento`, `manter`, filhos `<ativacao>`, `<npc>` e
  `<parametro>`), usados apenas pelas fixtures de teste. Sem metadados
  confirmados, a carta é tratada como placeholder: nenhuma ativação é feita e o
  efeito é bloqueado com registro `placeholderBloqueado`, sem fallback
  inventado. Cartas confirmadas são descartadas ao final da rodada ou mantidas
  em `eventosAtivos` quando o metadado `manter` estiver presente.
- **Eventos implementados (com regras provisórias onde a fonte está pendente):**
  - `GUERRA_E_PAZ`: sem guerra sorteia duas das quatro nações e declara guerra,
    convertendo fragatas navais das envolvidas em Man-o-Wars (ativas e
    preservadas na pilha); com guerra encerra os pares existentes e reverte as
    embarcações. Capitães de nação em guerra não entram em porto inimigo. A
    carta não altera o controle dos portos. Navios ausentes/capturados e
    efeitos concorrentes além dos pares atuais seguem pendentes.
  - `CLEMENCIA`: durante a rodada cada capitão pode pagar 5 ouros por um único
    perdão por carta, aceitando uma nação com no máximo uma recompensa
    (incluindo zero, que não altera a trilha). A interação com outros perdões
    de cartas segue pendente.
  - `ATAQUE_SAN_JUAN`: sorteia uma nação diferente da Espanha, altera o porto
    indicado no metadado e desloca capitães presentes para o mar no início do
    turno; o controle é restaurado ao fim da rodada por padrão provisório.
    Recompensas e efeitos oficiais sobre quem já está no mar/NPCs continuam
    pendentes.
  - `MUITO_QUIETO`: compra e resolve dois eventos adicionais, inclusive quando
    um deles é outro `MUITO_QUIETO` (recursivo até esgotar o baralho). Quando
    ambos são tempestade, apenas a de maior intensidade é aplicada; em empate
    as duas são aplicadas (intensidade efetiva é o máximo). Se o baralho
    esgotar entre as compras, resolve o que foi comprado e registra o
    esgotamento.
  - `FORTE_NO_CRIME`: aumenta em 1 as recompensas inglesa e holandesa já
    existentes, respeitando o máximo 5 de cada trilha.
  - `PRAGA`: sorteia quatro fichas da reserva de demanda; portos cuja demanda
    corresponde à ficha ou à mesma mercadoria ficam bloqueados durante a
    rodada e capitães presentes recebem impacto em tripulação no início do
    turno (sem reduzir abaixo de zero se a tripulação já estiver destruída).
    As fichas sorteadas retornam embaralhadas à reserva ao fim do efeito.
  - `TEMPESTADE`: intensidade vem do parâmetro confirmado; capitão no mar no
    início do turno tem uma ação a menos e, ao terminar o turno fora de porto,
    sofre a intensidade menos os sucessos de Navegação em impactos sorteados
    uniformemente entre os quatro locais. `CAP-14` (`IGNORAR_TEMPESTADES`)
    ignora a redução de ação e os impactos pela habilidade provisória de
    capitão; a localização aleatória oficial segue pendente.
- **NPCs:** `Npc` é limitado a um naval por nação e a uma escuna e uma fragata
  piratas; entradas/substituições empilham o capitão anterior (`pilhaNpc`) e o
  retorno após derrota usa a zona preservada como padrão provisório. Cartas de
  NPC agendam a entrada para o fim da rodada indicada (padrão: rodada atual);
  naval entra como Man-o-War quando a nação está em guerra, e mudanças de
  guerra atualizam também a embarcação das entradas na pilha. O momento oficial
  de retorno após derrota ainda exige confirmação.
- **Perseguição e rastreio:** `alvosEmPrioridade` compara dados reais sem
  divulgar ouro/carga no anúncio público. Naval usa recompensa da própria
  nação, recompensas de outras nações e guerra; pirata prioriza não piratas por
  ouro e carga; empate completo usa a aleatoriedade injetada. Movimento segue a
  direção do ícone com fallback horário (topologia placeholder em anel) e a
  perseguição prioriza alvo na mesma zona ou adjacente, inclusive no porto.
  Rastreio naval usa o maior valor entre Rastrear e o nível de recompensa do
  alvo; pirata não rastreia em zona compartilhada com naval; dois Man-o-Wars
  na mesma zona não rastreiam. A ordem de batalhas entre vários NPCs é
  sorteada e registrada; o combate em si fica para a fase 11 via gancho
  `aoEncontrarNpc`.
- **Controle de NPC:** `ControleNpc` designa outro jogador (não o oponente) e
  valida escolhas, impedindo fuga quando o NPC não tem menos canhões nem menos
  tripulação que o oponente. Controlador desconectado mantém a decisão
  aguardando (`AGUARDANDO_CONTROLADOR`), sem bot nem reatribuição automática;
  danos de NPC sobrevivente podem ser restaurados. Escolha digital do
  controlador, tratamento de disputa e reconexão em combate dependem de decisão
  de produto e da fase 11.
- **Bloqueios mantidos:** conteúdo autorizado das 34 cartas de evento e dos 18
  capitães NPC, topologia oficial com direções, duração/detalhes pendentes das
  cartas de evento, resolução completa dos combates e sucessão por casco
  destruído.

## Combate (fase 11)

- **Catálogo de armas especiais:** as 12 armas estão transcritas como
  placeholders provisórios (4 cópias hipotéticas de cada tipo de §13.3), com
  `arma-tipo`/`efeito` classificados. `ArmasEspeciais.classificarEstruturado`
  usa os metadados estruturados sem inferência; id/texto ficam como fallback
  legado. Carta sem classificação continua recusada com `ARMA_INVALIDA`.
  Nomes, distribuição e efeitos individuais oficiais permanecem pendentes.
- **Combate naval (`Combate`):** agressor declara primeiro; na primeira rodada
  só é permitido atirar; depois atirar, abordar e fugir conforme as restrições
  de tripulação e mastros destruídos. A diferença de manobrabilidade ≥ 2 concede
  um dado adicional como referência provisória (seção 19). Sucessos e soma
  numérica definem o vencedor da disputa; empate persistente ou ausência de
  sucessos não elege vencedor e os tiros devidos são aplicados antes da rodada
  seguinte. Impactos da mesma rodada são calculados simultaneamente.
- **Localização e dano (`LocalizacaoDano`):** dado 1–4 mapeia carga, mastros,
  tripulação e canhões; sucesso permite ao alvo escolher entre os cinco locais,
  incluindo casco. Impactos numéricos são aplicados antes dos de sucesso.
  Local já destruído redireciona ao casco, salvo a exceção de tiros de corrente
  e estilhaços em mastros/tripulação destruídos na rodada de uso. Dano em carga
  reduz a capacidade e descarta cargas excedentes aleatoriamente; tripulação
  reduzida a zero impede abordagem e perde automaticamente o combate de
  tripulação; mastros destruídos limitam a Navegação a um dado e somente a
  atirar; canhões destruídos não causam impactos; casco destruído marca a morte
  do capitão (sucessão fica para a fase 12).
- **Armas especiais:** ganchos podem ser gastos após a declaração de abordar
  para repetir os dados de Navegação; tiros de corrente e de estilhaços são
  oferecidos após rolar as localizações e direcionam os impactos de sucesso a
  mastros/tripulação. A oferta usa a janela de suspensão, o consumo do token e
  o tipo classificado pelo catálogo (metadado estruturado ou fallback legado);
  a janela digital permite escolher o subconjunto de dados a repetir e o
  evento de ganchos registra o id da arma usada.
- **Abordagem e tripulação (`Abordagem`/`Tripulacao`):** impactos devidos são
  aplicados antes da abordagem; afundar encerra a tentativa, enquanto perder a
  última tripulação mantém a batalha naval. O combate de tripulação resolve
  liderança simultânea, limita cada lado à própria tripulação antes da rolagem,
  aplica dano simultâneo e desempata por sucessos e soma das faces numéricas.
  Combate de tripulação avulso pode ser iniciado por missões/rumores via
  `Partida.iniciarCombateTripulacao`, inclusive com as janelas de contexto
  `COMBATE_TRIPULACAO`.
- **Puas e modificações:** a modificação `PUAS` é oferecida após declaração de
  fuga (inclusive dupla fuga) e produz um impacto; fica indisponível apenas no
  combate corrente. Demais modificações de combate (`CASCO_REFORCADO`,
  `CANHOES_GIRATORIOS` e `ARMAS_DE_LONGO_ALCANCE`) continuam sem detalhamento
  confirmado no catálogo e não foram automatizadas nesta fase.
- **Reconexão e controle:** decisões de combate usam as janelas de suspensão
  existentes; visões de reconexão não rerrolam dados e sequências repetidas
  retornam o resultado armazenado sem aplicar impactos duas vezes. O NPC em
  combate é controlado por outro jogador via `ControleNpc`; controlador
  desconectado mantém a decisão aguardando (`AGUARDANDO_CONTROLADOR`).
- **Bloqueios mantidos:** efeitos individuais das armas especiais, detalhes das
  modificações de combate, sucessão/morte completa por casco destruído, saque,
  captura de navio, prêmios e glória de combate (fase 12) e cartas de reação de
  glória específicas de combate ainda dependem de conteúdo confirmado.

## Saque, sucessão e aposentadoria (fase 12)

- **Saque (`Saque`):** a vitória por abordagem contra jogador preserva o espólio
  em `Saque.Oportunidade` (ouro a bordo, cargas, cartas de glória, rumor, armas
  especiais, especialistas e navio) antes de descartar o capitão derrotado. O
  vencedor aplica a escolha explícita via `Partida.aplicarSaque`, `saquearTudo`
  ou `capturarNavio`. Os limites aplicados são a capacidade de carga do navio,
  o limite normal de quatro cartas de glória na mão, um rumor, uma arma por
  tipo e um especialista por tipo; itens não reivindicados são descartados.
  Especialistas aceitos são transferidos sem custo e os demais descartados. A
  missão do derrotado é descartada.
- **Afundar e prêmios:** afundar um navio (`VITORIA_NAVAL`) não gera saque por
  abordagem; apenas a vitória em combate de tripulação qualifica o saque. O
  prêmio aplicável continua sendo concedido ao derrotar um jogador ou NPC
  pirata, inclusive por afundamento; derrotar NPC naval gera recompensa da
  nação e vitória em combate concede `COMBATE_VENCIDO` ao sobrevivente.
- **Embarcação naval (`Saque.TipoAlvo.EMBARCACAO_NAVAL`):** ao vencer a
  tripulação, três cartas de carga são compradas e seus valores de saque somam
  o ouro; uma carga é descartada aleatoriamente por impacto recebido no local
  de carga do NPC. As restantes ficam disponíveis dentro da capacidade. O
  valor de saque usa `saque-ouro` provisório das cartas transcritas de
  `carga.md` quando presente; a confirmação oficial e os direitos seguem
  pendentes.
- **Captura (`Captura`):** o vencedor substitui sua embarcação pela do
  adversário, transferindo tripulação limitada à capacidade e carga/ouro/armas/
  cartas dentro dos limites. Nenhuma modificação é transferida: as modificações
  do navio abandonado e do capturado são redistribuídas aos portos elegíveis
  conforme a seção 8.4. O jogador nunca controla dois navios.
- **Morte e sucessão (`Sucessao`):** após preservar o saque, são descartados
  capitão, cartas, carga, armas, rumor, especialistas, missão, recompensas e a
  embarcação (modificações redistribuídas). Glória pública e ouro enterrado são
  mantidos; o ouro enterrado passa ao porto de origem do novo capitão. O novo
  capitão é sorteado na reserva do catálogo (redirecionando o sorteio se houver
  NPC pirata na zona de origem) e a preparação acontece no próximo turno
  aplicável: nova escuna/caravela (padrão: escolha inicial anterior, ajustável
  por `Partida.definirNavioSucessao`), nova carta inicial e ouro conforme a
  seção 15.1 (10 antes de 10 enterrados; com 10 ou mais, zero a bordo e ouro
  enterrado preservado). Sem capitão substituto a partida termina imediatamente
  com `SEM_CAPITAO_SUBSTITUTO`.
- **Aposentadoria (`Aposentadoria`):** ação `APOSENTAR`, permitida apenas no
  início do próprio turno, em porto confirmado e antes de qualquer ação; encerra
  o turno e prepara sucessão idêntica à morte para o próximo turno. É recusada
  no mar ou após agir com `APOSENTADORIA_INVALIDA`.
- **Pendências:** confirmar no manual os limites exatos de escolha/quantidade
  de itens saqueáveis e o momento de definição do navio do novo capitão; os
  valores provisórios das cartas de carga são aplicados a partir de `carga.md`,
  mas a confirmação oficial e os direitos seguem pendentes.

## Vitória, encerramento e desempates (fase 13)

- **Ouro enterrado (`OuroEnterrado`):** o depósito ocorre pela atividade de
  porto `ENTERRAR_OURO` (ou ação equivalente no comando), somente no porto de
  origem do capitão atual e usando o ouro a bordo. O ato é anunciado
  publicamente sem a quantia; total enterrado, quantidade e pontos secretos
  ficam apenas na visão privada do dono. Cada grupo completo de 10 ouros
  enterrados vale 1 ponto secreto, limitado a 5; a pontuação é recalculada
  sempre que o valor enterrado varia e não migra para a trilha pública.
- **Gasto no porto de origem:** atividades de porto com custo podem consumir
  ouro a bordo e, quando o capitão está no próprio porto de origem, o saldo
  restante no ouro enterrado. É possível preferir o ouro enterrado por
  `fonteOuro=ENTERRADO`/`usarOuroEnterrado=true`; fora do porto de origem o
  gasto usa somente o ouro a bordo.
- **Declaração de vitória (`DeclaracaoVitoria`):** a meta padrão é 10 pontos
  (glória pública + pontos secretos). A ação `DECLARAR_VITORIA` é aceita para
  jogador elegível, revela na visão pública a glória pública, o ouro enterrado,
  os pontos secretos e o total do declarante para verificação, e não encerra a
  partida antes de os demais completarem seus turnos da rodada. Ao fim da
  rodada, entre os jogadores que atingiram a meta, vence primeiro a maior
  glória pública, depois a maior quantidade de ouro enterrado; persistindo
  empate, são declarados vencedores conjuntos (`VENCEDORES_CONJUNTOS`).
- **Encerramento imediato (`EncerramentoImediato`):** a partida termina
  imediatamente quando não há carta de evento no início da rodada
  (`SEM_CARTA_EVENTO`) ou quando um capitão morre sem substituto
  (`SEM_CAPITAO_SUBSTITUTO`). Vence quem tiver mais pontos totais, incluindo os
  pontos secretos; em empate, compara-se glória pública e depois ouro
  enterrado, e o empate persistente produz vencedores conjuntos. Depois do
  resultado, comandos e novas ações de combate são recusados com
  `PARTIDA_ENCERRADA`.
- **Resultado e exibição:** a visão pública passa a trazer `resultado`
  (condição de encerramento, desempate, vencedores, pontuações detalhadas e
  declarantes), além de `condicaoEncerramento`, `desempateUtilizado` e
  `vencedores`; o painel de informações exibe a declaração em andamento e, ao
  fim, a condição de encerramento e o desempate utilizado.
- **Pendências:** confirmar no manual os limites exatos de gasto do ouro
  enterrado por local/tipo de compra e as exceções locais de enterro (por
  exemplo, portos especiais citados nas fichas de capitão) antes de ampliar as
  regras além do porto de origem.

## Validação final e entrega (fase 14)

- **Validação técnica concluída com bloqueios:** a regressão
  `mvn -pl plugin-mermar test` passou com **233 testes** (225 na entrega
  inicial da fase 14 + 8 de controles de jogo, saque, perfil provisório e
  controlador de NPC; inclusive com cache Maven local vazio), o build completo
  do NexusMod passou e o host iniciou e aplicou hot deploy do plugin sem
  exceções. Detalhes e evidências em
  [relatório de validação da fase 14](relatorio-validacao-fase-14.md).
- **Partida completa em rede:** comprovada por testes com `ServerSocket`/`Socket`
  reais (`PartidaCompletaRedeTest`), incluindo sala → preparação secreta →
  rodadas → resultado por declaração de vitória e por ausência de carta de
  evento. Não houve segundo dispositivo físico no ambiente de validação; a
  observação manual em duas máquinas permanece pendente.
- **Consistência na rede:** `ConsistenciaRedeFase14Test` cobre reconexão em
  turno, reação e combate sem duplicação nem rerrolagem, além de:
  - **perda do anfitrião:** o servidor é o anfitrião; clientes detectam a
    desconexão e não reconectam. Não há migração de anfitrião nem persistência
    da partida — limitação real registrada, não capacidade coberta;
  - **abandono:** após o início, o jogador permanece na sala como desconectado
    (sem expulsão, substituição por bot ou reinício); decisões e turnos
    aguardam e a mesma identidade/token pode retomar. Abandono permanente não
    foi decidido nem implementado.
- **Interface (atualizada):** a tela cobre sala, prontidão, início, escolha
  secreta, tabuleiro Java2D, painel de informações e o painel `AcoesPanel` nas
  abas **Turno/Porto/Decisão/Saque**, com mover, rastrear, ação de porto,
  decisões pendentes, saque (`APLICAR_SAQUE` em `TUDO`/`CAPTURAR`/`NENHUM`),
  aposentar, declarar vitória, usar carta de glória e enterrar ouro. A
  seleção item a item de saque continua disponível apenas no domínio
  (`Partida.aplicarSaque`); seleção guiada de alvos/armas/especialistas,
  persistência e descoberta de sala seguem pendentes.
- **Reconexão:** preserva identidade/token/sequências na mesma instância de
  cliente; não há persistência em disco (reiniciar a aplicação perde a sessão).
- **Documentação de uso e operação:** criada em
  [plugin-mermar/README.md](../../plugin-mermar/README.md), com instalação,
  hot deploy, conexão, testes, requisitos (JDK 25, sem engine externa),
  conteúdo autorizado (nenhum recurso protegido distribuído) e limitações.
- **Conclusão:** produto **não** declarado completo; permanecem os bloqueios de
  conteúdo/mapa/catálogos placeholder (343 itens), decisões da seção 19,
  intervalo de jogadores provisório, ausência de persistência/migração de
  anfitrião/abandono permanente, refinamentos de UI e falta de validação manual
  em dois dispositivos físicos.

### Atualização posterior à entrega da fase 14 — controles de jogo

- Adicionado `AcoesPanel` com abas Turno/Porto/Decisão/Saque e o comando de
  rede `APLICAR_SAQUE` (`TUDO`/`CAPTURAR`/`NENHUM`; depois ampliado com
  `SELECAO` item a item e UI guiada na Sessão 07).
- Capitães placeholder receberam portos provisórios `P01..P16`; o perfil
  provisório `Catalogo.carregarProvisorio()` (perícias 2/2/2/2) foi depois
  restrito a testes explícitos — o fluxo padrão usa `Catalogo.carregar()`.
  **Continuam marcados como placeholder e não são valores oficiais.**
- `JogabilidadePlaceholderRedeTest` comprova porto válido, abertura/consulta de
  compra e movimento com o catálogo placeholder (perfil provisório explícito).
- A suíte passou a 293 testes verdes após a Sessão 07; conteúdo oficial,
  direitos, efeitos de cartas/fichas e decisões da seção 19 permanecem
  pendentes.

## Sessão 00 — Decisões e conferência de conteúdo (registro)

Registro executado em **21/12/2026**, conforme a
[Sessão 00](plano-implementacao-pendencias/00-decisoes-e-conferencia.md). Nesta
rodada não foi apresentada nova fonte autorizada nem decisão do responsável;
por isso as decisões DR-01..DR-08 foram formalmente bloqueadas, a conferência
foi registrada por família e **nenhum código ou catálogo foi alterado**. Os
placeholders e bloqueios explícitos foram preservados.

### Matriz de conferência CM-01..CM-13

**Legenda:** `conferido` = dados completos e sem divergência conhecida;
`divergente` = catálogo existe, mas com pendências ou contradições;
`ausente` = conteúdo não inventariado.

| ID | Família | Resultado | Conferido / observado | Bloqueio |
|---|---|---|---|---|
| CM-01 | Mapa (17 zonas/16 portos) | `divergente`/`ausente` | 17 zonas e 16 portos listados em [zonas-e-vizinhos.md](plano-jogo/zonas-e-vizinhos.md); `Mar do Caribe` é a zona sem porto. Efeitos locais confirmados para as 17 zonas. | Adjacências/direções sem conferência visual; grafias (`Trinidade`, `Mar do Carige`, `Mar do caribe`, `Totuga`, `Base-Terre`); `O - Petite Goave` repetida em Santo Domingo; `Maracaibo` nos portos espanhóis, mas fora das 17 zonas. |
| CM-02 | Capitães (16) | `divergente` | 16 capitães com porto, 4 atributos e habilidade resumida em [capitaes.md](plano-jogo/capitaes.md); nacionalidade deve derivar do porto, não da cor da carta. | Gaspar de Rivera diverge entre versões (“vantagem” vs “recompensas”); janelas/detalhes de habilidades e direitos pendentes. |
| CM-03 | Embarcações (20) | `divergente`/`ausente` | 5 tipos com atributos e 20 cartas (4 por tipo) descritos em [navios.md](plano-jogo/navios.md). | Correspondência com o jogo base, distribuição por carta e disponibilidade de miniaturas não confirmadas; direitos pendentes. |
| CM-04 | Eventos (34) | `divergente` | 16 eventos (E01–E16) e 18 NPCs (N01–N18) em [eventos.md](plano-jogo/eventos.md), com movimentos e atributos de NPCs. | N05/N09 com o mesmo nome “Laurens de Graaf” e locais/atributos diferentes; pendências de duração, aninhamento, dano e “final do turno”; direitos. |
| CM-05 | Glória (70) | `divergente` | 54 cartas de efeito + 16 especialistas (G01–G70) em [gloria.md](plano-jogo/gloria.md). | 21 grupos de efeitos com pendência; Adrien van Obdam em G56/G57; G63 diverge do tipo; G55/G56 com negação duvidosa; esgotamento/conflito de janelas e direitos. |
| CM-06 | Missões (25) | `divergente` | 25 cartas em [missoes.md](plano-jogo/missoes.md). | 23 cartas com pendência individual; tratamento de baralho esgotado e conflitos pendente; direitos. |
| CM-07 | Rumores (25) | `divergente` | 25 cartas (R01–R25) em [rumores.md](plano-jogo/rumores.md); R10/R14 repetem “Cores falsas”, totalizando 24 efeitos. | 23 seções com pendência individual; R20/R21 com símbolo visual de porto junto de texto de Rastrear no mar; direitos. |
| CM-08 | Carga (64) | `divergente` | Inventário integral de `carga.md` transcrito em `cartas.xml` (mercadoria, saque 1..5, fuga/impacto), ainda placeholder; metadados aplicados provisoriamente no ataque mercante. | Confirmação oficial dos valores, alinhamento das mercadorias às fichas de demanda (CM-11) e direitos. |
| CM-09 | Modificações (16) | `divergente` | 16 cartas transcritas provisoriamente (2 cópias de cada um dos 8 tipos da tabela 8.4) com `<modificacao>`, parâmetros e pendências; incrementos, Puas e Casco reforçado aplicados provisoriamente. | Confirmação do teste/restrições de Canhões giratórios e Armas de longo alcance, exceções locais, classificação individual e direitos. |
| CM-10 | Armas especiais (12) | `divergente` | 12 cartas transcritas provisoriamente (4 cópias hipotéticas de cada tipo de §13.3) com `arma-tipo`/`efeito`, parâmetros e pendências; compra/venda e uso provisórios em combate aplicados. | Distribuição 4/4/4, detalhes individuais e direitos não confirmados. |
| CM-11 | Fichas de demanda (24) | `parcial` | 24 fichas com mercadoria provisória validada contra o catálogo de cargas (3 × 8 mercadorias), distribuição 16+8 e demandas sempre públicas no `plugin-mermar`; venda em demanda, reposição e Praga cobertas com tokens placeholder. | Valores, posições/distribuição oficiais, reembaralhamento do descarte em DR-04 e direitos. |
| CM-12 | Fichas de mercador (17) | `parcial` | 17 fichas placeholder com `<meta nome="nacionalidade-revelacao" valor="zona"/>` e `confirmacao-pendente`; encontro/ataque provisório usa a nacionalidade da zona do encontro (zona sem nacionalidade bloqueada) e a ficha revelada vai à trilha. | Nacionalidade impressa, efeitos/valores, distribuição e ícones não conferidos; direitos. |
| CM-13 | Fichas de recompensa (20) | `parcial` | 20 fichas placeholder com `<nacionalidade>`, `<posicao>TRILHA-1..5</posicao>`, `<valor>5</valor>` e `confirmacao-pendente` (5 posições por nação); a trilha é liberada por dados mínimos e mantém o selo provisório. | Nacionalidade, posições e valores individuais oficiais não conferidos; direitos. |

### DR-01..DR-08 — decisões formalmente bloqueadas

Nenhuma decisão foi confirmada. Responsável pendente para todas: **dono do
projeto e/ou fonte autorizada do manual do jogo base**. O registro também está
em [regras-e-mecanicas.md §19.1](plano-jogo/regras-e-mecanicas.md).

| ID | Estado | Comportamento provisório atual (ponto isolado) | Testes existentes | Confirmação necessária |
|---|---|---|---|---|
| DR-01 | Bloqueada | `InterpretacaoPrecoCompra.OFERTA` como padrão; `Partida.definirInterpretacaoPrecoCompra`; fixture distingue 1 de oferta 3 (custa 1 em `OFERTA`, 3 em `COMPRA`). | `ComercioPortoTest` | Interpretação oficial do manual principal vs tradução alternativa. |
| DR-02 | Bloqueada | `Combate.DIFERENCA_MANOBRABILIDADE_BONUS = 2` e bônus em `bonusManobrabilidade`. | `CombateRegrasTest`, `CombateNavalTest` | Página 4 (“duas ou mais vezes”) vs página 14 (diferença ≥ 2) e erratas. |
| DR-03 | Bloqueada | Intervalo provisório 2–5 em `rede.properties` (`intervaloConfirmado=false`); início recusado fora do intervalo. | `SalaTest`, `PreparacaoRedeTest` | Mínimo/máximo oficiais de jogadores. |
| DR-04 | Bloqueada (parcial) | Inventário de esgotamento e colisão de janelas abaixo; uma decisão pendente por vez; casos não decididos bloqueados explicitamente. | `RodadaTurnoTest`, `MissaoTest`, `RumorTest`, `EventoNpcTest`, `ComercioPortoTest` | Regra confirmada por baralho/ficha esgotado e para simultaneidade/conflito de janelas. |
| DR-05 | Bloqueada | `premioElegivel` exclui nações em guerra com a nacionalidade do vencedor; `definirGuerra`/`encerrarGuerra`; trilha de recompensas em placeholder. | `RecompensaPremioTest` | Restrições oficiais da nação pagadora e da guerra em vigor. |
| DR-06 | Bloqueada | `Saque` preserva oportunidade e aplica limites (capacidade, 4 cartas de glória, 1 rumor, 1 arma/tipo, 1 especialista/tipo); `Sucessao` usa escolha inicial anterior ou `definirNavioSucessao`. | `SaqueSucessaoTest` | Limites exatos de itens saqueáveis e momento de definir o navio do sucessor. |
| DR-07 | Bloqueada | No porto de origem, gasto pode usar ouro a bordo e saldo enterrado; fora dele, só a bordo; `fonteOuro=ENTERRADO`/`usarOuroEnterrado`; enterro validado por `OuroEnterrado.podeEnterrar`. | `VitoriaEncerramentoTest` | Limites por local/tipo de compra e exceções locais de enterro (portos especiais de capitães). |
| DR-08 | Bloqueada | `portoPermitido` libera porto de origem, Port Royal (`ehPortRoyal` por id/nome) e `ganchos.excecaoPortoProibido`; `guerraProibePorto` separa guerra de recompensa. | `MovimentoTest`, `RecompensaPremioTest` | Regra exata de Port Royal e demais exceções de porto proibido, após CM-01. |

#### DR-04 — inventário atual de esgotamento e janelas

| Baralho/fonte | Comportamento atual | O que falta decidir |
|---|---|---|
| Evento | Sem carta no início da rodada encerra imediatamente com `SEM_CARTA_EVENTO`. `MUITO_QUIETO` sem cartas não aplica o efeito; com uma carta restante resolve apenas essa compra e registra o esgotamento; `MUITO_QUIETO` aninhado também é resolvido recursivamente. | Tratamento oficial quando o baralho acaba durante `MUITO_QUIETO`/eventos encadeados e confirmação dos demais casos. |
| Carga | Baralho vazio reembaralha o descarte (`Preparacao.comprarCartaCarga`); se ambos vazios, a oferta de compra pode ficar parcial e ataques/operações que exigem carga falham com `CONTEUDO_INSUFICIENTE`. | Regra quando baralho e descarte estão vazios; escolha manual de descarte excedente (IM-06). |
| Glória | Cada glória registra o ponto público; a carta só é entregue se houver carta no baralho (`concederGloriaPublica`); descarte de glória não é reembaralhado. | Regra de reposição/esgotamento do baralho de glória e do descarte. |
| Missão | Reivindicar missão revela a próxima do baralho (`revelarMissaoDoBaralho`); com baralho vazio não há nova missão exposta. | Regra de baralho de missões esgotado e conflitos entre missões/cartas. |
| Rumor | Sem cartas, a obtenção é recusada antes do pagamento com `CONTEUDO_INSUFICIENTE` (“Baralho de rumores esgotado”); `descarteRumor` existe, mas não é reutilizado. | Regra de reembaralhamento/esgotamento e destino das cartas rejeitadas/descartadas. |
| Modificação | 16 cartas distribuídas aos portos na preparação; a compra retira a carta do porto e não repõe; modificações de navio abandonado/capturado/afundado vão para o primeiro porto livre ou fila `modificacoesRedistribuidasPendentes`. | Exceções locais de elegibilidade/redistribuição e tratamento quando não há porto livre. |
| Arma especial | Compra exige carta disponível por id (`retirarCarta`); ausente gera `ARMA_INVALIDA`; a venda devolve a carta ao baralho (`devolverCarta`, sem embaralhar). | Regra de esgotamento/embaralhamento do baralho de armas. |
| Fichas de demanda/mercador | Reserva de demanda vazia deixa o porto sem demanda (`trocarDemandaDoPorto`); trilha de mercadores só repõe com 8 ou mais fichas e zonas vazias. | Regras oficiais de esgotamento das fichas e reposição. |
| Janelas/efeitos | Existe uma única `decisaoPendente`; abrir outra gera `DECISAO_INVALIDA` (“Já existe decisão pendente”). O descarte obrigatório de glória é pulado se já houver decisão pendente, podendo deixar a mão acima de 4 e bloquear o uso de cartas. | Regra de simultaneidade/colisão de janelas e resolução de decisões concorrentes. |

### CM-14 — Checklist de direitos de uso e distribuição

Verificação de **21/12/2026**:

- [x] Nenhum PDF no repositório (`find` sem resultados de `*.pdf`) nem no JAR.
- [x] `jar tf plugin-mermar/target/plugin-mermar-1.0.0.jar` contém somente
      classes compiladas, `META-INF/`, os cinco catálogos XML (incluindo
      `mapa.xml` placeholder da Sessão 01) e os dois `.properties`; nenhum PDF,
      imagem, texto de carta ou dado oficial protegido.
- [x] `plugin-mermar/src/main/resources/mermar/catalogos/` contém apenas os
      exemplos placeholder (`data-placeholder="true"`) e quantidades oficiais do
      manual (p. 2); o `Catalogo` gera os 343 itens faltantes como placeholders.
- [x] Fixtures de teste ficam apenas em `src/test` e são identificadas como
      conteúdo de teste.
- [x] Os PNGs de referência em `docs/plano-plugin-mermar/arte/` (`cartas.png`,
      `tokens.png`) não entram no JAR nem em `src/main/resources`; seus direitos
      permanecem pendentes antes de qualquer empacotamento/distribuição.
- [x] A folha provisória `arte_npc.jpeg` foi empacotada em
      `plugin-mermar/src/main/resources/mermar/arte/` para os sprites de NPC
      (recortados em runtime, 2×3); os direitos de distribuição permanecem
      pendentes de confirmação.
- [x] A folha provisória `porto.jpeg` foi empacotada em
      `plugin-mermar/src/main/resources/mermar/arte/` para os medalhões de
      porto por nacionalidade (recortados em runtime, 2×2); os direitos de
      distribuição permanecem pendentes de confirmação.
- [ ] Autorização de uso/distribuição registrada por família (nome, texto
      resumido e dados) com data e escopo.
- [ ] Revisão final de `README.md` e recursos antes de publicar (S07).

| Família | Conteúdo oficial no JAR | Autorização registrada | Situação |
|---|---|---|---|
| CM-01 Mapa | Nenhum; `mapa.xml` placeholder (17 zonas da planilha) e topologia placeholder em anel (`Z01..Z17`, `P01..P16`) | Não registrada | Bloqueado para dados oficiais |
| CM-02 Capitães | Nenhum; 16 placeholders | Não registrada | Bloqueado |
| CM-03 Embarcações | Nenhum; 20 placeholders | Não registrada | Bloqueado |
| CM-04 Eventos | Nenhum; 34 placeholders | Não registrada | Bloqueado |
| CM-05 Glória | Nenhum; 70 placeholders | Não registrada | Bloqueado |
| CM-06 Missões | Nenhum; 25 placeholders | Não registrada | Bloqueado |
| CM-07 Rumores | Nenhum; 25 placeholders | Não registrada | Bloqueado |
| CM-08 Carga | Nenhum; 64 placeholders | Não registrada | Bloqueado |
| CM-09 Modificações | Nenhum; 16 placeholders | Não registrada | Bloqueado |
| CM-10 Armas especiais | Nenhum; 12 placeholders | Não registrada | Bloqueado |
| CM-11 Fichas de demanda | `<mercadoria>` provisória nas 24 fichas | Não registrada | Bloqueado (conferência/direitos) |
| CM-12 Fichas de mercador | `<meta nome="nacionalidade-revelacao" valor="zona"/>` e `confirmacao-pendente` nas 17 fichas | Não registrada | Bloqueado (conferência/direitos) |
| CM-13 Fichas de recompensa | `<nacionalidade>`, `<posicao>`, `<valor>` e `confirmacao-pendente` nas 20 fichas | Não registrada | Bloqueado (conferência/direitos) |

**Conclusão parcial do CM-14:** a regra de não incorporar PDFs/reproduções no
JAR está cumprida e verificada; a autorização de direitos continua pendente e
bloqueia CM-02..CM-13 para distribuição. Revisão final prevista na S07.

### CM-15 — Divergências de identidade e grafia

Todas registradas sem correção no catálogo/fixtures (sem fonte autorizada).

| Item | IDs/locais afetados | Divergência observada | Alternativas em aberto | Status |
|---|---|---|---|---|
| Grafias e Maracaibo | `zonas-e-vizinhos.md`: `Trinidade`, `Mar do Carige`, `Mar do caribe`, `Totuga`, `Base-Terre`; vizinhança `O - Petite Goave` repetida em Santo Domingo; `Maracaibo` nos portos espanhóis, mas fora das 17 zonas. | Nomes divergentes do mesmo porto/zona; vizinhança duplicada; porto sem zona correspondente na tabela. | Normalizar para `Trinidad`, `Mar do Caribe`, `Tortuga`, `Basse-Terre`, remover repetição e confirmar se `Maracaibo` é porto/zona oficial. | Registrado — bloqueado |
| Laurens de Graaf | NPCs N05 (Curaçao; 3/1/3) e N09 (Nassau; 3/2/2), em `eventos.md` §4.2. | Mesmo nome em duas cartas com locais e atributos diferentes. | Mesmo personagem em duas cartas ou erro de tradução/identificação em uma delas; manter separadas até confirmação. | Registrado — bloqueado |
| Adrien van Obdam | G56 (Comissário, St. Maarten) e G57 (Médico, Curaçao), em `gloria.md` §3. | Mesmo nome em dois tipos de especialista/portos distintos. | Manter as duas cartas como impressas ou corrigir nome/tipo conforme fonte. | Registrado — bloqueado |
| G63 Andrew Cobb | G63 (Mestre carpinteiro, Nassau), em `gloria.md` §3. | Texto descreve repetição de dados de Navegação igual à de mestre em velejar, apesar do tipo carpinteiro. | Efeito de carpinteiro semelhante a G62 ou carta/tipo a corrigir; não substituir por suposição. | Registrado — bloqueado |
| G55/G56 — negação | Comissário de bordo (G55/G56), em `gloria.md` §3. | Tradução afirma que cartas de glória *podem* afetar negativamente carga/ouro, enquanto Malandragem prevê imunidade ao comissário. | “Podem” vs “não podem”; confirmar se a imunidade é geral ou específica e se o bônus é por venda ou carta. | Registrado — bloqueado |
| R20/R21 — símbolo | R20 “Tesouro indiano” e R21 “A dama de branco”, em `rumores.md` §19–§20. | Símbolo visual de ação de porto junto de texto que indica Rastrear no mar. | Prevalecer símbolo (porto) ou texto (Rastrear no mar); confirmar também efeito de empate e troca de navio. | Registrado — bloqueado |
| Gaspar de Rivera | Habilidade em `capitaes.md`. | Versão anterior usa ausência de “vantagem”; revisada usa ausência de “recompensas”. | Confirmar versão, condição e a qual navio espanhol se aplica. | Registrado — bloqueado |

**Bloqueios mantidos:** falta de fonte autorizada para as decisões DR-01..DR-08,
para CM-01..CM-13 e para direitos CM-14; as correções de CM-15 permanecem
condicionadas à mesma fonte. Nenhum teste foi alterado ou executado nesta
sessão porque não houve mudança de código.

## Sessão 01 — Infraestrutura de catálogo e fixtures (registro)

Registro executado em **21/12/2026**, conforme a
[Sessão 01](plano-implementacao-pendencias/01-infra-catalogo-fixtures.md).
Nenhum conteúdo real foi inventado ou incorporado; todos os itens oficiais
continuam em placeholder (`343` itens nas 12 famílias) e o mapa permanece
placeholder.

### CM-01 (passos 1–2) — estrutura e leitura do mapa

- `zonas-e-vizinhos.md` foi convertido em fonte estruturada:
  [`mapa.xml`](../../plugin-mermar/src/main/resources/mermar/catalogos/mapa.xml),
  com 17 zonas (`Z01..Z17`), 16 portos, nacionalidade, `<vizinho borda direcao
  zona>`, efeito local e `data-placeholder="true"`.
- `Catalogo` passou a carregar o mapa em `MapaCatalogo` (`ZonaMapa` +
  `AdjacenciaMapa` + `DirecaoMapa`), validando `fonte` obrigatória quando o
  mapa deixar de ser placeholder e registrando divergências de simetria em
  `WARN`.
- A validação de simetria nos dois sentidos (`divergenciasSimetria`) encontrou
  exatamente a divergência conhecida: `Z04` Tortuga → `Z09` Port Royal sem a
  recíproca `NE`; as demais são simétricas. A duplicata `O - Petite Goave` foi
  reduzida e as grafias divergentes foram ligadas aos ids canônicos, sem
  confirmar a grafia oficial.
- `Tabuleiro` consome o catálogo (`Tabuleiro.mapaCatalogo()`), mas mantém a
  topologia placeholder em anel enquanto `mapa.placeholder() == true`; nenhuma
  mudança visual ou de comportamento ocorreu.
- **Continuação/bloqueio:** conferência visual das adjacências, correção oficial
  das grafias, `Maracaibo` e efeitos locais pendentes seguem na S02 (CM-01
  passos 3–6/IM-01).

### Extensão de metadados e fixtures

| Família | Metadado opcional lido | Onde |
|---|---|---|
| CM-02 Capitães | Habilidade estruturada por `codigo` + `<parametro>` | `Capitao.habilidade()` / `HabilidadeCapitao` |
| CM-03 Embarcações | `<miniaturas>` | `Navio.miniaturas()` |
| CM-04 Eventos | `momento`, `manter`, `<ativacao>`, `<npc>`, `<parametro>` (já existentes) | `EventoDetalhes` |
| CM-05..CM-10 Cartas | `destino-carta`, `local-excecao`, `arma-tipo`, `<meta nome valor>` e metadados já existentes (`efeito`, `janelas`, `local`, `acao`, `pericia`, `saque-ouro`, `fuga`, `impacto-*`, `modificacao`, etc.) | `DetalhesCarta` / `Catalogo` |
| CM-11..CM-13 Fichas | `<posicao>`, `<valor>`, `<meta nome valor>`, além de `nacionalidade`/`mercadoria` já lidos | `Ficha` / `Catalogo` |

- Fixtures de teste `fixture-teste-mapa/capitaes/navios/cartas/fichas.xml`
  exercitam todos os novos metadados; testes negativos confirmam que item não
  placeholder sem `fonte` é recusado e que carta/classificação não confirmada
  continua bloqueada (`EFEITO_PLACEHOLDER`, `MODIFICACAO_PENDENTE`,
  `placeholderBloqueado` permanecem cobertos).

### Isolamento de pontos de decisão (troca única)

| ID | Ponto isolado (padrão atual preservado) | Hipotese alternativa bloqueada |
|---|---|---|
| IM-05 | `PoliticaRevelacaoPorto.PADRAO` (`REVELAR_DEMANDA_E_MODIFICACAO_AO_ABRIR`) | `MANTER_DEMANDA_OCULTA_ATE_VENDA` (demanda revelada só na venda) |
| IM-06 | `PoliticaDescarteCarga.PADRAO` (`AUTOMATICO_MANTEM_PRIMEIRAS`) | `ESCOLHA_MANUAL` (exige seleção explícita; bloqueada) |
| IM-10 | `PoliticaTrocaNavio.PADRAO` (`PADRAO_TABELA_8_3`: limite à capacidade + valor `base + mods − dano`) | `EXIGIR_REGRA_DE_EXCEDENTE_E_VALOR` |
| IM-11 | `PoliticaTripulantesPerdidos.PADRAO` (`VAGAS_ABERTAS_PARA_RECRUTAMENTO`) | `PERDA_BLOQUEIA_RECRUTAMENTO` |
| IM-18 | `PoliticaCargasAtaqueMercante.PADRAO` (`MANTER_PRIMEIRAS_NA_ORDEM`) | `ESCOLHA_MANUAL` (exige seleção explícita; bloqueada) |
| IM-27 | `PoliticaOuroEnterrado.PADRAO` (`SOMENTE_PORTO_ORIGEM`; `podeEnterrar`/`podeUsarOuroEnterrado` por local/tipo) | `EXIGIR_TABELA_LOCAL_E_TIPO` (DR-07 pendente) |

- **Bloqueios mantidos:** IM-05/06/10/11 permanecem pendentes das decisões da
  S00 (conclusão em S03); IM-18 em S05; IM-27/DR-07 em S06. Nenhuma regra foi
  alterada sem confirmação; cada política tem teste que distingue as hipóteses e
  falha se o padrão for trocado.
- **Testes:** `mvn -pl plugin-mermar test` verde, incluindo
  `CatalogoMetadadosTest`, `PoliticasDecisaoTest` e os novos casos em
  `ComercioPortoTest`, `EstaleiroTest` e `TabuleiroTest`.

## Sessão 02 — Mapa, preparação e tabuleiro (registro)

Registro executado em **21/12/2026**, conforme a
[Sessão 02](plano-implementacao-pendencias/02-mapa-preparacao-tabuleiro.md).
S00 e S01 estavam concluídas; CM-01, CM-13 e DR-08 seguiram bloqueados por falta
de conferência visual/decisão. Nenhum conteúdo oficial foi inventado:
`mapa.xml` continua `data-placeholder="true"` e a suíte permanece com os 343
itens oficiais em placeholder.

### CM-01 (passos 3–6) e IM-01 — topologia oficial

- `MapaCatalogo.conferido()` define mapa oficial (raiz e todas as zonas sem
  placeholder). `Catalogo` passou a recusar mapa não placeholder com adjacência
  assimétrica; o placeholder mantém o `WARN` da divergência conhecida
  (`Z04` Tortuga → `Z09` Port Royal sem recíproca `NE`).
- `Tabuleiro.criarTopologiaOficial(MapaCatalogo)` valida a simetria e devolve
  as adjacências do catálogo. Quando o mapa está conferido, o `Tabuleiro` usa
  nomes, portos, nacionalidades, efeitos e direções oficiais
  (`destinoNaDirecaoMapa` inclui diagonais); caso contrário mantém a malha em
  anel de `criarTopologiaPlaceholder()`.
- `mapaPlaceholder` e `avisoMapa` do tabuleiro e da preparação derivam do
  catálogo; com mapa oficial o aviso fica vazio e os painéis não exibem
  `MAPA PLACEHOLDER` (testado em `TabuleiroPanelVisaoTest` e
  `InformacoesPanelTest`).
- Efeitos locais das 17 zonas e `efeitoConfirmado` são expostos na visão
  pública das zonas. Grafias canônicas (`Trinidad`, `Mar do Caribe`, `Tortuga`,
  `Basse-Terre`), deduplicação de Santo Domingo e `Maracaibo` fora das 17 zonas
  continuam como divergência registrada (CM-15), sem alterar a planilha-fonte.
- Nacionalidades oficiais do mapa alimentam `nacaoDaZona` e a proibição de
  porto por recompensa; `definirNacaoZona`/`definirNacaoPorto` permanecem como
  ajustes explícitos.

### CM-13, IM-04 e IM-19 — trilhas

- **CM-13 em base provisória:** as 20 fichas de recompensa seguem
  `data-placeholder="true"`, com nacionalidade, posição e valor provisórios
  derivados das regras (4 nações × 5 posições, 5 ouros por nível) e
  `confirmacao-pendente`; a conferência oficial e os direitos continuam
  bloqueados.
- `trilhaRecompensas.placeholder` é derivado dos dados mínimos por ficha
  (nacionalidade, posição e valor), não do selo do catálogo; com as 20 fichas
  preenchidas fica `false` e a visão expõe `fichas` (nacionalidade, posição e
  valor, cada uma com `placeholder=true`); sem dados mínimos permanece `true`
  com `aviso` e `motivoPlaceholder` indicando as fichas/campos pendentes.
- `trilhaMercadores` deriva `placeholder` de cada ficha (placeholder ou
  nacionalidade desconhecida); permanece `true` no catálogo atual.
- `mercadoresNaTrilha` expõe a ficha revelada com a nacionalidade conhecida no
  encontro (na ficha provisória sem nacionalidade impressa, a nacionalidade da
  zona).
- **DR-05 bloqueado:** regra de prêmios/guerra inalterada.

### IM-02 — preparação e locais das missões

- Com mapa conferido, a preparação usa as zonas/portos do catálogo (`P01..P16`
  mapeados às zonas com porto em ordem); sem conferência mantém
  `Z01..Z17`/`P01..P16`.
- Missões reveladas expõem `locais` estruturados (`inicio`/`conclusao` com
  porto, zona e `confirmado`); missões placeholder atuais ficam com
  `locais.pendente=true` (CM-06 bloqueado).
- Capitães confirmados são validados contra o mapa conferido (porto de origem
  ausente gera `CONTEUDO_INSUFICIENTE`); os capitães placeholder atuais seguem
  aceitos enquanto CM-02/CM-03 permanecem para a S03.

### DR-08 — Port Royal e exceções

- **Bloqueado** conforme a S00: a proibição usa a nacionalidade oficial do
  porto quando o mapa é conferido, mantendo as exceções atuais (porto de
  origem, `ehPortRoyal` por id/nome e `gancho.excecaoPortoProibido`). A troca
  da heurística pelo efeito local confirmado fica pendente da decisão.

### Testes

- Fixture de teste `FixtureMapaOficial` cria mapa confirmado sintético (17
  zonas/16 portos), missões com locais e fichas de mercador/recompensa
  confirmadas, sem conteúdo oficial.
- Novos casos em `TabuleiroTest`, `CatalogoMetadadosTest`, `PreparacaoTest`,
  `RecompensaPremioTest`, `TabuleiroPanelVisaoTest` e `InformacoesPanelTest`.
- `mvn -pl plugin-mermar test`: **257 testes verdes** (247 anteriores + 10).

## Sessão 03 — Capitães, navios e comércio (registro)

Executada em 21/12/2026 conforme o protocolo: S00, S01 e S02 estão concluídas,
mas as decisões DR-01/DR-04/IM-05/IM-06/IM-10/IM-11 permanecem em aberto (S00)
e a conferência/direitos de CM-02, CM-03, CM-08..CM-11 continua pendente.
Nenhum item foi declarado conferido: os catálogos transcritos seguem
`data-placeholder="true"`, `conteudoCompleto() == false` e os efeitos não
confirmados continuam bloqueados.

### CM-02 — Capitães

- `capitaes.xml` transcreve os 16 capitães de [capitaes.md](plano-jogo/capitaes.md)
  como itens placeholder (`CAP-01..16`): nome, quatro atributos, porto de
  origem em ids `P01..P16` do mapa e resumo da habilidade.
- A nacionalidade deixou de ser fixa no XML: `Catalogo` resolve
  `porto-origem` (id ou nome) no `MapaCatalogo` e deriva a nacionalidade da
  zona/porto; ausente/`DESCONHECIDA` permanece `DESCONHECIDA` quando o porto não
  tem nacionalidade.
- As 16 habilidades foram modeladas em `HabilidadeCapitao` (`codigo` +
  `<parametro>` + `confirmado="false"`), sem texto livre executável; as 7
  habilidades ambíguas (Sikuma, Gaspar de Rivera, Frederico de Silva, Alexandre
  Villon, Nicolas Jaurés, Percival Whitewood e Thomas Nelson) trazem o
  parâmetro `confirmacao-pendente` e seguem bloqueadas. As 9 restantes têm
  efeito provisório registrado em `EfeitoProvisorio` e são aplicadas pela
  `Partida`/`Preparacao` conforme os parâmetros (ver bullet “Habilidades de
  capitão” na seção da fase 08).
- `Catalogo.carregarProvisorio()` preserva as perícias provisórias de
  `capitaes.md` e só aplica 2/2/2/2 a capitães placeholder ainda sem perícias.
- **Bloqueios mantidos:** conferência visual/autorizada, direitos (CM-14) e
  decisão das 7 habilidades (backlog §7.1).

### CM-03 — Embarcações

- `navios.xml` transcreve os 5 tipos × 4 cartas (20 itens,
  `NAV-ESCUNA-01..NAV-MAN_O_WAR-04`) com os atributos de
  [navios.md](plano-jogo/navios.md), ainda placeholder. O metadado opcional
  `<miniaturas>` não é preenchido (4 cartas por tipo não provam 4 miniaturas).
- `Catalogo.navioPorTipo` e `NaviosIniciais.criar/criarDoTipo(..., Catalogo)`
  fazem a preparação, o estaleiro, a captura e a sucessão consumirem os
  atributos do catálogo sem duplicar valores; os valores fixos permanecem só
  como referência do fallback de NPC e da tabela 8.3. Os itens explícitos são
  validados no carregamento (`atributosProvisoriosAplicaveis`) e os testes
  cobrem os cinco tipos, a saturação de modificações, a preservação de flags e
  a UI dos cartões de Barcos.
- **Bloqueios mantidos:** correspondência das 20 cartas com o jogo base,
  miniaturas e direitos (CM-14).

### CM-08 — Cartas de carga (inventário completo)

- [carga.md](plano-jogo/carga.md) traz as 64 cartas (`mercadoria - valor de
  saque 1..5 - ícone`), todas transcritas como `CARTA-CARGA-01..64` placeholder,
  com mercadoria (`COMIDA`, `ESPECIARIAS`, `TECIDOS`, `RUM`, `TABACO`, `CACAU`,
  `MADEIRA`, `ACUCAR`), `saque-ouro` e o ícone correspondente (fuga soma 1;
  impacto em casco/mastros/carga/tripulação/canhões vale 1). A grafia `casto`
  da fonte foi transcrita como impacto em casco.
- Todas seguem `data-placeholder="true"` e `detalhes placeholder="true"`; o
  ataque mercante aplica os metadados de saque, fuga e impactos
  provisoriamente (revelação, `ADICIONAR`/`DESCARTAR`/`TROCAR` e resolução),
  mantendo `EFEITO_PLACEHOLDER` somente para carta sem nenhum desses dados.
- **Bloqueios mantidos:** alinhamento das mercadorias às fichas de demanda
  (CM-11), confirmação oficial dos valores e direitos (CM-14).

### CM-09, CM-10 e CM-11 — Modificações, armas e demandas

- **CM-09:** as 16 modificações estão estruturadas como placeholders
  classificados (2 cópias de cada tipo da tabela 8.4), com compra provisória
  para tipo mapeado e `MODIFICACAO_PENDENTE` para carta sem `<modificacao>`;
  `CASCO_REFORCADO` e `PUAS` têm efeitos condicionais aplicados e
  `CANHOES_GIRATORIOS`/`ARMAS_DE_LONGO_ALCANCE` seguem bloqueados até detalhe
  confirmado; redistribuição continua em portos sem ficha.
- **CM-10/IM-09:** as 12 cartas estão estruturadas como placeholders
  provisórios (4 cópias hipotéticas de cada tipo de §13.3) com
  `arma-tipo`/`efeito`, parâmetros (`gatilho`, `acao`, `local-impacto`,
  `copia`) e `confirmacao-pendente`. `ArmasEspeciais.classificarEstruturado` e
  `possuiDadosProvisorios` priorizam os metadados estruturados, mantendo
  id/texto como fallback legado; o estaleiro compara o tipo classificado para
  o limite de uma arma por tipo e recusa carta sem classificação com
  `ARMA_INVALIDA`. Os efeitos dos três tipos são aplicados em combate e a
  conversão falha→sucesso do ataque mercante permanece. A distribuição 4/4/4,
  os detalhes individuais e os direitos seguem pendentes.
- **CM-11:** as 24 fichas de demanda seguem `data-placeholder="true"`, com
  `<mercadoria>` provisória validada no carregamento contra as mercadorias
  classificadas nas cartas de carga (3 cópias de cada uma das 8 mercadorias);
  ficha sem mercadoria ou com mercadoria desconhecida é recusada pelo
  `Catalogo`. A mercadoria segue como dado estruturado aplicável enquanto o
  placeholder indica conferência do texto. Distribuição 24 = 16 portos + 8
  reserva, reposição pública, venda em demanda pela mercadoria da ficha e Praga
  por id/mercadoria não dependem de `placeholder=false`; os tokens de demanda
  são sempre públicos no `plugin-mermar`. O painel de demandas mantém o selo
  provisório e o detalhe de zona registra a conferência pendente. O
  reembaralhamento do descarte de demandas segue pendente em DR-04.

### IM-05..IM-11 — Comércio, portos e navios

- **IM-05/IM-06/IM-10/IM-11:** decisões continuam bloqueadas na S00; os padrões
  atuais (`PoliticaRevelacaoPorto`, `PoliticaDescarteCarga`, `PoliticaTrocaNavio`,
  `PoliticaTripulantesPerdidos`) e os testes das hipóteses foram preservados.
- **IM-07:** classificação de carga completa (64 cartas de `carga.md`); a compra
  no porto não pode ultrapassar a capacidade disponível do navio; regra de
  esgotamento da reserva de demanda segue a implementação existente (porto sem
  demanda), ainda sujeita a DR-04; testes de comércio com fixture continuam
  verdes.
- **IM-08:** acrescentado teste de redistribuição entre vários portos (primeiro
  porto sem ficha recebe a modificação); exceções locais e elegibilidade oficial
  seguem pendentes de CM-09/CM-01.
- **IM-09:** coberto por teste de tipo oficial em `EstaleiroTest` e
  `CatalogoSessao03Test`.

### Testes e arquivos

- Novos testes em `CatalogoSessao03Test` (capitães/porto→zona→nação,
  embarcações e consumo do catálogo, carga parcial, tipo oficial de arma),
  `EstaleiroTest` (arma duplicada por tipo e redistribuição multi-porto) e
  ajustes em `CatalogoTest`/`CatalogoMetadadosTest`/`JogabilidadePlaceholderRedeTest`/
  `RecompensaPremioTest`.
- `mvn -pl plugin-mermar test`: **264 testes verdes** (257 anteriores + 7).

## Sessão 04 — Missões, rumores, glória e especialistas (registro)

Executada em 21/12/2026 conforme o protocolo: as Sessões 00–03 estão
concluídas, mas a conferência/direitos de CM-05, CM-06 e CM-07 e as decisões
DR-04/CM-14/CM-15 continuam pendentes. Nenhum item foi declarado conferido;
todas as cartas transcritas seguem `data-placeholder="true"`,
`placeholder="true"` e `efeito-confirmado="false"`, bloqueadas em jogo por
`EFEITO_PLACEHOLDER`.

### CM-05 — Glória e especialistas

- `cartas.xml` incorpora `CARTA-GLORIA-01..70` de
  [gloria.md](plano-jogo/gloria.md): 54 efeitos (`G01..G54`) e 16
  especialistas (`G55..G70`). Cada item guarda `<nome>`, resumo com prefixo
  `[placeholder]`, código de efeito pendente e metadados de pendência
  (`confirmacao-pendente`) conforme o backlog §7.3.
- `DetalhesCarta` ganhou o campo opcional `nome`, exposto no JSON de `Gloria`,
  `Missao`, `Rumor` e `Especialista`.
- Janelas explicitamente indicadas foram transcritas em `janelas`; cartas
  reativas sem janela confirmada permanecem sem `janelas` e não podem ser
  usadas por suposição. `CARTA-GLORIA-24/25` registram
  `NAVEGAR_PERFEITAMENTE` sem confirmar o efeito; a fixture continua sendo a
  única com efeito confirmado.
- Especialistas: 16 cartas com `local` em `P01..P16`, tipo em
  `TipoEspecialista` (2 por tipo) e metadado `personagem`. G56/G57 preservam
  “Adrien van Obdam” como impresso com divergência de identidade registrada;
  G63 registra o efeito impresso divergente; G55/G56 registram a negação
  duvidosa. Distribuição oficial, efeitos individuais e destino da carta em
  desistência/sem ouro continuam pendentes.

### CM-06 — Missões

- `cartas.xml` incorpora `CARTA-MISSAO-01..25` de
  [missoes.md](plano-jogo/missoes.md), com `<nome>`, `local` (`P01..P16`),
  `local-conclusao` quando documentado, `pericia` apenas quando o requisito
  pede teste de Influência, `recompensa-ouro` quando fixa, metadados de
  requisito/recompensas condicionais e `confirmacao-pendente` em 23 cartas
  (nº 2 e nº 12 não têm pendência individual no backlog §7.4).
- `TipoConclusaoMissao` foi ampliado com as formas documentadas
  (`RASTREAR_NO_MAR`, `DERROTAR_EMBARCACAO`, `DERROTAR_PIRATA`,
  `ATAQUE_MERCANTE`, `COMBATE_TRIPULACAO`, `VENDA`, `TRANSPORTE_ENTRE_PORTOS`,
  `SEQUENCIA_DE_TESTES`, `CONTAGEM_DE_BONUS`, `PROGRESSO_EM_PORTOS`) sem
  handlers novos; apenas `ACAO_PORTO` possui fluxo provisório e as cartas
  oficiais seguem bloqueadas.
- `Preparacao` mantém `locais.pendente=true` para missões placeholder mesmo
  quando há metadados provisórios de local/conclusão.
- Conferência dos títulos/requisitos/recompensas/cópias, efeitos individuais,
  prazos/etapas, baralho esgotado e conflitos permanecem bloqueados (DR-04).

### CM-07 — Rumores

- `cartas.xml` incorpora `CARTA-RUMOR-01..25` de
  [rumores.md](plano-jogo/rumores.md) (24 efeitos; R10/R14 são “Cores falsas”),
  com `<nome>`, `local` em `Pxx`/`Zxx`, `acao`, `pericia`, `revelar`,
  `manter-visivel`, `permite-outro-rumor`, `recompensa-ouro` fixa e metadados
  de pendência/gatilho.
- R20/R21 não escolhem entre o símbolo de porto e o texto de Rastrear: ficam
  sem `local`/`acao` e registram `simbolo-porto-vs-texto-rastrear` e o
  `local-texto` provisório (`Z10`/`Z14`). R19 registra o gatilho após missão;
  R25 registra `manter-visivel` e `permite-outro-rumor`.
- **IM-16:** `Partida` passa a manter rumores com `permiteOutroRumor` na lista
  de rumores visíveis, sem abrir escolha de limite nem sobrescrever o rumor
  secreto; efeito reativo do Navio fantasma segue bloqueado. Janelas reativas e
  simultaneidade não foram inventadas.

### IM-12..IM-16, DR-04 e testes

- **IM-12/IM-13:** metadados e fixtures transcritos; nenhum handler individual
  foi automatizado sem conteúdo confirmado.
- **IM-15:** contratação, Liderança, limite por tipo e exposição pública
  preservados; metadados dos 16 especialistas transcritos; destino da carta em
  desistência/sem ouro segue pendente.
- **DR-04:** continua bloqueada; nenhum fallback de esgotamento ou
  reembaralhamento foi inventado. Comportamentos atuais preservados
  (`CONTEUDO_INSUFICIENTE` para rumor esgotado, vazio ao esgotar missões,
  descarte de rumor não reembaralhado).
- **Testes:** novo `CatalogoSessao04Test` (70 glórias/janelas, 16 especialistas,
  25 missões e 25 rumores) e novo caso em `RumorTest` (rumor especial
  coexistindo com rumor secreto); `FixtureFase08` ganhou `RUMOR-05` de teste.
- `mvn -pl plugin-mermar test`: **269 testes verdes** (264 anteriores + 5).

## Sessão 05 — Eventos, NPCs e mercantes (registro)

Executada em 21/12/2026 conforme o protocolo: as Sessões 00–04 estão
concluídas, mas a conferência/direitos de CM-04 e CM-12 e as decisões
DR-04/DR-05/CM-14/CM-15 continuam pendentes. Nenhum item foi declarado
conferido; todas as cartas transcritas seguem `data-placeholder="true"`,
`placeholder="true"` e `efeito-confirmado="false"`, bloqueadas em jogo por
`EFEITO_PLACEHOLDER`/`placeholderBloqueado`.

### CM-04 — Eventos e NPCs (34)

- `cartas.xml` incorpora `CARTA-EVENTO-01..16` (`E01..E16`) e
  `CARTA-NPC-01..18` (`N01..N18`) de [eventos.md](plano-jogo/eventos.md), cada
  uma com `<nome>`, resumo `[placeholder]`, código de efeito pendente,
  `posicao-carta` e `confirmacao-pendente`.
- Eventos E01–E16 transcrevem as três ativações ordenadas (`<ativacao>` naval
  por nação e pirata por escuna/fragata, com direção), o momento provisório
  quando documentado e parâmetros: intensidades 1–5 das tempestades (E11=1,
  E15=2, E12=3, E14=4, E13=5), `fichas=4` em Praga e `local="P08"` (San Juan)
  no Ataque em San Juan.
- NPCs N01–N18 transcrevem `<npc>` com capitão como impresso, categoria
  naval/pirata, nação naval, embarcação (naval como fragata; pirata
  escuna/fragata), zona de entrada no mapa (`Z01..Z15`), Navegação, Rastrear e
  Liderança; `rodada=0` mantém o padrão provisório. NPCs navais registram
  `regra-especial` de rastrear elevado por recompensa da nação.
- **CM-15/N05–N09:** “Laurens de Graaf” segue em duas cartas distintas
  (N05/Curaçao 3/1/3 e N09/Nassau 3/2/2) com
  `confirmacao-pendente=identidade-laurens-de-graaf`.
- **Bloqueios mantidos:** conferência/autorização (CM-14), grafia dos nomes,
  significado temporal de “final do turno”, pilha/retorno oficiais de NPC,
  rodada indicada em cada carta de NPC e durações/condições de Clemência, San
  Juan, Muito quieto, Praga e Tempestade.

### CM-12 — Fichas de mercador (17)

- Nenhuma fonte inventaria nacionalidades, efeitos/valores, distribuição ou
  ícones das 17 fichas; `fichas.xml` mantém os 17 placeholders identificados,
  sem nacionalidade confirmada.
- `RastreioMercanteTest` cobre a ficha placeholder do catálogo oficial: ao ser
  encontrada por rastreio, vai à trilha com `fluxoMercadorPendente=true`, sem
  abrir escolha de nacionalidade nem decisão de ataque, consumindo a ação.
- **IM-17:** fluxo de ataque com cartas de carga confirmadas por fixture segue
  preservado; ficha e cartas placeholder permanecem bloqueadas.
- **Atualização do plano 11:** as 17 fichas passaram a ser
  `FICHA-MERCADOR-01..17`, ainda `data-placeholder="true"`, com
  `nacionalidade-revelacao=zona` e `confirmacao-pendente`; o encontro/ataque
  abre pela nacionalidade da zona e só permanece pendente quando não há dados
  mínimos ou a zona não tem nacionalidade.

### CM-13 — Fichas de recompensa (20)

- Nenhuma fonte oficial transcreve nacionalidade, posição ou valor individuais
  das 20 fichas; `fichas.xml` passou a ter `FICHA-RECOMPENSA-01..20`, ainda
  `data-placeholder="true"`, com estrutura provisória derivada das regras
  (regra 11.1: trilha própria com máximo 5 por nação; regra 11.3: 5 ouros por
  nível), descrição, `<nacionalidade>`, `<posicao>TRILHA-1..5</posicao>`,
  `<valor>5</valor>` e `confirmacao-pendente="trilhas,valores,posicoes,fonte"`.
- `FichaRecompensa` centraliza a nacionalidade (aceita `<nacionalidade>` ou
  metadado `nacao`), os dados mínimos (`nacionalidade`, `posicao`, `valor`) e as
  pendências; o `Catalogo` recusa `nacao` inválida ou divergente.
- `Tabuleiro` calcula `trilhaRecompensas.placeholder` pela verificação de dados
  mínimos por ficha (não pelo selo do catálogo) e expõe `motivoPlaceholder`
  com as fichas/campos faltantes; quando completa, expõe `fichas` mantendo o
  selo `placeholder=true` em cada cartão.
- `InformacoesPanel` mostra a trilha estruturada sem aviso quando os dados
  estão completos e exibe `trilha pendente` com o motivo quando faltam dados.
- **Atualização do plano 12:** a mecânica de níveis 0..5 em `Partida` e
  `Tabuleiro`, o perdão e a proibição de porto por recompensa não mudaram;
  `RecompensaPremioTest`, `EventoNpcTest` e `MovimentoTest` permanecem verdes.

### IM-18, IM-20 e IM-21

- **IM-18:** `PoliticaCargasAtaqueMercante.PADRAO` continua
  `MANTER_PRIMEIRAS_NA_ORDEM`; a escolha manual segue bloqueada por decisão
  pendente e o padrão determinístico está documentado e coberto.
- **IM-20:** regras provisórias atuais preservadas e cobertas por
  `EventoNpcTest`: Guerra e paz, Clemência (pagamento, 1 recompensa, recusa de
  0 e 2 e repetição), San Juan (deslocamento, retorno ao porto no próprio turno
  e fim do controle), Muito quieto (dois eventos, maior tempestade e aninhado
  bloqueado), Forte no crime, Praga (4 fichas e porto bloqueado) e Tempestade
  (redução de ação, impactos por intensidade e redução por sucessos de
  Navegação). Durações, empates, baralho esgotado entre compras, localização
  aleatória oficial e imunidades (Tortuga/Christian Marquis) continuam
  pendentes de confirmação.
- **IM-21:** pilha de NPCs, limite naval/pirata, retorno após derrota pela zona
  preservada, entrada no fim da rodada indicada e Man-o-War em guerra seguem
  com o padrão provisório coberto por teste; regra oficial de pilha/retorno
  permanece pendente de decisão.

### Testes e arquivos

- Novo `CatalogoSessao05Test` (6 casos: 34 cartas evento/NPC com bloqueios,
  ordem dos ícones e parâmetros de todos os eventos, dados dos 18 NPCs,
  divergência N05/N09, evento oficial bloqueado em partida e 17 fichas de
  mercador sem nacionalidade/efeito).
- `EventoNpcTest` ampliado (Clemência com zero recompensas, retorno ao porto em
  San Juan, Muito quieto aninhado e Tempestade reduzida por sucessos de
  Navegação) e `RastreioMercanteTest` ampliado (ficha placeholder do catálogo
  oficial).
- `CatalogoTest` atualizado para o último item de evento (`CARTA-NPC-18`);
  `cartas.xml`, `fichas.xml`, `eventos.md` e `09-mercantes-recompensas.md`
  documentam a transcrição provisória.
- `mvn -pl plugin-mermar test`: **278 testes verdes** (269 anteriores + 9).

## Sessão 06 — Combate, saque e vitória (registro)

Executada em 21/12/2026 conforme o protocolo: as Sessões 00–05 estão
concluídas, mas DR-02/DR-06/DR-07, a decisão de produto de IM-22,
CM-05/CM-09/CM-10 e direitos CM-14 seguem bloqueados. Nenhum conteúdo ou
efeito não confirmado foi inventado; placeholders e bloqueios atuais foram
preservados.

### DR-02, DR-06 e DR-07 — regras provisórias revalidadas

- **DR-02:** `Combate.DIFERENCA_MANOBRABILIDADE_BONUS = 2` permanece no ponto
  único de cálculo (`bonusManobrabilidade`); testes cobrem diferença 2, diferença
  1 e desvantagem. Confirmação oficial continua pendente.
- **DR-06:** `Saque` mantém os limites provisórios e passou a comparar o tipo
  classificado da arma especial (`chaveTipoArmaEspecial`) para garantir uma por
  tipo também no saque; `Sucessao` mantém escolha inicial anterior ou
  `definirNavioSucessao`. `SaqueSucessaoTest` cobre seleção item a item,
  limites/descartes, espólio privado, captura, sucessão e navio do sucessor.
- **DR-07:** gasto continua no porto de origem com saldo a bordo/enterrado e
  fora dele só a bordo; `fonteOuro=ENTERRADO`/`usarOuroEnterrado` preservados;
  `VitoriaEncerramentoTest` cobre preferência de fonte, limites e saldo fora do
  porto de origem; `PoliticaOuroEnterrado.EXIGIR_TABELA_LOCAL_E_TIPO` continua
  bloqueando explicitamente.

### IM-22..IM-27 e CM-09/CM-10

- **IM-22:** comportamento existente preservado (controlador não-oponente,
  validação de escolhas/fuga, `AGUARDANDO_CONTROLADOR` sem bot) e coberto em
  `EventoNpcTest`/`CombateNavalTest`/`ConsistenciaRedeFase14Test`; escolha
  digital de controlador e tratamento de disputa seguem bloqueados por decisão
  de produto da S00.
- **IM-23:** CM-09 recebeu as 16 cartas classificadas e os parâmetros
  provisórios; `CASCO_REFORCADO` absorve um impacto após a localização e é
  reativado no porto por 3 ouros; `PUAS` mantém o gatilho após fuga;
  `CANHOES_GIRATORIOS` e `ARMAS_DE_LONGO_ALCANCE` seguem bloqueados até
  confirmação do teste/restrições; `MODIFICACAO_PENDENTE` permanece para carta
  sem `<modificacao>`.
- **IM-24:** implementada a seleção de subconjunto de dados na janela digital:
  `DecisaoPendente` expõe `dadosSelecionaveis`; `Partida` aceita `dados` na
  resolução e chama `ArmasEspeciais.repetirDados` apenas nos índices escolhidos
  (`USAR_GANCHOS` sem `dados` continua repetindo todos); `ClientePartida` ganhou
  sobrecarga com índices; `AcoesPanel` lista os dados e envia o subconjunto
  selecionado.
- **IM-25:** CM-05 segue placeholder com `efeito-confirmado=false`; nenhuma
  carta reativa de combate foi implementada por suposição.
- **IM-26:** `Partida.executarSaque` aceita `modo=SELECAO` (e aliases) com os
  campos `ouro`/`ouroSaque`, `cargas`, `cartas`/`cartasGloria`, `rumor`,
  `armas`, `especialistas` e `capturarNavio`; limites/validação continuam no
  domínio e seleção inválida mantém o saque pendente. Espólio continua apenas
  na visão privada do vencedor. UI item a item permanece para S07/IM-32.
- **IM-27:** bloqueio DR-07 mantido; nenhum local/tipo novo foi ampliado sem
  decisão.
- **CM-10:** as 12 armas estão estruturadas como placeholders provisórios
  (4 cópias hipotéticas de cada tipo de §13.3) com `arma-tipo`/`efeito`;
  compra/venda provisórias, uso em combate dos três tipos e conversão
  falha→sucesso do ataque mercante aplicados; distribuição e detalhes
  individuais seguem pendentes.

### Testes e arquivos

- `CombateRegrasTest` (limiar/desvantagem de manobrabilidade);
  `CombateNavalTest` (ganchos com subconjunto de dados e índice inválido).
- `SaqueSucessaoTest` (+5 casos: comando item a item, seleção inválida, visão
  privada, arma por tipo, `definirNavioSucessao`).
- `VitoriaEncerramentoTest` (preferência/fonte do gasto e saldo fora do porto
  de origem); `AcoesPanelTest` (seleção de dados na decisão).
- `ConsistenciaRedeFase14Test` (+2 casos: ganchos com subconjunto/reconexão e
  saque item a item pela rede restrito à visão privada).
- `mvn -pl plugin-mermar test`: **288 testes verdes** (278 anteriores + 10).

### Bloqueios mantidos na Sessão 06

- Decisões de regra/produto: DR-02, DR-06, DR-07, escolha digital/disputa de
  controlador de NPC (IM-22) e ampliação do ouro enterrado (IM-27).
- Conteúdo: CM-05 (glória reativa de combate), CM-09 (modificações de combate),
  CM-10 (distribuição/detalhes individuais das armas especiais), CM-08 (valores
  de saque) e direitos CM-14.

## Sessão 07 — Rede, UI e validação (registro)

Executada em 21/12/2026 conforme o protocolo. As decisões de produto de
IM-28..IM-31 e a autorização de direitos CM-14 continuam pendentes; nenhum
conteúdo, regra ou tecnologia não decidida foi inventado.

### IM-03 — perfil provisório

- `MermarPlugin`, `MermarEstadoJogo.obter` e `MermarTelaController` passaram a
  usar `Catalogo.carregar()`; `Catalogo.carregarProvisorio()` não é mais
  aplicado silenciosamente e ficou como perfil explícito de teste
  (`JogabilidadePlaceholderRedeTest` e teste do catálogo).
- **Bloqueio mantido:** CM-01/CM-02 sem conferência autorizada; os 343 itens e o
  mapa continuam placeholder (`conteudoCompleto() == false`).

### IM-28..IM-31 — limitações de sala/rede

- **IM-28:** conexão manual por endereço/porta permanece; descoberta automática
  não foi decidida nem implementada.
- **IM-29:** queda do anfitrião encerra os clientes sem migração nem
  reconexão; limitação registrada e coberta por
  `ConsistenciaRedeFase14Test.perdaDoAnfitriaoEncerraConexaoSemMigracaoNemReconexao`.
- **IM-30:** abandono mantém o assento desconectado, a decisão aguarda e a mesma
  identidade/token pode retomar; coberto por
  `ConsistenciaRedeFase14Test.abandonoMantemAssentoEDecisaoAguardandoEAceitaRetornoComIdentidade`.
- **IM-31:** identidade/token/sequências ficam em memória; reiniciar perde a
  sessão. Persistência em disco não foi decidida nem implementada.
- Nenhuma das quatro limitações foi declarada resolvida; todas seguem
  documentadas no [README do plugin](../../plugin-mermar/README.md) e no
  [relatório de validação](relatorio-validacao-fase-14.md).

### IM-32 e IM-26 (UI) — seleção guiada e saque item a item

- `AcoesPanel` recebe o catálogo de `MermarEstadoJogo` e lista:
  - alvos da zona atual pela visão pública (jogadores no mar, NPCs e ficha de
    mercador local), mantendo a opção sem alvo;
  - armas especiais do catálogo na compra e armas possuídas na venda;
  - especialistas filtrados pelo porto atual da ação de porto;
  - decisões pendentes também quando presentes só na visão privada.
- A aba **Saque** oferece seleção item a item (ouro, cargas, cartas, rumor,
  armas, especialistas e captura do navio) e envia `APLICAR_SAQUE` com
  `modo=SELECAO`, mantendo `TUDO`/`CAPTURAR`/`NENHUM`; o espólio continua
  apenas na visão privada do vencedor.
- **Testes:** `AcoesPanelTest` cobre alvos, armas/especialistas, decisão
  privada e seleção item a item; `ConsistenciaRedeFase14Test` cobre a seleção
  pela rede e os dados autorizados usados pela UI guiada.

### IM-33 e CM-14

- **IM-33:** checklist de dois dispositivos preparado na seção 8 do
  [relatório de validação](relatorio-validacao-fase-14.md); execução física
  bloqueada por ausência de segundo dispositivo na LAN.
- **CM-14 (revisão final):** JAR inspecionado após `mvn clean install`
  (218 entradas; somente classes, XMLs de catálogo placeholder,
  `rede.properties`, `plugin.properties` e `META-INF/`), sem PDF/imagem/texto
  oficial protegido. A autorização por família continua pendente de decisão
  externa de direitos.

### Testes e arquivos

- `AcoesPanelTest` (+4 casos) e `ConsistenciaRedeFase14Test` (+1 caso).
- `JogabilidadePlaceholderRedeTest` usa explicitamente o perfil provisório.
- `MermarPlugin`, `MermarEstadoJogo`, `MermarTelaController`, `AcoesPanel` e
  `Catalogo` (Javadoc) ajustados.
- `mvn -pl plugin-mermar test`: **293 testes verdes** (288 anteriores + 5).
- `mvn clean install`: **BUILD SUCCESS** nos 9 módulos.
- Documentação atualizada: README do plugin, este relatório, plano da sessão
  07 e relatório de validação.

### Bloqueios mantidos na Sessão 07

- Produto/rede: decisões de IM-28 (descoberta), IM-29 (migração do anfitrião),
  IM-30 (abandono permanente), IM-31 (persistência em disco), DR-03 (intervalo
  de jogadores) e demais decisões da seção 19.
- Conteúdo/direitos: CM-01..CM-13 (conferência) e CM-14 (autorização por
  família).
- Validação externa: IM-33 sem segundo dispositivo físico na mesma rede local.
