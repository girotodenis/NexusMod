# Atualização online de plugins via GitHub Pages — Projeto de implementação

## 1. Objetivo

Permitir que o NexusMod mantenha seus plugins atualizados a partir de
publicações no GitHub, oferecendo:

1. Verificação automática (e manual) de novas versões dos plugins instalados.
2. Marcação, na lista de plugins das configurações globais, de que existe uma
   nova versão disponível.
3. Atualização com um clique: download, validação, instalação e recarga do
   plugin sem reiniciar o aplicativo.
4. Rollback para a versão anterior quando ela estiver disponível localmente.

### Modelo de publicação

- **Um repositório Git por plugin** (ex.: `girotodenis/plugin-renda`).
- Cada repositório de plugin publica seu conteúdo em **GitHub Pages**
  (ex.: `https://girotodenis.github.io/plugin-renda/`), incluindo o
  JAR da versão e uma página/metadados do plugin.
- Cada plugin conhece sua própria URL de GitHub Pages no descritor
  (`plugin.homepage` em `plugin.properties`).
- Um **repositório central de catálogo**
  (ex.: `girotodenis/nexusmod-plugins-index`) publica via GitHub Pages um
  arquivo **XML** (`plugins.xml`) listando os plugins com nome, versão e
  descrição (além de campos opcionais de atualização).
- A URL desse XML fica configurável nas configurações globais do aplicativo e
  pode ser alterada pelo usuário.

O catálogo também lista os plugins publicados que ainda não estão instalados
(em **Configurações → Plugins**, seção **Plugins disponíveis no catálogo**),
permitindo baixar e instalar a versão publicada mesmo quando o aplicativo inicia
sem nenhum plugin; a instalação usa o mesmo download validado (HTTPS/SHA-256),
validação estrutural do JAR, lock e hooks de UI da atualização.

Fora do escopo desta entrega (candidatos a evolução futura): assinatura
criptográfica dos JARs, atualização do próprio aplicativo e rollback remoto de
versões que não estejam no cache local.

> **Plano de execução por fases:** os planos numerados, testáveis e executáveis
> em sessões separadas estão em
> [`docs/planos/atualizacao-online-plugins/`](planos/atualizacao-online-plugins/README.md),
> com controle de handoff em
> [`ESTADO.md`](planos/atualizacao-online-plugins/ESTADO.md) e a skill de
> execução em
> [`.github/skills/executar-plano-atualizacao-online/SKILL.md`](../.github/skills/executar-plano-atualizacao-online/SKILL.md).

## 2. Situação anterior do código (referência histórica)

> Estado anterior ao início da implementação. O resultado entregue está nas
> seções 3–12; o roteiro executado e os testes de cada fase estão em
> [`docs/planos/atualizacao-online-plugins/ESTADO.md`](planos/atualizacao-online-plugins/ESTADO.md).

| Área | Arquivo | Comportamento atual |
| --- | --- | --- |
| Descritor do plugin | `plugin-*/src/main/resources/plugin.properties` | Contém `plugin.id`, `plugin.version`, `plugin.provider`, `plugin.description` e `plugin.class`. |
| Carregamento | `osgi/.../osgi/PluginLoader.java` | Monitora `plugins/` a cada 2 s, instala JARs novos e desinstala JARs removidos. |
| Instalação PF4J | `osgi/.../osgi/pf4j/Pf4jOSGiAdapter.java` | `installBundle` apaga o plugin existente com `deletePlugin`, carrega e inicia o novo. `uninstallBundle`, `disablePlugin` e `enablePlugin` já existem. |
| Modelo | `pf4j-common/.../osgi/Plugin.java` | Apenas `pluginId`, `versao`, `state`, `description`. |
| UI de plugins | `ui-core/.../settings/GlobalSettingsController.java` | Lista `availablePlugins()`, com botões Ativar/Desativar e Remover; não há verificação de versão nem configuração de URL de catálogo. |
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
- Não há dependência de HTTP no projeto; `java.net.http.HttpClient` já está no
  JDK 25. Para XML, o próprio JDK possui DOM/SAX (`javax.xml.parsers`), sem
  necessidade de biblioteca externa.
- A versão do aplicativo não é exposta em runtime; será necessária uma fonte
  única (recurso filtrado no build ou propriedade do JAR).

## 3. Arquitetura proposta

