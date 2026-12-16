package com.dsg.nexusmod.events;

import org.pf4j.ExtensionPoint;

/**
 * Ponto de extensão marcador para classes {@code @Extension} que possuam
 * métodos {@link Observer}. O host escaneia todas as extensões carregadas;
 * este marcador permite ao PF4J registrar a extensão no índice do plugin.
 */
public interface ObserverExtension extends ExtensionPoint {
}
