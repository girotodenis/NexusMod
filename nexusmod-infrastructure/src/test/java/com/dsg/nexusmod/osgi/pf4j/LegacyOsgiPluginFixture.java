package com.dsg.nexusmod.osgi.pf4j;

import java.util.List;

import org.pf4j.Extension;

import com.dsg.nexusmod.di.Inject;
import com.dsg.nexusmod.osgi.PluginServices;
import com.dsg.nexusmod.ui.ScreenDefinition;
import com.dsg.nexusmod.ui.ScreenProvider;
import com.dsg.nexusmod.ui.lifecycle.OnDispose;
import com.dsg.nexusmod.ui.lifecycle.OnInit;

/**
 * Fixture de extensão que emula um plugin legado ainda baseado em anotações do host
 * ({@link Inject}, {@link OnInit} e {@link OnDispose}) em vez de apenas contribuidores declarativos.
 *
 * <p>Usada para validar que o adaptador PF4J injeta {@link PluginServices}, executa os callbacks de
 * ciclo de vida anotados e contabiliza o descarte em uma propriedade de sistema.</p>
 */
@Extension
public class LegacyOsgiPluginFixture implements ScreenProvider {

	@Inject
	private PluginServices services;

	/**
	 * Callback de inicialização: marca a execução do {@code OnInit} e verifica se o serviço de
	 * eventos foi injetado com sucesso.
	 */
	@OnInit
	void onInit() {
		System.setProperty("nexusmod.annotated.init", "true");
		if (services != null && services.events() != null) {
			System.setProperty("nexusmod.annotated.events", "true");
		}
	}

	/**
	 * Callback de descarte: incrementa o contador de descartes em
	 * {@code nexusmod.annotated.dispose}.
	 */
	@OnDispose
	void onDispose() {
		increment("nexusmod.annotated.dispose");
	}

	/**
	 * Retorna a lista de telas do plugin; vazia pois a fixture serve apenas ao ciclo de vida.
	 *
	 * @return lista vazia de {@link ScreenDefinition}
	 */
	@Override
	public List<ScreenDefinition> screens() {
		return List.of();
	}

	/**
	 * Incrementa em um o valor inteiro armazenado em uma propriedade de sistema.
	 *
	 * @param key nome da propriedade de sistema a atualizar
	 */
	private static void increment(String key) {
		int current = Integer.getInteger(key, 0);
		System.setProperty(key, String.valueOf(current + 1));
	}
}
