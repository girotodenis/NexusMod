package com.dsg.nexusmod.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class SecretRedactorTest {

	@Test
	void redigeValorRegistradoEPadroesEmTexto() {
		SecretRedactor redactor = new SecretRedactor();
		String key = "sk-super-secreta-123456";
		redactor.registerSecret(key);

		assertFalse(redactor.redact("falha com " + key).contains(key));
		assertTrue(redactor.redact("falha com " + key).contains("***"));
		assertFalse(redactor.redact("Bearer abcdef123456").contains("abcdef123456"));
		assertFalse(redactor.redact("{\"apiKey\":\"valor-secreto\"}").contains("valor-secreto"));
		assertFalse(redactor.redact("https://x?api_key=valor123&x=1").contains("valor123"));
		assertFalse(redactor.redact("token sk-outra-chave-999").contains("sk-outra-chave-999"));
		assertEquals("", redactor.redact(null));
	}

	@Test
	void redigeMapaDeArgumentosAninhadoSemAlterarOrigem() {
		SecretRedactor redactor = new SecretRedactor(List.of("chave-registrada"));
		Map<String, Object> input = Map.of(
				"apiKey", "segredo-direto",
				"content", "texto com chave-registrada",
				"nested", Map.of("password", "senha", "list", List.of("chave-registrada", 42)));

		Map<String, Object> redacted = redactor.redactArguments(input);

		assertEquals("***", redacted.get("apiKey"));
		assertFalse(String.valueOf(redacted.get("content")).contains("chave-registrada"));
		assertEquals("segredo-direto", input.get("apiKey"));
		assertFalse(String.valueOf(redacted.get("nested")).contains("senha"));
		assertFalse(String.valueOf(redacted.get("nested")).contains("chave-registrada"));
	}
}
