package com.dsg.nexusmod.telemetry;

import java.time.Duration;

import com.dsg.nexusmod.osgi.PluginServices;
import com.dsg.nexusmod.ui.SettingsService;

/**
 * Fachada de aplicação para o subsistema de telemetria, agregando o
 * {@link TelemetryHub} e a ligação com a configuração do host.
 *
 * <p>Usada pelo bootstrap para montar decorators e pontos de extensão sem
 * conhecer detalhes internos do hub. É segura para uso concorrente porque
 * delega ao hub e mantém apenas referências imutáveis.</p>
 */
public final class TelemetryService implements TelemetryStatusProvider, AutoCloseable {

	private final TelemetryHub hub;
	private final SettingsService settings;

	/**
	 * Cria a fachada sobre um hub.
	 *
	 * @param hub      hub de telemetria; não pode ser nulo
	 * @param settings serviço de configurações para recarregar a configuração;
	 *                 pode ser nulo
	 */
	public TelemetryService(TelemetryHub hub, SettingsService settings) {
		if (hub == null) {
			throw new IllegalArgumentException("hub não pode ser nulo");
		}
		this.hub = hub;
		this.settings = settings;
	}

	/**
	 * Retorna o hub subjacente.
	 *
	 * @return hub de telemetria
	 */
	public TelemetryHub hub() {
		return hub;
	}

	/**
	 * Inicia o hub. Idempotente.
	 */
	public void start() {
		hub.start();
	}

	/**
	 * Recarrega a configuração efetiva a partir do {@link SettingsService}.
	 */
	public void reloadConfig() {
		if (settings != null) {
			hub.setConfig(TelemetryConfig.load(settings));
		}
	}

	/**
	 * Retorna a porta de produção do host.
	 *
	 * @return porta de telemetria do host
	 */
	public TelemetryPort hostPort() {
		return hub.hostPort();
	}

	/**
	 * Retorna a porta de produção de um plugin.
	 *
	 * @param pluginId identificador do plugin
	 * @param sessionId identificador da sessão do plugin
	 * @return porta de telemetria vinculada ao plugin
	 * @see PluginServices#telemetry()
	 */
	public TelemetryPort producerPort(String pluginId, String sessionId) {
		return hub.producerPort(pluginId, sessionId);
	}

	@Override
	public TelemetryStatus status() {
		return hub.status();
	}

	/**
	 * Encerra o hub com o timeout configurado.
	 */
	@Override
	public void close() {
		hub.close();
	}

	/**
	 * Encerra o hub com o timeout informado.
	 *
	 * @param timeout prazo máximo de drenagem
	 */
	public void close(Duration timeout) {
		hub.close(timeout);
	}
}
