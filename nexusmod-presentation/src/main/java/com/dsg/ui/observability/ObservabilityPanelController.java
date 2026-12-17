package com.dsg.ui.observability;

import javax.swing.JPanel;

import com.dsg.nexusmod.application.PluginManagementUseCase;
import com.dsg.nexusmod.controller.ControllerContent;
import com.dsg.nexusmod.controller.UiHost;
import com.dsg.nexusmod.telemetry.TelemetryStatusProvider;
import com.dsg.nexusmod.ui.lifecycle.OnChange;
import com.dsg.nexusmod.ui.lifecycle.OnDispose;
import com.dsg.nexusmod.ui.lifecycle.OnHide;

/**
 * Controller do painel lateral flutuante de observabilidade.
 *
 * <p>Fornece o {@link ObservabilityPanel} como conteúdo do painel lateral e
 * coordena o timer de métricas com o ciclo de vida do host: inicia no
 * {@code @OnChange} (a cada exibição) e interrompe no {@code @OnHide} e no
 * {@code @OnDispose}.</p>
 */
public class ObservabilityPanelController implements ControllerContent<JPanel> {

	/** Caso de uso de gerenciamento de plugins usado pelas métricas. */
	private final PluginManagementUseCase osgiService;
	/** Provedor opcional de status de telemetria. */
	private final TelemetryStatusProvider telemetryStatusProvider;
	/** Painel de métricas criado sob demanda. */
	private ObservabilityPanel panel;

	/**
	 * Cria o controller do painel de observabilidade.
	 *
	 * @param osgiService caso de uso de gerenciamento de plugins
	 */
	public ObservabilityPanelController(PluginManagementUseCase osgiService) {
		this(osgiService, null);
	}

	/**
	 * Cria o controller do painel de observabilidade com status de telemetria.
	 *
	 * @param osgiService             caso de uso de gerenciamento de plugins
	 * @param telemetryStatusProvider provedor de status de telemetria; pode ser {@code null}
	 */
	public ObservabilityPanelController(PluginManagementUseCase osgiService,
			TelemetryStatusProvider telemetryStatusProvider) {
		this.osgiService = osgiService;
		this.telemetryStatusProvider = telemetryStatusProvider;
	}

	/**
	 * Devolve o painel de observabilidade, criando-o na primeira chamada.
	 *
	 * @return painel Swing com as métricas
	 */
	@Override
	public JPanel getPanel() {
		if (panel == null) {
			panel = new ObservabilityPanel(osgiService, telemetryStatusProvider);
		}
		return panel;
	}

	/**
	 * Inicia a atualização das métricas ao exibir o painel.
	 *
	 * @param contextApp host da UI injetado pelo dispatcher de ciclo de vida
	 */
	@OnChange
	public void onChange(UiHost contextApp) {
		getPanel();
		panel.start();
	}

	/**
	 * Interrompe a atualização das métricas ao ocultar o painel.
	 */
	@OnHide
	public void onHide() {
		if (panel != null) {
			panel.stop();
		}
	}

	/**
	 * Garante a liberação do timer ao descartar o controller.
	 */
	@OnDispose
	public void onDispose() {
		if (panel != null) {
			panel.stop();
		}
	}
}
