package com.dsg.nexusmod.osgi.pf4j;

import org.pf4j.Extension;

import com.dsg.nexusmod.di.Inject;
import com.dsg.nexusmod.events.CarteiraAlteradaEvent;
import com.dsg.nexusmod.events.Observer;
import com.dsg.nexusmod.events.ObserverExtension;
import com.dsg.nexusmod.events.OpenSettingsRequested;
import com.dsg.nexusmod.osgi.PluginServices;
import com.dsg.nexusmod.ui.lifecycle.OnDispose;
import com.dsg.nexusmod.ui.lifecycle.OnInit;

/**
 * Extensão de fixture que atua como observer e também como sonda de ciclo de vida.
 *
 * <p>Registra no {@link PluginLifecycleProbe} os eventos {@code init}, {@code services},
 * {@code DISPOSE} e os recebimentos de observers {@code observer.settings} e
 * {@code observer.carteira}, permitindo verificar injeção, callbacks e entrega de eventos durante o
 * ciclo de vida do plugin.</p>
 */
@Extension
public class LifecycleProbeExtension implements ObserverExtension {

	@Inject
	private PluginServices services;

	/**
	 * Callback de inicialização: registra {@code init} e, se {@link PluginServices} foi injetado,
	 * registra também {@code services}.
	 */
	@OnInit
	void onInit() {
		PluginLifecycleProbe.record(LifecycleFixturePlugin.PLUGIN_ID, "init");
		if (services != null) {
			PluginLifecycleProbe.record(LifecycleFixturePlugin.PLUGIN_ID, "services");
		}
	}

	/**
	 * Callback de descarte: registra {@link PluginLifecycleProbe#DISPOSE}.
	 */
	@OnDispose
	void onDispose() {
		PluginLifecycleProbe.record(LifecycleFixturePlugin.PLUGIN_ID, PluginLifecycleProbe.DISPOSE);
	}

	/**
	 * Observer de abertura de configurações; registra {@code observer.settings}.
	 *
	 * @param event evento de solicitação de configurações
	 */
	@Observer
	public void onSettings(OpenSettingsRequested event) {
		PluginLifecycleProbe.record(LifecycleFixturePlugin.PLUGIN_ID, "observer.settings");
	}

	/**
	 * Observer de alteração de carteira; registra {@code observer.carteira}.
	 *
	 * @param event evento de alteração de carteira
	 */
	@Observer
	public void onCarteira(CarteiraAlteradaEvent event) {
		PluginLifecycleProbe.record(LifecycleFixturePlugin.PLUGIN_ID, "observer.carteira");
	}
}
