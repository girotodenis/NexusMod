package com.dsg.nexusmod.ui;

/**
 * Descrição de um campo de configuração exibido pelo host.
 *
 * <p>Descreve apenas metadados (chave, rótulo, tipo e valor padrão); o host
 * interpreta esses dados para renderizar o controle adequado (campo de texto
 * ou caixa de seleção booleana) na seção de configurações contribuída por um
 * {@link SettingsContributor}. Os valores persistidos são acessados pelo
 * {@link SettingsService}.</p>
 *
 * @param key          chave do campo no namespace da seção; não pode ser vazia
 * @param label        rótulo exibido ao usuário
 * @param type         tipo do campo; se {@code null}, assume {@link Type#TEXT}
 * @param defaultValue valor padrão exibido quando não há valor persistido; se
 *                     {@code null}, usa {@code "false"} para {@link Type#BOOLEAN}
 *                     ou string vazia para {@link Type#TEXT}
 * @see SettingsContributor
 * @see SettingsService
 */
public record SettingsField(String key, String label, Type type, String defaultValue) {

	/**
	 * Tipos de campo suportados pela tela de configurações.
	 */
	public enum Type {
/**
 * Campo de texto livre.
 */
		TEXT,
/**
 * Campo booleano (verdadeiro/falso), tipicamente renderizado como caixa
 * de seleção e persistido como {@code "true"}/{@code "false"}.
 */
		BOOLEAN
	}

	/**
	 * Normaliza tipo e valor padrão e valida a chave.
	 *
	 * @throws IllegalArgumentException se {@code key} for {@code null} ou em
	 *                                  branco
	 */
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

	/**
	 * Cria um campo de texto.
	 *
	 * @param key          chave do campo
	 * @param label        rótulo exibido
	 * @param defaultValue valor padrão textual
	 * @return novo campo do tipo {@link Type#TEXT}
	 * @throws IllegalArgumentException se {@code key} for vazia
	 */
	public static SettingsField text(String key, String label, String defaultValue) {
		return new SettingsField(key, label, Type.TEXT, defaultValue);
	}

	/**
	 * Cria um campo booleano.
	 *
	 * @param key          chave do campo
	 * @param label        rótulo exibido
	 * @param defaultValue valor padrão booleano
	 * @return novo campo do tipo {@link Type#BOOLEAN}
	 * @throws IllegalArgumentException se {@code key} for vazia
	 */
	public static SettingsField bool(String key, String label, boolean defaultValue) {
		return new SettingsField(key, label, Type.BOOLEAN, String.valueOf(defaultValue));
	}
}
