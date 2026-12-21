package com.dsg.nexusmod.mermar.dominio;

import java.util.Objects;

import com.dsg.nexusmod.json.JsonObject;

/** Especialista contratado, exposto publicamente enquanto válido. */
public record Especialista(String jogadorId, Carta carta, DetalhesCarta detalhes) {

	public Especialista {
		if (jogadorId == null || jogadorId.isBlank()) {
			throw new IllegalArgumentException("jogador do especialista é obrigatório");
		}
		Objects.requireNonNull(carta, "carta do especialista é obrigatória");
		detalhes = detalhes == null ? carta.detalhes() : detalhes;
		if (detalhes.especialista() == null) {
			throw new IllegalArgumentException("Especialista sem tipo classificado: " + carta.id());
		}
	}

	public String id() {
		return carta.id();
	}

	public TipoEspecialista tipo() {
		return detalhes.especialista();
	}

	public String portoContratacao() {
		return detalhes.local();
	}

	public boolean placeholder() {
		return carta.placeholder() || detalhes.placeholder();
	}

	public boolean efeitoConfirmado() {
		return detalhes.possuiEfeitoConfirmado();
	}

	/**
	 * Bloqueia a resolução do efeito individual enquanto o catálogo não o
	 * declarar confirmado, identificando a carta em vez de presumir regras.
	 */
	public void exigirEfeitoConfirmado() {
		if (placeholder() || !efeitoConfirmado()) {
			throw new RegraJogoException(RegraJogoException.EFEITO_PLACEHOLDER,
					"Efeito do especialista " + id() + " está em placeholder ou não confirmado");
		}
	}

	public JsonObject paraJson() {
		JsonObject.Builder builder = JsonObject.builder()
				.put("jogador", jogadorId)
				.put("id", id())
				.put("tipo", tipo().name())
				.put("porto", portoContratacao())
				.put("texto", carta.texto())
				.put("placeholder", placeholder())
				.put("efeitoConfirmado", efeitoConfirmado())
				.put("efeitoCodigo", detalhes.efeito().codigo());
		if (!detalhes.nome().isEmpty()) {
			builder.put("nome", detalhes.nome());
		}
		return builder.build();
	}
}
