package com.dsg.nexusmod.mermar.dominio;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Habilidade especial de capitão classificada por código e parâmetros, sem
 * texto livre executável. Apenas metadado de catálogo; efeitos continuam
 * bloqueados até a confirmação ({@code confirmada=false}).
 */
public record HabilidadeCapitao(String codigo, Map<String, String> parametros, boolean confirmada) {

	public HabilidadeCapitao {
		if (codigo == null || codigo.isBlank()) {
			throw new IllegalArgumentException("código da habilidade é obrigatório");
		}
		codigo = codigo.trim();
		Map<String, String> copia = new LinkedHashMap<>();
		if (parametros != null) {
			parametros.forEach((chave, valor) -> {
				if (chave != null && !chave.isBlank() && valor != null && !valor.isBlank()) {
					copia.put(chave.trim(), valor.trim());
				}
			});
		}
		parametros = Map.copyOf(copia);
	}

	public HabilidadeCapitao(String codigo, Map<String, String> parametros) {
		this(codigo, parametros, false);
	}

	public String parametro(String nome) {
		return nome == null ? null : parametros.get(nome.trim());
	}

	public boolean bloqueada() {
		return !confirmada;
	}
}