```mermaid
flowchart LR
    subgraph GitHubPages["GitHub Pages"]
        CAT[plugins.xml no repo de catálogo]
        P1["plugin-renda/<br/>releases/*.jar"]
        P2["nexusmod-plugin-teste/<br/>releases/*.jar"]
    end

    subgraph NexusModCore["NexusMod Core"]
        CLIENT[PluginCatalogClient]
        SVC[PluginUpdateService]
        DL[PluginDownloader]
        INST[PluginInstaller]
        BK[PluginBackupStore]
        OSGI[OSGiFramework / Pf4jOSGiAdapter]
        LOCK[PluginOperationLock]
        WATCH[PluginLoader]
    end

    subgraph UI
        GS[GlobalSettingsController<br/>PluginsPanel + URL do catálogo]
    end

    CLIENT -->|GET + ETag| CAT
    SVC --> CLIENT
    SVC --> DL
    DL --> P1
    DL --> P2
    SVC --> INST
    INST --> BK
    INST --> OSGI
    INST --> LOCK
    WATCH --> LOCK
    SVC -->|status/eventos| GS
    GS -->|URL do XML / verificar / atualizar / rollback| SVC
```

### Componentes

Todos os tipos públicos (interface + DTOs) ficam em `pf4j-common` no pacote
`com.dsg.nexusmod.updates`, porque `ui-core` depende de `pf4j-common` e não
pode depender de `osgi` (o módulo `osgi` depende de `ui-core`). A implementação
fica em `osgi` no mesmo pacote.

| Componente | Responsabilidade |
| --- | --- |
| `PluginUpdateService` (interface em `pf4j-common`, impl em `osgi`) | Orquestra verificação, atualização, rollback e publica o estado observável para a UI. |
| `PluginCatalogClient` | Baixa e valida o catálogo XML (`ETag`/`If-None-Match`, timeouts, limite de tamanho, parser XML seguro). |
| `PluginDownloader` | Baixa o JAR indicado pelo catálogo para o cache com progresso, timeout e limite de tamanho. |
| `PluginBackupStore` | Guarda, lista e expira versões anteriores; valida integridade dos backups. |
| `PluginInstaller` | Executa a troca transacional: para/dispõe, troca o JAR e instala/inicia, com compensação em falha. |
| `PluginOperationLock` | `ReentrantReadWriteLock` compartilhado entre `PluginLoader` (leitura/scan) e operações de update/rollback (escrita). |
| `PluginVersion` | Parser/comparador SemVer. |
| `PluginUpdateSettings` / `PluginUpdateUrls` | Configurações persistidas e validação HTTPS/allowlist de URLs. |
| `PluginUpdatePaths` | Diretórios `plugins/`, `plugin-cache/` e `plugin-backups/` derivados de `app.home`. |
| `PluginArtifactValidator` | Validação de tamanho, SHA-256, ZIP/JAR, `plugin.properties` e `plugin.class`. |
| `PluginUpdateRecovery` | Recuperação pós-crash pelo marcador `pending-update.properties` antes do monitoramento de plugins. |
| `PluginUpdateMaintenance` | Limpeza de temporários, remoção de backups corrompidos e retenção no startup. |
| `PluginUpdateNotificationTracker` (`ui-core`) | Notificação global única por plugin/versão via `SettingsService`. |

### DTOs

```java
public record PluginRelease(
        String pluginId,
        String version,
        String minAppVersion,
        String pageUrl,
        String downloadUrl,
        String sha256,
        long sizeBytes,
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

## 4. Publicação no GitHub Pages

### 4.1 Repositório de cada plugin

Exemplo: `girotodenis/plugin-renda`.

GitHub Pages (Source = GitHub Actions) publica o site em:

```text
https://girotodenis.github.io/plugin-renda/
```

Conteúdo publicado:

```text
/
├── index.html                                  # página informativa do plugin
├── plugin.xml                                  # metadados da versão atual (opcional/futuro)
├── SHA256SUMS.txt
└── releases/
    └── renda-plugin-1.0.0.jar                  # JAR PF4J gerado pelo build
