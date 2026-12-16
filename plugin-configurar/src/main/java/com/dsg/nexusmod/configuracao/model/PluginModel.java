package com.dsg.nexusmod.configuracao.model;

import com.dsg.nexusmod.model.ModelObserver;
import com.dsg.nexusmod.model.ObservableModel;
import com.dsg.nexusmod.osgi.Plugin;

public class PluginModel {

	private final ObservableModel<Plugin> model;
	private Plugin plugin;
	private boolean disable = false;
	private boolean notificacao = false;

	public PluginModel(Plugin plugin) {
		this.model = new ObservableModel<>(plugin);
		this.plugin = plugin;
	}

	public Plugin getPlugin() {
		return plugin;
	}

	public void setState(String state) {
		this.getModel().setState(state);
		notifyObservers();
	}

	public String getPluginId() {
		return plugin.getPluginId();
	}

	public String getDescription() {
		return plugin.getDescription();
	}

	public String getVersao() {
		return plugin.version();
	}

	public String getState() {
		return plugin.state().name();
	}

	public boolean isDisable() {
		return disable;
	}
	
	public boolean isNotificacao() {
		return notificacao;
	}

	public void setNotificacao(boolean notificacao) {
		this.notificacao = notificacao;
	}

	public void setDisable(boolean disable) {
		this.disable = disable;
		notifyObservers();
	}

	public Plugin getModel() {
		return model.getModel();
	}

	public void addObserver(ModelObserver<Plugin> observer) {
		model.addObserver(observer);
	}

	public void removeObserver(ModelObserver<Plugin> observer) {
		model.removeObserver(observer);
	}

	public void clearObservers() {
		model.clearObservers();
	}

	public void notifyObservers() {
		model.notifyObservers();
	}

}
