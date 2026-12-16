package com.dsg.nexusmod.chat;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Schema simples dos argumentos de uma ferramenta, com validação de
 * obrigatoriedade e tipo.
 */
public record ToolSchema(List<ToolParameter> parameters) {

	private static final Set<String> SUPPORTED_TYPES = Set.of(
			"string", "integer", "number", "boolean", "array", "object");

	public ToolSchema {
		parameters = parameters == null ? List.of() : List.copyOf(parameters);
		Set<String> names = new HashSet<>();
		for (ToolParameter parameter : parameters) {
			Objects.requireNonNull(parameter, "parameter");
			if (!names.add(parameter.name())) {
				throw new IllegalArgumentException("Parâmetro duplicado no schema: " + parameter.name());
			}
		}
	}

	public static ToolSchema empty() {
		return new ToolSchema(List.of());
	}

	public static ToolSchema of(ToolParameter... parameters) {
		return new ToolSchema(parameters == null ? List.of() : List.of(parameters));
	}

	/**
	 * Valida os argumentos e devolve a lista de problemas encontrados; lista
	 * vazia indica argumentos válidos.
	 */
	public List<String> validate(Map<String, Object> arguments) {
		Map<String, Object> provided = arguments == null ? Map.of() : arguments;
		List<String> issues = new ArrayList<>();
		for (ToolParameter parameter : parameters) {
			boolean present = provided.containsKey(parameter.name())
					&& provided.get(parameter.name()) != null;
			if (!present) {
				if (parameter.required()) {
					issues.add("Argumento obrigatório ausente: " + parameter.name());
				}
				continue;
			}
			Object value = provided.get(parameter.name());
			if (!matchesType(value, parameter.type())) {
				issues.add("Argumento '" + parameter.name() + "' deve ser do tipo "
						+ parameter.type());
			}
		}
		return issues;
	}

	private static boolean matchesType(Object value, String type) {
		return switch (type) {
			case "string" -> value instanceof String;
			case "integer" -> value instanceof Integer || value instanceof Long
					|| value instanceof Short || value instanceof Byte
					|| value instanceof BigInteger;
			case "number" -> value instanceof Number;
			case "boolean" -> value instanceof Boolean;
			case "array" -> value instanceof List<?> || value.getClass().isArray();
			case "object" -> value instanceof Map<?, ?>;
			default -> false;
		};
	}

	public record ToolParameter(String name, String type, String description, boolean required) {

		public ToolParameter {
			if (name == null || name.isBlank()) {
				throw new IllegalArgumentException("Nome do parâmetro é obrigatório");
			}
			if (type == null || !SUPPORTED_TYPES.contains(type)) {
				throw new IllegalArgumentException("Tipo de parâmetro não suportado: " + type);
			}
			description = description == null ? "" : description;
		}

		public ToolParameter(String name, String type, String description) {
			this(name, type, description, false);
		}

		public ToolParameter(String name, String type) {
			this(name, type, "", false);
		}
	}
}