```

No descritor interno do JAR (`plugin.properties`) o plugin declara sua própria
URL de Pages:

```properties
plugin.id=renda-plugin
plugin.version=1.0.0
plugin.provider=Tela Renda Provider
plugin.description=Modulo de controle de investimentos
plugin.class=com.dsg.nexusmod.renda.RendaActivator
plugin.homepage=https://girotodenis.github.io/plugin-renda/
```

`plugin.homepage` é opcional no PF4J (propriedade extra ignorada pelo
carregador), mas permite que o plugin e a UI conheçam sua origem. O template
completo está em
[`exemplos/github-plugins/plugin-repo/`](../exemplos/github-plugins/plugin-repo/README.md).

Regras de publicação do plugin:

- Publicar em tag SemVer (`v1.2.0`) e validar que `plugin.version` é igual à
  versão da tag.
- O workflow compila com Maven, valida o JAR, calcula SHA-256/tamanho, gera o
  site e faz deploy no GitHub Pages.
- Versão publicada é imutável: não sobrescrever o JAR da mesma versão; uma
  correção gera nova versão.
- O nome do arquivo publicado é sempre
  `releases/<plugin.id>-<version>.jar` (ex.:
  `releases/renda-plugin-1.0.0.jar`).

### 4.2 Repositório central do catálogo XML

Exemplo: `girotodenis/nexusmod-plugins-index`, publicado via GitHub Pages em:

```text
https://girotodenis.github.io/nexusmod-plugins-index/plugins.xml
```

O catálogo guarda apenas os dados de descoberta de cada plugin:

```xml
<?xml version="1.0" encoding="UTF-8"?>
<plugins schemaVersion="2">
  <updatedAt>2026-12-15T12:00:00Z</updatedAt>

  <plugin id="renda-plugin">
    <name>Renda</name>
    <description>Módulo de controle de investimentos</description>
    <url>https://girotodenis.github.io/plugin-renda/</url>
  </plugin>

  <plugin id="teste-plugin">
    <name>Teste</name>
    <description>Tela teste com ícones padrões do sistema</description>
    <url>https://girotodenis.github.io/nexusmod-plugin-teste/</url>
  </plugin>
</plugins>
```

Regras do catálogo:

- `schemaVersion` inteiro; o cliente aceita `1` (legado, metadados inline) e
  `2` (apenas descoberta) e rejeita versões desconhecidas.
- `<plugin id="...">` deve ser igual a `plugin.id` do descritor interno do JAR.
- `<name>` e `<description>` são exibidos na lista de plugins.
- `<url>` é a URL da GitHub Pages do plugin; obrigatória. O app consulta
  `<url>plugin.xml` para obter os metadados da versão publicada.

Os campos de release (`version`, `downloadUrl`, `sha256`, `sizeBytes`,
`minAppVersion`, `notes`, `publishedAt`) ficam no `plugin.xml` gerado pelo
repositório do próprio plugin. Assim, publicar uma atualização exige apenas um
deploy do plugin, sem alterar o catálogo central.

Exemplo de `<url>plugin.xml`:

```xml
<?xml version="1.0" encoding="UTF-8"?>
<plugin id="renda-plugin" homepage="https://girotodenis.github.io/plugin-renda/">
  <name>Renda</name>
  <version>1.0.0</version>
  <description>Módulo de controle de investimentos</description>
  <release version="1.0.0" publishedAt="2026-12-15T12:00:00Z">
    <downloadUrl>https://girotodenis.github.io/plugin-renda/releases/renda-plugin-1.0.0.jar</downloadUrl>
    <sha256>3f2a8c1d4e5b6a7980c1d2e3f4a5b6c7d8e9f0a1b2c3d4e5f6a7b8c9d0e1f2a3</sha256>
    <sizeBytes>48213</sizeBytes>
    <minAppVersion>0.0.1</minAppVersion>
    <notes>Correções e novo painel de ativos.</notes>
  </release>
</plugin>
```

- `version` é obrigatória (SemVer) e define a versão mais recente do plugin.
- `<downloadUrl>` é opcional: quando ausente, o app monta
  `<url>releases/<id>-<version>.jar`. Quando presente, deve ser HTTPS e
  apontar para um host permitido (`*.github.io`, `github.com`,
  `objects.githubusercontent.com`, `raw.githubusercontent.com`).
- `<sha256>` (64 hex minúsculos) e `<sizeBytes>` são obrigatórios.
- `<minAppVersion>` é opcional (padrão `0.0.0`); versões acima da versão do app
  não são oferecidas.
- `<notes>` e `publishedAt` são opcionais e informativos.
- O `id` do `plugin.xml` precisa corresponder ao plugin do catálogo.

Dependências entre plugins são declaradas no descritor interno do JAR
(`plugin.dependencies`), no formato do PF4J (`id`, `id@>=1.0.0` e `id?` para
opcional). Ao instalar um plugin do catálogo, o app lê esse descritor, procura
no catálogo as dependências obrigatórias ausentes e as instala recursivamente
(da folha para a raiz) antes do plugin solicitado. Dependência obrigatória
ausente do catálogo, versão incompatível ou ciclo encerram a instalação com
erro; dependências opcionais ausentes são ignoradas.

O template completo está em
[`exemplos/github-plugins/indice-repo/`](../exemplos/github-plugins/indice-repo/README.md).

### 4.3 URL configurável no aplicativo

- Padrão: `https://6271798ma.com.br/plugins.xml`.
- Configurável em **Configurações → Plugins** por um campo "URL do catálogo
  XML" com botões Salvar e Restaurar padrão. Ao salvar, valida HTTPS e URL
  bem-formada, persiste no `SettingsService` e dispara nova verificação.
