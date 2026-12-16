package com.dsg.nexusmod.osgi;

public class Plugin {
	private final String pluginId;
	private final String version;
	private PluginState state;
	private final String description;
	private String homepage;
	private int ordem = 0;

	public Plugin(String pluginId, String version, PluginState state, String description) {
		this.pluginId = pluginId;
		this.version = version;
		this.state = state == null ? PluginState.UNKNOWN : state;
		this.description = description;
	}

	/**
	 * @deprecated use {@link #Plugin(String, String, PluginState, String)}.
	 */
	@Deprecated
	public Plugin(String pluginId, String versao, String state, String description) {
		this(pluginId, versao, PluginState.from(state), description);
	}

	public String getPluginId() {
		return pluginId;
	}

	public String version() {
		return version;
	}

	/**
	 * @deprecated use {@link #version()}.
	 */
	@Deprecated
	public String getVersao() {
		return version();
	}

	public PluginState state() {
		return state;
	}

	/**
	 * @deprecated use {@link #state()}.
	 */
	@Deprecated
	public String getState() {
		return state == null ? null : state.name();
	}

	public String getDescription() {
		return description;
	}

	public String getHomepage() {
		return homepage;
	}

	public void setHomepage(String homepage) {
		this.homepage = homepage;
	}

	/**
	 * @deprecated use the {@link PluginState} constructor; retained for
	 *             compatibility with legacy screens.
	 */
	@Deprecated
	public void setState(String state) {
		this.state = PluginState.from(state);
	}

	/**
	 * @deprecated order is assigned by the framework when dispatching extensions.
	 */
	@Deprecated
	public int getOrdem() {
		return ordem;
	}

	/**
	 * @deprecated order is assigned by the framework when dispatching extensions.
	 */
	@Deprecated
	public void setOrdem(int ordem) {
		this.ordem = ordem;
	}

	@Override
	public String toString() {
		return "Plugin [pluginId=" + pluginId + ", version=" + version + ", state=" + state + "]";
	}
}
