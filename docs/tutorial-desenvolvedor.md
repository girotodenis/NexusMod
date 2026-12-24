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
`nexusmod-bootstrap`). Plugins devem depender somente de `nexusmod-api` 1.0.0.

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
mvn -pl nexusmod-infrastructure -Dtest=PluginInstallerTest test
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
java -jar target/NexusMod-app/bin/nexusmod-bootstrap-0.0.1.jar

# ou forçando a localização de plugins/banco
java -Dapp.home=/caminho/para/dist/target/NexusMod-app \
     --enable-native-access=ALL-UNNAMED \
     -jar /caminho/para/dist/target/NexusMod-app/bin/nexusmod-bootstrap-0.0.1.jar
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
   `"cwd": "${workspaceFolder}/dist"` e `projectName: nexusmod-bootstrap`.

Se `java.configuration.runtimes` em `.vscode/settings.json` apontar para um
caminho que não existe na sua máquina, ajuste o caminho do JDK 25.

Tasks disponíveis (**Terminal → Run Task**):

- **Build NexusMod**: `mvn clean install -DskipTests`;
- **Run NexusMod**: executa `./executar.sh` em `dist/` após o build.

### 3.3 O que é criado em `dist/target/NexusMod-app/`

```text
dist/target/NexusMod-app/
├── bin/nexusmod-bootstrap-0.0.1.jar  # JAR principal (classe Main)
├── lib/*.jar                         # módulos nexusmod-* e dependências (PF4J, FlatLaf, SQLite, logback...)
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

### 3.4 Empacotar como AppImage (Linux)

O AppImage é montado por [`dist/pack-appimage.sh`](../dist/pack-appimage.sh),
que executa o build Maven, gera um runtime Java mínimo com `jlink`, copia o
conteúdo de `dist/target/NexusMod-app` (`bin/`, `lib/` e `plugins/`) e chama o
`appimagetool` (baixado automaticamente se não estiver no `PATH` ou em
`APPIMAGETOOL`):

```bash
./dist/pack-appimage.sh
# saída: dist/target/appimage/NexusMod-<versao>-<arch>.AppImage
```

O template fica em [`dist/appimage/`](../dist/appimage): `AppRun` (launcher),
`nexusmod.desktop` e o ícone `nexusmod.png` (copiado de
`nexusmod-presentation/src/main/resources/icons/nexusmod-logo.png`). Requisitos
do build: JDK 25+, Maven e `curl`.

Como o AppImage é somente-leitura, o `AppRun` cria e usa um diretório de dados
gravável:

- padrão: `${XDG_DATA_HOME:-$HOME/.local/share}/nexusmod` (subpastas `db/`,
  `logs/`, `plugins/`, `staging/`, `plugin-cache/` e `plugin-backups/`);
- sobrescrito por `NEXUSMOD_HOME` (útil para apontar para um `NexusMod-app`
  existente e preservar banco/plugins);
- na primeira execução, os JARs de `plugins/` empacotados são copiados para
  `<data-home>/plugins/` (marcador `.seeded`); depois o diretório do usuário é
  a fonte da verdade;
- `NEXUSMOD_JAVA_OPTS` permite passar opções extras à JVM.

Em sistemas sem FUSE 2, rode com `APPIMAGE_EXTRACT_AND_RUN=1` ou
`./NexusMod-*.AppImage --appimage-extract-and-run`.

### 3.5 Empacotar como executável do Windows (SFX)

O equivalente ao AppImage no Windows é um `.exe` único autocontido, montado
por [`dist/pack-windows.sh`](../dist/pack-windows.sh) (cross-build do Linux)
ou por [`dist/pack-windows.ps1`](../dist/pack-windows.ps1) (executado no
Windows). Ambos executam o build Maven, geram o runtime Java mínimo do Windows
com `jlink`, copiam `bin/`, `lib/`, `plugins/` e
[`dist/windows/NexusMod.cmd`](../dist/windows/NexusMod.cmd), compactam em 7z e
prefixam o stub SFX `7zsd.sfx` com a configuração de extração/execução:

```bash
./dist/pack-windows.sh
# saída: dist/target/windows/NexusMod-<versao>-x64.exe
```

```powershell
.\dist\pack-windows.ps1
```

Requisitos: JDK 25+, Maven e `7z`/`7zz`/`7za`/`7zr` no `PATH`. O cross-build do
Linux baixa o zip do JDK 25 do Windows para obter os `jmods` (aceite
`WINDOWS_JDK_JMODS=/caminho/jdk/jmods` para evitar o download) e o módulo SFX
`7zsd.sfx` (aceite `SFX_MODULE=/caminho/7zsd.sfx`); os dois ficam em cache em
`dist/target/windows/cache/`. No Windows o script usa o JDK do `JAVA_HOME` e
baixa o `7zr.exe` caso não encontre o 7-Zip instalado.

O `.exe` extrai o aplicativo em `%LOCALAPPDATA%\NexusMod\app` e o launcher
(`NexusMod.cmd`, análogo ao `AppRun`) cria e usa o diretório de dados
`%LOCALAPPDATA%\NexusMod`:

- subpastas `db/`, `logs/`, `plugins/`, `staging/`, `plugin-cache/` e
  `plugin-backups/`;
- sobrescrito por `NEXUSMOD_HOME`;
- na primeira execução, os JARs de `plugins/` empacotados são copiados para
  `<data-home>\plugins\` (marcador `.seeded`);
- `NEXUSMOD_JAVA_OPTS` permite passar opções extras à JVM;
- o `.exe` não é assinado, então o SmartScreen pode pedir confirmação no
  primeiro uso.

---

## 4. Estrutura do projeto

| Módulo | O que contém | Quando alterar |
| --- | --- | --- |
| `nexusmod-domain/` | Entidades e regras puras (`PluginState`, `PluginVersion`, `PluginRelease`). Sem UI, banco ou framework. | Ao mexer em regras de domínio/SemVer. |
| `nexusmod-api/` | SPI puro de plugins: extensões descritivas (`ScreenDefinition`, `SidePanelDefinition`, `FooterActionDefinition`), `@Inject`/`@Service`/`@Provides`, `PluginServices`, eventos tipados, `UnitOfWork` e ports. Sem Swing/JDBC. | Ao criar/ajustar contratos públicos de plugins. |
| `nexusmod-application/` | Use-cases e ports da aplicação (`PluginManagementUseCase`) e `ApplicationComposer` (DI leve). | Ao adicionar use-cases ou wiring por annotations. |
| `nexusmod-infrastructure/` | Adaptador PF4J (`Pf4jOSGiAdapter`, `Pf4jLifecycleAdapter`, `PluginInstallCoordinator`), `PluginLoader`, banco SQLite (`SessionFactory`, `DatabaseSession`), `SqliteSettingsService`, temas e todo o subsistema de atualização online. | Ao mexer no runtime, banco, carregamento de plugins ou updates. |
| `nexusmod-presentation/` | Janela Swing, `AppController`, `HostEventBus`, `LifecycleDispatcher`, menu lateral, `SidePanelWorkspace`, rodapé, configurações globais, temas, logs, notificações. | Ao mexer na shell ou nas telas da própria base. |
| `nexusmod-bootstrap/` | `Main`, `HostBootstrap` (composition root) e factories (`PluginLoaderFactory`, `UpdateServiceFactory`, `UiHooksFactory`, `StartupRecovery`). | Ao ajustar a montagem/inicialização da aplicação. |
| `dist/` | `pom.xml`, assembly e `executar.sh` que montam a pasta executável. | Ao mudar empacotamento ou layout de execução. |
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
   `nexusmod-api`;
4. dependência de `com.dsg.nexusmod:nexusmod-api` (escopo `compile`) e, quando
   necessário, das bibliotecas fornecidas pelo host (`slf4j-api`, `flatlaf`,
   `flatlaf-extras`) em escopo `provided`.

### 5.1 `pom.xml` do plugin

Crie um projeto Maven separado (ex.: `meu-plugin/`). Antes, garanta que
`nexusmod-api` (e seu módulo de domínio) está no repositório local:

```bash
# na raiz do NexusMod
mvn -pl nexusmod-api -am install -DskipTests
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
    <nexusmod.api.version>1.0.0</nexusmod.api.version>
  </properties>

  <dependencies>
    <dependency>
      <groupId>com.dsg.nexusmod</groupId>
      <artifactId>nexusmod-api</artifactId>
      <version>${nexusmod.api.version}</version>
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