- Também sobrescrevível por `-Dplugins.catalog.url=...` (precedência:
  propriedade do sistema > configuração persistida > padrão).
- Chave persistida: `system/plugins.catalog.url`.
- Cache HTTP usa `ETag` em `system/plugins.catalog.etag`; alteração da URL
  zera `etag`/`lastCheckedAt`.

Por que não usar a API REST de Releases para verificar: o limite de 60
requisições/hora sem autenticação pode bloquear usuários. O XML no GitHub
Pages é estático e não tem esse limite (observar o cache de CDN do Pages, que
pode levar alguns minutos para propagar uma alteração).

## 5. Regras de versão e validação

1. **SemVer próprio** (`PluginVersion`) sem dependência externa:
   - compara `major`, `minor`, `patch` numericamente;
   - pré-release (`-beta.2`) é menor que a versão final;
   - metadado de build (`+abc`) é ignorado na comparação;
   - entradas inválidas são rejeitadas com erro de catálogo.
2. **Atualização disponível** quando
   `catalog.version > installed.version` **e** `minAppVersion <= appVersion`.
3. **Versão do app**: adicionar `app.version` filtrado pelo Maven (ou ler
   `Implementation-Version` do JAR do `osgi`), exposto em
   `com.dsg.nexusmod.osgi.AppInfo.VERSION`. Hoje o valor está apenas nos POMs.
4. **Validação do JAR baixado**, antes de tocar no plugin instalado:
   - tamanho igual a `sizeBytes` e dentro do limite global (ex.: 50 MB);
   - SHA-256 igual ao `<sha256>` do catálogo/metadados do plugin;
   - JAR é um ZIP válido e contém `plugin.properties`;
   - `plugin.id` e `plugin.version` internos iguais aos do XML;
   - a classe `plugin.class` existe no JAR;
   - se `plugin.homepage` existir no descritor, ele é registrado na UI (não é
     usado para derivar URL de download — a fonte é o `plugin.xml` do plugin);
   - nome do arquivo local é gerado pelo app (`<id>-<version>.jar`),
     nunca pelo nome vindo do servidor; `id` validado por `[a-z0-9._-]+`.
5. **Rollback** aceita apenas versões presentes em `plugin-backups/<id>/` e
   revalida `plugin.properties`/checksum do backup antes de instalar. As
   versões antigas publicadas na Pages do plugin não são pré-requisito para o
   MVP.
6. Plugin **desativado** pode ser atualizado: a troca ocorre sem iniciar e o
   estado desativado é preservado (continua registrado em
   `system/plugins.disabled`).

## 6. Armazenamento local

```text
${app.home}/
├── plugins/                         # monitorado pelo PluginLoader (*.jar)
├── plugin-cache/                    # downloads em andamento (não monitorado)
│   └── renda-plugin-1.0.0.jar.part
└── plugin-backups/                  # versões anteriores (não monitorado)
    └── renda-plugin/
        ├── pending-update.properties   # marcador transitório de update/rollback
        └── 1.0.0/
            ├── renda-plugin-1.0.0.jar
            └── metadata.properties
```

- Cache e backups ficam **fora** de `plugins/` para não serem detectados como
  plugins válidos pelo PF4J nem pelo watcher de 2 s.
- Após o download e a validação, o JAR é movido com
  `Files.move(staging, destino, ATOMIC_MOVE, REPLACE_EXISTING)`; em sistemas de
  arquivos sem suporte a `ATOMIC_MOVE`, fazer fallback para `REPLACE_EXISTING`.
- `metadata.properties` por versão registra `version`, `fileName`, `sha256`,
  `sizeBytes`, `backedUpAt` e `originalFileName`; ao detectar inconsistência
  entre metadata e arquivo, o backup é ignorado/removido.
- Retenção padrão: últimas 3 versões por plugin (`plugins.backup.keep`,
  aceito entre 1 e 20), apagando as mais antigas após cada atualização
  bem-sucedida e também na manutenção de inicialização.
- Downloads incompletos (`.part`/`.tmp`) são removidos em falha e na
  inicialização por `PluginUpdateMaintenance`.
- O marcador `plugin-backups/<pluginId>/pending-update.properties` registra
  `pluginId`, `previousVersion`, `targetVersion`, `stagedJar` e `step` antes da
  troca e é removido no sucesso ou na compensação; na inicialização,
  `PluginUpdateRecovery` conclui ou restaura a transação antes do
  `PluginLoader.startMonitoring`.

