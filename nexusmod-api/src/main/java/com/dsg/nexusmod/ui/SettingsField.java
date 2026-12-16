package com.dsg.nexusmod.ui;

/**
 * Descrição de um campo de configuração exibido pelo host.
 */
public record SettingsField(String key, String label, Type type, String defaultValue) {

	public enum Type {
		TEXT,
		BOOLEAN
	}

	public SettingsField {
		if (key == null || key.isBlank()) {
			throw new IllegalArgumentException("key não pode ser vazia");
		}
		if (type == null) {
			type = Type.TEXT;
		}
		if (defaultValue == null) {
			defaultValue = type == Type.BOOLEAN ? "false" : "";
		}
	}

	public static SettingsField text(String key, String label, String defaultValue) {
		return new SettingsField(key, label, Type.TEXT, defaultValue);
	}

	public static SettingsField bool(String key, String label, boolean defaultValue) {
		return new SettingsField(key, label, Type.BOOLEAN, String.valueOf(defaultValue));
	}
}
