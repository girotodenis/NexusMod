package com.dsg.nexusmod.mermar;

import java.util.ArrayList;
import java.util.List;

import com.dsg.nexusmod.controller.UiHost;

final class UiHostFake implements UiHost {

	final List<String> abertos = new ArrayList<>();
	final List<String> alternados = new ArrayList<>();
	int fechamentos;

	@Override
	public void openSidePanel(String id) {
		abertos.add(id);
	}

	@Override
	public void toggleSidePanel(String id) {
		alternados.add(id);
	}

	@Override
	public void closeSidePanel() {
		fechamentos++;
	}
}
