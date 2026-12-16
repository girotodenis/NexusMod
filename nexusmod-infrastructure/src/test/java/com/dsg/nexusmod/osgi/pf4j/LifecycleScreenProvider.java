package com.dsg.nexusmod.osgi.pf4j;

import java.util.List;

import org.pf4j.Extension;

import com.dsg.nexusmod.di.Inject;
import com.dsg.nexusmod.osgi.PluginServices;
import com.dsg.nexusmod.ui.ScreenDefinition;
import com.dsg.nexusmod.ui.ScreenProvider;

@Extension
public class LifecycleScreenProvider implements ScreenProvider {

	@Inject
	private PluginServices services;

	@Override
	public List<ScreenDefinition> screens() {
		return List.of(ScreenDefinition.builder()
				.id("lifecycle-screen")
				.title("Lifecycle Screen")
				.group("Lifecycle")
				.order(1)
				.iconDescription("FileView.fileIcon")
				.factory(() -> new LifecycleTestController("screen", services == null ? null : services.events()))
				.build());
	}
}