### 5.3 Classe principal e `PluginServices`

Crie a classe que estende `org.pf4j.Plugin` (ciclo de vida nativo do PF4J) e
declare as extensões `@Extension`. O host injeta `PluginServices` nos campos
`@Inject` e executa `@OnInit` ao carregar a extensão e `@OnDispose` ao
descarregá-la:

```java
package com.exemplo.nexusmod.meu;

import org.pf4j.Plugin;
import org.pf4j.PluginWrapper;

public class MeuPlugin extends Plugin {

    public MeuPlugin(PluginWrapper wrapper) {
        super(wrapper);
    }

    @Override
    public void start() {
        // opcional: recursos nativos do plugin
    }

    @Override
    public void stop() {
        // opcional: parar recursos nativos em desativação/remoção/atualização
    }
}
```

`@Inject PluginServices` expõe (todos não nulos):

- `pluginSettings()` — `PluginSettingsRepository` (configurações no namespace do plugin);
- `appSettings()` — `AppSettingsRepository` (chaves globais no namespace `system`);
- `unitOfWork()` — `UnitOfWork` para SQL transacional sem expor `java.sql.*`;
- `settings()` — `SettingsService` chave/valor;
- `install()` — `PluginInstallService` (`inspect`/`install`/`uninstall`);
- `environment()` — `HostEnvironment` (`appHome`, `pluginsDir`, `stagingDir`);
- `events()` — `EventBus` tipado;
- `updates()` — `PluginUpdateService`;
- `scope()` — `PluginScope` (`session()` para estado que vive enquanto o plugin
  estiver carregado; o host fecha no unload);
