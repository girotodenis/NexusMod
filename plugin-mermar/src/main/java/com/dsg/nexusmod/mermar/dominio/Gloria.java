package com.dsg.nexusmod.mermar.dominio;

import java.util.Objects;

import com.dsg.nexusmod.json.JsonObject;

/** Carta de glória recebida pelo jogador, com janela e efeito classificados. */
public final class Gloria {

	private final Carta carta;
	private final DetalhesCarta detalhes;

	public Gloria(Carta carta) {
		this.carta = Objects.requireNonNull(carta, "carta de glória é obrigatória");
		this.detalhes = carta.detalhes();
	}

	public Carta carta() {
		return carta;
	}

	public String id() {
		return carta.id();
	}

	public DetalhesCarta detalhes() {
		return detalhes;
	}

	public boolean placeholder() {
		return carta.placeholder() || detalhes.placeholder();
	}

	public boolean efeitoConfirmado() {
		return detalhes.possuiEfeitoConfirmado();
	}

	public EfeitoCarta efeito() {
		return detalhes.efeito();
	}

	public boolean podeSerUsadaEm(ContextoUso contexto) {
		if (!detalhes.possuiJanela()) {
			return false;
		}
		return detalhes.janelaPermitida(contexto);
	}

	public JsonObject paraJson() {
		JsonObject.Builder builder = JsonObject.builder()
				.put("id", id())
				.put("tipo", carta.tipo().name())
				.put("texto", carta.texto())
				.put("placeholder", placeholder())
				.put("efeitoResolvido", carta.efeitoResolvido() && efeitoConfirmado())
				.put("efeitoConfirmado", efeitoConfirmado())
				.put("efeitoCodigo", efeito().codigo());
		if (!detalhes.nome().isEmpty()) {
			builder.put("nome", detalhes.nome());
		}
		if (!detalhes.janelas().isEmpty()) {
			builder.put("janelas", com.dsg.nexusmod.json.JsonArray.ofStrings(
					detalhes.janelas().stream().map(Enum::name).toList()));
		}
		return builder.build();
	}
}
