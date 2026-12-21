# Sessão 04 — Missões, rumores, glória e especialistas

> **Plano mestre:** [plano-implementacao-pendencias.md](../plano-implementacao-pendencias.md)
> · **Índice das sessões:** [README.md](README.md)

## Objetivo

Incorporar e automatizar os catálogos de missões, rumores, cartas de glória e
especialistas, mantendo os efeitos não confirmados bloqueados.

## Escopo

- **CM-05** — cartas de glória (70: 54 efeitos + 16 especialistas).
- **CM-06** — missões (25).
- **CM-07** — rumores (25).
- **IM-12** — missões: metadados e automação individual.
- **IM-13** — rumores: metadados e automação individual.
- **IM-14** — glória: efeitos individuais.
- **IM-15** — especialistas.
- **IM-16** — limites especiais e janelas reativas.
- **Backlog §7.3 (Glória), §7.4 (Missões) e §7.5 (Rumores)**.

## Fora do escopo

- Cartas de glória reativas específicas de combate (IM-25 → S06).
- Ajustes de combate/ataque mercante que dependem das cartas (S05/S06).
- Descoberta/rede/UI (S07).

## Pré-requisitos e bloqueios

- **S00:** decisões DR-04 e conferência de CM-05/CM-06/CM-07; CM-14 (direitos)
  e CM-15 (identidades — Adrien van Obdam, G63, R20/R21).
- **S01:** metadados/fixtures (incluindo `DetalhesCarta`).
- **S02:** CM-01 (locais de missão) e `Tabuleiro` confirmado.
- **S03:** comércio e fichas de demanda/carga usados por vários efeitos.
- **S06:** implementação final das cartas de glória de combate (IM-25).

## Planos detalhados

### CM-05 — Glória (70)

- **Fonte:** relatório §Catálogos, §08 (Glória/Especialistas), §11 (cartas de
  reação); [gloria.md](../plano-jogo/gloria.md).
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
  3. Incorporar as 70 cartas ao `cartas.xml` (efeito/texto resumido/fonte)
     somente após conferência; manter as ambiguidades bloqueadas.
  4. Registrar em `gloria.md`/`regras-e-mecanicas.md` a decisão de cada
     ambiguidade antes de automatizar.
  5. Implementar `baralho/descarte` esgotados conforme DR-04.
- **Testes e aceite:** `GloriaEspecialistaTest` e novos testes por efeito
  confirmado (janelas, alvo, custos, escolhas); carta sem metadados continua
  retornando `EFEITO_PLACEHOLDER`.
- **Dependências:** DR-04, IM-14, IM-15, IM-25 (S06), CM-14.

### CM-06 — Missões (25)

- **Fonte:** relatório §Catálogos, §08 (Missões);
  [missoes.md](../plano-jogo/missoes.md).
- **Estado atual:** 25 placeholders; `Partida` já valida porto/perícia
  confirmados, tentativa frustrada, nova tentativa, missão simultânea, revelação
  e conclusão confirmada; `TipoConclusaoMissao` só tem `ACAO_PORTO`.
- **Bloqueio/decisão:** 23 das 25 cartas têm pendência individual (lista na
  seção Backlog); conferência de títulos/requisitos/recompensas/cópias; baralho
  esgotado e conflitos; direitos.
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

- **Fonte:** relatório §Catálogos, §08 (Rumores);
  [rumores.md](../plano-jogo/rumores.md).
- **Estado atual:** 25 placeholders; `Rumor`/`TipoAcaoRumor` já cobrem obtenção
  (2 ouros, Influência, segredo), investigação por ação/local/perícia, falha
  descarta falso, sucesso concede glória/carta, limite 1 rumor com escolha;
  `permiteOutroRumor` para Navio fantasma.
- **Bloqueio/decisão:** 23 cartas com pendência individual (seção Backlog);
  contradição símbolo/texto em R20/R21; baralho esgotado; direitos.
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

### IM-12 — Missões: metadados e automação individual

- **Fonte:** relatório §08; CM-06.
- **Estado:** validações gerais prontas; missões sem local/requisito/conclusão/
  efeito confirmados ficam placeholder.
- **Plano:** implementar por missão conforme o backlog, usando `DetalhesCarta` +
  handlers e fixtures; manter `EFEITO_PLACEHOLDER` para pendências.
- **Aceite:** testes por missão confirmada e por bloqueio.

### IM-13 — Rumores: metadados e automação individual

- **Fonte:** relatório §08; CM-07.
- **Plano:** idem IM-12 para as 25 cartas; validar revelação/manutenção e limite
  de rumor/`Navio fantasma`.

### IM-14 — Glória: efeitos individuais

- **Fonte:** relatório §08; CM-05.
- **Estado:** `NAVEGAR_PERFEITAMENTE` implementado; outros bloqueados.
- **Plano:** por efeito confirmado, adicionar handler e metadados; validar
  janelas (`ContextoUso`) e limite de mão 4; manter os não implementados
  explícitos.

