package com.dsg.ui.componente;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

/**
 * Testes headless de {@link HeaderBar}: título, contribuições no lado direito,
 * ordenação, remoção por plugin e convivência com {@code showContent}.
 */
class HeaderBarTest {

	@Test
	void tituloEhNormalizadoEPreservado() throws Exception {
		onEdt(() -> {
			HeaderBar bar = new HeaderBar();
			assertEquals(HeaderBar.DEFAULT_TEXT, bar.getText());

			bar.setText("  Meu Título  ");
			assertEquals("Meu Título", bar.getText());
			assertTrue(containsLabel(centerPanel(bar), "Meu Título"));

			bar.setText("   ");
			assertEquals(HeaderBar.DEFAULT_TEXT, bar.getText());
			assertTrue(containsLabel(centerPanel(bar), HeaderBar.DEFAULT_TEXT));
		});
	}

	@Test
	void cabecalhoExibeLogoAntesDoTitulo() throws Exception {
		onEdt(() -> {
			HeaderBar bar = new HeaderBar();
			JPanel center = centerPanel(bar);
			assertEquals(2, center.getComponentCount());
			assertNotNull(((JLabel) center.getComponent(0)).getIcon());
			assertEquals(HeaderBar.DEFAULT_TEXT, ((JLabel) center.getComponent(1)).getText());
		});
	}

	@Test
	void contribuicoesSaoOrdenadasPorOrderEDepoisPorId() throws Exception {
		onEdt(() -> {
			HeaderBar bar = new HeaderBar();

			bar.addContribution("b", "p1", new JLabel("B"), 20);
			bar.addContribution("a", "p1", new JLabel("A"), 10);
			bar.addContribution("c", "p2", new JLabel("C"), 20);

			assertEquals(List.of("A", "B", "C"), eastTexts(bar));

			bar.addContribution("a", "p1", new JLabel("A2"), 10);
			assertEquals(List.of("A2", "B", "C"), eastTexts(bar));
		});
	}

	@Test
	void removemContribuicoesPorPluginEPorId() throws Exception {
		onEdt(() -> {
			HeaderBar bar = new HeaderBar();
			bar.addContribution("a", "plugin-a", new JLabel("A"), 0);
			bar.addContribution("b", "plugin-b", new JLabel("B"), 0);
			bar.addContribution("c", "plugin-a", new JLabel("C"), 0);

			bar.removeContributionsByPlugin("plugin-a");
			assertEquals(List.of("B"), eastTexts(bar));

			bar.removeContribution("b");
			assertTrue(eastTexts(bar).isEmpty());
		});
	}

	@Test
	void showContentPreservaContribuicoesDoLadoDireito() throws Exception {
		onEdt(() -> {
			HeaderBar bar = new HeaderBar();
			JLabel contribuicao = new JLabel("Contribuição");
			bar.addContribution("oauth", "oauth-plugin", contribuicao, 0);
			JPanel custom = new JPanel();
			custom.add(new JLabel("Custom"));

			bar.showContent(custom);

			assertSame(custom, centerPanel(bar).getComponent(0));
			assertTrue(containsLabel(centerPanel(bar), "Custom"));
			assertSame(contribuicao, eastPanel(bar).getComponent(0));

			bar.setText("Depois");
			assertEquals("Depois", bar.getText());
			assertFalse(containsLabel(centerPanel(bar), "Depois"));
			assertSame(custom, centerPanel(bar).getComponent(0));
			assertSame(contribuicao, eastPanel(bar).getComponent(0));

			bar.showContent(null);
			assertEquals(0, centerPanel(bar).getComponentCount());
			assertSame(contribuicao, eastPanel(bar).getComponent(0));
		});
	}

	private static JPanel centerPanel(HeaderBar bar) {
		BorderLayout layout = (BorderLayout) bar.getLayout();
		return (JPanel) layout.getLayoutComponent(BorderLayout.CENTER);
	}

	private static JPanel eastPanel(HeaderBar bar) {
		BorderLayout layout = (BorderLayout) bar.getLayout();
		return (JPanel) layout.getLayoutComponent(BorderLayout.EAST);
	}

	private static List<String> eastTexts(HeaderBar bar) {
		List<String> texts = new ArrayList<>();
		for (Component component : eastPanel(bar).getComponents()) {
			if (component instanceof JLabel label) {
				texts.add(label.getText());
			}
		}
		return texts;
	}

	private static boolean containsLabel(Container root, String text) {
		for (Component component : root.getComponents()) {
			if (component instanceof JLabel label && text.equals(label.getText())) {
				return true;
			}
			if (component instanceof Container container && containsLabel(container, text)) {
				return true;
			}
		}
		return false;
	}

	private static void onEdt(Runnable runnable) throws Exception {
		AtomicReference<Throwable> failure = new AtomicReference<>();
		SwingUtilities.invokeAndWait(() -> {
			try {
				runnable.run();
			} catch (Throwable t) {
				failure.set(t);
			}
		});
		if (failure.get() != null) {
			if (failure.get() instanceof AssertionError error) {
				throw error;
			}
			throw new AssertionError(failure.get());
		}
	}
}
