package com.dsg.ui.settings;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.ui.SettingsContributor;
import com.dsg.nexusmod.ui.SettingsService;

/**
 * Testes de unidade do {@link PluginUpdateNotificationTracker}.
 * <p>
 * Valida que a notificação de atualização de plugin é registrada e exibida uma
 * única vez por versão, que versões mais novas voltam a notificar, que a
 * marcação é persistida entre instâncias e que falhas ou ausência do serviço de
 * configurações não impedem o funcionamento do rastreador.
 */
class PluginUpdateNotificationTrackerTest {


	/**
	 * Verifica a notificação única por versão e o disparo para versões futuras.
	 * <p>
	 * Cenário: rastreador com armazenamento em memória. Ação: consulta e marca a
	 * versão 2.0.0; consulta novamente a mesma versão e versões inferiores; depois
	 * consulta a versão 2.1.0 de dois plugins. Resultado esperado: notifica 2.0.0
	 * uma vez, passa a ignorar versões iguais ou menores, persiste {@code "2.0.0"}
	 * em {@code plugins.update.lastNotified.plugin-demo}, notifica 2.1.0 e mantém
	 * o controle por plugin.
	 */
	@Test
	void notificaUmaVezPorVersaoENotificaVersaoFutura() {
		StoringSettings settings = new StoringSettings();
		PluginUpdateNotificationTracker tracker = new PluginUpdateNotificationTracker(settings);

		assertTrue(tracker.shouldNotify("plugin-demo", "2.0.0"));
		tracker.markNotified("plugin-demo", "2.0.0");
		assertFalse(tracker.shouldNotify("plugin-demo", "2.0.0"));
		assertFalse(tracker.shouldNotify("plugin-demo", "1.9.0"));
		assertEquals("2.0.0", settings.get("system", "plugins.update.lastNotified.plugin-demo", ""));

		assertTrue(tracker.shouldNotify("plugin-demo", "2.1.0"));
		tracker.markNotified("plugin-demo", "2.1.0");
		assertFalse(tracker.shouldNotify("plugin-demo", "2.1.0"));
		assertTrue(tracker.shouldNotify("outro-plugin", "2.1.0"));
	}

	/**
	 * Verifica que a marcação de notificação é persistida entre instâncias.
	 * <p>
	 * Cenário: primeira instância marca 2.0.0 como notificada no armazenamento
	 * compartilhado. Ação: uma segunda instância é criada com o mesmo
	 * armazenamento e consulta as versões 2.0.0 e 2.0.1. Resultado esperado: não
	 * notifica 2.0.0, mas notifica 2.0.1.
	 */
	@Test
	void persisteMarcacaoEntreInstancias() {
		StoringSettings settings = new StoringSettings();
		PluginUpdateNotificationTracker first = new PluginUpdateNotificationTracker(settings);
		first.markNotified("plugin-demo", "2.0.0");

		PluginUpdateNotificationTracker second = new PluginUpdateNotificationTracker(settings);

		assertFalse(second.shouldNotify("plugin-demo", "2.0.0"));
		assertTrue(second.shouldNotify("plugin-demo", "2.0.1"));
	}

	/**
	 * Verifica que erros do {@link SettingsService} não impedem a notificação.
	 * <p>
	 * Cenário: serviço que lança {@link IllegalStateException} em leitura e
	 * escrita. Ação: consulta e marca 2.0.0, depois consulta 2.0.0 e 2.0.1.
	 * Resultado esperado: nenhuma exceção é propagada, a marcação vale em memória
	 * para a instância atual e uma versão maior volta a ser notificada.
	 */
	@Test
	void toleraErroDoSettingsServiceSemImpedirNotificacao() {
		SettingsService failing = new FailingSettingsService();
		PluginUpdateNotificationTracker tracker = new PluginUpdateNotificationTracker(failing);

		assertDoesNotThrow(() -> assertTrue(tracker.shouldNotify("plugin-demo", "2.0.0")));
		assertDoesNotThrow(() -> tracker.markNotified("plugin-demo", "2.0.0"));
		assertFalse(tracker.shouldNotify("plugin-demo", "2.0.0"));
		assertTrue(tracker.shouldNotify("plugin-demo", "2.0.1"));
	}

