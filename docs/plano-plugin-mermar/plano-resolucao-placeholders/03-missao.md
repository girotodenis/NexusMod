# 03 — Missão

> **Status:** base provisória com efeitos de conclusão das 25 cartas
> implementados e cobertos por `MissaoEfeitosTest`. As 25 cartas continuam
> `data-placeholder="true"` e sem efeito confirmado; todos os 11 tipos de
> conclusão possuem gatilho provisório em jogo. Regras ainda ambíguas do
> backlog §7.4 permanecem marcadas em `confirmacao-pendente` e devem ser
> conferidas antes de sair de placeholder.

## Objetivo

Permitir reivindicar e concluir as 25 missões do catálogo oficial usando os
metadados transcritos, implementando os tipos de conclusão ainda ausentes.

## Estado atual verificado

- `cartas.xml`: 25 itens `MISSAO`, todos `data-placeholder="true"`.
- Metadados presentes: `efeito` em 25/25, `local` em 25/25,
  `local-conclusao` em 10/25, `pericia` em 18/25, `conclusao` em 25/25,
  `recompensa-ouro` em 14/25; vários com `confirmacao-pendente`.
- `Missao` modela status, reivindicação, falha por turno, requisito/perícia,
  local de conclusão, recompensa em ouro e prontidão provisória
  (`efeitoProvisorioAplicavel`/`motivoPlaceholder`, parâmetros e pendências).
- `Partida.reivindicarMissaoPorto` aceita missão com efeito provisório aplicável
  e mantém `EFEITO_PLACEHOLDER` para missão sem dados estruturados.
- `Partida.concluirMissaoPorto` atende `ACAO_PORTO` e
  `TRANSPORTE_ENTRE_PORTOS`; demais tipos usam seus gatilhos liberados ou
  retornam `EFEITO_NAO_IMPLEMENTADO` com motivo explícito.
- `TipoConclusaoMissao` já lista: `ACAO_PORTO`, `RASTREAR_NO_MAR`,
  `DERROTAR_EMBARCACAO`, `DERROTAR_PIRATA`, `ATAQUE_MERCANTE`,
  `COMBATE_TRIPULACAO`, `VENDA`, `TRANSPORTE_ENTRE_PORTOS`,
  `SEQUENCIA_DE_TESTES`, `CONTAGEM_DE_BONUS`, `PROGRESSO_EM_PORTOS`.
- Testes de referência: `MissaoTest`, `CatalogoSessao04Test`.

## Decisões provisórias aplicadas

- **Prontidão:** `Missao.efeitoProvisorioAplicavel()` separa o selo placeholder
  do catálogo (mantido) dos dados mínimos para jogar: `local`, `conclusao` e
  `efeito`; `RASTREAR_NO_MAR` exige `conclusao-zona` (exceto `Siga o caminho`,
  que rastreia um jogador pirata) e `TRANSPORTE_ENTRE_PORTOS` exige
  `local-conclusao` (adicionado `P14` para `Carga preciosa`). As 25 cartas
  oficiais ficam jogáveis.
- **Reivindicação:** `reivindicarMissaoPorto` aceita missão com efeito
  provisório aplicável e mantém `EFEITO_PLACEHOLDER` apenas para carta sem
  dados estruturados. Porto, perícia, falha, nova tentativa no próximo turno e
  limite de uma missão por jogador seguem inalterados.
- **Conclusão em porto:** `ACAO_PORTO` e `TRANSPORTE_ENTRE_PORTOS` usam a ação
  de porto `CONCLUIR` no `local-conclusao` (ou no próprio `local` quando não há
  destino distinto). Aplicam `recompensa-ouro`, glória, carta de glória e evento
  público por um helper comum (`ResultadoConclusaoMissao`). Para
  `Contrabando de armas`, `recompensa-por-espaco-carga` usa provisoriamente a
  capacidade atual de carga; para `Reunir informação`, `recompensa-rumor`
  entrega um rumor secreto quando o jogador não possui outro, bloqueando apenas
  o caso de limite já atingido (`limite-rumores`).
- **Rastrear no mar:** em `RASTREAR_NO_MAR`, a ação Rastrear no mar da zona
  `conclusao-zona` conclui a missão no sucesso pagando
  `recompensa-por-sucesso` vezes os sucessos obtidos; a falha descarta a missão,
  como a carta `Flora de fauna` determina.
- **Derrotar pirata:** `DERROTAR_PIRATA` conclui quando o jogador derrota um
  pirata NPC ou jogador, somando `recompensa-ouro` aos prêmios normais.
- **Ataque mercante:** `ATAQUE_MERCANTE` conclui no sucesso do ataque mercante.
  Para `Data proibida`, a recompensa de nação pela ação e a glória pelo limiar
  de 12 ouros de saque daquele ataque ficam suspensas; conclusão, falha ou
  deixar o mercador partir sem atacar ainda dependem de confirmação
  (`nao-atacar-ou-falha`).
- **Gatilhos de conclusão:** `DERROTAR_EMBARCACAO` conclui ao derrotar NPC ou
  navio; `COMBATE_TRIPULACAO` conclui ao vencer combate de tripulação;
  `SEQUENCIA_DE_TESTES` executa Rastrear + Influência; `CONTAGEM_DE_BONUS`
  acumula o bônus de mercadores franceses até 3 eventos; `PROGRESSO_EM_PORTOS`
  usa a operação `PROGRESSO` em portos não holandeses e recebe os 20 ouros em
  Curaçao; `VENDA` aplica o bônus de madeira em Old Providence e o valor por
  especiaria de Curaçao em Basse-Terre, concluindo na venda elegível.