- `telemetry()` — `TelemetryPort` para produzir auditoria e métricas próprias
  (`audit`, `counter`, `gauge`, `timer`) com `pluginId`, sessão, correlação,
  namespace e quota atribuídos pelo host (no-op quando não há hub).

### 5.4 Tela central com `ScreenProvider` + controller

```java
package com.exemplo.nexusmod.meu;

import java.util.List;
import javax.swing.JLabel;
import javax.swing.JPanel;
import org.pf4j.Extension;

import com.dsg.nexusmod.controller.ControllerContent;
import com.dsg.nexusmod.controller.UiHost;
import com.dsg.nexusmod.di.Inject;
import com.dsg.nexusmod.osgi.PluginServices;
import com.dsg.nexusmod.ui.ScreenDefinition;
import com.dsg.nexusmod.ui.ScreenProvider;
import com.dsg.nexusmod.ui.lifecycle.OnChange;
import com.dsg.nexusmod.ui.lifecycle.OnDispose;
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
    public void onInit(UiHost host) {
        // primeira exibição: criar listeners/recursos usados enquanto a instância viver
    }

    @OnChange
    public void onChange(UiHost host) {
        // toda exibição: atualizar dados/UI
    }

    @OnHide
    public void onHide() {
        // tela saiu de vista: parar timers, workers e remover listeners
    }

    @OnDispose
    public void onDispose() {
        // descarte definitivo: cancelar subscriptions e liberar recursos
    }

    @Extension
    public static class MinhaTelaProvider implements ScreenProvider {

        @Inject
        private PluginServices services;

        @OnInit
        void onInit() {
            // inicializa use-cases/repositórios do plugin
        }

        @OnDispose
        void onDispose() {
            // libera recursos; o PluginScope é fechado pelo host no unload
        }

        @Override
        public List<ScreenDefinition> screens() {
            return List.of(ScreenDefinition.builder()
                    .id("meu-plugin.tela")
                    .title("Minha Tela")
                    .group("Meu Plugin")
                    .order(10)
                    .iconDescription("FileChooser.detailsViewIcon")
                    .factory(() -> new MinhaTelaController())
                    .build());
        }
    }
}
```

> Os hooks de ciclo de vida usam as anotações
> `@OnInit`/`@OnChange`/`@OnHide`/`@OnDispose` (pacote
> `com.dsg.nexusmod.ui.lifecycle`). Em controllers/painéis, um parâmetro
> compatível recebe `UiHost`; em extensões, `@OnInit`/`@OnDispose` recebem
> `PluginServices` via `ApplicationComposer`. Métodos sem parâmetro também são
> aceitos.

- `ScreenDefinition.factory()` é chamada sob demanda ao abrir a tela e pode
  devolver um `ControllerContent`, um `JComponent`/`Component` ou outro objeto
  (o host adapta via `UiAdapters.view`). A instância é descartada ao navegar
  para outra tela (`@OnHide` + `@OnDispose` + `disposer`); reabrir cria uma nova.
- Para telas sem estado, retorne uma instância nova a cada chamada. Para estado
  duradouro, use `services.scope().session()` (`PluginScope`), não campos
  estáticos.
- Passe dependências por construtor para o controller (o host não injeta campos
  em controllers criados pelo plugin).

### 5.5 Compilar, instalar e testar

```bash
# no projeto do plugin
mvn clean package
```

Copie o JAR gerado para `dist/target/NexusMod-app/plugins/` (ou instale por
**Configurações → Plugins**). Em até ~2 segundos o plugin deve carregar e o item
**Meu Plugin → Minha Tela** deve aparecer no menu lateral.

---

## 6. Pontos de extensão de UI

### 6.1 Escolha o tipo certo

