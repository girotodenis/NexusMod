# 07 — Navio

> **Status:** base provisória formalizada. Os 20 itens de `navios.xml` continuam
> `data-placeholder="true"` e sem miniaturas, mas os atributos dos cinco tipos
> são a fonte única aplicável em partida via `Catalogo.navioPorTipo` e
> `NaviosIniciais`. A correspondência individual das 4 cartas por tipo,
> miniaturas e direitos (CM-03/CM-14) seguem pendentes de confirmação.

## Objetivo

Formalizar o uso provisório das 20 embarcações cujos atributos já foram
transcritos, separando o que já está jogável do que ainda depende de
confirmação (miniaturas, correspondência individual das cartas e direitos).

## Estado atual verificado

- `navios.xml`: 5 tipos (`ESCUNA`, `CARAVELA`, `FRAGATA`, `GALEAO`,
  `MAN_O_WAR`) × 4 cartas = 20 itens, todos `data-placeholder="true"`.
- Atributos por tipo já estão transcritos e são carregados: rigidez, carga,
  tripulação, canhões, manobrabilidade.
- `NaviosIniciais.criar` e `Preparacao` usam esses atributos; `CatalogoSessao03Test`
  valida os cinco tipos e a ausência de miniaturas inferidas.
- `TipoModificacao.aplicar` propaga o flag `placeholder` ao gerar novo `Navio`;
  o limite de 5 modificações e `Navio.VALOR_MAXIMO` já são respeitados.
- Não há bloqueio de partida por `navio.placeholder()`; a pendência é de
  confirmação/miniaturas e da relação individual das 4 cartas por tipo.
- `Navio.atributosProvisoriosAplicaveis()` declara o contrato de que atributos
  completos (1..`VALOR_MAXIMO`) são provisórios, porém aplicáveis.
- `Catalogo.carregarNavios` recusa item explícito com tipo desconhecido ou
  atributo incompleto, e `NaviosIniciais.criarDoTipo(..., Catalogo)` deriva os
  navios do modelo catalogado preservando `placeholder` e `miniaturas`.

## Decisões provisórias aplicadas

- **Contrato de atributos:** `Navio.atributosProvisoriosAplicaveis()` exige
  tipo conhecido e os cinco atributos entre 1 e `VALOR_MAXIMO`; o selo
  `placeholder` não muda. `Catalogo` valida os itens explícitos no carregamento
  e `NaviosIniciais` revalida o modelo antes de criar a embarcação.
- **Fonte única:** preparação, compra no estaleiro, captura e sucessão derivam
  dos atributos de `Catalogo.navioPorTipo`; o fallback fixo de `NaviosIniciais`
  continua apenas para NPCs/testes sem catálogo e é verificado contra os cinco
  tipos de `navios.md`.
- **Operações:** compra, captura e sucessão preservam `placeholder` e
  `miniaturas` (nulas) do modelo; `TipoModificacao.aplicar` incrementa apenas o
  atributo da ficha, satura em `VALOR_MAXIMO` e preserva id, tipo, flags e
  miniaturas. `MAN_O_WAR` continua não comprável no estaleiro e pode ser obtido
  por captura de NPC naval.
- **UI:** os cartões de **Barcos** mantêm o selo PROVISÓRIO e exibem miniaturas
  como “não informadas”; a tela Jogo mostra os cinco atributos do navio atual
  sem exibir miniaturas.
- **Testes:** `NaviosIniciaisTest` cobre os cinco tipos, locais de impacto,
  escolha inicial e validação do catálogo; `EstaleiroTest` cobre a tabela 8.4
  com saturação e preservação de flags; `SaqueSucessaoTest` cobre captura
  (inclusive `MAN_O_WAR`) e sucessão; `CartasCatalogoPanelTest` e
  `AcoesPanelTest` cobrem a UI.

## Escopo

- Documentar e testar que os atributos provisórios são a fonte única dos
  cálculos de partida.
- Revisar todos os pontos que criam/substituem navios para não perder
  modificações, tripulação atual ou flags.
- Manter miniaturas ausentes (`null`) até existir dado confirmado.

## Fora do escopo

- Inventar miniaturas ou distinguir individualmente as 4 cartas do mesmo tipo
  sem confirmação.
- Alterar valores de atributos já transcritos.
- Criar novas regras de construção/compra de navio além do já implementado em
  `EstaleiroTest`/`CombateNavalTest`.

## Plano de implementação

1. **Inventário de pontos de uso**
   - Mapear `Catalogo.navioPorTipo`, `NaviosIniciais`, `Preparacao`,
     `Partida` (compra, captura, troca, sucessão, modificação) e
     `TipoModificacao`.
   - Garantir que todos usem `Navio` do catálogo ou derivem dele, sem números
     mágicos.

2. **Prontidão provisória**
   - Adicionar/registrar um helper de leitura explícita (ou comentário de
     contrato em `Navio`) indicando que os atributos são provisórios, mas
     aplicáveis; não é necessário alterar o selo `placeholder`.
   - Validar em `Catalogo` que todo tipo possui atributos completos e dentro
     dos limites atuais (`VALOR_MAXIMO`), mantendo os placeholders visuais.

3. **Integridade em operações**
   - Testar `TipoModificacao.aplicar` para os quatro tipos que incrementam
     atributos, com saturação em `VALOR_MAXIMO` e preservação de `placeholder`
     e `miniaturas`.
   - Testar compra/captura/troca/substituição de navio preservando o estado
     esperado de tripulação/carga quando aplicável.
   - Garantir que navios `MAN_O_WAR` continuem não compráveis e possam ser
     obtidos apenas pelas regras existentes (guerra/captura).

4. **UI**
   - Manter o selo provisório nos cartões de **Barcos** e não exibir
     miniaturas como se existissem.
   - Exibir atributos do tipo atual na tela de jogo/painéis sem alterar textos.

5. **Testes**
   - `CatalogoSessao03Test`, `EstaleiroTest`, `CombateNavalTest`,
     `Captura`/`SaqueSucessaoTest` e `PreparacaoTest`.
   - Caso novo: `NaviosIniciais` para todos os cinco tipos e
     `TipoModificacao` respeitando `VALOR_MAXIMO`.

## Riscos e pendências

- Se a correspondência individual das 20 cartas for confirmada, pode ser
  necessário distinguir cartas do mesmo tipo; hoje elas compartilham atributos.
- Miniaturas continuam nulas por ausência de confirmação — não inferir pela
  quantidade de cartas.

## Critérios de aceite

- Atributos provisórios aparecem em todas as operações de partida sem números
  fixos duplicados.
- `placeholder` do navio é preservado em derivados e refletido na UI.
- Nenhuma regressão em compra, captura, sucessão ou modificações.

## Validação e commit local

Após concluir a implementação:

1. Rodar os testes específicos da família:
   `mvn -pl plugin-mermar -Dtest=CatalogoSessao03Test,EstaleiroTest,CombateNavalTest,SaqueSucessaoTest test`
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
   `git commit -m "chore(plugin-mermar): formalizar uso provisório dos navios"`.

> **Registro da execução:** os testes da família e `NaviosIniciaisTest`,
> `CartasCatalogoPanelTest` e `AcoesPanelTest` passaram. Na suíte completa
> (`447` testes), restaram somente as 2 falhas pré-existentes não relacionadas
> de coordenadas do mapa
> (`CatalogoMetadadosTest.carregaMapaConferidoDaFonteEstruturadaCom17ZonasESimetriaValida`
> e `TabuleiroTest.mapaDeProducaoMontaTopologiaOficialComNomesEVizinhosDaPlanilha`,
> esperado 408 vs 370).
