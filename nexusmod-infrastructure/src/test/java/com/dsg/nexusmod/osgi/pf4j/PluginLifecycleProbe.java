package com.dsg.nexusmod.osgi.pf4j;

import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/**
 * Helper de teste que contabiliza fases de ciclo de vida de um plugin fictício
 * em {@link System#getProperties()} para atravessar o classloader isolado do
 * PF4J.
 */
public final class PluginLifecycleProbe {

	public static final String LOAD = "load";
	public static final String START = "start";
	public static final String STOP = "stop";
	public static final String DISPOSE = "dispose";

	private static final String PREFIX = "nexusmod.lifecycle.probe.";

	/**
	 * Construtor privado para impedir instanciação; a classe expõe apenas métodos
	 * estáticos de apoio aos testes.
	 */
	private PluginLifecycleProbe() {
	}

	/**
	 * Agrega as contagens de fases do ciclo de vida de um plugin.
	 *
	 * @param load número de carregamentos observados
	 * @param start número de inicializações observadas
	 * @param stop número de paradas observadas
	 * @param dispose número de descartes observados
	 */
	public record Counts(int load, int start, int stop, int dispose) {
	}

	/**
	 * Incrementa de forma sincronizada o contador de uma fase para o plugin
	 * informado, armazenando o valor nas propriedades do sistema.
	 *
	 * @param pluginId identificador do plugin cuja fase será contabilizada
	 * @param phase nome da fase, como {@link #LOAD}, {@link #START}, {@link #STOP} ou
	 * {@link #DISPOSE}
	 */
	public static void record(String pluginId, String phase) {
		Properties props = System.getProperties();
		synchronized (props) {
			String key = key(pluginId, phase);
			int current = parse(props.getProperty(key));
			props.setProperty(key, String.valueOf(current + 1));
		}
	}

	/**
	 * Lê a contagem atual de uma fase específica do plugin.
	 *
	 * @param pluginId identificador do plugin consultado
	 * @param phase nome da fase consultada
	 * @return número de ocorrências registradas ou zero quando ausente/inválido
	 */
	public static int count(String pluginId, String phase) {
		Properties props = System.getProperties();
		synchronized (props) {
			return parse(props.getProperty(key(pluginId, phase)));
		}
	}

	/**
	 * Retorna, de uma só vez, as contagens das quatro fases principais de um plugin.
	 *
	 * @param pluginId identificador do plugin consultado
	 * @return um {@link Counts} com os valores de {@code load}, {@code start},
	 * {@code stop} e {@code dispose}
	 */
	public static Counts counts(String pluginId) {
		return new Counts(count(pluginId, LOAD), count(pluginId, START),
				count(pluginId, STOP), count(pluginId, DISPOSE));
	}

	/**
	 * Remove todos os contadores registrados para o plugin informado.
	 *
	 * @param pluginId identificador do plugin cujos contadores serão limpos
	 */
	public static void reset(String pluginId) {
		Properties props = System.getProperties();
		synchronized (props) {
			String prefix = key(pluginId, "");
			List<String> keys = new ArrayList<>();
			for (String name : props.stringPropertyNames()) {
				if (name.startsWith(prefix)) {
					keys.add(name);
				}
			}
			for (String name : keys) {
				props.remove(name);
			}
		}
	}

	/**
	 * Remove todos os contadores de todos os plugins registrados por esta sonda.
	 */
	public static void resetAll() {
		Properties props = System.getProperties();
		synchronized (props) {
			List<String> keys = new ArrayList<>();
			for (String name : props.stringPropertyNames()) {
				if (name.startsWith(PREFIX)) {
					keys.add(name);
				}
			}
			for (String name : keys) {
				props.remove(name);
			}
		}
	}

	/**
	 * Monta a chave usada nas propriedades do sistema para um plugin e fase.
	 *
	 * @param pluginId identificador do plugin; {@code null} é tratado como vazio
	 * @param phase nome da fase
	 * @return chave completa com o prefixo da sonda
	 */
	private static String key(String pluginId, String phase) {
		return PREFIX + (pluginId == null ? "" : pluginId) + "." + phase;
	}

	/**
	 * Converte o valor textual de um contador em inteiro, tratando valores ausentes,
	 * vazios ou inválidos como zero.
	 *
	 * @param value valor textual lido das propriedades do sistema
	 * @return inteiro correspondente ou zero em caso de ausência ou formato inválido
	 */
	private static int parse(String value) {
		if (value == null || value.isBlank()) {
			return 0;
		}
		try {
			return Integer.parseInt(value);
		} catch (NumberFormatException e) {
			return 0;
		}
	}
}
