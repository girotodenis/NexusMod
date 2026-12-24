# Arquitetura do NexusMod

Este documento descreve como o NexusMod está organizado, quais são seus
componentes, como os plugins se integram à aplicação e quais decisões
arquiteturais sustentam o projeto. Ele usa diagramas Mermaid (renderizados
nativamente pelo GitHub) para facilitar a leitura.

- Para configurar o ambiente, rodar a aplicação e criar plugins passo a passo,
  veja o [Tutorial do desenvolvedor](tutorial-desenvolvedor.md).
- Para voltar à visão geral do projeto, veja o [README](../README.md).

## Índice

1. [Visão geral e objetivos](#1-visão-geral-e-objetivos)
2. [Módulos e dependências](#2-módulos-e-dependências)
3. [Inicialização e empacotamento](#3-inicialização-e-empacotamento)
4. [Núcleo de plugins (PF4J)](#4-núcleo-de-plugins-pf4j)
5. [Arquitetura de UI](#5-arquitetura-de-ui)
6. [Dados, configurações e eventos](#6-dados-configurações-e-eventos)
7. [Atualização online de plugins](#7-atualização-online-de-plugins)
8. [Decisões arquiteturais](#8-decisões-arquiteturais)
9. [Atributos de qualidade e limitações](#9-atributos-de-qualidade-e-limitações)
10. [Mapa de código](#10-mapa-de-código)

---

## 1. Visão geral e objetivos

O NexusMod é uma **base desktop modular em Java** construída sobre o **PF4J**
(Plugin Framework for Java), com interface **Swing + FlatLaf** e persistência
em **SQLite**. A aplicação hospedeira cuida de janela, navegação, configurações,
banco de dados, ciclo de vida dos plugins e atualização online; os plugins são
JARs externos que contribuem telas, painéis, ações de rodapé, temas e seções de
configuração.

Objetivos arquiteturais:

- **Extensibilidade em runtime**: instalar, ativar, desativar, remover e
  atualizar plugins sem recompilar a base e sem reiniciar o aplicativo.
- **Isolamento de contrato**: plugins dependem apenas da API (`nexusmod-api`),
  não das classes internas da aplicação. A API é pura (sem Swing nem
  `java.sql.*`); a apresentação e a infraestrutura implementam os detalhes.
- **Confiabilidade**: atualizações transacionais com backup, rollback e
  recuperação pós-crash.
- **Baixo custo operacional**: catálogo e artefatos publicados em hospedagem
  estática (GitHub Pages), sem backend próprio.
- **Segurança por padrão**: HTTPS, allowlist de hosts, validação de checksum e
  parser XML endurecido.

```mermaid
flowchart LR
    User["Usuário"] --> App["NexusMod<br/>UI Swing + runtime de plugins"]
    App -->|"carrega e supervisiona JARs"| Plugins["Pasta plugins/<br/>JARs PF4J"]
    App -->|"lê/grava"| DB[("SQLite<br/>db/app.db")]
    App -->|"HTTPs + ETag"| Catalog["Catálogo XML<br/>(GitHub Pages)"]
    App -->|"HTTPs + SHA-256"| Releases["plugin.xml e JARs<br/>(GitHub Pages de cada plugin)"]
    App -->|"backups, cache, staging"| FS["Sistema de arquivos<br/>${app.home}"]
    Author["Autor de plugin"] -->|"compila e publica"| Releases
    Author -->|"registra plugin"| Catalog
```

---

## 2. Módulos e dependências

O build Maven é multi-módulo e segue uma arquitetura em camadas: domínio e API
são puros; a aplicação orquestra use-cases e ports; a infraestrutura implementa
PF4J, SQLite e atualizações; a apresentação concentra Swing + FlatLaf; o
bootstrap monta o grafo de dependências (composition root).

```mermaid
flowchart TB
    Dist["dist<br/>empacota NexusMod-app"]
    Bootstrap["nexusmod-bootstrap<br/>Main, HostBootstrap, factories"]
    Presentation["nexusmod-presentation<br/>shell Swing, configurações, logs"]
    Infrastructure["nexusmod-infrastructure<br/>PF4J, SQLite, settings, updates"]
    Application["nexusmod-application<br/>use-cases, ports, ApplicationComposer"]
    Api["nexusmod-api<br/>SPI puro de plugins, UI, eventos, DI e updates"]
    Domain["nexusmod-domain<br/>entidades e regras puras"]
    PF4J["org.pf4j:pf4j 3.13"]
    FlatLaf["FlatLaf 3.6"]
    SQLite["sqlite-jdbc"]
    Logback["slf4j + logback"]
    Plugins["Plugins externos<br/>(JARs)"]

    Dist --> Bootstrap
    Bootstrap --> Presentation
    Bootstrap --> Infrastructure
    Bootstrap --> Application
    Bootstrap --> Api
    Bootstrap --> Domain
    Infrastructure --> Application
    Infrastructure --> Api
    Infrastructure --> Domain
    Infrastructure --> Presentation
    Infrastructure --> SQLite
    Infrastructure --> Logback
    Presentation --> Application
    Presentation --> Api
    Presentation --> Domain
    Presentation --> FlatLaf
    Presentation --> Logback
    Application --> Api
    Application --> Domain
    Api --> Domain
    Api --> PF4J
    Plugins -.->|"dependem somente de"| Api
```

| Módulo | Responsabilidade | Principais pacotes/classes |
| --- | --- | --- |
| `nexusmod-domain` | Entidades e regras puras, sem dependências de framework/UI/banco. | `com.dsg.nexusmod.osgi` (`PluginState`), `com.dsg.nexusmod.updates` (`PluginVersion`, `PluginRelease`) |
| `nexusmod-api` | Contratos públicos e puros da plataforma: SPI de plugins/UI, ciclo de vida, eventos, DI, banco abstrato, atualizações, telemetria e DTOs. É a única dependência permitida aos plugins. | `osgi` (`PluginServices`, `PluginScope`, `UnitOfWork`, `PluginInstallService`, `HostEnvironment`, `PluginSettingsRepository`), `ui` (`ScreenProvider`/`ScreenDefinition`, `SidePanelProvider`/`SidePanelDefinition`, `FooterActionProvider`/`FooterActionDefinition`, `SettingsContributor`, `ThemeContributor`, `ui.lifecycle.*`), `controller` (`UiHost`, `MenuHost`, `SidePanelHost`, `NotificationService`, `ControllerContent`), `di` (`@Service`, `@Inject`, `@Provides`), `events`, `model`, `updates`, `telemetry` (`TelemetryPort`, `AuditRecord`, `MetricsSnapshot`, `TelemetryExporterProvider`, `TelemetryExporter`, `TelemetrySubscription`) |
| `nexusmod-application` | Use-cases e ports da aplicação; container de DI leve; hub de telemetria em memória. | `application` (`PluginManagementUseCase`, `DefaultPluginManagementUseCase`), `di` (`ApplicationComposer`), `telemetry` (`TelemetryHub`, `TelemetryService`, `TelemetryConfig`, `TelemetryRedactor`, `TelemetryStatus`) |
| `nexusmod-infrastructure` | Implementações de infraestrutura: PF4J, banco SQLite, configurações, temas, todo o subsistema de atualização online e coleta/instrumentação de telemetria. | `osgi` (`OsgiCore`, `PluginLoader`, `PluginRuntime`, `DecoratorChain`, `SqlSession`), `osgi.pf4j` (`Pf4jOSGiAdapter`, `Pf4jLifecycleAdapter`, `PluginInstallCoordinator`, `ObserverRegistrar`), `bootstrap` (`HostPluginServicesFactory`), `database`, `settings`, `theme`, `updates`, `telemetry` (`HostTelemetryMetricsSource`, `PeriodicMetricsPublisher`, `TelemetryPluginInstallService`, `TelemetryPluginUpdateService`, `TelemetrySettingsService`) |
| `nexusmod-presentation` | Casca da interface: janela, cabeçalho, menu lateral, rodapé, área central, painéis laterais, barramento de eventos, configurações globais, temas, logs e notificações. | `com.dsg.ui` (`AppController`, `AppUtilities`, `JPanelApp`, `HostEventBus`), `lifecycle` (`LifecycleDispatcher`), `contract` (`UiAdapters`), `componente`, `settings`, `theme`, `icons` |
| `nexusmod-bootstrap` | Composition root e entrypoint: `Main`, `HostBootstrap`, factories de plugin loader/update/UI hooks e recuperação de inicialização. | `com.dsg.nexusmod` (`Main`, `HostBootstrap`), `bootstrap` (`PluginLoaderFactory`, `UpdateServiceFactory`, `UiHooksFactory`, `StartupRecovery`) |
| `dist` | Módulo de empacotamento (Maven Assembly): monta a pasta executável `NexusMod-app`. | `dist/src/main/assembly/assembly.xml`, `dist/executar.sh` |
| `exemplos/github-plugins` | Templates de repositório de plugin e de catálogo para publicação no GitHub Pages. | `plugin-repo/`, `indice-repo/` |

> O plugin de referência `plugin-teste` (showcase de todos os pontos de
> extensão) e o `icons-plugin` ficam em repositórios próprios, conforme o modelo
> de um repositório por plugin descrito na [seção 7](#7-atualização-online-de-plugins).

---

## 3. Inicialização e empacotamento

### 3.1 Sequência de inicialização

O `Main` apenas delega para `HostBootstrap` (composition root). O bootstrap
exibe uma splash screen (`StartupSplashScreen`) e, antes de tornar a janela
principal visível, resolve o diretório da aplicação (`app.home`), abre o banco e
cria os serviços, monta a interface Swing na EDT e o `ApplicationComposer`,
registra os handlers de pontos de extensão, executa recuperação/manutenção de
atualizações, inicia o monitoramento e o scan inicial da pasta de plugins,
liga o serviço de atualização, aplica o tema salvo e executa as tarefas de
pré-carregamento (host + `StartupPreloadProvider`).

```mermaid
sequenceDiagram
    autonumber
    participant Main as Main / HostBootstrap
    participant FS as Diretório app.home
    participant DB as SessionFactory / SettingsService
    participant UI as AppUtilities / AppController
    participant Composer as ApplicationComposer
    participant Osgi as OsgiCore / Pf4jOSGiAdapter
    participant Loader as PluginLoader
    participant Upd as DefaultPluginUpdateService

    Main->>FS: resolve app.home (system property > dist/target > target)
    Main->>UI: StartupSplashScreen.show() (progresso 0–100%)
    Main->>DB: SessionFactory.openSession() + SqliteSettingsService + DefaultThemeRegistry
    Main->>Composer: cria composer, HostEventBus, HostEnvironment e ExtensionPointRegistry
    Main->>Osgi: Pf4jOSGiAdapter + OsgiCore + DecoratorChain (Retrying > Logging > real)
    Main->>Composer: registra sessão, settings, themes, env, install, adapter, use-case e app
    Main->>UI: AppUtilities.builder().showOnBuild(false)...build() (interface criada na EDT)
    Main->>Composer: configureExtensionPoints (ScreenProvider, SidePanelProvider, FooterActionProvider, SettingsContributor, ThemeContributor, StartupPreloadProvider, LoadPlugin, ObserverExtension)
    Main->>FS: StartupRecovery.run() (PluginUpdateRecovery + PluginUpdateMaintenance)
    Main->>Loader: PluginLoaderFactory.create(lock) + startMonitoring(plugins/)
    Loader->>Osgi: scan inicial instala JARs (e repete a cada 2s)
    Osgi-->>UI: handlers de extensão registram telas/painéis/rodapé/temas/settings
    Main->>Upd: UpdateServiceFactory.create() + DecoratorChain + setPluginUpdateService
    Main->>Upd: start() (verificação inicial em ~2s e periódica)
    Main->>UI: applySavedTheme() na EDT após plugins carregarem
    Main->>Main: executa StartupPreloadTask (host + plugins)
    Main->>UI: AppUtilities.show() + StartupSplashScreen.close()
```

### 3.2 Resolução de `app.home`

`${app.home}` é o diretório de trabalho da aplicação. A resolução segue esta
precedência:

1. propriedade de sistema `-Dapp.home=<caminho>`;
2. `dist/target/NexusMod-app` (execução a partir da raiz do repositório);
3. `target/NexusMod-app` (execução a partir de `dist/`).

`HostEnvironment.forAppHome(...)` ainda aceita `-Dapp.home.plugins=<caminho>`
para sobrescrever a pasta de plugins.

### 3.3 Layout gerado pelo build

```mermaid
flowchart TB
    AppHome["dist/target/NexusMod-app/"]
    Bin["bin/nexusmod-bootstrap-0.0.1.jar<br/>classe Main e manifesto Class-Path ../lib/"]
    Lib["lib/*.jar<br/>nexusmod-*, pf4j, FlatLaf, sqlite-jdbc, logback"]
    Plg["plugins/*.jar<br/>plugins instalados (hot deploy)"]
    Db["db/app.db<br/>SQLite"]
    Logs["logs/sistema_AAAAMMDD.log"]
    Cache["plugin-cache/<br/>downloads .part"]
    Backups["plugin-backups/<pluginId>/<versao>/<br/>JAR + metadata.properties"]
    Staging["staging/<br/>arquivos temporários de instalação"]
    Marker["plugin-backups/<pluginId>/pending-update.properties"]

    AppHome --> Bin
    AppHome --> Lib
    AppHome --> Plg
    AppHome --> Db
    AppHome --> Logs
    AppHome --> Cache
    AppHome --> Backups
    Backups --> Marker
    AppHome --> Staging
```

Os diretórios `plugin-cache/`, `plugin-backups/` e `staging/` ficam fora de
`plugins/` de propósito: o watcher de 2 segundos só deve enxergar JARs
instalados. O módulo `dist` usa `maven-assembly-plugin` para copiar o JAR do
`nexusmod-bootstrap` para `bin/` e os módulos/dependências para `lib/`.
Atualmente `nexusmod-api`, `nexusmod-application` e `nexusmod-domain` usam
versão `1.0.0`, enquanto `nexusmod-presentation`, `nexusmod-infrastructure` e
`nexusmod-bootstrap` herdam `0.0.1` do POM raiz.

### 3.4 AppImage (Linux)

`dist/pack-appimage.sh` empacota esse layout em um AppImage com runtime Java
mínimo gerado por `jlink` (`dist/target/appimage/NexusMod-<versao>-<arch>.AppImage`).
Como o AppImage é montado somente-leitura, o `AppRun` (`dist/appimage/AppRun`)
define `-Dapp.home` para um diretório gravável por usuário
(`${XDG_DATA_HOME:-$HOME/.local/share}/nexusmod`, sobrescrito por
`NEXUSMOD_HOME`), onde banco, logs, plugins e backups passam a viver; na
primeira execução os plugins empacotados são copiados para lá.

### 3.5 Executável único do Windows (SFX)

`dist/pack-windows.sh` (cross-build do Linux) e `dist/pack-windows.ps1` (no
Windows) empacotam o mesmo layout em um único `.exe` SFX
(`dist/target/windows/NexusMod-<versao>-x64.exe`) com runtime Java mínimo gerado
por `jlink` para Windows. O `.exe` (stub `7zsd.sfx` + configuração + arquivo 7z)
extrai o aplicativo em `%LOCALAPPDATA%\NexusMod\app` e executa
`NexusMod.cmd` (`dist/windows/NexusMod.cmd`), análogo ao `AppRun`: ele define
`-Dapp.home` para `%LOCALAPPDATA%\NexusMod` (sobrescrito por `NEXUSMOD_HOME`) e
na primeira execução copia os plugins empacotados para lá.

---

## 4. Núcleo de plugins (PF4J)

### 4.1 Abstração do framework

O restante da aplicação não depende diretamente do PF4J. A infraestrutura
expõe o port composto `PluginRuntime` (`PluginLifecycle` + `PluginRepository` +
`PluginStateStore` + `PluginExtensionRegistry`) e a fachada `OsgiCore`, que
implementa `PluginRuntime` e `PluginInstallService` delegando ao
`Pf4jOSGiAdapter`. Isso mantém o vocabulário do domínio (plugins, extensões,
instalação, estados) desacoplado do framework.

`Pf4jOSGiAdapter` está marcado `@Deprecated` e delega às classes especializadas:
`Pf4jLifecycleAdapter` (ciclo de vida/extensões/observers),
`PluginInstallCoordinator` (instalação transacional), `PluginDependencyResolver`,
`PluginDescriptorReader`, `Pf4jPluginStateStore` e `ObserverRegistrar`. O
serviço de instalação real é envolvido por `DecoratorChain`
(`RetryingPluginInstallService -> LoggingPluginInstallService -> real`).

```mermaid
classDiagram
    class PluginRuntime {
        <<interface>>
        +start()
        +stop()
        +installBundle(path, started)
        +registerPlugin(extensionClass, handler)
        +stopBundle(pluginId)
        +restartBundle(pluginId)
        +disablePlugin(pluginId)
        +enablePlugin(pluginId)
        +isPluginDisabled(pluginId)
        +bundles()
        +availablePlugins()
        +uninstallBundle(pluginId)
    }
    class PluginInstallService {
        <<interface>>
        +inspect(path)
        +install(path, options)
        +uninstall(pluginId)
    }
    class OsgiCore {
        +fachada de PluginRuntime
        +expoe PluginInstallService
    }
    class Pf4jOSGiAdapter {
        <<deprecated>>
        +delega para componentes especializados
    }
    class Pf4jLifecycleAdapter {
        +ciclo de vida, extensoes e observers
    }
    class PluginInstallCoordinator {
        +inspect/install/uninstall transacional
    }
    class HostPluginServicesFactory {
        +servicesFor(plugin)
        +configureExtension(extension, services)
        +disposeExtension(extension)
        +release(pluginId)
    }
    class ExtensionPointRegistry {
        +register(type, handler)
        +registerUnload(type, handler)
        +types()
        +load(type, extension, plugin)
        +unload(type, extension, plugin)
    }

    PluginRuntime <|.. Pf4jOSGiAdapter
    PluginInstallService <|.. Pf4jOSGiAdapter
    PluginRuntime <|.. OsgiCore
    PluginInstallService <|.. OsgiCore
    OsgiCore o-- PluginRuntime : delega
    Pf4jOSGiAdapter o-- Pf4jLifecycleAdapter
    Pf4jOSGiAdapter o-- PluginInstallCoordinator
    Pf4jLifecycleAdapter --> ExtensionPointRegistry
    Pf4jLifecycleAdapter --> HostPluginServicesFactory
    PluginInstallCoordinator --> Pf4jLifecycleAdapter
```

### 4.2 Pontos de extensão (SPI)

Todos os pontos de extensão são interfaces `ExtensionPoint` do PF4J definidas
em `nexusmod-api` (sem Swing/JDBC). O plugin as implementa em classes anotadas
com `@Extension`; o host resolve ícones, componentes e persistência.

| Ponto de extensão | Papel | Principal contrato |
| --- | --- | --- |
| `org.pf4j.Plugin` | Ciclo de vida nativo do plugin (`load`/`start`/`stop`/`dispose`). | Classe apontada por `plugin.class` no `plugin.properties`. |
| `ScreenProvider` | Contribui telas centrais no menu lateral. | `screens()` -> `List<ScreenDefinition>` (`id`, `title`, `group`, `order`, `iconDescription`, `factory`, `disposer`). |
| `SidePanelProvider` | Contribui painéis laterais `DOCKED` ou `OVERLAY`. | `sidePanels()` -> `List<SidePanelDefinition>` (modo, larguras, colapsável, `factory`). |
| `FooterActionProvider` | Contribui ações/ícones no rodapé. | `footerActions()` -> `List<FooterActionDefinition>` com `Item` (ação direta ou menu). |
| `SettingsContributor` | Adiciona uma seção nas Configurações globais. | `id()`, `title()`, `iconDescription()`, `fields()` -> `List<SettingsField>` (`text`/`bool`). |
| `ThemeContributor` | Adiciona um Look & Feel em Aparência. | `id()`, `name()`, `lookAndFeelClassName()`. |
| `StartupPreloadProvider` | Contribui tarefas de pré-carregamento executadas na splash screen. | `preloadTasks()` -> `List<StartupPreloadTask>` (`run(StartupProgress)`). |
| `@Observer` / `ObserverExtension` | Recebe eventos do `EventBus` em métodos de extensão. | Método não estático com 1 parâmetro (o evento); `ObserverExtension` é marcador opcional de índice. |
| `TelemetryExporterProvider` | Fornece um consumidor de métricas/auditoria do host (APM, SIEM, dashboard). | `exporter()` -> `TelemetryExporter` com `subscription()`, `onAudit(List<AuditRecord>)`, `onMetrics(MetricsSnapshot)`, `flush()` e `close()`. |

As extensões recebem `@Inject PluginServices` e hooks `@OnInit`/`@OnDispose`
(executados pelo `ApplicationComposer`). Controllers e painéis usam as anotações
`@OnInit`, `@OnChange`, `@OnHide` e `@OnDispose` (`com.dsg.nexusmod.ui.lifecycle`),
despachadas pelo `LifecycleDispatcher` na EDT; um parâmetro compatível recebe
`UiHost` (controllers/painéis) ou `PluginServices` (extensões). `ControllerContent<T>`
é o contrato mínimo opcional para objetos de tela (`getPanel()`).

> Os contratos legados (`OsgiPlugin`, `CoreResourses`, `ItemMenu`,
> `SidePanelContributor`, `FooterAction`, `ControllerRoot`, `Session` etc.) foram
> removidos na Fase 3.

### 4.3 Carregamento de extensões

```mermaid
sequenceDiagram
    autonumber
    participant Boot as HostBootstrap
    participant Loader as PluginLoader
    participant Adapter as Pf4jOSGiAdapter
    participant Coord as PluginInstallCoordinator
    participant PF4J as DefaultPluginManager
    participant Life as Pf4jLifecycleAdapter
    participant Composer as ApplicationComposer
    participant Ext as Extensões do plugin
    participant UI as AppController / handlers

    Boot->>Boot: ExtensionPointRegistry.register(ScreenProvider, SidePanelProvider, FooterActionProvider, SettingsContributor, ThemeContributor, StartupPreloadProvider, TelemetryExporterProvider, ObserverExtension, LoadPlugin)
    Loader->>Adapter: install(jar) (via PluginInstallService)
    Adapter->>Coord: install(path, options)
    Coord->>PF4J: loadPlugin / startPlugin
    Coord->>Life: loadPluginExtensions(pluginId, wrapper, started)
    Life->>Life: services = HostPluginServicesFactory.servicesFor(dto)
    loop para cada tipo registrado no ExtensionPointRegistry
        Life->>PF4J: getExtensions(tipo, pluginId)
        loop para cada extensão
            Life->>Composer: configureExtension(extension, services) (@Inject + @OnInit)
            Life->>UI: handler de registro (registry.load)
        end
    end
    alt plugin iniciado e não desativado
        Life->>Composer: configureExtension(pluginInstance, services)
        Life->>Life: ObserverRegistrar.register(pluginId, extensões)
    end
    UI->>UI: addMenuItem / addSidePanel / addFooterAction / registrar tema ou settings
```

Detalhes importantes:

- O `PluginLoader` monitora `plugins/` a cada 2 segundos em uma thread virtual,
  instala JARs novos via `PluginInstallService` e desinstala JARs removidos,
  notificando o listener (`PluginLoaderFactory`) para recarregar/limpar menus.
- Cada varredura do watcher adquire `PluginOperationLock` em **modo leitura**;
  instalação, atualização e rollback adquirem **modo escrita**, evitando que o
  watcher veja uma troca de arquivo pela metade.
- O estado desativado é persistido em `system/plugins.disabled` (lista separada
  por vírgula, via `Pf4jPluginStateStore`); plugins desativados não são
  iniciados no boot.
- `PluginInstallService` oferece `inspect`, `install` e `uninstall` com
  resultados tipados (`PluginInspection`, `PluginInstallResult`,
  `PluginUninstallResult`) e `PluginInstallOptions` (`start`, `timeout`,
  `replaceExisting`, `rollbackOnFailure`); o `PluginInstallCoordinator` faz
  rollback interno da versão anterior em falhas.
- `HostPluginServicesFactory` entrega `PluginServices` nunca nulo (configurações
  e serviços em memória como fallback em testes) e mantém um `PluginScope` por
  plugin até o unload.
- No unload, o host chama `ApplicationComposer.disposeExtension` (`@OnDispose`
  e `@OnHide` de controllers na UI), `ExtensionPointRegistry.unload`, o
  `ObserverRegistrar` desassina os `@Observer`, `servicesProvider.release`
  fecha o `PluginScope` e publica `PluginUnloaded` no `EventBus`.

### 4.4 Ciclo de vida de um plugin

```mermaid
stateDiagram-v2
    [*] --> DETECTED: JAR em plugins/
    DETECTED --> LOADED: PF4J lê plugin.properties
    LOADED --> STARTED: startPlugin + configureExtension + handlers
    STARTED --> STOPPED: stopBundle + @OnDispose + unload handlers
    STOPPED --> STARTED: restartBundle + start
    STARTED --> DISABLED: disablePlugin
    STOPPED --> DISABLED: disablePlugin
    DISABLED --> STARTED: enablePlugin
    STARTED --> DISPOSED: uninstall ou update
    STOPPED --> DISPOSED: uninstall ou update
    DISPOSED --> [*]
```

Ao desinstalar, desativar ou substituir um plugin, a base:

1. para o bundle no PF4J (`stopPlugin`), dispara `stop()` da classe `Plugin` e
   marca o stop como idempotente;
2. executa `@OnDispose` das extensões (via `ApplicationComposer`) e
   `@OnHide`/`@OnDispose` dos controllers/painéis, além do `disposer` de
   `ScreenDefinition`/`SidePanelDefinition`;
3. remove menus, controllers, ações de rodapé, painéis, temas e seções de
   configuração daquele `pluginId`, desassina observers e publica
   `PluginUnloaded`;
4. fecha o `PluginScope` do plugin, descarrega o plugin do PF4J e libera o
   classloader.

Por isso, plugins não devem manter campos `static` apontando para telas,
controllers, `PluginServices` ou serviços do host; use `PluginScope`/`PluginSession`
para estado que precisa viver enquanto o plugin estiver carregado.

---

## 5. Arquitetura de UI

### 5.1 Composição da janela

```mermaid
flowchart TB
    Frame["JFrame (AppUtilities)"]
    subgraph Shell["AppController (UiHost)"]
        Header["Cabeçalho (logo + título)"]
        Menu["CustomSideMenu<br/>itens de menu por plugin"]
        Workspace["SidePanelWorkspace (JLayeredPane)"]
        subgraph Base["baseLayer"]
            Content["Área central<br/>ScreenDefinition.factory / ControllerContent.getPanel()"]
            Dock["Painéis DOCKED<br/>(JSplitPane)"]
        end
        Overlay["overlayLayer<br/>Painéis OVERLAY à direita"]
        Footer["Rodapé<br/>FooterActionDefinition + Configurações"]
    end
    Events["HostEventBus / EventBus tipado"]
    Notif["TaskNotificationManager<br/>+ Progress no rodapé"]
    Settings["GlobalSettingsController<br/>Plugins / Aparência / contribuições"]
    Frame --> Header
    Frame --> Menu
    Frame --> Workspace
    Frame --> Footer
    Workspace --> Base
    Workspace --> Overlay
    Base --> Content
    Base --> Dock
    Shell <--> Events
    Shell --> Notif
    Settings --> Shell
```

O logo do NexusMod (`AppLogo`) é definido pelo recurso `icons/nexusmod-logo.png`
do módulo `nexusmod-presentation`. A janela principal e seus diálogos recebem as
imagens derivadas de 16 a 256 px via `Window.setIconImages` — e também na
`Taskbar` quando a plataforma suporta —; o `HeaderBar` exibe o logo ao lado do
título e a `StartupSplashScreen` o exibe ao lado do nome.

### 5.2 Navegação e ciclo de vida dos controllers

`AppController` implementa `UiHost` (agregação de `MenuHost`, `SidePanelHost` e
`NotificationService`) e traduz as definições descritivas da API em Swing.
Telas são registradas por `ScreenProvider` via `AppController.addMenuItem(screen, pluginId)`.
Ao exibir uma tela, o `AppController` executa os hooks na EDT:

```mermaid
stateDiagram-v2
    [*] --> Criado: ScreenDefinition.factory()
    Criado --> Exibido: clique no menu / openScreen / showContent
    Exibido --> Exibido: OnChange (OnInit na 1ª exibição)
    Exibido --> Descartado: navegação para outra tela
    Exibido --> Descartado: plugin desativado/removido
    Descartado --> [*]
    note right of Exibido
        OnInit: criar recursos
        OnChange: atualizar ao exibir
    end note
    note right of Descartado
        OnHide + OnDispose + definition.disposer
    end note
```

- `ScreenDefinition.factory()` é chamada sob demanda e devolve qualquer objeto
  de tela (controller com `ControllerContent`, `JComponent` ou `Component`). O
  host adapta o resultado em `UiAdapters.view(...)`; um objeto desconhecido vira
  um `JLabel` de fallback.
- Ao sair de uma tela, o host aplica `@OnHide` + `@OnDispose`, chama o
  `disposer` da definição (fechando `AutoCloseable` automaticamente) e descarta
  a instância; reabrir cria uma nova instância. Para estado duradouro use
  `PluginScope`/`PluginSession`, não campos estáticos.
- `AppController` mantém controllers inicializados em `WeakHashMap` e rastreia
  controllers por `pluginId` para descarte em massa.
- Os hooks de controllers/painéis recebem `UiHost` quando declaram um parâmetro
  compatível (`LifecycleDispatcher`); extensões recebem `PluginServices` via
  `ApplicationComposer`.
- Trabalho demorado nunca roda na EDT: use `SwingWorker` ou thread própria e
  atualize a UI com `SwingUtilities.invokeLater`.

### 5.3 Layout dos painéis laterais

```mermaid
flowchart LR
    subgraph Docked["Modo DOCKED (padrão)"]
        direction LR
        C1["Tela central<br/>(redimensionada)"] --- Split["divisória<br/>arrastável"] --- P1["Painel lateral<br/>fixado à direita"]
    end
    subgraph Overlay["Modo OVERLAY"]
        direction LR
        C2["Tela central<br/>(largura preservada)"]
        P2["Painel flutuante<br/>desenhado por cima"]
        C2 -.-> P2
    end
```

- `DOCKED`: painel em `JSplitPane` ao lado do conteúdo; abrir reduz o conteúdo
  central e fechar restaura a largura; vários painéis `DOCKED` viram abas
  ordenadas por `order()`. Fechar um `DOCKED` dispara apenas `@OnHide` e mantém
  o controller para reabrir.
- `OVERLAY`: painel ancorado à direita em `overlayLayer` (camada superior do
  `JLayeredPane`), sem alterar o tamanho da área central; apenas um visível por
  vez. Fechar dispara `@OnHide` + `@OnDispose` + `definition.disposer` e
  descarta o controller; reabrir cria um novo.
- O controller do painel é criado sob demanda na primeira exibição
  (`SidePanelDefinition.factory()`); no unload do plugin, `removeSidePanelsByPlugin`
  remove e descarta todos os painéis.
- Estado persistido no namespace `system`: `sidePanel.<id>.open`,
  `sidePanel.<id>.collapsed`, `sidePanel.<id>.width` e `sidePanel.active`.
- `UiHost`/`SidePanelHost` expõem `openSidePanel`, `closeSidePanel`,
  `toggleSidePanel`, `collapseSidePanel`, `expandSidePanel`,
  `isSidePanelOpen`, `isSidePanelCollapsed`, `refreshFooterActions`,
  `addSidePanel` e `removeSidePanel`.

### 5.4 Rodapé, configurações e temas

- `FooterActionDefinition` aparece à esquerda de **Configurações globais**. Se
  `items()` estiver vazia, o clique chama `onAction(host)`; caso contrário,
  exibe o menu recalculado a cada abertura (itens definidos por
  `FooterActionDefinition.Item`). `active()` controla o realce e deve ser
  atualizado com `refreshFooterActions()`.
- `GlobalSettingsController` é exibido no painel lateral flutuante `OVERLAY`
  `settings` (mais largo que o de observabilidade) e monta uma lista lateral
  com as seções fixas **Plugins** e **Aparência**, acrescidas dinamicamente das
  seções de todos os `SettingsContributor` registrados. O host renderiza
  `SettingsContributor.fields()` (`SettingsField.text`/`bool`) e persiste os
  valores no namespace igual a `contributor.id()` do `SettingsService`.
  - **Plugins**: URL do catálogo, verificação de atualizações, plugins
    instalados (ativar/desativar, remover, atualizar, rollback), plugins
    disponíveis no catálogo (instalar) e dependências automáticas.
  - **Aparência**: temas (incluindo `ThemeContributor`), texto do cabeçalho,
    estado/largura do menu e estado inicial da janela.
- O rodapé também exibe um ícone de ferramentas (ao lado de **Configurações
  globais**) que publica `OpenObservabilityRequested`; o host alterna o painel
  lateral flutuante `OVERLAY` de observabilidade com métricas da JVM (heap,
  threads, uptime), plugins carregados e o status do hub de telemetria
  (exportadores ativos, publicados, descartados, falhas e quarentena).
- `ThemeManager` resolve o Look & Feel pelo nome de classe
  (`ThemeContributor.lookAndFeelClassName()`); o tema salvo é reaplicado depois
  do carregamento dos plugins para permitir temas contribuídos.

### 5.5 Telemetria e auditoria

O host é **produtor e distribuidor** de sinais de telemetria, não armazenador:
plugins especializados (APM, auditoria/SIEM, dashboard) consomem os sinais e
decidem persistência, retenção e envio. O núcleo não cria tabelas SQLite,
não persiste séries temporais e não envia dados pela rede.

- **Contratos (`nexusmod-api`, pacote `telemetry`)**: `TelemetryPort` (produção,
  exposta via `PluginServices.telemetry()` com implementação no-op padrão),
  `TelemetryExporterProvider`/`TelemetryExporter`/`TelemetrySubscription`
  (ponto de extensão PF4J de consumo), `AuditRecord`, `MetricsSnapshot`
  (`JvmMetrics`, `ProcessMetrics`, `PluginMetrics`, `TimerStats`),
  `TelemetryKind`, `Outcome` e `Severity`.
- **Distribuição (`TelemetryHub` em `nexusmod-application`)**: fan-out
  assíncrono com fila limitada por assinante, batching, preservação de ordem,
  filtros por espécie/categoria/plugin/severidade, redação de metadados
  sensíveis (chaves como `token`, `password`, `secret`, `authorization`,
  `cookie`, `apikey`, `credential`; remoção de userinfo/query de URLs),
  limites de tamanho, quota por plugin produtor, contadores de descarte,
  isolamento de exceções e quarentena após falhas consecutivas. Não usa o
  `HostEventBus` (que é síncrono e sem backpressure).
- **Coleta (`nexusmod-infrastructure`)**: `HostTelemetryMetricsSource` lê JVM,
  processo/SO (incluindo `db/app.db` e disco de `app.home`), plugins e métricas
  de operações; `PeriodicMetricsPublisher` agenda em thread virtual dedicada
  (padrão 30 s) e só monta o snapshot quando há assinante de métricas.
- **Instrumentação**: decorators `TelemetryPluginInstallService` e
  `TelemetryPluginUpdateService` (camada mais externa da `DecoratorChain`, sem
  duplicar eventos em retry), `TelemetrySettingsService` (ignora chaves
  `telemetry.*` para evitar laço), auditoria de ciclo de vida de plugins no
  `Pf4jLifecycleAdapter` e eventos `APP_STARTED`/`APP_STOPPING` no bootstrap.
- **Configuração (namespace `system`)**: `telemetry.enabled`,
  `telemetry.metrics.intervalSeconds`, `telemetry.metrics.sources`,
  `telemetry.audit.categories`, `telemetry.exporters.enabled`,
  `telemetry.queue.maxRecords`, `telemetry.message.maxLength`,
  `telemetry.metadata.maxBytes`, `telemetry.plugin.eventsPerSecond` e
  `telemetry.closeTimeoutMillis`. A seção **Telemetria** nas configurações
  expõe apenas `enabled`, intervalo e allowlist de exportadores.
- **Ciclo de vida**: no load do `TelemetryExporterProvider` o exportador é
  registrado; no unload é removido e recebe `flush()`/`close()` com timeout, sem
  propagar exceções e sem manter referência forte ao classloader do plugin.
- **Modelo de confiança**: plugins executam no mesmo processo/JVM; o hub
  restringe o que entrega (allowlist, redação, limites), não constitui sandbox
  contra plugin hostil. Sem exportador registrado não há persistência de
  auditoria — decisão explícita desta fase.

---

## 6. Dados, configurações e eventos

### 6.1 Persistência SQLite

Uma única conexão JDBC compartilhada é criada por `SessionFactory`
(`SqliteConnectionProvider`) e exposta internamente como `SqlSession`
(`DatabaseSession`). Plugins não recebem `java.sql.*`: recebem
`UnitOfWork` (`begin`/`commit`/`rollback`/`update`/`queryRows` com
`RowMapper`/`RowReader`), `PluginSettingsRepository` (namespace do plugin) e
`AppSettingsRepository` (namespace `system`), além de `SettingsService`.
`DatabaseSession` implementa tanto `SqlSession` quanto `UnitOfWork`.
`SqliteSettingsService` cria automaticamente a tabela `app_settings`.

```mermaid
erDiagram
    APP_SETTINGS {
        TEXT plugin_id PK
        TEXT key PK
        TEXT value
    }
    PLUGIN_DATA {
        TEXT tabela_propria
        TEXT definida_pelo_plugin
    }
    APP_SETTINGS ||--o{ PLUGIN_DATA : "mesma conexao SQLite (app.db)"
```

- Namespace `system`: configurações da aplicação e de plugins do sistema.
- Namespace por plugin (normalmente `plugin.id`): preferências do plugin.
- Tabelas próprias de cada plugin são criadas por ele via `UnitOfWork.update`
  e consultadas com `UnitOfWork.queryRows`.

Chaves relevantes no namespace `system`:

| Chave | Finalidade |
| --- | --- |
| `plugins.disabled` | Lista de `pluginId` desativados (persistida entre execuções). |
| `plugins.catalog.url` | URL do catálogo XML (também sobrescrita por `-Dplugins.catalog.url`). |
| `plugins.catalog.etag` / `plugins.catalog.lastCheckedAt` | Cache HTTP e data da última verificação. |
| `plugins.update.autoCheck` / `plugins.update.intervalHours` | Verificação automática e intervalo (padrão 24 h). |
| `plugins.backup.keep` | Retenção de backups por plugin (padrão 3, entre 1 e 20). |
| `plugins.update.lastNotified.<pluginId>` | Última versão notificada ao usuário. |
| `appearance.*` | Cabeçalho, estado/largura do menu e estado da janela. |
| `sidePanel.*` | Estado de abertura, colapso, largura e painel ativo. |

### 6.2 Eventos da aplicação

```mermaid
flowchart LR
    Plugin["Plugin / AppController"] -->|"events.publish(evento)"| Bus["EventBus (HostEventBus)"]
    Bus -->|"subscribe(tipo, listener)"| UI["AppController / CustomSideMenu"]
    Bus -->|"@Observer (sync ou virtual thread)"| Ext["Extensões de plugin"]
    Bus -->|"Progress"| Rodape["Barra de progresso no rodapé"]
    Bus -->|"LoadMenuRequested"| Reload["Recarrega menu lateral"]
    Bus -->|"PluginUnloaded"| Cleanup["removeMenuByPlugin"]
```

- `EventBus` (`nexusmod-api`) é tipado: `subscribe(Class<T>, Consumer<T>)` devolve
  um `Subscription` cancelável e `publish(evento)` entrega de forma síncrona na
  thread do publicador, isolando exceções dos listeners.
- `HostEventBus` é a implementação do host usada pelo bootstrap e pela UI.
- Extensões podem declarar métodos `@Observer` (um parâmetro, não estáticos).
  O `ObserverRegistrar` registra e desassina esses observers por plugin, usa
  `WeakReference` para o alvo e, com `async = true`, entrega em thread virtual.
- Eventos da API incluem `LoadMenuRequested`, `OpenSettingsRequested`,
  `MenuToggleRequested`, `MenuItemBadgeChanged`, `MenuItemVisibilityChanged`,
  `PluginNotificationChanged`, `PluginUnloaded` e `CarteiraAlteradaEvent`.
- Listeners de UI devem ser cacheados em campo e removidos (ou ter a
  `Subscription` fechada) em `@OnHide`/`@OnDispose`.

---

## 7. Atualização online de plugins

### 7.1 Modelo de publicação

O modelo separa **descoberta** (catálogo central) de **metadados de versão**
(arquivo do próprio plugin). Publicar uma nova versão de um plugin não exige
alterar o catálogo.

```mermaid
flowchart LR
    subgraph PluginRepo["Repositório do plugin (GitHub Pages)"]
        PXML["plugin.xml<br/>version, downloadUrl, sha256,<br/>sizeBytes, minAppVersion, notes"]
        JAR["releases/<id>-<version>.jar"]
    end
    subgraph IndexRepo["Repositório central (GitHub Pages)"]
        CAT["plugins.xml<br/>schemaVersion=2<br/>id, name, description, url"]
    end
    App["NexusMod<br/>Configurações → Plugins"] -->|"GET catálogo"| CAT
    CAT -->|"url de cada plugin"| App
    App -->|"GET url + plugin.xml"| PXML
    PXML -->|"downloadUrl"| JAR
    JAR -->|"SHA-256 + validação"| App
    App -->|"instala / atualiza"| Plugins["plugins/*.jar"]
    Plugins -->|"backup"| Backups["plugin-backups/"]
```

XMLs: o catálogo (`plugins.xml`) contém apenas `id`, `name`, `description` e
`url` de cada plugin; o `plugin.xml` publicado na URL do plugin contém o
`release` atual. O schema legado `schemaVersion="1"` ainda é aceito, mas o fluxo
atual é o `schemaVersion="2"`.

### 7.2 Serviço de atualização

```mermaid
flowchart TB
    UI["GlobalSettingsController"] --> SVC["DefaultPluginUpdateService"]
    Boot["UpdateServiceFactory / HostBootstrap"] --> SVC
    SVC --> CLIENT["PluginCatalogClient<br/>HTTP + ETag"]
    SVC --> DL["PluginDownloader<br/>streaming + SHA-256"]
    SVC --> VAL["PluginArtifactValidator<br/>JAR/descritor"]
    SVC --> INST["PluginInstaller<br/>transação + compensação"]
    SVC --> BK["PluginBackupStore<br/>backups + retenção"]
    SVC --> SET["PluginUpdateSettings<br/>SettingsService system"]
    SVC -->|"listeners via invokeLater"| UI
    CLIENT --> CAT["Catálogo XML + plugin.xml"]
    DL --> CACHE["plugin-cache/*.part"]
    INST --> LOCK["PluginOperationLock"]
    INST --> OSGI["OsgiCore / Pf4jOSGiAdapter"]
    INST --> REC["PluginUpdateRecovery<br/>pending-update.properties"]
    BK --> BDIR["plugin-backups/"]
```

O `UpdateServiceFactory` envolve o serviço real com `DecoratorChain`
(`RetryingPluginUpdateService -> LoggingPluginUpdateService -> real`), assim
como o `PluginInstallService` criado no bootstrap.

- **Disparadores**: automático na inicialização (~2 s depois) e periódico em
  thread virtual; manual pelo botão **Verificar atualizações**; ao salvar uma
  nova URL de catálogo.
- **Sem duplicidade**: uma verificação em andamento é compartilhada
  (`CompletableFuture`); operações por plugin são controladas por um conjunto
  de operações ativas.
- **Sem bloquear a EDT**: rede, validação e troca de arquivos rodam em threads
  virtuais; atualizações de UI são despachadas com `SwingUtilities.invokeLater`.
- **Regra de versão**: atualização disponível quando
  `catalog.version > installed.version` **e** `minAppVersion <= AppInfo.VERSION`.
  A comparação usa `PluginVersion` (SemVer próprio: pré-release menor que final,
  build metadata ignorado).

### 7.3 Fluxo de verificação

```mermaid
sequenceDiagram
    autonumber
    participant T as Gatilho (scheduler, botão ou URL)
    participant SVC as DefaultPluginUpdateService
    participant CLI as PluginCatalogClient
    participant CAT as Catálogo XML
    participant PLG as plugin.xml por plugin
    participant SET as SettingsService
    participant UI as GlobalSettingsController

    T->>SVC: checkForUpdates(manual)
    SVC->>CLI: fetch() com If-None-Match (ETag)
    CLI->>CAT: GET HTTPS
    alt 304 Not Modified
        CLI-->>SVC: catálogo em cache
    else 200 OK
        CAT-->>CLI: XML (máx. 256 KB)
        CLI->>CLI: parser seguro + validação schemaVersion
        CLI-->>SVC: PluginCatalog
    end
    loop cada plugin do catálogo
        SVC->>PLG: GET <url>plugin.xml (com ETag próprio)
        PLG-->>SVC: release (versão, sha256, tamanho, minAppVersion)
    end
    SVC->>SVC: compara com installed e monta PluginUpdateStatus
    SVC->>SET: persiste etag e lastCheckedAt
    SVC->>UI: notifica listeners (invokeLater)
    UI->>UI: badge "Nova versão X disponível" e notificação única
```

### 7.4 Troca transacional, rollback e recuperação

```mermaid
sequenceDiagram
    autonumber
    participant UI as GlobalSettingsController
    participant SVC as DefaultPluginUpdateService
    participant DL as PluginDownloader
    participant VAL as PluginArtifactValidator
    participant INST as PluginInstaller
    participant LOCK as PluginOperationLock
    participant BK as PluginBackupStore
    participant OSGI as OsgiCore / Pf4jOSGiAdapter
    participant UIH as PluginUiHooks

    UI->>SVC: update(pluginId) ou rollback(pluginId, versao)
    SVC->>DL: baixa para plugin-cache/*.part (ou usa backup)
    DL->>VAL: valida SHA-256, tamanho, plugin.properties e classe
    VAL-->>SVC: JAR validado
    SVC->>INST: installUpdate / rollback
    INST->>LOCK: acquireWrite()
    INST->>BK: backup do JAR atual + metadata.properties
    INST->>BK: grava pending-update.properties
    INST->>UIH: beforeReplace(pluginId)
    INST->>OSGI: stopBundle + dispose + uninstallBundle
    INST->>INST: move JAR validado para plugins/ (atômico)
    INST->>OSGI: installBundle(jar, iniciar = !desativado)
    alt sucesso
        INST->>BK: limpa marcador, aplica retenção
        INST->>UIH: afterReplace(pluginId)
    else falha
        INST->>OSGI: remove parcial + reinstala backup
        INST->>BK: restaura estado ativo/desativado
        INST-->>UI: erro tipado
    end
    SVC-->>UI: atualiza status e lista
```

```mermaid
stateDiagram-v2
    [*] --> Ocioso
    Ocioso --> Baixando: update()
    Baixando --> Ocioso: falha de rede
    Baixando --> Validando: arquivo .part completo
    Validando --> Ocioso: checksum/descritor inválido
    Validando --> Preparando: JAR válido
    Preparando --> Trocando: backup + marcador gravados
    Preparando --> Ocioso: falha no backup
    Trocando --> Ocioso: sucesso (retenção aplicada)
    Trocando --> Compensando: falha após remover atual
    Compensando --> Ocioso: backup restaurado
    Trocando --> Recuperacao: crash do processo
    Recuperacao --> Ocioso: alvo íntegro concluído
    Recuperacao --> Compensando: restaura versão anterior
    Ocioso --> Rollback: rollback(versao)
    Rollback --> Trocando: mesma transação reversível
```

Garantias operacionais:

- **Validação antes de tocar no plugin instalado**: HTTPS + allowlist de hosts,
  redirecionamentos revalidados (até 5 saltos), XML ≤ 256 KB, JAR ≤ 50 MB,
  SHA-256 obrigatório, `plugin.id`/`plugin.version` internos iguais aos
  metadados, classe `plugin.class` presente e nome local gerado pelo app.
- **Backup e rollback**: a versão anterior fica em
  `plugin-backups/<id>/<versao>/`; o rollback revalida o backup e usa o mesmo
  pipeline transacional, fazendo backup da versão atual antes da troca.
- **Recuperação pós-crash**: `PluginUpdateRecovery` roda antes do
  `PluginLoader.startMonitoring`, lê `pending-update.properties` e conclui ou
  restaura a transação sem impedir o boot.
- **Manutenção**: `PluginUpdateMaintenance` remove `.part`/temporários, remove
  backups corrompidos e aplica a retenção de `plugins.backup.keep`.
- **Dependências**: `plugin.dependencies` no `plugin.properties` é validado pelo
  PF4J; ao instalar pelo catálogo, dependências obrigatórias ausentes são
  baixadas e instaladas antes do plugin solicitado. Dependências opcionais
  (`id?`) ausentes são ignoradas; ciclos e versões incompatíveis são rejeitados.

---

## 8. Decisões arquiteturais

As decisões abaixo são a referência para evoluir a base sem quebrar contratos
existentes.

```mermaid
flowchart TB
    subgraph Drivers["Direcionadores"]
        Q1["Extensibilidade em runtime"]
        Q2["Isolamento de plugins"]
        Q3["Atualizações confiáveis"]
        Q4["Operação sem backend"]
        Q5["Segurança"]
        Q6["UI leve e consistente"]
    end
    Q1 --> D1["ADR-01: PF4J atrás de PluginRuntime/OsgiCore"]
    Q2 --> D2["ADR-02: API isolada em nexusmod-api"]
    Q3 --> D8["ADR-08: transação + backup + recovery"]
    Q4 --> D7["ADR-07: catálogo XML estático no Pages"]
    Q5 --> D9["ADR-09: HTTPS, allowlist, SHA-256, XML seguro"]
    Q6 --> D3["ADR-03: Swing + FlatLaf com definições descritivas"]
    Q1 --> D6["ADR-06: tela central x painel lateral x rodapé"]
    Q3 --> D4["ADR-04: SQLite + UnitOfWork/SettingsService"]
    Q2 --> D5["ADR-05: ciclo de vida, PluginScope e referências fracas"]
    Q1 --> D10["ADR-10: dist via Maven Assembly + app.home"]
    Q2 --> D11["ADR-11: camadas + DI por annotations"]
    Q4 --> D12["ADR-12: telemetria por portas e hub em memória"]
```

### ADR-01 — PF4J encapsulado por `PluginRuntime`/`OsgiCore`

- **Contexto**: a base nasceu explorando um modelo OSGi-like, mas usa PF4J para
  gerenciar plugins.
- **Decisão**: expor o port composto `PluginRuntime` (`PluginLifecycle`,
  `PluginRepository`, `PluginStateStore`, `PluginExtensionRegistry`) e
  `PluginInstallService` na infraestrutura; `OsgiCore` é a fachada e
  `Pf4jOSGiAdapter` (depreciado) delega a `Pf4jLifecycleAdapter`,
  `PluginInstallCoordinator`, `PluginDependencyResolver`,
  `PluginDescriptorReader`, `Pf4jPluginStateStore` e `ObserverRegistrar`. Os
  handlers de pontos de extensão são configurados em `ExtensionPointRegistry`.
- **Consequências**: o restante do código e os testes dependem de interfaces
  estáveis; trocar/evoluir o framework fica isolado no adaptador. Em troca, o
  adaptador precisa traduzir estados, extensões e erros do PF4J.

### ADR-02 — API de plugins separada em `nexusmod-api`

- **Contexto**: plugins são carregados em classloaders próprios e precisam de um
  contrato estável sem arrastar a implementação da UI ou do banco.
- **Decisão**: todo contrato público (SPI, definições descritivas de UI,
  `PluginServices`, `UnitOfWork`, `SettingsService`, eventos e DTOs de update)
  vive em `nexusmod-api` 1.0.0, sem Swing nem `java.sql.*`. Plugins novos
  dependem apenas dela; `nexusmod-presentation`, `nexusmod-infrastructure` e
  `nexusmod-bootstrap` são detalhes do host.
- **Consequências**: compatibilidade binária é preservada com métodos `default`
  e overloads aditivos; qualquer classe interna não deve vazar para a API.
  Mudanças na API exigem atenção à compatibilidade dos plugins publicados.

### ADR-03 — Swing + FlatLaf com definições descritivas na API

- **Contexto**: o projeto é desktop e precisa de temas, ícones e componentes
  customizados sem exigir que plugins conheçam a implementação da janela.
- **Decisão**: `nexusmod-presentation` concentra Swing/FlatLaf, navegação e
  configurações; plugins contribuem UI apenas por definições descritivas
  (`ScreenDefinition`, `SidePanelDefinition`, `FooterActionDefinition`,
  `SettingsField`, `ThemeContributor.lookAndFeelClassName()`). O host resolve
  ícones, componentes e persistência via `UiAdapters` e `AppController`.
- **Consequências**: plugins ficam independentes da apresentação e testáveis em
  headless; a base controla roteamento, ciclo de vida e persistência.

### ADR-04 — SQLite com `UnitOfWork`, repositórios e `SettingsService` chave/valor

- **Contexto**: a aplicação precisava de persistência local simples, com
  transações e isolamento de configurações por plugin.
- **Decisão**: uma conexão SQLite compartilhada (`db/app.db`) criada por
  `SessionFactory` e exposta internamente como `SqlSession`/`DatabaseSession`;
  plugins recebem `UnitOfWork` (`begin`/`commit`/`rollback`/`update`/`queryRows`),
  `PluginSettingsRepository` e `AppSettingsRepository`, além de uma tabela
  `app_settings(plugin_id, key, value)` gerenciada por `SettingsService`, com
  `system` como namespace da aplicação.
- **Consequências**: instalação sem servidor e backup simples de arquivo; a
  conexão única exige cuidado com transações concorrentes (operações longas
  devem evitar segurar a conexão). Configurações de plugins ficam naturalmente
  isoladas por namespace e a API não expõe `java.sql.*`.

### ADR-05 — Ciclo de vida explícito, PluginScope, referências fracas e hot unload

- **Contexto**: plugins podem ser desativados, removidos e atualizados com a
  aplicação aberta, sem vazar timers, listeners ou o classloader.
- **Decisão**: controllers/painéis usam as anotações
  `@OnInit`/`@OnChange`/`@OnHide`/`@OnDispose` despachadas por
  `LifecycleDispatcher` (idempotente, `WeakHashMap`); extensões recebem
  `@Inject PluginServices` e `@OnInit`/`@OnDispose` via `ApplicationComposer`;
  fábricas de tela/painel são chamadas sob demanda; estado por plugin vive em
  `PluginScope`/`PluginSession` e é fechado no unload; observers `@Observer` usam
  `WeakReference` e são desassociados por plugin.
- **Consequências**: telas sem estado podem ser recriadas e coletadas pelo GC,
  e a remoção de plugins limpa menus/rodapé/painéis/observers e o escopo
  automaticamente. Plugins precisam respeitar o contrato: parar recursos em
  `@OnHide`/`@OnDispose`/`stop()` e não guardar referências estáticas ao host.

### ADR-06 — Separação entre tela central, painel lateral e rodapé

- **Contexto**: existem necessidades distintas de UI: tela principal de uma
  tarefa, ferramenta auxiliar que acompanha a tela atual e ação global rápida.
- **Decisão**: `ScreenProvider` + `ScreenDefinition` para a área central;
  `SidePanelProvider` + `SidePanelDefinition` com modos `DOCKED` e `OVERLAY`
  para painéis auxiliares; `FooterActionProvider` + `FooterActionDefinition`
  (ação direta ou menu) para atalhos no rodapé. Operações são expostas por
  `UiHost` e o estado dos painéis é persistido pela base.
- **Consequências**: o usuário mantém a tela central visível enquanto usa o
  painel; a base centraliza layout, colapso, largura e persistência. Plugins só
  escolhem o modo e fornecem uma fábrica.

### ADR-07 — Catálogo estático no GitHub Pages com `plugin.xml` por plugin

- **Contexto**: não há backend e o projeto queria atualização sem custo de
  infraestrutura, com independência entre plugins.
- **Decisão**: catálogo central estático (`plugins.xml`) só com dados de
  descoberta; cada repositório de plugin publica seu `plugin.xml` e seus JARs
  versionados. O app faz `GET` com `ETag` e consulta o `plugin.xml` de cada
  plugin.
- **Consequências**: publicar uma nova versão não altera o catálogo; não há
  autenticação nem rate limit. Em troca, o cache de CDN do Pages pode atrasar a
  propagação e o app precisa validar robustamente artefatos baixados de hosts
  externos.

### ADR-08 — Atualização transacional com lock, backup, marcador e rollback

- **Contexto**: substituir um JAR enquanto o watcher monitora a pasta e o plugin
  está em execução pode causar corrida, plugin ausente ou corrupção em caso de
  falha/crash.
- **Decisão**: `PluginOperationLock` (leitura no watcher, escrita nas operações),
  backup antes da troca, marcador `pending-update.properties`, instalação com
  compensação em falha, `PluginUpdateRecovery` na inicialização, rollback
  revalidando backups e `PluginUpdateMaintenance` para limpeza/retenção.
- **Consequências**: operações ficam mais complexas e usam disco para backups,
  mas garantem que uma falha não deixe o plugin ausente ou em estado parcial.
  Staging/cache/backups ficam fora de `plugins/` para não confundir o watcher.

### ADR-09 — Segurança no caminho de atualização

- **Contexto**: o app baixa XML e executáveis (JARs) de hosts externos e os
  carrega no próprio processo.
- **Decisão**: somente HTTPS; allowlist de hosts em páginas, downloads e
  redirecionamentos; parser XML sem DOCTYPE/entidades externas/XInclude;
  limites de tamanho; SHA-256 obrigatório; validação estrutural do JAR;
  sanitização de `plugin.id`/versão e nome local gerado pelo app.
- **Consequências**: reduz superfície de ataque (XXE, JAR adulterado, path
  traversal, downloads ilimitados) ao custo de rejeitar catálogos/hosts fora da
  allowlist. Novos hosts precisam ser adicionados explicitamente e testados.

### ADR-10 — Empacotamento via `dist` e resolução de `app.home`

- **Contexto**: a aplicação precisa de uma pasta executável previsível para
  encontrar plugins, banco, logs e backups, tanto rodando pela IDE quanto pelo
  script ou JAR.
- **Decisão**: o módulo `dist` monta `target/NexusMod-app` com `bin/`, `lib/` e
  `plugins/`; `HostBootstrap` resolve `app.home` (system property →
  `dist/target/...` → `target/...`). O JAR executável
  (`bin/nexusmod-bootstrap-0.0.1.jar`) usa `Class-Path` relativo para `../lib/`.
- **Consequências**: a execução pela IDE exige `cwd` em `dist/` (já configurado
  no `.vscode/launch.json`) ou `-Dapp.home`; o layout fica isolado do
  classloader de plugins.

### ADR-12 — Telemetria e auditoria por portas e hub em memória

- **Contexto**: plugins especializados precisam consumir métricas e auditoria
  do host (APM, SIEM, dashboard) sem que o núcleo embuta persistência, retenção,
  formato de APM ou envio para rede.
- **Decisão**: o host produz e distribui sinais; plugins consomem por
  `TelemetryExporterProvider` e produzem por `PluginServices.telemetry()`. O
  transporte é um `TelemetryHub` próprio (não o `HostEventBus`) com entrega
  assíncrona em lote, fila limitada por assinante, redação, quotas e
  quarentena. Métricas são snapshot periódico + push somente quando há
  assinante; auditoria é push orientado a eventos. Contratos novos vivem em
  `nexusmod-api` (`telemetry`) com `default` em `PluginServices`, mantendo
  compatibilidade binária 1.0.0.
- **Consequências**: núcleo leve, sem dependências externas, sem migração de
  banco; exportador lento/falho não bloqueia o produtor nem outros plugins. Em
  troca, sem exportador registrado não há persistência de auditoria, e o
  isolamento é de entrega/filtragem (não sandbox na JVM).

### ADR-11 — Arquitetura em camadas e DI por annotations

- **Contexto**: a base cresceu com service locator (`CoreResourses`), classes
  "deus" e estado estático, dificultando testes e evolução.
- **Decisão**: dividir em `nexusmod-domain`, `nexusmod-api`,
  `nexusmod-application`, `nexusmod-infrastructure`, `nexusmod-presentation` e
  `nexusmod-bootstrap`; usar `ApplicationComposer` (`@Service`/`@Inject`/
  `@Provides`) como container leve sem framework externo; aplicar decorators
  (`DecoratorChain`: `Retrying -> Logging -> real`) para preocupações
  transversais em instalação, atualização e catálogo.
- **Consequências**: direção de dependência única e testável, ausência de
  service locator/estado estático no host e possibilidade de usar
  implementações em memória nos testes. Em troca, há mais módulos, POMs e
  wiring explícito no composition root.

---

## 9. Atributos de qualidade e limitações

| Atributo | Mecanismos |
| --- | --- |
| Extensibilidade | SPI em `nexusmod-api`, `@Extension`, hot deploy, múltiplos pontos de UI. |
| Isolamento | API pura (sem Swing/JDBC), camadas com direção de dependência única, classloaders do PF4J, limpeza por `pluginId`, sem estáticos para o host. |
| Confiabilidade | `PluginOperationLock`, backup/rollback, marcador de transação, recovery e maintenance. |
| Segurança | HTTPS + allowlist, parser XML endurecido, limites de tamanho, SHA-256 e validação de JAR. |
| Desempenho/UI | EDT livre, threads virtuais para I/O, operações assíncronas com progresso, referências fracas. |
| Observabilidade | Logs diários em `logs/`, painel lateral flutuante de observabilidade (ícone de ferramentas no rodapé) com métricas da JVM, status do hub de telemetria e visualizador de logs; contratos de telemetria/auditoria para plugins exportadores. |
| Testabilidade | `nexusmod-domain`/`nexusmod-api` sem UI/Swing; `ApplicationComposer` com implementações em memória; JUnit 5 nos módulos, testes headless com `HttpServer` local e diretórios temporários; probes de lifecycle/memória. |

Limitações conhecidas:

- Rollback automático usa apenas backups locais; não há rollback remoto via
  catálogo.
- O catálogo aceita hosts em allowlist fixa; catálogos em outros domínios
  exigem ajuste de código/configuração.
- A conexão SQLite é única e compartilhada; escritas longas devem ser evitadas
  para não serializar a aplicação.
- A propagação de novos artefatos no GitHub Pages depende do cache de CDN.
- O núcleo não persiste auditoria nem métricas: persistência, retenção e exportação ficam a cargo de plugins consumidores.

---

## 10. Mapa de código

| Área | Caminho |
| --- | --- |
| Bootstrap / composition root | `nexusmod-bootstrap/src/main/java/com/dsg/nexusmod/Main.java`, `HostBootstrap.java` |
| Factory de loader/update/UI hooks | `nexusmod-bootstrap/src/main/java/com/dsg/nexusmod/bootstrap/` |
| Use-cases e DI | `nexusmod-application/src/main/java/com/dsg/nexusmod/application/`, `nexusmod-application/src/main/java/com/dsg/nexusmod/di/ApplicationComposer.java` |
| Domínio puro | `nexusmod-domain/src/main/java/com/dsg/nexusmod/` |
| API de plugins/UI/eventos/DI | `nexusmod-api/src/main/java/com/dsg/nexusmod/` |
| Fachada do runtime de plugins | `nexusmod-infrastructure/src/main/java/com/dsg/nexusmod/osgi/OsgiCore.java` |
| Adaptador e ciclo de vida PF4J | `nexusmod-infrastructure/src/main/java/com/dsg/nexusmod/osgi/pf4j/` |
| Watcher de plugins | `nexusmod-infrastructure/src/main/java/com/dsg/nexusmod/osgi/PluginLoader.java` |
| Serviços por plugin | `nexusmod-infrastructure/src/main/java/com/dsg/nexusmod/bootstrap/HostPluginServicesFactory.java` |
| Telemetria (contratos/hub/coleta) | `nexusmod-api/src/main/java/com/dsg/nexusmod/telemetry/`, `nexusmod-application/src/main/java/com/dsg/nexusmod/telemetry/`, `nexusmod-infrastructure/src/main/java/com/dsg/nexusmod/telemetry/` |
| Banco e configurações | `nexusmod-infrastructure/src/main/java/com/dsg/nexusmod/database/`, `nexusmod-infrastructure/src/main/java/com/dsg/nexusmod/settings/` |
| Atualização online | `nexusmod-infrastructure/src/main/java/com/dsg/nexusmod/updates/` e `nexusmod-api/src/main/java/com/dsg/nexusmod/updates/` |
| Shell e telas base | `nexusmod-presentation/src/main/java/com/dsg/ui/` |
| Configurações globais | `nexusmod-presentation/src/main/java/com/dsg/ui/settings/GlobalSettingsController.java` |
| Empacotamento e execução | `dist/pom.xml`, `dist/src/main/assembly/assembly.xml`, `dist/executar.sh` |
| Templates de publicação | `exemplos/github-plugins/` |
| Configuração VS Code | `.vscode/launch.json`, `.vscode/tasks.json` |

Próximo passo: siga o [Tutorial do desenvolvedor](tutorial-desenvolvedor.md)
para preparar o ambiente e começar a implementar.
