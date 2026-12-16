package com.dsg.nexusmod.osgi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SimplePluginScopeTest {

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