### IM-15 — Especialistas

- **Fonte:** relatório §08; CM-05 (G55..G70).
- **Estado:** contratação no local, teste de Liderança, falha permite pagar 2
  ouros ou desistir; especialistas expostos na visão pública com efeito não
  confirmado; tipos diferentes permitidos, dois do mesmo tipo não.
- **Plano:** implementar efeitos individuais confirmados; definir destino da
  carta ao desistir/sem ouro; confirmar distribuição oficial.
- **Aceite:** `GloriaEspecialistaTest`.

### IM-16 — Limites especiais e janelas reativas

- **Fonte:** relatório §08.
- **Estado:** `permiteOutroRumor` (Navio fantasma) previsto; gatilhos/janelas
  reativas pendentes.
- **Plano:** mapear janelas reativas por carta confirmada (conforme decisões);
  usar `JanelaSuspensao` sem rerrolar nem duplicar efeitos; manter bloqueio sem
  regra confirmada.

## Backlog de conferência — Glória (§7.3)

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

## Backlog de conferência — Missões (§7.4)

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

## Backlog de conferência — Rumores (§7.5)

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

## Registro de execução (21/12/2026)

Executado conforme o protocolo: as Sessões 00–03 estão concluídas, mas a
conferência e os direitos de CM-05, CM-06 e CM-07 continuam pendentes (S00) e
DR-04/CM-14/CM-15 seguem formalmente bloqueados. Por isso nenhum item foi
marcado com `data-placeholder="false"`, nenhum efeito foi declarado confirmado
e todas as cartas novas permanecem com `efeito-confirmado="false"` e
bloqueadas por `EFEITO_PLACEHOLDER` em jogo.

### CM-05 — Glória e especialistas (70)

- `cartas.xml` transcreve as 70 cartas de [gloria.md](../plano-jogo/gloria.md)
  como `CARTA-GLORIA-01..70` placeholder: 54 efeitos (`G01..G54`) e 16
  especialistas (`G55..G70`). Cada item guarda `<nome>`, texto resumido com
  prefixo `[placeholder]`, código de efeito pendente e, quando a carta é
  ambígua, `<meta nome="confirmacao-pendente">` com as pendências do backlog
  §7.3 (G01..G70).
- `DetalhesCarta` ganhou o campo opcional `nome` (título da carta) e o JSON de
  `Gloria`, `Missao`, `Rumor` e `Especialista` passou a expô-lo quando presente.
  As janelas explicitamente indicadas em `gloria.md` foram transcritas em
  `janelas` (`COMBATE_NAVAL`, `COMBATE_TRIPULACAO`, `ATAQUE_MERCANTE`,
  `FORA_COMBATE`); cartas reativas sem janela confirmada permanecem sem
  `janelas` e não são utilizáveis por suposição.
- Especialistas: `G55..G70` têm `local` em ids `P01..P16` do mapa, tipo em
  `TipoEspecialista` (2 cartas de cada um dos 8 tipos) e metadado `personagem`.
  G56/G57 mantêm “Adrien van Obdam” como impresso e registram a divergência de
  identidade (CM-15); G63 registra o efeito impresso divergente; G55/G56
  registram a negação duvidosa; G67..G70 registram as pendências de amplitude.
- **Bloqueios mantidos:** conferência/autorização (CM-14), 54 efeitos
  individuais, anomalias G56/G57, G63, G55/G56, G17/G18/G21, G37/G40 etc.,
  distribuição oficial das cartas de especialista e destino em desistência/sem
  ouro.

### CM-06 — Missões (25)

- `cartas.xml` transcreve as 25 missões de [missoes.md](../plano-jogo/missoes.md)
  como `CARTA-MISSAO-01..25` placeholder, com `<nome>`, `local` (`P01..P16`),
  `local-conclusao` quando documentado, `pericia` apenas quando o requisito de
  reivindicação pede teste de Influência, `recompensa-ouro` quando o valor é
  fixo e metadados de `requisito`, valores/recompensas condicionais e
  `confirmacao-pendente` (23 missões do backlog §7.4; nº 2 e nº 12 não têm
  pendência individual).
- `TipoConclusaoMissao` foi ampliado com as formas documentadas
  (`RASTREAR_NO_MAR`, `DERROTAR_EMBARCACAO`, `DERROTAR_PIRATA`,
  `ATAQUE_MERCANTE`, `COMBATE_TRIPULACAO`, `VENDA`, `TRANSPORTE_ENTRE_PORTOS`,
  `SEQUENCIA_DE_TESTES`, `CONTAGEM_DE_BONUS`, `PROGRESSO_EM_PORTOS`), sem
  implementar handlers: apenas `ACAO_PORTO` tem fluxo provisório e qualquer
  carta oficial continua bloqueada por ser placeholder.
- `Preparacao` preserva `locais.pendente=true` para missões placeholder, mesmo
  quando os metadados provisórios já trazem local/conclusão.
