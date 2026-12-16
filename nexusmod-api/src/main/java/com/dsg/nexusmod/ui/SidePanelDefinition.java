package com.dsg.nexusmod.ui;

import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Definição descritiva de um painel lateral. O ciclo de vida do objeto
 * criado pela fábrica é gerenciado pelo host via anotações
 * {@code @OnInit/@OnChange/@OnHide/@OnDispose}.
 */
public final class SidePanelDefinition {

	private final String id;
	private final String title;
	private final String iconDescription;
	private final SidePanelMode mode;
	private final int preferredWidth;
	private final int minWidth;
	private final int maxWidth;
	private final boolean collapsible;
	private final boolean startCollapsed;
	private final int order;
	private final Supplier<Object> factory;
	private final Consumer<Object> disposer;

	private SidePanelDefinition(Builder builder) {
		this.id = Objects.requireNonNull(builder.id, "id");
		this.title = builder.title == null ? builder.id : builder.title;
		this.iconDescription = builder.iconDescription;
		this.mode = builder.mode == null ? SidePanelMode.DOCKED : builder.mode;
		this.preferredWidth = builder.preferredWidth;
		this.minWidth = builder.minWidth;
		this.maxWidth = builder.maxWidth;
		this.collapsible = builder.collapsible;
		this.startCollapsed = builder.startCollapsed;
		this.order = builder.order;
		this.factory = builder.factory == null ? () -> null : builder.factory;
		this.disposer = builder.disposer;
	}

	public static Builder builder() {
		return new Builder();
	}

	public String id() {
		return id;
	}

	public String title() {
		return title;
	}

	public String iconDescription() {
		return iconDescription;
	}

	public SidePanelMode mode() {
		return mode;
	}

	public int preferredWidth() {
		return preferredWidth;
	}

	public int minWidth() {
		return minWidth;
	}

	public int maxWidth() {
		return maxWidth;
	}

	public boolean collapsible() {
		return collapsible;
	}

	public boolean startCollapsed() {
		return startCollapsed;
	}

	public int order() {
		return order;
	}

	public Object create() {
		return factory.get();
	}

	public void dispose(Object panel) {
		if (disposer != null) {
			disposer.accept(panel);
		} else if (panel instanceof AutoCloseable closeable) {
			try {
				closeable.close();
			} catch (Exception e) {
				throw new IllegalStateException("Erro ao descartar painel " + id, e);
			}
		}
	}

	public static final class Builder {
		private String id;
		private String title;
		private String iconDescription;
		private SidePanelMode mode = SidePanelMode.DOCKED;
		private int preferredWidth = 380;
		private int minWidth = 280;
		private int maxWidth;
		private boolean collapsible = true;
		private boolean startCollapsed;
		private int order = 100;
		private Supplier<Object> factory;
		private Consumer<Object> disposer;

		public Builder id(String id) {
			this.id = id;
			return this;
		}

		public Builder title(String title) {
			this.title = title;
			return this;
		}

		public Builder iconDescription(String iconDescription) {
			this.iconDescription = iconDescription;
			return this;
		}

		public Builder mode(SidePanelMode mode) {
			this.mode = mode;
			return this;
		}

		public Builder preferredWidth(int preferredWidth) {
			this.preferredWidth = preferredWidth;
			return this;
		}

		public Builder minWidth(int minWidth) {
			this.minWidth = minWidth;
			return this;
		}

		public Builder maxWidth(int maxWidth) {
			this.maxWidth = maxWidth;
			return this;
		}

		public Builder collapsible(boolean collapsible) {
			this.collapsible = collapsible;
			return this;
		}

		public Builder startCollapsed(boolean startCollapsed) {
			this.startCollapsed = startCollapsed;
			return this;
		}

		public Builder order(int order) {
			this.order = order;
			return this;
		}

		public Builder factory(Supplier<Object> factory) {
			this.factory = factory;
			return this;
		}

		public Builder disposer(Consumer<Object> disposer) {
			this.disposer = disposer;
			return this;
		}

		public SidePanelDefinition build() {
			return new SidePanelDefinition(this);
		}
	}
}
