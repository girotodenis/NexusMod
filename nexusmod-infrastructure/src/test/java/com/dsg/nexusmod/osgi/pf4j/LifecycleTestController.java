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

public class LifecycleTestController implements ControllerContent<JPanel> {

	private final String kind;
	private final EventBus events;
	private Subscription subscription;
	private JPanel panel;

	public LifecycleTestController(String kind, EventBus events) {
		this.kind = kind;
		this.events = events;
	}

	@OnInit
	public void onInit() {
		recordEdt("ui.init", kind);
		if (events != null) {
			subscription = events.subscribe(OpenSettingsRequested.class,
					event -> PluginLifecycleProbe.record(LifecycleFixturePlugin.PLUGIN_ID, "ui.listener." + kind));
		}
	}

	@OnHide
	public void onHide() {
		PluginLifecycleProbe.record(LifecycleFixturePlugin.PLUGIN_ID, "ui.hide." + kind);
	}

	@OnDispose
	public void onDispose() {
		recordEdt("ui.dispose", kind);
		if (subscription != null) {
			subscription.unsubscribe();
			subscription = null;
		}
	}

	@Override
	public JPanel getPanel() {
		if (panel == null) {
			panel = new JPanel();
			panel.setName("lifecycle-" + kind);
			recordEdt("ui.panel", kind);
		}
		return panel;
	}

	private static void recordEdt(String phase, String kind) {
		String suffix = SwingUtilities.isEventDispatchThread() ? ".edt" : ".off-edt";
		PluginLifecycleProbe.record(LifecycleFixturePlugin.PLUGIN_ID, phase + suffix + "." + kind);
	}
}