## 7. Fluxo de verificação de atualizações

Disparadores:

- **Inicialização**: após a UI ficar visível e os plugins iniciais carregarem
  (atraso de ~2 s), em thread virtual/assíncrona; nunca na EDT.
- **Periódica**: agendador de thread virtual a cada 24 h
  (`plugins.update.intervalHours`), controlado por `plugins.update.autoCheck`.
- **Manual**: botão "Verificar atualizações" no painel de plugins.
- **Ao salvar nova URL do catálogo**: verificação manual imediata.

Passos:

1. Garantir uma única verificação em andamento (`AtomicBoolean` /
   `CompletableFuture` compartilhada).
2. Resolver URL efetiva do catálogo (propriedade do sistema → configuração →
   padrão) e fazer `GET` com `If-None-Match` do último `ETag` salvo em
   `system/plugins.catalog.etag`.
   - `304 Not Modified` → reaproveita o catálogo em cache, mas ainda relê os
     `plugin.xml` dos plugins para detectar atualizações.
   - Timeout: 10 s conexão / 30 s leitura; tamanho máximo de cada XML 256 KB.
3. Fazer parse do XML com `DocumentBuilderFactory` configurado de forma segura:
   `disallow-doctype-decl`, desabilitar entidades externas/`XInclude` e
   `FEATURE_SECURE_PROCESSING` (evita XXE e ataques de expansão). Validar
   `schemaVersion`, campos obrigatórios, SemVer e limites.
4. Para cada plugin do catálogo, baixar `<url>plugin.xml` (com `ETag` próprio em
   cache) e montar o `PluginRelease` com versão, download, checksum, tamanho,
   `minAppVersion`, notas e data de publicação. Falha em um plugin não impede
   os demais. Depois, para cada plugin instalado
   (`osgiService.availablePlugins()`), localiza o `id` no catálogo, compara
   versões e monta `PluginUpdateStatus` (incluindo `rollbackVersions` do
   `PluginBackupStore`).
5. Atualiza o mapa interno e notifica os listeners com
   `SwingUtilities.invokeLater`; a lista de plugins é repintada.
6. Persistir `lastCheckedAt`/`etag` em `system/plugins.catalog.lastCheckedAt`
   e `system/plugins.catalog.etag`.

Regras de UX/notificação:

- Badge na linha do plugin: `Nova versão 1.2.0 disponível` e botão
  `Atualizar`.
- Exibir a origem do plugin (`plugin.homepage` do descritor ou `<url>` do
  catálogo) como link/informação na linha.
- Notificação global única por plugin/versão: o listener de
  `GlobalSettingsController` consulta `PluginUpdateNotificationTracker`
  (`SettingsService`, namespace `system`, chave
  `system/plugins.update.lastNotified.<pluginId>`) e dispara
  `root.addNotification("Nova versão X do plugin Y disponível", INFO)` apenas
  quando a versão é nova; falha ao persistir a marcação não impede a UI.
- Se o plugin instalado for mais novo que o catálogo (build local/dev), não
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
    SVC->>DL: baixar JAR (downloadUrl do XML ou convenção)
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
   `java.net.http.HttpClient` (redirecionamentos seguidos manualmente até 5
   saltos, revalidando cada `Location` contra HTTPS/allowlist, timeouts e
   limite de bytes enquanto escreve). O progresso é reportado à UI sem
   bloquear a EDT.
3. **Validação**: itens da seção 5. Em qualquer erro, apaga o `.part` e aborta
   sem tocar no plugin instalado.
4. **Trava**: adquire `PluginOperationLock` em modo escrita e pausa o
   `PluginLoader` (ou faz o watcher também adquirir leitura antes de cada
   varredura), evitando que ele veja a troca de arquivo no meio do processo.
5. **Backup e marcador**: copia o JAR atual para
   `plugin-backups/<id>/<versaoAtual>/`, grava `metadata.properties` e confere
   que a cópia existe e tem o mesmo tamanho/hash; em seguida grava
   `pending-update.properties` antes de remover a versão atual.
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
8. **Finalização**: confirma o plugin na versão alvo, recarrega os menus
   (`root.fireEvent("app.loadMenu", true)` ou listener de instalação), remove
   o marcador pendente, atualiza status/lista, aplica retenção de backups,
   apaga staging e libera a trava.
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
- Após rollback, como a versão instalada volta a ser menor que a do catálogo,
  o badge de atualização volta a aparecer.
