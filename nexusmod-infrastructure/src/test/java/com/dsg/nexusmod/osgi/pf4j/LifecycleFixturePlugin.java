package com.dsg.nexusmod.osgi.pf4j;

import org.pf4j.Plugin;
import org.pf4j.PluginWrapper;

/**
 * Plugin PF4J de fixture que registra as transições de ciclo de vida ({@code LOAD}, {@code START} e
 * {@code STOP}) no {@link PluginLifecycleProbe}.
 *
 * <p>Usado pelos testes de ciclo de vida e vazamento para verificar a sequência de chamadas feitas
 * pelo adaptador.</p>
 */
public class LifecycleFixturePlugin extends Plugin {

	/** Identificador padrão do plugin fictício de ciclo de vida. */
	public static final String PLUGIN_ID = "lifecycle-demo";

	/**
	 * Cria o plugin e registra imediatamente o evento de carga no probe.
	 *
	 * @param wrapper wrapper PF4J associado ao plugin
	 */
	public LifecycleFixturePlugin(PluginWrapper wrapper) {
		super(wrapper);
		PluginLifecycleProbe.record(pluginId(wrapper), PluginLifecycleProbe.LOAD);
	}

	/**
	 * Inicia o plugin e registra o evento {@code START} no probe.
	 */
	@Override
	public void start() {
		PluginLifecycleProbe.record(pluginId(getWrapper()), PluginLifecycleProbe.START);
	}

	/**
	 * Para o plugin e registra o evento {@code STOP} no probe.
	 */
	@Override
	public void stop() {
		PluginLifecycleProbe.record(pluginId(getWrapper()), PluginLifecycleProbe.STOP);
	}

	/**
	 * Obtém o identificador do plugin a partir do wrapper, usando {@link #PLUGIN_ID} como
	 * alternativa quando o wrapper ou seu identificador estão ausentes.
	 *
	 * @param wrapper wrapper PF4J do plugin
	 * @return identificador do plugin
	 */
	private static String pluginId(PluginWrapper wrapper) {
		if (wrapper != null && wrapper.getPluginId() != null) {
			return wrapper.getPluginId();
		}
		return PLUGIN_ID;
	}
}
