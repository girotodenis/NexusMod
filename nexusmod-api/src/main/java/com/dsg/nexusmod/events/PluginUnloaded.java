package com.dsg.nexusmod.events;

/**
 * Publicado quando um plugin é parado/descarregado do host (desativação,
 * remoção ou atualização). A UI escuta para limpar menus, painéis, rodapé,
 * controllers e contribuidores do plugin.
 *
 * <p>É o ponto central de limpeza do ciclo de vida: ao receber este evento, a
 * apresentação remove telas/menus, painéis laterais, ações de rodapé,
 * controllers, contribuidores de configurações e temas, e assinaturas de
 * eventos pertencentes ao plugin informado. Também deve chamar
 * {@code dispose} dos objetos criados por definições do plugin.</p>
 *
 * @param pluginId identificador do plugin descarregado
 * @see EventBus
 * @see com.dsg.nexusmod.events.ObserverExtension
 */
public record PluginUnloaded(String pluginId) {
}
