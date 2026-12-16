# NexusMod

NexusMod é uma base modular desenvolvida com PF4J (Plugin Framework for Java), projetada para servir como ponto de partida para a construção de aplicações desktop modulares. Este projeto tem como objetivo ser um estudo de viabilidade, explorando a flexibilidade e escalabilidade proporcionadas pela arquitetura de aplicativos modulares baseados em plugins na linguagem Java.

## Objetivo

O principal objetivo do NexusMod é fornecer uma base sólida para aplicações desktop modulares, facilitando o desenvolvimento de projetos que compartilhem componentes e promovendo a reutilização de código. Além disso, este projeto busca explorar o potencial do PF4J, avaliando sua aplicabilidade em projetos reais.

## Características

- Arquitetura Modular: Construído com base no PF4J, permitindo a criação de módulos independentes e reutilizáveis.
- Extensibilidade: Suporte para adicionar ou substituir módulos sem necessidade de alterar a base do projeto.
- Configurações globais: tela central (engrenagem no rodapé) com gerenciamento de plugins, temas, observabilidade e seções contribuídas por plugins.
- Gerenciamento de plugins: instalar (upload), ativar/desativar (persistido) e remover plugins em tempo de execução.
- Atualização online de plugins: catálogo XML configurável em **Configurações → Plugins**, verificação automática/manual, badge de nova versão, download validado por HTTPS/SHA-256, atualização sem reiniciar, rollback local e recuperação pós-crash.
- Aparência: seleção e persistência de Look & Feel (FlatLaf), texto do
  cabeçalho, estado inicial do menu lateral (aberto, fechado ou lembrar a
  última ação do usuário) e largura do menu (automática conforme o conteúdo
  ou fixa).
- Observabilidade: métricas de JVM (memória, threads, uptime) na tela de configurações.
- Logs: tela de logs com buffer ao vivo e leitura de arquivos diários (`sistema_2026_12_22.log`).
- Ciclo de vida: hooks `load`/`start`/`stop`/`dispose` com liberação automática de menus, controllers e recursos.
- Foco em Projetos Desktop: Otimizado para o desenvolvimento de aplicações desktop.
- Propósito Educacional: Voltado para o aprendizado e experimentação com tecnologias de modularidade.

## Requisitos

Para executar ou desenvolver com o NexusMod, você precisará dos seguintes requisitos:

- **Java 25+** (JDK instalado)
- **Apache Maven 3.9+** para gerenciamento de dependências e build

## Estrutura do Projeto

A estrutura do projeto é modular e usa PF4J como framework de plugins:
NexusMod/
├── osgi/ # Módulo principal do sistema (classe Main, serviços, carregamento)
├── pf4j-common/ # lib compartilhada (API do plugin)
├── ui-core/ # UI base (Swing + FlatLaf) + configurações globais, temas, logs
├── dist/ # monta a estrutura executável do projeto
├── plugin-configurar/ # experimento anterior (fora do build atual)
└── README.md # Este arquivo

### API do plugin (principais interfaces em `pf4j-common`)

- `OsgiPlugin` — ponto de entrada; recebe `CoreResourses` (banco, serviço OSGi,
  metadados, configurações) e expõe ciclo de vida `load`/`start`/`stop`/`dispose`.
- `ItemMenu` — adiciona itens/subitens ao menu lateral.
- `ControllerPlugin` — registra controllers/serviços sem menu.
- `SettingsContributor` — adiciona uma seção de configurações nas configurações globais.
- `ThemeContributor` — adiciona um tema (Look & Feel) à seção "Aparência" das configurações.
- `FooterAction` — adiciona um ícone no rodapé (ação direta ou menu) à
  esquerda de Configurações globais, com realce `active()`.
- `SidePanelContributor` — adiciona um painel lateral `DOCKED` (redimensiona o
  conteúdo central) ou `OVERLAY` (flutua por cima), colapsável e persistido.
- `ControllerContent` + `OnInit`/`OnChange` — telas com ciclo de vida.
- `OnHide` — chamado quando a tela deixa de ser exibida (navegação). Libere
  timers, observers e listeners aqui.
