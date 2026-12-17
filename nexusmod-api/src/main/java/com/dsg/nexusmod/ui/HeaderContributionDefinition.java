package com.dsg.nexusmod.ui;

import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Definição descritiva de uma contribuição de plugin para o lado direito do
 * cabeçalho da aplicação, sem referências a Swing.
 *
 * <p>Implementações de {@link HeaderContributionProvider} devolvem instâncias
 * desta classe. O host chama {@link #factory()} para obter o objeto da
 * contribuição e o adapta para Swing (tipicamente um {@code JPanel} ou outro
 * {@code Component}), exibindo-o à direita do título do cabeçalho. Ao remover a
 * contribuição, o host invoca {@link #disposer()}, quando presente, passando
 * o mesmo objeto devolvido pela fábrica.</p>
 *
 * <p>Instâncias são construídas com {@link #builder()} e são imutáveis após a
 * construção. A fábrica e o disposer podem ser avaliados na thread de
 * interface.</p>
 *
 * @see HeaderContributionProvider
 */
public final class HeaderContributionDefinition {

	/** Identificador único da contribuição no cabeçalho. */
	private final String id;
	/** Título/metadado opcional (ex.: dica de acessibilidade). */
	private final String title;
	/** Ordem de exibição no lado direito do cabeçalho (menor primeiro). */
	private final int order;
	/** Fábrica do objeto da contribuição. */
	private final Supplier<Object> factory;
	/** Descartador opcional do objeto da contribuição. */
	private final Consumer<Object> disposer;

	/**
	 * Constrói a definição a partir do builder, aplicando padrões seguros.
	 *
	 * @param builder builder preenchido
	 * @throws NullPointerException se o id não tiver sido informado
	 */
	private HeaderContributionDefinition(Builder builder) {
		this.id = Objects.requireNonNull(builder.id, "id");
		this.title = builder.title;
		this.order = builder.order;
		this.factory = builder.factory == null ? () -> null : builder.factory;
		this.disposer = builder.disposer;
	}

	/**
	 * Cria um novo builder de contribuição de cabeçalho.
	 *
	 * @return builder vazio
	 */
	public static Builder builder() {
		return new Builder();
	}

	/**
	 * Retorna o identificador da contribuição.
	 *
	 * @return identificador único
	 */
	public String id() {
		return id;
	}

	/**
	 * Retorna o título/metadado opcional da contribuição.
	 *
	 * @return título, possivelmente {@code null}
	 */
	public String title() {
		return title;
	}

	/**
	 * Retorna a ordem de exibição no lado direito do cabeçalho.
	 *
	 * @return ordem (padrão {@code 0})
	 */
	public int order() {
		return order;
	}

	/**
	 * Retorna a fábrica do objeto da contribuição.
	 *
	 * @return fábrica do objeto (nunca {@code null}; pode devolver {@code null})
	 */
	public Supplier<Object> factory() {
		return factory;
	}

	/**
	 * Retorna o descartador opcional do objeto da contribuição.
	 *
	 * @return descartador, possivelmente {@code null}
	 */
	public Consumer<Object> disposer() {
		return disposer;
	}

	/**
	 * Builder fluente para {@link HeaderContributionDefinition}.
	 */
	public static final class Builder {

		/** Identificador da contribuição (obrigatório). */
		private String id;
		/** Título/metadado opcional. */
		private String title;
		/** Ordem de exibição (padrão 0). */
		private int order;
		/** Fábrica do objeto da contribuição. */
		private Supplier<Object> factory;
		/** Descartador opcional do objeto da contribuição. */
		private Consumer<Object> disposer;

		/**
		 * Define o identificador da contribuição.
		 *
		 * @param id identificador único
		 * @return este builder
		 */
		public Builder id(String id) {
			this.id = id;
			return this;
		}

		/**
		 * Define o título/metadado opcional da contribuição.
		 *
		 * @param title título ou dica de acessibilidade
		 * @return este builder
		 */
		public Builder title(String title) {
			this.title = title;
			return this;
		}

		/**
		 * Define a ordem de exibição no lado direito do cabeçalho.
		 *
		 * @param order ordem (menor exibido primeiro)
		 * @return este builder
		 */
		public Builder order(int order) {
			this.order = order;
			return this;
		}

		/**
		 * Define a fábrica do objeto da contribuição.
		 *
		 * @param factory supplier do objeto da contribuição
		 * @return este builder
		 */
		public Builder factory(Supplier<Object> factory) {
			this.factory = factory;
			return this;
		}

		/**
		 * Define um descartador opcional para o objeto da contribuição.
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
		 * @return nova {@link HeaderContributionDefinition}
		 */
		public HeaderContributionDefinition build() {
			return new HeaderContributionDefinition(this);
		}
	}
}
