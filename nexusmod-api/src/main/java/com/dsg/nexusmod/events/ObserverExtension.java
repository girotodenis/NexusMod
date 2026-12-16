package com.dsg.nexusmod.events;

import org.pf4j.ExtensionPoint;

/**
 * Ponto de extensão marcador para classes {@code @Extension} que possuam
 * métodos {@link Observer}. O host escaneia todas as extensões carregadas;
 * este marcador permite ao PF4J registrar a extensão no índice do plugin.
 *
 * <p>Um plugin que deseja reagir a eventos do {@link EventBus} deve declarar
 * uma extensão que implemente esta interface e anotar seus métodos de
 * tratamento com {@link Observer}. O registro efetivo das assinaturas é feito
 * pelo host (por exemplo, {@code ObserverRegistrar} na infraestrutura) ao
 * carregar a extensão e desfeito no unload do plugin.</p>
 *
 * <p>Esta interface não declara métodos; serve apenas como tipo de
 * extensão PF4J ({@link org.pf4j.ExtensionPoint}).</p>
 *
 * @see Observer
 * @see EventBus
 */
public interface ObserverExtension extends ExtensionPoint {
}
