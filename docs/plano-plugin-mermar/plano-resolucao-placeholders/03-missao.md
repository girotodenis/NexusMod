# 03 — Missão

## Objetivo

Permitir reivindicar e concluir as 25 missões do catálogo oficial usando os
metadados transcritos, implementando os tipos de conclusão ainda ausentes.

## Estado atual verificado

- `cartas.xml`: 25 itens `MISSAO`, todos `data-placeholder="true"`.
- Metadados presentes: `efeito` em 25/25, `local` em 25/25,
  `local-conclusao` em 10/25, `pericia` em 18/25, `conclusao` em 25/25,
  `recompensa-ouro` em 14/25; vários com `confirmacao-pendente`.
- `Missao` já modela status, reivindicação, falha por turno, requisito/perícia,
  local de conclusão e recompensa em ouro.
- `Partida.reivindicarMissaoPorto` lança `EFEITO_PLACEHOLDER` se
  `missao.placeholder() || portoReivindicacao().isBlank()`.
- `Partida.concluirMissaoPorto` lança `EFEITO_PLACEHOLDER` se placeholder ou
  sem efeito confirmado; em seguida só aceita
  `TipoConclusaoMissao.ACAO_PORTO` e rejeita variantes com
  `EFEITO_NAO_IMPLEMENTADO`.
- `TipoConclusaoMissao` já lista: `ACAO_PORTO`, `RASTREAR_NO_MAR`,
  `DERROTAR_EMBARCACAO`, `DERROTAR_PIRATA`, `ATAQUE_MERCANTE`,
  `COMBATE_TRIPULACAO`, `VENDA`, `TRANSPORTE_ENTRE_PORTOS`,
  `SEQUENCIA_DE_TESTES`, `CONTAGEM_DE_BONUS`, `PROGRESSO_EM_PORTOS`.
- Testes de referência: `MissaoTest`, `CatalogoSessao04Test`.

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
