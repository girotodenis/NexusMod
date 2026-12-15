package com.dsg.nexusmod.osgi.pf4j;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.jar.JarFile;
import java.util.stream.Collectors;

import org.pf4j.DefaultPluginManager;
import org.pf4j.ExtensionPoint;
import org.pf4j.PluginDescriptor;
import org.pf4j.PluginManager;
import org.pf4j.PluginState;
import org.pf4j.PluginWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.osgi.OSGiFramework;
import com.dsg.nexusmod.osgi.OsgiPlugin;
import com.dsg.nexusmod.osgi.Plugin;
import com.dsg.nexusmod.ui.SettingsService;

public class Pf4jOSGiAdapter implements OSGiFramework {

	private static final Logger log = LoggerFactory.getLogger(Pf4jOSGiAdapter.class);
	
	private static final String DISABLED_KEY = "plugins.disabled";
	private static final String SYSTEM_NS = "system";

	private final PluginManager pluginManager;
	private final SettingsService settingsService;
	private final Map<String, List<ExtensionPoint>> extensionsByPlugin = new LinkedHashMap<>();
	
	Map<Class<ExtensionPoint>, BiConsumer<ExtensionPoint, Plugin>> pluginPaths = new LinkedHashMap<>();
    
	public Pf4jOSGiAdapter() {
		this(null);
	}

	public Pf4jOSGiAdapter(SettingsService settingsService) {
        // Inicializa o gerenciador de plugins do PF4J
        this.pluginManager = new DefaultPluginManager();
        this.settingsService = settingsService;
    }

    @Override
    public void start() {
        // Carrega e inicia todos os plugins
        pluginManager.loadPlugins();
        pluginManager.startPlugins();
    }

    @Override
    public void stop() {
        // Para todos os plugins
        pluginManager.stopPlugins();
    }
    
    @Override
    public String installBundle(String directoryPath, boolean started) {
        // Define o diretório de onde os plugins serão carregados
    	// Caminho para o arquivo JAR do plugin
			
    		Path pluginPath = Paths.get(directoryPath);
    		
    		log.trace("recebendo: {}", directoryPath);
    		// Carregar o plugin
			Properties pluginProperties = getPluginProperties(pluginPath);
			String newPluginId = pluginProperties.getProperty("plugin.id");
            String newPluginVersion = pluginProperties.getProperty("plugin.version");
            
            var existingPlugin =  pluginManager.getPlugin(newPluginId);
            if (existingPlugin != null) {
                PluginDescriptor existingDescriptor = existingPlugin.getDescriptor();
                log.trace("Plugin Existente ID: {}" , existingDescriptor.getPluginId());
                log.trace("Versão do Plugin Existente: {}", existingDescriptor.getVersion());
                pluginManager.deletePlugin(newPluginId);

                // Compare as versões
//                if (newPluginVersion.compareTo(existingDescriptor.getVersion()) > 0) {
//                    //System.out.println("A nova versão é mais recente. Atualizando...");
//                    // Desative e desinstale o plugin existente
//                    //pluginManager.disablePlugin(existingDescriptor.getPluginId());
////                    pluginManager.unloadPlugin(existingDescriptor.getPluginId());
//                    pluginManager.deletePlugin(newPluginId);
//                    // Carregue e ative o novo plugin
//                    //String loadedPluginId = pluginManager.loadPlugin(pluginPath);
//                   // pluginManager.enablePlugin(loadedPluginId);
//                    //System.out.println("Plugin atualizado com sucesso!");
//                } else {
//                    //System.out.println("O plugin existente já está atualizado ou é mais recente.");
//                }
            } 
                
    		
    		String pluginId = pluginManager.loadPlugin(pluginPath); 
    		var plugin =  pluginManager.getPlugin(pluginId);
    		if (pluginId != null) {
    			// Inicializar o plugin
    			if(started) {
    				pluginManager.startPlugin(pluginId);
    				var pluginStarted = pluginManager.getPlugin(pluginId);
    				log.trace(String.format("plugin %s started!", pluginStarted.getPluginId()));
    			}
    			loadgetExtensions(pluginId, plugin, started);
    		} else {
    			log.error("Falha ao carregar o plugin.");
    		}
    		
    		return plugin.getPluginId();
    }

	private void loadgetExtensions(String pluginId, PluginWrapper plugin, boolean started) {
		List<ExtensionPoint> loaded = new ArrayList<>();
		pluginPaths.forEach((classPlugin, putter) -> {
			var pluginDTO = new Plugin(plugin.getPluginId(), plugin.getDescriptor().getVersion() , plugin.getPluginState().name(), plugin.getDescriptor().getPluginDescription());
			putter.accept(null, pluginDTO);
			
			List<ExtensionPoint> listeners = pluginManager.getExtensions(classPlugin, pluginId);
			int i = 0;
			for (ExtensionPoint listener : listeners) {
				pluginDTO.setOrdem(i++);
				loaded.add(listener);
				putter.accept(listener, pluginDTO);
			}
		});
		extensionsByPlugin.put(pluginId, loaded);
		
		if (started) {
			loaded.stream()
				.filter(OsgiPlugin.class::isInstance)
				.map(OsgiPlugin.class::cast)
				.forEach(OsgiPlugin::start);
		}
	}

