package com.dsg.nexusmod.events;

/**
 * Solicita a alteração de visibilidade de um item do menu lateral.
 *
 * <p>Usado por plugins para exibir ou ocultar dinamicamente seus itens de menu
 * sem removê-los do registro de telas.</p>
 *
 * @param menuId  identificador do item de menu
 * @param visible {@code true} para exibir o item, {@code false} para ocultá-lo
 * @see EventBus
 */
public record MenuItemVisibilityChanged(String menuId, boolean visible) {
}
