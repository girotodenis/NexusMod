# Fase 01 — Escopo, scaffolding e tela Swing

**Objetivo:** criar o projeto Maven `plugin-mermar/` na raiz do NexusMod e
comprovar que ele carrega no host com uma **tela central** exibindo um
tabuleiro mínimo pintado com **Swing + Java2D** (sem engine externa), embutido
na janela principal.

**Pré-requisitos:** nenhum (apenas JDK 25, Maven 3.9+ e a skill
[criar-plugin](../skills/criar-plugin/SKILL.md) lida).

## Contexto

- Caminho do plugin: `/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod/plugin-mermar/`.
- `plugin.id = mermar`, pacote `com.dsg.nexusmod.mermar`.
- Git: apenas commits locais; nunca `git push`.
- Referência de regras: [índice do plano-jogo](/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod/docs/plano-plugin-mermar/plano-jogo/00-indice.md).

## Escopo

1. Instalar a API no Maven local: `mvn -pl nexusmod-api -am install -DskipTests`.
2. Criar `plugin-mermar/pom.xml` com:
   - `nexusmod-api:1.0.0` (compile; fornecida pelo host em runtime);
   - `slf4j-api` e `flatlaf` em escopo `provided` (fornecidos pelo host);
   - `junit-jupiter` (teste);
   - `maven-compiler-plugin` (release 25 + `ExtensionAnnotationProcessor`).
   - Sem engine externa: a renderização usa apenas `javax.swing` e `java.awt`
     (Java2D), já presentes no JDK.
3. Criar `src/main/resources/plugin.properties` (`plugin.id=mermar`,
   `plugin.class=com.dsg.nexusmod.mermar.MermarPlugin`).
4. Criar `MermarPlugin extends org.pf4j.Plugin` (construtor `(PluginWrapper)`;
   `start()`/`stop()` guardam o estado do jogo).
5. Criar `MermarTelaProvider implements ScreenProvider` (`@Extension`) e
   `MermarTelaController implements ControllerContent<JPanel>` que monta um
   `JPanel` (BorderLayout) com um **`TabuleiroPanel extends JPanel`**:
   - `paintComponent(Graphics2D)` desenha um placeholder do mapa (mar + 17
     zonas marcadas + um token de navio) usando formas Java2D;
   - um `javax.swing.Timer` (≈30 fps) move o token para comprovar o laço de
     animação/re-render;
   - o `Timer` inicia em `@OnInit` e para em `@OnDispose` (sem threads órfãs).
6. Build + hot deploy: copiar o JAR para `dist/target/NexusMod-app/plugins/`.

## Casos de uso

### UC-01.1 — Plugin carregado
**Aceite:** em **Configurações → Plugins**, **mermar** aparece carregado e
ativo; `logs/` não registra erro de classloader/PF4J.

### UC-01.2 — Tela central com tabuleiro Swing
**Aceite:** o menu lateral mostra **Mermar → Jogo**; ao abrir, a área central
exibe o tabuleiro Java2D (mapa placeholder + token animado) dentro da janela
principal, sem janela separada e sem dependência de JavaFX.

### UC-01.3 — Ciclo de vida sem vazamento
**Aceite:** ao navegar para outra tela, o `Timer` para; reabrir cria nova
instância; remover/desativar o plugin não deixa timers/threads órfãos.

## Verificação

1. `mvn -pl plugin-mermar clean package` conclui e gera
   `plugin-mermar/target/plugin-mermar-1.0.0.jar`.
2. Copiar o JAR para `dist/target/NexusMod-app/plugins/` e iniciar o app.
3. Confirmar UC-01.1, UC-01.2 e UC-01.3 (usar `jps`/logs e observar o token
   animado parar ao sair da tela).

## Commit local

```text
feat(plugin-mermar): fase 01 — scaffolding e tela central com Swing/Java2D
```

## Armadilhas e notas

- Nunca bloquear a EDT: desenho leve em `paintComponent`; rede/IO fora da EDT
  (ver skill [rede-socket](../skills/rede-socket/SKILL.md)).
- Parar o `Timer` em `@OnDispose`/`stop()`; não usar `static` para estado.
- Usar `RenderingHints` (antialiasing) e cachear camadas estáticas do tabuleiro
  num `BufferedImage` quando houver muitas zonas/portos (ver skill
  [swing-jogo](../skills/swing-jogo/SKILL.md)).
- O `plugin.properties` precisa ser filtrado (`${project.version}`).
