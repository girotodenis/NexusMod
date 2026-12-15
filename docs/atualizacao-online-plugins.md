# Atualização online de plugins via GitHub — Projeto de implementação

## 1. Objetivo

Permitir que o NexusMod mantenha seus plugins atualizados a partir de releases
publicadas no GitHub, oferecendo:

1. Verificação automática (e manual) de novas versões dos plugins instalados.
2. Marcação, na lista de plugins das configurações globais, de que existe uma
   nova versão disponível.
3. Atualização com um clique: download, validação, instalação e recarga do
   plugin sem reiniciar o aplicativo.
4. Rollback para a versão anterior quando ela estiver disponível localmente.

Os plugins continuam sendo JARs PF4J com `plugin.properties`; a distribuição
passa a ser feita por GitHub Releases + manifesto JSON versionado no GitHub.

Fora do escopo desta entrega (candidatos a evolução futura): catálogo/loja para
instalar plugins ainda não instalados, assinatura criptográfica dos JARs,
atualização do próprio aplicativo e rollback remoto de versões que não estejam
no cache local.

## 2. Situação atual do código

| Área | Arquivo | Comportamento atual |
| --- | --- | --- |
| Descritor do plugin | `plugin-*/src/main/resources/plugin.properties` | Contém `plugin.id`, `plugin.version`, `plugin.provider`, `plugin.description` e `plugin.class`. |
| Carregamento | `osgi/.../osgi/PluginLoader.java` | Monitora `plugins/` a cada 2 s, instala JARs novos e desinstala JARs removidos. |
| Instalação PF4J | `osgi/.../osgi/pf4j/Pf4jOSGiAdapter.java` | `installBundle` apaga o plugin existente com `deletePlugin`, carrega e inicia o novo. `uninstallBundle`, `disablePlugin` e `enablePlugin` já existem. |
| Modelo | `pf4j-common/.../osgi/Plugin.java` | Apenas `pluginId`, `versao`, `state`, `description`. |
| UI de plugins | `ui-core/.../settings/GlobalSettingsController.java` | Lista `availablePlugins()`, com botões Ativar/Desativar e Remover; não há verificação de versão. |
| Persistência | `SettingsService` (`SqliteSettingsService`) | Configurações chave/valor por namespace; já usado pelo PF4J (`system/plugins.disabled`). |
| Inicialização | `osgi/.../Main.java` | Cria `OsgiCore`/`Pf4jOSGiAdapter`, inicia `PluginLoader` e injeta serviços no `AppController` via `setAppServices`. |

Pontos de atenção identificados:

- `installBundle` chama `deletePlugin` sem parar/dispor o plugin em execução,
  o que é arriscado em substituição a quente (perda de estado, menus órfãos e
  vazamento de classloader).
- A comparação de versões está comentada em `Pf4jOSGiAdapter` e usava
  `String.compareTo`, incorreta para SemVer (`1.10.0` ficaria menor que
  `1.9.0`).
- O monitor de 2 segundos pode disputar com uma atualização feita em paralelo
  (arquivo temporário/removido no meio da troca).
- Não há dependência de HTTP/JSON no projeto; `java.net.http.HttpClient` já
  está disponível no JDK 25 e um parser JSON leve precisa ser adicionado.
- A versão do aplicativo não é exposta em runtime; será necessária uma fonte
  única (recurso filtrado no build ou propriedade do JAR).

## 3. Arquitetura proposta

```mermaid
flowchart LR
    subgraph GitHub
        IDX[plugins-index.json]
        REL[GitHub Releases<br/>plugin-*.jar]
    end

    subgraph NexusMod Core
        CLIENT[PluginRegistryClient]
        SVC[PluginUpdateService]
        DL[PluginDownloader]
        INST[PluginInstaller]
        BK[PluginBackupStore]
        OSGI[OSGiFramework / Pf4jOSGiAdapter]
        LOCK[PluginOperationLock]
        WATCH[PluginLoader]
    end

    subgraph UI
        GS[GlobalSettingsController<br/>PluginsPanel]
    end

    CLIENT -->|GET + ETag| IDX
    SVC --> CLIENT
    SVC --> DL --> REL
    SVC --> INST
    INST --> BK
    INST --> OSGI
    INST --> LOCK
    WATCH --> LOCK
    SVC -->|status/eventos| GS
    GS -->|verificar / atualizar / rollback| SVC
```