- **Efeitos de carta:** cartas de corso dão +3 ouros em ataque mercante contra
  outra nação e falham ao receber recompensa da nação corsária; `Magia negra`
  entrega 2 cargas e 1 rumor; `Carga preciosa` cobra seguro de 15 e paga 35
  (Bridgetown) ou 25 + recompensa inglesa (porto francês); `Escolta real`
  conta 6 ações e falha com recompensa espanhola; `Intimidar estaleiro` testa
  Influência, gera recompensa espanhola, tira o jogador do porto e libera
  modificações por 1 ouro; `Fraude suja` remove uma recompensa inglesa;
  `Siga o caminho` conclui ao rastrear jogador pirata; `Reunir informação` e
  `Data proibida` mantêm os efeitos já descritos. Pendências do backlog seguem
  registradas no catálogo para conferência futura.
- **Visão e UI:** `Missao.paraJson()` expõe `dadosProvisorios` e
  `motivoPlaceholder`; os combos de missão distinguem `provisória` de
  `sem dados`. `Preparacao` só publica os locais da missão quando o mapa está
  conferido e a missão possui dados provisórios.

## Escopo

- Liberar reivindicação das missões com dados estruturados.
- Implementar gradualmente os tipos de conclusão usando os metadados já
  transcritos, mantendo bloqueado o que depender de decisão de regra ainda em
  aberto.
- Cobrir efeitos de recompensa (ouro, glória, cartas) e falha/descarte.

## Fora do escopo

- Confirmar textos autorizados das missões.
- Inventar efeito para missão sem metadado suficiente.
- Alterar o limite de uma missão por jogador ou o custo de ação de porto, que
  já estão implementados.

## Plano de implementação

1. **Prontidão provisória**
   - Adicionar verificação análoga a `Evento.efeitoProvisorioAplicavel()` para
     missão: dados mínimos para reivindicar (`local` + `pericia` quando houver)
     e para concluir (`conclusaoMissao` + `localConclusao` quando aplicável +
     recompensa/dados do efeito).
   - Separar “missão placeholder no catálogo” de “missão sem dados para jogar”.

2. **Reivindicação**
   - Em `reivindicarMissaoPorto`, substituir o bloqueio por `placeholder()` pela
     verificação de prontidão; manter rejeição se faltar local ou requisito.
   - Preservar testes de falha, nova tentativa no próximo turno e limite de uma
     missão por jogador.

3. **Conclusão por tipo**
   - Mapear cada `TipoConclusaoMissao` para o gatilho no domínio:
     - `ACAO_PORTO`: já implementado; liberar usando metadados;
     - `RASTREAR_NO_MAR`: conclusão em zona marítima/metadado
       `conclusao-zona` (ex.: Flora de fauna), validar perícia e sucesso;
     - `TRANSPORTE_ENTRE_PORTOS`: conclusão em `local-conclusao`, validar
       chegada e eventual ocupação de carga;
     - `SEQUENCIA_DE_TESTES`: executar testes na ordem e aplicar falha/sucesso;
     - `DERROTAR_EMBARCACAO`, `DERROTAR_PIRATA`, `ATAQUE_MERCANTE`,
       `COMBATE_TRIPULACAO`: gatilhos em combate/ataque mercante;
     - `VENDA`, `CONTAGEM_DE_BONUS`, `PROGRESSO_EM_PORTOS`: verificar se há
       dados suficientes; manter bloqueado o que faltar.
   - Definir um `ResultadoConclusaoMissao` interno com ouro,
     glória/cartas e eventos públicos para não duplicar código entre tipos.

4. **Efeitos e pendências**
   - Aplicar `recompensa-ouro` e os metadados adicionais apenas quando
     numéricos/estruturados.
   - Para `confirmacao-pendente` (ex.: criação de NPC, posição resultante,
     segundo teste na falha), manter bloqueio pontual com motivo explícito em
     vez de bloquear a carta toda.

5. **Testes**
   - Fixtures por tipo de conclusão com cartas oficiais (`Catalogo.carregar()`)
     e cartas sem metadados continuando bloqueadas.
   - Casos de `MissaoTest`: reivindicar, falhar, nova tentativa, concluir com
     ouro/glória, missão sem dados.
   - Atualizar `CatalogoSessao04Test` apenas nas asserções de bloqueio
     substituídas por prontidão provisória.

## Riscos e pendências

- Missões com efeito de NPC ou combate podem depender das regras de eventos e
  NPCs já implementadas provisoriamente; isolar por tipo.
- Evitar que um tipo não implementado consuma ação de porto ou descarte a carta.

## Critérios de aceite

- `ACAO_PORTO` deixa de ser o único tipo aceito; cada tipo liberado tem teste
  dedicado e mensagem de erro clara para os ainda não implementados.
- Missão sem dados estruturados continua retornando `EFEITO_PLACEHOLDER`.
- `MissaoTest` existente permanece verde.

## Validação e commit local

Após concluir a implementação:

1. Rodar os testes específicos da família:
   `mvn -pl plugin-mermar -Dtest=MissaoTest,CatalogoSessao04Test,PreparacaoTest test`
2. Rodar a suíte do plugin:
   `mvn -pl plugin-mermar test`
   - registrar falhas pré-existentes não relacionadas (por exemplo, divergências
     conhecidas de coordenadas do mapa) sem tentar corrigi-las neste trabalho;
   - não considerar a família concluída se houver falha nova causada pela
     mudança.
3. Revisar `git status` e o diff para garantir que somente os arquivos desta
   família foram adicionados, sem misturar alterações não relacionadas.
4. Com os testes passando, fazer o commit local:
   `git add <arquivos da família>` e
   `git commit -m "feat(plugin-mermar): aplicar efeitos provisórios de missão"`.
