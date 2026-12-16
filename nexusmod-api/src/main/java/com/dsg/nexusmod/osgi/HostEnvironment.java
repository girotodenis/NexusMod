package com.dsg.nexusmod.osgi;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Caminhos do ambiente do host expostos aos plugins.
 */
public final class HostEnvironment {

	private final Path appHome;
	private final Path pluginsDir;
	private final Path stagingDir;

	public HostEnvironment(Path appHome, Path pluginsDir, Path stagingDir) {
		this.appHome = normalize(appHome, "appHome");
		this.pluginsDir = normalize(pluginsDir, "pluginsDir");
		this.stagingDir = normalize(stagingDir, "stagingDir");
	}

	public HostEnvironment(Path appHome) {
		this(appHome, appHome.resolve("plugins"), appHome.resolve("staging"));
	}

	/**
	 * Resolve o ambiente a partir de {@code app.home}, seguindo a mesma
	 * convenção usada pelo bootstrap da aplicação.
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

	public static HostEnvironment forAppHome(Path appHome) {
		Path home = normalize(appHome, "appHome");
		String configuredPlugins = System.getProperty("app.home.plugins");
		Path plugins = configuredPlugins != null && !configuredPlugins.isBlank()
				? Path.of(configuredPlugins)
				: home.resolve("plugins");
		return new HostEnvironment(home, plugins, home.resolve("staging"));
	}

	private static Path normalize(Path path, String name) {
		if (path == null) {
			throw new IllegalArgumentException(name + " não pode ser nulo");
		}
		return path.toAbsolutePath().normalize();
	}

	public Path getAppHome() {
		return appHome;
	}

	public Path getPluginsDir() {
		return pluginsDir;
	}

	public Path getStagingDir() {
		return stagingDir;
	}

	@Override
	public String toString() {
		return "HostEnvironment [appHome=" + appHome + ", pluginsDir=" + pluginsDir + ", stagingDir=" + stagingDir + "]";
	}
}
