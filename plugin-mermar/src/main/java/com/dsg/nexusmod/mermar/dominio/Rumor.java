package com.dsg.nexusmod.mermar.dominio;

import java.math.BigDecimal;
import java.util.Objects;

import com.dsg.nexusmod.json.JsonObject;

/**
 * Rumor privado do jogador até ser investigado. A carta e seus metadados só
 * entram na visão do dono; nenhum outro jogador recebe seus dados.
 */
public final class Rumor {

	private final Carta carta;
	private final DetalhesCarta detalhes;

	public Rumor(Carta carta) {
		this.carta = Objects.requireNonNull(carta, "carta do rumor é obrigatória");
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

	public String local() {
		return detalhes.local();
	}

	public TipoAcaoRumor acao() {
		return detalhes.acaoRumor();
	}

	public Pericia pericia() {
		return detalhes.pericia();
	}

	public boolean placeholder() {
		return carta.placeholder() || detalhes.placeholder();
	}

	public boolean efeitoConfirmado() {
		return detalhes.possuiEfeitoConfirmado();
	}

	public boolean revelarAoInvestigar() {
		return detalhes.revelarAoInvestigar();
	}

	public boolean manterVisivelAposInvestigar() {
		return detalhes.manterVisivelAposInvestigar();
	}

	public boolean permiteOutroRumor() {
		return detalhes.permiteOutroRumor();
	}

	public int recompensaOuro() {
		return detalhes.recompensaOuro();
	}

	public JsonObject paraJson() {
		JsonObject.Builder builder = JsonObject.builder()
				.put("id", id())
				.put("tipo", carta.tipo().name())
				.put("texto", carta.texto())
				.put("placeholder", placeholder())
				.put("efeitoResolvido", carta.efeitoResolvido() && efeitoConfirmado())
				.put("efeitoConfirmado", efeitoConfirmado())
				.put("recompensaOuro", BigDecimal.valueOf(recompensaOuro()))
				.put("revelarAoInvestigar", revelarAoInvestigar())
				.put("manterVisivel", manterVisivelAposInvestigar())
				.put("permiteOutroRumor", permiteOutroRumor());
		if (!detalhes.nome().isEmpty()) {
			builder.put("nome", detalhes.nome());
		}
		if (!local().isEmpty()) {
			builder.put("local", local());
		}
		if (acao() != null) {
			builder.put("acao", acao().name());
		}
		if (pericia() != null) {
			builder.put("pericia", pericia().name());
		}
		if (!detalhes.efeito().estaPendente()) {
			builder.put("efeitoCodigo", detalhes.efeito().codigo());
		}
		return builder.build();
	}
}
