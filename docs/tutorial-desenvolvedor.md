# Tutorial do Desenvolvedor

Este tutorial mostra como preparar o ambiente, compilar, executar e desenvolver
no NexusMod: criar plugins, contribuir com telas e painéis, persistir dados,
testar e publicar atualizações.

- Para entender os componentes, fluxos e decisões arquiteturais, veja o
  [Documento de arquitetura](arquitetura.md).
- Para a visão geral do projeto, veja o [README](../README.md).

## Guia de migração — Fase 3 (`nexusmod-api` 1.0.0)

A base foi reorganizada em camadas (`nexusmod-domain`, `nexusmod-api`,
`nexusmod-application`, `nexusmod-infrastructure`, `nexusmod-presentation`,
`nexusmod-bootstrap`). O módulo `pf4j-common` 1.0.0 é apenas compatibilidade
depreciada e re-exporta `nexusmod-api` por uma release. Plugins novos devem
depender somente de `nexusmod-api` 1.0.0.

| Antes | Agora |
| --- | --- |
| `load(CoreResourses)` | Extensão `@Extension` (~`ScreenProvider`, `SidePanelProvider`, `FooterActionProvider`) com `@Inject PluginServices` e métodos `@OnInit`/`@OnDispose` |
| `ControllerContent<T extends JPanel>` + `MenuItem` com `Icon` | `ScreenDefinition.builder()...factory(...)` registrado por `ScreenProvider` (o host resolve Swing) |
| `SidePanelContributor` com `JPanel`/`Icon` | `SidePanelProvider` retornando `List<SidePanelDefinition>` (ícone por descrição, modo DOCKED/OVERLAY, larguras) |
| `FooterAction`/`FooterMenuItem` com `Icon` | `FooterActionProvider` retornando `List<FooterActionDefinition>` e `FooterActionDefinition.Item` |
| `ThemeContributor.lookAndFeel()` | `ThemeContributor.lookAndFeelClassName()` (nome da classe) |
| `SettingsContributor.createPanel()` | `SettingsContributor.fields()` com `SettingsField.text(...)`/`SettingsField.bool(...)` |
| `Session`/JDBC no plugin | `PluginServices.pluginSettings()`, `appSettings()` e `UnitOfWork` (`begin/commit/rollback/update/queryRows`) |
| `PluginServices.session()` | Removido; use `pluginSettings()`, `appSettings()` ou `unitOfWork()` |
| Eventos por string | `EventBus.publish(evento)` + `@Observer` em método de extensão |
| `PluginServicesAware.bindServices(...)` | `@Inject PluginServices` na extensão |
| `ControllerRoot` | `UiHost` (ou `MenuHost`/`SidePanelHost`/`NotificationService` segregados) |

Exemplo mínimo de extensão de tela:

```java
@Extension
public class MinhaExtensao implements ScreenProvider {
    @Inject private PluginServices services;

    @OnInit
    void onInit() { /* inicializa use-cases/repositórios do plugin */ }

    @OnDispose
    void onDispose() { /* libera recursos; o PluginScope é fechado no unload */ }

    @Override
    public List<ScreenDefinition> screens() {
        return List.of(ScreenDefinition.builder()
                .id("meu.plugin.tela")
                .title("Minha tela")
                .group("Meus plugins")
                .order(1)
                .iconDescription("FileChooser.detailsViewIcon")
                .factory(() -> new MinhaTelaController(/* deps por construtor */))
                .build());
    }
}
```

## Índice

