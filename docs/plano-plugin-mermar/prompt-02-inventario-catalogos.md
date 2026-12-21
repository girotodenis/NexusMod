# Fase 02 — Inventário e catálogos

**Objetivo:** modelar as estruturas de dados dos componentes do jogo base
(capitães, navios, cartas e fichas) com **dados marcados como placeholder**,
sem inventar conteúdo, prontas para as fases seguintes.

**Pré-requisitos:** fase 01 concluída (plugin carregando). Referências:
[02-inventario-conteudo](/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod/docs/plano-plugin-mermar/plano-jogo/02-inventario-conteudo.md),
[capitaes.md](/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod/docs/plano-plugin-mermar/plano-jogo/capitaes.md),
[navios.md](/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod/docs/plano-plugin-mermar/plano-jogo/navios.md),
[regras-e-mecanicas.md](/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod/docs/plano-plugin-mermar/plano-jogo/regras-e-mecanicas.md) (seções 2 e 19).

## Escopo

1. Pacote `com.dsg.nexusmod.mermar.dominio` (modelo puro, sem Swing/Java2D/socket):
   - `Capitao` (id, nome, nacionalidade, porto de origem, perícias
     navegação/rastrear/liderança/influência, habilidade especial);
   - `Navio` (tipo, rigidez, carga, tripulação, canhões, manobrabilidade) e
     `LocalImpacto` (CASCO, CARGA, MASTROS, TRIPULACAO, CANHOES);
   - `Carta` (id, tipo — EVENTO, GLORIA, MISSAO, RUMOR, CARGA, MODIFICACAO,
     ARMA_ESPECIAL —, texto/efeito não resolvido);
   - `Ficha` (DEMANDA, MERCADOR, RECOMPENSA, MODIFICACAO, ARMA_ESPECIAL);
   - `Nacao` e `ZonaMaritima`/`Porto` (esqueleto para a fase 05).
2. `Catalogo` — repositório imutável que lê os catálogos de um recurso
   (`src/main/resources/mermar/catalogos/`). Nesta fase os catálogos contêm
   **somente** exemplos marcados (`data-placeholder=true`) e as quantidades
   oficiais informadas no manual; cada item faltante gera uma entrada
   placeholder identificada, nunca um valor inventado.
3. `Dado` — utilitário de rolagem (faces 1–4 + 2 sucessos/caveira), com
   injetor de resultados para testes determinísticos (usado a partir da
   fase 06).
4. Testes unitários dos modelos e da leitura do catálogo placeholder.

## Casos de uso

### UC-02.1 — Carregar catálogo
**Aceite:** o plugin carrega capitães, navios, tipos de cartas e fichas a
partir dos recursos; itens ausentes aparecem como placeholders identificados
e logados; o jogo não inicia afirmando conteúdo completo.

### UC-02.2 — Modelar perícias e locais de impacto
**Aceite:** os enums e atributos cobrem as seções 2.2–2.3 das regras; testes
validam os limites (valor máximo 5, locais de impacto e tipos de navio
escuna/caravela/fragata/galeão/man-o-war).

### UC-02.3 — Rolagem determinística em teste
**Aceite:** `Dado` permite resultados fixos em teste e aleatoriedade real em
partida, sem expor segredos.

## Verificação

1. `mvn -pl plugin-mermar test` verde.
2. Inspecionar os recursos de catálogo: todo item é real (conferido) ou
   placeholder marcado — nenhum conteúdo inventado.
3. Relatório de pendências de conteúdo (mapa, cartas, fichas) atualizado e
   registrado (não resolvido silenciosamente).

## Commit local

```text
feat(plugin-mermar): fase 02 — modelo de domínio e catálogos com placeholders
```

## Armadilhas e notas

- Não embutir PDFs nem conteúdo sem autorização no JAR.
- Manter o domínio livre de dependências de UI/rede (fases 03 e 05 consomem
  este pacote).
- Limite de 5 nos valores de navio é regra central; não permitir ultrapassar.
