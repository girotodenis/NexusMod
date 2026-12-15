# Estado — atualização online de plugins

Atualize este arquivo ao final de cada fase executada em sessão separada.
Legenda: `[ ]` pendente · `[~]` em andamento · `[x]` concluído.

## Quadro de fases

| Fase | Arquivo | Status | Data | Resumo / observações |
| --- | --- | --- | --- | --- |
| 1 | [01-contratos-updates-semver](01-contratos-updates-semver.md) | [x] | 2026-12-15 | Contratos `com.dsg.nexusmod.updates`, SemVer e `Plugin.homepage`; testes verdes |
| 2 | [02-catalogo-xml-cliente](02-catalogo-xml-cliente.md) | [ ] | — | — |
| 3 | [03-backup-download-validacao](03-backup-download-validacao.md) | [ ] | — | — |
| 4 | [04-instalacao-transacional-lock](04-instalacao-transacional-lock.md) | [ ] | — | — |
| 5 | [05-servico-atualizacao](05-servico-atualizacao.md) | [ ] | — | — |
| 6 | [06-ui-catalogo-atualizacao](06-ui-catalogo-atualizacao.md) | [ ] | — | — |
| 7 | [07-ui-rollback](07-ui-rollback.md) | [ ] | — | — |
| 8 | [08-hardening-recuperacao-docs](08-hardening-recuperacao-docs.md) | [ ] | — | — |

## Handoff atual

- **Próxima fase sugerida:** Fase 2 — catálogo XML e cliente HTTP
  (`02-catalogo-xml-cliente.md`).
- **Contratos já disponíveis (Fase 1, `pf4j-common`):**
  - `com.dsg.nexusmod.updates.PluginVersion` (parser/comparador SemVer com
    `parse`, `tryParse`, `compareTo`, `major/minor/patch/prerelease/build`);
  - `com.dsg.nexusmod.updates.PluginUpdateErrorCode` (enum com todos os
    códigos previstos);
  - `com.dsg.nexusmod.updates.PluginUpdateException` (`errorCode`, mensagem,
    causa opcional);
  - records `PluginRelease`, `PluginUpdateStatus` e `DownloadProgress`;
  - interface `PluginUpdateService` (`AutoCloseable`, com os métodos do
    contrato; listeners podem ser chamados fora da EDT);
  - `com.dsg.nexusmod.osgi.Plugin`: getter/setter aditivo `homepage`
    (construtor atual preservado).
- **Comandos/testes executados na Fase 1:**
  - `mvn -B -pl pf4j-common test` — 18 testes em `PluginVersionTest`, verdes;
  - `mvn -B -pl pf4j-common,osgi,ui-core -am test` — 18 testes em
    `pf4j-common` e 10 em `osgi`, verdes;
  - `mvn -B -DskipTests package` — BUILD SUCCESS (todos os módulos).
- **Pendências/bloqueios:** nenhum. A Fase 2 depende apenas dos contratos
  acima e pode ser iniciada.

## Histórico de sessões

- 2026-12-15 — criação dos planos, skill de execução e migração do
  `plugin-renda` para repositório próprio.
- 2026-12-15 — Fase 01 concluída: criado o pacote
  `com.dsg.nexusmod.updates` (`PluginVersion`, `PluginUpdateErrorCode`,
  `PluginUpdateException`, `PluginRelease`, `PluginUpdateStatus`,
  `DownloadProgress`, `PluginUpdateService`), campo aditivo `homepage` em
  `Plugin`, dependência JUnit test em `pf4j-common` e `PluginVersionTest`;
  `mvn -B -pl pf4j-common,osgi,ui-core -am test` e
  `mvn -B -DskipTests package` verdes. Próxima: Fase 02.