    @Override
    public void stopBundle(String pluginId) {
    	
        PluginState state = pluginManager.stopPlugin(pluginId);
        if (state != PluginState.STOPPED) {
            System.err.println("Falha ao parar o plugin " + pluginId);
        }
        fireLifecycle(pluginId, OsgiPlugin::stop);
    }
    
    @Override
    public void deleteBundle(String pluginId) {
    	var plugin = pluginManager.getPlugin(pluginId);
    	Path jarPath = null;
    	if (plugin != null) {
    		jarPath = plugin.getPluginPath();
    	} else {
    		String jar = findJarByPluginId(pluginId);
    		if (jar != null) {
    			jarPath = Path.of(jar);
    		}
    	}
    	if (jarPath != null) {
    		log.trace("{}: {}", pluginId, jarPath);
    		try {
				Files.deleteIfExists(jarPath);
			} catch (IOException e) {
				log.error("Erro ao deletar o plugin {}", pluginId, e);
			}
    	}
    	Set<String> disabled = disabledIds();
    	if (disabled.remove(pluginId)) {
    		persistDisabled(disabled);
    	}
    }

    @Override
    public void restartBundle(String pluginId) {
    	
    	var plugin = pluginManager.getPlugin(pluginId);
    	PluginState state = plugin.getPluginState();
    	
    	if(state.equals(PluginState.STARTED)) {
    		pluginManager.stopPlugin(pluginId);
    		fireLifecycle(pluginId, OsgiPlugin::stop);
    	}
    	if(state.equals(PluginState.STOPPED) || state.equals(PluginState.RESOLVED)) {
    		pluginManager.startPlugin(pluginId);
    		var pluginStart = pluginManager.getPlugin(pluginId);
    		loadgetExtensions(pluginId, pluginStart, true);
    	}
    }

    @Override
    public void uninstallBundle(String pluginId) {
    	
        boolean success = false;
        
        var plugin = pluginManager.getPlugin(pluginId);
        
        log.trace("{}: {}", pluginId,plugin.getPluginState());
        
        fireLifecycle(pluginId, OsgiPlugin::dispose);
        
        log.trace(
        		"uninstallBundle deletePlugin "+
        				(success = pluginManager.deletePlugin(pluginId))
        		)	;
        log.trace(
        		"uninstallBundle unloadPlugin "+
        				(success = pluginManager.unloadPlugin(pluginId))
        		)	;
        
        extensionsByPlugin.remove(pluginId);
        
        if (!success) {
        	log.trace("Falha ao desinstalar o plugin {}", pluginId);
        }
    }

    @Override
    public void disablePlugin(String pluginId) {
    	if (pluginId == null || pluginId.isBlank()) {
    		return;
    	}
    	var plugin = pluginManager.getPlugin(pluginId);
    	if (plugin != null && plugin.getPluginState() == PluginState.STARTED) {
    		stopBundle(pluginId);
    	}
    	Set<String> disabled = disabledIds();
    	disabled.add(pluginId);
    	persistDisabled(disabled);
    	log.info("Plugin desativado: {}", pluginId);
    }

    @Override
    public void enablePlugin(String pluginId) {
    	if (pluginId == null || pluginId.isBlank()) {
    		return;
    	}
    	Set<String> disabled = disabledIds();
    	disabled.remove(pluginId);
    	persistDisabled(disabled);
    	
    	var plugin = pluginManager.getPlugin(pluginId);
    	if (plugin == null) {
    		String jar = findJarByPluginId(pluginId);
    		if (jar != null) {
    			installBundle(jar, true);
    		} else {
    			log.warn("Jar do plugin {} não encontrado para ativação", pluginId);
    		}
    	} else if (plugin.getPluginState() != PluginState.STARTED) {
    		restartBundle(pluginId);
    	}
    	log.info("Plugin ativado: {}", pluginId);
    }

    @Override
    public boolean isPluginDisabled(String pluginId) {
    	return pluginId != null && disabledIds().contains(pluginId);
    }

    private void fireLifecycle(String pluginId, Consumer<OsgiPlugin> action) {
    	List<ExtensionPoint> extensions = extensionsByPlugin.getOrDefault(pluginId, List.of());
    	extensions.stream()
    		.filter(OsgiPlugin.class::isInstance)
    		.map(OsgiPlugin.class::cast)
    		.forEach(action);
    }

