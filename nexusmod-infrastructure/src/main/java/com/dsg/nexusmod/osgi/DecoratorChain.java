package com.dsg.nexusmod.osgi;

import com.dsg.nexusmod.telemetry.TelemetryPluginInstallService;
import com.dsg.nexusmod.telemetry.TelemetryPluginUpdateService;
import com.dsg.nexusmod.telemetry.TelemetryPort;
import com.dsg.nexusmod.updates.LoggingPluginUpdateService;
import com.dsg.nexusmod.updates.PluginUpdateService;
import com.dsg.nexusmod.updates.RetryingPluginUpdateService;

/**
 * Fábrica utilitária que monta a cadeia padrão de decorators
 * {@code Retrying -> Logging -> real} para os serviços de instalação e de
 * atualização de plugins.
 * <p>
 * A ordem importa: a camada externa ({@link RetryingPluginInstallService} ou
 * {@code RetryingPluginUpdateService}) repete a operação em falhas
 * transitórias de runtime, e cada tentativa atravessa a camada de log
 * ({@link LoggingPluginInstallService} ou {@code LoggingPluginUpdateService})
 * antes de chegar à implementação real. Assim, todas as tentativas ficam
 * registradas nos logs e o comportamento real não é alterado.
 * <p>
 * A classe é utilitária e não instanciável; os métodos são estáticos e não
 * mantêm estado, sendo seguros para chamada concorrente desde que o serviço
 * real seja seguro.
 *
 * @see RetryingPluginInstallService
 * @see LoggingPluginInstallService
 */
public final class DecoratorChain {

	/**
	 * Construtor privado que impede a instanciação da classe utilitária.
	 */
	private DecoratorChain() {
	}

	/**
	 * Envolve um {@link PluginInstallService} real com as camadas de log e de
	 * retry, na ordem {@code Retrying -> Logging -> real}.
	 *
	 * @param real serviço de instalação concreto a ser decorado; não deve ser
	 *             {@code null}
	 * @return serviço decorado com retry e log
	 * @throws IllegalArgumentException se o serviço real rejeitar um delegate
	 *                                  nulo
	 * @see RetryingPluginInstallService
	 * @see LoggingPluginInstallService
	 */
	public static PluginInstallService wrap(PluginInstallService real) {
		return wrap(real, null);
	}

	/**
	 * Envolve um {@link PluginInstallService} real com telemetria, log e retry,
	 * na ordem {@code Telemetry -> Retrying -> Logging -> real}. A telemetria
	 * fica na camada mais externa para não duplicar eventos em retentativas.
	 *
	 * @param real      serviço de instalação concreto a ser decorado; não deve
	 *                  ser {@code null}
	 * @param telemetry porta de telemetria do host; {@code null} mantém a cadeia
	 *                  sem telemetria
	 * @return serviço decorado
	 */
	public static PluginInstallService wrap(PluginInstallService real, TelemetryPort telemetry) {
		PluginInstallService base = new RetryingPluginInstallService(new LoggingPluginInstallService(real));
		if (telemetry == null || telemetry == TelemetryPort.noop()) {
			return base;
		}
		return new TelemetryPluginInstallService(base, telemetry);
	}

	/**
	 * Envolve um {@link PluginUpdateService} real com as camadas de log e de
	 * retry, na ordem {@code Retrying -> Logging -> real}.
	 *
	 * @param real serviço de atualização concreto a ser decorado; não deve ser
	 *             {@code null}
	 * @return serviço decorado com retry e log
	 * @throws NullPointerException se o serviço real for {@code null}
	 * @see RetryingPluginUpdateService
	 * @see LoggingPluginUpdateService
	 */
	public static PluginUpdateService wrap(PluginUpdateService real) {
		return wrap(real, null);
	}

	/**
	 * Envolve um {@link PluginUpdateService} real com telemetria, log e retry,
	 * na ordem {@code Telemetry -> Retrying -> Logging -> real}.
	 *
	 * @param real      serviço de atualização concreto a ser decorado; não deve
	 *                  ser {@code null}
	 * @param telemetry porta de telemetria do host; {@code null} mantém a cadeia
	 *                  sem telemetria
	 * @return serviço decorado
	 */
	public static PluginUpdateService wrap(PluginUpdateService real, TelemetryPort telemetry) {
		PluginUpdateService base = new RetryingPluginUpdateService(new LoggingPluginUpdateService(real));
		if (telemetry == null || telemetry == TelemetryPort.noop()) {
			return base;
		}
		return new TelemetryPluginUpdateService(base, telemetry);
	}
}
