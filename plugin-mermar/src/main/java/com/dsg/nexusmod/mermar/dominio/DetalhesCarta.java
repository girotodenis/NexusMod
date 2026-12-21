package com.dsg.nexusmod.mermar.dominio;

import java.math.BigDecimal;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import com.dsg.nexusmod.json.JsonArray;
import com.dsg.nexusmod.json.JsonObject;
import com.dsg.nexusmod.json.JsonValue;

/**
 * Metadados estruturados e opcionais de uma carta. Sem classificação no
 * catálogo, tudo permanece pendente/placeholder e não pode ser resolvido por
 * suposição.
 */
public record DetalhesCarta(String local, String localConclusao, TipoAcaoRumor acaoRumor, Pericia pericia,
		TipoConclusaoMissao conclusaoMissao, int recompensaOuro, EfeitoCarta efeito, boolean placeholder,
		boolean revelarAoInvestigar, boolean manterVisivelAposInvestigar, boolean permiteOutroRumor,
		Set<ContextoUso> janelas, TipoEspecialista especialista) {

	private static final DetalhesCarta PENDENTE = new DetalhesCarta("", "", null, null, null, 0,
			EfeitoCarta.pendente(), true, false, false, false, Set.of(), null);

	public DetalhesCarta {
		local = local == null ? "" : local.trim();
		localConclusao = localConclusao == null ? "" : localConclusao.trim();
		efeito = efeito == null ? EfeitoCarta.pendente() : efeito;
		if (recompensaOuro < 0) {
			throw new IllegalArgumentException("Recompensa em ouros não pode ser negativa: " + recompensaOuro);
		}
		janelas = janelas == null ? Set.of() : Set.copyOf(new LinkedHashSet<>(janelas));
		if (placeholder && efeito.confirmado()) {
			throw new IllegalArgumentException("Detalhes placeholder não podem declarar efeito confirmado");
		}
	}

	public static DetalhesCarta pendente() {
		return PENDENTE;
	}

	public boolean possuiEfeitoConfirmado() {
		return !placeholder && efeito.confirmado();
	}

	public boolean janelaPermitida(ContextoUso contexto) {
		return contexto != null && janelas.contains(contexto);
	}

	public boolean possuiJanela() {
		return !janelas.isEmpty();
	}

	public boolean temDados() {
		return !local.isEmpty() || !localConclusao.isEmpty() || acaoRumor != null || pericia != null
				|| conclusaoMissao != null || recompensaOuro > 0 || !efeito.estaPendente() || !placeholder
				|| revelarAoInvestigar || manterVisivelAposInvestigar || permiteOutroRumor || !janelas.isEmpty()
				|| especialista != null;
	}

	public JsonObject paraJson() {
		JsonObject.Builder builder = JsonObject.builder()
				.put("placeholder", placeholder)
				.put("efeitoCodigo", efeito.codigo())
				.put("efeitoConfirmado", efeito.confirmado())
				.put("recompensaOuro", BigDecimal.valueOf(recompensaOuro))
				.put("revelarAoInvestigar", revelarAoInvestigar)
				.put("manterVisivelAposInvestigar", manterVisivelAposInvestigar)
				.put("permiteOutroRumor", permiteOutroRumor);
		if (!local.isEmpty()) {
			builder.put("local", local);
		}
		if (!localConclusao.isEmpty()) {
			builder.put("localConclusao", localConclusao);
		}
		if (acaoRumor != null) {
			builder.put("acaoRumor", acaoRumor.name());
		}
		if (pericia != null) {
			builder.put("pericia", pericia.name());
		}
		if (conclusaoMissao != null) {
			builder.put("conclusaoMissao", conclusaoMissao.name());
		}
		if (especialista != null) {
			builder.put("especialista", especialista.name());
		}
		if (!janelas.isEmpty()) {
			List<JsonValue> valores = janelas.stream()
					.map(janela -> (JsonValue) new com.dsg.nexusmod.json.JsonString(janela.name())).toList();
			builder.put("janelas", JsonArray.of(valores.toArray(JsonValue[]::new)));
		}
		return builder.build();
	}

	public static boolean equalsPendente(DetalhesCarta detalhes) {
		return Objects.equals(PENDENTE, detalhes);
	}
}
