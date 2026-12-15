# Fase 01 — Contratos de atualização e SemVer

## Objetivo
Definir os contratos públicos da atualização online e a comparação de versões
SemVer no `pf4j-common`, sem implementação de rede, disco ou UI. É a base
tipada para todas as fases seguintes.

## Depende de
- Nenhuma fase.

## Entrega
Criar o pacote `com.dsg.nexusmod.updates` em `pf4j-common`:

- `PluginVersion`: parser/comparador SemVer (`MAJOR.MINOR.PATCH[-prerelease][+build]`),
  com `parse(String)`, `compareTo`, `toString`; rejeita versões inválidas com
  `IllegalArgumentException` (ou método estático `tryParse`); pré-release é
  menor que versão final; build metadata é ignorado; identificadores
  pré-release numéricos comparados numericamente e menores que alfanuméricos.
- `PluginUpdateErrorCode` (enum):
  `CATALOG_UNAVAILABLE`, `CATALOG_INVALID`, `CATALOG_TOO_LARGE`,
  `INVALID_CONFIGURATION`, `DOWNLOAD_FAILED`, `DOWNLOAD_TOO_LARGE`,
  `CHECKSUM_MISMATCH`, `SIZE_MISMATCH`, `INVALID_ARTIFACT`,
  `UPDATE_NOT_AVAILABLE`, `ROLLBACK_UNAVAILABLE`, `OPERATION_IN_PROGRESS`,
  `INSTALL_FAILED`, `ROLLBACK_FAILED`, `IO_ERROR`.
- `PluginUpdateException` com `PluginUpdateErrorCode errorCode`, mensagem e
  causa opcional.
- `PluginRelease` (record): `pluginId`, `version`, `minAppVersion`,
  `pageUrl`, `downloadUrl`, `sha256`, `sizeBytes`, `notes`, `publishedAt`
  (`Instant`).
- `PluginUpdateStatus` (record): `pluginId`, `installedVersion`,
  `latestVersion`, `updateAvailable`, `canRollback`,
  `rollbackVersions` (`List<String>`), `release` (`PluginRelease`),
  `lastCheckedAt` (`Instant`), `error` (`String`).
- `DownloadProgress` (record): `bytesRead`, `totalBytes`, `percent`.
- `PluginUpdateService` (interface):

```java
public interface PluginUpdateService extends AutoCloseable {
    String defaultCatalogUrl();
    String getCatalogUrl();
    void setCatalogUrl(String url); // valida HTTPS, persiste e dispara verificação
    void start();                    // agenda verificação inicial/periódica
    CompletableFuture<Void> checkForUpdates(boolean manual);
    PluginUpdateStatus statusOf(String pluginId);
    Map<String, PluginUpdateStatus> statuses();
    void addListener(Consumer<PluginUpdateStatus> listener);
    void removeListener(Consumer<PluginUpdateStatus> listener);
    CompletableFuture<Void> update(String pluginId, Consumer<DownloadProgress> progress);
    CompletableFuture<Void> rollback(String pluginId, String targetVersion);
    List<String> rollbackVersions(String pluginId);
    @Override void close();
}
```

Contrato de notificação: listeners podem ser chamados fora da EDT (o core não
depende de Swing); a UI é responsável por `SwingUtilities.invokeLater`.

- `Plugin` (`com.dsg.nexusmod.osgi`): adicionar campo opcional `homepage` com
  getter/setter aditivo (sem alterar o construtor atual; manter compatibilidade
  com `Pf4jOSGiAdapter` e testes existentes).

## Fora de escopo
- HTTP, XML, download, disco, lock, PF4J, Swing.
- Qualquer alteração de comportamento de `PluginLoader`/`Pf4jOSGiAdapter`.

## Áreas previstas
`pf4j-common/src/main/java/com/dsg/nexusmod/updates/`,
`pf4j-common/.../osgi/Plugin.java`, `pf4j-common/pom.xml` (dependência
`junit-jupiter` com escopo `test`, se ainda não houver), testes em
`pf4j-common/src/test/java/com/dsg/nexusmod/updates/`.

## Plano de execução
1. Criar o enum de erros, exceção, records e interface do serviço.
2. Implementar `PluginVersion` com comparação SemVer completa.
3. Adicionar `homepage` opcional em `Plugin` de forma aditiva.
4. Criar testes JUnit 5 para `PluginVersion` e validar compilação dos módulos.

## Critérios de aceite
- `PluginVersion` ordena corretamente `1.10.0 > 1.9.0`, `1.0.0 > 1.0.0-beta`,
  `1.0.0-beta.2 < 1.0.0-beta.10`, ignora `+build`.
- Versões vazias/malformadas são rejeitadas com mensagem clara.
- `pf4j-common` não importa Swing, `osgi`, `ui-core` nem bibliotecas HTTP/XML.
- Construtores e assinaturas existentes permanecem compatíveis.

## Testes obrigatórios
- `PluginVersionTest`: igualdade, ordenação numérica, pre-release, build
  metadata, entradas inválidas (`""`, `"1.2"`, `"v1.0.0"`, `"1.0.0-"`).
- Teste de compilação do módulo e da suíte existente.
- Comandos ao final:

```bash
mvn -B -pl pf4j-common,osgi,ui-core -am test
mvn -B -DskipTests package
```

## Guardrails
- Apenas classes/contratos novos; nenhuma regra de negócio de rede ou disco.
- Não alterar a assinatura atual do construtor de `Plugin`.
- Não adicionar dependências em `pf4j-common` além da de teste JUnit.
- Atualizar `ESTADO.md` ao terminar e não iniciar a Fase 02.
