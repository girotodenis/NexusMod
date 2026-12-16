package com.dsg.nexusmod.ui;

import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Definição descritiva de uma tela contribuída por um plugin. A fábrica pode
 * devolver qualquer objeto de tela (por exemplo um controller ou um JPanel do
 * próprio plugin); o host cuida da renderização e do ciclo de vida.
 */
public final class ScreenDefinition {

	private final String id;
	private final String title;
	private final String group;
	private final int order;
	private final String iconDescription;
	private final Supplier<Object> factory;
	private final Consumer<Object> disposer;

	private ScreenDefinition(Builder builder) {
		this.id = Objects.requireNonNull(builder.id, "id");
		this.title = builder.title == null ? builder.id : builder.title;
		this.group = builder.group;
		this.order = builder.order;
		this.iconDescription = builder.iconDescription;
		this.factory = builder.factory == null ? () -> null : builder.factory;
		this.disposer = builder.disposer;
	}

	public static Builder builder() {
		return new Builder();
	}

	public static ScreenDefinition of(String id, String title, Supplier<Object> factory) {
		return builder().id(id).title(title).factory(factory).build();
	}

	public String id() {
		return id;
	}

	public String title() {
		return title;
	}

	public String group() {
		return group;
	}

	public int order() {
		return order;
	}

	public String iconDescription() {
		return iconDescription;
	}

	public Object create() {
		return factory.get();
	}

	public void dispose(Object screen) {
		if (disposer != null) {
			disposer.accept(screen);
		} else if (screen instanceof AutoCloseable closeable) {
			try {
				closeable.close();
			} catch (Exception e) {
				throw new IllegalStateException("Erro ao descartar tela " + id, e);
			}
		}
	}

	public static final class Builder {
		private String id;
		private String title;
		private String group;
		private int order;
		private String iconDescription;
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

		public Builder group(String group) {
			this.group = group;
			return this;
		}

		public Builder order(int order) {
			this.order = order;
			return this;
		}

		public Builder iconDescription(String iconDescription) {
			this.iconDescription = iconDescription;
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

		public ScreenDefinition build() {
			return new ScreenDefinition(this);
		}
	}
}
