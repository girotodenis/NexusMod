package com.dsg.nexusmod.mermar;

import org.pf4j.Plugin;
import org.pf4j.PluginWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.mermar.dominio.Catalogo;

public class MermarPlugin extends Plugin {

	private static final Logger log = LoggerFactory.getLogger(MermarPlugin.class);

	private volatile MermarEstadoJogo estadoJogo;

	public MermarPlugin(PluginWrapper wrapper) {
		super(wrapper);
	}

	@Override
	public void start() {
		Catalogo catalogo = Catalogo.carregar();
		estadoJogo = new MermarEstadoJogo(catalogo);
		if (catalogo.contemPlaceholders()) {
			log.warn("Plugin Mermar iniciado com catálogo placeholder: {} de {} itens pendentes; conteúdo completo não confirmado",
					catalogo.totalPlaceholders(), catalogo.totalItens());
		} else {
			log.info("Plugin Mermar iniciado");
		}
	}

	@Override
	public void stop() {
		MermarEstadoJogo estado = estadoJogo;
		estadoJogo = null;
		if (estado != null) {
			estado.encerrar();
		}
		log.info("Plugin Mermar parado");
	}

	MermarEstadoJogo estadoJogo() {
		return estadoJogo;
	}
}
