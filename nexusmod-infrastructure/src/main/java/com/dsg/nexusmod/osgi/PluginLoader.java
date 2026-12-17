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

/**
 * Monitor de hot deploy que observa a pasta {@code plugins/} e sincroniza seu
 * conteúdo com o {@link PluginRuntime}.
 * <p>
 * Responsabilidades:
 * <ul>
 * <li>executar uma varredura inicial imediata e repeti-la periodicamente
 * (a cada 2 segundos) em uma thread virtual dedicada;</li>
 * <li>instalar os JARs encontrados que ainda não foram carregados, ignorando
 * plugins marcados como desativados no {@link PluginStateStore};</li>
 * <li>desinstalar plugins cujo arquivo foi removido da pasta e que não estão
 * mais carregados no runtime;</li>
 * <li>notificar um {@link Listener} nos eventos de instalação e remoção;</li>
 * <li>sincronizar seu mapa interno após instalações feitas fora dele pelo
 * subsistema de atualização, por meio da interface {@link PluginWatcherSync}.</li>
 * </ul>
 * <p>
 * Concorrência e transações: cada varredura adquire um lease de leitura do
 * {@link PluginOperationLock}, impedindo que operações transacionais de
 * captura/carga escrevam na pasta simultaneamente; além disso, o método
 * {@code findJars} é serializado por {@code scanLock} e o mapa
 * {@code loadedPlugins} é acessado sob seu próprio monitor. Um mesmo plugin é
 * identificado pelo caminho canônico do JAR, garantindo que renomeações ou
 * caminhos relativos não causem instalações duplicadas. A falha em um JAR não
 * interrompe a varredura dos demais.
 * <p>
 * Recursos: cria um {@link ScheduledExecutorService} em {@link #startMonitoring}
 * que deve ser encerrado com {@link #stop()}.
 *
 * @see PluginWatcherSync
 * @see PluginOperationLock
 * @see PluginRuntime
 */
public class PluginLoader implements PluginWatcherSync {
	
	private static final Logger log = LoggerFactory.getLogger(PluginLoader.class);

	/**
	 * Listener notificado quando um plugin é instalado ou removido da pasta de
	 * plugins. Permite que a base atualize menus e libere recursos.
	 */
	public interface Listener {
		/**
		 * Chamado após a instalação bem-sucedida de um plugin detectado na pasta
		 * monitorada.
		 *
		 * @param pluginId identificador do plugin instalado
		 */
		void onPluginInstalled(String pluginId);

		/**
		 * Chamado após a desinstalação de um plugin cujo JAR removido da pasta
		 * não estava mais carregado no runtime.
		 *
		 * @param pluginId identificador do plugin removido
		 */
		void onPluginRemoved(String pluginId);
	}

	/**
	 * Listener opcional de progresso da varredura da pasta de plugins, usado
	 * pela splash screen de inicialização para exibir o avanço do carregamento.
	 */
	public interface ScanProgressListener {
		/**
		 * Chamado ao iniciar cada varredura.
		 *
		 * @param totalJars quantidade de JARs encontrados na pasta
		 */
		default void onScanStarted(int totalJars) {
		}

		/**
		 * Chamado após o processamento de cada JAR.
		 *
		 * @param processed número de JARs processados até o momento (base 1)
		 * @param totalJars total de JARs encontrados na varredura
		 * @param pluginId identificador do plugin, quando conhecido; pode ser nulo
		 * @param installed {@code true} quando o plugin foi instalado com sucesso
		 */
		default void onPluginProcessed(int processed, int totalJars, String pluginId, boolean installed) {
		}
	}

	/** Runtime de plugins sobre o qual os JARs são instalados e removidos. */
	private final PluginRuntime pluginManager;
	/** Listener opcional de eventos de instalação/remoção. */
	private final Listener listener;
	/** Listener opcional de progresso da varredura. */
	private volatile ScanProgressListener scanProgressListener;
	/** Lock que coordena leituras da pasta com operações transacionais. */
	private final PluginOperationLock operationLock;
	/** Mapa de caminho canônico do JAR para identificador do plugin carregado. */
	private final Map<String, String> loadedPlugins = new LinkedHashMap<>();
	/** Monitor que serializa varreduras concorrentes da pasta. */
	private final Object scanLock = new Object();
	/** Agendador do monitoramento periódico; {@code null} quando parado. */
	private ScheduledExecutorService scheduler;

	/**
	 * Cria o carregador sem listener.
	 *
	 * @param pluginManager runtime de plugins; não deve ser {@code null}
	 */
	public PluginLoader(PluginRuntime pluginManager) {
		this(pluginManager, null);
	}

	/**
	 * Cria o carregador com listener e um {@link PluginOperationLock} próprio.
	 *
	 * @param pluginManager runtime de plugins; não deve ser {@code null}
	 * @param listener      listener opcional de eventos; pode ser {@code null}
	 */
	public PluginLoader(PluginRuntime pluginManager, Listener listener) {
		this(pluginManager, listener, new PluginOperationLock());
	}

	/**
	 * Cria o carregador com listener e lock compartilhado com o subsistema de
	 * atualização.
	 *
	 * @param pluginManager runtime de plugins; não deve ser {@code null}
	 * @param listener      listener opcional de eventos; pode ser {@code null}
	 * @param operationLock lock de operações; se {@code null}, um novo lock é
	 *                      criado
	 */
	public PluginLoader(PluginRuntime pluginManager, Listener listener, PluginOperationLock operationLock) {
		this.pluginManager = pluginManager;
		this.listener = listener;
		this.operationLock = operationLock != null ? operationLock : new PluginOperationLock();
	}

