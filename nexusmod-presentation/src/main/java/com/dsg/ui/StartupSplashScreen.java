package com.dsg.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.lang.reflect.InvocationTargetException;
import java.util.Objects;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JWindow;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.ui.icons.AppLogo;
import com.formdev.flatlaf.FlatDarculaLaf;

/**
 * Splash screen exibida durante a inicialização da aplicação.
 *
 * <p>A janela é criada e atualizada exclusivamente na EDT; métodos públicos
 * podem ser chamados de qualquer thread e fazem o despacho necessário. Em
 * ambientes headless (testes/CI) todas as operações viram no-op.</p>
 */
public final class StartupSplashScreen {

	private static final Logger log = LoggerFactory.getLogger(StartupSplashScreen.class);

	private static final int WIDTH = 420;
	private static final int HEIGHT = 220;
	private static final Color BACKGROUND = new Color(0x1E1F22);
	private static final Color FOREGROUND = new Color(0xE6E6E6);
	private static final Color MUTED = new Color(0xA0A4AA);
	private static final Color ACCENT = new Color(0x4C8BF5);

	private JWindow window;
	private JLabel statusLabel;
	private JProgressBar progressBar;
	private volatile boolean closed;
	private volatile int lastPercent = Integer.MIN_VALUE;
	private volatile String lastMessage;

	/**
	 * Cria e exibe a splash screen de forma síncrona na EDT.
	 *
	 * @param message mensagem inicial de status; pode ser nula
	 */
	public void show(String message) {
		if (GraphicsEnvironment.isHeadless() || window != null) {
			return;
		}
		runOnEdtSync(() -> {
			if (window != null) {
				return;
			}
			try {
				FlatDarculaLaf.setup();
			} catch (Exception e) {
				log.debug("Não foi possível aplicar o tema na splash screen", e);
			}

			JPanel content = new JPanel(new BorderLayout());
			content.setBackground(BACKGROUND);
			content.setBorder(BorderFactory.createCompoundBorder(
					BorderFactory.createLineBorder(new Color(0x3C3F41)),
					BorderFactory.createEmptyBorder(24, 28, 22, 28)));

			JLabel title = new JLabel("NexusMod");
			title.setForeground(FOREGROUND);
			title.setFont(title.getFont().deriveFont(Font.BOLD, 28f));

			JLabel subtitle = new JLabel("Plataforma modular de plugins");
			subtitle.setForeground(MUTED);
			subtitle.setFont(subtitle.getFont().deriveFont(Font.PLAIN, 12f));

			JLabel logo = new JLabel(AppLogo.icon(60));

			JPanel header = new JPanel(new GridBagLayout());
			header.setOpaque(false);
			GridBagConstraints logoGbc = new GridBagConstraints();
			logoGbc.gridx = 0;
			logoGbc.gridy = 0;
			logoGbc.gridheight = 2;
			logoGbc.anchor = GridBagConstraints.WEST;
			logoGbc.insets = new Insets(0, 0, 0, 16);
			header.add(logo, logoGbc);
			GridBagConstraints hgbc = new GridBagConstraints();
			hgbc.gridx = 1;
			hgbc.gridy = 0;
			hgbc.anchor = GridBagConstraints.WEST;
			header.add(title, hgbc);
			hgbc.gridy = 1;
			hgbc.insets = new Insets(2, 0, 0, 0);
			header.add(subtitle, hgbc);

			statusLabel = new JLabel(Objects.requireNonNullElse(message, "Iniciando..."));
			statusLabel.setForeground(FOREGROUND);
			statusLabel.setFont(statusLabel.getFont().deriveFont(Font.PLAIN, 12f));
			statusLabel.setHorizontalAlignment(SwingConstants.LEFT);
			statusLabel.setPreferredSize(new Dimension(WIDTH - 56, 20));

			progressBar = new JProgressBar(0, 100);
			progressBar.setValue(0);
			progressBar.setStringPainted(false);
			progressBar.setForeground(ACCENT);
			progressBar.setBackground(new Color(0x2B2D30));
			progressBar.setBorderPainted(false);
			progressBar.setPreferredSize(new Dimension(WIDTH - 56, 8));

			JPanel footer = new JPanel(new BorderLayout(0, 10));
			footer.setOpaque(false);
			footer.add(statusLabel, BorderLayout.NORTH);
			footer.add(progressBar, BorderLayout.CENTER);

			content.add(header, BorderLayout.CENTER);
			content.add(footer, BorderLayout.SOUTH);

			window = new JWindow();
			window.setContentPane(content);
			window.setSize(WIDTH, HEIGHT);
			window.setLocationRelativeTo(null);
			window.setAlwaysOnTop(true);
			window.setVisible(true);
		});
	}

	/**
	 * Atualiza o progresso e a mensagem da splash screen.
	 *
	 * @param percent percentual de 0 a 100; valor negativo atualiza apenas a
	 *                mensagem
	 * @param message mensagem de status; pode ser nula para manter a atual
	 */
	public void update(int percent, String message) {
		if (GraphicsEnvironment.isHeadless() || closed) {
			return;
		}
		int clamped = percent < 0 ? -1 : Math.max(0, Math.min(100, percent));
		if (clamped == lastPercent && Objects.equals(message, lastMessage)) {
			return;
		}
		lastPercent = clamped;
		lastMessage = message;
		SwingUtilities.invokeLater(() -> {
			if (window == null || closed) {
				return;
			}
			if (clamped >= 0) {
				progressBar.setValue(clamped);
			}
			if (message != null && !message.isBlank()) {
				statusLabel.setText(message);
			}
		});
	}

	/**
	 * Fecha e descarta a splash screen. Idempotente e seguro para chamar de
	 * qualquer thread.
	 */
	public void close() {
		if (GraphicsEnvironment.isHeadless()) {
			return;
		}
		closed = true;
		runOnEdtSync(() -> {
			if (window != null) {
				window.setVisible(false);
				window.dispose();
				window = null;
			}
		});
	}

	private static void runOnEdtSync(Runnable task) {
		if (SwingUtilities.isEventDispatchThread()) {
			task.run();
			return;
		}
		try {
			SwingUtilities.invokeAndWait(task);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		} catch (InvocationTargetException e) {
			log.error("Erro ao atualizar a splash screen", e.getCause());
		}
	}
}
