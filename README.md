# NexusMod

> **Onde cada módulo se conecta.** *Nexus* (latim *nectere*, "ligar, conectar")
> é o ponto central que une tudo; *Mod* são os módulos. O host é o **nexus** —
> janela, navegação, banco, configurações, telemetria, ciclo de vida e
> atualizações — e os plugins são os **mods** que entram, saem e se integram em
> tempo de execução, sem recompilar a base.

Base modular em Java para aplicações desktop com **PF4J** (Plugin Framework for
Java), interface **Swing + FlatLaf** e persistência local em **SQLite**. O
projeto explora a construção de aplicativos extensíveis, nos quais plugins são
JARs instalados, atualizados e removidos em tempo de execução.

## 📚 Documentação

| Documento | Conteúdo |
| --- | --- |
| [Arquitetura](docs/arquitetura.md) | Componentes, fluxos, diagramas Mermaid e decisões arquiteturais (ADRs). |
| [Tutorial do desenvolvedor](docs/tutorial-desenvolvedor.md) | Como preparar o ambiente, compilar, executar, criar plugins, testar, gerar o Javadoc e publicar atualizações. |
| [Skills de plugins](docs/skills/README.md) | Receitas passo a passo para agentes de IA criarem plugins (tela, painel, rodapé, configurações, telemetria, dados, publicação). |
| [Exemplos de publicação](exemplos/github-plugins/README.md) | Templates de repositório de plugin e de catálogo XML para GitHub Pages. |
| [Plano do plugin mermar](docs/plano-plugin-mermar/README.md) | Plano em fases para o jogo Merchants & Marauders (Swing + Java2D + java.net.Socket) como plugin. |

## Índice

