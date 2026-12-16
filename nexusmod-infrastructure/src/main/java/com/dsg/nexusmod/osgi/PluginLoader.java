package com.dsg.nexusmod.osgi;

import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.osgi.pf4j.Pf4jOSGiAdapter;
import com.dsg.nexusmod.osgi.PluginInstallResult;
import com.dsg.nexusmod.osgi.PluginInstallService;
import com.dsg.nexusmod.updates.PluginOperationLock;
import com.dsg.nexusmod.updates.PluginWatcherSync;

public class PluginLoader implements PluginWatcherSync {
	
	private static final Logger log = LoggerFactory.getLogger(PluginLoader.class);

	/**
	 * Listener notificado quando um plugin é instalado ou removido da pasta de
	 * plugins. Permite que a base atualize menus e libere recursos.
	 */
	public interface Listener {
		void onPluginInstalled(String pluginId);

		void onPluginRemoved(String pluginId);
	}

	private final PluginRuntime pluginManager;
	private final Listener listener;
	private final PluginOperationLock operationLock;
	private final Map<String, String> loadedPlugins = new LinkedHashMap<>();
	private final Object scanLock = new Object();
	private ScheduledExecutorService scheduler;

	public PluginLoader(PluginRuntime pluginManager) {
		this(pluginManager, null);
	}

	public PluginLoader(PluginRuntime pluginManager, Listener listener) {
		this(pluginManager, listener, new PluginOperationLock());
	}

	public PluginLoader(PluginRuntime pluginManager, Listener listener, PluginOperationLock operationLock) {
		this.pluginManager = pluginManager;
		this.listener = listener;
		this.operationLock = operationLock != null ? operationLock : new PluginOperationLock();
	}

	public void startMonitoring(String directoryPath) {
		if (scheduler != null) {
			return;
		}
		scheduler = Executors.newScheduledThreadPool(1, Thread.ofVirtual().name("plugin-monitor-", 0).factory());
		
		findJars(directoryPath);

		Runnable task = () -> findJars(directoryPath);

		// Agendar a execução do monitoramento a cada 2 segundos
		scheduler.scheduleAtFixedRate(task, 2, 2, TimeUnit.SECONDS);
	}

	@Override
	public void onExternalInstall(String pluginId, Path jar) {
		if (pluginId == null || jar == null) {
			return;
		}
		String canonical = canonicalPath(jar);
		synchronized (loadedPlugins) {
			loadedPlugins.entrySet().removeIf(entry -> pluginId.equals(entry.getValue()));
			loadedPlugins.put(canonical, pluginId);
		}
	}

	@Override
	public void onExternalRemove(String pluginId, Path jar) {
		if (pluginId == null) {
			return;
		}
		String canonical = jar == null ? null : canonicalPath(jar);
		synchronized (loadedPlugins) {
			if (canonical != null) {
				loadedPlugins.remove(canonical);
			}
			if (jar == null) {
				loadedPlugins.entrySet().removeIf(entry -> pluginId.equals(entry.getValue()));
			}
		}
	}

	private static String canonicalPath(Path path) {
		try {
			return path.toFile().getCanonicalPath();
		} catch (Exception e) {
			return path.toAbsolutePath().normalize().toString();
		}
	}

	public void stop() {
		if (scheduler != null) {
			scheduler.shutdownNow();
			scheduler = null;
		}
	}

	private void findJars(String directoryPath) {
		try (PluginOperationLock.Lease ignored = operationLock.acquireRead()) {
			synchronized (scanLock) {
				scanJars(directoryPath);
			}
		}
	}

	private void scanJars(String directoryPath) {
		File pluginsDir = new File(directoryPath);

		if (!pluginsDir.exists() || !pluginsDir.isDirectory()) {
			return;
		}

		try {
			System.setProperty("app.home.plugins", pluginsDir.getCanonicalPath());
		} catch (Exception e) {
			log.error("Erro ao obter caminho canônico da pasta de plugins", e);
		}

		File[] files = pluginsDir.listFiles((dir, name) -> name.endsWith(".jar"));
		Set<String> findJar = new HashSet<>();

		if (files != null) {
			for (File file : files) {
				String canonicalPath;
				try {
					canonicalPath = file.getCanonicalPath();
					findJar.add(canonicalPath);
				} catch (Exception e) {
					log.error("Erro ao obter o caminho do arquivo: {}", file.getName());
					continue;
				}

				synchronized (loadedPlugins) {
					if (loadedPlugins.containsKey(canonicalPath)) {
						continue;
					}
				}

				// Não instala plugins marcados como desativados nas configurações.
				String pluginId = readPluginId(canonicalPath);
				if (pluginId != null && pluginManager.isPluginDisabled(pluginId)) {
					log.trace("Plugin desativado, ignorando: {}", pluginId);
					continue;
				}

				log.trace("install: {}", canonicalPath);
				try {
					String id;
					if (pluginManager instanceof PluginInstallService installer) {
						PluginInstallResult result = installer.install(Path.of(canonicalPath));
						if (!result.success()) {
							log.error("Falha ao instalar o plugin {} [{}]: {}", canonicalPath,
									result.errorCode(), result.message());
							continue;
						}
						id = result.pluginId();
					} else {
						id = pluginManager.installBundle(canonicalPath, true);
					}

					synchronized (loadedPlugins) {
						loadedPlugins.entrySet().removeIf(entry ->
								entry.getValue().equals(id) && !entry.getKey().equals(canonicalPath));
						loadedPlugins.put(canonicalPath, id);
					}
					if (listener != null) {
						listener.onPluginInstalled(id);
					}
				} catch (RuntimeException e) {
					log.error("Falha ao instalar o plugin: {}", canonicalPath, e);
				}
			}
		}

		removePlugins(findJar);
	}

	private String readPluginId(String canonicalPath) {
		try {
			return Pf4jOSGiAdapter.getPluginProperties(Path.of(canonicalPath)).getProperty("plugin.id");
		} catch (RuntimeException e) {
			return null;
		}
	}

	private void removePlugins(Set<String> findJar) {
		List<String> rm = new ArrayList<>();
		synchronized (loadedPlugins) {
			loadedPlugins.forEach((path, pluginId) -> {
				if (!findJar.contains(path)) {
					rm.add(path);
					boolean stillLoaded = pluginManager.bundles().stream()
							.anyMatch(p -> pluginId.equals(p.getPluginId()));
					if (!stillLoaded) {
						log.trace("remover: {}", pluginId);
						pluginManager.uninstallBundle(pluginId);
						if (listener != null) {
							listener.onPluginRemoved(pluginId);
						}
					}
				}
			});
			rm.forEach(p -> log.trace("removido: {} {}", p, loadedPlugins.remove(p)));
			if (!rm.isEmpty()) {
				loadedPlugins.keySet().forEach(p -> log.trace("mantidos: {}", p));
			}
		}
	}

}
