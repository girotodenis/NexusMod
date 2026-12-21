# Sessão 01 — Infraestrutura de catálogo e fixtures

> **Plano mestre:** [plano-implementacao-pendencias.md](../plano-implementacao-pendencias.md)
> · **Índice das sessões:** [README.md](README.md)

## Objetivo

Preparar o modelo de catálogo/metadados e as fixtures para receber o conteúdo
das sessões 02–06, e isolar em pontos únicos as trocas de comportamento que
dependem de decisões da sessão 00 — sem inventar conteúdo nem alterar o
comportamento enquanto a decisão não existir.

## Escopo

- **CM-01 (passos 1–2):** estrutura da fonte do mapa (`mapa.xml`) e leitura no
  `Catalogo`/`Tabuleiro`, ainda com `data-placeholder="true"`.
- **Extensão de metadados e fixtures** necessária às famílias (CM-02..CM-13).
- **Isolamento de pontos de decisão** para IM-05, IM-06, IM-10, IM-11, IM-18 e
  IM-27 (a decisão vem da S00; a conclusão de cada item fica na sessão dona).

## Pré-requisitos

- Nenhum. Pode rodar em paralelo à S00.

## Planos detalhados

### CM-01 — passos 1–2 (estrutura do mapa)

- **Fonte:** [relatório](../relatorio-pendencias-conteudo.md) §Mapa;
  [zonas-e-vizinhos.md](../plano-jogo/zonas-e-vizinhos.md);
  [regras-e-mecanicas.md](../plano-jogo/regras-e-mecanicas.md) §19 (Mapa).
- **Estado atual:** `Tabuleiro.criarTopologiaPlaceholder()` monta anel
  `Z01..Z17` com portos `P01..P16`, `Z17` sem porto, `Nacao.DESCONHECIDA` e
  fichas `placeholder=true`.
- **Plano:**
  1. Transformar `zonas-e-vizinhos.md` em fonte estruturada (por zona: `id`,
     nome, porto, nacionalidade, lista `(borda, direcao, zonaVizinha)` e efeito
     local) e validar simetria das adjacências nos dois sentidos.
  2. Criar `plugin-mermar/src/main/resources/mermar/catalogos/mapa.xml`
     (`data-placeholder="true"` até conferência, com `fonte` obrigatório ao
     deixar de ser placeholder) e fazer `Catalogo`/`Tabuleiro` consumirem-no.
- **Testes e aceite:** `CatalogoTest` continua gerando placeholder quando
  faltar fonte/confirmação; teste de leitura do recurso `mapa.xml`; nenhuma
  mudança visual/de comportamento antes da confirmação (topologia placeholder
  permanece em uso).
- **Continua em:** S02 (CM-01 passos 3–6, IM-01).

### Extensão de metadados e fixtures

1. Mapear, por família (CM-02..CM-13), os campos que ainda não existem em
   `DetalhesCarta`/`EventoDetalhes`/catálogo e criar a leitura opcional
   correspondente.
2. Adicionar fixtures de teste (`fixture-teste-*`) que exercitem os novos
   metadados e confirmem que carta sem metadado confirmado continua bloqueada
   (`EFEITO_PLACEHOLDER`, `MODIFICACAO_PENDENTE`, `placeholderBloqueado`).
3. Manter `Catalogo` exigindo `fonte` para item não placeholder e registrando
   placeholders identificados (`WARN`).
4. Não incorporar conteúdo real nesta sessão.

**Testes e aceite:** `CatalogoTest` e as fixtures das fases 06–12 continuam
verdes (233 testes); novos testes cobrem leitura de metadados e bloqueio.

### Isolamento de pontos de decisão (troca única)

| ID | Ponto a isolar | Decisão (S00) | Sessão que conclui |
|---|---|---|---|
| IM-05 | Política de revelação pública de demanda/modificação ao abrir porto | DR/regra de revelação | S03 |
| IM-06 | Descarte de carga excedente ao sair do porto | Regra de escolha manual | S03 |
| IM-10 | Excedente de tripulação e exceções de valor na troca de navio | Regra de excedente/valor | S03 |
| IM-11 | Tripulantes perdidos ao trocar por navio menor | Regra de tripulantes | S03 |
| IM-18 | Escolha manual de cargas excedentes no ataque mercante | Regra de escolha | S05 |
| IM-27 | Limites de gasto do ouro enterrado por local/tipo e exceções | DR-07 | S06 |

Para cada item: isolar a política em um único método/constante, adicionar testes
que distingam as hipóteses possíveis e manter o comportamento atual como padrão
até a decisão confirmada. Não alterar regra sem confirmação.

**Testes e aceite:** cada ponto tem teste que falha se a hipótese trocada for
aplicada; comportamento atual preservado.

## Critérios de pronto da sessão

- [x] `mapa.xml` criado e lido pelo `Catalogo`/`Tabuleiro` (ainda placeholder).
- [x] Metadados/extensões necessários às famílias implementados com testes e
      fixtures próprias.
- [x] Pontos de decisão IM-05, IM-06, IM-10, IM-11, IM-18 e IM-27 isolados e
      testados.
- [x] Nenhum conteúdo real inventado ou embutido.
- [x] Suíte do plugin verde (mínimo `mvn -pl plugin-mermar test`).

## Registro de execução (21/12/2026)

- `mapa.xml` placeholder criado com as 17 zonas da planilha; leitura em
  `MapaCatalogo`/`Catalogo`/`Tabuleiro` e validação de simetria (1 divergência
  conhecida: `Z04` Tortuga → `Z09` Port Royal sem recíproca `NE`). A topologia
  placeholder em anel permanece em uso.
- Metadados opcionais adicionados para habilidade de capitão, miniaturas de
  navio, cartas (`destino-carta`, `local-excecao`, `arma-tipo`, `<meta>`) e
  fichas (`posicao`, `valor`, `<meta>`), com fixtures `fixture-teste-*`.
- Políticas únicas com padrão atual preservado: `PoliticaRevelacaoPorto`
  (IM-05), `PoliticaDescarteCarga` (IM-06), `PoliticaTrocaNavio` (IM-10),
  `PoliticaTripulantesPerdidos` (IM-11), `PoliticaCargasAtaqueMercante` (IM-18)
  e `PoliticaOuroEnterrado` (IM-27/DR-07), todas com testes das hipóteses.
- Bloqueios registrados no [relatório de pendências](../relatorio-pendencias-conteudo.md):
  conferência visual do mapa (S02) e decisões da S00 para IM-05/06/10/11 (S03),
  IM-18 (S05) e IM-27 (S06).

## Encerramento da sessão (obrigatório)

1. **Testar:** rodar `mvn -pl plugin-mermar test` e confirmar os 233 testes
   verdes mais os novos.
2. **Revisar:** `git status` e `git diff`; sem artefatos de build, logs, banco ou
   segredos.
3. **Commit local:** adicionar os arquivos da sessão e criar um commit local
   (`feat(plugin-mermar): ...`). Nunca executar `git push`.
4. **Registrar bloqueios:** anotar o que depende de conteúdo/decisão da S00.