- Se não houver backup local, a opção não é exibida (rollback remoto via
  GitHub Pages fica para uma fase futura).

## 10. Alterações implementadas por módulo

### `pf4j-common`

- Pacote `com.dsg.nexusmod.updates`: `PluginUpdateService`,
  `PluginUpdateStatus`, `PluginRelease`, `DownloadProgress`,
  `PluginUpdateErrorCode`, `PluginUpdateException` e `PluginVersion` (SemVer).
- `AppInfo.VERSION` exposto a partir do build (sobrescrevível por
  `-Dapp.version`).
- `Plugin` (DTO de runtime): campo aditivo `homepage` lido de
  `plugin.properties` para exibição na UI.

### `osgi`

- Implementação de `PluginUpdateService` (`DefaultPluginUpdateService`) e
  colaboradores em `com.dsg.nexusmod.updates`: `PluginUpdateSettings`,
  `PluginUpdateUrls`, `PluginCatalog`, `CatalogFetchResult`,
  `PluginCatalogParser`, `PluginCatalogClient`, `PluginUpdatePaths`,
  `BackupInfo`, `PluginBackupStore`, `PluginArtifactMetadata`,
  `PluginArtifactValidator`, `PluginDownloader`, `PluginUpdateRecovery`,
  `PluginUpdateMaintenance`, `PluginOperationLock`, `PluginUiHooks`,
  `PluginWatcherSync`, `UpdateResult` e `PluginInstaller`.
- `PluginCatalogParser` usa `DocumentBuilderFactory` seguro (sem
  DOCTYPE/entidades externas/XInclude, `FEATURE_SECURE_PROCESSING`).
- `PluginDownloader` faz redirecionamentos manuais com revalidação de HTTPS e
  allowlist, streaming para `.part`, hash SHA-256 incremental e limite de
  bytes.
- `PluginLoader` coordena cada varredura com `PluginOperationLock` em modo
  leitura e sincroniza instalações externas via `PluginWatcherSync`.
- `Pf4jOSGiAdapter`: `installBundle` para/dispõe o plugin existente antes de
  substituir; estado desativado é preservado e plugins desativados não são
  iniciados; `Plugin.homepage` é preenchido.
- `Main`: executa `PluginUpdateRecovery.recover(...)` e
  `PluginUpdateMaintenance.run(backupKeep)` antes de
  `PluginLoader.startMonitoring`; cria o serviço de atualização com caminhos
  derivados de `APP_HOME`, injeta em `AppController` e encerra o scheduler na
  saída.
- `logback.xml`: logs usam os loggers atuais (`com.dsg.nexusmod.updates...`),
  sem configuração extra.

### `ui-core`

- `AppController`: armazena `PluginUpdateService` via overload aditivo de
  `setAppServices` e repassa para `GlobalSettingsController`.
- `PluginUpdateUiModel`: modelo puro de badge, botão Atualizar, versão e
  candidatos/labels de rollback.
- `PluginUpdateNotificationTracker`: notificação única por plugin/versão em
  `SettingsService` (`system/plugins.update.lastNotified.<pluginId>`).
- `GlobalSettingsController`:
  - `PluginsPanel`: URL do catálogo + Salvar/Restaurar padrão, Verificar
    atualizações e integração com `statuses()`.
  - `PluginRow`: badge "Nova versão X disponível", botão **Origem**,
    **Atualizar** com confirmação/progresso e **Voltar para X**/seletor de
    rollback.
  - listener registrado em `onInit`/`onChage` e removido em
    `onHide`/`onDispose`, com refresh e notificação única via
    `SwingUtilities.invokeLater`;
  - tratamento de erros com `JOptionPane` + `root.addNotification(...)`.

### Dependências e build

- Nenhuma dependência nova de HTTP/XML/JSON: `java.net.http` e
  `javax.xml.parsers` fazem parte do JDK 25.
- Nenhuma mudança no formato obrigatório de `plugin.properties` dos plugins
  existentes (`plugin.homepage` é opcional).

## 11. Configurações

| Chave | Padrão | Descrição |
| --- | --- | --- |
| `system/plugins.catalog.url` | `https://6271798ma.com.br/plugins.xml` | URL do catálogo XML; editável na tela de configurações ou por `-Dplugins.catalog.url`. |
| `system/plugins.update.autoCheck` | `true` | Habilita verificação na inicialização e periódica. |
| `system/plugins.update.intervalHours` | `24` | Intervalo da verificação periódica. |
| `system/plugins.backup.keep` | `3` | Quantidade de versões anteriores mantidas por plugin. |
| `system/plugins.catalog.etag` | vazio | `ETag` do último XML baixado (interno). |
| `system/plugins.catalog.lastCheckedAt` | vazio | Timestamp ISO da última verificação bem-sucedida (interno). |
| `system/plugins.update.lastNotified.<pluginId>` | vazio | Última versão notificada (interno). |