- **Bloqueios mantidos:** conferência dos títulos/requisitos/recompensas/cópias,
  efeitos individuais, prazos/etapas, baralho esgotado e conflitos (DR-04).

### CM-07 — Rumores (25)

- `cartas.xml` transcreve os 25 rumores de [rumores.md](../plano-jogo/rumores.md)
  como `CARTA-RUMOR-01..25` placeholder (24 efeitos; R10 e R14 são a cópia de
  “Cores falsas”), com `<nome>`, `local` em `Pxx` (porto) ou `Zxx` (mar),
  `acao` (`PORTO`/`RASTREAR`), `pericia`, `revelar`, `manter-visivel`,
  `permite-outro-rumor`, `recompensa-ouro` quando fixo e metadados de
  pendência/gatilho.
- R20 e R21 mantêm a contradição entre símbolo de porto e texto de Rastrear
  sem escolher uma regra: ficam sem `local`/`acao` e registram
  `simbolo-porto-vs-texto-rastrear` e o `local-texto` provisório (`Z10`/`Z14`).
  R19 registra gatilho após missão; R25 registra `manter-visivel` e
  `permite-outro-rumor`.
- **IM-16:** obtido um rumor com `permiteOutroRumor`, `Partida` o mantém na
  lista de rumores visíveis sem abrir escolha de limite nem sobrescrever o
  rumor secreto atual; o efeito reativo do Navio fantasma segue bloqueado até
  confirmação. Janelas reativas e simultaneidade permanecem sem regra inventada.
- **Bloqueios mantidos:** conferência/autorização (CM-14), efeitos individuais,
  R20/R21, baralho esgotado/reembaralhamento e limites especiais (DR-04).

### IM-12..IM-16 e DR-04

- **IM-12/IM-13:** metadados/fixtures transcritos e cobertos por
  `CatalogoSessao04Test`; handlers individuais não foram automatizados porque
  nenhuma carta foi conferida.
- **IM-14:** o único efeito confirmado continua sendo o da fixture
  `NAVEGAR_PERFEITAMENTE`; `CARTA-GLORIA-24/25` registram o código, mas
  permanecem não confirmados no catálogo oficial.
- **IM-15:** contratação/Liderança/limite por tipo preservados; metadados dos
  16 especialistas transcritos; destino da carta em desistência/sem ouro
  continua pendente.
- **IM-16:** coexistência do rumor especial implementada e testada com fixture
  (`RumorTest`); nenhuma janela reativa foi desbloqueada por suposição.
- **DR-04:** decisão continua bloqueada; nenhum fallback de esgotamento ou
  reembaralhamento foi inventado. Comportamentos atuais
  (`CONTEUDO_INSUFICIENTE` para rumor esgotado, vazio ao esgotar missões,
  descarte de rumor não reembaralhado) foram preservados e permanecem sujeitos
  à decisão.

### Testes e arquivos

- Novo `CatalogoSessao04Test` (4 casos: 70 glórias/janelas, 16 especialistas,
  25 missões e 25 rumores com bloqueios) e novo caso em `RumorTest`
  (rumor especial coexistindo com rumor secreto). `FixtureFase08` ganhou o
  `RUMOR-05` de teste.
- `mvn -pl plugin-mermar test`: **269 testes verdes** (264 anteriores + 5).

## Critérios de pronto da sessão

- [ ] CM-05, CM-06 e CM-07 incorporados com `fonte`/`data-placeholder="false"`
      somente para itens conferidos — **bloqueado** por S00/CM-14; as 70
      glórias, 25 missões e 25 rumores foram transcritos de `gloria.md`,
      `missoes.md` e `rumores.md` como placeholder com metadados provisórios.
- [x] IM-12..IM-16 aplicados no que é executável; efeitos não confirmados
      permanecem explícitos (`efeito-confirmado="false"`,
      `confirmacao-pendente` e `EFEITO_PLACEHOLDER`), com a coexistência do
      rumor especial (`permiteOutroRumor`) implementada e testada.
- [x] Testes `MissaoTest`, `RumorTest`, `GloriaEspecialistaTest` verdes
      (acrescidos de `CatalogoSessao04Test`).
- [ ] Baralhos esgotados/conflitos tratados conforme DR-04 — **bloqueado**;
      nenhum fallback inventado, mantido o comportamento atual registrado.
- [x] `mvn -pl plugin-mermar test` verde (269 testes).

## Encerramento da sessão (obrigatório)

1. **Testar:** `mvn -pl plugin-mermar test`.
2. **Revisar:** `git status` e `git diff`; sem artefatos de build/logs/banco.
3. **Commit local:** adicionar os arquivos da sessão e criar commit local
   (`feat(plugin-mermar): ...`). Nunca executar `git push`.
4. **Registrar bloqueios:** anotar no relatório o que continuar pendente de
   conteúdo/decisão.
