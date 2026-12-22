# 08 — Modificação

> **Status:** base provisória catalogada. As 16 cartas de `cartas.xml` estão
> estruturadas como placeholders (duas cópias de cada um dos 8 tipos da tabela
> 8.4), com tipo em `<modificacao>`, parâmetros e pendências individuais; a
> compra provisória está liberada para cartas classificadas e continua bloqueada
> para carta sem classificação (`MODIFICACAO_PENDENTE`). `CASCO_REFORCADO` e
> `PUAS` têm efeitos condicionais aplicados; `CANHOES_GIRATORIOS` e
> `ARMAS_DE_LONGO_ALCANCE` seguem com efeito de combate bloqueado até a
> confirmação do teste/restrições.

## Objetivo

Sair do placeholder genérico da família `MODIFICACAO` (16 cartas) e permitir
comprar, aplicar e usar modificações de embarcação em jogo sem inventar dados
oficiais.

## Estado atual verificado

- `cartas.xml`: família `MODIFICACAO` com `quantidade-oficial="16"`, mas apenas
  1 item placeholder genérico (`CARTA-MODIFICACAO-PLACEHOLDER-01`) sem
  `<detalhes>`, sem efeito e sem tipo.
- `TipoModificacao` já possui 8 tipos (Dormitórios extras, Velas e amarrações
  avançadas, Casco reforçado, Porão estendido, Puas, Abertura para canhão extra,
  Canhões giratórios, Armas de longo alcance) e aplica incrementos diretos de
  tripulação/manobrabilidade/carga/canhões; `TipoModificacao.aplicar` é
  identidade para modificações de efeito condicional.
- `Tabuleiro` distribui as modificações por porto; `Partida.executarCompraModificacao`
  bloqueia com `MODIFICACAO_PENDENTE` quando `porto.tipoModificacao()` é nulo;
  já impõe custo 3, limite 5, duplicidade e redistribuição ao vender/capturar
  navio.
- `EstaleiroTest.modificacaoSemClassificacaoConfirmadaFicaBloqueadaComoPendente`
  cobre o bloqueio atual.

## Escopo

- Transcrever/estruturar as 16 cartas oficiais de modificação no catálogo
  (id, nome, tipo, quantidade/cópia, parâmetros, texto provisório e pendências).
- Mapear cada carta para `TipoModificacao` e permitir compra provisória quando
  o mapeamento for inequívoco.
- Implementar ou integrar os efeitos condicionais já modelados (casco reforçado,
  puas, canhões giratórios, armas de longo alcance) nos pontos de combate
  existentes.
- Manter o selo `PROVISÓRIO` e as pendências de conferência.

## Fora do escopo

- Inventar o nome/tipo de cartas sem fonte transcrita.
- Alterar custo (3 ouros), limite por embarcação (5) ou regra de redistribuição
  já implementada.
- Criar efeitos não previstos nos metadados.

## Plano de implementação

1. **Transcrição estruturada**
   - A partir da fonte provisória de modificações, preencher os 16 itens em
     `cartas.xml` com `data-placeholder="true"`, `<nome>`, `<texto>` provisório
     e `<detalhes>` contendo pelo menos:
     - `efeito`/`modificacao` (nome do `TipoModificacao` quando inequívoco),
     - parâmetros numéricos (ex.: incremento, custo alternativo, uso),
     - `<meta nome="confirmacao-pendente" .../>` para ambiguidades.
   - Distribuir as 16 cartas pelos tipos respeitando a quantidade oficial e
     registrando cópias do mesmo tipo.

2. **Mapeamento e prontidão**
   - Ajustar `Catalogo`/`Preparacao` para obter `TipoModificacao` do item
     estruturado, sem inferir por id/texto quando ausente.
   - Definir regra de bloqueio: carta sem `TipoModificacao` continua
     `MODIFICACAO_PENDENTE`; carta com tipo e parâmetros aplicáveis pode ser
     comprada provisoriamente.
   - Separar “carta placeholder no catálogo” de “carta sem classificação de
     efeito”.

3. **Efeitos condicionais**
   - Integrar `CASCO_REFORCADO` no momento de absorção de impacto já modelado
     em `Combate`/`Partida` (com reativação por 3 ouros no porto se aplicável).
   - `PUAS`: confirmar o ponto de gatilho após declaração de fuga e reativação
     após combate já existentes.
   - `CANHOES_GIRATORIOS` e `ARMAS_DE_LONGO_ALCANCE`: conectar ao fluxo de
     combate de abordagem/primeira rodada naval, usando parâmetros do catálogo.
   - Manter efeitos condicionais bloqueados se o metadado de regra não estiver
     presente.

4. **UI**
   - Exibir tipo/efeito da modificação no porto quando revelada, com selo
     provisório; não exibir tipo inferido sem classificação.
   - Atualizar o painel de ações quando a modificação alterar estatísticas ou
     estiver pendente.

5. **Testes**
   - Novo teste de catálogo garantindo 16 itens, tipos mapeados, placeholders e
     pendências.
   - Atualizar `EstaleiroTest` para cobrir compra provisória de pelo menos um
     tipo e preservar o teste de bloqueio para carta sem classificação.
   - Testes de combate para os efeitos condicionais implementados.

## Riscos e pendências

- Sem a transcrição, qualquer implementação seria invenção; o primeiro
  entregável é o catálogo estruturado.
- Alguns efeitos têm ativação/consumo por combate e podem exigir estado extra
  em `Combate`; planejar junto com a família Arma especial.

## Critérios de aceite

- As 16 modificações existem estruturadas no catálogo, mantendo o selo
  provisório.
- Compra por porto funciona para cartas com tipo aplicável e continua bloqueada
  para cartas sem classificação.
- Limite, duplicidade, custo e redistribuição permanecem cobertos por testes.

## Validação e commit local

Após concluir a implementação:

1. Rodar os testes específicos da família:
   `mvn -pl plugin-mermar -Dtest=EstaleiroTest,CatalogoTest,TabuleiroTest,CombateRegrasTest test`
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
   `git commit -m "feat(plugin-mermar): estruturar e aplicar modificações provisórias"`.

> **Registro da execução:** as 16 cartas (`CARTA-MODIFICACAO-01..16`) foram
> transcritas provisoriamente com duas cópias por tipo, `<modificacao>`,
> parâmetros numéricos e `confirmacao-pendente`. `Catalogo.cartaModificacao` e
> `parametrosModificacao` expõem a classificação estruturada sem inferência.
> `CASCO_REFORCADO` passou a ser ofertado após a localização do impacto
> (`COMBATE_CASCO`/`absorvido=true`) e reativado no porto por 3 ouros
> (`SERVICO_REATIVAR_CASCO`), preservando o bloqueio quando falta o metadado
> `absorve-impacto` no catálogo. `PUAS` manteve o gatilho após fuga e a
> reativação por combate. `CANHOES_GIRATORIOS` e `ARMAS_DE_LONGO_ALCANCE`
> seguem sem automação por dependerem do teste/restrições individuais
> confirmadas. A UI marca a modificação revelada como `PROVISÓRIO`, mostra
> tipo/efeito/parâmetros no catálogo e não infere tipo sem classificação.
> Testes da família (`CatalogoTest`, `CatalogoMetadadosTest`,
> `EstaleiroTest`, `CombateNavalTest`, `CartasCatalogoPanelTest`,
> `AcoesPanelTest`) passaram, restando apenas as 2 falhas pré-existentes de
> coordenadas do mapa registradas nos planos anteriores.
