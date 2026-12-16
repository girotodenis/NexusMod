package com.dsg.ui.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.ui.SettingsContributor;
import com.dsg.nexusmod.ui.SettingsService;

/**
 * Testes de unidade de {@link AppearanceSettings}.
 * <p>
 * Valida a leitura e persistência das preferências de aparência: texto do
 * cabeçalho, modo inicial do menu, modo de largura do menu e modo inicial da
 * janela, incluindo normalização de valores vazios, limites de largura e
 * fallback para padrões quando o valor armazenado é inválido ou o serviço de
 * configurações é nulo.
 */
class AppearanceSettingsTest {


	/**
	 * Verifica os valores padrão de cabeçalho e estado inicial do menu.
	 * <p>
	 * Cenário: configurações criadas com armazenamento vazio. Resultado esperado:
	 * o texto do cabeçalho é {@link AppearanceSettings#DEFAULT_HEADER_TEXT}, o
	 * modo inicial do menu é {@link AppearanceSettings.MenuStartupMode#OPEN} e o
	 * menu inicia expandido.
	 */
	@Test
	void valoresPadraoMantemCabecalhoEMenuAberto() {
		AppearanceSettings settings = new AppearanceSettings(new InMemorySettings());

		assertEquals(AppearanceSettings.DEFAULT_HEADER_TEXT, settings.headerText());
		assertEquals(AppearanceSettings.MenuStartupMode.OPEN, settings.menuStartupMode());
		assertTrue(settings.initialMenuExpanded());
	}

	/**
	 * Verifica a persistência do texto do cabeçalho e o fallback para vazio.
	 * <p>
	 * Cenário: salva-se um texto com espaços nas extremidades. Ação: consulta o
	 * valor na instância e em uma nova instância com o mesmo armazenamento, e
	 * depois salva apenas espaços. Resultado esperado: o texto é aparado e
	 * persistido, e texto em branco restaura o padrão.
	 */
	@Test
	void persisteTextoDoCabecalhoEUsaPadraoQuandoVazio() {
		InMemorySettings stored = new InMemorySettings();
		AppearanceSettings settings = new AppearanceSettings(stored);

		settings.saveHeaderText("  Meu Sistema  ");
		assertEquals("Meu Sistema", settings.headerText());
		assertEquals("Meu Sistema", new AppearanceSettings(stored).headerText());

		settings.saveHeaderText("   ");
		assertEquals(AppearanceSettings.DEFAULT_HEADER_TEXT, settings.headerText());
	}

	/**
	 * Verifica que o modo {@code CLOSED} inicia o menu recolhido.
	 * <p>
	 * Cenário: registra-se o último estado como expandido e depois define o modo
	 * inicial como {@code CLOSED}. Resultado esperado: o modo é {@code CLOSED} e o
	 * menu não inicia expandido, ignorando o último estado salvo.
	 */
	@Test
	void modoFechadoEIniciadoEncolhidoEIgnoraUltimoEstado() {
		InMemorySettings stored = new InMemorySettings();
		AppearanceSettings settings = new AppearanceSettings(stored);

		settings.rememberMenuState(true);
		settings.saveMenuStartupMode(AppearanceSettings.MenuStartupMode.CLOSED);

		assertEquals(AppearanceSettings.MenuStartupMode.CLOSED, settings.menuStartupMode());
		assertFalse(settings.initialMenuExpanded());
	}

	/**
	 * Verifica que o modo {@code REMEMBER} restaura a última ação do usuário.
	 * <p>
	 * Cenário: modo inicial definido como {@code REMEMBER}, sem estado salvo.
	 * Ação: registra-se menu recolhido e depois expandido, recriando a instância a
	 * cada consulta. Resultado esperado: sem registro inicia expandido; após
	 * recolher inicia recolhido; após expandir inicia expandido.
	 */
	@Test
	void modoLembrarRestauraUltimaAcaoDoUsuario() {
		InMemorySettings stored = new InMemorySettings();
		AppearanceSettings settings = new AppearanceSettings(stored);
		settings.saveMenuStartupMode(AppearanceSettings.MenuStartupMode.REMEMBER);
		assertTrue(settings.initialMenuExpanded());

		settings.rememberMenuState(false);

		assertFalse(new AppearanceSettings(stored).initialMenuExpanded());
		settings.rememberMenuState(true);
		assertTrue(new AppearanceSettings(stored).initialMenuExpanded());
	}

