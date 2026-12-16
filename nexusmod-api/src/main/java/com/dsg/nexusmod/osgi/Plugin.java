package com.dsg.nexusmod.osgi;

/**
 * Representação de um plugin gerenciado pelo host.
 *
 * <p>Modelo simples com identificador, versão, estado de ciclo de vida
 * ({@link PluginState}), descrição e homepage. Instâncias são criadas pelo
 * repositório/carregador de plugins a partir do descritor do jar ou dos
 * metadados do PF4J e expostas nas consultas de
 * {@link PluginRepository#bundles()} e
 * {@link PluginRepository#availablePlugins()}.</p>
 *
 * <p>A classe é mutável quanto ao estado, homepage e ordem, mas não é
 * sincronizada; alterações de estado feitas pelo host e leituras feitas pela
 * UI devem idealmente ocorrer na mesma thread ou com sincronização externa.</p>
 *
 * @see PluginRepository
 * @see PluginState
 */
public class Plugin {
	/** Identificador único do plugin. */
	private final String pluginId;
	/** Versão declarada do plugin. */
	private final String version;
	/** Estado atual de ciclo de vida do plugin. */
	private PluginState state;
	/** Descrição textual do plugin. */
	private final String description;
	/** URL da página inicial/documentação do plugin. */
	private String homepage;
	/** Ordem de exibição herdada; mantida apenas por compatibilidade. */
	private int ordem = 0;

	/**
	 * Cria a representação de um plugin.
	 *
	 * @param pluginId    identificador único do plugin
	 * @param version     versão do plugin
	 * @param state       estado de ciclo de vida; se {@code null}, assume
	 *                    {@link PluginState#UNKNOWN}
	 * @param description descrição textual do plugin
	 */
	public Plugin(String pluginId, String version, PluginState state, String description) {
		this.pluginId = pluginId;
		this.version = version;
		this.state = state == null ? PluginState.UNKNOWN : state;
		this.description = description;
	}

	/**
	 * Cria a representação de um plugin a partir do estado em texto.
	 *
	 * @param pluginId    identificador único do plugin
	 * @param versao      versão do plugin
	 * @param state       nome textual do estado; convertido via
	 *                    {@link PluginState#from(String)}
	 * @param description descrição textual do plugin
	 * @deprecated use {@link #Plugin(String, String, PluginState, String)}.
	 */
	@Deprecated
	public Plugin(String pluginId, String versao, String state, String description) {
		this(pluginId, versao, PluginState.from(state), description);
	}

	/**
	 * Retorna o identificador do plugin.
	 *
	 * @return identificador do plugin
	 */
	public String getPluginId() {
		return pluginId;
	}

	/**
	 * Retorna a versão do plugin.
	 *
	 * @return versão declarada
	 */
	public String version() {
		return version;
	}

	/**
	 * Retorna a versão do plugin, mantido para compatibilidade.
	 *
	 * @return versão declarada
	 * @deprecated use {@link #version()}.
	 */
	@Deprecated
	public String getVersao() {
		return version();
	}

	/**
	 * Retorna o estado atual de ciclo de vida do plugin.
	 *
	 * @return estado do plugin
	 */
	public PluginState state() {
		return state;
	}

	/**
	 * Retorna o nome textual do estado atual do plugin.
	 *
	 * @return nome do estado ou {@code null} se o estado for nulo
	 * @deprecated use {@link #state()}.
	 */
	@Deprecated
	public String getState() {
		return state == null ? null : state.name();
	}

	/**
	 * Retorna a descrição do plugin.
	 *
	 * @return descrição textual
	 */
	public String getDescription() {
		return description;
	}

	/**
	 * Retorna a URL da homepage do plugin.
	 *
	 * @return URL da homepage ou {@code null} se não definida
	 */
	public String getHomepage() {
		return homepage;
	}

	/**
	 * Define a URL da homepage do plugin.
	 *
	 * @param homepage URL da homepage
	 */
	public void setHomepage(String homepage) {
		this.homepage = homepage;
	}

	/**
	 * Atualiza o estado do plugin a partir de seu nome textual.
	 *
	 * @param state nome textual do estado; convertido via
	 *              {@link PluginState#from(String)}
	 * @deprecated use the {@link PluginState} constructor; retained for
	 *             compatibility with legacy screens.
	 */
	@Deprecated
	public void setState(String state) {
		this.state = PluginState.from(state);
	}

	/**
	 * Retorna a ordem de exibição herdada do plugin.
	 *
	 * @return ordem atribuída
	 * @deprecated order is assigned by the framework when dispatching extensions.
	 */
	@Deprecated
	public int getOrdem() {
		return ordem;
	}

	/**
	 * Define a ordem de exibição herdada do plugin.
	 *
	 * @param ordem nova ordem
	 * @deprecated order is assigned by the framework when dispatching extensions.
	 */
	@Deprecated
	public void setOrdem(int ordem) {
		this.ordem = ordem;
	}

	/**
	 * Devolve uma representação textual com id, versão e estado do plugin.
	 *
	 * @return string descritiva do plugin
	 */
	@Override
	public String toString() {
		return "Plugin [pluginId=" + pluginId + ", version=" + version + ", state=" + state + "]";
	}
}
