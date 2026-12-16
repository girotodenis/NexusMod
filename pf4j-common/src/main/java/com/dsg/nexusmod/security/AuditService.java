package com.dsg.nexusmod.security;

import java.util.List;

/**
 * Serviço de auditoria estruturada. Implementações devem tolerantemente falhar
 * em erros de I/O (nunca derrubar a aplicação) e redigir segredos.
 */
public interface AuditService {

	int DEFAULT_RECENT_LIMIT = 100;

	/**
	 * Registra um evento de auditoria. Erros de persistência são tolerados e
	 * nunca devem interromper a operação principal.
	 */
	void record(AuditEvent event);

	/**
	 * Consulta os eventos mais recentes em ordem cronológica.
	 */
	List<AuditEvent> recent(int limit);

	default List<AuditEvent> recent() {
		return recent(DEFAULT_RECENT_LIMIT);
	}

	/**
	 * Registra um segredo adicional para redação em eventos futuros.
	 */
	default void registerSecret(String secret) {
	}

	default void close() {
	}

	static AuditService noop() {
		return new AuditService() {
			@Override
			public void record(AuditEvent event) {
			}

			@Override
			public List<AuditEvent> recent(int limit) {
				return List.of();
			}
		};
	}
}
