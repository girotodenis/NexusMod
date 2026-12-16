package com.dsg.nexusmod.test.fixture;

import javax.swing.JPanel;

import org.pf4j.Extension;

import com.dsg.nexusmod.ui.SettingsContributor;

@Extension
public class FixtureSettingsContributor implements SettingsContributor {

	@Override
	public String id() {
		return "fixture-settings";
	}

	@Override
	public String title() {
		return "Fixture";
	}

	@Override
	public JPanel createPanel() {
		return new JPanel();
	}
}
