# 11 — Ficha de mercador

## Objetivo

Transcrever as 17 fichas de mercador e habilitar o fluxo de encontro/ataque
mercante atualmente bloqueado pela ausência de nacionalidade e dados
estruturados.

## Estado atual verificado

- `fichas.xml`: família `MERCADOR` com `quantidade-oficial="17"`, mas apenas 1
  item placeholder genérico
  (`FICHA-MERCADOR-PLACEHOLDER-01`), sem nacionalidade, efeito, valores ou
  posição.
- `Preparacao` coloca uma ficha por zona (17 zonas, inclusive a zona sem
  porto) e mantém a trilha de mercadores; `Tabuleiro` guarda e repõe fichas
  conforme a regra de 8 fichas na trilha.
- `Partida.iniciarEncontroMercador` bloqueia quando
  `ficha.placeholder() || !ficha.nacionalidadeConhecida()`, retornando
  `fluxoMercadorPendente` e mensagem privada de “conteúdo pendente”; portanto o
  ataque mercante não abre nacionalidade, cargas nem combate.
- `docs/plano-plugin-mermar/plano-jogo/09-mercantes-recompensas.md` (nota Sessão
  05) registra que as 17 fichas seguem sem inventário de nacionalidade,
  efeitos/valores, distribuição e ícones.
- Testes relacionados: `RastreioMercanteTest`, `CatalogoSessao05Test`,
  `PreparacaoTest`, `TabuleiroTest`.

## Escopo

- Transcrever as 17 fichas com id, nacionalidade (ou nacionalidade definida na
  revelação conforme regra), descrição provisória, ícones/valores e pendências.
- Liberar encontro/ataque mercante com dados estruturados mínimos, mantendo o
  selo provisório.
- Integrar com o fluxo de ataque mercante e com as cartas de carga da família
  `CARGA` (plano 02).

## Fora do escopo

- Inventar nacionalidades/valores sem fonte transcrita.
- Alterar a regra de revelação (nacionalidade da ficha versus nacionalidade da
  zona) antes de confirmação no plano de regras.
- Implementar ganhos/glória de mercante além do que já está no fluxo atual.

## Plano de implementação

1. **Transcrição estruturada**
   - Preencher os 17 itens em `fichas.xml` com `data-placeholder="true"` e
     metadados: `nacionalidade` (quando conhecida na ficha), `descricao`,
     possíveis ícones/valores, e `<meta nome="confirmacao-pendente" .../>`.
   - Ajustar `Catalogo.carregarFichas` para ler os novos campos de `MERCADOR`
     sem transformar placeholder em confirmado.

2. **Prontidão provisória**
   - Criar helper `FichaMercador.efeitoProvisorioAplicavel()` (ou método em
     `Ficha`/`Partida`) exigindo dados mínimos para abrir o encontro:
     nacionalidade conhecida e eventual valor/ícone estruturado.
   - Em `Partida.iniciarEncontroMercador`, substituir o bloqueio genérico de
     placeholder por essa verificação; manter `fluxoMercadorPendente` para
     ficha sem dados mínimos.
   - Validar a escolha de nacionalidade (ficha vs. zona) conforme regra atual
     e registrar decisão pendente quando o metadado exigir.

3. **Integração com ataque mercante**
   - Conectar o fluxo liberado ao `exigirCargaAtaqueMercante`/revelação de 3
     cartas do plano 02.
   - Garantir que a ficha encontrada vá para a trilha, que o evento de trilha
     (8 fichas) e a reposição continuem corretos.
   - Expor na visão pública apenas o que a regra permite (ficha virada/oculta x
     revelada), sem vazar segredo de outros jogadores.

4. **UI e testes**
   - Atualizar `DetalheItemZona`/`MenuZonaFlutuante`/`DemandasPanel` para não
     exibir “ataque indisponível” quando a ficha tiver dados provisórios
     aplicáveis.
   - `RastreioMercanteTest`: encontro com ficha oficial provisória, escolha de
     nacionalidade e início do ataque; ficha sem dados continua bloqueada.
   - `CatalogoSessao05Test`/`PreparacaoTest`: 17 fichas, distribuição por zona,
     trilha e reposição.

## Riscos e pendências

- A nacionalidade pode ser revelada apenas no encontro; o modelo atual já tem
  `nacionalidade` na ficha, então verificar se ela deve permanecer oculta até a
  revelação.
- Depende do plano 02 (Carga) para completar o ataque; implementar os dois em
  sequência ou isolar o bloqueio da revelação de cargas.

## Critérios de aceite

- 17 fichas existem estruturadas no catálogo, ainda marcadas provisórias.
- Encontro/ataque mercante abre para ficha com dados provisórios aplicáveis;
  ficha sem dados mantém bloqueio explícito.
- Trilha de mercadores, reposição e distribuição por zona não regridem.

## Validação e commit local

Após concluir a implementação:

1. Rodar os testes específicos da família:
   `mvn -pl plugin-mermar -Dtest=RastreioMercanteTest,CatalogoSessao05Test,PreparacaoTest,TabuleiroTest test`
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
   `git commit -m "feat(plugin-mermar): estruturar fichas de mercador e encontro mercante"`.
