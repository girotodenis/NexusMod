package com.dsg.nexusmod.configuracao.controller;

import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.File;
import java.util.ArrayList;

import javax.swing.JFileChooser;
import javax.swing.filechooser.FileNameExtensionFilter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.configuracao.model.ListaPluginModel;
import com.dsg.nexusmod.configuracao.model.PluginModel;
import com.dsg.nexusmod.configuracao.model.PluginObserver;
import com.dsg.nexusmod.configuracao.ui.ConfiguracaoView;
import com.dsg.nexusmod.controller.AbstractEventListener;
import com.dsg.nexusmod.events.LoadMenuRequested;
import com.dsg.nexusmod.events.MenuItemBadgeChanged;
import com.dsg.nexusmod.events.MenuItemVisibilityChanged;
import com.dsg.nexusmod.events.PluginNotificationChanged;
import com.dsg.nexusmod.controller.ControllerContent;
import com.dsg.nexusmod.controller.ControllerRoot;
import com.dsg.nexusmod.osgi.OSGiFramework;
import com.dsg.nexusmod.osgi.Plugin;
import com.dsg.nexusmod.osgi.PluginState;
import com.dsg.nexusmod.ui.OnChange;
import com.dsg.nexusmod.ui.OnInit;

public class ConfiguracaoController implements ControllerContent<ConfiguracaoView>, OnInit,OnChange, PluginObserver {

	private static final Logger log = LoggerFactory.getLogger(ConfiguracaoController.class);
	
	ConfiguracaoView panel;
	ControllerRoot contextApp;
	int count = 0;
	boolean visible = true;
	OSGiFramework osgiService;
	
	ListaPluginModel listaPlugin = new ListaPluginModel(new ArrayList<>());
	
	final AbstractEventListener<PluginNotificationChanged> enventNotificacao = (data) -> {
		carregarListaPlugins();
		atualizarBadgeNumber(contextApp, data.pluginId());
	};
	
	@Override
	public ConfiguracaoView getPanel() {
		return panel;
	}

	public ConfiguracaoController(OSGiFramework osgiService) {
		this.osgiService = osgiService;
		this.panel = new ConfiguracaoView(listaPlugin);
	}

	@Override
	public void onInit(ControllerRoot contextApp) {
		this.contextApp = contextApp;
		
		if(this.contextApp==null) {
			return ;
		}
		
		
		contextApp.registerEvent(PluginNotificationChanged.class, enventNotificacao);
	}
	
	@Override
	public void onChage(ControllerRoot contextApp) {
		createView(contextApp);
		carregarListaPlugins();
		atualizarBadgeNumber(contextApp, null);
	}

	private void atualizarBadgeNumber(ControllerRoot contextApp, Object data) {
		count = 0;
		listaPlugin.getModel().forEach(p -> {
			if(p.getPluginId().equals(data)) {
				p.setNotificacao(true);
				count++;
			}else if(p.isNotificacao()) {
				count++;
			}
		});
		contextApp.fireEvent(new MenuItemBadgeChanged("Configuração", count));
	}
	

	private void createView(ControllerRoot contextApp) {
		this.panel = new ConfiguracaoView(listaPlugin);
		
		this.panel.file.addActionListener(new ActionListener() {
	            @Override
	            public void actionPerformed(ActionEvent e) {
	                // Criar um JFileChooser
	            	log.trace("abrir");
	                JFileChooser fileChooser = new JFileChooser();
	                fileChooser.setDialogTitle("Selecione um plugin");
	                File defaultDirectory = new File("../");
	                fileChooser.setCurrentDirectory(defaultDirectory);
	                FileNameExtensionFilter jarFilter = new FileNameExtensionFilter("Arquivos JAR (*.jar)", "jar");
	                fileChooser.setFileFilter(jarFilter);
	             // Abrir a janela de diálogo
	                int result = fileChooser.showOpenDialog(contextApp.getFrame());

	                // Verificar se o usuário selecionou um arquivo
	                if (result == JFileChooser.APPROVE_OPTION) {
	                    File selectedFile = fileChooser.getSelectedFile();
	                    try {
	                    	osgiService.copyInstallBundle(selectedFile.getCanonicalPath());
//	                    	osgiService.installBundle(selectedFile.getCanonicalPath(), false);
	                    } catch (Exception e2) {
	                    	log.error("Erro ao instalar o plugin selecionado", e2);
	                    }
	                }
	                
	            }
	        });
	}

	private void carregarListaPlugins() {
		var list = osgiService.bundles().stream().map(p->{
			PluginModel pluginModel = new PluginModel(p);
			pluginModel.setDisable(p.getPluginId().equals("configurar-plugin"));
			pluginModel.addObserver(this);
			return pluginModel;
		}).toList();
		listaPlugin.add(list);
		listaPlugin.notifyObservers();
	}

	public void stop() {
		listaPlugin.clear();
		contextApp.fireEvent(new MenuItemVisibilityChanged("Configuração", false));
	}

	public void start() {
		if(contextApp != null && osgiService != null) {
			listaPlugin.clear();
			onInit(contextApp);
		}
	}

	@Override
	public void update(Plugin plugin) {
		if (plugin.state() == PluginState.STOPPED) {
			this.osgiService.stopBundle(plugin.getPluginId());
		} else if (plugin.state() == PluginState.DELETED) {
			this.osgiService.deleteBundle(plugin.getPluginId());
		} else {
			this.osgiService.restartBundle(plugin.getPluginId());
			contextApp.fireEvent(new LoadMenuRequested());
		}

		contextApp.fireEvent(new PluginNotificationChanged(null));
	}

	

}
