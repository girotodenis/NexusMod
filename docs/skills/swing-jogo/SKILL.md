---
name: nexusmod-swing-jogo
description: >
  Usar quando um plugin NexusMod precisar desenhar um jogo ou tabuleiro 2D
  DENTRO da janela principal, numa tela central Swing, usando apenas Java2D
  (JPanel + paintComponent + javax.swing.Timer). Cobre pintura, animação,
  hit-testing, ciclo de vida e threading. Para comunicação em rede use a skill
  nexusmod-rede-socket.
---

# Desenhar um tabuleiro Java2D numa tela central

O host NexusMod é Swing (FlatLaf). Para jogos de tabuleiro por turnos, Java2D
dá tudo o que é preciso sem engine externa nem dependências novas:

1. uma tela central `ScreenProvider` + `ControllerContent<JPanel>` (skill
   [tela-central](../tela-central/SKILL.md));
2. um **`TabuleiroPanel extends JPanel`** com `paintComponent(Graphics2D)`;
3. um **`javax.swing.Timer`** (≈30 fps) para animação/re-render;
4. **hit-testing** com `Shape.contains(...)` para seleção de zonas, portos e
   cartas.

> Referência: [plano-plugin-mermar](../../plano-plugin-mermar/README.md),
> fase 01 ([prompt-01](../../plano-plugin-mermar/prompt-01-escopo-scaffolding-swing.md)).

## Passo 1 — Dependências Maven

Nenhuma além da API do host — Java2D está no JDK:

```xml
<dependencies>
  <dependency>
    <groupId>com.dsg.nexusmod</groupId>
    <artifactId>nexusmod-api</artifactId>
    <version>1.0.0</version>
  </dependency>
  <dependency>
    <groupId>org.slf4j</groupId>
    <artifactId>slf4j-api</artifactId>
    <scope>provided</scope>
  </dependency>
  <dependency>
    <groupId>com.formdev</groupId>
    <artifactId>flatlaf</artifactId>
    <scope>provided</scope>
  </dependency>
  <!-- junit-jupiter (test) -->
</dependencies>
```

Sem shade: o host fornece a API, o slf4j e o FlatLaf em runtime.

## Passo 2 — `TabuleiroPanel` com pintura Java2D

```java
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

import javax.swing.JPanel;
import javax.swing.Timer;

public class TabuleiroPanel extends JPanel {

	private final Timer timer;

	public TabuleiroPanel() {
		setDoubleBuffered(true);
		timer = new Timer(33, e -> { tick(); repaint(); }); // ≈30 fps
	}

	public void iniciar() { timer.start(); }
	public void parar() { timer.stop(); }

	@Override
	protected void paintComponent(Graphics g) {
		super.paintComponent(g);
		Graphics2D g2 = (Graphics2D) g.create();
		try {
			g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
					RenderingHints.VALUE_ANTIALIAS_ON);
			desenhar(g2);
		} finally {
			g2.dispose();
		}
	}
}
```

Regras:

- Desenhe **somente** em `paintComponent`; nunca faça IO/rede ali.
- Cacheie camadas estáticas (mapa de fundo) num `BufferedImage` e redesenhe só
  o que muda (tokens, seleção).
- Use `getWidth()/getHeight()`; nunca valores fixos absolutos.

## Passo 3 — Hit-testing

Mantenha as regiões do tabuleiro como `java.awt.Shape` (ex.: `Path2D`,
`Ellipse2D`) num mapa `Shape -> Zona/Porto`. Converta o clique:

```java
addMouseListener(new MouseAdapter() {
	@Override public void mouseClicked(MouseEvent e) {
		java.awt.geom.Point2D p = e.getPoint();
		for (var entrada : regioes.entrySet()) {
			if (entrada.getKey().contains(p)) {
				selecionar(entrada.getValue());
				repaint();
				break;
			}
		}
	}
});
```

## Passo 4 — Controller (`ControllerContent<JPanel>`)

```java
public class MermarTelaController implements ControllerContent<JPanel> {

	private final JPanel panel = new JPanel(new BorderLayout());
	private final TabuleiroPanel tabuleiro = new TabuleiroPanel();

	public MermarTelaController() { panel.add(tabuleiro, BorderLayout.CENTER); }

	@Override public JPanel getPanel() { return panel; }

	@OnInit    public void onInit()    { tabuleiro.iniciar(); }
	@OnDispose public void onDispose() { tabuleiro.parar(); }
}
```

Notas:

- Todo o Swing roda na EDT; atualizações vindas da rede devem chegar via
  `SwingUtilities.invokeLater(...)`.
- `@OnDispose`/`stop()` deve parar o `Timer` e liberar imagens/estado.

## Passo 5 — Provider (`ScreenProvider` + `@Extension`)

Mesmo padrão da skill tela-central: `ScreenDefinition` com `factory` que
devolve o controller. O `id` deve ser prefixado com o `plugin.id`.

## Verificação

1. `mvn -pl plugin-mermar clean package` gera o JAR.
2. Copiar para `dist/target/NexusMod-app/plugins/`; abrir a tela e ver o
   tabuleiro renderizando **dentro** da janela principal (FlatLaf ao redor).
3. Navegar para outra tela e confirmar (logs/`jps`) que o `Timer` parou.

## Armadilhas comuns

- Bloquear a EDT com rede/IO/parsing: use threads de fundo + `invokeLater`.
- Esquecer de parar o `Timer` em `@OnDispose`/`stop()`: animação rodando órfã.
- Fazer hit-testing com `if (x > ... && x < ...)` espalhado: prefira `Shape`.
- Criar objetos pesados (fontes/imagens) dentro de `paintComponent`: crie uma
  vez e reuse.
- Esquecer `g2.dispose()`: vazamento de recursos gráficos.
