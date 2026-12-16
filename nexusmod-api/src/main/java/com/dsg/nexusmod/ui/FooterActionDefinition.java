package com.dsg.nexusmod.ui;

import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

import com.dsg.nexusmod.controller.UiHost;

/**
 * Definição descritiva de uma ação no rodapé da aplicação, sem referência a
 * ícones ou componentes Swing. O ícone é descrito por chave/nome e resolvido
 * pelo host.
 */
public final class FooterActionDefinition {

	public record Item(String text, String iconDescription, boolean enabled, boolean isSeparator,
			Consumer<UiHost> action) {

		private static final Item SEPARATOR = new Item(null, null, false, true, null);

		public Item(String text, Consumer<UiHost> action) {
			this(text, null, true, false, action);
		}

		public Item(String text, String iconDescription, boolean enabled, Consumer<UiHost> action) {
			this(text, iconDescription, enabled, false, action);
		}

		public static Item separator() {
			return SEPARATOR;
		}


	}

	private final String id;
	private final String tooltip;
	private final String iconDescription;
	private final int order;
	private final BooleanSupplier active;
	private final Consumer<UiHost> onAction;
	private final Supplier<List<Item>> items;

	private FooterActionDefinition(Builder builder) {
		this.id = Objects.requireNonNull(builder.id, "id");
		this.tooltip = builder.tooltip == null ? builder.id : builder.tooltip;
		this.iconDescription = builder.iconDescription;
		this.order = builder.order;
		this.active = builder.active == null ? () -> false : builder.active;
		this.onAction = builder.onAction == null ? host -> {
		} : builder.onAction;
		this.items = builder.items == null ? List::of : builder.items;
	}

	public static Builder builder() {
		return new Builder();
	}

	public String id() {
		return id;
	}

	public String tooltip() {
		return tooltip;
	}

	public String iconDescription() {
		return iconDescription;
	}

	public int order() {
		return order;
	}

	public boolean active() {
		return active.getAsBoolean();
	}

	public void onAction(UiHost host) {
		onAction.accept(host);
	}

	public List<Item> items() {
		List<Item> list = items.get();
		return list == null ? List.of() : list;
	}

	public static final class Builder {
		private String id;
		private String tooltip;
		private String iconDescription;
		private int order = 100;
		private BooleanSupplier active;
		private Consumer<UiHost> onAction;
		private Supplier<List<Item>> items;

		public Builder id(String id) {
			this.id = id;
			return this;
		}

		public Builder tooltip(String tooltip) {
			this.tooltip = tooltip;
			return this;
		}

		public Builder iconDescription(String iconDescription) {
			this.iconDescription = iconDescription;
			return this;
		}

		public Builder order(int order) {
			this.order = order;
			return this;
		}

		public Builder active(BooleanSupplier active) {
			this.active = active;
			return this;
		}

		public Builder onAction(Consumer<UiHost> onAction) {
			this.onAction = onAction;
			return this;
		}

		public Builder items(Supplier<List<Item>> items) {
			this.items = items;
			return this;
		}

		public FooterActionDefinition build() {
			return new FooterActionDefinition(this);
		}
	}
}
