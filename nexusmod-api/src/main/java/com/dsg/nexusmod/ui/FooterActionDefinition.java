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
 *
 * <p>Implementações de {@link FooterActionProvider} devolvem instâncias desta
 * classe; o host as renderiza como botões (ou menus, quando há
 * {@link #items()}) na barra de rodapé. A ação pode ser um comando simples
 * ({@link #onAction(UiHost)}) ou um menu com múltiplos itens
 * ({@link Item}). O estado habilitado/ativo é reavaliado dinamicamente via
 * {@link #active()} (ver
 * {@link com.dsg.nexusmod.controller.SidePanelHost#refreshFooterActions()}).</p>
 *
 * <p>Instâncias são construídas com {@link #builder()} e são imutáveis após a
 * construção; os {@link java.util.function.Supplier}/{@link BooleanSupplier}
 * internos podem ser avaliados repetidamente na thread de interface.</p>
 *
 * @see FooterActionProvider
 * @see Item
 */
public final class FooterActionDefinition {

	/**
	 * Item individual de uma ação de rodapé (usado em menus e separadores).
	 *
	 * @param text            texto exibido no item; {@code null} em separadores
	 * @param iconDescription descrição/chave do ícone; pode ser {@code null}
	 * @param enabled         se o item está habilitado para acionamento
	 * @param isSeparator     se o item representa um separador visual
	 * @param action          ação executada ao acionar o item; recebe o
	 *                        {@link UiHost}; {@code null} em separadores
	 */
	public record Item(String text, String iconDescription, boolean enabled, boolean isSeparator,
			Consumer<UiHost> action) {

		/** Instância compartilhada do item separador. */
		private static final Item SEPARATOR = new Item(null, null, false, true, null);

		/**
		 * Cria um item habilitado, sem ícone e não separador.
		 *
		 * @param text   texto exibido
		 * @param action ação executada ao acionar o item
		 */
		public Item(String text, Consumer<UiHost> action) {
			this(text, null, true, false, action);
		}

		/**
		 * Cria um item com texto, ícone, estado habilitado e ação.
		 *
		 * @param text            texto exibido
		 * @param iconDescription descrição/chave do ícone
		 * @param enabled         se o item está habilitado
		 * @param action          ação executada ao acionar o item
		 */
		public Item(String text, String iconDescription, boolean enabled, Consumer<UiHost> action) {
			this(text, iconDescription, enabled, false, action);
		}

		/**
		 * Retorna o item separador compartilhado.
		 *
		 * @return item que representa um separador visual
		 */
		public static Item separator() {
			return SEPARATOR;
		}


	}

	/** Identificador único da ação no rodapé. */
	private final String id;
	/** Texto de dica exibido ao passar o mouse; padrão igual ao id. */
	private final String tooltip;
	/** Descrição/chave do ícone resolvida pelo host. */
	private final String iconDescription;
	/** Ordem de exibição no rodapé (menor primeiro). */
	private final int order;
	/** Avalia se a ação está ativa/habilitada no momento. */
	private final BooleanSupplier active;
	/** Ação executada ao acionar o botão principal. */
	private final Consumer<UiHost> onAction;
	/** Itens de menu exibidos quando a ação funciona como menu. */
	private final Supplier<List<Item>> items;

	/**
	 * Constrói a definição a partir do builder, aplicando padrões seguros.
	 *
	 * @param builder builder preenchido
	 * @throws NullPointerException se o id não tiver sido informado
	 */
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

	/**
	 * Cria um novo builder de ação de rodapé.
	 *
	 * @return builder vazio
	 */
	public static Builder builder() {
		return new Builder();
	}

	/**
	 * Retorna o identificador da ação.
	 *
	 * @return identificador único
	 */
	public String id() {
		return id;
	}

	/**
	 * Retorna o texto de dica da ação.
	 *
	 * @return tooltip (ou o id, se não informado)
	 */
	public String tooltip() {
		return tooltip;
	}

	/**
	 * Retorna a descrição/chave do ícone.
	 *
	 * @return descrição do ícone, possivelmente {@code null}
	 */
	public String iconDescription() {
		return iconDescription;
	}

	/**
	 * Retorna a ordem de exibição no rodapé.
	 *
	 * @return ordem da ação
	 */
	public int order() {
		return order;
	}

	/**
	 * Avalia se a ação está ativa/habilitada.
	 *
	 * <p>Invoca o {@link BooleanSupplier} configurado a cada chamada; pode ser
	 * chamado na thread de interface.</p>
	 *
	 * @return resultado do avaliador (padrão {@code false})
	 */
	public boolean active() {
		return active.getAsBoolean();
	}

	/**
	 * Executa a ação principal, se houver.
	 *
	 * @param host host de UI passado à ação
	 */
	public void onAction(UiHost host) {
		onAction.accept(host);
	}

	/**
	 * Retorna os itens de menu associados à ação.
	 *
	 * @return lista de itens (vazia se o supplier devolver {@code null} ou não
	 *         houver itens)
	 */
	public List<Item> items() {
		List<Item> list = items.get();
		return list == null ? List.of() : list;
	}

	/**
	 * Builder fluente para {@link FooterActionDefinition}.
	 */
	public static final class Builder {
		/** Identificador da ação (obrigatório). */
		private String id;
		/** Texto de dica opcional. */
		private String tooltip;
		/** Descrição/chave do ícone opcional. */
		private String iconDescription;
		/** Ordem padrão da ação no rodapé. */
		private int order = 100;
		/** Avaliador opcional de estado ativo. */
		private BooleanSupplier active;
		/** Ação principal opcional. */
		private Consumer<UiHost> onAction;
		/** Fornecedor opcional de itens de menu. */
		private Supplier<List<Item>> items;

		/**
		 * Define o identificador da ação.
		 *
		 * @param id identificador único
		 * @return este builder
		 */
		public Builder id(String id) {
			this.id = id;
			return this;
		}

		/**
		 * Define o texto de dica exibido ao usuário.
		 *
		 * @param tooltip texto de dica
		 * @return este builder
		 */
		public Builder tooltip(String tooltip) {
			this.tooltip = tooltip;
			return this;
		}

		/**
		 * Define a descrição/chave do ícone.
		 *
		 * @param iconDescription descrição do ícone
		 * @return este builder
		 */
		public Builder iconDescription(String iconDescription) {
			this.iconDescription = iconDescription;
			return this;
		}

		/**
		 * Define a ordem de exibição no rodapé.
		 *
		 * @param order ordem (menor exibido primeiro)
		 * @return este builder
		 */
		public Builder order(int order) {
			this.order = order;
			return this;
		}

		/**
		 * Define o avaliador do estado ativo/habilitado da ação.
		 *
		 * @param active supplier booleano
		 * @return este builder
		 */
		public Builder active(BooleanSupplier active) {
			this.active = active;
			return this;
		}

		/**
		 * Define a ação executada ao acionar o botão.
		 *
		 * @param onAction consumidor que recebe o {@link UiHost}
		 * @return este builder
		 */
		public Builder onAction(Consumer<UiHost> onAction) {
			this.onAction = onAction;
			return this;
		}

		/**
		 * Define o fornecedor dos itens de menu da ação.
		 *
		 * @param items supplier de itens
		 * @return este builder
		 */
		public Builder items(Supplier<List<Item>> items) {
			this.items = items;
			return this;
		}

		/**
		 * Constrói a definição.
		 *
		 * @return nova {@link FooterActionDefinition}
		 */
		public FooterActionDefinition build() {
			return new FooterActionDefinition(this);
		}
	}
}
