package com.dsg.nexusmod.ui;

import java.util.List;

import org.pf4j.ExtensionPoint;

/**
 * Permite que um plugin descreva uma seção de configurações sem acoplamento a
 * Swing. O host renderiza os campos descritos e persiste os valores usando o
 * namespace {@link #id()} do {@link SettingsService}.
 */
public interface SettingsContributor extends ExtensionPoint {

	String id();

	String title();

	/**
	 * Descrição opcional do ícone da seção (chave UIManager, nome de recurso ou
	 * identificador de ícone).
	 */
	default String iconDescription() {
		return null;
	}

	/**
	 * Campos exibidos na seção. Padrão: nenhum.
	 */
	default List<SettingsField> fields() {
		return List.of();
	}
}