### Componentes

Todos os tipos públicos (interface + DTOs) ficam em `pf4j-common` no pacote
`com.dsg.nexusmod.updates`, porque `ui-core` depende de `pf4j-common` e não
pode depender de `osgi` (o módulo `osgi` depende de `ui-core`). A implementação
fica em `osgi` no mesmo pacote.

| Componente | Responsabilidade |
| --- | --- |
| `PluginUpdateService` (interface em `pf4j-common`, impl em `osgi`) | Orquestra verificação, atualização, rollback e publica o estado observável para a UI. |
| `PluginRegistryClient` | Baixa e valida o manifesto (`ETag`/`If-None-Match`, timeouts, limite de tamanho). |
| `PluginDownloader` | Baixa o JAR da release para o cache com progresso, timeout e limite de tamanho. |
| `PluginBackupStore` | Guarda, lista e expira versões anteriores; valida integridade dos backups. |
| `PluginInstaller` | Executa a troca transacional: para/dispõe, troca o JAR e instala/inicia, com compensação em falha. |
| `PluginOperationLock` | `ReentrantReadWriteLock` compartilhado entre `PluginLoader` (leitura/scan) e operações de update/rollback (escrita). |
| `PluginVersion` | Parser/comparador SemVer. |

### DTOs

```java
public record PluginRelease(
        String version,
        String minAppVersion,
        String sha256,
        long sizeBytes,
        String downloadUrl,
        String notes,
        Instant publishedAt) {}

public record PluginUpdateStatus(
        String pluginId,
        String installedVersion,
        String latestVersion,
        boolean updateAvailable,
        boolean canRollback,
        List<String> rollbackVersions,
        PluginRelease release,
        Instant lastCheckedAt,
        String error) {}
```

`PluginUpdateService` expõe, no mínimo:

```java
CompletableFuture<Void> checkForUpdates(boolean manual);
PluginUpdateStatus statusOf(String pluginId);
Map<String, PluginUpdateStatus> statuses();
void addListener(Consumer<PluginUpdateStatus> listener);
void removeListener(Consumer<PluginUpdateStatus> listener);
CompletableFuture<Void> update(String pluginId, Consumer<DownloadProgress> progress);
CompletableFuture<Void> rollback(String pluginId, String targetVersion);
```

`DownloadProgress` carrega `bytesRead`, `totalBytes` e `percent`.

## 4. Manifesto de plugins no GitHub

Arquivo `plugins-index.json` publicado no repositório central
`girotodenis/NexusMod-Plugins` (exemplo completo em
[`exemplos/github-plugins/plugins-index.json`](../exemplos/github-plugins/plugins-index.json)).

```json
{
  "schemaVersion": 1,
  "updatedAt": "2026-12-15T12:00:00Z",
  "plugins": [
    {
      "id": "renda-plugin",
      "name": "Renda",
      "description": "Módulo de controle de investimentos",
      "releases": [
        {
          "version": "1.2.0",
          "minAppVersion": "0.0.1",
          "publishedAt": "2026-12-15T12:00:00Z",
          "notes": "Correções e novo painel de ativos.",
          "sha256": "3f2a...64_hex_chars...",
          "sizeBytes": 48213,
          "downloadUrl": "https://github.com/girotodenis/NexusMod-Plugins/releases/download/renda-plugin-v1.2.0/plugin-renda-1.2.0.jar"
        }
      ]
    }
  ]
}
```

Regras:

- `schemaVersion` inteiro; o cliente rejeita versões desconhecidas.
- `plugins[].id` deve ser igual a `plugin.id` do descritor interno do JAR.
- `releases` ordenadas da mais nova para a mais antiga; a primeira compatível
  com o app é a versão candidata. Guardar as últimas 5 releases permite um
  rollback remoto futuro.
- `version` em SemVer (`MAJOR.MINOR.PATCH[-prerelease][+build]`).
- `minAppVersion` opcional (padrão `0.0.0`); releases incompatíveis não geram
  oferta de atualização.
- `sha256` obrigatório (64 caracteres hexadecimais minúsculos) e `sizeBytes`
  obrigatório; ambos validados antes de qualquer alteração em disco.
