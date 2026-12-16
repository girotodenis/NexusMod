package com.dsg.nexusmod.osgi.pf4j;

import java.util.List;

import org.pf4j.Extension;

import com.dsg.nexusmod.ui.SettingsContributor;
import com.dsg.nexusmod.ui.SettingsField;

@Extension
public class SettingsContributorFixture implements SettingsContributor {

	@Override
	public String id() {
		return "legacy-settings";
	}

	@Override
	public String title() {
		return "Legacy Settings";
	}

	@Override
	public List<SettingsField> fields() {
		return List.of(SettingsField.bool("enabled", "Enabled", true));
	}
}
