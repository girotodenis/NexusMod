---
name: nexusmod-fxgl-jogo
description: >
  Usar quando um plugin NexusMod precisar embutir um jogo FXGL 25 (JavaFX)
  DENTRO da janela principal, numa tela central Swing (ScreenProvider +
  ControllerContent + JFXPanel + FXGLPane). Cobre dependências Maven, natives
  JavaFX por plataforma, ciclo de vida e threading. Para comunicação em rede
  use a skill nexusmod-rede-socket.
---

# Embutir um jogo FXGL 25 numa tela central

O host NexusMod é Swing (FlatLaf). A FXGL 25 é JavaFX. A ponte é:

1. uma tela central `ScreenProvider` + `ControllerContent<JPanel>` (skill
   [tela-central](../tela-central/SKILL.md));
2. um **`JFXPanel`** (JavaFX dentro de Swing) ocupando o painel;
3. o jogo FXGL em **modo embedded**: `GameApplication.embeddedLaunch(app)`
   devolve um `FXGLPane` que vira a raiz de uma `Scene` atribuída ao
   `JFXPanel`.

> Referência: [plano-plugin-mermar](../../plano-plugin-mermar/README.md),
> fase 01 ([prompt-01](../../plano-plugin-mermar/prompt-01-escopo-scaffolding-fxgl.md)).

## Passo 1 — Dependências Maven

```xml
<properties>
  <fxgl.version>25.0.1</fxgl.version>
  <javafx.version>25.0.1</javafx.version>
</properties>

<dependencies>
  <dependency>
    <groupId>com.github.almasb</groupId>
    <artifactId>fxgl</artifactId>
    <version>${fxgl.version}</version>
  </dependency>
  <dependency>
    <groupId>org.openjfx</groupId>
    <artifactId>javafx-controls</artifactId>
    <version>${javafx.version}</version>
  </dependency>
  <dependency>
    <groupId>org.openjfx</groupId>
    <artifactId>javafx-graphics</artifactId>
    <version>${javafx.version}</version>
    <classifier>linux</classifier>
  </dependency>
  <!-- repita javafx-graphics/javafx-media com os classifiers: win, mac, mac-aarch64 -->
</dependencies>
```

O JAR final precisa ser **uber** (maven-shade-plugin), embutindo FXGL, JavaFX
e os natives, e preservando `META-INF/extensions.idx` e o `plugin.properties`
filtrado.

## Passo 2 — Classe de jogo FXGL

```java
import com.almasb.fxgl.app.GameApplication;
import com.almasb.fxgl.app.GameSettings;
import com.almasb.fxgl.dsl.FXGL;
import javafx.scene.paint.Color;

public class MermarGameApp extends GameApplication {

	@Override
	protected void initSettings(GameSettings settings) {
		settings.setTitle("Mermar");
		settings.setVersion("0.0.1");
	}

	@Override
	protected void initGame() {
		FXGL.getGameScene().setBackgroundColor(Color.color(0.05, 0.1, 0.15));
		FXGL.entityBuilder()
				.at(400, 300)
				.view("entities/ship.png")
				.buildAndAttach();
	}
}
```

Regras:

- `initSettings`/`initGame` rodam na thread do jogo da FXGL; não toque Swing
  aqui diretamente.
- O loop do jogo é da FXGL; use `FXGL.runOnce`/`Platform.runLater` (thread FX)
  e `SwingUtilities.invokeLater` (thread Swing) para cruzar fronteiras.

## Passo 3 — Controller Swing com `JFXPanel`

```java
import java.awt.BorderLayout;

import javax.swing.JPanel;

import com.almasb.fxgl.app.FXGLPane;
import com.almasb.fxgl.app.GameApplication;
import com.almasb.fxgl.dsl.FXGL;
import com.dsg.nexusmod.controller.ControllerContent;
import com.dsg.nexusmod.ui.lifecycle.OnDispose;
import com.dsg.nexusmod.ui.lifecycle.OnInit;

import javafx.application.Platform;
import javafx.embed.swing.JFXPanel;
import javafx.scene.Scene;

public class MermarTelaController implements ControllerContent<JPanel> {

	private final JPanel panel = new JPanel(new BorderLayout());
	private final JFXPanel fxPanel = new JFXPanel();
	private FXGLPane gamePane;

	public MermarTelaController() {
		panel.add(fxPanel, BorderLayout.CENTER);
	}

	@Override
	public JPanel getPanel() {
		return panel;
	}

	@OnInit
	public void onInit() {
		Platform.runLater(() -> {
			gamePane = GameApplication.embeddedLaunch(new MermarGameApp());
			fxPanel.setScene(new Scene(gamePane));
		});
	}

	@OnDispose
	public void onDispose() {
		Platform.runLater(() -> {
			if (gamePane != null) {
				FXGL.getGameController().exit(); // ou GameApplication.embeddedShutdown()
				gamePane = null;
			}
			fxPanel.setScene(null);
		});
	}
}
```

Notas:

- `GameApplication.embeddedLaunch(app)` devolve o **`FXGLPane`**; ele é a raiz
  da `Scene` no `JFXPanel` (não crie janela/stage separada).
- Criar o `JFXPanel` **na EDT** inicia o runtime JavaFX.
- Encerre o jogo no `@OnDispose` (`FXGL.getGameController().exit()` ou
  `GameApplication.embeddedShutdown()`) e libere o `JFXPanel` para não vazar o
  loop.

## Passo 4 — Provider (`ScreenProvider` + `@Extension`)

Mesmo padrão da skill tela-central: `ScreenDefinition` com `factory` que
devolve o controller. O `id` deve ser prefixado com o `plugin.id`.

## Verificação

1. `mvn -pl plugin-mermar clean package` gera o JAR uber.
2. Copiar para `dist/target/NexusMod-app/plugins/`; abrir a tela e ver o jogo
   renderizando **dentro** da janela principal.
3. Navegar para outra tela e confirmar (logs/`jps`) que o loop parou; reabrir
   não duplica o runtime JavaFX.

## Armadilhas comuns

- **Um runtime JavaFX por JVM**: não instancie dois `JFXPanel`/jogos ao mesmo
  tempo; guarde a instância no escopo do plugin, nunca em `static`.
- Esquecer os classifiers de natives: `UnsatisfiedLinkError` no startup.
- Bloquear a EDT com inicialização pesada: inicialize o jogo via
  `Platform.runLater`.
- Esquecer `@OnDispose`: o game loop continua rodando após sair da tela.
- Fechar o `JFXPanel` sem encerrar o jogo: exceções na thread FX e loop órfão.