- `downloadUrl` deve usar `https://` e apontar para hosts permitidos
  (`github.com`, `objects.githubusercontent.com`, `raw.githubusercontent.com`,
  `api.github.com`). Redirecionamentos para outros hosts são recusados.
- `notes` e `name`/`description` são opcionais e apenas informativos na UI.

### URL de origem

- Padrão sugerido:
  `https://raw.githubusercontent.com/girotodenis/NexusMod-Plugins/main/plugins-index.json`.
- Alternativa recomendada se o repositório crescer: GitHub Pages
  (`https://girotodenis.github.io/NexusMod-Plugins/plugins-index.json`).
- Configurável por `-Dplugins.registry.url=...` ou pela configuração
  `system/plugins.registry.url` no `SettingsService`.
- Evitar depender da API REST de Releases para a verificação: o limite de 60
  requisições/hora sem autenticação pode bloquear usuários; o manifesto em
  `raw.githubusercontent.com`/Pages não tem esse limite.

## 5. Regras de versão e validação

1. **SemVer próprio** (`PluginVersion`) sem dependência externa:
   - compara `major`, `minor`, `patch` numericamente;
   - pré-release (`-beta.2`) é menor que a versão final;
   - metadado de build (`+abc`) é ignorado na comparação;
   - entradas inválidas são rejeitadas com erro de manifesto.
2. **Atualização disponível** quando
   `latest.version > installed.version` **e** `latest.minAppVersion <= appVersion`.
3. **Versão do app**: adicionar `app.version` filtrado pelo Maven (ou ler
   `Implementation-Version` do JAR do `osgi`), exposto em
   `com.dsg.nexusmod.osgi.AppInfo.VERSION`. Hoje o valor está apenas nos POMs.
4. **Validação do JAR baixado**, antes de tocar no plugin instalado:
   - tamanho igual a `sizeBytes` e dentro do limite global (ex.: 50 MB);
   - SHA-256 igual ao manifesto;
   - JAR é um ZIP válido e contém `plugin.properties`;
   - `plugin.id` e `plugin.version` internos iguais aos do manifesto;
   - a classe `plugin.class` existe no JAR;
   - nome do arquivo local é gerado pelo app (`plugin-<id>-<version>.jar`),
     nunca pelo nome vindo do servidor; `id` validado por `[a-z0-9._-]+`.
5. **Rollback** aceita apenas versões presentes em `plugin-backups/<id>/` e
   revalida `plugin.properties`/checksum do backup antes de instalar.
6. Plugin **desativado** pode ser atualizado: a troca ocorre sem iniciar e o
   estado desativado é preservado (continua registrado em `system/plugins.disabled`).

## 6. Armazenamento local

```text
${app.home}/
├── plugins/                         # monitorado pelo PluginLoader (*.jar)
├── plugin-cache/                    # downloads em andamento (não monitorado)
│   └── renda-plugin-1.2.0.jar.part
└── plugin-backups/                  # versões anteriores (não monitorado)
    └── renda-plugin/
        ├── 1.0.0/
        │   └── plugin-renda-1.0.0.jar
        └── metadata.json
```

- Cache e backups ficam **fora** de `plugins/` para não serem detectados como
  plugins válidos pelo PF4J nem pelo watcher de 2 s.
- Após o download e a validação, o JAR é movido com
  `Files.move(staging, destino, ATOMIC_MOVE, REPLACE_EXISTING)`; em sistemas de
  arquivos sem suporte a `ATOMIC_MOVE`, fazer fallback para `REPLACE_EXISTING`.
- `metadata.json` por plugin registra versão, data do backup, SHA-256 e nome do
  arquivo; ao detectar inconsistência entre metadata e arquivo, o backup é
  ignorado/removido.
- Retenção padrão: últimas 3 versões por plugin (`plugins.backup.keep`),
  apagando as mais antigas após cada atualização bem-sucedida.
- Downloads incompletos (`.part`) são removidos em falha e na inicialização.

## 7. Fluxo de verificação de atualizações

Disparadores:

- **Inicialização**: após a UI ficar visível e os plugins iniciais carregarem
  (atraso de ~2 s), em thread virtual/assíncrona; nunca na EDT.
- **Periódica**: agendador de thread virtual a cada 24 h
  (`plugins.update.intervalHours`), controlado por `plugins.update.autoCheck`.
- **Manual**: botão "Verificar atualizações" no painel de plugins.

