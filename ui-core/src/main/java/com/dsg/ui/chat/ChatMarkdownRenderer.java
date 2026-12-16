package com.dsg.ui.chat;

import java.util.ArrayList;
import java.util.List;

/**
 * Renderizador simples de markdown para HTML: blocos de código cercados por
 * crases triplas, código inline, negrito, cabeçalhos e quebras de linha. O
 * conteúdo é sempre escapado antes de ser inserido no HTML.
 */
public final class ChatMarkdownRenderer {

	private ChatMarkdownRenderer() {
	}

	public static String toHtml(String markdown) {
		if (markdown == null || markdown.isEmpty()) {
			return "";
		}
		String normalized = markdown.replace("\r\n", "\n").replace('\r', '\n');
		String[] lines = normalized.split("\n", -1);
		StringBuilder html = new StringBuilder();
		List<String> paragraphLines = new ArrayList<>();
		StringBuilder code = new StringBuilder();
		String codeLanguage = "";
		boolean inCodeBlock = false;
		for (String line : lines) {
			String trimmed = line.strip();
			if (trimmed.startsWith("```")) {
				if (inCodeBlock) {
					flushParagraph(html, paragraphLines);
					appendCodeBlock(html, codeLanguage, code.toString());
					code.setLength(0);
					codeLanguage = "";
					inCodeBlock = false;
				} else {
					flushParagraph(html, paragraphLines);
					inCodeBlock = true;
					codeLanguage = trimmed.length() > 3 ? trimmed.substring(3).strip() : "";
				}
				continue;
			}
			if (inCodeBlock) {
				if (code.length() > 0) {
					code.append('\n');
				}
				code.append(line);
				continue;
			}
			if (trimmed.isEmpty()) {
				flushParagraph(html, paragraphLines);
				continue;
			}
			int headingLevel = headingLevel(trimmed);
			if (headingLevel > 0) {
				flushParagraph(html, paragraphLines);
				String text = trimmed.substring(headingLevel + 1).strip();
				int fontSize = Math.max(12, 22 - (headingLevel - 1) * 2);
				html.append("<div style=\"font-weight:bold;font-size:").append(fontSize)
						.append("px;margin:6px 0 2px 0;\">")
						.append(renderInline(text))
						.append("</div>");
				continue;
			}
			paragraphLines.add(line);
		}
		if (inCodeBlock) {
			appendCodeBlock(html, codeLanguage, code.toString());
		} else {
			flushParagraph(html, paragraphLines);
		}
		return html.toString();
	}

	private static int headingLevel(String trimmed) {
		int level = 0;
		while (level < trimmed.length() && level < 6 && trimmed.charAt(level) == '#') {
			level++;
		}
		if (level > 0 && level < trimmed.length() && trimmed.charAt(level) == ' ') {
			return level;
		}
		return 0;
	}

	private static void flushParagraph(StringBuilder html, List<String> paragraphLines) {
		if (paragraphLines.isEmpty()) {
			return;
		}
		String text = String.join("\n", paragraphLines).strip();
		paragraphLines.clear();
		if (text.isEmpty()) {
			return;
		}
		html.append("<div style=\"margin:2px 0 6px 0;\">")
				.append(renderInline(text))
				.append("</div>");
	}

	private static void appendCodeBlock(StringBuilder html, String language, String code) {
		html.append("<pre style=\"font-family:Consolas,'DejaVu Sans Mono',monospace;margin:4px 0;padding:8px;")
				.append("white-space:pre-wrap;\">");
		if (language != null && !language.isBlank()) {
			html.append("<span style=\"font-size:10px;opacity:0.7;\">")
					.append(escapeHtml(language))
					.append("</span><br>");
		}
		html.append("<code>").append(escapeHtml(code)).append("</code></pre>");
	}

	private static String renderInline(String text) {
		if (text == null || text.isEmpty()) {
			return "";
		}
		StringBuilder out = new StringBuilder();
		int index = 0;
		int length = text.length();
		while (index < length) {
			char current = text.charAt(index);
			if (current == '`') {
				int end = text.indexOf('`', index + 1);
				if (end > index) {
					out.append("<code style=\"font-family:Consolas,'DejaVu Sans Mono',monospace;\">")
							.append(escapeHtml(text.substring(index + 1, end)))
							.append("</code>");
					index = end + 1;
					continue;
				}
			} else if (current == '*' && index + 1 < length && text.charAt(index + 1) == '*') {
				int end = text.indexOf("**", index + 2);
				if (end > index + 1) {
					out.append("<b>")
							.append(renderInline(text.substring(index + 2, end)))
							.append("</b>");
					index = end + 2;
					continue;
				}
			} else if (current == '\n') {
				out.append("<br>");
				index++;
				continue;
			}
			out.append(escapeChar(current));
			index++;
		}
		return out.toString();
	}

	private static String escapeHtml(String value) {
		StringBuilder escaped = new StringBuilder(value.length());
		for (int i = 0; i < value.length(); i++) {
			escaped.append(escapeChar(value.charAt(i)));
		}
		return escaped.toString();
	}

	private static String escapeChar(char value) {
		return switch (value) {
			case '&' -> "&amp;";
			case '<' -> "&lt;";
			case '>' -> "&gt;";
			case '"' -> "&quot;";
			default -> String.valueOf(value);
		};
	}
}