	/**
	 * Verifica o fallback para modo padrão quando o valor salvo é desconhecido.
	 * <p>
	 * Cenário: armazenamento contém {@code "desconhecido"} para o modo inicial do
	 * menu. Resultado esperado: o modo assumido é
	 * {@link AppearanceSettings.MenuStartupMode#OPEN}.
	 */
	@Test
	void valorInvalidoDeModoUsaPadrao() {
		InMemorySettings stored = new InMemorySettings();
		stored.set(AppearanceSettings.NAMESPACE, AppearanceSettings.KEY_MENU_STARTUP_MODE, "desconhecido");

		AppearanceSettings settings = new AppearanceSettings(stored);

		assertEquals(AppearanceSettings.MenuStartupMode.OPEN, settings.menuStartupMode());
	}

	/**
	 * Verifica os valores padrão de largura do menu.
	 * <p>
	 * Cenário: configurações com armazenamento vazio. Resultado esperado: o modo
	 * de largura é {@code AUTO}, a largura é automática e o valor reportado é
	 * {@link AppearanceSettings#DEFAULT_MENU_WIDTH}.
	 */
	@Test
	void larguraPadraoDoMenuEAutomatica() {
		AppearanceSettings settings = new AppearanceSettings(new InMemorySettings());

		assertEquals(AppearanceSettings.MenuWidthMode.AUTO, settings.menuWidthMode());
		assertTrue(settings.menuWidthAuto());
		assertEquals(AppearanceSettings.DEFAULT_MENU_WIDTH, settings.menuWidth());
	}

	/**
	 * Verifica a persistência do modo de largura e a limitação ao intervalo
	 * permitido.
	 * <p>
	 * Cenário: define-se modo {@code FIXED} com largura 320 e recarrega-se a
	 * configuração. Ação: tenta-se salvar larguras fora dos limites. Resultado
	 * esperado: a largura fixa é persistida e valores abaixo do mínimo ou acima do
	 * máximo são ajustados para {@code MIN_MENU_WIDTH} e {@code MAX_MENU_WIDTH}.
	 */
	@Test
	void persisteModoLarguraELimitaIntervalo() {
		InMemorySettings stored = new InMemorySettings();
		AppearanceSettings settings = new AppearanceSettings(stored);

		settings.saveMenuWidthMode(AppearanceSettings.MenuWidthMode.FIXED);
		settings.saveMenuWidth(320);

		AppearanceSettings reloaded = new AppearanceSettings(stored);
		assertEquals(AppearanceSettings.MenuWidthMode.FIXED, reloaded.menuWidthMode());
		assertFalse(reloaded.menuWidthAuto());
		assertEquals(320, reloaded.menuWidth());

		settings.saveMenuWidth(10);
		assertEquals(AppearanceSettings.MIN_MENU_WIDTH, settings.menuWidth());
		settings.saveMenuWidth(9999);
		assertEquals(AppearanceSettings.MAX_MENU_WIDTH, settings.menuWidth());
	}

	/**
	 * Verifica o fallback para valores padrão quando largura e modo são inválidos.
	 * <p>
	 * Cenário: armazenamento contém {@code "abc"} para largura e
	 * {@code "desconhecido"} para o modo. Resultado esperado: modo automático
	 * ({@code AUTO}) e largura padrão.
	 */
	@Test
	void valoresInvalidosDeLarguraUsamPadrao() {
		InMemorySettings stored = new InMemorySettings();
		stored.set(AppearanceSettings.NAMESPACE, AppearanceSettings.KEY_MENU_WIDTH, "abc");
		stored.set(AppearanceSettings.NAMESPACE, AppearanceSettings.KEY_MENU_WIDTH_MODE, "desconhecido");

		AppearanceSettings settings = new AppearanceSettings(stored);

		assertEquals(AppearanceSettings.MenuWidthMode.AUTO, settings.menuWidthMode());
		assertEquals(AppearanceSettings.DEFAULT_MENU_WIDTH, settings.menuWidth());
	}

