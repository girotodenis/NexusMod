# Fase 02 — Configuração e cliente HTTP do catálogo XML

## Objetivo
Ler o catálogo XML publicado no GitHub Pages, de forma segura e configurável,
com cadeia de precedência de URL, cache HTTP (`ETag`), timeouts, limites e
validação completa do schema — ainda sem download de JAR nem UI.

## Depende de
- Fase 01 (DTOs, `PluginUpdateException`, `PluginUpdateErrorCode`,
  `PluginVersion`).

## Entrega
Em `osgi`, pacote `com.dsg.nexusmod.updates`:

- `PluginUpdateSettings`: leitura/gravação no `SettingsService` (namespace
  `system`) com chaves:
  - `plugins.catalog.url` (padrão
    `https://girotodenis.github.io/nexusmod-plugins-index/plugins.xml`;
    precedência: `-Dplugins.catalog.url` > configuração persistida > padrão);
  - `plugins.catalog.etag`, `plugins.catalog.lastCheckedAt`;
  - `plugins.update.autoCheck` (`true`), `plugins.update.intervalHours` (`24`),
    `plugins.backup.keep` (`3`, limites 1..20), tamanho máximo do XML
    (256 KB) e do JAR (50 MB) como constantes.
  - `saveCatalogUrl(String)` valida URL HTTPS bem-formada (sem credenciais),
    persiste e, se mudou, limpa `etag`/`lastCheckedAt`;
    `defaultCatalogUrl()` retorna a constante padrão.
- `PluginCatalog` (record `schemaVersion`, `updatedAt`, `List<PluginRelease>`)
  e `CatalogFetchResult` se necessário para representar `304`.
- `PluginUpdateUrls` (utilitário): normalização da URL da página e resolução de
  `downloadUrl` (explícito ou `<url>releases/<id>-<version>.jar`), validação
  HTTPS e allowlist de hosts:
  `*.github.io`, `github.com`, `objects.githubusercontent.com`,
  `raw.githubusercontent.com`; rejeita usuário/senha e esquema diferente de
  HTTPS.
- `PluginCatalogClient`:
  - construtor principal `(PluginUpdateSettings, HttpClient)` com timeouts
    padrão (conexão 10 s, requisição 30 s); construtor adicional para testes
    com timeouts/limite customizados;
  - `fetch()`: `GET` com `Accept: application/xml` e `If-None-Match` quando há
    catálogo em memória + `ETag`; trata `200`, `304` e erros; limite de corpo
    de 256 KB lido incrementalmente; segue redirecionamentos mantendo HTTPS;
    salva `etag`/`lastCheckedAt`;
  - se `304` ocorrer sem catálogo em memória (ex.: reinício com `ETag`
    persistido), refaz a requisição sem `If-None-Match`;
  - `invalidateCache()` limpa catálogo em memória/`ETag` (usado ao trocar URL).
- Parser XML interno com `DocumentBuilderFactory` endurecido:
  `disallow-doctype-decl=true`, entidades externas/parâmetros desabilitadas,
  `load-external-dtd=false`, `XIncludeAware(false)`,
  `expandEntityReferences(false)`, `FEATURE_SECURE_PROCESSING=true`.
- Validação do XML:
  - raiz `<plugins schemaVersion="1">` (versão desconhecida = `CATALOG_INVALID`);
  - `<plugin id>` obrigatório, regex `[a-z0-9._-]+`, sem ids duplicados;
  - `<name>`, `<version>`, `<description>` e `<url>` obrigatórios;
    `name`/`url` não vazios; `version` SemVer válido;
  - `url` HTTPS da página do plugin; `downloadUrl` opcional com fallback por
    convenção e host permitido;
  - `sha256` obrigatório (64 hex minúsculos), `sizeBytes` obrigatório (> 0 e
    ≤ limite do JAR);
  - `minAppVersion` opcional (SemVer, padrão `0.0.0`), `releaseNotes` opcional
    (padrão `""`), `publishedAt` opcional (ISO-8601 `Instant`);
  - erros precisam citar plugin/campo sem vazar stacktrace para a UI.

## Fora de escopo
- Exigir `sha256`/`sizeBytes` para listar? Aqui eles são obrigatórios no schema
  v1; ausência gera `CATALOG_INVALID`.
- Download do JAR, validação de JAR, backup, instalação e UI.

## Áreas previstas
`osgi/src/main/java/com/dsg/nexusmod/updates/`,
`osgi/src/test/java/com/dsg/nexusmod/updates/`, testes com
`com.sun.net.httpserver.HttpServer` local.

## Plano de execução
1. Implementar `PluginUpdateSettings` e testes de precedência/validação.
2. Implementar `PluginUpdateUrls` (normalização, allowlist e fallback).
3. Implementar parser XML seguro + mapeamento/validação do schema.
4. Implementar `PluginCatalogClient` com `ETag`, timeouts e limite de bytes.
5. Criar testes HTTP locais cobrindo sucesso, `304`, erros e segurança XML.

## Critérios de aceite
- XML válido vira `PluginCatalog` com releases completas e fallback de
  `downloadUrl` correto (`https://host/plugin/releases/renda-plugin-1.0.0.jar`).
- `If-None-Match` é enviado quando há cache; `304` mantém o último catálogo.
- Recomeço com `ETag` persistido e sem cache em memória refaz o GET completo.
- URL inválida/não HTTPS é rejeitada sem persistir; troca de URL limpa cache.
- DOCTYPE/XXE, XML malformado, ids duplicados, versão inválida, hash inválido
  e corpo > 256 KB retornam `PluginUpdateException` com código adequado.
- Nenhuma chamada de rede/parse acontece em construtor ou em thread de UI.

## Testes obrigatórios
- `PluginUpdateSettingsTest`: padrão, precedência de system property, persistir
  URL, URL inválida, reset de etag, limites de configuração.
- `PluginUpdateUrlsTest`: allowlist, HTTPS obrigatório, fallback de URL,
  rejeição de `http://`, credenciais e hosts desconhecidos.
- `PluginCatalogClientTest` com `HttpServer`: 200 válido, 200 com
  `downloadUrl` explícito, 304, 304 sem cache em memória, 404/500/timeout,
  XML malformado, DOCTYPE/XXE, schema desconhecido, campo obrigatório
  ausente, hash/size inválidos, corpo grande.
- Ao final:

```bash
mvn -B -pl pf4j-common,osgi,ui-core -am test
mvn -B -DskipTests package
```

## Guardrails
- Não adicionar biblioteca externa de JSON/XML/HTTP (usar JDK).
- Não gravar arquivos em disco nem baixar JAR nesta fase.
- Testes sempre offline (`HttpServer` efêmero em `localhost`), sem depender de
  GitHub.
- Não alterar `Main`/UI ainda; atualizar `ESTADO.md` e parar.