## 12. Segurança e confiabilidade

- Somente HTTPS; validar hosts após redirecionamentos (`*.github.io`,
  `github.com`, `objects.githubusercontent.com`,
  `raw.githubusercontent.com`).
- Parser XML endurecido: sem DOCTYPE/entidades externas, `schemaVersion`
  suportado, limite de 256 KB por XML (catálogo e `plugin.xml`).
- Checksum SHA-256 obrigatório e validação estrutural do JAR antes de qualquer
  alteração.
- Limites: XML ≤ 256 KB, JAR ≤ 50 MB, timeouts de conexão/leitura e limite
  incremental durante o download.
- Nunca derivar caminho de arquivo diretamente do XML sem sanitizar o
  `plugin.id` e gerar o nome local no app.
- Escrita atômica de backups, staging e manifesto local; limpeza de `.part`.
- Trava de operação para impedir corrida entre watcher, update e rollback.
- Toda chamada de rede fora da EDT; atualizações de UI sempre via
  `SwingUtilities.invokeLater`.
- Em falha, compensar para restaurar exatamente a versão/estado anterior.
- Recuperação pós-crash: na inicialização, antes do monitoramento de plugins,
  `PluginUpdateRecovery` lê `plugin-backups/<id>/pending-update.properties`
  (campos `pluginId`, `previousVersion`, `targetVersion`, `stagedJar`, `step`)
  e conclui a transação (se o JAR alvo válido já está em `plugins/`) ou
  restaura o backup da versão anterior, removendo staging/`.part` e o
  marcador, sem alterar `plugins.disabled` e sem impedir o boot.
- `PluginUpdateMaintenance` limpa `plugin-cache/*.part`/temporários, revalida e
  remove backups corrompidos e aplica `plugins.backup.keep`.
- URLs de catálogo e download: HTTPS obrigatório, sem credenciais; páginas,
  downloads e redirecionamentos validados contra allowlist
  (`*.github.io`, `github.com`, `objects.githubusercontent.com`,
  `raw.githubusercontent.com` e o domínio do catálogo padrão).
- Logs registram plugin, versão e ação sem expor credenciais ou conteúdo dos
  arquivos.

## 13. Plano de implementação (executado)

### Fase 0 — Publicação dos plugins no GitHub Pages
- [x] Criar um repositório por plugin (ex.: `plugin-renda`,
      `plugin-teste`) a partir do template
      [`exemplos/github-plugins/plugin-repo/`](../exemplos/github-plugins/plugin-repo/README.md).
- [x] Habilitar GitHub Pages (Source = GitHub Actions) em cada repositório.
- [x] Adicionar `plugin.homepage` ao `plugin.properties` de cada plugin.
- [x] Publicar as versões atuais e criar o catálogo XML (`plugins.xml`)
      usando o template
      [`exemplos/github-plugins/indice-repo/`](../exemplos/github-plugins/indice-repo/README.md).

### Fase 1 — Modelo, versão e cliente do catálogo
- [x] `PluginVersion` com comparação SemVer + testes.
- [x] DTOs e interface `PluginUpdateService` em `pf4j-common`.
- [x] `PluginCatalogClient` com `HttpClient`, `ETag`, timeouts, parser XML
      seguro e limite de tamanho + testes com
      `com.sun.net.httpserver.HttpServer`.
- [x] `AppInfo.VERSION` exposto a partir do build.

### Fase 2 — Armazenamento, download e instalação transacional
- [x] `PluginBackupStore` (salvar, listar, validar, expirar).
- [x] `PluginDownloader` com progresso, hash incremental e validação do JAR
      (usando `downloadUrl` ou convenção `url + releases/<id>-<version>.jar`).
- [x] `PluginOperationLock` e ajustes em `PluginLoader`/`Pf4jOSGiAdapter`.
- [x] `PluginInstaller` com atualização e compensação em falha + testes de
      integração com diretório `app.home` temporário.

### Fase 3 — Serviço de atualização e UI
- [x] Implementação de `PluginUpdateService` (verificação manual/periódica,
      cache de status, listeners, persistência).
- [x] Wiring em `Main` e `AppController`.
- [x] `GlobalSettingsController`: campo/edição da URL do catálogo XML, botão
      Verificar, badge e botão Atualizar, progresso, confirmação e
      notificações.