	/**
	 * Verifica os padrões do modo inicial da janela.
	 * <p>
	 * Cenário: armazenamento vazio. Resultado esperado: o modo é {@code REMEMBER}
	 * e, sem registro anterior, a janela inicia normal (não maximizada).
	 */
	@Test
	void janelaPadraoLembraUltimoEstadoESemRegistroIniciaNormal() {
		AppearanceSettings settings = new AppearanceSettings(new InMemorySettings());

		assertEquals(AppearanceSettings.WindowStartupMode.REMEMBER, settings.windowStartupMode());
		assertFalse(settings.initialWindowMaximized());
	}

	/**
	 * Verifica que modos explícitos da janela prevalecem sobre o último estado.
	 * <p>
	 * Cenário: registra-se janela maximizada e define-se modo {@code NORMAL};
	 * depois registra-se janela normal e define-se modo {@code MAXIMIZED}.
	 * Resultado esperado: o estado inicial reflete apenas o modo explícito
	 * escolhido.
	 */
	@Test
	void modosExplicitosDaJanelaSobrescrevemUltimoEstado() {
		InMemorySettings stored = new InMemorySettings();
		AppearanceSettings settings = new AppearanceSettings(stored);

		settings.rememberWindowState(true);
		settings.saveWindowStartupMode(AppearanceSettings.WindowStartupMode.NORMAL);
		assertFalse(settings.initialWindowMaximized());

		settings.rememberWindowState(false);
		settings.saveWindowStartupMode(AppearanceSettings.WindowStartupMode.MAXIMIZED);
		assertTrue(settings.initialWindowMaximized());
	}

	/**
	 * Verifica que o modo {@code REMEMBER} da janela restaura o último estado.
	 * <p>
	 * Cenário: modo da janela definido como {@code REMEMBER}. Ação: registra-se
	 * janela maximizada e depois normal, recriando a configuração. Resultado
	 * esperado: o estado inicial acompanha o último registro.
	 */
	@Test
	void modoLembrarDaJanelaRestauraUltimoEstado() {
		InMemorySettings stored = new InMemorySettings();
		AppearanceSettings settings = new AppearanceSettings(stored);
		settings.saveWindowStartupMode(AppearanceSettings.WindowStartupMode.REMEMBER);

		settings.rememberWindowState(true);
		assertTrue(new AppearanceSettings(stored).initialWindowMaximized());
		settings.rememberWindowState(false);
		assertFalse(new AppearanceSettings(stored).initialWindowMaximized());
	}

	/**
	 * Verifica que o modo {@code REMEMBER} restaura o último tamanho salvo da
	 * janela.
	 * <p>
	 * Cenário: modo {@code REMEMBER}; registra-se um tamanho após redimensionar e
	 * recria-se a configuração. Resultado esperado: o tamanho inicial reflete o
	 * último registro; valores não positivos são ignorados.
	 */
	@Test
	void modoLembrarDaJanelaRestauraUltimoTamanho() {
		InMemorySettings stored = new InMemorySettings();
		AppearanceSettings settings = new AppearanceSettings(stored);
		settings.saveWindowStartupMode(AppearanceSettings.WindowStartupMode.REMEMBER);

		settings.rememberWindowSize(1280, 900);
		AppearanceSettings reloaded = new AppearanceSettings(stored);
		assertEquals(1280, reloaded.initialWindowSize().width);
		assertEquals(900, reloaded.initialWindowSize().height);

		settings.rememberWindowSize(0, 600);
		assertEquals(1280, new AppearanceSettings(stored).rememberedWindowSize().width);
	}

