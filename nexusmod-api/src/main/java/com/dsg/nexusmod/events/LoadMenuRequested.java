package com.dsg.nexusmod.events;

/**
 * Solicita ao host que recarregue o menu lateral.
 *
 * <p>Evento sem carga útil, normalmente publicado por plugins ou pela própria
 * apresentação após mudanças em contribuições de telas/menus. A apresentação
 * escuta este evento e reconstruir o menu a partir dos
 * {@link com.dsg.nexusmod.ui.ScreenProvider} ativos.</p>
 *
 * @see EventBus
 * @see MenuToggleRequested
 */
public record LoadMenuRequested() {
}
