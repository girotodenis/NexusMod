package com.dsg.ui.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ChatMarkdownRendererTest {

	@Test
	void escapaHtmlDoConteudo() {
		String html = ChatMarkdownRenderer.toHtml("<b>oi</b> & <script>alert(1)</script>");

		assertTrue(html.contains("&lt;b&gt;oi&lt;/b&gt;"));
		assertTrue(html.contains("&amp;"));
		assertTrue(html.contains("&lt;script&gt;alert(1)&lt;/script&gt;"));
		assertFalse(html.contains("<script>"));
	}

	@Test
	void renderizaBlocoDeCodigoCercadoEscapado() {
		String html = ChatMarkdownRenderer.toHtml("Antes\n```java\nif (a < b) {\n  return \"x\";\n}\n```\nDepois");

		assertTrue(html.contains("<pre"));
		assertTrue(html.contains("java"));
		assertTrue(html.contains("if (a &lt; b) {"));
		assertTrue(html.contains("return &quot;x&quot;;"));
		assertTrue(html.contains("Antes"));
		assertTrue(html.contains("Depois"));
	}

	@Test
	void renderizaCodigoInlineNegritoECabecalho() {
		String html = ChatMarkdownRenderer.toHtml("# Título\nUse `x < 1` e **forte** aqui");

		assertTrue(html.contains("font-weight:bold"));
		assertTrue(html.contains("Título"));
		assertTrue(html.contains("<code style="));
		assertTrue(html.contains("x &lt; 1"));
		assertTrue(html.contains("<b>forte</b>"));
	}

	@Test
	void entradaNulaOuVaziaRetornaHtmlVazio() {
		assertEquals("", ChatMarkdownRenderer.toHtml(null));
		assertEquals("", ChatMarkdownRenderer.toHtml(""));
	}

	@Test
	void quebrasDeLinhaViramBr() {
		String html = ChatMarkdownRenderer.toHtml("linha 1\nlinha 2");

		assertTrue(html.contains("linha 1<br>linha 2"));
	}
}
