package com.dsg.ui.componente;

import static org.junit.jupiter.api.Assertions.assertEquals;

import javax.swing.JPanel;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

class ContentHostTest {

	@Test
	void rolagemVerticalUsaIncrementoMaiorParaRodaDoMouse() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			ContentHost host = new ContentHost();
			host.showContent(new JPanel());

			JScrollPane scrollPane = (JScrollPane) host.getComponent(0);
			JScrollBar vertical = scrollPane.getVerticalScrollBar();

			assertEquals(32, vertical.getUnitIncrement());
		});
	}
}