| Necessidade | Ponto de extensão | Comportamento |
| --- | --- | --- |
| Tela principal (formulário, tabela, conteúdo próprio) | `ScreenProvider` + `ScreenDefinition` | Ocupa a área central; menu, cabeçalho e rodapé continuam visíveis. A tela é criada sob demanda e descartada ao navegar para outra. |
| Ferramenta auxiliar que acompanha a tela atual | `SidePanelProvider` + `SidePanelDefinition` | Painel à direita, fixo (`DOCKED`) ou flutuante (`OVERLAY`). Não substitui a tela central. |
| Atalho global no rodapé | `FooterActionProvider` + `FooterActionDefinition` | Ícone à esquerda de Configurações globais; ação direta ou menu. |
| Seção nas Configurações globais | `SettingsContributor` + `SettingsField` | Seção extra em **Configurações**, com campos texto/booleano renderizados pelo host. |
| Look & Feel adicional | `ThemeContributor` | Tema exibido em **Aparência** (classe informada por nome). |
| Carregamento prévio na inicialização | `StartupPreloadProvider` + `StartupPreloadTask` | Tarefa executada durante a splash screen, antes de exibir a janela principal; reporta progresso via `StartupProgress`. |

### 6.2 Painel lateral (`SidePanelProvider`)

```java
package com.exemplo.nexusmod.meu;

import java.util.List;
import org.pf4j.Extension;

import com.dsg.nexusmod.ui.SidePanelDefinition;
import com.dsg.nexusmod.ui.SidePanelMode;
import com.dsg.nexusmod.ui.SidePanelProvider;

@Extension
public class MeuPainelDocked implements SidePanelProvider {

    @Override
    public List<SidePanelDefinition> sidePanels() {
        return List.of(SidePanelDefinition.builder()
                .id("meu-plugin.painel") // único, prefixado
                .title("Meu painel")
                .iconDescription("FileChooser.detailsViewIcon")
                .mode(SidePanelMode.DOCKED)
                .preferredWidth(380)
                .minWidth(280)
                .maxWidth(0) // 0 = limite seguro de 50% da janela
                .collapsible(true)
                .startCollapsed(false)
                .order(10)
                .factory(() -> new MinhaTelaController())
                .build());
    }
}
```

Como escolher o modo:

- **`DOCKED` (padrão)**: o painel entra em um `JSplitPane` ao lado do conteúdo
  central, que é reduzido; a divisória é arrastável e a largura é persistida.
  Vários painéis `DOCKED` convivem como abas ordenadas por `order()`. Ao fechar,
  o controller recebe `@OnHide` e continua disponível para reabrir.
- **`OVERLAY`**: o painel é desenhado por cima do conteúdo, ancorado à direita
  (estilo drawer), sem redimensionar a tela central; apenas um painel fica
  ativo por vez. Ao fechar, recebe `@OnHide` + `@OnDispose` + `disposer` e é
  descartado; reabrir cria novo controller.

Colapso e persistência:

- `collapsible(true)` mostra **Recolher painel** e permite recolher para uma
  faixa na borda direita; controllers recebem `UiHost` (`SidePanelHost`) e
  podem chamar `openSidePanel(id)`, `closeSidePanel()`, `toggleSidePanel(id)`,
  `collapseSidePanel()`, `expandSidePanel()`, `isSidePanelOpen()`,
  `isSidePanelCollapsed()` e `refreshFooterActions()`.
- A base persiste no namespace `system`: `sidePanel.<id>.open`,
  `sidePanel.<id>.collapsed`, `sidePanel.<id>.width` e `sidePanel.active`.
- Re-registrar o mesmo `id` substitui o painel anterior; ao remover o plugin,
  `removeSidePanelsByPlugin` fecha, descarta e limpa os painéis.

### 6.3 Ação no rodapé (`FooterActionProvider`)

Ação direta (quando `items()` está vazio):

```java
@Extension
public class MeuBotaoRodape implements FooterActionProvider {
    @Override
    public List<FooterActionDefinition> footerActions() {
        return List.of(FooterActionDefinition.builder()
                .id("meu-plugin.botao")
                .tooltip("Abrir meu painel")
                .iconDescription("FileChooser.detailsViewIcon")
                .order(10)
                .onAction(host -> host.toggleSidePanel("meu-plugin.painel"))
                .active(() -> MeuEstado.painelVisivel())
                .build());
    }
}
```

Menu (quando `items()` retorna itens, recalculados a cada abertura):

```java
@Extension
public class MeuMenuRodape implements FooterActionProvider {
    @Override
    public List<FooterActionDefinition> footerActions() {
        return List.of(FooterActionDefinition.builder()
                .id("meu-plugin.menu")
                .tooltip("Ações do meu plugin")
                .iconDescription("FileChooser.detailsViewIcon")
                .items(() -> {
                    boolean aberto = MeuEstado.painelVisivel();
                    return List.of(
                            new FooterActionDefinition.Item(
                                    aberto ? "Fechar painel" : "Abrir painel",
                                    host -> {
                                        if (aberto) {
                                            host.closeSidePanel();
                                        } else {
                                            host.openSidePanel("meu-plugin.painel");
                                        }
                                    }),
                            new FooterActionDefinition.Item("Recolher painel", null, aberto,
                                    host -> host.collapseSidePanel()),
                            FooterActionDefinition.Item.separator(),
                            new FooterActionDefinition.Item("Configurações globais",
                                    host -> MeuEventos.publicar(new OpenSettingsRequested())));
                })
                .active(() -> MeuEstado.painelVisivel())
                .build());
    }
}
```

