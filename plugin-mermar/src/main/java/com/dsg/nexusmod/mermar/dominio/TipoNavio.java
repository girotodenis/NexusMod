package com.dsg.nexusmod.mermar.dominio;

/** Tipos de embarcação do jogo base. */
public enum TipoNavio {
	ESCUNA("Escuna", true),
	CARAVELA("Caravela", true),
	FRAGATA("Fragata", false),
	GALEAO("Galeão", false),
	MAN_O_WAR("Man-o-War", false),
	DESCONHECIDO("Desconhecido", false);

	private final String rotulo;
	private final boolean escolhaInicial;

	TipoNavio(String rotulo, boolean escolhaInicial) {
		this.rotulo = rotulo;
		this.escolhaInicial = escolhaInicial;
	}

	public String rotulo() {
		return rotulo;
	}

	public boolean escolhaInicial() {
		return escolhaInicial;
	}
}
