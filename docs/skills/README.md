# Skills de desenvolvimento de plugins — NexusMod

Este diretório contém **skills** (receitas passo a passo) extraídas do próprio
código do NexusMod e dos plugins de demonstração
([`plugin-demo-telemetria`](../../plugin-demo-telemetria) e
[`plugin-demo-auditoria`](../../plugin-demo-auditoria)). O objetivo é permitir
que agentes de IA criem, evoluam e publiquem plugins sem precisar reler toda a
documentação: cada skill é autocontida e aponta para os arquivos-fonte
canônicos do repositório.

## Como usar

1. Identifique a tarefa (criar plugin, adicionar tela, painel, rodapé,
   configurações, telemetria, persistência, publicação...).
2. Carregue a skill correspondente na tabela abaixo.
3. Siga os passos na ordem. Cada skill termina com um comando de **verificação**
   e uma lista de **armadilhas** comuns.
4. Se a tarefa envolver mais de uma área, combine as skills (elas são
   independentes e não se repetem).

## Pré-requisitos (uma única vez por máquina)

- **JDK 25+** e **Maven 3.9+**.
- `nexusmod-api` instalada no repositório local Maven:

  ```bash
  # na raiz do NexusMod
  mvn -pl nexusmod-api -am install -DskipTests
  ```

## Catálogo de skills

| Skill | Quando usar |
| --- | --- |
| [criar-plugin](criar-plugin/SKILL.md) | Criar um plugin do zero: `pom.xml`, `plugin.properties`, classe `Plugin`, compilar, instalar e hot deploy. |
| [tela-central](tela-central/SKILL.md) | Adicionar uma tela central ao menu (`ScreenProvider` + `ControllerContent`). |
| [painel-lateral](painel-lateral/SKILL.md) | Adicionar um painel lateral `DOCKED` ou `OVERLAY` (`SidePanelProvider`). |
| [rodape-cabecalho](rodape-cabecalho/SKILL.md) | Adicionar ações no rodapé, menus e contribuições no cabeçalho (`FooterActionProvider`, `HeaderContributionProvider`, `UiHost`). |
| [configuracoes-temas](configuracoes-temas/SKILL.md) | Contribuir seção de configurações, tema (Look & Feel) e tarefas de pré-carregamento na splash screen. |
| [telemetria-auditoria](telemetria-auditoria/SKILL.md) | Consumir sinais do host (métricas/auditoria) e produzir métricas e auditoria próprias. |
| [dados-eventos-ciclo-de-vida](dados-eventos-ciclo-de-vida/SKILL.md) | Persistir dados (SQLite/settings), assinar eventos, usar `PluginScope` e respeitar ciclo de vida/threading. |
| [publicacao-atualizacao](publicacao-atualizacao/SKILL.md) | Publicar o plugin no GitHub Pages e configurar atualização online/catálogo. |
| [swing-jogo](swing-jogo/SKILL.md) | Desenhar um jogo/tabuleiro em Java2D numa tela central Swing (pintura, animação, hit-testing). |
| [rede-socket](rede-socket/SKILL.md) | Comunicação em rede local com `java.net.Socket`/`ServerSocket` (sala, framing, heartbeat, reconexão). |

## Referências canônicas

- API de plugins: [`nexusmod-api`](../../nexusmod-api) — contratos públicos que
  todo plugin consome.
- Tutorial completo: [tutorial-desenvolvedor.md](../tutorial-desenvolvedor.md).
- Arquitetura e ADRs: [arquitetura.md](../arquitetura.md).
- Templates de publicação: [exemplos/github-plugins](../../exemplos/github-plugins/README.md).
- Plugins de exemplo: [plugin-demo-telemetria](../../plugin-demo-telemetria/README.md)
  e [plugin-demo-auditoria](../../plugin-demo-auditoria/README.md).

## Regras de ouro (resumo)

- Plugins dependem **apenas** de `com.dsg.nexusmod:nexusmod-api:1.0.0`
  (compilação) e das bibliotecas fornecidas pelo host em escopo `provided`.
- Toda extensão PF4J é anotada com `@Extension` e recebe `@Inject PluginServices`.
- Nunca bloqueie a EDT; libere recursos em `@OnHide`/`@OnDispose`/`stop()`.
- Estado que vive enquanto o plugin estiver carregado fica em
  `services.scope().session()` — nunca em campos `static`.
- A base não persiste telemetria/auditoria: isso é responsabilidade do plugin
  consumidor.
