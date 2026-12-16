package com.dsg.nexusmod.events;

/**
 * Solicita a atualização do badge de um item do menu lateral.
 *
 * <p>Apresentação consome este evento para exibir/alterar um contador (por
 * exemplo, número de notificações) sobre o item de menu indicado.</p>
 *
 * @param menuId      identificador do item de menu (normalmente o {@code id} da
 *                    {@link com.dsg.nexusmod.ui.ScreenDefinition})
 * @param badgeNumber número exibido no badge; valores menores ou iguais a zero
 *                    normalmente ocultam o badge
 * @see EventBus
 */
public record MenuItemBadgeChanged(String menuId, int badgeNumber) {
}