Passos:

1. Garantir uma única verificação em andamento (`AtomicBoolean` /
   `CompletableFuture` compartilhada).
2. `PluginRegistryClient` faz `GET` no manifesto com
   `If-None-Match` do último `ETag` salvo em `system/plugins.registry.etag`.
   - `304 Not Modified` → mantém status atual e atualiza `lastCheckedAt`.
   - Timeout: 10 s conexão / 30 s leitura; tamanho máximo do manifesto 512 KB.
3. Faz parse e valida o schema; em erro, guarda `error` no status e registra
   log. Falha automática é silenciosa; falha na verificação manual gera aviso.
4. Para cada plugin instalado (`osgiService.availablePlugins()`), localiza o id
   no manifesto, escolhe a release mais recente compatível e monta
   `PluginUpdateStatus` (incluindo `rollbackVersions` do `PluginBackupStore`).
5. Atualiza o mapa interno e notifica os listeners com
   `SwingUtilities.invokeLater`; a lista de plugins é repintada.
6. Persistir `lastCheckedAt`/`etag` em `system/plugins.registry.lastCheckedAt`
   e `system/plugins.registry.etag`.

Regras de UX/notificação:

- Badge na linha do plugin: `Nova versão 1.2.0 disponível` e botão
  `Atualizar`.
- Notificação global opcional apenas uma vez por versão/plugin
  (`lastNotifiedVersion` persistido), para não incomodar a cada verificação.
- Se o plugin instalado for mais novo que o manifesto (build local/dev), não
  oferecer downgrade automático; apenas rollback manual.

## 8. Fluxo de atualização transacional

```mermaid
sequenceDiagram
    participant UI as GlobalSettingsController
    participant SVC as PluginUpdateService
    participant DL as PluginDownloader
    participant INST as PluginInstaller
    participant BK as PluginBackupStore
    participant OSGI as OSGiFramework
    UI->>SVC: update(pluginId, progress)
    SVC->>DL: baixar release para plugin-cache
    DL->>SVC: arquivo .part + bytes
    SVC->>SVC: validar SHA-256, tamanho e plugin.properties
    SVC->>INST: instalar(jarValidado, pluginId, versao)
    INST->>INST: adquirir PluginOperationLock (write)
    INST->>BK: copiar JAR atual para plugin-backups
    INST->>OSGI: stop + dispose, remover menus, unload
    INST->>INST: mover JAR novo para plugins/ (atômico)
    INST->>OSGI: installBundle(jar, iniciar = !desativado)
    INST-->>SVC: sucesso
    SVC-->>UI: atualizar status + recarregar menus/lista
```

Detalhamento:

1. **Pré-checagem**: status atual deve ter atualização disponível; bloqueia
   duplicidade (um update/rollback por vez por plugin, ou lock global de
   escrita). Confirmação ao usuário quando o plugin está ativo, avisando que
   ele será recarregado e telas abertas serão fechadas.
2. **Download**: para `plugin-cache/<id>-<version>.jar.part` usando
   `java.net.http.HttpClient` (`followRedirects(NORMAL)`, timeouts, limite de
   bytes enquanto escreve). O progresso é reportado à UI sem bloquear a EDT.
3. **Validação**: itens da seção 5. Em qualquer erro, apaga o `.part` e aborta
   sem tocar no plugin instalado.
4. **Trava**: adquire `PluginOperationLock` em modo escrita e pausa o
   `PluginLoader` (ou faz o watcher também adquirir leitura antes de cada
   varredura), evitando que ele veja a troca de arquivo no meio do processo.
5. **Backup**: copia o JAR atual para `plugin-backups/<id>/<versaoAtual>/`,
   grava metadata e confere que a cópia existe e tem o mesmo tamanho/hash.
6. **Remoção da versão atual**: captura se o plugin está ativo/desativado;
   se ativo, chama `stopBundle` (que dispara `OsgiPlugin.stop`);
   chama `fireLifecycle(..., OsgiPlugin::dispose)`; remove menus/controllers
   via `root.removeMenuByPlugin(id)`; remove do PF4J
   (`pluginManager.deletePlugin` + `unloadPlugin`); apaga o JAR antigo da
   pasta `plugins/`.
