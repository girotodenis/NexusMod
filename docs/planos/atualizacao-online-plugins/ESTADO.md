# Estado — atualização online de plugins

Atualize este arquivo ao final de cada fase executada em sessão separada.
Legenda: `[ ]` pendente · `[~]` em andamento · `[x]` concluído.

## Quadro de fases

| Fase | Arquivo | Status | Data | Resumo / observações |
| --- | --- | --- | --- | --- |
| 1 | [01-contratos-updates-semver](01-contratos-updates-semver.md) | [x] | 2026-12-15 | Contratos `com.dsg.nexusmod.updates`, SemVer e `Plugin.homepage`; testes verdes |
| 2 | [02-catalogo-xml-cliente](02-catalogo-xml-cliente.md) | [x] | 2026-12-15 | `PluginUpdateSettings`, `PluginUpdateUrls`, `PluginCatalog`, parser XML seguro e `PluginCatalogClient` com ETag/304; 45 testes verdes |
| 3 | [03-backup-download-validacao](03-backup-download-validacao.md) | [ ] | — | — |
| 4 | [04-instalacao-transacional-lock](04-instalacao-transacional-lock.md) | [ ] | — | — |
| 5 | [05-servico-atualizacao](05-servico-atualizacao.md) | [ ] | — | — |
| 6 | [06-ui-catalogo-atualizacao](06-ui-catalogo-atualizacao.md) | [ ] | — | — |
| 7 | [07-ui-rollback](07-ui-rollback.md) | [ ] | — | — |
| 8 | [08-hardening-recuperacao-docs](08-hardening-recuperacao-docs.md) | [ ] | — | — |

## Handoff atual

- **Próxima fase sugerida:** Fase 3 — backup local, download e validação de
  JAR (`03-backup-download-validacao.md`).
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
- **Contratos criados na Fase 2 (`osgi`, `com.dsg.nexusmod.updates`):**
  - `PluginUpdateSettings(SettingsService)` — namespace `system`, chaves
    `plugins.catalog.url`, `plugins.catalog.etag`,
    `plugins.catalog.lastCheckedAt`, `plugins.update.autoCheck`,
    `plugins.update.intervalHours`, `plugins.backup.keep`; precedência
    system property > `SettingsService` > padrão; `catalogUrl()`,
    `saveCatalogUrl(String)` (valida HTTPS sem credenciais e limpa ETag/
    `lastCheckedAt` ao mudar), `etag()/saveEtag`, `lastCheckedAt()/
    saveLastCheckedAt`, `clearHttpCache()`, `autoCheck()`, `intervalHours()`,
    `backupKeep()` (clamp 1..20), `defaultCatalogUrl()`; constantes
    `MAX_CATALOG_XML_BYTES` (256 KB) e `MAX_JAR_BYTES` (50 MB).
  - `PluginUpdateUrls` — `validateCatalogUrl`, `normalizePageUrl`,
    `normalizeDownloadUrl`, `resolveDownloadUrl(pageUrl, id, version,
    explicit)` (fallback `<url>releases/<id>-<version>.jar`), allowlist
    `*.github.io`, `github.com`, `objects.githubusercontent.com`,
    `raw.githubusercontent.com`; rejeita HTTP, credenciais e hosts fora da
    allowlist.
  - `PluginCatalog(int schemaVersion, Instant updatedAt,
    List<PluginRelease> releases)` e `CatalogFetchResult(PluginCatalog
    catalog, boolean notModified)`.
  - `PluginCatalogParser` (package-private) — `DocumentBuilderFactory`
    endurecido (sem DOCTYPE/entidades externas/XInclude), validação completa
    do schema v1 (ids, SemVer, `<url>`, `downloadUrl`, `sha256`, `sizeBytes`,
    `minAppVersion`, `releaseNotes`, `publishedAt`) com
    `PluginUpdateException` tipada (`CATALOG_INVALID`).
  - `PluginCatalogClient(PluginUpdateSettings)` /
    `(PluginUpdateSettings, HttpClient)` / `(settings, connectTimeout,
    requestTimeout, maxBodyBytes)` — `fetch()`/`fetchResult()`,
    `invalidateCache()`, `cachedCatalog()`; timeouts padrão 10 s/30 s,
    `Accept: application/xml`, `If-None-Match` quando há cache em memória,
    `304` mantém último catálogo (reinício sem cache refaz GET),
    limite incremental de 256 KB, redirecionamentos HTTPS, sem rede no
    construtor.
- **Comandos/testes executados na Fase 2:**
  - `mvn -B -pl pf4j-common,osgi,ui-core -am test` — 18 testes em
    `pf4j-common` e 45 em `osgi` (`PluginUpdateSettingsTest` 6,
    `PluginUpdateUrlsTest` 7, `PluginCatalogClientTest` 22, além dos 10
    existentes de `Pf4jOSGiAdapterInstallTest`), verdes;
  - `mvn -B -DskipTests package` — BUILD SUCCESS (todos os módulos).
- **Pendências/bloqueios:** nenhum.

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
- 2026-12-15 — Fase 02 concluída: criados `PluginUpdateSettings`,
  `PluginUpdateUrls`, `PluginCatalog`, `CatalogFetchResult`,
  `PluginCatalogParser` e `PluginCatalogClient` em
  `osgi/com.dsg.nexusmod.updates`; testes offline com `HttpServer`
  (`PluginUpdateSettingsTest`, `PluginUpdateUrlsTest`,
  `PluginCatalogClientTest`); `mvn -B -pl pf4j-common,osgi,ui-core -am test`
  e `mvn -B -DskipTests package` verdes. Próxima: Fase 03.
