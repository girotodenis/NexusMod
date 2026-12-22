# 09 — Arma especial

> **Status:** base provisória catalogada. As 12 cartas de `cartas.xml` estão
> estruturadas como placeholders (quatro cópias de cada um dos 3 tipos de
> §13.3), com tipo em `arma-tipo`/`efeito`, parâmetros e pendências individuais;
> a compra provisória está liberada para cartas classificadas e continua
> bloqueada para carta sem classificação (`ARMA_INVALIDA`). Os três tipos já
> têm uso provisório em combate (ganchos, correntes e estilhaços).

## Objetivo

Transcrever e estruturar as 12 cartas de arma especial e habilitar compra,
venda e uso em combate conforme os três tipos já modelados.

## Estado atual verificado

- `cartas.xml`: família `ARMA_ESPECIAL` com `quantidade-oficial="12"`, mas
  apenas 1 item placeholder genérico
  (`CARTA-ARMA_ESPECIAL-PLACEHOLDER-01`), sem detalhes nem tipo.
- `ArmasEspeciais.Tipo` já modela:
  - `GANCHOS`: repetir dados após disputa de abordagem;
  - `TIROS_DE_CORRENTE`: redirecionar sucessos para mastros;
  - `TIROS_DE_ESTILHACOS`: redirecionar sucessos para tripulação.
- `ArmasEspeciais.classificar` tenta `tipoArma`, `efeito`, id e texto;
  `ArmasEspeciais.repetirDados/repetirTodos` já existem.
- `Partida.executarArmaEspecial` já trata compra (custo 3, uma por tipo),
  venda (1 ouro), retirada/devolução ao baralho e validação de duplicidade.
- O combate consulta `preparacao.catalogo().cartas(TipoCarta.ARMA_ESPECIAL)` para
  classificar armas; com o placeholder genérico não há tipo confirmado.
- Testes de referência: `EstaleiroTest`, `CombateNavalTest`,
  `CombateRegrasTest`, `CatalogoSessao03Test`.

## Escopo

- Transcrever/normalizar as 12 cartas (provavelmente 4 por tipo, a confirmar)
  com `id`, `nome`, `texto` provisório, `tipo-arma`/`efeito` e pendências.
- Permitir compra/venda de cartas oficiais provisórias com tipo classificado.
- Integrar o uso de cada tipo aos pontos de combate já existentes, aplicando
  apenas o efeito estruturado.

## Fora do escopo

- Inventar distribuição entre os 3 tipos ou efeitos não descritos.
- Alterar custos (3/1 ouro) ou limite de uma arma por tipo já implementados.
- Criar novos tipos de arma além dos três modelados.

## Plano de implementação

1. **Transcrição estruturada**
   - Preencher os 12 itens no catálogo com `data-placeholder="true"` e
     `<detalhes placeholder="true" tipo-arma="GANCHOS|TIROS_CORRENTE|TIROS_ESTILHACOS" efeito="..." efeito-confirmado="false">`.
   - Manter `confirmacao-pendente` para distribuição/detalhes duvidosos.
   - Garantir que `Catalogo` carregue `tipoArma` e parâmetros de efeito.

2. **Classificação e prontidão**
   - Ajustar `ArmasEspeciais.classificar` para priorizar o metadado estruturado
     (`tipoArma`/`efeito`) e usar id/texto apenas como fallback legado de
     fixtures.
   - Adicionar verificação de prontidão provisória para arma com tipo
     classificado; manter `ARMA_INVALIDA`/bloqueio quando não houver dados.

3. **Compra, venda e estado**
   - Em `executarArmaEspecial`, aceitar cartas provisórias classificadas;
     manter validação de uma arma por tipo, custo, saldo e devolução ao
     baralho.
   - Revisar `Partida` para que captura/saque de navio e transferência de armas
     preservem o tipo/instância corretamente.

4. **Uso em combate**
   - `GANCHOS`: conectar `repetirDados/repetirTodos` à decisão de repetição
     após a disputa de abordagem, respeitando número de dados e consumo.
   - `TIROS_DE_CORRENTE` / `TIROS_DE_ESTILHACOS`: usar
     `localRedirecionado()` nos passos de localização/impacto já existentes,
     sem duplicar rolagens.
   - Registrar no histórico/resultado de combate qual arma foi usada.

5. **UI e testes**
   - Catálogo de **Barcos**/estaleiro exibe tipo e selo provisório sem afirmar
     distribuição não transcrita.
   - Testes: catálogo com 12 armas estruturadas; compra/venda de arma oficial
     provisória; uso de cada tipo em combate; bloqueio para carta sem tipo.

## Riscos e pendências

- Combate naval/tripulação tem etapas e decisões pendentes; o uso da arma deve
  respeitar as janelas existentes e não consumir efeito fora delas.
- A distribuição 4/4/4 é hipótese de transcrição e precisa ser confirmada
  antes de afirmar quantidade por tipo.

## Critérios de aceite

- 12 armas existem no catálogo com tipo/dados provisórios e pendências
  registradas.
- Compra/venda/uso funcionam nos testes determinísticos.
- Arma sem classificação continua rejeitada com código explícito.

## Validação e commit local

Após concluir a implementação:

1. Rodar os testes específicos da família:
   `mvn -pl plugin-mermar -Dtest=EstaleiroTest,CombateNavalTest,CombateRegrasTest,CatalogoSessao03Test test`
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
   `git commit -m "feat(plugin-mermar): estruturar e aplicar armas especiais provisórias"`.

> **Registro da execução:** as 12 cartas (`CARTA-ARMA_ESPECIAL-01..12`) foram
> transcritas provisoriamente com quatro cópias hipotéticas de cada tipo
> (`GANCHOS`, `TIROS_DE_CORRENTE`, `TIROS_DE_ESTILHACOS`), `arma-tipo`/`efeito`,
> parâmetros (`gatilho`, `acao`, `local-impacto`, `copia`) e
> `confirmacao-pendente` registrando a distribuição a confirmar. O atributo
> estruturado continua `arma-tipo` (convenção já lida pelo `Catalogo` e usada
> nas fixtures). `ArmasEspeciais.classificarEstruturado/possuiDadosProvisorios`
> classificam sem inferir por id/texto; id/texto permanecem apenas como
> fallback legado. A compra (`executarArmaEspecial`) aceita arma oficial
> provisória classificada, mantém custo 3/1, limite de uma por tipo e
> retirada/devolução ao baralho, e recusa carta sem classificação com
> `ARMA_INVALIDA`. Em combate, ganchos registram o id da arma no evento
> `COMBATE_GANCHOS`, e correntes/estilhaços continuam direcionando a
> mastros/tripulação com a exceção de local destruído (incluindo classificação
> pelo catálogo sem palavra-chave no id). A UI do estaleiro e o catálogo exibem
> tipo, efeito e selo `PROVISÓRIO`, sem afirmar distribuição não confirmada.
> Testes da família (`CatalogoTest`, `EstaleiroTest`, `CombateNavalTest`,
> `CombateRegrasTest`, `CatalogoSessao03Test`, `CartasCatalogoPanelTest`,
> `AcoesPanelTest`, `RastreioMercanteTest`, `SaqueSucessaoTest`) passaram; a
> suíte do plugin rodou 460 testes com apenas as 2 falhas pré-existentes de
> coordenadas do mapa (`CatalogoMetadadosTest`/`TabuleiroTest`) registradas nos
> planos anteriores.
