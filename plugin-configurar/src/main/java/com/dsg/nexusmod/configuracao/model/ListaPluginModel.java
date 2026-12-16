package com.dsg.nexusmod.configuracao.model;

import java.util.List;

import com.dsg.nexusmod.model.ModelObserver;
import com.dsg.nexusmod.model.ObservableModel;
import com.dsg.nexusmod.osgi.Plugin;

public class ListaPluginModel implements PluginObserver {


	private final ObservableModel<List<PluginModel>> model;
	List<PluginModel> plugins;
	
	public ListaPluginModel(List<PluginModel> plugins) {
		this.model = new ObservableModel<>(plugins);
		this.plugins = plugins;
	}
	
	public void add(PluginModel plugin) {
		plugin.addObserver(this);
		this.plugins.add(plugin);
		notifyObservers();
	}
	
	public void add(List<PluginModel> plugins) {
		this.plugins.clear();
		this.plugins.forEach(p -> p.removeObserver(this));
		
		plugins.forEach(p ->{
			p.removeObserver(this);
			this.plugins.add(p);
		});
		
		notifyObservers();
	}

	
	public void remove(Plugin plugin) {
		this.plugins = this.plugins.stream()
			.filter(p -> !p.getPlugin().getPluginId().equals(plugin.getPluginId()))
			.toList();
		notifyObservers();
	}

	public void clear() {
		plugins.clear();
		notifyObservers();
	}

	@Override
	public void update(Plugin model) {
		notifyObservers();
	}
	

	public List<PluginModel> getModel() {
		return model.getModel();
	}

	public void addObserver(ModelObserver<List<PluginModel>> observer) {
		model.addObserver(observer);
	}

	public void removeObserver(ModelObserver<List<PluginModel>> observer) {
		model.removeObserver(observer);
	}

	public void clearObservers() {
		model.clearObservers();
	}

	public void notifyObservers() {
		model.notifyObservers();
	}

}