- `OnDispose` — chamado quando o controller é descartado definitivamente
  (plugin desativado/removido).
- `MenuItem.builder()` — item de menu com grupo, texto, ícone, ordem e controller.
- `Session` — acesso ao banco (SQLite) com transações e queries.
- `SettingsService` — persistência de configurações chave/valor por plugin.

Guia completo para autores de plugin (escolha entre tela central e painel
lateral, `DOCKED` × `OVERLAY`, colapso, largura, rodapé, ciclo de vida e
exemplos `@Extension`): [`docs/extensoes-ui-plugins.md`](docs/extensoes-ui-plugins.md).

Um plugin é instalado copiando seu `.jar` para a pasta `plugins/`; o sistema
detecta e inicia o plugin automaticamente (hot deploy).

## Boas práticas de memória e recursos (plugins)

O ciclo de navegação da base foi desenhado para que telas possam ser coletadas
pelo GC quando não estão mais visíveis:

- **Menu → controller**: `MenuItem.builder().controller(Supplier)` é chamado a
  cada clique. Para telas sem estado, retorne uma nova instância
  (`() -> new MinhaController()`), que deixa de ser referenciada ao sair. Se a
  tela precisa manter estado, guarde a instância e reutilize-a. Controllers
  exibidos são rastreados por referência fraca; não os acumule em listas ou
  campos estáticos.
- **Telas com recursos ativos** (Swing `Timer`, `SwingWorker`, listeners em
  serviços/menus, observers de modelos): implemente `OnHide` e pare/remova
  esses recursos ao sair da tela. Implemente `OnChange` para recriá-los quando
  a tela for reexibida.
- **Modelos observáveis**: `ModelAbstract` mantém observers por
  `WeakReference` e remove automaticamente os já coletados. Ainda assim, remova
  o observer explicitamente (`removeObserver`) em `OnHide` para evitar que uma
  tela descartada continue recebendo atualizações.
- **Eventos globais**: `ContextApp` também usa referências fracas, mas só o
  listener fica vivo enquanto o objeto que o contém estiver vivo. Listeners
  anônimos/lambda sem referência forte em algum componente podem ser coletados
  e deixar de receber eventos; mantenha o listener em um campo do controller,
  view ou componente dono.
- **Ciclo de vida do plugin**: encerre threads, executores, timers, conexões e
  listeners em `OsgiPlugin.stop()` e finalize em `OsgiPlugin.dispose()`. Evite
  campos `static` que apontem para telas, models ou `CoreResourses` (eles
  impedem a liberação do classloader do plugin ao desativar/atualizar).
- **Recursos de SO/banco**: feche `InputStream`/`ResultSet` com
  try-with-resources e prefira `Session.query(sql, handler, params)`.
- **Coleções**: use limites para buffers e listas de histórico (o
  `SwingLogAppender`, por exemplo, é limitado a 1000 entradas). Pagine ou
  carregue dados sob demanda em tabelas/listas grandes.
- **Observabilidade**: a tela **Configurações globais → Sistema** mostra heap
  usado/máximo, threads e uptime; use-a para acompanhar a aplicação durante
  navegações repetidas.

## Instalação programática de plugins

A base expõe `PluginInstallService` (disponível também em
`CoreResourses.getPluginInstallService()`), com resultado tipado e diagnóstico:

- `inspect(Path)`: valida o descritor (`plugin.properties`), versão semântica,
  compatibilidade com o host (`plugin.requires`) e dependências, sem alterar o
  `PluginManager`.
- `install(Path[, options])`: carrega e inicia o plugin retornando estado
  `STARTED`/`FAILED`, com timeout configurável e rollback da versão anterior em
  caso de falha.
- `uninstall(String)`: remove o plugin e retorna o resultado da operação.

`CoreResourses.getHostEnvironment()` expõe os caminhos do host (`appHome`,
`pluginsDir` e `stagingDir`).

## Atualização online de plugins

