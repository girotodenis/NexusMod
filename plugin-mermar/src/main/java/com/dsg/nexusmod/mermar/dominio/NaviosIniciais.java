package com.dsg.nexusmod.mermar.dominio;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * Valores iniciais das embarcações de escolha (escuna e caravela) conforme
 * {@code docs/plano-plugin-mermar/plano-jogo/navios.md}. O catálogo de
 * embarcações ainda está em placeholder e a correspondência autoritativa dos
 * atributos permanece pendente de conferência (seção 19 das regras), por isso
 * os navios gerados continuam marcados como placeholder.
 */
public final class NaviosIniciais {

	private NaviosIniciais() {
	}

	public static Navio criar(String id, TipoNavio tipo) {
		Objects.requireNonNull(tipo, "tipo de embarcação é obrigatório");
		if (!tipo.escolhaInicial()) {
			throw new IllegalArgumentException("Embarcação não é escolha inicial: " + tipo.rotulo());
		}
		return switch (tipo) {
			case ESCUNA -> new Navio(id, tipo, 2, 2, 2, 1, 4, true);
			case CARAVELA -> new Navio(id, tipo, 3, 4, 1, 1, 2, true);
			default -> throw new IllegalArgumentException("Embarcação não é escolha inicial: " + tipo.rotulo());
		};
	}

	public static Map<LocalImpacto, Integer> locaisImpacto(Navio navio) {
		Objects.requireNonNull(navio, "navio é obrigatório");
		EnumMap<LocalImpacto, Integer> valores = new EnumMap<>(LocalImpacto.class);
		for (LocalImpacto local : LocalImpacto.values()) {
			valores.put(local, navio.valorInicial(local));
		}
		return Collections.unmodifiableMap(valores);
	}
}
