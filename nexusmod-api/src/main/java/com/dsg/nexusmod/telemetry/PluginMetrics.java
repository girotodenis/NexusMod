package com.dsg.nexusmod.telemetry;

/**
 * Métricas de um plugin carregado no runtime.
 *
 * @param pluginId   identificador do plugin; obrigatório
 * @param version    versão instalada; pode ser vazia
 * @param state      estado no runtime (ex.: {@code STARTED}); pode ser vazio
 * @param disabled   se o plugin está marcado como desativado
 * @param extensions quantidade de extensões registradas
 */
public record PluginMetrics(String pluginId, String version, String state, boolean disabled, int extensions) {

	/**
	 * Valida o identificador e normaliza campos opcionais.
	 */
	public PluginMetrics {
		if (pluginId == null || pluginId.isBlank()) {
			throw new IllegalArgumentException("pluginId não pode ser vazio");
		}
		version = version == null ? "" : version;
		state = state == null ? "" : state;
		extensions = Math.max(0, extensions);
	}
}
