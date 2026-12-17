package com.dsg.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.BorderLayout;
import java.awt.Component;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.ui.HeaderContributionDefinition;
import com.dsg.ui.componente.HeaderBar;
import com.formdev.flatlaf.FlatDarculaLaf;

/**
 * Testes headless da integração de contribuições de cabeçalho no
 * {@link JPanelApp} e no {@link AppController}.
 */
class HeaderContributionsTest {

	@Test
	void jpanelEhUsadoDiretamenteEDisposerEhInvocadoNaRemocao() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			JPanel panel = new JPanel();
			panel.add(new JLabel("OAuth"));
			AtomicReference<Object> disposed = new AtomicReference<>();
			HeaderContributionDefinition definition = HeaderContributionDefinition.builder()
					.id("oauth")
					.order(5)
					.factory(() -> panel)
					.disposer(disposed::set)
					.build();

			app.addHeaderContribution(definition, "oauth-plugin");

			JPanel east = eastPanel(header(app));
			assertEquals(1, east.getComponentCount());
			assertSame(panel, east.getComponent(0));

			app.removeHeaderContributionsByPlugin("oauth-plugin");
			assertEquals(0, east.getComponentCount());
			assertSame(panel, disposed.get());
		});
	}

	@Test
	void componenteNaoJPanelEhEmbrulhadoEmPainelTransparente() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			JLabel label = new JLabel("Componente");
			AtomicReference<Object> disposed = new AtomicReference<>();
			HeaderContributionDefinition definition = HeaderContributionDefinition.builder()
					.id("componente")
					.factory(() -> label)
					.disposer(disposed::set)
					.build();

			app.addHeaderContribution(definition, "plugin");

			JPanel east = eastPanel(header(app));
			assertEquals(1, east.getComponentCount());
			JPanel wrapper = assertInstanceOf(JPanel.class, east.getComponent(0));
			assertNotSame(label, wrapper);
			assertFalse(wrapper.isOpaque());
			assertSame(label, wrapper.getComponent(0));

			app.removeHeaderContributionsByPlugin("plugin");
			assertEquals(0, east.getComponentCount());
			assertSame(label, disposed.get());
		});
	}

	@Test
	void tipoNaoSuportadoEhIgnoradoSemRegistrarContribuicao() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			AtomicInteger disposed = new AtomicInteger();
			HeaderContributionDefinition definition = HeaderContributionDefinition.builder()
					.id("invalida")
					.factory(() -> "texto")
					.disposer(value -> disposed.incrementAndGet())
					.build();

			app.addHeaderContribution(definition, "plugin");

			JPanel east = eastPanel(header(app));
			assertEquals(0, east.getComponentCount());
			app.removeHeaderContributionsByPlugin("plugin");
			assertEquals(0, disposed.get());
		});
	}

	@Test
	void mesmoIdSubstituiContribuicaoEDescartaAnterior() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			JPanel primeiro = new JPanel();
			JPanel segundo = new JPanel();
			AtomicReference<Object> disposed = new AtomicReference<>();

			app.addHeaderContribution(HeaderContributionDefinition.builder()
					.id("mesmo")
					.factory(() -> primeiro)
					.disposer(disposed::set)
					.build(), "plugin");
			app.addHeaderContribution(HeaderContributionDefinition.builder()
					.id("mesmo")
					.factory(() -> segundo)
					.disposer(disposed::set)
					.build(), "plugin");

			JPanel east = eastPanel(header(app));
			assertEquals(1, east.getComponentCount());
			assertSame(segundo, east.getComponent(0));
			assertSame(primeiro, disposed.get());

			disposed.set(null);
			app.removeHeaderContributionsByPlugin("plugin");
			assertSame(segundo, disposed.get());
			assertEquals(0, east.getComponentCount());
		});
	}

	@Test
	void controllerDelegaEremoveContribuicoesNoUnload() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			AppController controller = new AppController(app, null, new HostEventBus());
			JPanel panel = new JPanel();
			AtomicReference<Object> disposed = new AtomicReference<>();

			controller.addHeaderContribution(HeaderContributionDefinition.builder()
					.id("oauth")
					.factory(() -> panel)
					.disposer(disposed::set)
					.build(), "oauth-plugin");
			assertEquals(1, eastPanel(header(app)).getComponentCount());

			controller.removeMenuByPlugin("oauth-plugin");
			assertEquals(0, eastPanel(header(app)).getComponentCount());
			assertSame(panel, disposed.get());

			controller.addHeaderContribution(HeaderContributionDefinition.builder()
					.id("outra")
					.factory(JPanel::new)
					.build(), "plugin-b");
			assertEquals(1, eastPanel(header(app)).getComponentCount());
			controller.removeHeaderContributionsByPlugin("plugin-b");
			assertEquals(0, eastPanel(header(app)).getComponentCount());
		});
	}

	private static HeaderBar header(JPanelApp app) {
		for (Component component : app.getComponents()) {
			if (component instanceof HeaderBar bar) {
				return bar;
			}
		}
		throw new AssertionError("HeaderBar não encontrado no JPanelApp");
	}

	private static JPanel eastPanel(HeaderBar bar) {
		BorderLayout layout = (BorderLayout) bar.getLayout();
		Component east = layout.getLayoutComponent(BorderLayout.EAST);
		assertTrue(east instanceof JPanel, "Área leste do cabeçalho deve ser um JPanel");
		return (JPanel) east;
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
