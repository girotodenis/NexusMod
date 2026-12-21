# Sub-planos de implementação — Mermar

Este diretório quebra o [plano mestre](../plano-implementacao-pendencias.md)
em sub-planos para serem executados em **sessões diferentes**. Cada arquivo é
autocontido: traz objetivo, escopo, pré-requisitos, planos detalhados,
critérios de aceite e o encerramento obrigatório (testes + commit local).

## Sessões

| Sessão | Arquivo | Objetivo | Escopo (IDs) | Pré-requisitos |
|---|---|---|---|---|
| 00 | [Decisões e conferência](00-decisoes-e-conferencia.md) | Consolidar decisões de regra, direitos e conferência de conteúdo | DR-01..DR-08, CM-14, CM-15, conferência CM-01..CM-13 | nenhum |
| 01 | [Infraestrutura de catálogo e fixtures](01-infra-catalogo-fixtures.md) | Estruturar `mapa.xml`, metadados e fixtures; isolar pontos de decisão | CM-01 (passos 1–2), IM-05, IM-06, IM-10, IM-11, IM-18, IM-27 | nenhum (pode rodar em paralelo à 00) |
| 02 | [Mapa, preparação e tabuleiro](02-mapa-preparacao-tabuleiro.md) | Incorporar mapa oficial, preparação, tabuleiro e trilhas | CM-01, CM-13, IM-01, IM-02, IM-04, IM-19, DR-08 | S00 + S01 |
| 03 | [Capitães, navios e comércio](03-capitaes-navios-comercio.md) | Incorporar capitães, navios, carga, modificações, armas e fichas de demanda; comércio/portos | CM-02, CM-03, CM-08, CM-09, CM-10, CM-11, IM-05..IM-11 | S00 + S01 + S02 |
| 04 | [Missões, rumores, glória e especialistas](04-missoes-rumores-gloria-especialistas.md) | Incorporar e automatizar missões, rumores, cartas de glória e especialistas | CM-05, CM-06, CM-07, IM-12..IM-16 | S00 + S01 + S02 + S03 |
| 05 | [Eventos, NPCs e mercantes](05-eventos-npcs-mercantes.md) | Incorporar eventos/NPCs, fichas de mercador e fluxo de ataque mercante | CM-04, CM-12, IM-17, IM-18, IM-20, IM-21 | S00 + S01 + S02 + S03 |
| 06 | [Combate, saque e vitória](06-combate-saque-vitoria.md) | Completar combate, modificações de combate, saque, sucessão e ouro enterrado | IM-22..IM-27, DR-02, DR-06, DR-07, partes de combate de CM-09/CM-10 | S00 + S03 + S04 + S05 |
| 07 | [Rede, UI e validação](07-rede-ui-validacao.md) | Fechar produto, remover perfil provisório, UI guiada e validação em dois dispositivos | IM-03, IM-28..IM-33, CM-14 (revisão final) | S00 + S02..S06 + S08 (recomendado) |
| 08 | [Sala de rede local em menu/tela separados](08-sala-rede-menu-tela-separada.md) | Separar a sala em item de menu/tela dedicada; tela Jogo com abas em painel lateral fixo (inclui Barco) e informações em painel flutuante | UI de sala/rede (sem IDs CM/DR/IM) | nenhum (recomendado antes da S07) |

## Ordem e paralelismo

- **S00 e S01 podem rodar em paralelo** e não dependem de conteúdo confirmado.
- **S02..S05** depende da conferência/decisão da S00 e da infraestrutura da S01.
- **S06** integra combate com os catálogos das sessões 03–05.
- **S08** (separação da sala em menu/tela próprios) é estrutural e pode rodar
  em paralelo; é recomendada **antes da S07**.
- **S07** fecha o produto e a validação depois das sessões anteriores.

```text
S00 (decisões/conferência) ─┐
                             ├─> S02 -> S03 -> S04 ─┐
S01 (infra/fixtures) ────────┘         └──> S05 ────┴─> S06 -> S07
S08 (sala em menu/tela) ───────────────────────────────────────┘
```

## Protocolo de cada sessão

1. Ler este índice, o [plano mestre](../plano-implementacao-pendencias.md) e o
   arquivo da sessão. Reler as fontes referenciadas (`../plano-jogo/...` e
   `../relatorio-pendencias-conteudo.md`).
2. Verificar se os pré-requisitos foram concluídos e se há decisão/conteúdo
   confirmado. Se faltar, registrar o bloqueio e limitar a sessão ao que é
   executável sem inventar regra.
3. Implementar os itens do escopo, mantendo placeholders e bloqueios explícitos
   para o que não estiver confirmado.
4. Ao final: rodar os testes aplicáveis e criar um **commit local** no git
   (nunca `git push`), conforme §8.1 do plano mestre.
5. Atualizar o estado/observações no
   [relatório de pendências](../relatorio-pendencias-conteudo.md) quando a
   sessão resolver ou registrar bloqueios.

### Comandos de verificação

```bash
mvn -pl plugin-mermar test          # mudanças no plugin
mvn clean install                   # mudanças no host/empacotamento ou validação completa
git status && git diff
git add <arquivos-da-sessão>
git commit -m "feat(plugin-mermar): <resumo da sessão>"
```

## Regras gerais (válidas para todas as sessões)

- Não inventar conteúdo, atributos, efeitos, mapa ou regras; item sem fonte
  confirmada permanece placeholder (`EFEITO_PLACEHOLDER`,
  `MODIFICACAO_PENDENTE`, `placeholderBloqueado`).
- Não confundir quantidade oficial com fidelidade do material; conferir antes
  de marcar `data-placeholder="false"` (exige `fonte`).
- Não incorporar PDFs, ilustrações ou reproduções das cartas no JAR.
- Preservar os 293 testes verdes existentes e a separação entre visão pública e
  privada.
- Nunca executar `git push`.

## Estado de partida (atualizado após a Sessão 07)

- 343 itens oficiais em placeholder (12 famílias de catálogo).
- Fluxo padrão usa `Catalogo.carregar()`; o perfil provisório
  `Catalogo.carregarProvisorio()` (perícias 2/2/2/2 não oficiais) ficou
  restrito a testes explícitos.
- Suíte com 293 testes verdes; build (`mvn clean install`) aprovado.
- UI guiada de alvos/armas/especialistas e saque item a item implementados;
  validação manual em dois dispositivos segue bloqueada externamente.
- Pendências de conteúdo e decisões em aberto registradas no
  [relatório de pendências](../relatorio-pendencias-conteudo.md) e na seção 19
  de [regras e mecânicas](../plano-jogo/regras-e-mecanicas.md).