- `active()` controla o realce do ícone. Quando o estado mudar (inclusive por
  ação assíncrona), chame `host.refreshFooterActions()`.
- O ícone é descrito por `iconDescription` (chave `UIManager`/nome de recurso)
  e resolvido pelo host; ícones são normalizados para 16 px.

### 6.4 Configurações e temas contribuídos

```java
@Extension
public class MeuSettingsContributor implements SettingsContributor {
    @Override public String id() { return "meu-plugin"; }
    @Override public String title() { return "Meu Plugin"; }

    @Override
    public List<SettingsField> fields() {
        return List.of(
                SettingsField.bool("recurso.x", "Ativar recurso X", false),
                SettingsField.text("mensagem", "Mensagem", "Olá!"));
    }
}

@Extension
public class MeuTemaContributor implements ThemeContributor {
    @Override public String id() { return "meu-tema"; }
    @Override public String name() { return "Meu Tema"; }

    @Override
    public String lookAndFeelClassName() {
        return "com.formdev.flatlaf.themes.FlatMacLightLaf";
    }
}
```

- Seções fixas das Configurações: **Plugins** e **Aparência**;
  as contribuições de plugins aparecem após elas.
- O host renderiza `fields()` (`TEXT`/`BOOLEAN`) e persiste os valores no
  namespace igual a `id()` do contribuidor via `SettingsService`. O plugin pode
  ler esses valores por `services.settings().get("meu-plugin", "recurso.x", "false")`.
- `ThemeContributor.lookAndFeelClassName()` deve apontar para uma classe
  `LookAndFeel` com construtor público sem argumentos (o host carrega pelo
  classloader do plugin).

### 6.4.1 Telemetria: consumir e produzir

**Consumir sinais do host** — implemente `TelemetryExporterProvider` (PF4J
`ExtensionPoint`) com uma classe `@Extension`. O host registra o exportador no
load e o remove com `flush()`/`close()` no unload/hot reload; `subscription()`
é lida no registro.

```java
@Extension
public class MeuExportadorProvider implements TelemetryExporterProvider {
    private final MeuExportador exporter = new MeuExportador();

    @Override
    public TelemetryExporter exporter() {
        return exporter;
    }
}

final class MeuExportador implements TelemetryExporter {
    @Override
    public TelemetrySubscription subscription() {
        return new TelemetrySubscription(
                Set.of(TelemetryKind.AUDIT, TelemetryKind.METRICS),
                Set.of("PLUGIN", "SETTINGS"), null, Severity.INFO, 100, 500);
    }

    @Override
    public void onAudit(List<AuditRecord> batch) {
        // não bloqueie: grave/exporte em buffer próprio ou thread de fundo
    }

    @Override
    public void onMetrics(MetricsSnapshot snapshot) {
        // snapshot contém JVM, processo, plugins, counters, timers e gauges
    }

    @Override public void flush() { }
    @Override public void close() { }
}
```

**Produzir a partir do plugin** — use `services.telemetry()`:

```java
TelemetryPort telemetry = services.telemetry();
telemetry.counter("operacoes", Map.of("operation", "sync")).increment();
Timer timer = telemetry.timer("sync.duration");
timer.record(() -> executarSync());
Gauge gauge = telemetry.gauge("fila.pendentes", () -> fila.size());
telemetry.audit(AuditRecord.of(System.currentTimeMillis(), "plugin", services.scope().session().pluginId(),
        "MEU_PLUGIN", "SYNC", Outcome.SUCCESS, Severity.INFO, "sincronização concluída"));
```

**Produção declarativa com anotações** — declare uma interface para o serviço,
anote os métodos da implementação e envolva o objeto com
`services.telemetry().envolver(...)`:

```java
public interface InvestimentoOperacoes {
    Investimento salvar(Investimento investimento);
}

public class InvestimentoService implements InvestimentoOperacoes {
    @Override
    @Telemetria(value = "investimento", operacao = "salvar") // ou @Telemetria("investimento")
    @Auditoria(value = "salvarInvestimento", categoria = "MEU_PLUGIN")
    public Investimento salvar(@AuditoriaInput Investimento investimento) {
        /* ... */
    }
}

InvestimentoOperacoes servico = services.telemetry().envolver(
        InvestimentoOperacoes.class,
        new InvestimentoService(/* deps */),
        "MEU_PLUGIN"); // categoria padrão quando @Auditoria não informa
```

- `@Telemetria` mede `<recurso>.operacao` e conta sucesso/falha em
  `<recurso>.operacoes` (operação padrão = nome do método).
