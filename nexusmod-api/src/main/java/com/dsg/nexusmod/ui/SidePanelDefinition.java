package com.dsg.nexusmod.ui;

import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Definição descritiva de um painel lateral. O ciclo de vida do objeto
 * criado pela fábrica é gerenciado pelo host via anotações
 * {@code @OnInit/@OnChange/@OnHide/@OnDispose}.
 *
 * <p>Descreve identidade, apresentação (título, ícone, modo
 * {@link SidePanelMode}, larguras, recolhimento e ordem) e a fábrica/descartador
 * do objeto de painel, sem referências a Swing. O host registra a definição
 * via {@link com.dsg.nexusmod.controller.SidePanelHost#addSidePanel(SidePanelDefinition, String)}
 * e controla aberturas/fechamentos.</p>
 *
 * <p>É imutável após construída com {@link #builder()}; a largura máxima igual
 * a zero (padrão) indica ausência de limite máximo definido pela plugin.</p>
 *
 * @see SidePanelProvider
 * @see SidePanelMode
 * @see com.dsg.nexusmod.controller.SidePanelHost
 */
public final class SidePanelDefinition {

	/** Identificador único do painel lateral. */
	private final String id;
	/** Título exibido no cabeçalho do painel. */
	private final String title;
	/** Descrição/chave do ícone resolvida pelo host. */
	private final String iconDescription;
	/** Modo de exibição do painel. */
	private final SidePanelMode mode;
	/** Largura preferida em pixels. */
	private final int preferredWidth;
	/** Largura mínima em pixels. */
	private final int minWidth;
	/** Largura máxima em pixels; zero indica sem limite explícito. */
	private final int maxWidth;
	/** Se o painel pode ser recolhido. */
	private final boolean collapsible;
	/** Se o painel inicia recolhido. */
	private final boolean startCollapsed;
	/** Ordem de exibição entre painéis. */
	private final int order;
	/** Fábrica do objeto de painel. */
	private final Supplier<Object> factory;
	/** Descartador opcional do objeto de painel. */
	private final Consumer<Object> disposer;

	/**
	 * Constrói a definição a partir do builder, aplicando padrões seguros.
	 *
	 * @param builder builder preenchido
	 * @throws NullPointerException se o id não tiver sido informado
	 */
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

	/**
	 * Cria um novo builder de painel lateral.
	 *
	 * @return builder vazio
	 */
	public static Builder builder() {
		return new Builder();
	}

	/**
	 * Retorna o identificador do painel.
	 *
	 * @return identificador único
	 */
	public String id() {
		return id;
	}

	/**
	 * Retorna o título do painel.
	 *
	 * @return título (ou o id, se não informado)
	 */
	public String title() {
		return title;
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
	 * Retorna o modo de exibição do painel.
	 *
	 * @return modo de exibição (padrão {@link SidePanelMode#DOCKED})
	 */
	public SidePanelMode mode() {
		return mode;
	}

	/**
	 * Retorna a largura preferida do painel.
	 *
	 * @return largura em pixels
	 */
	public int preferredWidth() {
		return preferredWidth;
	}

	/**
	 * Retorna a largura mínima do painel.
	 *
	 * @return largura mínima em pixels
	 */
	public int minWidth() {
		return minWidth;
	}

	/**
	 * Retorna a largura máxima do painel.
	 *
	 * @return largura máxima em pixels; {@code 0} se não definida
	 */
	public int maxWidth() {
		return maxWidth;
	}

	/**
	 * Indica se o painel pode ser recolhido.
	 *
	 * @return {@code true} se recolhível
	 */
	public boolean collapsible() {
		return collapsible;
	}

	/**
	 * Indica se o painel deve iniciar recolhido.
	 *
	 * @return {@code true} se inicia recolhido
	 */
	public boolean startCollapsed() {
		return startCollapsed;
	}

	/**
	 * Retorna a ordem de exibição do painel.
	 *
	 * @return ordem
	 */
	public int order() {
		return order;
	}

	/**
	 * Cria (ou obtém) o objeto de painel por meio da fábrica.
	 *
	 * @return objeto de painel criado (pode ser {@code null} se não houver
	 *         fábrica)
	 */
	public Object create() {
		return factory.get();
	}

	/**
	 * Descarta o objeto de painel.
	 *
	 * <p>Se houver disposer customizado, ele é invocado; caso contrário, se o
	 * objeto for {@link AutoCloseable}, {@code close()} é chamado.</p>
	 *
	 * @param panel objeto de painel a descartar
	 * @throws IllegalStateException se {@code close()} lançar exceção
	 */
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

	/**
	 * Builder fluente para {@link SidePanelDefinition}.
	 */
	public static final class Builder {
		/** Identificador do painel (obrigatório). */
		private String id;
		/** Título opcional do painel. */
		private String title;
		/** Descrição/chave do ícone. */
		private String iconDescription;
		/** Modo de exibição (padrão {@link SidePanelMode#DOCKED}). */
		private SidePanelMode mode = SidePanelMode.DOCKED;
		/** Largura preferida padrão em pixels. */
		private int preferredWidth = 380;
		/** Largura mínima padrão em pixels. */
		private int minWidth = 280;
		/** Largura máxima (zero = sem limite explícito). */
		private int maxWidth;
		/** Indica se o painel é recolhível por padrão. */
		private boolean collapsible = true;
		/** Indica se o painel inicia recolhido. */
		private boolean startCollapsed;
		/** Ordem de exibição padrão. */
		private int order = 100;
		/** Fábrica do objeto de painel. */
		private Supplier<Object> factory;
		/** Descartador opcional do objeto de painel. */
		private Consumer<Object> disposer;

		/**
		 * Define o identificador do painel.
		 *
		 * @param id identificador único
		 * @return este builder
		 */
		public Builder id(String id) {
			this.id = id;
			return this;
		}

		/**
		 * Define o título do painel.
		 *
		 * @param title título exibido
		 * @return este builder
		 */
		public Builder title(String title) {
			this.title = title;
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
		 * Define o modo de exibição do painel.
		 *
		 * @param mode modo de exibição
		 * @return este builder
		 */
		public Builder mode(SidePanelMode mode) {
			this.mode = mode;
			return this;
		}

		/**
		 * Define a largura preferida do painel.
		 *
		 * @param preferredWidth largura em pixels
		 * @return este builder
		 */
		public Builder preferredWidth(int preferredWidth) {
			this.preferredWidth = preferredWidth;
			return this;
		}

		/**
		 * Define a largura mínima do painel.
		 *
		 * @param minWidth largura mínima em pixels
		 * @return este builder
		 */
		public Builder minWidth(int minWidth) {
			this.minWidth = minWidth;
			return this;
		}

		/**
		 * Define a largura máxima do painel.
		 *
		 * @param maxWidth largura máxima em pixels; zero para não limitar
		 * @return este builder
		 */
		public Builder maxWidth(int maxWidth) {
			this.maxWidth = maxWidth;
			return this;
		}

		/**
		 * Define se o painel pode ser recolhido.
		 *
		 * @param collapsible {@code true} para permitir recolhimento
		 * @return este builder
		 */
		public Builder collapsible(boolean collapsible) {
			this.collapsible = collapsible;
			return this;
		}

		/**
		 * Define se o painel deve iniciar recolhido.
		 *
		 * @param startCollapsed {@code true} para iniciar recolhido
		 * @return este builder
		 */
		public Builder startCollapsed(boolean startCollapsed) {
			this.startCollapsed = startCollapsed;
			return this;
		}

		/**
		 * Define a ordem de exibição do painel.
		 *
		 * @param order ordem (menor exibida primeiro)
		 * @return este builder
		 */
		public Builder order(int order) {
			this.order = order;
			return this;
		}

		/**
		 * Define a fábrica do objeto de painel.
		 *
		 * @param factory supplier do objeto de painel
		 * @return este builder
		 */
		public Builder factory(Supplier<Object> factory) {
			this.factory = factory;
			return this;
		}

		/**
		 * Define um descartador customizado para o objeto de painel.
		 *
		 * @param disposer consumidor de descarte
		 * @return este builder
		 */
		public Builder disposer(Consumer<Object> disposer) {
			this.disposer = disposer;
			return this;
		}

		/**
		 * Constrói a definição.
		 *
		 * @return nova {@link SidePanelDefinition}
		 */
		public SidePanelDefinition build() {
			return new SidePanelDefinition(this);
		}
	}
}
