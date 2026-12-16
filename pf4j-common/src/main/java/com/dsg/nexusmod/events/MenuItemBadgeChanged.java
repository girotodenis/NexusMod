package com.dsg.nexusmod.events;

/**
 * Solicita a atualização do badge de um item do menu lateral.
 */
public record MenuItemBadgeChanged(String menuId, int badgeNumber) {
}