7. **Instalação**: move o JAR validado para `plugins/` com nome canônico e
   chama `installBundle(path, iniciar)` com `iniciar = !desativado`. O
   `installBundle` atual deve ser ajustado para parar/dispor antes de
   `deletePlugin` quando houver plugin existente, e para não iniciar um plugin
   desativado.
8. **Finalização**: recarrega os menus (`root.fireEvent("app.loadMenu", true)`
   ou listener de instalação), atualiza status/lista, aplica retenção de
   backups, apaga staging e libera a trava.
9. **Compensação em falha** (qualquer etapa após o passo 6):
   - se o plugin novo não carregou/iniciou, remover do PF4J o que tiver sido
     carregado;
   - restaurar o JAR de backup para `plugins/` e reinstalar/iniciar conforme o
     estado anterior;
   - restaurar o estado desativado se aplicável;
   - registrar erro com stacktrace e notificar o usuário;
   - nunca deixar o plugin ausente nem uma versão parcialmente instalada.

Pontos de compensação por etapa:

| Falha em | Efeito | Ação |
| --- | --- | --- |
| Download/validação | nada instalado foi alterado | apagar `.part`, informar erro |
| Criação do backup | plugin atual intacto | abortar, apagar staging |
| Parada/remoção do atual | plugin fora do PF4J | restaurar backup e reinstalar |
| Carga/início do novo | novo falhou | remover novo, restaurar backup, reinstalar |
| Recarga de menus | plugin já instalado | apenas logar e forçar `app.loadMenu` |

## 9. Fluxo de rollback

- Disponível quando `PluginBackupStore` encontra pelo menos um backup válido
  do mesmo plugin com versão diferente da instalada.
- Na linha do plugin, exibir `Voltar para <versão>` quando houver apenas um
  candidato, ou um seletor (`JComboBox`) com as versões disponíveis em ordem
  decrescente.
- Executa o mesmo pipeline transacional da seção 8, porém a origem é o JAR do
  backup (revalidado) e o JAR atualmente instalado também é copiado para
  `plugin-backups` antes da troca — assim o próprio rollback é reversível.
- Preserva o estado ativo/desativado e recarrega menus/controllers.
- Após rollback, como a versão instalada volta a ser menor que a última do
  manifesto, o badge de atualização volta a aparecer.
- Se não houver backup local, a opção não é exibida (rollback remoto via
  manifesto fica para uma fase futura).

## 10. Alterações previstas por módulo

### `pf4j-common`

- Novo pacote `com.dsg.nexusmod.updates`:
  - `PluginUpdateService`, `PluginUpdateStatus`, `PluginRelease`,
    `DownloadProgress`, `PluginUpdateException`.
  - `PluginVersion` (SemVer) — pode ficar aqui para ser reutilizado por
    plugins e core.
- `OSGiFramework`: adicionar operações necessárias para a troca segura
  (ex.: `Path pluginJarPath(String pluginId)` e
  `String replaceBundle(Path newJar, boolean start)` ou simplesmente
  `boolean isPluginStarted(String pluginId)`), preservando os métodos atuais
  para não quebrar plugins existentes.

### `osgi`

- Implementar `PluginUpdateService` e colaboradores:
  `PluginRegistryClient`, `PluginDownloader`, `PluginBackupStore`,
  `PluginInstaller`, `PluginOperationLock`, `AppInfo`.
- `PluginRegistryClient`: `HttpClient` + parser JSON. Adicionar dependência
  leve ao `osgi/pom.xml` (ex.: Gson) ou implementar parser mínimo restrito ao
  schema; preferência por Gson pela robustez.
- `PluginLoader`: coordenar cada varredura com `PluginOperationLock` em modo
  leitura e ignorar arquivos `.part`/diretórios internos; manter o
  comportamento de hot deploy atual.
- `Pf4jOSGiAdapter`:
  - corrigir `installBundle` para parar/dispor o plugin existente antes de
    `deletePlugin`;
  - expor estado ativo/desativado sem efeitos colaterais;
  - permitir instalação a partir de `Path` movido pelo instalador sem
    duplicar notificações;
  - garantir que `loadgetExtensions` não inicie plugin marcado como
    desativado.
- `Main`:
  - instanciar `PluginUpdateService` com `settingsService`, `osgiCore` e
    caminhos derivados de `APP_HOME`;
  - injetar no `AppController` junto com `osgiService`/`settingsService`;
  - agendar verificação inicial e periódica;
  - encerrar o scheduler em `stop()`/saída.
