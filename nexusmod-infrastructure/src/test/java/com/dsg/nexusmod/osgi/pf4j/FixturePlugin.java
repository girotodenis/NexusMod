package com.dsg.nexusmod.osgi.pf4j;

import org.pf4j.Plugin;
import org.pf4j.PluginWrapper;

/**
 * Plugin PF4J mínimo usado como classe {@code plugin.class} nos JARs montados pelos testes. Não
 * adiciona comportamento além do ciclo de vida padrão herdado de {@link Plugin}.
 */
public class FixturePlugin extends Plugin {

	/**
	 * Cria o plugin associado ao wrapper fornecido pelo PF4J.
	 *
	 * @param wrapper wrapper PF4J que representa o plugin carregado
	 */
	public FixturePlugin(PluginWrapper wrapper) {
		super(wrapper);
	}
}