- [Visão geral](#visão-geral)
- [Funcionalidades](#funcionalidades)
- [Requisitos](#requisitos)
- [Início rápido](#início-rápido)
- [Estrutura do projeto](#estrutura-do-projeto)
- [API de plugins](#api-de-plugins)
- [Atualização online de plugins](#atualização-online-de-plugins)
- [Desenvolvimento](#desenvolvimento)

## Visão geral

O NexusMod serve como base para aplicações desktop modulares: a aplicação
hospedeira fornece janela, navegação, configurações, banco de dados, ciclo de
vida de plugins e atualização online; os plugins contribuem telas, painéis
laterais, ações no rodapé, temas e seções de configuração.

Objetivos principais:

- **Arquitetura modular** em camadas (`domain`, `api`, `application`,
  `infrastructure`, `presentation`, `bootstrap`) sobre PF4J, com plugins
  independentes e reutilizáveis.
- **Extensibilidade em runtime** sem recompilar a base nem reiniciar o app.
- **Contrato estável** (`nexusmod-api`) isolando plugins da implementação do
  host.
- **Atualizações confiáveis** com catálogo XML, validação SHA-256, backup,
  rollback e recuperação pós-crash.

## Funcionalidades

- **Arquitetura modular**: base construída com PF4J, permitindo adicionar,
  substituir, desativar e remover módulos em tempo de execução.
- **Inicialização com splash screen**: carrega banco, interface, recuperação,
  plugins, tema e pré-carregamentos antes de exibir a janela principal, com
  progresso ao vivo; gancho de pré-carregamento via `HostBootstrap.addStartupPreloadTask`
  e ponto de extensão `StartupPreloadProvider` para plugins.
- **Identidade visual**: logo do NexusMod (`AppLogo`) exibido na barra de
  tarefas e na moldura das janelas, ao lado do título no cabeçalho e na splash
  screen.
- **Configurações globais**: painel lateral flutuante mais largo (engrenagem no
  rodapé) com seções **Plugins**, **Aparência** e seções contribuídas por
  plugins.
- **Gerenciamento de plugins**: instalar por upload ou catálogo,
  ativar/desativar (estado persistido) e remover.
- **UI extensível**: telas centrais (`ScreenProvider`/`ScreenDefinition`),
  painéis laterais `DOCKED` ou `OVERLAY`
  (`SidePanelProvider`/`SidePanelDefinition`), ações/ícones no rodapé
  (`FooterActionProvider`/`FooterActionDefinition`), temas (`ThemeContributor`)
  e seções de configuração (`SettingsContributor` com `SettingsField`).
- **Atualização online de plugins**: catálogo XML configurável em
  **Configurações → Plugins**, verificação automática/manual, badge de nova
  versão, download validado por HTTPS/SHA-256, instalação sem reiniciar,
  rollback local e recuperação pós-crash.
- **Aparência**: seleção e persistência de Look & Feel (FlatLaf), texto do
  cabeçalho, estado inicial do menu lateral e largura do menu.
- **Observabilidade**: ícone de ferramentas no rodapé abre um painel lateral
  flutuante com métricas de JVM (heap, threads, uptime), status do hub de
  telemetria (exportadores, publicados, descartados, falhas) e visualizador de
  logs com buffer ao vivo e arquivos diários em `logs/`.
- **Telemetria e auditoria extensíveis**: o host produz e distribui sinais
  (métricas e auditoria) por um hub assíncrono com fila limitada, redação e
  quotas; plugins especializados consomem por `TelemetryExporterProvider` e
  produzem por `PluginServices.telemetry()` (o núcleo não persiste nem envia
  dados pela rede).
- **Ciclo de vida**: hooks `@OnInit`/`@OnChange`/`@OnHide`/`@OnDispose` para
  controllers e painéis, `@OnInit`/`@OnDispose` e `@Inject PluginServices` nas
  extensões, e `load`/`start`/`stop`/`dispose` da classe `Plugin` do PF4J, com
  limpeza automática de menus, controllers, painéis, ações, observers e do
  `PluginScope` ao remover um plugin.
- **Banco local**: SQLite (`db/app.db`) acessado internamente por `SqlSession`
  e exposto aos plugins como `UnitOfWork`,
  `PluginSettingsRepository`/`AppSettingsRepository` e `SettingsService`
  chave/valor isolado por plugin.

## Requisitos

- **Java 25+** (JDK)
- **Apache Maven 3.9+**

## Início rápido

```bash
git clone https://github.com/girotodenis/NexusMod.git
cd NexusMod
mvn clean install
cd dist
./executar.sh
```

A aplicação montada fica em `dist/target/NexusMod-app/`. Para instalar um
plugin manualmente, copie o `.jar` para `dist/target/NexusMod-app/plugins/` —
o sistema detecta e inicia o plugin automaticamente (hot deploy).

> Para rodar e depurar no VS Code, criar plugins e entender o fluxo completo,
> siga o [Tutorial do desenvolvedor](docs/tutorial-desenvolvedor.md).

## Estrutura do projeto

```text
NexusMod/
├── nexusmod-domain/        # Entidades e regras puras do domínio
├── nexusmod-api/           # SPI puro de plugins (sem Swing/JDBC) — dependência dos plugins
├── nexusmod-application/   # Use-cases, ports e DI leve (ApplicationComposer)
├── nexusmod-infrastructure/# PF4J, SQLite, configurações, temas e atualizações
├── nexusmod-presentation/  # Shell Swing + FlatLaf, configurações, logs e notificações
├── nexusmod-bootstrap/     # Main, HostBootstrap e factories (composition root)
├── dist/                   # Monta a aplicação executável (NexusMod-app)
├── exemplos/               # Templates de publicação no GitHub Pages
├── docs/                   # Arquitetura e tutorial do desenvolvedor
└── pom.xml                 # Build multi-módulo
```

A descrição detalhada de cada módulo, suas dependências e os diagramas estão em
[Arquitetura](docs/arquitetura.md).

## API de plugins

Principais contratos em `nexusmod-api` (1.0.0):

| Contrato | Uso |
| --- | --- |
| `org.pf4j.Plugin` + `@Extension` | Ciclo de vida nativo do PF4J (`load`/`start`/`stop`/`dispose`) e extensões descobertas pelo processador `@Extension`. |
| `@Inject PluginServices` | Serviços tipados e não nulos do host: `pluginSettings()`, `appSettings()`, `unitOfWork()`, `settings()`, `install()`, `environment()`, `events()`, `updates()`, `scope()` e `telemetry()`. |
| `@Telemetria` / `@Auditoria` / `@AuditoriaInput` + `TelemetryPort.envolver(...)` | Produção declarativa de métricas e auditoria: anote métodos de uma implementação, exponha por interface e envolva o serviço no proxy do aspecto. |
| `ScreenProvider` + `ScreenDefinition` | Telas centrais declarativas (id, título, grupo, ordem, ícone, fábrica e disposer); o host adapta o objeto criado (controller, `JPanel` ou `Component`) para Swing. |
| `ControllerContent<T>` | Contrato mínimo opcional para controllers de telas/painéis (`getPanel()`), com hooks de ciclo de vida. |
| `SidePanelProvider` + `SidePanelDefinition` | Painel lateral `DOCKED` (redimensiona a área central) ou `OVERLAY` (flutua por cima), colapsável e persistido. |
| `FooterActionProvider` + `FooterActionDefinition` | Ícone no rodapé (ação direta ou menu) com realce via `active()`; itens recalculados sob demanda. |
| `SettingsContributor` + `SettingsField` | Seção adicional nas Configurações globais descrita por campos `TEXT`/`BOOLEAN`. |
| `ThemeContributor` | Tema (Look & Feel) adicional em **Aparência**, declarado pelo nome da classe. |
| `StartupPreloadProvider` + `StartupPreloadTask` | Tarefas de pré-carregamento executadas durante a splash screen, antes de exibir a janela principal, com `StartupProgress` (0–100). |
| `@OnInit` / `@OnChange` / `@OnHide` / `@OnDispose` | Hooks de ciclo de vida de controllers e painéis (`com.dsg.nexusmod.ui.lifecycle`); extensões recebem `@OnInit`/`@OnDispose` via `ApplicationComposer`. |
| `@Service` / `@Inject` / `@Provides` + `ApplicationComposer` | Injeção de dependências leve sem framework externo, usada no composition root e nas extensões. |
| `ObservableModel<T>` | Composição para modelos observáveis com observers em `WeakReference`. |
| `EventBus`, `@Observer`, `Subscription` | Barramento tipado (`subscribe`/`publish`), assinatura cancelável e observers em métodos não estáticos de extensões. |
| `UnitOfWork`, `PluginSettingsRepository`, `AppSettingsRepository`, `SettingsService` | Acesso a SQLite sem expor `java.sql.*` e configurações chave/valor isoladas por plugin. |
| `PluginScope` / `PluginSession` | Estado opcional por plugin carregado; o host fecha e limpa no unload. |
| `PluginInstallService` | Inspeção, instalação e desinstalação programática com resultado tipado e rollback. |
| `PluginUpdateService` | Catálogo, verificação, atualização, instalação e rollback assíncronos (`CompletableFuture`). |
| `TelemetryPort` / `TelemetryExporterProvider` | Produção (`audit`, `counter`, `gauge`, `timer`) e consumo (`onAudit`, `onMetrics`, `subscription`) de telemetria e auditoria com fila limitada, redação e quotas (`com.dsg.nexusmod.telemetry`). |
| `UiHost` | Agregação de `MenuHost`, `SidePanelHost` e `NotificationService` entregue aos controllers. |

Plugins devem depender apenas de `com.dsg.nexusmod:nexusmod-api:1.0.0`.

Exemplos de código, escolha entre tela central e painel lateral e regras de
ciclo de vida/threading estão no
[Tutorial do desenvolvedor](docs/tutorial-desenvolvedor.md#6-pontos-de-extensão-de-ui).

## Atualização online de plugins

Plugins são atualizados a partir de um catálogo XML publicado no GitHub Pages
(ou outro host HTTPS configurado), sem reiniciar a aplicação:

- **Descoberta**: o catálogo central (`plugins.xml`, `schemaVersion="2"`)
  contém `id`, nome, descrição e URL de cada plugin.
  A codificação dos bytes deve corresponder à declaração XML; recomenda-se UTF-8.
  Para compatibilidade, XMLs declarados como ISO-8859-1 cujos bytes não ASCII
  sejam UTF-8 válido são interpretados como UTF-8. Esses bytes são ambíguos:
  um XML ISO-8859-1 com a mesma sequência também será interpretado como UTF-8.
- **Metadados da versão**: cada repositório de plugin publica seu
  `plugin.xml` com `version`, `downloadUrl`, `sha256`, `sizeBytes`,
  `minAppVersion`, `notes` e `publishedAt`; um novo deploy já publica a
  atualização sem alterar o catálogo.
- **URL do catálogo**: configurável em **Configurações → Plugins** ou por
  `-Dplugins.catalog.url=https://...` (precedência: propriedade do sistema >
  configuração persistida > padrão).
- **Verificação**: automática na inicialização e periódica, ou manual pelo
  botão **Verificar atualizações**; plugins desatualizados mostram badge e
  botão **Atualizar**.
- **Lista única de plugins**: em **Configurações → Plugins**, os plugins
  instalados aparecem no topo da lista (marcados como instalados) e os demais
  plugins do catálogo logo abaixo, com instalação e resolução automática de
  dependências obrigatórias.
- **Segurança**: HTTPS obrigatório, allowlist de hosts, parser XML sem
  DOCTYPE/entidades externas, limites de tamanho (XML 256 KB, JAR 50 MB),
  SHA-256 obrigatório e validação estrutural do JAR.
- **Rollback e recuperação**: backups locais em `plugin-backups/<id>/<versao>/`,
  **Voltar para X** na lista de plugins, compensação automática em falha e
  recuperação pós-crash na inicialização.

Detalhes do modelo, fluxos e decisões: [Arquitetura](docs/arquitetura.md#7-atualização-online-de-plugins).
Guia de publicação com templates: [Exemplos de publicação](exemplos/github-plugins/README.md).

## Desenvolvimento

Comandos mais usados:

```bash
mvn clean install                         # compila, testa e monta dist/target/NexusMod-app
mvn -DskipTests package                   # compila e empacota sem testes
mvn -pl nexusmod-domain,nexusmod-api,nexusmod-application,nexusmod-infrastructure,nexusmod-presentation -am test
cd dist && ./executar.sh                  # executa a aplicação montada
./dist/pack-appimage.sh                   # gera o AppImage do Linux em dist/target/appimage/
./dist/pack-windows.sh                    # gera o .exe do Windows em dist/target/windows/
```

### Empacotar como AppImage (Linux)

O script [`dist/pack-appimage.sh`](dist/pack-appimage.sh) monta um AppImage
autocontido (com runtime Java mínimo gerado por `jlink`, então a máquina de
destino não precisa ter Java instalado):

```bash
./dist/pack-appimage.sh
# gera dist/target/appimage/NexusMod-0.0.1-x86_64.AppImage

./dist/pack-appimage.sh --skip-build   # reaproveita dist/target/NexusMod-app
chmod +x dist/target/appimage/NexusMod-*-x86_64.AppImage
./dist/target/appimage/NexusMod-*-x86_64.AppImage
```

Requisitos do build: JDK 25+ (`jlink`), Maven, `curl` e rede para baixar o
`appimagetool` na primeira execução (ou defina `APPIMAGETOOL=/caminho/do/tool`).
Plugins presentes em `dist/target/NexusMod-app/plugins/` são incluídos no pacote.

O AppImage é montado somente-leitura; por isso o `AppRun` grava banco, logs e
plugins em `~/.local/share/nexusmod` (ou em `${XDG_DATA_HOME}/nexusmod`). Para
usar outro diretório, defina `NEXUSMOD_HOME`; para opções extras da JVM, defina
`NEXUSMOD_JAVA_OPTS`. Na primeira execução os plugins empacotados são copiados
para esse diretório; depois disso vale o conteúdo do diretório do usuário.
Em sistemas sem FUSE 2 (ex.: Ubuntu 22.04+), execute com
`--appimage-extract-and-run`.

### Empacotar como executável do Windows (SFX)

O equivalente ao AppImage no Windows é um `.exe` único autocontido. Ele é
montado por [`dist/pack-windows.sh`](dist/pack-windows.sh) (cross-build a
partir do Linux) ou por [`dist/pack-windows.ps1`](dist/pack-windows.ps1)
(executado no próprio Windows), sempre com runtime Java mínimo gerado por
`jlink`:

```bash
./dist/pack-windows.sh
# gera dist/target/windows/NexusMod-0.0.1-x64.exe

./dist/pack-windows.sh --skip-build   # reaproveita dist/target/NexusMod-app
```

```powershell
.\dist\pack-windows.ps1
.\dist\pack-windows.ps1 -SkipBuild
```

Requisitos do build: JDK 25+ (`jlink`), Maven e `7z`/`7zz`/`7za`/`7zr` no
`PATH`. O script do Linux baixa, na primeira execução, os `jmods` de um JDK 25
do Windows (usados pelo `jlink` para gerar o runtime do Windows) e o módulo SFX
`7zsd.sfx` do projeto 7zsfxmm; use `WINDOWS_JDK_JMODS=/caminho/jdk/jmods` e
`SFX_MODULE=/caminho/7zsd.sfx` para reaproveitar arquivos locais. No Windows, o
script usa o JDK do `JAVA_HOME` e baixa o `7zr.exe` se não houver 7-Zip
instalado. Plugins presentes em `dist/target/NexusMod-app/plugins/` são
incluídos no pacote.

O launcher é [`dist/windows/NexusMod.cmd`](dist/windows/NexusMod.cmd), análogo
ao `AppRun`: o `.exe` extrai a aplicação em `%LOCALAPPDATA%\NexusMod\app` e
grava banco, logs e plugins em `%LOCALAPPDATA%\NexusMod` (ou em `NEXUSMOD_HOME`,
se definido). Na primeira execução os plugins empacotados são copiados para
esse diretório (marcador `.seeded`); `NEXUSMOD_JAVA_OPTS` passa opções extras à
JVM. Como o `.exe` não é assinado, o SmartScreen do Windows pode pedir
confirmação no primeiro uso.

Ao contribuir:

- Preserve os contratos públicos de `nexusmod-api` (métodos `default` e
  overloads aditivos para manter compatibilidade com plugins publicados) e
  mantenha a API livre de Swing e `java.sql.*`.
- Não bloqueie a EDT; use `SwingWorker`/threads e `SwingUtilities.invokeLater`.
- Libere recursos em `@OnHide`/`@OnDispose`/`stop()`/`dispose()` e evite
  referências estáticas ao host.
- Adicione testes focados e mantenha a suíte passando.

Checklist completo e solução de problemas: [Tutorial do desenvolvedor](docs/tutorial-desenvolvedor.md#11-checklist-de-contribuição).
