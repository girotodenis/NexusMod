package com.dsg.ui.settings;

import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.RuntimeMXBean;

import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.Timer;

import com.dsg.nexusmod.application.PluginManagementUseCase;

/**
 * Seção de métricas da JVM e dos plugins carregados.
 */
public class SystemMetricsSection extends JPanel {

	private static final long serialVersionUID = 1L;

	private final PluginManagementUseCase osgiService;
	private final JLabel heapLabel = new JLabel();
	private final JLabel nonHeapLabel = new JLabel();
	private final JLabel threadsLabel = new JLabel();
	private final JLabel uptimeLabel = new JLabel();
	private final JLabel cpusLabel = new JLabel();
	private final JLabel pluginsLabel = new JLabel();
	private Timer timer;

	public SystemMetricsSection(PluginManagementUseCase osgiService) {
		this.osgiService = osgiService;
		setLayout(new GridBagLayout());
		GridBagConstraints gbc = new GridBagConstraints();
		gbc.insets = new Insets(6, 6, 6, 6);
		gbc.anchor = GridBagConstraints.WEST;
		gbc.fill = GridBagConstraints.HORIZONTAL;

		addRow(gbc, 0, "Memória heap:", heapLabel);
		addRow(gbc, 1, "Memória não-heap:", nonHeapLabel);
		addRow(gbc, 2, "Threads ativas:", threadsLabel);
		addRow(gbc, 3, "Uptime:", uptimeLabel);
		addRow(gbc, 4, "Processadores:", cpusLabel);
		addRow(gbc, 5, "Plugins carregados:", pluginsLabel);
	}

	private void addRow(GridBagConstraints gbc, int row, String label, JLabel value) {
		gbc.gridx = 0;
		gbc.gridy = row;
		gbc.weightx = 0;
		gbc.fill = GridBagConstraints.NONE;
		add(new JLabel(label), gbc);

		gbc.gridx = 1;
		gbc.gridy = row;
		gbc.weightx = 1.0;
		gbc.fill = GridBagConstraints.HORIZONTAL;
		add(value, gbc);
	}

	public void start() {
		if (timer != null) {
			return;
		}
		refresh();
		timer = new Timer(2000, e -> refresh());
		timer.start();
	}

	public void stop() {
		if (timer != null) {
			timer.stop();
			timer = null;
		}
	}

	private void refresh() {
		MemoryMXBean memory = ManagementFactory.getMemoryMXBean();
		RuntimeMXBean runtime = ManagementFactory.getRuntimeMXBean();

		long heapUsed = memory.getHeapMemoryUsage().getUsed();
		long heapMax = memory.getHeapMemoryUsage().getMax();
		long nonHeapUsed = memory.getNonHeapMemoryUsage().getUsed();
		long nonHeapMax = memory.getNonHeapMemoryUsage().getMax();

		heapLabel.setText(String.format("%s / %s (máx %s)", mb(heapUsed), mb(heapMax == -1 ? heapUsed : heapMax),
				heapMax == -1 ? "indefinido" : mb(heapMax)));
		nonHeapLabel.setText(String.format("%s / %s", mb(nonHeapUsed), nonHeapMax == -1 ? "indefinido" : mb(nonHeapMax)));
		threadsLabel.setText(String.valueOf(Thread.activeCount()));
		uptimeLabel.setText(formatUptime(runtime.getUptime()));
		cpusLabel.setText(String.valueOf(Runtime.getRuntime().availableProcessors()));
		pluginsLabel.setText(String.valueOf(osgiService.bundles().size()));
	}

	private String mb(long bytes) {
		return String.format("%.1f MB", bytes / 1024.0 / 1024.0);
	}

	private String formatUptime(long millis) {
		long totalSeconds = millis / 1000;
		long days = totalSeconds / 86400;
		long hours = (totalSeconds % 86400) / 3600;
		long minutes = (totalSeconds % 3600) / 60;
		long seconds = totalSeconds % 60;
		return String.format("%dd %02d:%02d:%02d", days, hours, minutes, seconds);
	}
}
