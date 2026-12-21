package com.dsg.nexusmod.mermar.dominio;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Catálogo estruturado do mapa (CM-01). Registra por zona porto,
 * nacionalidade, adjacências por borda e efeito local, e valida a simetria das
 * adjacências nos dois sentidos antes de o mapa deixar de ser placeholder.
 */
public record MapaCatalogo(List<ZonaMapa> zonas, boolean placeholder, String fonte) {

	public MapaCatalogo {
		zonas = zonas == null ? List.of() : List.copyOf(zonas);
		Set<String> ids = new LinkedHashSet<>();
		for (ZonaMapa zona : zonas) {
			if (!ids.add(zona.id())) {
				throw new IllegalArgumentException("Id de zona duplicado no mapa: " + zona.id());
			}
		}
		fonte = fonte == null ? "" : fonte.trim();
		if (!placeholder && fonte.isEmpty()) {
			throw new IllegalArgumentException("Mapa não placeholder exige fonte");
		}
	}

	public Optional<ZonaMapa> zona(String id) {
		if (id == null) {
			return Optional.empty();
		}
		return zonas.stream().filter(zona -> zona.id().equals(id)).findFirst();
	}

	public Map<String, ZonaMapa> porId() {
		Map<String, ZonaMapa> mapa = new LinkedHashMap<>();
		for (ZonaMapa zona : zonas) {
			mapa.put(zona.id(), zona);
		}
		return Map.copyOf(mapa);
	}

	public List<ZonaMapa> zonasComPorto() {
		return zonas.stream().filter(ZonaMapa::possuiPorto).toList();
	}

	public List<ZonaMapa> zonasSemPorto() {
		return zonas.stream().filter(zona -> !zona.possuiPorto()).toList();
	}

	/**
	 * Divergências de simetria: para cada adjacência deve existir a recíproca na
	 * zona vizinha, com a direção exatamente oposta.
	 */
	public List<String> divergenciasSimetria() {
		List<String> divergencias = new ArrayList<>();
		Map<String, ZonaMapa> indice = porId();
		for (ZonaMapa zona : zonas) {
			Set<String> vistas = new LinkedHashSet<>();
			for (AdjacenciaMapa adjacencia : zona.adjacencias()) {
				String chave = adjacencia.direcao().letra() + "->" + adjacencia.zonaVizinha();
				if (!vistas.add(chave)) {
					divergencias.add("Adjacência duplicada em " + zona.id() + ": " + chave);
				}
				ZonaMapa vizinha = indice.get(adjacencia.zonaVizinha());
				if (vizinha == null) {
					divergencias.add(zona.id() + " -> " + adjacencia.zonaVizinha()
							+ " aponta para zona inexistente no catálogo");
					continue;
				}
				DirecaoMapa esperada = adjacencia.direcao().oposta();
				boolean reciproca = vizinha.adjacencias().stream()
						.anyMatch(adj -> adj.zonaVizinha().equals(zona.id()) && adj.direcao() == esperada);
				if (!reciproca) {
					divergencias.add(zona.id() + " -> " + vizinha.id() + " (" + adjacencia.direcao().letra()
							+ "): falta " + vizinha.id() + " -> " + zona.id() + " (" + esperada.letra() + ")");
				}
			}
		}
		return List.copyOf(divergencias);
	}

	public boolean simetriaValida() {
		return divergenciasSimetria().isEmpty();
	}

	/**
	 * Mapa atendido como oficial: nem a raiz nem qualquer zona permanece marcada
	 * como placeholder. Enquanto {@code false}, o tabuleiro e a preparação mantêm
	 * a topologia placeholder em anel.
	 */
	public boolean conferido() {
		return !placeholder && !zonas.isEmpty() && zonas.stream().noneMatch(ZonaMapa::placeholder);
	}
}
