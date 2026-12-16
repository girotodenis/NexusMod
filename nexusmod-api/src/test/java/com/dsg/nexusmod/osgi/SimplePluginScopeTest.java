package com.dsg.nexusmod.osgi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Testes de {@link SimplePluginScope}.
 *
 * <p>Valida o ciclo de vida de um escopo de plugin: criação da sessão
 * {@link PluginSession}, armazenamento de atributos e o efeito idempotente de
 * {@code close()}, que deve limpar os atributos e impedir novas escritas.</p>
 */
class SimplePluginScopeTest {

	/**
	 * Verifica que fechar o escopo limpa os atributos da sessão, marca a sessão como
	 * fechada, é idempotente e bloqueia novas inserções.
	 *
	 * <p>Cenário: cria um escopo {@code "plugin-a"}, obtém a sessão, insere o atributo
	 * {@code "estado"} com valor {@code "valor"} e fecha o escopo duas vezes. Resultado
	 * esperado: a sessão fica fechada, o atributo não é mais recuperável, o mapa de
	 * atributos fica vazio e {@code put} lança {@link IllegalStateException}.</p>
	 */
	@Test
	void closeEhIdempotenteELimpaAtributos() {
		SimplePluginScope scope = new SimplePluginScope("plugin-a");
		PluginSession session = scope.session();
		session.put("estado", "valor");
		assertEquals("valor", session.get("estado", String.class).orElse(null));

		scope.close();
		scope.close();

		assertTrue(session.isClosed());
		assertFalse(session.get("estado", String.class).isPresent());
		assertTrue(session.attributes().isEmpty());
		assertThrows(IllegalStateException.class, () -> session.put("novo", "valor"));
	}
}