### Fase 4 — Rollback
- [x] Cálculo de versões de rollback no status.
- [x] Botão/seletor de rollback na UI reutilizando o pipeline transacional.
- [x] Retenção e limpeza de backups.

### Fase 5 — Endurecimento e validação
- [x] Recuperação pós-crash, logs e mensagens de erro amigáveis.
- [x] Matriz de testes manuais e ajustes de documentação (README).

## 14. Testes e critérios de aceite

### Testes automatizados sugeridos

- **Unitários**:
  - `PluginVersion`: `1.10.0 > 1.9.0`, `1.0.0-beta < 1.0.0`,
    build metadata ignorado, entradas inválidas.
  - `PluginCatalogClient`: XML válido, `304`, XML malformado, `schemaVersion`
    desconhecido, DOCTYPE/XXE bloqueado, timeout, tamanho excedido, resolução
    de `downloadUrl` por convenção, campos obrigatórios ausentes.
  - Validação de JAR: hash divergente, tamanho divergente, `plugin.id`/versão
    divergentes, ZIP inválido, `plugin.class` ausente.
  - `PluginBackupStore`: retenção, metadata inconsistente, restauração.
  - `PluginInstaller`: falha injetada em cada etapa garante restauração da
    versão anterior; marcador `pending-update.properties` é criado e limpo.
  - `PluginUpdateRecovery` (`PluginUpdateRecoveryTest`): marcador com alvo
    válido, restauração de backup, remoção de `.part`/staging, estado
    desativado preservado e backup corrompido sem impedir o boot.
  - `PluginUpdateMaintenance` (`PluginUpdateMaintenanceTest`): limpeza de
    cache, retenção `plugins.backup.keep` e remoção de backups inválidos.
  - `PluginUpdateNotificationTracker` (`PluginUpdateNotificationTrackerTest`):
    notificação única por versão, persistência entre instâncias e tolerância a
    falha do `SettingsService`.
- **Integração** (HTTP local + `app.home` temporário + JARs de fixture):
  - atualizar plugin ativo: para, dispõe, remove menus, instala nova versão e
    inicia;
  - atualizar plugin desativado: troca JAR e mantém `DISABLED`;
  - rollback restaura versão anterior e permite reatualizar;
  - falha de download/hash mantém a versão instalada intacta;
  - verificação offline não quebra a inicialização;
  - alteração da URL do catálogo é persistida e usada na próxima verificação.

### Critérios de aceite

1. A URL do catálogo XML é configurável em Configurações → Plugins, pode ser
   alterada e é persistida entre execuções.
2. Ao abrir Configurações → Plugins, plugins com versão nova no catálogo XML
   exibem badge e botão Atualizar.
3. Clicar em Atualizar baixa o JAR da GitHub Pages do plugin, valida
   SHA-256/descritor, substitui o plugin e recarrega seus menus sem reiniciar
   o app.
4. O plugin atualizado reporta a nova versão na lista e permanece no mesmo
   estado ativo/desativado.
5. Após atualização bem-sucedida, o plugin exibe a opção de voltar à versão
   anterior; o rollback restaura a versão antiga funcional.
6. Falha de rede, catálogo inválido ou arquivo corrompido não deixa o plugin
   ausente nem corrompido.
7. Verificação manual e automática funcionam sem travar a interface.
8. `mvn test` cobre os cenários automatizados das seções acima e passa.

## 15. Riscos e mitigação

| Risco | Mitigação |
| --- | --- |
| Corrida entre watcher de 2 s e a troca de JAR | `PluginOperationLock` compartilhado e staging fora de `plugins/`. |
| Arquivo JAR travado no Windows ao remover | Parar/dispor e descarregar o plugin antes de apagar; fechar streams; tratar `IOException` com mensagem clara. |
| Vazamento de classloader/menus antigos | `stop`/`dispose` antes da troca, `removeMenuByPlugin`, recarregar menus e validar com navegações repetidas e tela de sistema. |
| Cache de CDN do GitHub Pages atrasar a propagação do XML/JAR | Aceitar atraso (minutos), fazer nova verificação manual; URLs de JAR são versionadas e imutáveis. |
| XML malicioso (XXE/billion laughs) | Parser sem DOCTYPE/entidades externas, limite de tamanho e validação de schema. |
| Manifesto/JAR adulterado | HTTPS, allowlist de hosts, SHA-256 obrigatório, validação de `plugin.properties` e tamanho. |
| App offline | Verificação falha silenciosa no modo automático; última versão instalada segue funcionando; rechecagem no próximo ciclo. |
| Incompatibilidade plugin/app | Campo `minAppVersion` no XML e filtragem antes de oferecer atualização. |
