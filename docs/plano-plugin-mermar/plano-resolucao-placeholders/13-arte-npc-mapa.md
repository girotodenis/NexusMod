# 13 — Arte dos NPCs na visualização do mapa

> **Status:** base implementada. A folha `arte_npc.jpeg` foi empacotada em
> `plugin-mermar/src/main/resources/mermar/arte/` e é recortada em runtime por
> célula (nação naval ou pirata × embarcação); os NPCs aparecem no mapa, no
> menu da zona e no detalhe, com fallback para o sprite de embarcação quando a
> combinação não é mapeável. A arte permanece provisória e depende de
> confirmação de direitos de distribuição.

## Objetivo

Usar a folha de arte
[`docs/plano-plugin-mermar/arte/arte_npc.jpeg`](../arte/arte_npc.jpeg)
(864×1152, JPEG) para representar visualmente os navios/capitães NPC no
tabuleiro e nos pontos que hoje exibem NPC usando o sprite genérico de
embarcação.

## Estado atual verificado

- A arte existe em `docs/plano-plugin-mermar/arte/arte_npc.jpeg`, mas **não**
  está empacotada em `plugin-mermar/src/main/resources/mermar/arte/`.
- A imagem contém uma folha 2 colunas × 3 linhas:
  - linha 1: naval Espanha (esquerda) e naval Inglaterra (direita);
  - linha 2: naval França (esquerda) e naval Holanda (direita);
  - linha 3: pirata escuna/chalupa (esquerda) e pirata fragata (direita).
  - Também há título, brasões, legendas e selos que não devem entrar no sprite
    recortado.
- `ArtesMermar` já tem o padrão de carregar folhas de arte, recortar por
  grade/máscara e cachear (`capitaes.jpeg`, `barcos.jpeg`, `carga.jpeg`), mas
  não possui constante, cache nem método para `arte_npc.jpeg`.
- `TabuleiroPanel` hoje atualiza e desenha apenas `naviosRender` (navios dos
  jogadores); **não lê nem desenha `npcs`** no mapa. O jogador só vê NPCs ao
  abrir o menu flutuante da zona.
- `ItensZona.coletarNpcs` já expõe os NPCs da zona com `categoria`, `nacao`,
  `embarcacao` e `embarcacaoRotulo`; `MenuZonaFlutuante` e `DetalheItemZona`
  usam `ArtesMermar.navio(...)` para desenhar/informar o NPC, ou seja, um sprite
  genérico de jogador, não a arte específica de NPC.
- A visão pública contém `npcs` com: `id`, `capitao`, `categoria`, `nacao`,
  `embarcacao`, `embarcacaoRotulo`, `zona`, perícias, danos e `placeholder`.
- Testes de referência: `ArtesMermarTest`, `TabuleiroPanelVisaoTest`,
  `TabuleiroPanelTest`, `MenuZonaFlutuanteTest`, `DetalheItemZona`/modal.

## Escopo

- Empacotar a arte no plugin e recortar sprites por categoria/nacionalidade.
- Renderizar os NPCs no `TabuleiroPanel` na zona indicada pelo estado público.
- Reutilizar o sprite NPC no menu da zona e no detalhe do item, mantendo o
  fallback atual quando a arte estiver ausente ou o NPC não for mapeável.
- Preservar a interação atual: clicar na zona continua abrindo o menu flutuante
  com os itens/NPCs; um clique no NPC deve abrir/continuar abrindo o mesmo
  contexto de zona sem quebrar o menu de ações do jogador.

## Fora do escopo

- Alterar as regras de movimentação, rastreio ou combate de NPCs.
- Redesenhar a arte ou remover texto/brasão da folha original por edição
  manual; o recorte deve ser feito em runtime.
- Usar a arte em cartas de evento/NPC (essas continuam usando
  `cartas_evento.jpeg`/arte da carta).
- Confirmar direitos de distribuição; manter o registro de pendência já
  existente no relatório de conteúdo.

## Plano de implementação