Plugins podem ser atualizados a partir de um catálogo XML publicado no GitHub
Pages (ou outro host HTTPS configurado), sem reiniciar o aplicativo. O
catálogo central guarda apenas `id`, nome, descrição e URL de cada plugin; os
metadados da versão publicada (`version`, `downloadUrl`, `sha256`,
`sizeBytes`, `minAppVersion`, `notes` e `publishedAt`) ficam no `plugin.xml`
gerado no repositório do próprio plugin, então um novo deploy do plugin já
publica a atualização sem alterar o catálogo:

- **URL do catálogo:** configurável em **Configurações → Plugins** (campo
  **URL do catálogo**, botões **Salvar URL** e **Restaurar padrão**), com
  padrão `https://6271798ma.com.br/plugins.xml`. Também pode ser sobrescrita
  por `-Dplugins.catalog.url=https://...` (precedência: propriedade do sistema
  > configuração persistida > padrão).
- **Chaves persistidas (`system`):** `plugins.catalog.url`,
  `plugins.catalog.etag`, `plugins.catalog.lastCheckedAt`,
  `plugins.update.autoCheck` (padrão `true`),
  `plugins.update.intervalHours` (padrão `24`), `plugins.backup.keep`
  (padrão `3`, entre 1 e 20) e `plugins.update.lastNotified.<pluginId>`.
- **Verificação:** automática na inicialização (após ~2 s) e periódica em
  thread virtual, ou manual pelo botão **Verificar atualizações**. Plugins
  desatualizados exibem badge `Nova versão X disponível` e botão
  **Atualizar**; a notificação global aparece uma única vez por plugin/versão.
- **Catálogo de disponíveis:** todos os plugins publicados no catálogo são
  listados em **Configurações → Plugins** na seção **Plugins disponíveis no
  catálogo**, mesmo sem nenhum plugin instalado, com nome, versão, descrição,
  origem e botão **Instalar** (download validado, instalação e carregamento
  sem reiniciar). Ao instalar, o item migra para a lista de plugins instalados.
- **Dependências automáticas:** dependências obrigatórias declaradas em
  `plugin.dependencies` no `plugin.properties` que não estejam instaladas são
  baixadas e instaladas automaticamente do catálogo, em qualquer profundidade
  e antes do plugin solicitado. Restrições de versão (`id@>=1.0.0`),
  dependências ausentes e ciclos são validados; dependências opcionais (`id?`)
  ausentes são ignoradas.
- **Segurança:** somente HTTPS, allowlist de hosts para páginas/downloads e
  redirecionamentos, parser XML sem DOCTYPE/entidades externas, limite de
  256 KB no XML e 50 MB no JAR, SHA-256 obrigatório e validação estrutural do
  JAR (`plugin.properties`/`plugin.class`) antes de tocar no plugin instalado.
- **Troca transacional e rollback:** o JAR atual é copiado para
  `plugin-backups/<id>/<versao>/` (`metadata.properties` com hash/tamanho);
  falhas restauram automaticamente a versão anterior. A lista permite **Voltar
  para X** usando o backup local, e o estado ativo/desativado é preservado.
- **Recuperação pós-crash:** antes de iniciar o monitoramento de plugins,
  `PluginUpdateRecovery` lê `plugin-backups/<id>/pending-update.properties` e
  conclui ou restaura a transação; `PluginUpdateMaintenance` limpa temporários
  de `plugin-cache/`, remove backups corrompidos e aplica a retenção.
- **Documentação completa:** veja
  [`docs/atualizacao-online-plugins.md`](docs/atualizacao-online-plugins.md) e
  os templates de publicação em
  [`exemplos/github-plugins/`](exemplos/github-plugins/README.md).

## Instalação

Siga as etapas abaixo para configurar e executar o projeto localmente:

1. Clone este repositório:
  
   git clone https://github.com/girotodenis/NexusMod.git
   cd NexusMod

2. Compile o projeto usando o Maven:
   mvn clean install

3. Execute a aplicação (o diretório de trabalho deve ser `dist/`):
   cd dist
   java -jar target/NexusMod-app/bin/osgi-0.0.1.jar

> Para rodar e depurar no VS Code, veja o [GUIA_VSCODE.md](GUIA_VSCODE.md).

