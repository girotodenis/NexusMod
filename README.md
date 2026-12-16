# NexusMod

Base modular em Java para aplicações desktop com **PF4J** (Plugin Framework for
Java), interface **Swing + FlatLaf** e persistência local em **SQLite**. O
projeto explora a construção de aplicativos extensíveis, nos quais plugins são
JARs instalados, atualizados e removidos em tempo de execução.

## 📚 Documentação

| Documento | Conteúdo |
| --- | --- |
| [Arquitetura](docs/arquitetura.md) | Componentes, fluxos, diagramas Mermaid e decisões arquiteturais (ADRs). |
| [Tutorial do desenvolvedor](docs/tutorial-desenvolvedor.md) | Como preparar o ambiente, compilar, executar, criar plugins, testar e publicar atualizações. |
| [Exemplos de publicação](exemplos/github-plugins/README.md) | Templates de repositório de plugin e de catálogo XML para GitHub Pages. |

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

- **Arquitetura modular** sobre PF4J, com plugins independentes e reutilizáveis.
- **Extensibilidade em runtime** sem recompilar a base nem reiniciar o app.
- **Contrato estável** (`pf4j-common`) isolando plugins da implementação do host.
- **Atualizações confiáveis** com catálogo XML, validação SHA-256, backup,
  rollback e recuperação pós-crash.

## Funcionalidades

- **Arquitetura modular**: base construída com PF4J, permitindo adicionar,
  substituir, desativar e remover módulos em tempo de execução.
- **Configurações globais**: tela central (engrenagem no rodapé) com seções
  **Plugins**, **Aparência**, **Sistema** e seções contribuídas por plugins.
- **Gerenciamento de plugins**: instalar por upload ou catálogo,
  ativar/desativar (estado persistido) e remover.
- **UI extensível**: telas centrais (`ItemMenu`), painéis laterais `DOCKED` ou
  `OVERLAY` (`SidePanelContributor`), ações/ícones no rodapé (`FooterAction`),
  temas (`ThemeContributor`) e seções de configuração (`SettingsContributor`).
- **Atualização online de plugins**: catálogo XML configurável em
  **Configurações → Plugins**, verificação automática/manual, badge de nova
  versão, download validado por HTTPS/SHA-256, instalação sem reiniciar,
  rollback local e recuperação pós-crash.
- **Aparência**: seleção e persistência de Look & Feel (FlatLaf), texto do
  cabeçalho, estado inicial do menu lateral e largura do menu.
- **Observabilidade**: métricas de JVM (heap, threads, uptime) e visualizador de
  logs com buffer ao vivo e arquivos diários em `logs/`.
- **Ciclo de vida**: hooks `@OnInit`/`@OnChange`/`@OnHide`/`@OnDispose` (anotações;
  interfaces históricas seguem como fallback) para controllers e
  `load`/`start`/`stop`/`dispose` para plugins, com limpeza
  automática de menus, controllers, painéis e ações ao remover um plugin.
- **Banco local**: SQLite (`db/app.db`) com `Session` transacional e
  `SettingsService` chave/valor isolado por plugin.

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
├── osgi/                 # Módulo principal: Main, runtime PF4J, banco, updates
├── pf4j-common/          # API compartilhada com os plugins (contratos e DTOs)
├── ui-core/              # UI base (Swing + FlatLaf), configurações, temas, logs
├── dist/                 # Monta a aplicação executável (NexusMod-app)
├── exemplos/             # Templates de publicação no GitHub Pages
├── docs/                 # Arquitetura e tutorial do desenvolvedor
├── plugin-configurar/    # Experimento legado (fora do build atual)
└── pom.xml               # Build multi-módulo
```

A descrição detalhada de cada módulo, suas dependências e os diagramas estão em
[Arquitetura](docs/arquitetura.md).

## API de plugins

Principais contratos em `pf4j-common`:

| Contrato | Uso |
| --- | --- |
| `OsgiPlugin` | Ponto de entrada do plugin; recebe `CoreResourses` (sessão de banco, serviço de runtime, metadados, configurações, instalação e ambiente do host) e expõe `load`/`start`/`stop`/`dispose`. |
| `ItemMenu` + `ControllerContent` | Itens/subitens no menu lateral associados a controllers com ciclo de vida. |
| `ControllerPlugin` | Registra controllers/serviços sem item de menu. |
| `SidePanelContributor` | Painel lateral `DOCKED` (redimensiona a área central) ou `OVERLAY` (flutua por cima), colapsável e persistido. |
| `FooterAction` | Ícone no rodapé (ação direta ou menu) com realce via `active()`. |
| `SettingsContributor` | Seção adicional nas Configurações globais. |
| `ThemeContributor` | Tema (Look & Feel) adicional em **Aparência**. |
| `@OnInit` / `@OnChange` / `@OnHide` / `@OnDispose` | Hooks de ciclo de vida de controllers e painéis (anotações em `com.dsg.nexusmod.ui.lifecycle`; interfaces legadas `@Deprecated` como fallback). |
| `ObservableModel<T>` | Composição para modelos observáveis com observers em `WeakReference`. |
| `com.dsg.nexusmod.events.*` | `EventBus` tipado (`subscribe`/`publish`), `Subscription`, anotação `@Observer` e eventos (`LoadMenuRequested`, `OpenSettingsRequested`, `MenuToggleRequested`, `PluginNotificationChanged`, `CarteiraAlteradaEvent`). |
| `Session` / `SettingsService` | Acesso ao banco SQLite e persistência de configurações por plugin. |
| `PluginInstallService` | Inspeção, instalação e desinstalação programática com resultado tipado. |

Exemplos de código, escolha entre tela central e painel lateral e regras de
ciclo de vida/threading estão no
[Tutorial do desenvolvedor](docs/tutorial-desenvolvedor.md#6-pontos-de-extensão-de-ui).

## Atualização online de plugins

Plugins são atualizados a partir de um catálogo XML publicado no GitHub Pages
(ou outro host HTTPS configurado), sem reiniciar a aplicação:

- **Descoberta**: o catálogo central (`plugins.xml`, `schemaVersion="2"`)
  contém `id`, nome, descrição e URL de cada plugin.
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
- **Catálogo de disponíveis**: plugins ainda não instalados aparecem em
  **Plugins disponíveis no catálogo**, com instalação e resolução automática de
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
mvn -pl pf4j-common,osgi,ui-core -am test # testes dos módulos base
cd dist && ./executar.sh                  # executa a aplicação montada
```

Ao contribuir:

- Preserve os contratos públicos de `pf4j-common` (métodos `default` e
  overloads aditivos para manter compatibilidade com plugins publicados).
- Não bloqueie a EDT; use `SwingWorker`/threads e `SwingUtilities.invokeLater`.
- Libere recursos em `OnHide`/`stop()`/`dispose()` e evite referências
  estáticas ao host.
- Adicione testes focados e mantenha a suíte passando.

Checklist completo e solução de problemas: [Tutorial do desenvolvedor](docs/tutorial-desenvolvedor.md#11-checklist-de-contribuição).
