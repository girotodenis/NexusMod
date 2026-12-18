package com.dsg.ui.icons;

import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.Taskbar;
import java.awt.Window;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.imageio.ImageIO;
import javax.swing.Icon;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Identidade visual (logo) do NexusMod.
 *
 * <p>O logo é carregado do recurso {@value #RESOURCE} (quadrado com cantos
 * arredondados e fundo transparente) e derivado para os tamanhos usados na
 * barra de tarefas do sistema, na moldura das janelas, no cabeçalho e na
 * splash screen. Os redimensionamentos usam redução progressiva com
 * interpolação bicúbica para manter a nitidez em ícones pequenos.</p>
 *
 * <p>A aplicação do ícone às janelas deve ocorrer na EDT por meio de
 * {@link #applyTo(Window)}; a geração das imagens é segura em qualquer
 * thread.</p>
 */
public final class AppLogo {

	/** Logger para falhas não fatais ao registrar o ícone na barra de tarefas. */
	private static final Logger log = LoggerFactory.getLogger(AppLogo.class);

	/** Recurso PNG do logo (512×512, fundo transparente). */
	private static final String RESOURCE = "/icons/nexusmod-logo.png";

	/** Tamanho padrão em pixels para uso inline (cabeçalho e splash screen). */
	public static final int DEFAULT_ICON_SIZE = 28;

	/** Tamanhos derivados para a barra de tarefas e a moldura das janelas. */
	private static final int[] WINDOW_ICON_SIZES = { 16, 20, 24, 32, 40, 48, 64, 128, 256 };

	/** Imagem mestra carregada uma única vez do classpath. */
	private static final BufferedImage MASTER = loadMaster();

	/** Cache de imagens derivadas por lado em pixels. */
	private static final ConcurrentHashMap<Integer, BufferedImage> SCALED = new ConcurrentHashMap<>();

	/** Conjunto de imagens padrão para {@link Window#setIconImages(List)}. */
	private static final List<Image> WINDOW_ICONS = buildWindowIcons();

	/** Garante que o ícone global da barra de tarefas seja definido apenas uma vez. */
	private static final AtomicBoolean TASKBAR_ICON_APPLIED = new AtomicBoolean();

	private AppLogo() {
	}

	/**
	 * Retorna o logo no tamanho padrão inline ({@value #DEFAULT_ICON_SIZE} px).
	 *
	 * @return ícone Swing com o logo
	 */
	public static Icon icon() {
		return icon(DEFAULT_ICON_SIZE);
	}

	/**
	 * Retorna o logo no tamanho informado, desenhado na resolução de dispositivo
	 * corrente para permanecer nítido em telas com escala de DPI.
	 *
	 * @param size lado em pixels (valor mínimo forçado para 1)
	 * @return ícone Swing com o logo
	 */
	public static Icon icon(int size) {
		return new LogoIcon(Math.max(1, size));
	}

	/**
	 * Retorna a imagem do logo com o lado informado em pixels.
	 *
	 * @param size lado em pixels (valor mínimo forçado para 1)
	 * @return imagem ARGB armazenada em cache
	 */
	public static BufferedImage image(int size) {
		int target = Math.max(1, size);
		return SCALED.computeIfAbsent(target, key -> scale(MASTER, key));
	}

	/**
	 * Retorna as imagens do logo nos tamanhos padrão (16 a 256 px) para uso em
	 * {@link Window#setIconImages(List)}.
	 *
	 * @return lista imutável de imagens
	 */
	public static List<Image> windowIcons() {
		return WINDOW_ICONS;
	}

	/**
	 * Aplica o logo à janela informada: define as imagens da moldura/barra de
	 * título ({@link Window#setIconImages(List)}) e, quando a plataforma suportar,
	 * registra também o ícone global da barra de tarefas ({@link Taskbar}).
	 *
	 * <p>Em ambientes headless ou com janela nula, não faz nada.</p>
	 *
	 * @param window janela a receber o logo (frame, diálogo etc.)
	 */
	public static void applyTo(Window window) {
		if (window == null || GraphicsEnvironment.isHeadless()) {
			return;
		}
		List<Image> icons = windowIcons();
		window.setIconImages(icons);
		applyTaskbarIcon(icons);
	}

	private static void applyTaskbarIcon(List<Image> icons) {
		try {
			if (!Taskbar.isTaskbarSupported()
					|| !TASKBAR_ICON_APPLIED.compareAndSet(false, true)) {
				return;
			}
			Taskbar taskbar = Taskbar.getTaskbar();
			if (taskbar.isSupported(Taskbar.Feature.ICON_IMAGE)) {
				taskbar.setIconImage(icons.get(icons.size() - 1));
			}
		} catch (RuntimeException e) {
			log.debug("Não foi possível definir o ícone na barra de tarefas do sistema", e);
		}
	}

	private static BufferedImage loadMaster() {
		try (InputStream in = AppLogo.class.getResourceAsStream(RESOURCE)) {
			if (in == null) {
				throw new IllegalStateException("Recurso de logo não encontrado: " + RESOURCE);
			}
			BufferedImage loaded = ImageIO.read(in);
			if (loaded == null) {
				throw new IllegalStateException("Recurso de logo inválido: " + RESOURCE);
			}
			return toArgb(loaded);
		} catch (IOException e) {
			throw new IllegalStateException("Falha ao carregar o logo: " + RESOURCE, e);
		}
	}

	private static BufferedImage toArgb(BufferedImage source) {
		BufferedImage argb = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = argb.createGraphics();
		try {
			g.drawImage(source, 0, 0, null);
		} finally {
			g.dispose();
		}
		return argb;
	}

	private static List<Image> buildWindowIcons() {
		List<Image> icons = new ArrayList<>(WINDOW_ICON_SIZES.length);
		for (int size : WINDOW_ICON_SIZES) {
			icons.add(image(size));
		}
		return List.copyOf(icons);
	}

	private static BufferedImage scale(BufferedImage source, int size) {
		BufferedImage current = source;
		int currentSize = source.getWidth();
		while (currentSize / 2 >= size) {
			currentSize /= 2;
			current = resize(current, currentSize);
		}
		return currentSize == size ? current : resize(current, size);
	}

	private static BufferedImage resize(BufferedImage source, int size) {
		BufferedImage target = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = target.createGraphics();
		try {
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
			g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.drawImage(source, 0, 0, size, size, null);
		} finally {
			g.dispose();
		}
		return target;
	}

	/**
	 * Ícone Swing do logo: informa o tamanho lógico e desenha a imagem derivada
	 * na resolução de dispositivo corrente.
	 */
	private static final class LogoIcon implements Icon {

		private final int size;

		private LogoIcon(int size) {
			this.size = size;
		}

		@Override
		public int getIconWidth() {
			return size;
		}

		@Override
		public int getIconHeight() {
			return size;
		}

		@Override
		public void paintIcon(Component c, Graphics g, int x, int y) {
			Graphics2D g2 = (Graphics2D) g.create();
			try {
				double transformScale = g2.getTransform().getScaleX();
				int deviceSize = Math.max(1, (int) Math.round(size * transformScale));
				g2.drawImage(image(deviceSize), x, y, size, size, null);
			} finally {
				g2.dispose();
			}
		}
	}
}
