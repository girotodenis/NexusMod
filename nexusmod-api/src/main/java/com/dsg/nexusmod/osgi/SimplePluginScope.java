package com.dsg.nexusmod.osgi;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Implementação em memória de {@link PluginScope} usada no host e em testes.
 *
 * <p>Cria uma sessão concorrente baseada em {@link ConcurrentHashMap}. As
 * operações de leitura são seguras para uso concorrente; o fechamento limpa os
 * atributos e marca a sessão como encerrada de forma atômica
 * ({@link AtomicBoolean}), de modo que {@link #close()} pode ser chamado
 * múltiplas vezes sem efeito adicional.</p>
 *
 * @see PluginScope
 * @see PluginSession
 */
public final class SimplePluginScope implements PluginScope {

	/** Sessão em memória associada a este escopo. */
	private final ScopeSession session;

	/**
	 * Cria um escopo com sessão para o plugin informado.
	 *
	 * @param pluginId identificador do plugin; se {@code null}, usa string vazia
	 */
	public SimplePluginScope(String pluginId) {
		this.session = new ScopeSession(pluginId == null ? "" : pluginId);
	}

	/**
	 * Retorna a sessão em memória do plugin.
	 *
	 * @return sessão do escopo
	 */
	@Override
	public PluginSession session() {
		return session;
	}

	/**
	 * Fecha o escopo e encerra a sessão, limpando seus atributos.
	 */
	@Override
	public void close() {
		session.close();
	}

	/**
	 * Sessão de plugin em memória, apoiada em mapa concorrente e flag atômica
	 * de fechamento.
	 */
	private static final class ScopeSession implements PluginSession {

		/** Identificador do plugin dono da sessão. */
		private final String pluginId;
		/** Atributos compartilhados pela sessão. */
		private final Map<String, Object> attributes = new ConcurrentHashMap<>();
		/** Sinaliza se a sessão já foi encerrada. */
		private final AtomicBoolean closed = new AtomicBoolean();

		/**
		 * Cria a sessão.
		 *
		 * @param pluginId identificador do plugin
		 */
		private ScopeSession(String pluginId) {
			this.pluginId = pluginId;
		}

		/**
		 * {@inheritDoc}
		 *
		 * @return identificador do plugin
		 */
		@Override
		public String pluginId() {
			return pluginId;
		}

		/**
		 * {@inheritDoc}
		 *
		 * <p>Retorna vazio se a chave ou o tipo forem nulos, se o valor não
		 * existir ou se não for instância do tipo informado.</p>
		 */
		@Override
		public <T> Optional<T> get(String key, Class<T> type) {
			if (key == null || type == null) {
				return Optional.empty();
			}
			Object value = attributes.get(key);
			return type.isInstance(value) ? Optional.of(type.cast(value)) : Optional.empty();
		}

		/**
		 * {@inheritDoc}
		 *
		 * @return valor armazenado ou {@code null} se a chave for nula ou
		 *         ausente
		 */
		@Override
		public Object get(String key) {
			return key == null ? null : attributes.get(key);
		}

		/**
		 * {@inheritDoc}
		 *
		 * <p>Chaves nulas são ignoradas; valores nulos removem a chave.</p>
		 *
		 * @throws IllegalStateException se a sessão já tiver sido fechada
		 */
		@Override
		public void put(String key, Object value) {
			if (closed.get()) {
				throw new IllegalStateException("Sessão do plugin '" + pluginId + "' já foi encerrada");
			}
			if (key == null) {
				return;
			}
			if (value == null) {
				attributes.remove(key);
			} else {
				attributes.put(key, value);
			}
		}

		/**
		 * {@inheritDoc}
		 *
		 * <p>Devolve uma cópia imutável confeccionada a partir de um snapshot
		 * dos atributos atuais.</p>
		 */
		@Override
		public Map<String, Object> attributes() {
			return Collections.unmodifiableMap(new LinkedHashMap<>(attributes));
		}

		/**
		 * {@inheritDoc}
		 *
		 * @return {@code true} se a sessão foi encerrada
		 */
		@Override
		public boolean isClosed() {
			return closed.get();
		}

		/**
		 * {@inheritDoc}
		 *
		 * <p>Usa comparação atômica para executar a limpeza apenas na primeira
		 * chamada.</p>
		 */
		@Override
		public void close() {
			if (closed.compareAndSet(false, true)) {
				attributes.clear();
			}
		}
	}
}
