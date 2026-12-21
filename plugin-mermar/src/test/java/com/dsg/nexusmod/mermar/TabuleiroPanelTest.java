package com.dsg.nexusmod.mermar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import org.junit.jupiter.api.Test;

class TabuleiroPanelTest {

	@Test
	void mapaPlaceholderTemDezesseteZonas() {
		assertEquals(17, TabuleiroPanel.quantidadeZonas());
		assertEquals(17, TabuleiroPanel.centrosZonas().length);
	}

	@Test
	void tokenAvancaNoQuadro() {
		TabuleiroPanel panel = new TabuleiroPanel();
		TabuleiroPanel.PosicaoRota antes = panel.posicaoToken();
		panel.avancarQuadro();
		TabuleiroPanel.PosicaoRota depois = panel.posicaoToken();

		assertNotEquals(antes.x(), depois.x(), 1e-9);
	}

	@Test
	void pinturaFuncionaEmModoHeadless() {
		TabuleiroPanel panel = new TabuleiroPanel();
		panel.setSize(900, 600);
		BufferedImage imagem = new BufferedImage(900, 600, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = imagem.createGraphics();
		try {
			panel.paint(g);
		} finally {
			g.dispose();
		}

		assertNotEquals(0, imagem.getRGB(0, 0));
		assertFalse(panel.isAnimando());
		panel.liberarRecursos();
		assertFalse(panel.isAnimando());
	}

	@Test
	void animacaoIniciaEPara() {
		TabuleiroPanel panel = new TabuleiroPanel();
		assertFalse(panel.isAnimando());
		panel.iniciarAnimacao();
		assertTrue(panel.isAnimando());
		panel.pararAnimacao();
		assertFalse(panel.isAnimando());
	}
}
