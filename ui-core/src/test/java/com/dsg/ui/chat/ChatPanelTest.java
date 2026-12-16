package com.dsg.ui.chat;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.awt.Container;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import javax.swing.JEditorPane;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.chat.ChatProvider;
import com.dsg.nexusmod.chat.ChatResponse;

class ChatPanelTest {

	private static void waitFor(BooleanSupplier condition, long timeoutMillis) throws Exception {
		long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis);
		while (System.nanoTime() < deadline) {
			SwingUtilities.invokeAndWait(() -> {
			});
			if (condition.getAsBoolean()) {
				return;
			}
			Thread.sleep(10L);
		}
		assertTrue(condition.getAsBoolean(), "Condição não atingida");
	}

	@Test
	void construtorRegistraListenerECloseRemoveTudo() throws Exception {
		ChatProvider provider = (request, listener, cancellation) -> ChatResponse.of("ok");
		AtomicReference<ChatPanel> panelRef = new AtomicReference<>();
		SwingUtilities.invokeAndWait(() -> {
			ChatPanel panel = new ChatPanel(provider, null, null);
			panelRef.set(panel);
			assertTrue(panel.getController().listenerCount() == 1);
		});
		ChatPanel panel = panelRef.get();
		assertNotNull(panel);
		ChatController controller = panel.getController();

		SwingUtilities.invokeAndWait(panel::close);
		assertTrue(panel.isClosed());
		assertTrue(controller.isClosed());
		assertTrue(controller.listenerCount() == 0);
		SwingUtilities.invokeAndWait(panel::close);
	}

	@Test
	void renderizaRespostaMarkdownNaEdt() throws Exception {
		ChatProvider provider = (request, listener, cancellation) -> ChatResponse.of("**Resposta** ok");
		AtomicReference<ChatPanel> panelRef = new AtomicReference<>();
		SwingUtilities.invokeAndWait(() -> panelRef.set(new ChatPanel(provider, null, null)));
		ChatPanel panel = panelRef.get();
		ChatController controller = panel.getController();

		assertTrue(controller.send("oi"));
		waitFor(() -> !controller.isBusy(), 5000);
		AtomicReference<JEditorPane> paneRef = new AtomicReference<>();
		waitFor(() -> {
			try {
				SwingUtilities.invokeAndWait(() -> paneRef.set(findHtmlPane(panel, "Resposta")));
			} catch (Exception e) {
				throw new IllegalStateException(e);
			}
			return paneRef.get() != null;
		}, 5000);

		JEditorPane pane = paneRef.get();
		assertNotNull(pane);
		assertTrue(pane.getText().contains("<b>Resposta</b>"));

		SwingUtilities.invokeAndWait(panel::close);
		assertTrue(controller.listenerCount() == 0);
	}

	private static JEditorPane findHtmlPane(Container root, String needle) {
		if (root == null) {
			return null;
		}
		for (Component component : root.getComponents()) {
			if (component instanceof JEditorPane pane && pane.getText() != null && pane.getText().contains(needle)) {
				return pane;
			}
			if (component instanceof Container container) {
				JEditorPane found = findHtmlPane(container, needle);
				if (found != null) {
					return found;
				}
			}
		}
		return null;
	}
}
