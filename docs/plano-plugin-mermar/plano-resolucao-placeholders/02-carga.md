# 02 — Carga

## Objetivo

Permitir que as 64 cartas de carga transcritas funcionem integralmente no jogo,
incluindo o fluxo de **ataque mercante**, sem tratar como confirmados os dados
oficiais.

## Estado atual verificado

- `cartas.xml`: família `CARGA` com 64 itens, todos `data-placeholder="true"`,
  sem `efeito` de texto; os dados estruturados estão nos atributos de
  `<detalhes>`: `saque-ouro`, `fuga`, `impacto-casco`, `impacto-mastros`,
  `impacto-tripulacao`, `impacto-canhoes` etc.
- `DetalhesCarta` já carrega `saqueOuro`, `iconeFuga`, `impactos` e metadados.
- Comércio/saque em porto e a maior parte do saque usam os metadados.
- Ainda bloqueiam por `placeholder`:
  - `Partida.exigirCartaCargaAtaqueConfirmada` (revelação das três cartas do
    ataque mercante) lança `EFEITO_PLACEHOLDER`;
  - `Partida.podeAlterarCargaComNovaCarta` desabilita `ADICIONAR`/`TROCAR`
    quando a próxima carta é placeholder;
  - `Tabuleiro`/UI exibem algunas cartas como provisórias sem indicar que os
    valores estão utilizáveis.
- Testes de referência: `RastreioMercanteTest`, `ComercioPortoTest`,
  `SaqueSucessaoTest`, `CatalogoSessao03Test`.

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
