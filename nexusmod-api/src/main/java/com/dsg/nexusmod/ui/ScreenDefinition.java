package com.dsg.nexusmod.ui;

import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Definição descritiva de uma tela contribuída por um plugin. A fábrica pode
 * devolver qualquer objeto de tela (por exemplo um controller ou um JPanel do
 * próprio plugin); o host cuida da renderização e do ciclo de vida.
 *
 * <p>A fábrica ({@link #create()}) é chamada pelo host quando a tela é aberta
 * pela primeira vez, e o objeto devolvido é mantido/cacheado conforme a
 * estratégia da apresentação. No descarte, {@link #dispose(Object)} executa o
 * disposer customizado ou fecha o objeto se for {@link AutoCloseable}. O host
 * também aciona os métodos anotados com
 * {@link com.dsg.nexusmod.ui.lifecycle.OnInit},
 * {@link com.dsg.nexusmod.ui.lifecycle.OnChange},
 * {@link com.dsg.nexusmod.ui.lifecycle.OnHide} e
 * {@link com.dsg.nexusmod.ui.lifecycle.OnDispose}.</p>
 *
 * <p>É construída por meio de {@link #builder()} ou {@link #of(String, String, Supplier)}
 * e é imutável após a construção.</p>
 *
 * @see ScreenProvider
 * @see com.dsg.nexusmod.controller.MenuHost
 * @see SidePanelDefinition
 */
public final class ScreenDefinition {

	/** Identificador único da tela. */
	private final String id;
	/** Título exibido no menu e no cabeçalho. */
	private final String title;
	/** Grupo opcional para agrupamento no menu. */
	private final String group;
	/** Ordem de exibição (menor primeiro). */
	private final int order;
	/** Descrição/chave do ícone resolvida pelo host. */
	private final String iconDescription;
	/** Fábrica do objeto de tela. */
	private final Supplier<Object> factory;
	/** Descartador opcional do objeto de tela. */
	private final Consumer<Object> disposer;

	/**
	 * Constrói a definição a partir do builder, aplicando padrões seguros.
	 *
	 * @param builder builder preenchido
	 * @throws NullPointerException se o id não tiver sido informado
	 */
	private ScreenDefinition(Builder builder) {
		this.id = Objects.requireNonNull(builder.id, "id");
		this.title = builder.title == null ? builder.id : builder.title;
		this.group = builder.group;
		this.order = builder.order;
		this.iconDescription = builder.iconDescription;
		this.factory = builder.factory == null ? () -> null : builder.factory;
		this.disposer = builder.disposer;
	}

	/**
	 * Cria um novo builder de tela.
	 *
	 * @return builder vazio
	 */
	public static Builder builder() {
		return new Builder();
	}

	/**
	 * Cria uma definição simples de tela.
	 *
	 * @param id      identificador único da tela
	 * @param title   título exibido
	 * @param factory fábrica do objeto de tela
	 * @return definição configurada
	 */
	public static ScreenDefinition of(String id, String title, Supplier<Object> factory) {
		return builder().id(id).title(title).factory(factory).build();
	}

	/**
	 * Retorna o identificador da tela.
	 *
	 * @return identificador único
	 */
	public String id() {
		return id;
	}

	/**
	 * Retorna o título exibido da tela.
	 *
	 * @return título (ou o id, se não informado)
	 */
	public String title() {
		return title;
	}

	/**
	 * Retorna o grupo de agrupamento no menu.
	 *
	 * @return nome do grupo ou {@code null} se não agrupada
	 */
	public String group() {
		return group;
	}

	/**
	 * Retorna a ordem de exibição da tela.
	 *
	 * @return ordem
	 */
	public int order() {
		return order;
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
	 * Cria (ou obtém) o objeto de tela por meio da fábrica.
	 *
	 * <p>Normalmente chamado pelo host na primeira abertura da tela e na thread
	 * de interface. Pode devolver qualquer objeto (controller, componente etc.)
	 * ou {@code null} se não houver fábrica.</p>
	 *
	 * @return objeto de tela criado
	 */
	public Object create() {
		return factory.get();
	}

	/**
	 * Descarta o objeto de tela.
	 *
	 * <p>Se houver um disposer customizado, ele é invocado. Caso contrário, se
	 * o objeto implementar {@link AutoCloseable}, {@code close()} é chamado. O
	 * host invoca este método ao remover a tela ou no unload do plugin.</p>
	 *
	 * @param screen objeto de tela a descartar
	 * @throws IllegalStateException se {@code close()} lançar exceção
	 */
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

	/**
	 * Builder fluente para {@link ScreenDefinition}.
	 */
	public static final class Builder {
		/** Identificador da tela (obrigatório). */
		private String id;
		/** Título opcional da tela. */
		private String title;
		/** Grupo opcional no menu. */
		private String group;
		/** Ordem de exibição. */
		private int order;
		/** Descrição/chave do ícone. */
		private String iconDescription;
		/** Fábrica do objeto de tela. */
		private Supplier<Object> factory;
		/** Descartador opcional do objeto de tela. */
		private Consumer<Object> disposer;

		/**
		 * Define o identificador da tela.
		 *
		 * @param id identificador único
		 * @return este builder
		 */
		public Builder id(String id) {
			this.id = id;
			return this;
		}

		/**
		 * Define o título exibido.
		 *
		 * @param title título da tela
		 * @return este builder
		 */
		public Builder title(String title) {
			this.title = title;
			return this;
		}

		/**
		 * Define o grupo de agrupamento no menu.
		 *
		 * @param group nome do grupo
		 * @return este builder
		 */
		public Builder group(String group) {
			this.group = group;
			return this;
		}

		/**
		 * Define a ordem de exibição.
		 *
		 * @param order ordem (menor exibido primeiro)
		 * @return este builder
		 */
		public Builder order(int order) {
			this.order = order;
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
		 * Define a fábrica do objeto de tela.
		 *
		 * @param factory supplier do objeto de tela
		 * @return este builder
		 */
		public Builder factory(Supplier<Object> factory) {
			this.factory = factory;
			return this;
		}

		/**
		 * Define um descartador customizado para o objeto de tela.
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
		 * @return nova {@link ScreenDefinition}
		 */
		public ScreenDefinition build() {
			return new ScreenDefinition(this);
		}
	}
}
