# Fase 03 — Backup local, download e validação de JAR

## Objetivo
Implementar o armazenamento local de versões anteriores, o download seguro do
JAR publicado na GitHub Pages do plugin e a validação criptográfica/estrutural
do artefato antes de qualquer instalação.

## Depende de
- Fase 01 (DTOs/exceções) e Fase 02 (`PluginUpdateSettings`,
  `PluginUpdateUrls`, constantes de limites).

## Entrega
Em `osgi`, pacote `com.dsg.nexusmod.updates`:

- `PluginUpdatePaths`: baseado em `Path appHome` injetável (produção deriva de
  `System.getProperty("app.home")`); diretórios:
  - `pluginsDir` = `appHome/plugins`;
  - `cacheDir` = `appHome/plugin-cache` (fora do watcher);
  - `backupsDir` = `appHome/plugin-backups` (fora do watcher);
  - sanitização de `pluginId` (`[a-z0-9._-]+`), `ensureDirectories()`.
- `PluginBackupStore`:
  - layout `plugin-backups/<pluginId>/<version>/<jar>` +
    `metadata.properties` (`version`, `fileName`, `sha256`, `sizeBytes`,
    `backedUpAt`, `originalFileName`);
  - `BackupInfo backup(Path currentJar, String pluginId, String version)`:
    copia para diretório temporário/atômico, calcula SHA-256/tamanho, grava
    metadata e confere integridade da cópia;
  - `List<String> versions(String pluginId)` ordenada por `PluginVersion`
    decrescente, ignorando entradas com metadata ausente, arquivo ausente ou
    hash divergente (com log);
  - `Optional<BackupInfo> find(String pluginId, String version)` revalidando
    hash/tamanho;
  - `void prune(String pluginId, int keep)` mantém as `keep` versões mais
    novas e remove as antigas com segurança (somente dentro de `backupsDir`);
  - `void delete(String pluginId, String version)`.
- `PluginArtifactMetadata` (record: `pluginId`, `version`, `className`,
  `homepage`) e `PluginArtifactValidator`:
  - `validateDownloadedJar(Path jar, PluginRelease release)`:
    tamanho igual a `sizeBytes` e ≤ limite, SHA-256 igual ao catálogo, JAR/ZIP
    válido, `plugin.properties` presente e legível, `plugin.id` igual ao do
    release, `plugin.version` igual ao do release, classe `plugin.class`
    presente no JAR, `plugin.homepage` opcional (se presente, HTTPS);
  - `validateBackupJar(Path jar, BackupInfo info)`: tamanho/hash do metadata e
    `plugin.properties` válido (id/versão esperados);
  - erros tipados (`CHECKSUM_MISMATCH`, `SIZE_MISMATCH`, `INVALID_ARTIFACT`)
    com mensagem sem expor detalhes sensíveis.
- `PluginDownloader`:
  - construtor `(PluginUpdatePaths paths, HttpClient httpClient, int maxJarBytes)`;
  - `DownloadedArtifact download(PluginRelease release, Consumer<DownloadProgress> progress)`:
    - host HTTPS validado por `PluginUpdateUrls`; redirecionamentos manuais (ou
      `Redirect.NEVER` com follow próprio até 5 saltos) revalidando allowlist e
      HTTPS em cada `Location`;
    - grava em `cacheDir/<id>-<version>.jar.part` com streaming, limite
      incremental de bytes e SHA-256 incremental;
    - valida `sizeBytes`/`sha256` do release; só então move
      `.part` para `cacheDir/<id>-<version>.jar` (`ATOMIC_MOVE` com fallback);
    - limpa `.part` em qualquer falha/cancelamento;
    - progresso (throttle ~100 ms ou 64 KB, sempre 100% ao final) sem bloquear
      a thread chamadora;
    - `void cleanupCache()` remove `*.part` (e arquivos temporários) do cache.
  - `DownloadedArtifact` (record: `path`, `sizeBytes`, `sha256`).

## Fora de escopo
- Parar/instalar plugin no PF4J, lock, rollback de instalação e UI.
- Alterar `PluginLoader`/`Pf4jOSGiAdapter`.

## Áreas previstas
`osgi/src/main/java/com/dsg/nexusmod/updates/`,
`osgi/src/test/java/com/dsg/nexusmod/updates/` (helper de fixture para criar
JARs PF4J válidos com `JarOutputStream` e `plugin.properties`).

## Plano de execução
1. Implementar `PluginUpdatePaths` e `PluginBackupStore` + testes.
2. Implementar `PluginArtifactValidator` + testes de JARs válidos/inválidos.
3. Implementar `PluginDownloader` com streaming, hash, progresso e redirects.
4. Criar testes HTTP locais para download e testes de cache/cleanup.

## Critérios de aceite
- Backup salvo contém arquivo + metadata com hash/tamanho corretos e sobrevive
  à validação; `versions()` vem em ordem SemVer decrescente.
- Entrada de backup corrompida/ausente não é oferecida para rollback.
- Download correto move `.part` para o arquivo final e reporta 100%.
- Hash/tamanho divergentes, JAR inválido, `plugin.id`/`plugin.version`
  divergentes, HTTP 404, timeout, host não permitido ou redirect para host
  não permitido falham sem deixar `.part` nem arquivo final.
- Backups e cache ficam fora de `plugins/`.

## Testes obrigatórios
- `PluginBackupStoreTest`: salvar, listar ordenado, retenção, integridade,
  remoção, corrupção de metadata/JAR, id inválido.
- `PluginArtifactValidatorTest`: JAR válido; ZIP inválido; sem
  `plugin.properties`; id/versão divergentes; classe ausente; hash/tamanho
  divergentes; limite excedido.
- `PluginDownloaderTest` com `HttpServer`: sucesso, progresso, 404/500,
  timeout, hash errado, tamanho errado, limite excedido, redirect permitido,
  redirect para host proibido, `http://` proibido, `.part` removido em erro,
  `cleanupCache`.
- Ao final:

```bash
mvn -B -pl pf4j-common,osgi,ui-core -am test
mvn -B -DskipTests package
```

## Guardrails
- Nenhuma alteração em `plugins/` nesta fase; apenas cache/backups.
- Validação obrigatória antes de mover arquivo para o cache final.
- Testes 100% offline e com diretórios temporários; limpar diretórios.
- Não iniciar a Fase 04; atualizar `ESTADO.md` com os contratos criados.
