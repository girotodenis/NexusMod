package com.dsg.nexusmod.osgi;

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
		return new RetryingPluginInstallService(new LoggingPluginInstallService(real));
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
		return new RetryingPluginUpdateService(new LoggingPluginUpdateService(real));
	}
}
