package com.dsg.nexusmod.osgi.pf4j;

import org.pf4j.Extension;

import com.dsg.nexusmod.events.Observer;
import com.dsg.nexusmod.events.ObserverExtension;
import com.dsg.nexusmod.events.OpenSettingsRequested;

/**
 * Extensão de fixture que implementa {@link ObserverExtension} e registra um observer para
 * {@link OpenSettingsRequested}.
 *
 * <p>Ao receber o evento, grava o nome simples da classe do evento na propriedade de sistema
 * {@code nexusmod.observer.received}, permitindo que os testes observem a entrega fora do
 * classloader do plugin.</p>
 */
@Extension
public class FixtureObserverExtension implements ObserverExtension {

	/**
	 * Callback observer executado quando uma tela de configurações é solicitada; registra o tipo do
	 * evento em uma propriedade de sistema.
	 *
	 * @param event evento de solicitação de abertura das configurações
	 */
	@Observer
	public void aoAbrirConfiguracoes(OpenSettingsRequested event) {
		System.setProperty("nexusmod.observer.received", event.getClass().getSimpleName());
	}
}