- `@Auditoria` registra `Outcome`/`Severity` de sucesso e falha
  configuráveis, inclui parâmetros `@AuditoriaInput` e o valor de retorno em
  `metadata.resultado`, e usa o `id` do resultado como alvo do registro.
- No Maven do plugin, habilite `<parameters>true</parameters>` no
  `maven-compiler-plugin` para que os nomes dos parâmetros `@AuditoriaInput` sem
  chave explícita sejam preservados em runtime.

- Nomes de métricas são normalizados para `plugin.<pluginId>.<nome>`; tentar
  usar namespace de outro plugin resulta em no-op. Tags aceitam chaves com
  prefixos `plugin.`, `operation.`, `source.`, `error.`, `result.`, `host.`,
  `telemetry.` ou chaves simples como `operation`/`result`/`status`.
- Nenhum método de `TelemetryPort` lança exceção: quota excedida, tags
  inválidas e payloads grandes são descartados/limitados e contabilizados no
  hub.
- Chaves de configuração (namespace `system`): `telemetry.enabled`,
  `telemetry.metrics.intervalSeconds`, `telemetry.metrics.sources`,
  `telemetry.audit.categories`, `telemetry.exporters.enabled`,
  `telemetry.queue.maxRecords`, `telemetry.message.maxLength`,
  `telemetry.metadata.maxBytes`, `telemetry.plugin.eventsPerSecond` e
  `telemetry.closeTimeoutMillis`. A seção **Telemetria** das configurações
  expõe `enabled`, intervalo e exportadores habilitados.
- **Persistência/exportação são responsabilidade do plugin consumidor**; o
  núcleo não grava auditoria/métricas em SQLite nem envia para rede.
- O status do hub aparece no painel de observabilidade (exportadores ativos,
  publicados, descartados, falhas e quarentena).

### 6.5 `UiHost`, eventos e notificações

- Controllers/painéis não conhecem a implementação Swing do host: recebem
  `UiHost` nos hooks (`@OnInit(UiHost)`, `@OnChange(UiHost)`, etc.) ou por
  construtor. `UiHost` agrega `MenuHost` (`addMenuItem`, `showContent`,
  `removeMenu`), `SidePanelHost` e `NotificationService`.
- Eventos globais usam `EventBus` tipado (`services.events().publish(evento)` e
  `events.subscribe(tipo, listener)`). Extensões podem declarar métodos
  `@Observer` (um parâmetro, não estáticos); `async = true` entrega em thread
  virtual.
- Eventos úteis: `LoadMenuRequested`, `OpenSettingsRequested`,
  `MenuToggleRequested`, `MenuItemBadgeChanged`, `MenuItemVisibilityChanged`,
  `PluginNotificationChanged` e `PluginUnloaded`.
- Progresso e notificações: `host.addNotification(mensagem, TaskNotificationType)`
  e `services.events().publish(new Progress(percentual, "mensagem"))` (o host
  atualiza a barra de progresso do rodapé).

---

## 7. Banco de dados e configurações

> Nos exemplos desta seção, `services` é o campo `@Inject PluginServices` da
> extensão.

### 7.1 SQLite via `UnitOfWork`

O banco fica em `${app.home}/db/app.db`. Plugins acessam o SQLite por
`UnitOfWork` (sem `java.sql.*`); `queryRows` fecha o `ResultSet`
automaticamente e mapeia cada linha com `RowMapper`/`RowReader`:

```java
UnitOfWork uow = services.unitOfWork();

uow.update(
    "CREATE TABLE IF NOT EXISTS meu_item (id INTEGER PRIMARY KEY, nome TEXT NOT NULL)");
uow.update("INSERT INTO meu_item (nome) VALUES (?)", "Exemplo");

List<String> nomes = uow.queryRows(
    "SELECT nome FROM meu_item ORDER BY nome",
    row -> row.string("nome"));

Long total = uow.queryRows("SELECT COUNT(*) AS total FROM meu_item",
    row -> row.longValue("total")).get(0);
```

Transações (sem exceções checadas; falhas lançam `DataAccessException`):

```java
try {
    uow.begin();
    uow.update("UPDATE meu_item SET nome = ? WHERE id = ?", "Novo", 1L);
    uow.commit();
} catch (RuntimeException e) {
    uow.rollback();
    throw e;
}
```

### 7.2 Configurações

```java
// Configurações privadas do plugin (namespace = plugin.id)
PluginSettingsRepository mine = services.pluginSettings();
String valor = mine.get("meu-plugin", "chave", "padrao");
mine.set("meu-plugin", "chave", "novo valor");
Map<String, String> todas = mine.getAll("meu-plugin");

// Chaves globais da base (namespace system)
AppSettingsRepository app = services.appSettings();
String tema = app.get("theme", "flat-darcula");
app.set("minha.chave", "valor");

// API genérica por namespace
SettingsService settings = services.settings();
String outro = settings.get("meu-plugin", "chave", "padrao");
```