1. **Empacotamento do recurso**
   - Copiar `docs/plano-plugin-mermar/arte/arte_npc.jpeg` para
     `plugin-mermar/src/main/resources/mermar/arte/arte_npc.jpeg` (ou nome
     acordado seguindo o padrão `mermar/arte/*.jpeg`).
   - Adicionar `RECURSO_NPCS = "mermar/arte/arte_npc.jpeg"` em `ArtesMermar`.
   - Confirmar que o `pom.xml` do plugin inclui o recurso no JAR e que o
     carregamento via `getResourceAsStream` funciona em runtime e em testes
     headless.

2. **Recorte e cache em `ArtesMermar`**
   - Adicionar `folhaNpcs`, `folhaNpcsCarregada` e
     `CACHE_SPRITES_NPC`.
   - Definir tabela de células/coordenadas após calibração visual da folha
     (2×3), recortando apenas o navio com transparência/máscara de fundo
     semelhante a `recortarNavio`, tomando cuidado com o fundo de pergaminho
     claro e os textos/legendas.
   - Criar API `spriteNpc(String categoria, String nacao, String embarcacao)`
     com mapeamento:
     - `NAVAL` + `ESPANHA` → linha 0, coluna 0;
     - `NAVAL` + `INGLATERRA` → linha 0, coluna 1;
     - `NAVAL` + `FRANCA` → linha 1, coluna 0;
     - `NAVAL` + `HOLANDA` → linha 1, coluna 1;
     - `PIRATA` + `ESCUNA`/`CHALUPA` → linha 2, coluna 0;
     - `PIRATA` + `FRAGATA` → linha 2, coluna 1;
     - desconhecido/não mapeado → `null` para o chamador usar fallback.
   - Manter normalização de acentos/maiúsculas e considerar aliases de rótulo
     (`Galeão`/`GALEAO`, `Chalupa` etc.) apenas quando fizer sentido.
   - Como `arte_npc.jpeg` tem fundo de papel e selos, validar por teste que o
     recorte resultante tem cantos transparentes/alpha e área opaca suficiente,
     sem incluir o título/legendas.

3. **Modelo de renderização no mapa (`TabuleiroPanel`)**
   - Adicionar `List<NpcRender> npcsRender`, com campos mínimos: `id`,
     `capitao`, `categoria`, `nacao`, `embarcacao`, `embarcacaoRotulo`, `zona`,
     `placeholder`, `danos` (opcional para destaque).
   - Em `atualizarVisaoPublica`, ler `visaoPublica.getArray("npcs")` (com
     fallback `mesa` como é feito para navios), preencher `npcsRender` e
     limpar em `limparVisao`/`inicializarMapaPadrao`.
   - Expor `npcsRenderizados()` para testes, seguindo o padrão de
     `naviosRenderizados()`.
   - Calcular a posição do NPC usando o centro da zona (`posicaoZona`) e, se
     houver mais de um NPC na mesma zona, distribuir em anel/offsets
     determinísticos para evitar sobreposição com navios, portos e placas de
     zona.
   - Em `paintComponent`, desenhar NPCs depois da camada estática do mapa e
     antes dos navios/menus (ou ordem que preserve leitura), com escala
     proporcional à base do tabuleiro. Exibir um rótulo curto (capitão ou
     embarcação) com sombra/placa, sem poluir o mapa em zoom reduzido.
   - Fallback: `spriteNpc` nulo → `ArtesMermar.navio(0, embarcacao)`; se ainda
     nulo, usar o desenho vetorial de embarcação já existente.
   - Ajustar hit-testing: NPC sob o mouse pode abrir o menu da zona (ou ser
     ignorado no clique de navio próprio); não pode bloquear o clique do navio
     do jogador nem o menu de ações.

4. **Reutilização no menu da zona e no detalhe**
   - Em `MenuZonaFlutuante.desenharEmbarcacao`, quando `item.tipo() == NPC`,
     tentar `ArtesMermar.spriteNpc(...)` antes de `ArtesMermar.navio(...)`.
   - Em `DetalheItemZona.npc`, usar `spriteNpc` para a imagem/registro do NPC;
     manter `placeholder` e demais linhas de conferência.
   - Garantir que o menu continue carregando/atualizando os itens da zona sem
     mudança de contrato com `ItensZona`.

