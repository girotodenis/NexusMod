package com.dsg.nexusmod.osgi.pf4j;

import javax.swing.JPanel;

import org.pf4j.Extension;

import com.dsg.nexusmod.ui.SettingsContributor;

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
	public JPanel createPanel() {
		return new JPanel();
	}
}
