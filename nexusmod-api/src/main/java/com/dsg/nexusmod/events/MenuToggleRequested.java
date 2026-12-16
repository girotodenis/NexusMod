package com.dsg.nexusmod.events;

/**
 * Solicita ao menu lateral que alterne entre expandido e recolhido.
 *
 * <p>Evento sem carga útil interpretado pela apresentação para alternar o
 * estado do menu lateral principal.</p>
 *
 * @see EventBus
 * @see com.dsg.nexusmod.controller.MenuHost
 */
public record MenuToggleRequested() {
}
