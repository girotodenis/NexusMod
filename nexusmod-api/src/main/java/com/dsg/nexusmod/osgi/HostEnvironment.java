package com.dsg.nexusmod.osgi;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Caminhos do ambiente do host expostos aos plugins.
 *
 * <p>Concentra os diretórios de trabalho da aplicação: o diretório raiz
 * ({@code app.home}), a pasta de plugins e a pasta de staging usada durante
 * instalações/atualizações. Os caminhos são sempre normalizados para absolutos
 * na construção, sem exigir que existam em disco.</p>
 *
 * <p>A resolução padrão segue a convenção do bootstrap: propriedade de sistema
 * {@code app.home}, depois {@code dist/target/NexusMod-app} e
 * {@code target/NexusMod-app}; a pasta de plugins pode ser sobrescrita por
 * {@code app.home.plugins}. É um objeto imutável e seguro para compartilhamento
 * entre threads, acessível aos plugins via
 * {@link PluginServices#environment()}.</p>
 */
public final class HostEnvironment {

	/** Diretório raiz da aplicação ({@code app.home}). */
	private final Path appHome;
	/** Diretório monitorado de plugins. */
	private final Path pluginsDir;
	/** Diretório de staging de instalações/atualizações. */
	private final Path stagingDir;

	/**
	 * Cria o ambiente com caminhos explícitos, normalizados para absolutos.
	 *
	 * @param appHome    diretório raiz da aplicação; não pode ser {@code null}
	 * @param pluginsDir diretório de plugins; não pode ser {@code null}
	 * @param stagingDir diretório de staging; não pode ser {@code null}
	 * @throws IllegalArgumentException se algum caminho for {@code null}
	 */
	public HostEnvironment(Path appHome, Path pluginsDir, Path stagingDir) {
		this.appHome = normalize(appHome, "appHome");
		this.pluginsDir = normalize(pluginsDir, "pluginsDir");
		this.stagingDir = normalize(stagingDir, "stagingDir");
	}

	/**
	 * Cria o ambiente padrão para um diretório de aplicação, usando
	 * {@code plugins} e {@code staging} como subdiretórios de {@code appHome}.
	 *
	 * @param appHome diretório raiz da aplicação; não pode ser {@code null}
	 * @throws IllegalArgumentException se {@code appHome} for {@code null}
	 */
	public HostEnvironment(Path appHome) {
		this(appHome, appHome.resolve("plugins"), appHome.resolve("staging"));
	}

	/**
	 * Resolve o ambiente a partir de {@code app.home}, seguindo a mesma
	 * convenção usada pelo bootstrap da aplicação.
	 *
	 * <p>Precedência: propriedade de sistema {@code app.home};
	 * {@code dist/target/NexusMod-app} se existir; {@code target/NexusMod-app}
	 * se existir; caso contrário usa {@code dist/target/NexusMod-app}. Em
	 * seguida delega para {@link #forAppHome(Path)}.</p>
	 *
	 * @return ambiente resolvido
	 */
	public static HostEnvironment resolve() {
		String configured = System.getProperty("app.home");
		Path home;
		if (configured != null && !configured.isBlank()) {
			home = Path.of(configured);
		} else {
			Path fromRoot = Path.of("dist/target/NexusMod-app");
			if (Files.isDirectory(fromRoot)) {
				home = fromRoot;
			} else {
				Path fromDist = Path.of("target/NexusMod-app");
				home = Files.isDirectory(fromDist) ? fromDist : fromRoot;
			}
		}
		return forAppHome(home);
	}

	/**
	 * Cria o ambiente para um {@code app.home}, respeitando a propriedade de
	 * sistema {@code app.home.plugins} para sobrescrever a pasta de plugins.
	 *
	 * @param appHome diretório raiz da aplicação; não pode ser {@code null}
	 * @return ambiente configurado
	 * @throws IllegalArgumentException se {@code appHome} for {@code null}
	 */
	public static HostEnvironment forAppHome(Path appHome) {
		Path home = normalize(appHome, "appHome");
		String configuredPlugins = System.getProperty("app.home.plugins");
		Path plugins = configuredPlugins != null && !configuredPlugins.isBlank()
				? Path.of(configuredPlugins)
				: home.resolve("plugins");
		return new HostEnvironment(home, plugins, home.resolve("staging"));
	}

	/**
	 * Valida e normaliza um caminho para absoluto, sem resolver links
	 * simbólicos.
	 *
	 * @param path caminho a normalizar
	 * @param name nome usado na mensagem de erro
	 * @return caminho absoluto normalizado
	 * @throws IllegalArgumentException se {@code path} for {@code null}
	 */
	private static Path normalize(Path path, String name) {
		if (path == null) {
			throw new IllegalArgumentException(name + " não pode ser nulo");
		}
		return path.toAbsolutePath().normalize();
	}

	/**
	 * Retorna o diretório raiz da aplicação ({@code app.home}).
	 *
	 * @return caminho absoluto normalizado
	 */
	public Path getAppHome() {
		return appHome;
	}

	/**
	 * Retorna a pasta monitorada de plugins.
	 *
	 * @return caminho absoluto normalizado
	 */
	public Path getPluginsDir() {
		return pluginsDir;
	}

	/**
	 * Retorna a pasta de staging usada em instalações e atualizações.
	 *
	 * @return caminho absoluto normalizado
	 */
	public Path getStagingDir() {
		return stagingDir;
	}

	/**
	 * Devolve uma representação textual com os três caminhos do ambiente.
	 *
	 * @return string descritiva do ambiente
	 */
	@Override
	public String toString() {
		return "HostEnvironment [appHome=" + appHome + ", pluginsDir=" + pluginsDir + ", stagingDir=" + stagingDir + "]";
	}
}
