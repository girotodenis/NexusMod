package com.dsg.nexusmod.osgi.pf4j;

import java.util.List;

import org.pf4j.Extension;

import com.dsg.nexusmod.ui.SettingsContributor;
import com.dsg.nexusmod.ui.SettingsField;

@Extension
public class LifecycleSettingsContributor implements SettingsContributor {

	@Override
	public String id() {
		return "lifecycle-settings";
	}

	@Override
	public String title() {
		return "Lifecycle Settings";
	}

	@Override
	public List<SettingsField> fields() {
		return List.of(SettingsField.bool("enabled", "Enabled", true));
	}
}
