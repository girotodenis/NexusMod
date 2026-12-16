package com.dsg.nexusmod.events;

/**
 * Solicita ao host a abertura da tela de configurações globais.
 *
 * <p>Evento sem carga útil consumido pela apresentação; ao recebê-lo, o host
 * exibe a tela de configurações e renderiza as seções contribuídas por
 * {@link com.dsg.nexusmod.ui.SettingsContributor}.</p>
 *
 * @see EventBus
 * @see com.dsg.nexusmod.ui.SettingsContributor
 */
public record OpenSettingsRequested() {
}
