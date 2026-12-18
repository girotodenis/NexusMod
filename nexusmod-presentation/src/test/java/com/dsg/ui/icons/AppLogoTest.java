package com.dsg.ui.icons;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.util.List;

import javax.swing.Icon;

import org.junit.jupiter.api.Test;

/**
 * Testes headless do logo {@link AppLogo}: carregamento do recurso com fundo
 * transparente, tamanhos de janela e pintura do ícone Swing.
 */
class AppLogoTest {

	@Test
	void logoCarregaComFundoTransparenteEPixelsVisiveis() {
		BufferedImage image = AppLogo.image(64);
		assertEquals(64, image.getWidth());
		assertEquals(64, image.getHeight());
		assertEquals(0, image.getRGB(0, 0) >>> 24, "canto do logo deve ser transparente");
		assertTrue(hasOpaquePixels(image), "logo deve conter pixels opacos");
	}

	@Test
	void imagensDeJanelaSaoQuadradasECrescentes() {
		List<Image> icons = AppLogo.windowIcons();
		assertTrue(icons.size() >= 5);
		int previous = 0;
		for (Image icon : icons) {
			int width = icon.getWidth(null);
			int height = icon.getHeight(null);
			assertEquals(width, height);
			assertTrue(width > previous, "tamanhos devem ser crescentes");
			previous = width;
		}
		assertEquals(256, previous);
	}

	@Test
	void iconeDesenhaNoTamanhoSolicitado() {
		Icon icon = AppLogo.icon(24);
		assertEquals(24, icon.getIconWidth());
		assertEquals(24, icon.getIconHeight());

		BufferedImage canvas = new BufferedImage(24, 24, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = canvas.createGraphics();
		icon.paintIcon(null, g, 0, 0);
		g.dispose();

		assertTrue(hasOpaquePixels(canvas));
	}

	@Test
	void aplicarEmJanelaNulaNaoFalha() {
		assertDoesNotThrow(() -> AppLogo.applyTo(null));
	}

	private static boolean hasOpaquePixels(BufferedImage image) {
		for (int y = 0; y < image.getHeight(); y++) {
			for (int x = 0; x < image.getWidth(); x++) {
				if ((image.getRGB(x, y) >>> 24) != 0) {
					return true;
				}
			}
		}
		return false;
	}
}
