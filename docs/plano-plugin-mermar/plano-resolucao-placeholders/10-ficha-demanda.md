# 10 — Ficha de demanda

> **Status:** base provisória implementada. As 24 fichas de `fichas.xml`
> continuam `data-placeholder="true"`, mas cada uma tem mercadoria estruturada
> validada contra as mercadorias classificadas nas cartas de carga; a
> distribuição 24 = 16 portos + 8 reserva, a venda em demanda, a reposição
> pública e o evento Praga são exercitados com essas fichas.

## Objetivo

Formalizar o uso das 24 fichas de demanda provisórias já classificadas por
mercadoria, garantindo distribuição, revelação, venda casada e reposição
consistentes.

## Estado atual verificado

- `fichas.xml`: 24 itens `DEMANDA`, todos `data-placeholder="true"`, cada um com
  `descricao` e `mercadoria` (3 cópias de cada uma das 8 mercadorias).
- `Preparacao` embaralha as 24, distribui 1 por porto (16 portos) e mantém 8 na
  reserva.
- `Tabuleiro` mantém demanda oculta/revelada por porto e expõe `demanda` e
  `placeholder` na visão pública; `substituirDemanda` aceita a próxima ficha da
  reserva para reposição, inclusive entrando revelada.
- O fluxo de venda em demanda em `Partida` já usa a mercadoria da ficha (via
  `Catalogo.mercadoriaDaFicha`) e substitui a ficha após a venda; o
  `DemandasPanel` já exibe o token público.
- Diferentemente de mercador/recompensa, não há bloqueio de efeito por
  `placeholder`: o risco principal é inconsistência de metadados/UI.

## Escopo

- Validar que as 24 fichas têm mercadoria reconhecida e estão alinhadas ao
  catálogo de cargas.
- Confirmar o comportamento provisório em distribuição, revelação, venda,
  reposição e exaustão do baralho.
- Ajustar UI para deixar explícito que a ficha é provisória sem sugerir que o
  valor é oficial.

## Fora do escopo

- Alterar quantidades oficiais (24) ou inventar demanda além das 8 mercadorias
  transcritas.
- Mudar regra de reposição após venda sem decisão de regra documentada.
- Implementar efeitos de evento de Praga (pertencem à família Eventos; apenas
  consumir os ids de demanda já existentes).

## Plano de implementação

1. **Contrato de dados**
   - Adicionar validação de catálogo garantindo que cada `Ficha` de `DEMANDA`
     possui `mercadoria` não vazia e existente entre as mercadorias conhecidas.
   - Documentar em `Ficha`/`Tabuleiro` que `placeholder=true` é estado de
     conferência, enquanto `mercadoria` é dado estruturado aplicável.

2. **Distribuição e reposição**
   - Revisar `Preparacao`/`Tabuleiro` para que toda ficha da reserva tenha
     destino ao substituir demanda e que a contagem 24 = 16 + 8 seja preservada
     em qualquer número de jogadores (o mapa continua com 16 portos).
   - Testar exaustão/reembaralhamento se houver mais de uma venda por porto em
     cenários longos (se a regra atual não reembaralhar demanda, registrar como
     pendência).

3. **Integração com comércio e Praga**
   - Garantir que `venda em demanda` use a mercadoria da ficha e que a ficha
     substituída entre na visão pública já revelada.
   - Garantir que o evento Praga consome/roteia ids de demanda sem depender de
     `placeholder=false`.

4. **UI**
   - `DemandasPanel`: manter token, nome da mercadoria e selo provisório;
     não exibir “oculta” indevidamente quando a regra digital define tokens
     públicos.
   - Atualizar `InformacoesPanel`/visão pública se necessário para refletir
     demanda atual e reserva sem vazar estado privado de outros jogadores.

5. **Testes**
   - `PreparacaoTest`: 24 demandas, distribuição por porto, reserva e
     unicidade dos ids.
   - `ComercioPortoTest`: venda em demanda, troca da ficha e nova venda no mesmo
     turno bloqueada/regrada conforme implementação atual.
   - `CatalogoSessao03Test`/novo teste: todas as 24 fichas com mercadoria
     válida e selo provisório.

## Riscos e pendências

- A classificação de mercadorias foi derivada de imagem/fonte provisória;
  confirmar as 3 cópias por mercadoria antes de considerar o catálogo fechado.
- Interação com evento Praga já usa ids de demanda; ao alterar ids ou reserva,
  revisar `Partida.aplicarPraga`/`portaBloqueadaPorPraga`.

## Critérios de aceite

- As 24 fichas têm mercadoria estruturada válida e continuam `placeholder`.
- Distribuição, venda, reposição e Praga funcionam sem depender de confirmação
  individual.
- Testes de preparação e comércio existentes permanecem verdes.

## Validação e commit local

Após concluir a implementação:

1. Rodar os testes específicos da família:
   `mvn -pl plugin-mermar -Dtest=PreparacaoTest,ComercioPortoTest,CatalogoSessao03Test test`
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
   `git commit -m "chore(plugin-mermar): formalizar fichas de demanda provisórias"`.

> **Registro da execução:** o `Catalogo` passou a validar que toda ficha de
> `DEMANDA` tem `<mercadoria>` preenchida e, quando o catálogo de cargas já
> classificou mercadorias, que ela existe nesse conjunto; fichas sem mercadoria
> ou com mercadoria desconhecida são recusadas no carregamento. `Ficha` e
> `Tabuleiro` documentam que `placeholder=true` é estado de conferência e a
> mercadoria é dado estruturado aplicável. A distribuição preserva 24 fichas
> entre os 16 portos e 8 na reserva para 2–5 jogadores; a reposição pública, a
> venda em demanda (com mercadoria da ficha) e a Praga por id/mercadoria seguem
> funcionando sem depender de `placeholder=false`. A UI do painel de demandas
> mantém o selo provisório e o detalhe de zona informa a conferência pendente;
> a regra digital permanece com tokens públicos. Fixtures de fase que não
> traziam mercadoria nas demandas foram alinhadas ao contrato. Testes da família
> (`PreparacaoTest`, `ComercioPortoTest`, `CatalogoSessao03Test`,
> `DemandasPanelTest`) passaram; a suíte do plugin rodou 463 testes com apenas
> as 2 falhas pré-existentes de coordenadas do mapa
> (`CatalogoMetadadosTest`/`TabuleiroTest`). Fica registrada como pendência
> (DR-04) a ausência de reembaralhamento do descarte de demandas quando a
> reserva esgota.
