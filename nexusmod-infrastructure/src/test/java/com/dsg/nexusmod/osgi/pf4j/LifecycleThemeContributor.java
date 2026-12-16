package com.dsg.nexusmod.osgi.pf4j;

import org.pf4j.Extension;

import com.dsg.nexusmod.ui.ThemeContributor;

@Extension
public class LifecycleThemeContributor implements ThemeContributor {

	@Override
	public String id() {
		return "lifecycle-theme";
	}

	@Override
	public String name() {
		return "Lifecycle Theme";
	}

	@Override
	public String lookAndFeelClassName() {
		return "javax.swing.plaf.metal.MetalLookAndFeel";
	}
}
