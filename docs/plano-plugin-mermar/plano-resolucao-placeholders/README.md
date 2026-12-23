# Plano de resolução de conteúdo placeholder

> **Status:** planejamento e implementação incremental por família. Bases
> provisórias já implementadas em Eventos/NPCs, Carga, Missão, Rumor, Glória,
> Capitão, Navio, Modificação, Arma especial, Ficha de demanda, Ficha de
> mercador, Ficha de recompensa e arte dos NPCs no mapa (tipos liberados
> descritos no plano); as demais famílias seguem planejadas.
>
> **Relacionado:** [plano de pendências](../plano-implementacao-pendencias/README.md)
> · [relatório de pendências de conteúdo](../relatorio-pendencias-conteudo.md)

## Objetivo

Planejar, família por família, como transformar o conteúdo transcrito e ainda
marcado como placeholder em regras jogáveis, preservando:

1. o selo **PROVISÓRIO** e os textos/pendências de conferência;
2. o princípio de não inventar valores ou efeitos sem metadado estruturado;
3. o isolamento entre regra de catálogo e aplicação provisória em partida;
4. o feedback explícito ao jogador quando algo continuar bloqueado.

## Princípios comuns

- Um item continua `placeholder` no catálogo (propriedade de conferência), mas
  pode ter **efeito provisório aplicável** quando possui dados estruturados
  suficientes (código de efeito, parâmetros, local, valores, etc.).
- Itens sem dados estruturados (apenas descrição genérica de placeholder)
  continuam bloqueados até a transcrição.
- Toda aplicação provisória deve ser registrada no estado autorizado (visão
  pública/privada ou evento de histórico) para permitir auditors e testes.
- Regras de estado que continuam pendentes (ex.: duração de efeito, escolha de
  alvo ambíguo) devem ser documentadas no plano da família antes de liberar a
  automação.

## Situação das famílias

| Arquivo | Família | Qtd. oficial | Dados estruturados | Status do plano |
|---|---|---:|---|---|
| [01-eventos-npcs.md](01-eventos-npcs.md) | Eventos/NPCs | 34 | Sim | Base provisória já implementada |
| [02-carga.md](02-carga.md) | Carga | 64 | Sim (saque, fuga, impactos) | Base provisória implementada |
| [03-missao.md](03-missao.md) | Missão | 25 | Parcial/estruturado | Base provisória implementada |
| [04-rumor.md](04-rumor.md) | Rumor | 25 | Parcial/estruturado | Base provisória implementada |
| [05-gloria.md](05-gloria.md) | Glória | 70 | Sim (efeito, janelas, especialistas) | Base provisória implementada |
| [06-capitao.md](06-capitao.md) | Capitão | 16 | Atributos + habilidade estruturada | Base provisória implementada (9 aplicadas, 7 pendentes) |
| [07-navio.md](07-navio.md) | Navio | 20 | Sim (atributos de tipos) | Base provisória implementada (atributos dos 5 tipos formalizados) |
| [08-modificacao.md](08-modificacao.md) | Modificação | 16 | Sim (8 tipos × 2 cópias) | Base provisória implementada (Casco reforçado/Puas aplicados; giratórios/longo alcance bloqueados) |
| [09-arma-especial.md](09-arma-especial.md) | Arma especial | 12 | Sim (3 tipos × 4 cópias provisórias) | Base provisória implementada (compra/venda e uso em combate) |
| [10-ficha-demanda.md](10-ficha-demanda.md) | Ficha de demanda | 24 | Sim (mercadoria) | Base provisória implementada (24 validadas, distribuição/reposição/comércio/Praga) |
| [11-ficha-mercador.md](11-ficha-mercador.md) | Ficha de mercador | 17 | Sim (revelação provisória pela zona) | Base provisória implementada (17 estruturadas, encontro/ataque pela nacionalidade da zona; zona sem nacionalidade bloqueada) |
| [12-ficha-recompensa.md](12-ficha-recompensa.md) | Ficha de recompensa | 20 | Sim (nacionalidade, posição e valor provisórios) | Base provisória implementada (20 estruturadas; 5 posições por nação, pendências de conferência) |
| [13-arte-npc-mapa.md](13-arte-npc-mapa.md) | Arte dos NPCs no mapa | — | Arte `arte_npc.jpeg` (2×3) | Base implementada (sprites no mapa, menu e detalhe; arte provisória) |

## Ordem recomendada

1. **Carga** (menor esforço; libera ataque mercante).
2. **Missão** e **Rumor** (fluxos já existem; faltam tipos de conclusão, efeitos
   individuais e opções).
3. **Glória** e **Capitaes** (maior volume de efeitos; começar por
   especialistas e cartas com janela/metadados completos).
4. **Navio** e **Ficha de demanda** (revisão de uso provisório e UI).
5. **Modificação**, **Arma especial**, **Ficha de mercador** e **Ficha de
   recompensa** (precisam primeiro de transcrição estruturada).
6. **Arte dos NPCs no mapa** (`13-arte-npc-mapa.md`): pode ser feita em paralelo
   à transcrição, pois depende da visão pública `npcs` já existente.

## Validação e commit local

Ao concluir cada família:

1. rodar os testes específicos indicados no plano da família;
2. rodar `mvn -pl plugin-mermar test` e registrar no relatório qualquer falha
   pré-existente não relacionada;
3. revisar `git status`/diff para não misturar trabalhos de famílias diferentes;
4. com os testes verdes, criar um commit local somente com os arquivos da
   família, usando uma mensagem no padrão
   `feat(plugin-mermar): <resumo da família>` (ou `chore` quando for apenas
   estruturação/documentação de catálogo).

Cada plano individual repete os testes sugeridos e a mensagem de commit
recomendada.

## Convenções de teste

- Testes de domínio devem preferir fixtures determinísticas existentes
  (`FixtureFase*`, `Catalogo.carregar()` e `AleatoriedadeNeutra`/`Fixa`).
- Testes de UI devem verificar que o jogador distingue "provisório aplicado" de
  "bloqueado".
- Antes de concluir uma família, rodar a suíte do `plugin-mermar` e registrar no
  relatório se restam falhas pré-existentes não relacionadas.