A tabela `app_settings(plugin_id, key, value)` é criada automaticamente. O
namespace `system` é reservado à aplicação (aparência, painéis laterais,
plugins desativados, catálogo e atualizações).

### 7.3 Instalação programática de plugins

`services.install()` expõe `PluginInstallService` para inspecionar, instalar e
desinstalar JARs com resultado tipado:

```java
PluginInstallService installer = services.install();

PluginInspection insp = installer.inspect(Path.of("/caminho/plugin.jar"));
if (!insp.isValid()) {
    // insp.issues() -> List<Issue> com code/message
}

PluginInstallResult res = installer.install(Path.of("/caminho/plugin.jar"),
        PluginInstallOptions.defaults().withStart(false));
if (!res.success()) {
    // res.errorCode(), res.message(), res.rollbackAttempted(), res.rollbackSucceeded()
}

PluginUninstallResult rem = installer.uninstall("meu-plugin");
```

`PluginInstallOptions` permite configurar `start`, `timeout`,
`replaceExisting` e `rollbackOnFailure`. Falhas durante a instalação restauram
automaticamente a versão anterior quando `rollbackOnFailure` está ativo.

---

## 8. Ciclo de vida, threading e memória

### Modelo de ciclo de vida

- **Stateless por padrão**: a UI de um plugin é criada sob demanda (quando a
  tela é aberta ou o painel lateral é mostrado) e descartada ao navegar para
  outra tela, ao fechar um painel `OVERLAY` ou no unload. Painéis `DOCKED`
  apenas recebem `@OnHide` ao fechar e mantêm o controller para reabrir.
  Prefira fábricas que devolvem uma instância nova a cada abertura.
- **Estado por plugin (`PluginScope`)**: use
  `services.scope().session()` para o estado que precisa viver enquanto o
  plugin estiver carregado (caches, use-cases, repositórios). O host fecha e
  limpa a sessão automaticamente no unload; não chame `close()` manualmente.
- **Contribuições simétricas**: o host remove automaticamente contribuições
  declaradas em extensões (`ScreenProvider`, `SidePanelProvider`,
  `FooterActionProvider`, `SettingsContributor`, `ThemeContributor`) e
  desassina `@Observer` no stop/unload. O plugin deve liberar o que registrou
  diretamente: assinaturas de `EventBus`, listeners Swing em componentes
  compartilhados, timers/executores e outros recursos em `@OnHide`/`@OnDispose`
  ou `stop()`.
- **Zero retenção de classloader**: não guarde referências a telas, models,
  controllers ou `PluginServices` em campos `static` do plugin nem a classes do
  plugin em estáticos do host. Após `uninstall` + `System.gc()`, o
  `ClassLoader` do plugin deve ser coletado.

Hooks de telas e painéis são chamados pela base na **EDT** (despachados pelo
`LifecycleDispatcher`); hooks de extensões (`@OnInit`/`@OnDispose`) são
despachados pelo `ApplicationComposer` no carregamento/descarga:

| Hook | Quando é chamado | O que fazer |
| --- | --- | --- |
| `@OnInit` | Primeira exibição do controller ou carregamento da extensão | Criar listeners/recursos usados enquanto a instância viver; recebe `UiHost` (controller/painel) ou `PluginServices` (extensão) quando o parâmetro é compatível. |
| `@OnChange` | Toda exibição do controller/painel (inclusive reabrir, expandir ou trocar de aba) | Atualizar UI e recriar recursos temporários. |
| `@OnHide` | Tela/painel deixou de estar visível (navegação, fechar, recolher, trocar painel) | Parar timers/workers, remover listeners/observers, liberar recursos temporários. |
| `@OnDispose` | Descarte definitivo (navegação para outra tela, fechar `OVERLAY`, plugin desativado/removido no caso de extensões) | Cancelar `Subscription`, limpar referências estáticas, desconectar recursos e executores. |

Os hooks são **idempotentes**: `@OnHide`/`@OnDispose` chamados duas vezes
seguidas não lançam exceção nem repetem efeito; os descartes de extensões e do
plugin (stop/unload) seguem a mesma regra.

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
- streams, sockets, arquivos e outros recursos próprios abertos pelo plugin;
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
- **Monitoramento**: o painel lateral flutuante de observabilidade (ícone de
  ferramentas no rodapé) mostra heap, threads e uptime; a tela de logs mostra o
  buffer ao vivo e os arquivos diários.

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
mvn -B -pl nexusmod-domain,nexusmod-api,nexusmod-application,nexusmod-infrastructure,nexusmod-presentation -am test