	/**
	 * Verifica que um serviço nulo faz o rastreador operar apenas em memória.
	 * <p>
	 * Cenário: rastreador construído com {@code null}. Ação: consulta e marca
	 * 2.0.0, depois consulta novamente. Resultado esperado: notifica antes da
	 * marcação e não notifica depois.
	 */
	@Test
	void aceitaServicoNuloUsandoApenasMemoria() {
		PluginUpdateNotificationTracker tracker = new PluginUpdateNotificationTracker(null);

		assertTrue(tracker.shouldNotify("plugin-demo", "2.0.0"));
		tracker.markNotified("plugin-demo", "2.0.0");
		assertFalse(tracker.shouldNotify("plugin-demo", "2.0.0"));
	}

	/**
	 * Implementação em memória de {@link SettingsService} que preserva os valores
	 * nos testes do rastreador.
	 */
	private static final class StoringSettings implements SettingsService {
		/** Mapa de valores por namespace de plugin e chave. */
		private final Map<String, Map<String, String>> values = new LinkedHashMap<>();

		/**
		 * Obtém um valor armazenado ou o padrão informado.
		 * @param pluginId namespace do plugin
		 * @param key chave da configuração
		 * @param defaultValue valor retornado quando ausente
		 * @return valor armazenado ou {@code defaultValue}
		 */
		@Override
		public String get(String pluginId, String key, String defaultValue) {
			Map<String, String> map = values.get(pluginId);
			if (map == null) {
				return defaultValue;
			}
			return map.getOrDefault(key, defaultValue);
		}

		/**
		 * Armazena um valor no namespace do plugin.
		 * @param pluginId namespace do plugin
		 * @param key chave da configuração
		 * @param value valor a armazenar
		 */
		@Override
		public void set(String pluginId, String key, String value) {
			values.computeIfAbsent(pluginId, k -> new LinkedHashMap<>()).put(key, value);
		}

		/**
		 * Retorna uma cópia das configurações do namespace.
		 * @param pluginId namespace do plugin
		 * @return mapa copiado, ou mapa vazio se não houver valores
		 */
		@Override
		public Map<String, String> getAll(String pluginId) {
			Map<String, String> map = values.get(pluginId);
			return map == null ? new LinkedHashMap<>() : new LinkedHashMap<>(map);
		}

		/**
		 * Ignora o registro de contribuidores de configurações.
		 * @param contributor contribuidor de configurações
		 */
		@Override
		public void register(SettingsContributor contributor) {
		}

		/**
		 * Retorna uma lista vazia de contribuidores.
		 * @return nova lista vazia
		 */
		@Override
		public List<SettingsContributor> getContributors() {
			return new ArrayList<>();
		}
	}

	/**
	 * Implementação de {@link SettingsService} que sempre lança exceções, usada
	 * para simular falhas de leitura e escrita.
	 */
	private static final class FailingSettingsService implements SettingsService {
		/**
		 * Simula falha de leitura.
		 * @param pluginId namespace do plugin
		 * @param key chave da configuração
		 * @param defaultValue valor padrão
		 * @return nunca retorna; sempre lança exceção
		 * @throws IllegalStateException sempre, simulando falha de leitura
		 */
		@Override
		public String get(String pluginId, String key, String defaultValue) {
			throw new IllegalStateException("falha simulada de leitura");
		}

		/**
		 * Simula falha de escrita.
		 * @param pluginId namespace do plugin
		 * @param key chave da configuração
		 * @param value valor a armazenar
		 * @throws IllegalStateException sempre, simulando falha de escrita
		 */
		@Override
		public void set(String pluginId, String key, String value) {
			throw new IllegalStateException("falha simulada de escrita");
		}

		/**
		 * Simula falha ao listar configurações.
		 * @param pluginId namespace do plugin
		 * @return nunca retorna; sempre lança exceção
		 * @throws IllegalStateException sempre, simulando falha
		 */
		@Override
		public Map<String, String> getAll(String pluginId) {
			throw new IllegalStateException("falha simulada");
		}

		/**
		 * Ignora o registro de contribuidores de configurações.
		 * @param contributor contribuidor de configurações
		 */
		@Override
		public void register(SettingsContributor contributor) {
		}

		/**
		 * Retorna uma lista vazia de contribuidores.
		 * @return lista vazia
		 */
		@Override
		public List<SettingsContributor> getContributors() {
			return List.of();
		}
	}
}
