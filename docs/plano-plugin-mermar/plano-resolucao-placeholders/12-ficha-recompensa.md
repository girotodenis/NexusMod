# 12 — Ficha de recompensa

> **Status:** base provisória implementada. As 20 fichas de `fichas.xml`
> continuam `data-placeholder="true"`, com estrutura provisória derivada das
> regras (4 nações × 5 posições `TRILHA-1..5`, valor 5 ouros por nível) e
> `confirmacao-pendente="trilhas,valores,posicoes,fonte"`; a trilha é liberada
> por dados mínimos (`nacionalidade`, `posicao`, `valor`) e mantém o selo
> provisório nos cartões.

## Objetivo

Transcrever as 20 fichas da trilha de recompensa e substituir o aviso de
placeholder da trilha por dados estruturados utilizáveis, mantendo a mecânica
de recompensa já implementada.

## Estado atual verificado

- `fichas.xml`: família `RECOMPENSA` com `quantidade-oficial="20"`, mas apenas
  1 item placeholder genérico (`FICHA-RECOMPENSA-PLACEHOLDER-01`), sem
  nacionalidade, valor ou posição.
- `Tabuleiro` carrega `fichasRecompensa` e marca
  `trilhaRecompensasPlaceholder = true` quando a lista está vazia ou alguma
  ficha é placeholder/sem valor/posição; a visão pública expõe
  `trilhaRecompensas`, `fichasOficiais` e `aviso` de pendência.
- A mecânica de níveis de recompensa (0..5) já está implementada em
  `Partida`/`Tabuleiro`: `definirRecompensa`, `adicionarRecompensa`,
  `removerRecompensa`, `recompensa`, `pagamento de perdão`, efeitos de eventos
  e de portos proibidos.
- Testes de referência: `RecompensaPremioTest`, `CatalogoSessao05Test`,
  `TabuleiroTest`, `MovimentoTest`, `EventoNpcTest`/`Gloria`.

## Escopo

- Transcrever a estrutura das 20 fichas (valores/níveis, nacionalidade, posição
  na trilha, descrição provisória e pendências).
- Fazer `Tabuleiro` consumir os dados estruturados sem exibir aviso de
  placeholder para fichas com dados completos.
- Manter o selo provisório no catálogo e nos cartões.

## Fora do escopo

- Alterar as regras de ganho/perda de recompensa ou limite 0..5 já
  implementado.
- Inventar valores/posições oficiais sem fonte transcrita.
- Redefinir o comportamento de portos proibidos/perdão sem decisão de regra.

## Plano de implementação

1. **Transcrição estruturada**
   - Traduzir a fonte provisória para os 20 itens em `fichas.xml` com
     `data-placeholder="true"`, `descricao`, `nacionalidade`, `posicao`,
     `valor` e `confirmacao-pendente` quando houver ambiguidade.
   - Garantir que os 20 ids sejam estáveis e que a quantidade por nação/posição
     esteja documentada no catálogo.

2. **Prontidão provisória**
   - Definir em `Ficha`/`Catalogo` a condição de ficha de recompensa aplicável
     (`valor != null`, `posicao` não vazia, nacionalidade conhecida quando
     exigida).
   - Em `Tabuleiro`, calcular `trilhaRecompensasPlaceholder` pela verificação de
     dados mínimos por ficha, não apenas pelo flag do catálogo; expor o motivo
     de pendência quando faltar metadado.
   - Em `CatálogoSessao05Test`, atualizar as asserções para o novo critério,
     mantendo o selo provisório.

3. **Integração com trilha**
   - Verificar `trilhaRecompensasJson`/`recompensas` para exibir valores e
     posições estruturados e manter a API pública da visão estável.
   - Confirmar que `Partida` continua usando os níveis 0..5 e que a ficha é
     apenas a representação da trilha, sem duplicar estado em jogo.

4. **UI e testes**
   - Painel/mesa deve mostrar a trilha estruturada sem o aviso de placeholder
     quando os dados estiverem completos; caso contrário manter aviso claro.
   - `RecompensaPremioTest`: níveis de recompensa e ganho/perda.
   - Novo teste de catálogo: 20 fichas com dados mínimos e selo provisório.
   - `TabuleiroTest`: `trilhaRecompensasPlaceholder` falso/verdadeiro conforme
     dados; visão pública com `trilhaRecompensas` consistente.

## Riscos e pendências

- A relação entre ficha de recompensa, trilha por nação e fichas de bônus de
  prêmio pode ter regras específicas na fonte; registrar no catálogo antes de
  alterar `Tabuleiro`.
- Não confundir a trilha de recompensa (por jogador/nação) com a reserva de
  fichas de recompensa do tabuleiro.

## Critérios de aceite

- 20 fichas de recompensa existem estruturadas no catálogo, ainda provisórias.
- `Tabuleiro` deixa de marcar a trilha como placeholder quando todas as fichas
  tiverem dados mínimos.
- Testes de recompensa, perdão e portos proibidos permanecem verdes.

## Validação e commit local

Após concluir a implementação:

1. Rodar os testes específicos da família:
   `mvn -pl plugin-mermar -Dtest=RecompensaPremioTest,CatalogoSessao05Test,TabuleiroTest,MovimentoTest,EventoNpcTest test`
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
   `git commit -m "feat(plugin-mermar): estruturar fichas de recompensa provisórias"`.

> **Registro da execução:** `fichas.xml` passou a ter as 20 fichas
> `FICHA-RECOMPENSA-01..20`, ainda `data-placeholder="true"`, com descrição
> provisória, `<nacionalidade>`, `<posicao>TRILHA-1..5</posicao>`,
> `<valor>5</valor>` e
> `<meta nome="confirmacao-pendente" valor="trilhas,valores,posicoes,fonte"/>`;
> a estrutura assume 5 posições por nação (regra 11.1) e 5 ouros por nível
> (regra 11.3), sem afirmar conferência oficial. O helper `FichaRecompensa`
> centraliza nacionalidade (lida de `<nacionalidade>` ou metadado `nacao`),
> dados mínimos e pendências; o `Catalogo` recusa `nacao` inválida ou divergente.
> `Tabuleiro.trilhaRecompensasPlaceholder` passou a depender apenas dos dados
> mínimos por ficha, expondo `motivoPlaceholder` (fichas/campos faltantes)
> quando pendente e `fichas` com nacionalidade/posição/valor quando completa,
> mantendo `placeholder=true` em cada cartão. `InformacoesPanel` mostra a trilha
> estruturada ou o motivo de pendência. `RecompensaPremioTest`,
> `EventoNpcTest`, `MovimentoTest` e a mecânica de níveis 0..5 permanecem
> inalterados. Testes da família (`RecompensaPremioTest`,
> `CatalogoSessao05Test`, `TabuleiroTest`, `MovimentoTest`, `EventoNpcTest`)
> rodaram 68 testes com apenas a falha pré-existente de coordenadas do mapa em
> `TabuleiroTest`; a suíte do plugin rodou 471 testes com as 2 falhas
> pré-existentes de coordenadas (`CatalogoMetadadosTest`/`TabuleiroTest`). Fica
> registrada como pendência a conferência oficial de nacionalidade, posições e
> valores individuais das 20 fichas (CM-13) e a relação com fichas de bônus de
> prêmio.