1. [Pré-requisitos](#1-pré-requisitos)
2. [Clonar, compilar e testar](#2-clonar-compilar-e-testar)
3. [Executar a aplicação](#3-executar-a-aplicação)
4. [Estrutura do projeto](#4-estrutura-do-projeto)
5. [Criando seu primeiro plugin](#5-criando-seu-primeiro-plugin)
6. [Pontos de extensão de UI](#6-pontos-de-extensão-de-ui)
7. [Banco de dados e configurações](#7-banco-de-dados-e-configurações)
8. [Ciclo de vida, threading e memória](#8-ciclo-de-vida-threading-e-memória)
9. [Testes e qualidade](#9-testes-e-qualidade)
10. [Publicando plugins e atualização online](#10-publicando-plugins-e-atualização-online)
11. [Checklist de contribuição](#11-checklist-de-contribuição)
12. [Solução de problemas](#12-solução-de-problemas)

---

## 1. Pré-requisitos

| Ferramenta | Versão | Verificação |
| --- | --- | --- |
| JDK | **25+** | `java -version` |
| Apache Maven | **3.9+** | `mvn -version` |
| Git | qualquer recente | `git --version` |

O projeto compila com `maven.compiler.release=25`; um JDK 25 ou superior é
obrigatório. Para desenvolvimento, instale o **Extension Pack for Java** no VS
Code (`vscjava.vscode-java-pack`).

---

## 2. Clonar, compilar e testar

```bash
git clone https://github.com/girotodenis/NexusMod.git
cd NexusMod
mvn clean install
```

O `mvn clean install` compila todos os módulos, roda os testes e monta a
aplicação em `dist/target/NexusMod-app/`.

Comandos úteis:

```bash
# Só compilar e empacotar (sem testes)
mvn -DskipTests package

# Rodar todos os testes
mvn test

# Rodar os testes dos módulos base
mvn -pl nexusmod-domain,nexusmod-api,nexusmod-application,nexusmod-infrastructure,nexusmod-presentation -am test

# Rodar uma classe de teste específica
mvn -pl osgi -Dtest=PluginInstallerTest test
```

> **Mirror Maven inacessível**: se aparecer erro como
> `Could not transfer artifact ... from/to dpf-m2`, seu `~/.m2/settings.xml`
> aponta para um Nexus indisponível. Ajuste o mirror para o Maven Central ou
> use um settings limpo:
>
> ```bash
> cat > /tmp/mvn-central-settings.xml <<'EOF'
> <?xml version="1.0" encoding="UTF-8"?>
> <settings xmlns="http://maven.apache.org/SETTINGS/1.0.0">
>   <mirrors/>
> </settings>
> EOF
> mvn -s /tmp/mvn-central-settings.xml clean install
> ```

---

## 3. Executar a aplicação

### 3.1 Pela linha de comando

Depois do build, a forma mais garantida é usar o script do módulo `dist`:

```bash
cd dist
./executar.sh
```

O script usa `$JAVA_HOME/bin/java` (ou `java` do `PATH`), passa
`--enable-native-access=ALL-UNNAMED` (evita aviso do JDBC SQLite no JDK 24+) e
define `-Dapp.home` para `dist/target/NexusMod-app`.

Alternativas:

```bash
cd dist
java -jar target/NexusMod-app/bin/osgi-0.0.1.jar

# ou forçando a localização de plugins/banco
java -Dapp.home=/caminho/para/dist/target/NexusMod-app \
     --enable-native-access=ALL-UNNAMED \
     -jar /caminho/para/dist/target/NexusMod-app/bin/osgi-0.0.1.jar
```

A resolução de `app.home` segue esta ordem: `-Dapp.home` →
`dist/target/NexusMod-app` → `target/NexusMod-app`. Rodando a partir da raiz do
repositório, o primeiro caminho é detectado automaticamente; rodando de `dist/`,
o segundo.

### 3.2 Pelo VS Code

O repositório já traz [`.vscode/launch.json`](../.vscode/launch.json) e
[`.vscode/tasks.json`](../.vscode/tasks.json):

1. Abra a pasta raiz (onde está o `pom.xml`) no VS Code.
2. Aguarde a importação do projeto Maven.
3. Pressione **F5** e escolha **NexusMod** — a configuração usa
   `"cwd": "${workspaceFolder}/dist"` e `projectName: osgi`.

Se `java.configuration.runtimes` em `.vscode/settings.json` apontar para um
caminho que não existe na sua máquina, ajuste o caminho do JDK 25.

Tasks disponíveis (**Terminal → Run Task**):

- **Build NexusMod**: `mvn clean install -DskipTests`;
- **Run NexusMod**: executa `./executar.sh` em `dist/` após o build.

### 3.3 O que é criado em `dist/target/NexusMod-app/`

```text
dist/target/NexusMod-app/
├── bin/osgi-0.0.1.jar          # JAR principal (classe Main)
├── lib/*.jar                   # dependências (PF4J, FlatLaf, SQLite, logback...)
├── plugins/*.jar               # plugins instalados (hot deploy)
├── db/app.db                   # SQLite criado na primeira execução
├── logs/sistema_AAAAMMDD.log   # logs diários
├── plugin-cache/               # downloads em andamento (.part)
├── plugin-backups/             # versões anteriores para rollback
└── staging/                    # arquivos temporários de instalação
```

Para instalar um plugin manualmente, copie o `.jar` para
`dist/target/NexusMod-app/plugins/`. O watcher detecta e inicia o plugin em até
~2 segundos.

---

## 4. Estrutura do projeto

| Módulo | O que contém | Quando alterar |
| --- | --- | --- |
| `nexusmod-api/` | SPI puro de plugins: extensões descritivas (`ScreenDefinition`, `SidePanelDefinition`, `FooterActionDefinition`), `@Inject`/`@Service`/`@Provides`, `PluginServices`, eventos tipados e ports. Sem Swing/JDBC. | Ao criar/ajustar contratos públicos de plugins. |
| `osgi/` | `Main`, adaptador PF4J, `PluginLoader`, banco SQLite, `SqliteSettingsService` e todo o subsistema de atualização online. | Ao mexer no runtime, banco, carregamento de plugins ou updates. |
| `ui-core/` | Janela Swing, `AppController`, menu lateral, `SidePanelWorkspace`, rodapé, configurações globais, temas, logs, notificações. | Ao mexer na shell ou nas telas da própria base. |
| `dist/` | `pom.xml`, assembly e `executar.sh` que montam a pasta executável. | Ao mudar empacotamento ou layout de execução. |
| `plugin-configurar/` | Experimento legado **fora do build atual** (comentado no `pom.xml` raiz). | Apenas como referência histórica. |
| `exemplos/github-plugins/` | Templates de repositório de plugin e de catálogo central para GitHub Pages. | Ao publicar plugins ou testar o fluxo de catálogo. |
| `.vscode/` | `launch.json`, `tasks.json` e `settings.json` de desenvolvimento. | Ao ajustar execução/depuração local. |

O plugin de referência **`plugin-teste`** (showcase com telas, painéis, rodapé,
temas e configurações) e o `icons-plugin` ficam em repositórios próprios, no
modelo um repositório por plugin.

---

## 5. Criando seu primeiro plugin

Um plugin é um JAR com:

1. `plugin.properties` em `src/main/resources/`;
2. uma classe principal que estende `org.pf4j.Plugin`;
3. uma ou mais classes anotadas com `@Extension` implementando os contratos de
   `pf4j-common`;
4. dependência de `com.dsg.nexusmod:pf4j-common` (escopo `compile`) e das
   bibliotecas fornecidas pelo host (`slf4j-api`, `flatlaf`, `flatlaf-extras`)
   em escopo `provided`.

### 5.1 `pom.xml` do plugin

Crie um projeto Maven separado (ex.: `meu-plugin/`). Antes, garanta que
`pf4j-common` está no repositório local:

```bash
# na raiz do NexusMod
mvn -pl pf4j-common install -DskipTests
```

`pom.xml` mínimo (Java 25, PF4J e processador de anotações `@Extension`):

```xml
<project xmlns="http://maven.apache.org/POM/4.0.0">
  <modelVersion>4.0.0</modelVersion>
  <groupId>com.exemplo.nexusmod</groupId>
  <artifactId>meu-plugin</artifactId>
  <version>1.0.0</version>
  <packaging>jar</packaging>

  <properties>
    <maven.compiler.release>25</maven.compiler.release>
    <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
    <nexusmod.version>0.0.1</nexusmod.version>
  </properties>

  <dependencies>
    <dependency>
      <groupId>com.dsg.nexusmod</groupId>
      <artifactId>pf4j-common</artifactId>
      <version>${nexusmod.version}</version>
      <scope>compile</scope>
    </dependency>
    <dependency>
      <groupId>org.slf4j</groupId>
      <artifactId>slf4j-api</artifactId>
      <version>2.0.17</version>
      <scope>provided</scope>
    </dependency>
    <dependency>
      <groupId>com.formdev</groupId>
      <artifactId>flatlaf</artifactId>
      <version>3.6</version>
      <scope>provided</scope>
    </dependency>
    <dependency>
      <groupId>org.junit.jupiter</groupId>
      <artifactId>junit-jupiter</artifactId>
      <version>5.13.4</version>
      <scope>test</scope>
    </dependency>
  </dependencies>

  <build>
    <resources>
      <resource>
        <directory>src/main/resources</directory>
        <filtering>true</filtering>
      </resource>
    </resources>
    <plugins>
      <plugin>
        <groupId>org.apache.maven.plugins</groupId>
        <artifactId>maven-compiler-plugin</artifactId>
        <version>3.16.0</version>
        <configuration>
          <release>25</release>
          <annotationProcessors>
            <annotationProcessor>org.pf4j.processor.ExtensionAnnotationProcessor</annotationProcessor>
          </annotationProcessors>
        </configuration>
      </plugin>
      <plugin>
        <groupId>org.apache.maven.plugins</groupId>
        <artifactId>maven-surefire-plugin</artifactId>
        <version>3.5.4</version>
        <configuration>
          <argLine>-Djava.awt.headless=true</argLine>
        </configuration>
      </plugin>
    </plugins>
  </build>
</project>
```

### 5.2 Descritor `plugin.properties`

`src/main/resources/plugin.properties`:

```properties
plugin.id=meu-plugin
plugin.name=Meu Plugin
plugin.version=${project.version}
plugin.provider=Seu Nome ou Empresa
plugin.description=Exemplo didático de plugin para o NexusMod
plugin.class=com.exemplo.nexusmod.meu.MeuPlugin
plugin.homepage=https://seu-usuario.github.io/meu-plugin/
plugin.minAppVersion=0.0.1
# dependências opcionais (formato PF4J): id@>=1.0.0,opcional?
# plugin.dependencies=icons-plugin@>=1.0.0
```

- `plugin.id` deve ser único e usar apenas `[a-z0-9._-]`.
- `plugin.version` deve ser SemVer (a tag de publicação deve corresponder).
- `plugin.class` aponta para a classe que estende `org.pf4j.Plugin`.
- `plugin.homepage` (opcional) exibe a origem do plugin na UI.
- `plugin.minAppVersion` (opcional, padrão `0.0.0`) bloqueia instalação em
  bases mais antigas.
- `plugin.dependencies` (opcional) é validado pelo PF4J; na instalação pelo
  catálogo, dependências obrigatórias ausentes são baixadas automaticamente.

### 5.3 Classe principal e `CoreResourses`

Crie a classe que estende `org.pf4j.Plugin`. O acesso a banco, configurações,
host e serviços vem pelo `@Extension OsgiPlugin`:

```java
package com.exemplo.nexusmod.meu;

import org.pf4j.Plugin;
import org.pf4j.PluginWrapper;
import org.pf4j.Extension;

import com.dsg.nexusmod.osgi.CoreResourses;
import com.dsg.nexusmod.osgi.OsgiPlugin;

public class MeuPlugin extends Plugin {

    private static CoreResourses resources;

    public MeuPlugin(PluginWrapper wrapper) {
        super(wrapper);
    }

    public static CoreResourses resources() {
        return resources;
    }

    @Extension
    public static class OsgiPluginImpl implements OsgiPlugin {
        @Override
        public void load(CoreResourses resourses) {
            MeuPlugin.resources = resourses;
        }

        @Override
        public void start() {
            // iniciar recursos globais do plugin (threads, listeners...)
        }

        @Override
        public void stop() {
            // parar recursos em desativação/remoção/atualização
        }

        @Override
        public void dispose() {
            // liberação final; limpe referências estáticas se necessário
        }
    }
}
```

`CoreResourses` expõe:

- `getSession()` — acesso ao SQLite (`Session`);
- `getOsgiService()` — `OSGiFramework` (`OsgiCore`);
- `getPlugin()` — DTO `Plugin` com `pluginId`, versão, estado e homepage;
- `getSettingsService()` — configurações chave/valor (`SettingsService`);
- `getPluginInstallService()` — `inspect`/`install`/`uninstall` de plugins;
- `getHostEnvironment()` — caminhos `appHome`, `pluginsDir` e `stagingDir`.

### 5.4 Tela central com `ItemMenu` + controller

```java
package com.exemplo.nexusmod.meu;

import javax.swing.JLabel;
import javax.swing.JPanel;
import org.pf4j.Extension;

import com.dsg.nexusmod.controller.ControllerContent;
import com.dsg.nexusmod.controller.ControllerRoot;
import com.dsg.nexusmod.controller.MenuItem;
import com.dsg.nexusmod.osgi.Plugin;
import com.dsg.nexusmod.ui.ItemMenu;
import com.dsg.nexusmod.ui.lifecycle.OnChange;
import com.dsg.nexusmod.ui.lifecycle.OnHide;
import com.dsg.nexusmod.ui.lifecycle.OnInit;

public class MinhaTelaController implements ControllerContent<JPanel> {

    private final JPanel panel = new JPanel();
    private final JLabel label = new JLabel("Olá, NexusMod!");

    @Override
    public JPanel getPanel() {
        panel.add(label);
        return panel;
    }

    @OnInit
    public void onInit(ControllerRoot root) {
        // primeira exibição: criar listeners/recursos duradouros
    }

    @OnChange
    public void onChage(ControllerRoot root) {
        // toda exibição: atualizar dados/UI
    }

    @OnHide
    public void onHide() {
        // tela saiu de vista: parar timers, workers e remover listeners
    }

    @Extension
    public static class ItemMenuImpl implements ItemMenu {
        @Override
        public void addItemMenu(ControllerRoot root, Plugin plugin) {
            root.addMenuItem(MenuItem.builder()
                    .group("Meu Plugin")
                    .text("Minha Tela")
                    .order(10)
                    .controller(MinhaTelaController::new)
                    .build());
        }
    }
}
```

> Os hooks de ciclo de vida podem ser declarados com as anotações
> `@OnInit`/`@OnChange`/`@OnHide`/`@OnDispose` (pacote
> `com.dsg.nexusmod.ui.lifecycle`), cujos métodos podem receber um
> `ControllerRoot` ou nenhum parâmetro. As interfaces históricas `OnInit`,
> `OnChange`, `OnHide` e `OnDispose` continuam funcionando como fallback
> (`@Deprecated`).

Passe `() -> new MinhaTelaController()` para telas sem estado: o controller
deixa de ser referenciado ao sair e pode ser coletado pelo GC.

### 5.5 Compilar, instalar e testar

```bash
# no projeto do plugin
mvn clean package
```

Copie o JAR gerado para `dist/target/NexusMod-app/plugins/` (ou instale por
**Configurações → Plugins**). Em até ~2 segundos o plugin deve carregar e o item
**Meu Plugin → Minha Tela** deve aparecer no menu lateral.

Se estiver usando o `plugin-configurar` legado, ele não faz parte do fluxo
atual; o gerenciamento de plugins fica em **Configurações → Plugins**.

---

## 6. Pontos de extensão de UI

### 6.1 Escolha o tipo certo

| Necessidade | Ponto de extensão | Comportamento |
| --- | --- | --- |
| Tela principal (formulário, tabela, conteúdo próprio) | `ItemMenu` + `ControllerContent` (ou `ControllerPlugin`) | Ocupa a área central via `ControllerRoot.showContent(...)`; menu, cabeçalho e rodapé continuam visíveis. |
| Ferramenta auxiliar que acompanha a tela atual | `SidePanelContributor` | Painel à direita, fixo (`DOCKED`) ou flutuante (`OVERLAY`). Não substitui a tela central. |
| Atalho global no rodapé | `FooterAction` | Ícone à esquerda de Configurações globais; ação direta ou menu. |
| Seção nas Configurações globais | `SettingsContributor` | Seção extra em **Configurações**. |
| Look & Feel adicional | `ThemeContributor` | Tema exibido em **Aparência**. |

### 6.2 Painel lateral (`SidePanelContributor`)

```java
package com.exemplo.nexusmod.meu;

import javax.swing.Icon;
import javax.swing.JPanel;
import org.pf4j.Extension;

import com.dsg.nexusmod.controller.ControllerContent;
import com.dsg.nexusmod.ui.SidePanelContributor;
import com.dsg.nexusmod.ui.SidePanelMode;

@Extension
public class MeuPainelDocked implements SidePanelContributor {

    @Override public String id() { return "meu-plugin.painel"; } // único, prefixado
    @Override public String title() { return "Meu painel"; }
    @Override public Icon icon() { return null; }

    @Override public SidePanelMode mode() { return SidePanelMode.DOCKED; }
    @Override public int preferredWidth() { return 380; }
    @Override public int minWidth() { return 280; }
    @Override public int maxWidth() { return 0; } // 0 = limite seguro de 50% da janela
    @Override public boolean collapsible() { return true; }
    @Override public boolean startCollapsed() { return false; }
    @Override public int order() { return 10; }

    @Override
    public ControllerContent<? extends JPanel> createController() {
        return new MinhaTelaController();
    }
}
```

Como escolher o modo:

- **`DOCKED` (padrão)**: o painel entra em um `JSplitPane` ao lado do conteúdo
  central, que é reduzido; a divisória é arrastável e a largura é persistida.
  Vários painéis `DOCKED` convivem como abas ordenadas por `order()`.
- **`OVERLAY`**: o painel é desenhado por cima do conteúdo, ancorado à direita
  (estilo drawer), sem redimensionar a tela central; apenas um painel fica
  ativo por vez.

Colapso e persistência:

- `collapsible = true` mostra **Recolher painel** e permite recolher para uma
  faixa na borda direita; use os métodos do `ControllerRoot`:
  `openSidePanel(id)`, `closeSidePanel()`, `toggleSidePanel(id)`,
  `collapseSidePanel()`, `expandSidePanel()`, `isSidePanelOpen()`,
  `isSidePanelCollapsed()`.
- A base persiste no namespace `system`: `sidePanel.<id>.open`,
  `sidePanel.<id>.collapsed`, `sidePanel.<id>.width` e `sidePanel.active`.
- Re-registrar o mesmo `id` substitui o contribuidor anterior; ao remover o
  plugin, o painel é fechado e limpo automaticamente.

### 6.3 Ação no rodapé (`FooterAction`)

Ação direta (quando `menuItems()` está vazio):

```java
@Extension
public class MeuBotaoRodape implements FooterAction {
    @Override public String id() { return "meu-plugin.botao"; }
    @Override public String tooltip() { return "Abrir meu painel"; }
    @Override public Icon icon() { return null; } // null usa o ícone padrão de plugins
    @Override public int order() { return 10; }

    @Override
    public void onAction(ControllerRoot root) {
        root.toggleSidePanel("meu-plugin.painel");
    }

    @Override
    public boolean active() {
        return MeuEstado.painelVisivel();
    }
}
```

Menu (quando `menuItems()` retorna itens, recalculados a cada abertura):

```java
@Extension
public class MeuMenuRodape implements FooterAction {
    @Override public String id() { return "meu-plugin.menu"; }
    @Override public String tooltip() { return "Ações do meu plugin"; }
    @Override public Icon icon() { return null; }

    @Override
    public List<FooterMenuItem> menuItems() {
        boolean aberto = MeuEstado.painelVisivel();
        return List.of(
            new FooterMenuItem(aberto ? "Fechar painel" : "Abrir painel", root -> {
                if (aberto) {
                    root.closeSidePanel();
                } else {
                    root.openSidePanel("meu-plugin.painel");
                }
            }),
            new FooterMenuItem("Recolher painel", null, aberto,
                    root -> root.collapseSidePanel()),
            FooterMenuItem.separator(),
            new FooterMenuItem("Configurações globais",
                    root -> root.fireEvent(new OpenSettingsRequested()))
        );
    }

    @Override
    public boolean active() { return MeuEstado.painelVisivel(); }
}
```

- `active()` controla o realce do ícone. Quando o estado mudar (inclusive por
  ação assíncrona), chame `root.refreshFooterActions()`.
- Ícones com tamanho diferente de 16 px são normalizados para 16 px.

### 6.4 Configurações e temas contribuídos

```java
@Extension
public class MeuSettingsContributor implements SettingsContributor {
    @Override public String id() { return "meu-plugin"; }
    @Override public String title() { return "Meu Plugin"; }

    @Override
    public JPanel createPanel() {
        JPanel panel = new JPanel();
        JCheckBox check = new JCheckBox("Ativar recurso X");
        SettingsService settings = MeuPlugin.resources().getSettingsService();
        check.setSelected("true".equalsIgnoreCase(
                settings.get("meu-plugin", "recurso.x", "false")));
        check.addActionListener(e ->
                settings.set("meu-plugin", "recurso.x", String.valueOf(check.isSelected())));
        panel.add(check);
        return panel;
    }
}

@Extension
public class MeuTemaContributor implements ThemeContributor {
    @Override public String id() { return "meu-tema"; }
    @Override public String name() { return "Meu Tema"; }
    @Override public Class<? extends LookAndFeel> lookAndFeel() {
        return com.formdev.flatlaf.themes.FlatMacLightLaf.class;
    }
}
```

- Seções fixas das Configurações: **Plugins**, **Aparência** e **Sistema**;
  as contribuições de plugins aparecem após elas.
- `ThemeContributor` deve retornar uma classe `LookAndFeel` com construtor
  público sem argumentos.
- Use sempre um namespace próprio (normalmente o `plugin.id`) em
  `SettingsService` para isolar seus dados.

### 6.5 `ControllerPlugin` e eventos

- `ControllerPlugin` registra um controller sem item de menu:
  `Controller newController(ControllerRoot root, Plugin plugin)`.
- Eventos globais: `root.fireEvent(objeto)`, `root.fireEvent("nome", dado)`,
  `root.registerEvent(...)`. Itens de menu suportam eventos como
  `root.menuEvent(menu, "badgeNumber", 3)` e `root.menuEvent(menu, "visible", false)`.
- Progresso e notificações: `root.addNotification(mensagem, TaskNotificationType)`
  e `root.fireEvent(new Progress(percentual, "mensagem"))`.

---

## 7. Banco de dados e configurações

### 7.1 SQLite via `Session`

O banco fica em `${app.home}/db/app.db`. Use `try-with-resources` para
streams/recursos e prefira `Session.query` (fecha o `ResultSet`
automaticamente):

```java
Session session = MeuPlugin.resources().getSession();

session.executeUpdate(
    "CREATE TABLE IF NOT EXISTS meu_item (id INTEGER PRIMARY KEY, nome TEXT NOT NULL)");

session.executeUpdate("INSERT INTO meu_item (nome) VALUES (?)", "Exemplo");

List<String> nomes = session.query(
    "SELECT nome FROM meu_item ORDER BY nome",
    rs -> {
        List<String> lista = new ArrayList<>();
        while (rs.next()) lista.add(rs.getString(1));
        return lista;
    });
```

Transações:

```java
try {
    session.beginTransaction();
    // executeUpdate(...) ...
    session.commitTransaction();
} catch (SQLException e) {
    session.rollbackTransaction();
    throw new RuntimeException("Falha ao gravar", e);
}
```

### 7.2 `SettingsService`

```java
SettingsService settings = MeuPlugin.resources().getSettingsService();

String valor = settings.get("meu-plugin", "chave", "padrao");
settings.set("meu-plugin", "chave", "novo valor");
Map<String, String> todas = settings.getAll("meu-plugin");
```

A tabela `app_settings(plugin_id, key, value)` é criada automaticamente. O
namespace `system` é reservado à aplicação (aparência, painéis laterais,
plugins desativados, catálogo e atualizações).

### 7.3 Instalação programática de plugins

`CoreResourses.getPluginInstallService()` expõe `PluginInstallService` para
inspecionar, instalar e desinstalar JARs com resultado tipado:

```java
PluginInstallService installer = MeuPlugin.resources().getPluginInstallService();

PluginInspection insp = installer.inspect(Path.of("/caminho/plugin.jar"));
if (!insp.valid()) {
    // insp.errors() / insp.errorCode() / insp.message()
}

PluginInstallResult res = installer.install(Path.of("/caminho/plugin.jar"));
if (!res.success()) {
    // res.errorCode(), res.message()
}

PluginUninstallResult rem = installer.uninstall("meu-plugin");
```

`PluginInstallOptions` permite configurar timeout e se o plugin deve iniciar.
Falhas durante a instalação restauram automaticamente a versão anterior.

---

## 8. Ciclo de vida, threading e memória

### Modelo de ciclo de vida

- **Stateless por padrão**: a UI de um plugin é criada sob demanda (quando a
  tela é aberta ou o painel lateral é mostrado) e descartada ao esconder ou no
  unload. Prefira fábricas que devolvem uma instância nova a cada abertura.
- **Estado por plugin (`PluginScope`)**: use
  `services.scope().session()` para o estado que precisa viver enquanto o
  plugin estiver carregado (caches, use-cases, repositórios). O host fecha e
  limpa a sessão automaticamente no unload; não chame `close()` manualmente.
- **Contribuições simétricas**: tudo que for registrado no host
  (`SettingsService.register`, `ThemeRegistry.register`,
  `EventBus.subscribe`, listeners Swing em componentes compartilhados,
  timers/executores) precisa ser desregistrado no `@OnHide`/`@OnDispose` do
  plugin. `@Observer` é desassinado pelo host no stop/unload.
- **Zero retenção de classloader**: não guarde referências a telas, models,
  controllers ou `PluginServices` em campos `static` do plugin nem a classes do
  plugin em estáticos do host. Após `uninstall` + `System.gc()`, o
  `ClassLoader` do plugin deve ser coletado.

Hooks chamados pela base na **EDT** para telas e painéis:

| Hook | Quando é chamado | O que fazer |
| --- | --- | --- |
| `@OnInit` | Primeira exibição do controller | Criar listeners/recursos usados enquanto a instância viver; recebe `PluginServices` ou `UiHost` quando o parâmetro é compatível. |
| `@OnChange` | Toda exibição (inclusive reabrir/expandir/trocar de aba) | Atualizar UI e recriar recursos temporários. |
| `@OnHide` | Tela/painel deixou de estar visível (navegação, fechar, recolher, trocar painel) | Parar timers/workers, remover listeners/observers, liberar recursos temporários. |
| `@OnDispose` | Descarte definitivo (navegação para outra tela, fechar `OVERLAY`, plugin desativado/removido) | Cancelar `Subscription`, limpar referências estáticas, desconectar recursos e executores. |

Os hooks são **idempotentes**: `@OnHide`/`@OnDispose` chamados duas vezes
seguidas não lançam exceção nem repetem efeito; `stop()`/`dispose()` do plugin
seguem a mesma regra.

Painéis laterais:

- `DOCKED`: sobrevive à navegação entre telas; fechar apenas dispara
  `@OnHide` e mantém o controller para reabrir.
- `OVERLAY`: é descartado ao fechar (`@OnHide` + `@OnDispose`); reabrir cria um
  novo controller.
- No unload/remoção do plugin, ambos são removidos e descartados, e seus
  listeners/contribuições são limpos.

Lista do que o plugin deve liberar em `@OnDispose` (e no que for temporário,
em `@OnHide`):

- assinaturas do `EventBus` (`Subscription.close()`/`unsubscribe()`);
- listeners Swing adicionados a componentes do host ou compartilhados;
- timers, `SwingWorker`s, executores e threads próprias;
- caches/históricos e referências a telas, controllers e `PluginServices`;
- conexões e recursos abertos pelo plugin;
- referências em campos `static` (devem ficar nulas ou não existir).

Regras práticas:

- **UI sempre na EDT.** Trabalho demorado vai para `SwingWorker` ou thread
  própria; aplique o resultado com `SwingUtilities.invokeLater`. O host garante
  que criação/exibição/descarte de telas e painéis aconteça na EDT, mas os
  hooks não devem bloquear a EDT.
- **Não bloqueie a EDT** em ações, fábricas de `ScreenDefinition`/
  `SidePanelDefinition` ou nos hooks de ciclo de vida.
- **Telas e painéis**: as fábricas declaradas em `ScreenDefinition.factory(...)`
  e `SidePanelDefinition.factory(...)` são chamadas sob demanda. Para telas sem
  estado, retorne uma nova instância a cada chamada; para estado duradouro, use
  `PluginScope`, não listas estáticas.
- **Observáveis**: use composição com `ObservableModel<T>` (observers por
  `WeakReference`); remova o observer explicitamente em `@OnHide` quando ele não
  precisar mais existir.
- **Eventos globais**: use o `EventBus` tipado de
  `com.dsg.nexusmod.events` (`subscribe`/`publish`/`Subscription`) e eventos
  como `LoadMenuRequested`, `OpenSettingsRequested`, `MenuToggleRequested`,
  `PluginNotificationChanged` e `CarteiraAlteradaEvent`. Extensões podem
  declarar métodos `@Observer` (um parâmetro, não estáticos); `async = true`
  entrega em thread virtual. O host registra/desassina esses métodos no
  carregamento e no stop/unload do plugin.
- **Ciclo de vida do plugin**: a extensão `@Extension` recebe `@Inject
  PluginServices` (`settings()`, `events()`, `scope()` etc.). Encerre recursos
  em `@OnDispose` da extensão e em `stop()` da classe `Plugin` quando houver
  estado nativo; o host revoga extensões, observers, contribuições e a sessão
  do plugin no unload.
- **Memória**: use limites para buffers/históricos e pagine/carregue dados sob
  demanda em listas grandes.
- **Testes**: a base mantém probes de ciclo de vida/memória (classloader,
  hot reload, listeners, EDT e contribuições) no módulo
  `nexusmod-infrastructure` e na apresentação; plugins devem passar pelos
  mesmos critérios ao instalar/atualizar/remover.
- **Monitoramento**: **Configurações → Sistema** mostra heap, threads e uptime;
  a tela de logs mostra o buffer ao vivo e os arquivos diários.

---

## 9. Testes e qualidade

- Framework: **JUnit 5** já configurado no POM raiz e nos módulos.
- Testes ficam em `src/test/java/...` de cada módulo.
- Testes de UI devem rodar em **headless** (`-Djava.awt.headless=true`).
- Testes de atualização usam `com.sun.net.httpserver.HttpServer` e diretórios
  temporários de `app.home`, sem acesso à internet.

Comandos:

```bash
# suíte completa
mvn test

# módulos base antes de publicar mudanças
mvn -B -pl pf4j-common,osgi,ui-core -am test

# empacotar sem testes
mvn -B -DskipTests package

# um teste específico
mvn -pl osgi -Dtest=PluginInstallerTest test
```

Exemplos de testes já existentes para consultar:

- `osgi/src/test/java/com/dsg/nexusmod/updates/` — catálogo, download,
  validação, backup, instalação transacional, recuperação, manutenção;
- `osgi/src/test/java/com/dsg/nexusmod/osgi/pf4j/` — instalação em lote
  (`Pf4jOSGiAdapterInstallTest`);
- `ui-core/src/test/java/com/dsg/ui/` — painéis laterais, ações de rodapé,
  configurações, aparência e notificações;
- `pf4j-common/src/test/java/com/dsg/nexusmod/` — versão SemVer, `AppInfo` e
  contratos de UI.

Para testar um plugin isoladamente, adicione dependências de teste
(`ui-core` em escopo `test`, se precisar da UI base) e rode
`mvn test` no repositório do plugin.

---

## 10. Publicando plugins e atualização online

O NexusMod consulta um catálogo XML estático no GitHub Pages e, para cada
plugin, lê o `plugin.xml` publicado pelo próprio repositório do plugin. Publicar
uma nova versão **não exige alterar o catálogo central**.

### 10.1 Templates disponíveis

Em [`exemplos/github-plugins/`](../exemplos/github-plugins/README.md):

- `plugin-repo/`: copiar para o repositório de cada plugin. Contém workflow de
  GitHub Actions disparado por tags `v*`, geração do site (`gerar-site.py`) e
  publicação no GitHub Pages.
- `indice-repo/`: copiar para o repositório central do catálogo. Contém
  `plugins.xml`, página estática, workflow de deploy e
  `scripts/atualizar-catalogo.py`.

### 10.2 Publicar um plugin novo

1. Crie um repositório Git para o plugin e copie o conteúdo de
   `exemplos/github-plugins/plugin-repo/` para a raiz, mantendo o projeto
   Maven.
2. Em `src/main/resources/plugin.properties`, configure `plugin.id`,
   `plugin.version`, `plugin.name`, `plugin.description`, `plugin.provider`,
   `plugin.class`, `plugin.homepage`
   (`https://<usuario>.github.io/<repo-do-plugin>/`) e `plugin.minAppVersion`.
3. No GitHub, habilite **Settings → Pages → Build and deployment → Source:
   GitHub Actions**.
4. Crie e envie a tag SemVer (igual a `plugin.version`):

   ```bash
   git tag v1.0.0
   git push origin v1.0.0
   ```

5. O workflow valida a versão contra a tag, compila com Java 25, gera o site
   (`index.html`, `plugin.xml`, `SHA256SUMS.txt`,
   `releases/<id>-<version>.jar`) e publica no GitHub Pages.
6. Registre o plugin no repositório central do catálogo:

   ```bash
   python3 scripts/atualizar-catalogo.py \
     --id meu-plugin \
     --name "Meu Plugin" \
     --description "Exemplo didático" \
     --url https://<usuario>.github.io/<repo-do-plugin>/
   ```

   Faça commit/push em `main` para republicar o catálogo.

Formato do `plugins.xml` central (`schemaVersion="2"`):

```xml
<?xml version="1.0" encoding="UTF-8"?>
<plugins schemaVersion="2">
  <updatedAt>2026-12-15T12:00:00Z</updatedAt>
  <plugin id="meu-plugin">
    <name>Meu Plugin</name>
    <description>Exemplo didático</description>
    <url>https://<usuario>.github.io/<repo-do-plugin>/</url>
  </plugin>
</plugins>
```

O release fica em `<url>plugin.xml` (gerado por `gerar-site.py`):

```xml
<?xml version="1.0" encoding="UTF-8"?>
<plugin id="meu-plugin" homepage="https://<usuario>.github.io/<repo-do-plugin>/">
  <name>Meu Plugin</name>
  <version>1.0.0</version>
  <description>Exemplo didático</description>
  <release version="1.0.0" publishedAt="2026-12-15T12:00:00Z">
    <downloadUrl>https://<usuario>.github.io/<repo-do-plugin>/releases/meu-plugin-1.0.0.jar</downloadUrl>
    <sha256>3f2a8c1d4e5b6a7980c1d2e3f4a5b6c7d8e9f0a1b2c3d4e5f6a7b8c9d0e1f2a3</sha256>
    <sizeBytes>48213</sizeBytes>
    <minAppVersion>0.0.1</minAppVersion>
    <notes>Primeira versão.</notes>
  </release>
</plugin>
```

### 10.3 Publicar uma nova versão

1. Atualize `plugin.version` em `plugin.properties` e faça merge.
2. Crie e envie a nova tag (`v1.2.1`, por exemplo).
3. O Pages do plugin passa a servir o novo JAR e o novo `plugin.xml`.
4. Nenhuma mudança é necessária no catálogo central.

Regras de publicação:

- Cada versão é imutável: não sobrescreva o JAR da mesma versão.
- Use SemVer (`MAJOR.MINOR.PATCH`); a comparação é SemVer (pré-release menor que
  final; build metadata ignorado).
- O `sha256` publicado deve ser exatamente o do JAR servido.
- Use HTTPS; os hosts aceitos pelo app estão na allowlist
  (`*.github.io`, `github.com`, `objects.githubusercontent.com`,
  `raw.githubusercontent.com` e o domínio do catálogo padrão).
- O deploy no Pages pode levar alguns minutos para propagar; o app usa `ETag`
  para revalidar o catálogo.

### 10.4 Testar a geração do site localmente

```bash
mvn -B -DskipTests package
cd exemplos/github-plugins/plugin-repo   # após copiar o script para o plugin
python3 scripts/gerar-site.py --jar target/meu-plugin-1.0.0.jar --output site
```

Confira `site/plugin.xml`, `site/SHA256SUMS.txt` e `site/index.html`.

### 10.5 Como o app usa o catálogo

Em **Configurações → Plugins**:

- **URL do catálogo**: configurável, com **Salvar URL** e **Restaurar padrão**.
  Padrão: `https://6271798ma.com.br/plugins.xml`. Precedência:
  `-Dplugins.catalog.url` > configuração persistida > valor padrão.
- **Verificar atualizações**: manual; também roda automaticamente ~2 s após o
  boot e a cada `plugins.update.intervalHours` (padrão 24 h), conforme
  `plugins.update.autoCheck`.
- **Plugins instalados**: ativar/desativar, remover, ver origem, **Atualizar**
  (com progresso e confirmação), **Voltar para X** (rollback pelos backups
  locais), badge `Nova versão X disponível`.
- **Plugins disponíveis no catálogo**: instalar plugins ainda não instalados,
  incluindo dependências obrigatórias ausentes.
- **Backups**: últimas `plugins.backup.keep` versões por plugin (padrão 3,
  mínimo 1, máximo 20) em `plugin-backups/<id>/<versao>/`.

Validações feitas antes de tocar no plugin instalado: HTTPS + allowlist, parser
XML sem DOCTYPE/entidades externas, XML ≤ 256 KB, JAR ≤ 50 MB, SHA-256, tamanho,
`plugin.id`/`plugin.version` internos e existência de `plugin.class`. Em caso de
falha, a versão anterior é restaurada automaticamente; em caso de queda do
processo, `PluginUpdateRecovery` conclui ou restaura a transação no próximo
boot.

---

## 11. Checklist de contribuição

Antes de abrir um PR:

- [ ] Leu o [Documento de arquitetura](arquitetura.md) e preservou os contratos
      públicos de `pf4j-common`.
- [ ] Mudanças na base são aditivas (métodos `default`, overloads) para não
      quebrar plugins publicados.
- [ ] Nenhuma operação de rede/disco pesada na EDT; UI atualizada com
      `SwingUtilities.invokeLater`.
- [ ] Recursos de plugin/tela liberados em `OnHide`/`stop()`/`dispose()`; sem
      referências estáticas ao host.
- [ ] Operações de risco (instalar/atualizar/remover) retornam resultado tipado
      e não deixam o plugin parcialmente instalado.
- [ ] Testes focados adicionados/atualizados e passando:
      `mvn -B -pl pf4j-common,osgi,ui-core -am test`.
- [ ] Build limpo: `mvn -B -DskipTests package`.
- [ ] Documentação atualizada quando o comportamento público mudar.

---

## 12. Solução de problemas

| Sintoma | Causa provável | Solução |
| --- | --- | --- |
| Janela abre vazia, sem menu | Diretório de trabalho errado | Rode com `cwd` em `dist/` ou `-Dapp.home=...` |
| `Could not find or load main class` | Módulos não compilados | Rode `mvn clean install` |
| `Could not transfer ... dpf-m2` | Mirror Maven indisponível | Use um `settings.xml` com Maven Central |
| Plugin copiado não aparece | JAR inválido/descritor incorreto ou plugin desativado | Verifique `plugin.properties`, logs em `logs/` e configurações; o watcher lê `plugins/` a cada 2 s |
| Plugin aparece desativado | Marcado em `system/plugins.disabled` | Ative pela tela **Configurações → Plugins** |
| Tela abre mas o item de menu não aparece | Item não registrado/remoção de plugin anterior | Confira `@Extension` e o processador de anotações PF4J; recarregue o plugin |
| `HeadlessException` | Sem display gráfico | Execute em sessão com GUI |
| Erro de classe no debug do VS Code | Classpath não resolvido | Compile antes (`mvn install`) e use `projectName: osgi` |
| Plugin antigo continua após atualizar JAR | Cache/classloader ou estado desativado | Verifique logs e o estado do plugin; aguarde o watcher ou reinstale por **Configurações → Plugins** |
| Build do plugin não encontra `pf4j-common` | Artefato não está no repositório local | Na raiz do NexusMod: `mvn -pl pf4j-common install -DskipTests` |

Para aprofundar, consulte o [Documento de arquitetura](arquitetura.md) e os
templates em [`exemplos/github-plugins/`](../exemplos/github-plugins/README.md).
