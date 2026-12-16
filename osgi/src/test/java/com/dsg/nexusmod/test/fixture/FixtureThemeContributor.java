package com.dsg.nexusmod.test.fixture;

import javax.swing.LookAndFeel;
import javax.swing.plaf.metal.MetalLookAndFeel;

import org.pf4j.Extension;

import com.dsg.nexusmod.ui.ThemeContributor;

@Extension
public class FixtureThemeContributor implements ThemeContributor {

	@Override
	public String id() {
		return "fixture-theme";
	}

	@Override
	public String name() {
		return "Fixture Theme";
	}

	@Override
	public Class<? extends LookAndFeel> lookAndFeel() {
		return MetalLookAndFeel.class;
	}
}
