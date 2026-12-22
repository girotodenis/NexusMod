# 02 — Carga

> **Status:** base provisória implementada. As 64 cartas continuam
> `data-placeholder="true"` e sem efeito confirmado; o ataque mercante aplica
> os metadados estruturados (saque, fuga e impactos) apenas quando presentes,
> e carta sem metadados continua bloqueada com `EFEITO_PLACEHOLDER`.

## Objetivo

Permitir que as 64 cartas de carga transcritas funcionem integralmente no jogo,
incluindo o fluxo de **ataque mercante**, sem tratar como confirmados os dados
oficiais.

## Estado atual

- `cartas.xml`: família `CARGA` com 64 itens, todos `data-placeholder="true"`,
  sem `efeito` de texto; os dados estruturados estão nos atributos de
  `<detalhes>`: `saque-ouro`, `fuga`, `impacto-casco`, `impacto-mastros`,
  `impacto-tripulacao`, `impacto-canhoes` etc.
- `DetalhesCarta` já carrega `saqueOuro`, `iconeFuga`, `impactos` e metadados;
  `DetalhesCarta.possuiDadosCargaProvisorios()` e
  `Carta.possuiDadosCargaProvisorios()` distinguem carta com dados aplicáveis
  de carta sem metadados (bloqueada).
- Comércio/saque em porto e a maior parte do saque usam os metadados.
- Ataque mercante liberado para cartas com dados provisórios:
  - `Partida.exigirCartaCargaAtaqueConfirmada` aceita carta com saque, fuga ou
    impacto estruturado e mantém `EFEITO_PLACEHOLDER` apenas para carta sem
    dados;
  - `Partida.podeAlterarCargaComNovaCarta` habilita `ADICIONAR`/`TROCAR`
    usando a mesma verificação, inclusive ao comprar a nova carta;
  - `visaoPublicaPara`/`visaoPrivadaPara` expõem `ataqueMercante` com as três
    cartas reveladas (`saqueOuro`, `fuga` e `impactos`), sem expor o restante
    do baralho;
  - o detalhe da resolução informa saque, fuga e impactos aplicados, e o
    `AcoesPanel` mostra os valores das cartas nas opções de operação.
- O catálogo mantém `data-placeholder="true"`, o selo provisório e a ausência
  de efeito confirmado.
- Testes de referência: `RastreioMercanteTest`, `ComercioPortoTest`,
  `SaqueSucessaoTest`, `CatalogoSessao03Test`, `CatalogoMetadadosTest`.

## Escopo

- Definir a condição de **carta de carga com efeito provisório aplicável**
  (metadados de saque/fuga/impactos presentes).
- Liberar a revelação e a operação de carga do ataque mercante com essas
  cartas.
- Exibir no feedback os valores usados (saque, fuga e impactos).
- Manter `data-placeholder="true"` no catálogo e o selo visual provisório.

## Fora do escopo

- Alterar valores oficiais de saque/fuga/impactos.
- Implementar regras de ataque mercante que ainda estejam pendentes de decisão
  fora do conjunto já descrito em `regras-e-mecanicas.md`.
- Reescrever o fluxo de comércio em porto que já usa os metadados.

## Plano de implementação

1. **Modelo de prontidão provisória**
   - Adicionar em `Carta`/`DetalhesCarta` (ou helper equivalente em `Carga`)
     uma verificação explícita, por exemplo `possuiDadosCargaProvisorios()`,
     baseada em `saqueOuro >= 0`, `fuga >= 0` e mapa de impactos válido.
   - Tratar carta sem nenhum desses dados como bloqueada; não inferir valores.

2. **Liberar o fluxo de ataque mercante**
   - Em `Partida.exigirCargaAtaqueMercante`/`exigirCartaCargaAtaqueConfirmada`,
     trocar o bloqueio genérico de placeholder pela verificação de dados
     estruturados; manter `EFEITO_PLACEHOLDER` para carta sem dados.
   - Em `Partida.podeAlterarCargaComNovaCarta`, usar a mesma verificação.
   - Revisar `aplicarOperacaoCarga` e `validarOperacaoCarga` para garantir que
     `ADICIONAR`, `DESCARTAR:<id>` e `TROCAR:<id>` funcionem com ids oficiais e
     respeitem limite de carga, descarte e baralho/descarte de carga.

3. **Estado e feedback**
   - Garantir que a visão pública/privada exponha as três cartas reveladas com
     `saque-ouro`, `fuga` e impactos aplicáveis, sem vazar cartas ainda não
     reveladas.
   - Ajustar `AcoesPanel`/`PainelAcaoPortoModal` para não rotular como
     “bloqueada” a carta que possui dados provisórios aplicáveis.

4. **Testes**
   - Adicionar caso de domínio com `Catalogo.carregar()` e `AleatoriedadeNeutra`
     que inicia ataque mercante, revela 3 cartas oficiais, valida opções e
     confirma aplicação de saque/fuga/impactos.
   - Caso de carta sem metadados continua bloqueado.
   - Atualizar `RastreioMercanteTest`/`CatalogoSessao03Test` apenas onde o
     comportamento esperado mudou.

## Riscos e pendências

- Cartas com impactos múltiplos ou combinações ainda não exercitadas precisam
  de conferência da regra de distribuição de impacto.
- O descarte/baralho de carga tem regra de reembaralhamento; testar fim de
  baralho para não introduzir efeito colateral.

## Critérios de aceite

- Ataque mercante revela três cartas oficiais de carga e permite as operações
  previstas.
- Carta sem dados estruturados continua bloqueada com `EFEITO_PLACEHOLDER`.
- Nenhum teste de comércio/saque existente regride.

## Validação e commit local

Após concluir a implementação:

1. Rodar os testes específicos da família:
   `mvn -pl plugin-mermar -Dtest=RastreioMercanteTest,ComercioPortoTest,SaqueSucessaoTest,CatalogoSessao03Test test`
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
   `git commit -m "feat(plugin-mermar): aplicar efeitos provisórios de carga"`.
