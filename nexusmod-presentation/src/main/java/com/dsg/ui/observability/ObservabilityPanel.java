package com.dsg.ui.observability;

import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.RuntimeMXBean;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.Timer;

import com.dsg.nexusmod.application.PluginManagementUseCase;
import com.dsg.nexusmod.telemetry.TelemetryStatus;
import com.dsg.nexusmod.telemetry.TelemetryStatusProvider;

/**
 * Painel de observabilidade da aplicação.
 *
 * <p>Exibe métricas da JVM obtidas por {@link ManagementFactory}
 * ({@link MemoryMXBean} e {@link RuntimeMXBean}) e do runtime de plugins:
 * memória heap e não-heap, threads ativas, uptime, processadores disponíveis e
 * quantidade de bundles/plugins carregados via
 * {@link PluginManagementUseCase#bundles()}.</p>
 *
 * <p>O painel não coleta métricas continuamente por conta própria: o dono do
 * ciclo de vida ({@link ObservabilityPanelController}) chama {@link #start()}
 * ao exibir o painel e {@link #stop()} ao ocultá-lo. Enquanto ativo, um
 * {@link javax.swing.Timer} (executado na EDT do Swing) atualiza os rótulos a
 * cada 2 segundos, sem iniciar threads adicionais.</p>
 */
public class ObservabilityPanel extends JPanel {

	/** Identificador de versão para serialização Swing. */
	private static final long serialVersionUID = 1L;

	/** Caso de uso consultado para contar os bundles carregados. */
	private final PluginManagementUseCase osgiService;
	/** Provedor opcional de status do hub de telemetria. */
	private final TelemetryStatusProvider telemetryStatusProvider;
	/** Rótulo da memória heap usada/máxima. */
	private final JLabel heapLabel = new JLabel();
	/** Rótulo da memória não-heap usada/máxima. */
	private final JLabel nonHeapLabel = new JLabel();
	/** Rótulo da contagem de threads ativas. */
	private final JLabel threadsLabel = new JLabel();
	/** Rótulo do tempo de atividade da JVM. */
	private final JLabel uptimeLabel = new JLabel();
	/** Rótulo da quantidade de processadores disponíveis. */
	private final JLabel cpusLabel = new JLabel();
	/** Rótulo da quantidade de plugins carregados. */
	private final JLabel pluginsLabel = new JLabel();
	/** Rótulo do status do subsistema de telemetria. */
	private final JLabel telemetryLabel = new JLabel();
	/** Timer Swing que atualiza as métricas; {@code null} enquanto parado. */
	private Timer timer;

	/**
	 * Cria o painel de observabilidade montando as linhas de rótulos na EDT.
	 *
	 * <p>A coleta só é iniciada depois, por {@link #start()}.</p>
	 *
	 * @param osgiService caso de uso de gerenciamento de plugins
	 */
	public ObservabilityPanel(PluginManagementUseCase osgiService) {
		this(osgiService, null);
	}

	/**
	 * Cria o painel de observabilidade com acesso opcional ao status de
	 * telemetria.
	 *
	 * @param osgiService            caso de uso de gerenciamento de plugins
	 * @param telemetryStatusProvider provedor de status de telemetria; pode ser {@code null}
	 */
	public ObservabilityPanel(PluginManagementUseCase osgiService, TelemetryStatusProvider telemetryStatusProvider) {
		this.osgiService = osgiService;
		this.telemetryStatusProvider = telemetryStatusProvider;
		setLayout(new GridBagLayout());
		setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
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
		addRow(gbc, 6, "Telemetria:", telemetryLabel);
	}

	/**
	 * Adiciona uma linha composta por rótulo descritivo e valor à grade.
	 *
	 * @param gbc restrições de grade reutilizadas (mutadas a cada chamada)
	 * @param row índice da linha na grade
	 * @param label texto fixo da coluna esquerda
	 * @param value componente que exibe o valor na coluna direita
	 */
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

	/**
	 * Inicia a atualização periódica das métricas na EDT.
	 *
	 * <p>Faz uma coleta imediata e agenda um {@link Timer} Swing de 2 segundos. Se
	 * o timer já estiver ativo, a chamada não tem efeito.</p>
	 */
	public void start() {
		if (timer != null) {
			return;
		}
		refresh();
		timer = new Timer(2000, e -> refresh());
		timer.start();
	}

	/**
	 * Interrompe a atualização periódica das métricas.
	 *
	 * <p>Pode ser chamado mesmo sem timer ativo; é seguro invocar mais de uma
	 * vez.</p>
	 */
	public void stop() {
		if (timer != null) {
			timer.stop();
			timer = null;
		}
	}

	/**
	 * Coleta as métricas atuais e atualiza os rótulos na EDT.
	 *
	 * <p>Valores máximos não definidos ({@code -1}) são apresentados como
	 * {@code "indefinido"} ou reaproveitam o valor usado. Conta bundles por
	 * {@code osgiService.bundles().size()}.</p>
	 */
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
		telemetryLabel.setText(formatTelemetryStatus());
	}

	/**
	 * Formata o status de telemetria para exibição. Tolera ausência do provedor
	 * ou falhas na consulta.
	 *
	 * @return texto do rótulo de telemetria
	 */
	private String formatTelemetryStatus() {
		if (telemetryStatusProvider == null) {
			return "não configurada";
		}
		try {
			TelemetryStatus status = telemetryStatusProvider.status();
			if (status == null) {
				return "indisponível";
			}
			long published = status.publishedAudit() + status.publishedMetrics();
			StringBuilder text = new StringBuilder()
					.append(status.activeExporters()).append(" exportador(es)")
					.append(" · ").append(published).append(" publicados")
					.append(" · ").append(status.dropped()).append(" descartados")
					.append(" · ").append(status.failures()).append(" falhas");
			if (status.quarantinedExporters() > 0) {
				text.append(" · ").append(status.quarantinedExporters()).append(" em quarentena");
			}
			return text.toString();
		} catch (RuntimeException e) {
			return "indisponível";
		}
	}

	/**
	 * Formata uma quantidade de bytes em megabytes com uma casa decimal.
	 *
	 * @param bytes valor em bytes
	 * @return texto no formato {@code "12.3 MB"}
	 */
	private String mb(long bytes) {
		return String.format("%.1f MB", bytes / 1024.0 / 1024.0);
	}

	/**
	 * Formata o uptime da JVM em dias, horas, minutos e segundos.
	 *
	 * @param millis tempo de atividade em milissegundos
	 * @return texto no formato {@code "1d 02:03:04"}
	 */
	private String formatUptime(long millis) {
		long totalSeconds = millis / 1000;
		long days = totalSeconds / 86400;
		long hours = (totalSeconds % 86400) / 3600;
		long minutes = (totalSeconds % 3600) / 60;
		long seconds = totalSeconds % 60;
		return String.format("%dd %02d:%02d:%02d", days, hours, minutes, seconds);
	}
}