# empacotar sem testes
mvn -B -DskipTests package

# um teste específico
mvn -pl nexusmod-infrastructure -Dtest=PluginInstallerTest test
```

Exemplos de testes já existentes para consultar:

- `nexusmod-infrastructure/src/test/java/com/dsg/nexusmod/updates/` — catálogo,
  download, validação, backup, instalação transacional, recuperação,
  manutenção;
- `nexusmod-infrastructure/src/test/java/com/dsg/nexusmod/osgi/pf4j/` —
  instalação em lote (`Pf4jOSGiAdapterInstallTest`), lifecycle/idempotência,
  hot reload, vazamento de classloader e `PluginScope`;
- `nexusmod-presentation/src/test/java/com/dsg/ui/` — painéis laterais, ações de
  rodapé, configurações, aparência, notificações, EDT e ciclo de vida;
- `nexusmod-domain/src/test/...`, `nexusmod-api/src/test/...` e
  `nexusmod-application/src/test/...` — SemVer, `AppInfo`, `SimplePluginScope`,
  contratos de UI e `ApplicationComposer`.

Para testar um plugin isoladamente, adicione `nexusmod-api` em escopo `compile`
(e `nexusmod-presentation` em escopo `test` se precisar da UI base) e rode
`mvn test` no repositório do plugin.

### Documentação Javadoc

Todo tipo e método dos módulos (`src/main/java` e `src/test/java`) é documentado
em Javadoc, em português do Brasil, com objetivo, responsabilidades,
colaborações (`{@link}`), ciclo de vida/threading, efeitos colaterais e tags
`@param`, `@return`, `@throws` e `@see` quando aplicáveis.

```bash
# gerar a documentação HTML do código principal
mvn -DskipTests javadoc:javadoc

# gerar a documentação HTML também dos testes (inclui membros não públicos)
mvn -DskipTests javadoc:test-javadoc -Dshow=private

# validar Javadoc com doclint (falha em referências/tags inválidas)
mvn -DskipTests javadoc:javadoc -Ddoclint=all -DfailOnWarnings=false
```

Os relatórios HTML são gerados em `target/reports/apidocs` de cada módulo. Ao
adicionar ou alterar APIs, identifique contratos e comportamentos relevantes
para quem for estudar o código depois.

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
- **Lista única de plugins**: os plugins instalados aparecem no topo da lista,
  marcados como instalados, com ações de ativar/desativar, remover, **Atualizar**
  (com progresso e confirmação) e **Voltar para X** (rollback pelos backups
  locais), além do badge `Nova versão X disponível`; logo abaixo ficam os
  plugins disponíveis no catálogo, com instalação e resolução automática de
  dependências obrigatórias ausentes.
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
      públicos de `nexusmod-api` (sem Swing/`java.sql.*`).
- [ ] Mudanças na API são aditivas (métodos `default`, overloads) para não
      quebrar plugins publicados.
- [ ] Nenhuma operação de rede/disco pesada na EDT; UI atualizada com
      `SwingUtilities.invokeLater`.
- [ ] Recursos de plugin/tela liberados em `@OnHide`/`@OnDispose`/`stop()`; use
      `PluginScope` para estado e evite referências estáticas ao host.
- [ ] Operações de risco (instalar/atualizar/remover) retornam resultado tipado
      e não deixam o plugin parcialmente instalado.
- [ ] Testes focados adicionados/atualizados e passando:
      `mvn -B -pl nexusmod-domain,nexusmod-api,nexusmod-application,nexusmod-infrastructure,nexusmod-presentation -am test`.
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
| Erro de classe no debug do VS Code | Classpath não resolvido | Compile antes (`mvn install`) e use `projectName: nexusmod-bootstrap` |
| Plugin antigo continua após atualizar JAR | Cache/classloader ou estado desativado | Verifique logs e o estado do plugin; aguarde o watcher ou reinstale por **Configurações → Plugins** |
| Build do plugin não encontra `nexusmod-api` | Artefato não está no repositório local | Na raiz do NexusMod: `mvn -pl nexusmod-api -am install -DskipTests` |
| `mvn package -DskipTests` do plugin falha com `Could not find artifact ...nexusmod-presentation`/`nexusmod-infrastructure` | O POM declara essas dependências em escopo `test` e o CI instala apenas `nexusmod-api`; `-DskipTests` ainda compila os testes e resolve o escopo `test` | No workflow do plugin, instale também os módulos internos usados pelos testes: `mvn -B -f .nexusmod-base/pom.xml -pl nexusmod-presentation,nexusmod-infrastructure -am install -DskipTests` (ou remova essas dependências de teste) |

Para aprofundar, consulte o [Documento de arquitetura](arquitetura.md) e os
templates em [`exemplos/github-plugins/`](../exemplos/github-plugins/README.md).