- `logback.xml`: os logs de update usam os loggers atuais
  (`com.dsg.nexusmod.updates...`), sem configuração extra.

### `ui-core`

- `AppController`:
  - armazenar `PluginUpdateService` (novo overload de `setAppServices` para
    manter compatibilidade);
  - passar o serviço para `GlobalSettingsController`.
- `GlobalSettingsController`:
  - `PluginsPanel`: botão "Verificar atualizações" (estado "Verificando..."
    e disabled durante a requisição), integração com `statuses()`;
  - `PluginRow`: badge "Nova versão X disponível", botão "Atualizar" com
    confirmação e diálogo/barra de progresso, botão "Voltar para X" quando
    `canRollback`;
  - assinatura de listener em `onInit`/`onChage` e remoção em `onHide`, para
    não manter a tela viva (seguir o padrão de referências fracas e limpeza
    já usado no projeto);
  - tratamento de erros com `JOptionPane` + `root.addNotification(...)`;
  - após update/rollback: `reloadMenus()`, `pluginsPanel.refresh()`, e
    atualização do painel de sistema se visível.

### Dependências e build

- `osgi/pom.xml`: adicionar biblioteca JSON (Gson) em `compile`; o
  `dist` já empacota as dependências de `osgi` em `lib/`.
- Nenhuma mudança no formato de `plugin.properties` dos plugins existentes.

## 11. Configurações

| Chave | Padrão | Descrição |
| --- | --- | --- |
| `system/plugins.registry.url` | URL raw do manifesto em `NexusMod-Plugins` | Origem do manifesto (sobrescrita por `-Dplugins.registry.url`). |
| `system/plugins.update.autoCheck` | `true` | Habilita verificação na inicialização e periódica. |
| `system/plugins.update.intervalHours` | `24` | Intervalo da verificação periódica. |
| `system/plugins.backup.keep` | `3` | Quantidade de versões anteriores mantidas por plugin. |
| `system/plugins.registry.etag` | vazio | `ETag` do último manifesto baixado (interno). |
| `system/plugins.registry.lastCheckedAt` | vazio | Timestamp ISO da última verificação bem-sucedida (interno). |
| `system/plugins.update.lastNotified.<pluginId>` | vazio | Última versão notificada (interno). |

## 12. Segurança e confiabilidade

- Somente HTTPS; validar hosts após redirecionamentos.
- Checksum SHA-256 obrigatório e validação estrutural do JAR antes de qualquer
  alteração.
- Limites: manifesto ≤ 512 KB, JAR ≤ 50 MB, timeouts de conexão/leitura e
  limite incremental durante o download.
- Nunca derivar caminho de arquivo diretamente do manifesto sem sanitizar o
  `plugin.id` e gerar o nome local no app.
- Escrita atômica de backups, staging e manifesto local; limpeza de `.part`.
- Trava de operação para impedir corrida entre watcher, update e rollback.
- Toda chamada de rede fora da EDT; atualizações de UI sempre via
  `SwingUtilities.invokeLater`.
- Em falha, compensar para restaurar exatamente a versão/estado anterior.
- Recuperação pós-crash (fase de endurecimento): na inicialização, limpar
  `plugin-cache/` e detectar `.pending-update.json` para concluir ou restaurar
  o backup.
- Não usar a API REST do GitHub no caminho crítico para evitar rate limit.

## 13. Plano de implementação

### Fase 0 — Publicação dos plugins no GitHub
- [ ] Criar o repositório `girotodenis/NexusMod-Plugins` usando o template em
      [`exemplos/github-plugins/`](../exemplos/github-plugins/README.md).
- [ ] Publicar as versões atuais (`plugin-renda`, `plugin-teste`) como GitHub
      Releases e gerar o `plugins-index.json` inicial.

### Fase 1 — Modelo, versão e cliente do manifesto
- [ ] `PluginVersion` com comparação SemVer + testes.
- [ ] DTOs e interface `PluginUpdateService` em `pf4j-common`.
- [ ] `PluginRegistryClient` com `HttpClient`, `ETag`, timeouts e limite de
      tamanho + testes com `com.sun.net.httpserver.HttpServer`.
- [ ] `AppInfo.VERSION` exposto a partir do build.

