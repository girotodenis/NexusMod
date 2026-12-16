package com.dsg.nexusmod.security;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Serializador/parser JSON mínimo para a auditoria em arquivo (sem
 * dependências externas).
 */
final class SimpleJson {

	private SimpleJson() {
	}

	static String stringify(Object value) {
		StringBuilder builder = new StringBuilder();
		write(builder, value);
		return builder.toString();
	}

	private static void write(StringBuilder builder, Object value) {
		if (value == null) {
			builder.append("null");
		} else if (value instanceof String string) {
			writeString(builder, string);
		} else if (value instanceof Number || value instanceof Boolean) {
			builder.append(value);
		} else if (value instanceof Map<?, ?> map) {
			builder.append('{');
			boolean first = true;
			for (Map.Entry<?, ?> entry : map.entrySet()) {
				if (!first) {
					builder.append(',');
				}
				first = false;
				writeString(builder, String.valueOf(entry.getKey()));
				builder.append(':');
				write(builder, entry.getValue());
			}
			builder.append('}');
		} else if (value instanceof Iterable<?> iterable) {
			builder.append('[');
			boolean first = true;
			for (Object item : iterable) {
				if (!first) {
					builder.append(',');
				}
				first = false;
				write(builder, item);
			}
			builder.append(']');
		} else {
			writeString(builder, String.valueOf(value));
		}
	}

	private static void writeString(StringBuilder builder, String value) {
		builder.append('"');
		for (int i = 0; i < value.length(); i++) {
			char c = value.charAt(i);
			switch (c) {
				case '"' -> builder.append("\\\"");
				case '\\' -> builder.append("\\\\");
				case '\n' -> builder.append("\\n");
				case '\r' -> builder.append("\\r");
				case '\t' -> builder.append("\\t");
				default -> {
					if (c < 0x20) {
						builder.append(String.format("\\u%04x", (int) c));
					} else {
						builder.append(c);
					}
				}
			}
		}
		builder.append('"');
	}

	static Object parse(String json) {
		if (json == null) {
			throw new IllegalArgumentException("JSON ausente");
		}
		Parser parser = new Parser(json);
		Object value = parser.parseValue();
		parser.skipWhitespace();
		if (!parser.atEnd()) {
			throw new IllegalArgumentException("JSON com conteúdo extra");
		}
		return value;
	}

	private static final class Parser {
		private final String input;
		private int index;

		Parser(String input) {
			this.input = input;
		}

		boolean atEnd() {
			return index >= input.length();
		}

		void skipWhitespace() {
			while (index < input.length() && Character.isWhitespace(input.charAt(index))) {
				index++;
			}
		}

		Object parseValue() {
			skipWhitespace();
			if (atEnd()) {
				throw new IllegalArgumentException("JSON incompleto");
			}
			char c = input.charAt(index);
			if (c == '{') {
				return parseObject();
			}
			if (c == '[') {
				return parseArray();
			}
			if (c == '"') {
				return parseString();
			}
			if (c == 't' && input.startsWith("true", index)) {
				index += 4;
				return Boolean.TRUE;
			}
			if (c == 'f' && input.startsWith("false", index)) {
				index += 5;
				return Boolean.FALSE;
			}
			if (c == 'n' && input.startsWith("null", index)) {
				index += 4;
				return null;
			}
			return parseNumber();
		}

		private Map<String, Object> parseObject() {
			expect('{');
			Map<String, Object> map = new LinkedHashMap<>();
			skipWhitespace();
			if (peek('}')) {
				index++;
				return map;
			}
			while (true) {
				skipWhitespace();
				String key = parseString();
				skipWhitespace();
				expect(':');
				Object value = parseValue();
				map.put(key, value);
				skipWhitespace();
				if (peek('}')) {
					index++;
					return map;
				}
				expect(',');
			}
		}

		private List<Object> parseArray() {
			expect('[');
			List<Object> list = new ArrayList<>();
			skipWhitespace();
			if (peek(']')) {
				index++;
				return list;
			}
			while (true) {
				list.add(parseValue());
				skipWhitespace();
				if (peek(']')) {
					index++;
					return list;
				}
				expect(',');
			}
		}

		private String parseString() {
			expect('"');
			StringBuilder builder = new StringBuilder();
			while (index < input.length()) {
				char c = input.charAt(index++);
				if (c == '"') {
					return builder.toString();
				}
				if (c == '\\') {
					if (atEnd()) {
						throw new IllegalArgumentException("Escape inválido em JSON");
					}
					char escaped = input.charAt(index++);
					switch (escaped) {
						case '"' -> builder.append('"');
						case '\\' -> builder.append('\\');
						case '/' -> builder.append('/');
						case 'b' -> builder.append('\b');
						case 'f' -> builder.append('\f');
						case 'n' -> builder.append('\n');
						case 'r' -> builder.append('\r');
						case 't' -> builder.append('\t');
						case 'u' -> {
							if (index + 4 > input.length()) {
								throw new IllegalArgumentException("Escape unicode inválido");
							}
							String hex = input.substring(index, index + 4);
							index += 4;
							builder.append((char) Integer.parseInt(hex, 16));
						}
						default -> throw new IllegalArgumentException("Escape inválido em JSON");
					}
				} else {
					builder.append(c);
				}
			}
			throw new IllegalArgumentException("String JSON não terminada");
		}

		private Object parseNumber() {
			int start = index;
			if (index < input.length() && input.charAt(index) == '-') {
				index++;
			}
			int digitsStart = index;
			while (index < input.length() && Character.isDigit(input.charAt(index))) {
				index++;
			}
			if (index == digitsStart) {
				throw new IllegalArgumentException("Número inválido em JSON");
			}
			boolean decimal = false;
			if (index < input.length() && input.charAt(index) == '.') {
				decimal = true;
				index++;
				int fractionStart = index;
				while (index < input.length() && Character.isDigit(input.charAt(index))) {
					index++;
				}
				if (index == fractionStart) {
					throw new IllegalArgumentException("Número inválido em JSON");
				}
			}
			if (index < input.length() && (input.charAt(index) == 'e' || input.charAt(index) == 'E')) {
				decimal = true;
				index++;
				if (index < input.length() && (input.charAt(index) == '+' || input.charAt(index) == '-')) {
					index++;
				}
				int exponentStart = index;
				while (index < input.length() && Character.isDigit(input.charAt(index))) {
					index++;
				}
				if (index == exponentStart) {
					throw new IllegalArgumentException("Número inválido em JSON");
				}
			}
			String token = input.substring(start, index);
			try {
				return decimal ? (Object) Double.parseDouble(token) : (Object) Long.parseLong(token);
			} catch (NumberFormatException ex) {
				throw new IllegalArgumentException("Número inválido em JSON");
			}
		}

		private boolean peek(char expected) {
			return index < input.length() && input.charAt(index) == expected;
		}

		private void expect(char expected) {
			if (index >= input.length() || input.charAt(index) != expected) {
				throw new IllegalArgumentException("JSON inválido: esperado '" + expected + "'");
			}
			index++;
		}
	}
}
