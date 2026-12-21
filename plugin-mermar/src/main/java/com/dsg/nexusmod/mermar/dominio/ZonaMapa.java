package com.dsg.nexusmod.mermar.dominio;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Zona marítima no catálogo estruturado do mapa. Enquanto o mapa não for
 * conferido visualmente, a zona permanece marcada como placeholder.
 */
public record ZonaMapa(String id, String nome, String porto, Nacao nacao, List<AdjacenciaMapa> adjacencias,
		String efeitoLocal, boolean efeitoConfirmado, boolean placeholder) {

	public ZonaMapa {
		if (id == null || id.isBlank()) {
			throw new IllegalArgumentException("id da zona do mapa é obrigatório");
		}
		if (nome == null || nome.isBlank()) {
			throw new IllegalArgumentException("nome da zona do mapa é obrigatório");
		}
		porto = porto == null ? "" : porto.trim();
		nacao = nacao == null ? Nacao.DESCONHECIDA : nacao;
		adjacencias = adjacencias == null ? List.of() : List.copyOf(adjacencias);
		for (AdjacenciaMapa adjacencia : adjacencias) {
			Objects.requireNonNull(adjacencia, "adjacência da zona é obrigatória");
		}
		efeitoLocal = efeitoLocal == null ? "" : efeitoLocal.trim();
		if (efeitoConfirmado && efeitoLocal.isEmpty()) {
			throw new IllegalArgumentException("Efeito local confirmado exige texto na zona " + id);
		}
	}

	public boolean possuiPorto() {
		return !porto.isEmpty();
	}

	public List<String> zonasVizinhas() {
		return adjacencias.stream().map(AdjacenciaMapa::zonaVizinha).toList();
	}

	public boolean adjacenteA(String outraZonaId) {
		return outraZonaId != null && zonasVizinhas().contains(outraZonaId);
	}

	public Optional<AdjacenciaMapa> adjacenciaPara(String outraZonaId) {
		if (outraZonaId == null) {
			return Optional.empty();
		}
		return adjacencias.stream().filter(a -> a.zonaVizinha().equals(outraZonaId)).findFirst();
	}
}
