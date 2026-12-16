package com.dsg.nexusmod.osgi.pf4j;

import javax.swing.JPanel;
import javax.swing.SwingUtilities;

import com.dsg.nexusmod.controller.ControllerContent;
import com.dsg.nexusmod.events.EventBus;
import com.dsg.nexusmod.events.OpenSettingsRequested;
import com.dsg.nexusmod.events.Subscription;
import com.dsg.nexusmod.ui.lifecycle.OnDispose;
import com.dsg.nexusmod.ui.lifecycle.OnHide;
import com.dsg.nexusmod.ui.lifecycle.OnInit;

/**
 * Controlador de conteúdo Swing de fixture usado pelos testes de ciclo de vida.
 *
 * <p>Registra cada fase do ciclo de vida ({@code ui.init}, {@code ui.hide}, {@code ui.dispose},
 * {@code ui.panel}) no {@link PluginLifecycleProbe}, incluindo se a execução ocorreu na EDT
 * ({@code .edt}) ou fora dela ({@code .off-edt}). Também assina o {@link EventBus} do host em
 * {@link #onInit()} e cancela a assinatura em {@link #onDispose()} para permitir a detecção de
 * vazamentos.</p>
 */
public class LifecycleTestController implements ControllerContent<JPanel> {

	private final String kind;
	private final EventBus events;
	private Subscription subscription;
	private JPanel panel;

	/**
	 * Cria o controlador de fixture.
	 *
	 * @param kind identificador lógico do controlador ({@code screen}, {@code dock} ou
	 * {@code overlay})
	 * @param events barramento de eventos do host, opcional
	 */
	public LifecycleTestController(String kind, EventBus events) {
		this.kind = kind;
		this.events = events;
	}

	/**
	 * Callback de inicialização: registra a fase na EDT e, se houver barramento, assina
	 * {@link OpenSettingsRequested} para registrar {@code ui.listener.&lt;kind&gt;}.
	 */
	@OnInit
	public void onInit() {
		recordEdt("ui.init", kind);
		if (events != null) {
			subscription = events.subscribe(OpenSettingsRequested.class,
					event -> PluginLifecycleProbe.record(LifecycleFixturePlugin.PLUGIN_ID, "ui.listener." + kind));
		}
	}

	/**
	 * Callback de ocultação: registra {@code ui.hide.&lt;kind&gt;} no probe.
	 */
	@OnHide
	public void onHide() {
		PluginLifecycleProbe.record(LifecycleFixturePlugin.PLUGIN_ID, "ui.hide." + kind);
	}

	/**
	 * Callback de descarte: registra a fase na EDT e cancela a assinatura do barramento, evitando
	 * referências pendentes.
	 */
	@OnDispose
	public void onDispose() {
		recordEdt("ui.dispose", kind);
		if (subscription != null) {
			subscription.unsubscribe();
			subscription = null;
		}
	}

	/**
	 * Cria sob demanda e retorna o painel Swing do controlador, registrando a fase {@code ui.panel}.
	 *
	 * @return painel Swing nomeado {@code lifecycle-&lt;kind&gt;}
	 */
	@Override
	public JPanel getPanel() {
		if (panel == null) {
			panel = new JPanel();
			panel.setName("lifecycle-" + kind);
			recordEdt("ui.panel", kind);
		}
		return panel;
	}

	/**
	 * Registra a fase no probe indicando se a thread atual é a Event Dispatch Thread.
	 *
	 * @param phase nome da fase do ciclo de vida
	 * @param kind identificador lógico do controlador
	 */
	private static void recordEdt(String phase, String kind) {
		String suffix = SwingUtilities.isEventDispatchThread() ? ".edt" : ".off-edt";
		PluginLifecycleProbe.record(LifecycleFixturePlugin.PLUGIN_ID, phase + suffix + "." + kind);
	}
}
