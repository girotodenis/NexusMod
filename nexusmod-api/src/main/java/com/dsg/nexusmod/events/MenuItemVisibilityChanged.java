package com.dsg.nexusmod.events;

/**
 * Solicita a alteração de visibilidade de um item do menu lateral.
 */
public record MenuItemVisibilityChanged(String menuId, boolean visible) {
}