	/**
	 * Define o listener opcional de progresso das varreduras da pasta.
	 *
	 * @param scanProgressListener listener de progresso; {@code null} desativa
	 */
	public void setScanProgressListener(ScanProgressListener scanProgressListener) {
		this.scanProgressListener = scanProgressListener;
	}

	/**
	 * Inicia o monitoramento periódico da pasta de plugins.
	 * <p>
	 * Realiza uma varredura imediata e agenda novas varreduras a cada 2
	 * segundos em uma thread virtual chamada {@code plugin-monitor-}. Chamadas
	 * subsequentes enquanto já existe um agendador ativo são ignoradas.
	 *
	 * @param directoryPath caminho da pasta de plugins a monitorar
	 */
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

	/**
	 * Atualiza o mapa interno após uma instalação feita externamente (por
	 * exemplo, pelo serviço de atualização), evitando reinstalação na próxima
	 * varredura.
	 *
	 * @param pluginId identificador do plugin instalado; se {@code null}, nada é
	 *                 feito
	 * @param jar      arquivo JAR instalado; se {@code null}, nada é feito
	 */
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

	/**
	 * Remove do mapa interno a referência a um plugin removido externamente,
	 * impedindo que a próxima varredura tente desinstalá-lo novamente.
	 *
	 * @param pluginId identificador do plugin removido; se {@code null}, nada é
	 *                 feito
	 * @param jar      arquivo JAR removido; se {@code null}, todas as entradas
	 *                 com o mesmo {@code pluginId} são removidas
	 */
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

	/**
	 * Obtém o caminho canônico de um arquivo, com fallback para o caminho
	 * absoluto normalizado se o canônico não puder ser resolvido.
	 *
	 * @param path caminho do arquivo
	 * @return caminho canônico ou absoluto normalizado
	 */
	private static String canonicalPath(Path path) {
		try {
			return path.toFile().getCanonicalPath();
		} catch (Exception e) {
			return path.toAbsolutePath().normalize().toString();
		}
	}

	/**
	 * Encerra o monitoramento periódico, cancelando o agendador com
	 * {@code shutdownNow}. É seguro chamar mais de uma vez.
	 */
	public void stop() {
		if (scheduler != null) {
			scheduler.shutdownNow();
			scheduler = null;
		}
	}

	/**
	 * Executa uma varredura da pasta sob um lease de leitura do
	 * {@link PluginOperationLock}, serializada por {@code scanLock}.
	 *
	 * @param directoryPath caminho da pasta de plugins
	 */
	private void findJars(String directoryPath) {
		try (PluginOperationLock.Lease ignored = operationLock.acquireRead()) {
			synchronized (scanLock) {
				scanJars(directoryPath);
			}
		}
	}

	/**
	 * Instala os JARs novos encontrados na pasta e chama a remoção dos que
	 * desapareceram.
	 * <p>
	 * Também atualiza a propriedade de sistema {@code app.home.plugins} com o
	 * caminho canônico da pasta. Erros individuais de leitura ou instalação são
	 * registrados em log e não interrompem o processamento dos demais arquivos.
	 *
	 * @param directoryPath caminho da pasta de plugins; se a pasta não existir
	 *                      ou não for diretório, nada é feito
	 */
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
		ScanProgressListener progress = scanProgressListener;
		int total = files == null ? 0 : files.length;
		if (progress != null) {
			progress.onScanStarted(total);
		}
		int processed = 0;

		if (files != null) {
			for (File file : files) {
				String currentPluginId = null;
				boolean installed = false;
				try {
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
					currentPluginId = pluginId;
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

						currentPluginId = id;
						synchronized (loadedPlugins) {
							loadedPlugins.entrySet().removeIf(entry ->
									entry.getValue().equals(id) && !entry.getKey().equals(canonicalPath));
							loadedPlugins.put(canonicalPath, id);
						}
						installed = true;
						if (listener != null) {
							listener.onPluginInstalled(id);
						}
					} catch (RuntimeException e) {
						log.error("Falha ao instalar o plugin: {}", canonicalPath, e);
					}
				} finally {
					processed++;
					if (progress != null) {
						progress.onPluginProcessed(processed, total, currentPluginId, installed);
					}
				}
			}
		}

		removePlugins(findJar);
	}

	/**
	 * Lê o atributo {@code plugin.id} do descritor embutido no JAR, usado para
	 * decidir se o plugin está desativado.
	 *
	 * @param canonicalPath caminho canônico do JAR
	 * @return o identificador do plugin ou {@code null} se não puder ser lido
	 */
	private String readPluginId(String canonicalPath) {
		try {
			return Pf4jOSGiAdapter.getPluginProperties(Path.of(canonicalPath)).getProperty("plugin.id");
		} catch (RuntimeException e) {
			return null;
		}
	}

	/**
	 * Detecta os plugins presentes em {@code loadedPlugins} que não estão mais
	 * entre os JARs encontrados, desinstalando aqueles que ainda estejam
	 * carregados no runtime e notificando o {@link Listener}.
	 *
	 * @param findJar conjunto de caminhos canônicos dos JARs atualmente presentes
	 *                na pasta
	 */
	private void removePlugins(Set<String> findJar) {
		List<String> rm = new ArrayList<>();
		synchronized (loadedPlugins) {
			loadedPlugins.forEach((path, pluginId) -> {
				if (!findJar.contains(path)) {
					rm.add(path);
					boolean stillLoaded = pluginManager.bundles().stream()
							.anyMatch(p -> pluginId.equals(p.getPluginId()));
					if (stillLoaded) {
						log.trace("remover: {}", pluginId);
						pluginManager.uninstallBundle(pluginId);
					}
					if (listener != null) {
						listener.onPluginRemoved(pluginId);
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