    private Set<String> disabledIds() {
    	String raw = settingsService == null ? "" : settingsService.get(SYSTEM_NS, DISABLED_KEY, "");
    	if (raw == null || raw.isBlank()) {
    		return new LinkedHashSet<>();
    	}
    	return Arrays.stream(raw.split(","))
    			.map(String::trim)
    			.filter(s -> !s.isEmpty())
    			.collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private void persistDisabled(Set<String> disabled) {
    	if (settingsService == null) {
    		return;
    	}
    	settingsService.set(SYSTEM_NS, DISABLED_KEY, String.join(",", disabled));
    }

    private String findJarByPluginId(String pluginId) {
    	String pluginsDir = System.getProperty("app.home.plugins");
    	if (pluginsDir == null) {
    		return null;
    	}
    	File[] files = new File(pluginsDir).listFiles((dir, name) -> name.endsWith(".jar"));
    	if (files == null) {
    		return null;
    	}
    	for (File file : files) {
    		try {
    			Properties props = getPluginProperties(file.toPath());
    			if (pluginId.equals(props.getProperty("plugin.id"))) {
    				return file.getCanonicalPath();
    			}
    		} catch (RuntimeException e) {
    			log.trace("Ignorando arquivo que não é plugin: {}", file.getName());
    		} catch (IOException e) {
    			log.error("Erro ao obter caminho do plugin {}", file.getName(), e);
    		}
    	}
    	return null;
    }

	@Override
	public void registerPlugin(Class classPlugin, BiConsumer putter ) {
		pluginPaths.put((Class<ExtensionPoint>)classPlugin, (BiConsumer<ExtensionPoint, Plugin>) putter );
	}

	@Override
	public List<Plugin> bundles() {
		// TODO Auto-generated method stub
		return pluginManager.getPlugins()
				.stream()
				.map(e -> new Plugin(e.getPluginId(), e.getDescriptor().getVersion() , e.getPluginState().name(), e.getDescriptor().getPluginDescription()) )
				.toList();
	}

	@Override
	public List<Plugin> availablePlugins() {
		Map<String, Plugin> result = new LinkedHashMap<>();

		pluginManager.getPlugins().forEach(p -> {
			Plugin dto = new Plugin(p.getPluginId(), p.getDescriptor().getVersion(), p.getPluginState().name(),
					p.getDescriptor().getPluginDescription());
			result.put(p.getPluginId(), dto);
		});

		String pluginsDir = System.getProperty("app.home.plugins");
		if (pluginsDir != null) {
			File[] files = new File(pluginsDir).listFiles((dir, name) -> name.endsWith(".jar"));
			if (files != null) {
				for (File file : files) {
					try {
						Properties props = getPluginProperties(file.toPath());
						String id = props.getProperty("plugin.id");
						if (id != null && !result.containsKey(id)) {
							String state = isPluginDisabled(id) ? "DISABLED" : "NOT_LOADED";
							result.put(id, new Plugin(id, props.getProperty("plugin.version"), state,
									props.getProperty("plugin.description")));
						}
					} catch (RuntimeException e) {
						log.trace("Ignorando arquivo que não é plugin: {}", file.getName());
					}
				}
			}
		}

		return new ArrayList<>(result.values());
	}

	@Override
	public void loadPlugins() {
		this.pluginManager.loadPlugins();
	}

	@Override
	public void copyInstallBundle(String canonicalPath) {
		Path sourceFile = Path.of(canonicalPath);
		Path destinationDir = Path.of(System.getProperty("app.home.plugins"));
        try {
        	// Certifique-se de que o diretório de destino existe
            File dir = destinationDir.toFile();
            if (!dir.exists()) {
                dir.mkdirs(); // Cria o diretório e subdiretórios se eles não existirem
            }

            // Caminho do arquivo dentro do diretório de destino
            Path destinationFile = destinationDir.resolve(sourceFile.getFileName());

            
            // Copiar o arquivo
            Files.copy(sourceFile, destinationFile, StandardCopyOption.REPLACE_EXISTING);
            log.trace("Arquivo copiado com sucesso para: " + destinationFile);
        } catch (IOException e) {
        	log.error("Erro ao copiar o arquivo: {}" , e.getMessage());
        }
		
	}
	
	public static Properties getPluginProperties(Path pluginPath)  {
		try {
			Properties properties = new Properties();
			// Abra o JAR e leia o arquivo "plugin.properties"
			try (JarFile jarFile = new JarFile(pluginPath.toFile())) {
				InputStream inputStream = jarFile.getInputStream(jarFile.getEntry("plugin.properties"));
				properties.load(inputStream);
			}
			return properties;
		} catch (Exception e) {
			throw new RuntimeException("não é um plugin");
		}
    }
}