	/**
	 * Verifica que os modos explícitos da janela não restauram o tamanho salvo e
	 * que valores inválidos são ignorados.
	 * <p>
	 * Cenário: registra-se um tamanho e alterna-se o modo para {@code NORMAL} e
	 * {@code MAXIMIZED}; também se gravam valores não numéricos. Resultado
	 * esperado: o tamanho inicial é nulo nos modos explícitos e o último tamanho
	 * válido permanece disponível.
	 */
	@Test
	void modosExplicitosDaJanelaIgnoramTamanhoSalvo() {
		InMemorySettings stored = new InMemorySettings();
		AppearanceSettings settings = new AppearanceSettings(stored);
		settings.rememberWindowSize(1024, 768);

		settings.saveWindowStartupMode(AppearanceSettings.WindowStartupMode.NORMAL);
		assertNull(settings.initialWindowSize());

		settings.saveWindowStartupMode(AppearanceSettings.WindowStartupMode.MAXIMIZED);
		assertNull(settings.initialWindowSize());

		stored.set(AppearanceSettings.NAMESPACE, AppearanceSettings.KEY_WINDOW_WIDTH, "abc");
		settings.saveWindowStartupMode(AppearanceSettings.WindowStartupMode.REMEMBER);
		assertNull(settings.initialWindowSize());
	}

	/**
	 * Verifica o fallback para o modo padrão da janela com valor inválido.
	 * <p>
	 * Cenário: armazenamento contém {@code "desconhecido"} para o modo da janela.
	 * Resultado esperado: o modo assumido é
	 * {@link AppearanceSettings.WindowStartupMode#REMEMBER}.
	 */
	@Test
	void valorInvalidoDeModoDaJanelaUsaPadrao() {
		InMemorySettings stored = new InMemorySettings();
		stored.set(AppearanceSettings.NAMESPACE, AppearanceSettings.KEY_WINDOW_STARTUP_MODE, "desconhecido");

		AppearanceSettings settings = new AppearanceSettings(stored);

		assertEquals(AppearanceSettings.WindowStartupMode.REMEMBER, settings.windowStartupMode());
	}

	/**
	 * Verifica que a classe tolera um {@link SettingsService} nulo.
	 * <p>
	 * Cenário: configurações criadas com serviço nulo. Ação: executam-se todos os
	 * métodos de gravação. Resultado esperado: nenhuma exceção é lançada e todas as
	 * consultas retornam os valores padrão.
	 */
	@Test
	void aceitaServicoNulo() {
		AppearanceSettings settings = new AppearanceSettings(null);

		settings.saveHeaderText("Teste");
		settings.saveMenuStartupMode(AppearanceSettings.MenuStartupMode.REMEMBER);
		settings.rememberMenuState(false);
		settings.saveMenuWidthMode(AppearanceSettings.MenuWidthMode.FIXED);
		settings.saveMenuWidth(300);
		settings.saveWindowStartupMode(AppearanceSettings.WindowStartupMode.MAXIMIZED);
		settings.rememberWindowState(true);
		settings.rememberWindowSize(1280, 900);

		assertEquals(AppearanceSettings.DEFAULT_HEADER_TEXT, settings.headerText());
		assertTrue(settings.initialMenuExpanded());
		assertEquals(AppearanceSettings.MenuWidthMode.AUTO, settings.menuWidthMode());
		assertEquals(AppearanceSettings.DEFAULT_MENU_WIDTH, settings.menuWidth());
		assertEquals(AppearanceSettings.WindowStartupMode.REMEMBER, settings.windowStartupMode());
		assertFalse(settings.initialWindowMaximized());
		assertNull(settings.initialWindowSize());
	}

	/**
	 * Implementação em memória de {@link SettingsService} usada nos testes,
	 * mantendo os valores em um mapa aninhado de plugin para chave/valor.
	 */
	private static final class InMemorySettings implements SettingsService {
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
		 * Retorna uma cópia de todas as configurações do namespace.
		 * @param pluginId namespace do plugin
		 * @return mapa copiado com as configurações, ou mapa vazio se ausente
		 */
		@Override
		public Map<String, String> getAll(String pluginId) {
			Map<String, String> map = values.get(pluginId);
			return map == null ? new LinkedHashMap<>() : new LinkedHashMap<>(map);
		}

		/**
		 * Ignora o registro de contribuidores, que não é relevante para os testes.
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
