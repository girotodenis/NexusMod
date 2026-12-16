package com.dsg.nexusmod.ui;

import java.util.List;

import org.pf4j.ExtensionPoint;

/**
 * Permite que um plugin descreva uma seção de configurações sem acoplamento a
 * Swing. O host renderiza os campos descritos e persiste os valores usando o
 * namespace {@link #id()} do {@link SettingsService}.
 *
 * <p>O plugin implementa esta interface como uma extensão PF4J (anotada com
 * {@code @Extension}) e o host a registra no {@link SettingsService}. Ao
 * desativar o plugin, a seção é removida via
 * {@link SettingsService#unregister(SettingsContributor)}.</p>
 *
 * @see SettingsField
 * @see SettingsService
 */
public interface SettingsContributor extends ExtensionPoint {

	/**
	 * Identificador da seção, usado também como namespace dos valores no
	 * {@link SettingsService}.
	 *
	 * @return identificador único da seção de configurações
	 */
	String id();

	/**
	 * Título exibido no cabeçalho da seção de configurações.
	 *
	 * @return título legível da seção
	 */
	String title();

	/**
	 * Descrição opcional do ícone da seção (chave UIManager, nome de recurso ou
	 * identificador de ícone).
	 *
	 * @return descrição do ícone, ou {@code null} para não exibir ícone
	 */
	default String iconDescription() {
		return null;
	}

	/**
	 * Campos exibidos na seção. Padrão: nenhum.
	 *
	 * @return lista de campos da seção; vazia por padrão
	 */
	default List<SettingsField> fields() {
		return List.of();
	}
}