5. **Testes e documentação**
   - `ArtesMermarTest`: carregar folha NPC, verificar sprites para as 4 nações
     navais e os 2 piratas, distinguir imagens, validar fallback/`null` para
     combinações desconhecidas.
   - `TabuleiroPanelVisaoTest`/`TabuleiroPanelTest`: atualizar visão com dois
     NPCs (zonas diferentes e mesma zona), verificar `npcsRenderizados()`,
     posições dentro dos limites e repaint sem exceção; verificar fallback sem
     arte.
   - `MenuZonaFlutuanteTest`/`DetalheItemZona`: NPCs continuam listados e
     clicáveis; detalhe mostra a arte NPC quando disponível.
   - Atualizar `plugin-mermar/README.md` (seção de arte/catálogo) com a nova
     folha e o comportamento de fallback; registrar que a arte é provisória se
     aplicável.

## Riscos e pendências

- **Qualidade do recorte:** a folha tem fundo de pergaminho e elementos
  decorativos (brasões, selos, legendas); calibrar coordenadas/máscara e
  validar visualmente para não recortar texto junto ao navio.
- **Direitos/uso:** a arte está no repositório de documentação como referência
  provisória; antes de distribuir o plugin, confirmar autorização conforme o
  relatório de pendências de conteúdo.
- **Sobreposição:** zonas com vários NPCs/navios/portos precisam de disposição
  estável; reutilizar/ajustar o cálculo de distribuição de navios para não
  esconder componentes do mapa.
- **Mapeamento:** se houver NPCs navais de nação `DESCONHECIDA` ou embarcações
  não mapeadas, manter fallback visual e não inventar uma célula da folha.

## Critérios de aceite

- A folha `arte_npc.jpeg` está empacotada no plugin e carregada por
  `ArtesMermar`.
- NPCs navais das quatro nações e piratas escuna/fragata usam sprites distintos
  e corretos da folha no mapa, no menu da zona e no detalhe.
- `TabuleiroPanel` exibe NPCs a partir de `visaoPublica.npcs` na zona indicada,
  sem sobrepor menus nem quebrar o clique do jogador.
- Sem a arte ou com combinação desconhecida, o fallback atual é usado sem
  lançar exceção.
- Testes de arte, tabuleiro, menu de zona e detalhe cobrem os casos acima.

## Validação e commit local

Após concluir a implementação:

1. Rodar os testes específicos da família:
   `mvn -pl plugin-mermar -Dtest=ArtesMermarTest,TabuleiroPanelVisaoTest,TabuleiroPanelTest,MenuZonaFlutuanteTest test`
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
   `git commit -m "feat(plugin-mermar): exibir arte dos NPCs no mapa"`.

> **Registro da execução:** a folha `arte_npc.jpeg` (864×1152, 2×3) foi copiada
> para `plugin-mermar/src/main/resources/mermar/arte/arte_npc.jpeg` e carregada
> por `ArtesMermar` (`spriteNpc(categoria, nacao, embarcacao)` e
> `posicaoSpriteNpc`), com seis células calibradas manualmente para excluir
> títulos, legendas e selos; o recorte usa máscara de tinta, fechamento por
> dilatação e flood fill do fundo a partir da borda, mantendo apenas o maior
> componente e bandeiras/pedaços próximos (componentes ≥ 300 px a até 10 px).
> Combinações não mapeadas retornam `null` e os chamadores usam o fallback de
> `ArtesMermar.navio(0, embarcacao)` ou o desenho vetorial. `TabuleiroPanel`
> passou a ler `npcs` da visão pública (com fallback `tabuleiro`), expor
> `npcsRenderizados()` e desenhar os NPCs na zona com distribuição em anel para
> vários NPCs, rótulo curto (oculto em base < 480 px) e hit-testing que abre o
> menu da zona sem anteceder o clique no navio do jogador. `MenuZonaFlutuante`
> (`spriteEmbarcacao`) e `DetalheItemZona.npc` usam `spriteNpc` antes do
> fallback. Testes adicionados em `ArtesMermarTest`, `TabuleiroPanelVisaoTest` e
> `MenuZonaFlutuanteTest`; a família rodou 4 classes com sucesso e a suíte do
> plugin rodou 476 testes com apenas as 2 falhas pré-existentes de coordenadas
> do mapa (`CatalogoMetadadosTest` e `TabuleiroTest`). Fica registrada a
> pendência de direitos de distribuição da arte provisória (CM-14).
