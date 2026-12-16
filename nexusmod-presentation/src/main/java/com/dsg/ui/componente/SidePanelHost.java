package com.dsg.ui.componente;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import javax.swing.JPanel;

import com.dsg.nexusmod.ui.SidePanelDefinition;
import com.dsg.nexusmod.ui.SidePanelMode;

/**
 * Modelo/estado dos painéis laterais (DOCKED/OVERLAY): registro, ordenação e
 * painel ativo. A renderização Swing fica em {@code JPanelApp}.
 */
public class SidePanelHost {

	public static class Entry {
		public final String id;
		public final String pluginId;
		public final SidePanelDefinition definition;
		public JPanel contentPanel;
		public int width;
		public boolean collapsed;
		public final int preferredWidth;

		public Entry(String id, String pluginId, SidePanelDefinition definition, JPanel contentPanel,
				int defaultWidth) {
			this.id = id;
			this.pluginId = pluginId;
			this.definition = definition;
			this.contentPanel = contentPanel;
			int preferred = definition.preferredWidth();
			this.preferredWidth = preferred > 0 ? preferred : defaultWidth;
			this.width = this.preferredWidth;
			this.collapsed = definition.collapsible() && definition.startCollapsed();
		}
	}

	private final List<Entry> entries = new ArrayList<>();
	private String activeId;

	public void add(Entry entry) {
		entries.add(entry);
	}

	public boolean remove(String id) {
		Entry entry = find(id);
		if (entry == null) {
			return false;
		}
		entries.remove(entry);
		if (id.equals(activeId)) {
			activeId = null;
		}
		return true;
	}

	public Entry find(String id) {
		if (id == null) {
			return null;
		}
		for (Entry entry : entries) {
			if (id.equals(entry.id)) {
				return entry;
			}
		}
		return null;
	}

	public Entry active() {
		return find(activeId);
	}

	public String activeId() {
		return activeId;
	}

	public void setActive(String id) {
		this.activeId = id == null ? null : id;
	}

	public List<Entry> entries() {
		return entries;
	}

	public List<Entry> docked() {
		List<Entry> result = new ArrayList<>();
		for (Entry entry : entries) {
			if (entry.definition.mode() == SidePanelMode.DOCKED) {
				result.add(entry);
			}
		}
		return result;
	}

	public void sort() {
		entries.sort(Comparator
				.comparingInt((Entry entry) -> entry.definition.order())
				.thenComparing(entry -> entry.id));
	}
}
