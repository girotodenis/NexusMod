# Fase 01 — Escopo, scaffolding e FXGL embutido

**Objetivo:** criar o projeto Maven `plugin-mermar/` na raiz do NexusMod e
comprovar que ele carrega no host com uma **tela central** exibindo um jogo
FXGL mínimo embutido na janela principal.

**Pré-requisitos:** nenhum (apenas JDK 25, Maven 3.9+ e a skill
[criar-plugin](../skills/criar-plugin/SKILL.md) lida).

## Contexto

- Caminho do plugin: `/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod/plugin-mermar/`.
- `plugin.id = mermar`, pacote `com.dsg.nexusmod.mermar`.
- Git: apenas commits locais; nunca `git push`.
- Referência de regras: [índice do plano-jogo](/home/dsgiroto/Downloads/merchants_marauder/plano-jogo/00-indice.md).

## Escopo

1. Instalar a API no Maven local: `mvn -pl nexusmod-api -am install -DskipTests`.
2. Criar `plugin-mermar/pom.xml` com:
   - `nexusmod-api:1.0.0` (compile);
   - `com.github.almasb:fxgl:25.0.1` (compile);
   - `org.openjfx:javafx-controls`, `javafx-graphics`, `javafx-media`
     `25.0.1` (compile), com classificador de plataforma (`linux`, `win`,
     `mac`, `mac-aarch64`) para os natives;
   - `slf4j-api` e `flatlaf` em escopo `provided` (fornecidos pelo host);
   - `junit-jupiter` (teste);
   - `maven-compiler-plugin` (release 25 + `ExtensionAnnotationProcessor`) e
     `maven-shade-plugin` (ou assembly) para gerar um JAR **uber** com FXGL,
     JavaFX e natives embutidos, preservando `META-INF/extensions.idx` e
     `plugin.properties`.
3. Criar `src/main/resources/plugin.properties` (`plugin.id=mermar`,
   `plugin.class=com.dsg.nexusmod.mermar.MermarPlugin`).
4. Criar `MermarPlugin extends org.pf4j.Plugin` (construtor `(PluginWrapper)`;
   `start()`/`stop()` guardam a instância do jogo).
5. Criar `MermarTelaProvider implements ScreenProvider` (`@Extension`) e
   `MermarTelaController implements ControllerContent<JPanel>` que:
   - monta um `JPanel` com um `JFXPanel` em `BorderLayout.CENTER`;
   - cria um `GameApplication` FXGL mínimo (um `App` com `initGame()` que
     adiciona uma entidade/sprite de teste);
   - chama `GameApplication.embeddedLaunch(app)` → `FXGLPane` → `Scene` → seta
     no `JFXPanel` (a criação do `JFXPanel` ocorre na EDT);
   - em `@OnDispose`, para o jogo com `FXGL.getGameController().exit()` ou
     `GameApplication.embeddedShutdown()` e remove o conteúdo do `JFXPanel`.
6. Build + hot deploy: copiar o JAR para `dist/target/NexusMod-app/plugins/`.

## Casos de uso

### UC-01.1 — Plugin carregado
**Aceite:** em **Configurações → Plugins**, **mermar** aparece carregado e
ativo; `logs/` não registra erro de classloader/PF4J.

### UC-01.2 — Tela central com jogo FXGL
**Aceite:** o menu lateral mostra **Mermar → Jogo**; ao abrir, a área central
exibe o conteúdo FXGL (sprite de teste animado) dentro da janela principal,
sem janela separada.

### UC-01.3 — Ciclo de vida sem vazamento
**Aceite:** ao navegar para outra tela, o jogo para (game loop encerrado,
threads liberadas); reabrir cria uma nova instância sem duplicar o runtime
JavaFX; remover/desativar o plugin não deixa threads órfãs.

## Verificação

1. `mvn -pl plugin-mermar clean package` conclui e gera
   `plugin-mermar/target/plugin-mermar-1.0.0.jar` (uber).
2. Copiar o JAR para `dist/target/NexusMod-app/plugins/` e iniciar o app.
3. Confirmar UC-01.1, UC-01.2 e UC-01.3 (usar `jps`/logs para conferir que o
   game loop parou ao sair da tela).

## Commit local

```text
feat(plugin-mermar): fase 01 — scaffolding e tela central com FXGL embutido
```

## Armadilhas e notas

- JavaFX: apenas **um runtime por JVM** — não criar dois `JFXPanel`/jogos
  simultâneos; guardar a instância no escopo do plugin (ver skill
  [fxgl-jogo](../skills/fxgl-jogo/SKILL.md)).
- O shade precisa manter `META-INF/extensions.idx` (processador PF4J) e o
  `plugin.properties` filtrado (`${project.version}`).
- Natives JavaFX por plataforma: gerar um perfil por SO ou embutir todos os
  classificadores; no Linux, o app roda com o classificador `linux`.