### Fase 2 — Armazenamento, download e instalação transacional
- [ ] `PluginBackupStore` (salvar, listar, validar, expirar).
- [ ] `PluginDownloader` com progresso, hash incremental e validação do JAR.
- [ ] `PluginOperationLock` e ajustes em `PluginLoader`/`Pf4jOSGiAdapter`.
- [ ] `PluginInstaller` com atualização e compensação em falha + testes de
      integração com diretório `app.home` temporário.

### Fase 3 — Serviço de atualização e UI
- [ ] Implementação de `PluginUpdateService` (verificação manual/periódica,
      cache de status, listeners, persistência).
- [ ] Wiring em `Main` e `AppController`.
- [ ] `GlobalSettingsController`: botão Verificar, badge e botão Atualizar,
      progresso, confirmação e notificações.

### Fase 4 — Rollback
- [ ] Cálculo de versões de rollback no status.
- [ ] Botão/seletor de rollback na UI reutilizando o pipeline transacional.
- [ ] Retenção e limpeza de backups.

### Fase 5 — Endurecimento e validação
- [ ] Recuperação pós-crash, logs e mensagens de erro amigáveis.
- [ ] Matriz de testes manuais e ajustes de documentação (README).

## 14. Testes e critérios de aceite

### Testes automatizados sugeridos

- **Unitários**:
  - `PluginVersion`: `1.10.0 > 1.9.0`, `1.0.0-beta < 1.0.0`,
    build metadata ignorado, entradas inválidas.
  - `PluginRegistryClient`: manifesto válido, `304`, JSON inválido, schema
    desconhecido, timeout, tamanho excedido.
  - Validação de JAR: hash divergente, tamanho divergente, `plugin.id`/versão
    divergentes, ZIP inválido, `plugin.class` ausente.
  - `PluginBackupStore`: retenção, metadata inconsistente, restauração.
  - `PluginInstaller`: falha injetada em cada etapa garante restauração da
    versão anterior.
- **Integração** (HTTP local + `app.home` temporário + JARs de fixture):
  - atualizar plugin ativo: para, dispõe, remove menus, instala nova versão e
    inicia;
  - atualizar plugin desativado: troca JAR e mantém `DISABLED`;
  - rollback restaura versão anterior e permite reatualizar;
  - falha de download/hash mantém a versão instalada intacta;
  - verificação offline não quebra a inicialização.

### Critérios de aceite

1. Ao abrir Configurações → Plugins, plugins com versão nova no manifesto
   exibem badge e botão Atualizar.
2. Clicar em Atualizar baixa o JAR da release, valida SHA-256/descritor,
   substitui o plugin e recarrega seus menus sem reiniciar o app.
3. O plugin atualizado reporta a nova versão na lista e permanece no mesmo
   estado ativo/desativado.
4. Após atualização bem-sucedida, o plugin exibe a opção de voltar à versão
   anterior; o rollback restaura a versão antiga funcional.
5. Falha de rede, manifesto ou arquivo corrompido não deixa o plugin ausente
   nem corrompido.
6. Verificação manual e automática funcionam sem travar a interface.
7. `mvn test` cobre os cenários automatizados das seções acima e passa.

## 15. Riscos e mitigação

| Risco | Mitigação |
| --- | --- |
| Corrida entre watcher de 2 s e a troca de JAR | `PluginOperationLock` compartilhado e staging fora de `plugins/`. |
| Arquivo JAR travado no Windows ao remover | Parar/dispor e descarregar o plugin antes de apagar; fechar streams; tratar `IOException` com mensagem clara. |
| Vazamento de classloader/menus antigos | `stop`/`dispose` antes da troca, `removeMenuByPlugin`, recarregar menus e validar com navegações repetidas e tela de sistema. |
| Rate limit da API do GitHub | Manifesto estático em `raw.githubusercontent.com`/GitHub Pages em vez da API REST. |
| Manifesto/JAR adulterado | HTTPS, allowlist de hosts, SHA-256 obrigatório, validação de `plugin.properties` e tamanho. |
| App offline | Verificação falha silenciosa no modo automático; última versão instalada segue funcionando; rechecagem no próximo ciclo. |
| Incompatibilidade plugin/app | Campo `minAppVersion` no manifesto e filtragem antes de oferecer atualização. |
