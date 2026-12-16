package com.dsg.nexusmod.osgi.pf4j;

import java.util.List;

import org.pf4j.Extension;

import com.dsg.nexusmod.ui.FooterActionDefinition;
import com.dsg.nexusmod.ui.FooterActionProvider;

@Extension
public class LifecycleFooterActionProvider implements FooterActionProvider {

	@Override
	public List<FooterActionDefinition> footerActions() {
		return List.of(FooterActionDefinition.builder()
				.id("lifecycle-footer")
				.tooltip("Lifecycle")
				.iconDescription("FileChooser.detailsViewIcon")
				.build());
	}
}
