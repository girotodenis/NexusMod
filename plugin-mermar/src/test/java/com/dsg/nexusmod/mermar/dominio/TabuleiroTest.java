package com.dsg.nexusmod.mermar.dominio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.json.JsonArray;
import com.dsg.nexusmod.json.JsonObject;

class TabuleiroTest {

	private static final class AleatoriedadeFixa implements Aleatoriedade {

		@Override
		public <T> void embaralhar(List<T> lista) {
			Collections.reverse(lista);
		}

		@Override
		public int proximoInt(int limite) {
			return 0;
		}
	}

	private static Preparacao preparacao() {
		return new Preparacao(Catalogo.carregar(), List.of("J1", "J2"), new AleatoriedadeFixa());
	}

	private static JsonObject porto(JsonObject mesa, String id) {
		for (var valor : mesa.getArray("portos").orElseThrow().values()) {
			if (valor instanceof JsonObject porto && id.equals(porto.getString("id").orElse(""))) {
				return porto;
			}
		}
		throw new AssertionError("porto ausente: " + id);
	}

	@Test
	void montaDezesseteZonasComTopologiaPlaceholderSimetricaE16Portos() {
		Preparacao preparacao = preparacao();
		Tabuleiro tabuleiro = new Tabuleiro(preparacao);

		assertTrue(tabuleiro.placeholder());
		assertTrue(tabuleiro.avisoMapa().contains("MAPA PLACEHOLDER"));
		assertEquals(preparacao.catalogo().mapa(), tabuleiro.mapaCatalogo());
		assertTrue(tabuleiro.mapaCatalogo().placeholder(),
				"mapa.xml ainda placeholder mantém a topologia em anel em uso");
		assertEquals(Tabuleiro.QUANTIDADE_ZONAS, tabuleiro.zonas().size());
		assertEquals(Tabuleiro.QUANTIDADE_PORTOS, tabuleiro.portos().size());
		assertTrue(tabuleiro.zonas().stream().allMatch(ZonaMaritima::placeholder));
		assertFalse(tabuleiro.zona("Z17").possuiPorto());
		assertTrue(tabuleiro.zona("Z01").possuiPorto());
		assertNotNull(tabuleiro.portoDaZona("Z01"));
		assertEquals("Z01", tabuleiro.porto("P01").zonaId());

		for (ZonaMaritima zona : tabuleiro.zonas()) {
			assertFalse(zona.adjacentes().isEmpty(), "zona sem adjacentes: " + zona.id());
			assertFalse(zona.adjacentes().contains(zona.id()));
			for (String adjacente : zona.adjacentes()) {
				assertTrue(tabuleiro.zona(adjacente).adjacenteA(zona.id()),
						"adjacência assimétrica: " + zona.id() + " -> " + adjacente);
			}
		}
		Map<String, List<String>> topologia = Tabuleiro.criarTopologiaPlaceholder();
		assertEquals(17, topologia.size());
		assertEquals(Set.of("Z01", "Z03"), new HashSet<>(topologia.get("Z02")));

		for (Porto porto : tabuleiro.portos()) {
			assertTrue(porto.placeholder());
			assertEquals(Nacao.DESCONHECIDA, porto.nacao());
			assertNotNull(porto.demanda());
			assertNotNull(porto.modificacao());
			assertTrue(porto.possuiDemanda());
			assertTrue(porto.possuiModificacao());
		}
	}

	@Test
	void visaoPublicaMantemDemandasEModificacoesOcultasAteRevelacao() {
		Preparacao preparacao = preparacao();
		Tabuleiro tabuleiro = new Tabuleiro(preparacao);
		Ficha demandaP01 = preparacao.demandaPorPorto().get("P01");
		Ficha demandaP02 = preparacao.demandaPorPorto().get("P02");
		Carta modificacaoP01 = preparacao.modificacaoPorPorto().get("P01");
		Carta modificacaoP02 = preparacao.modificacaoPorPorto().get("P02");

		JsonObject mesa = tabuleiro.visaoPublicaJson();
		assertTrue(mesa.getBoolean("mapaPlaceholder").orElse(false));
		assertTrue(mesa.getString("avisoMapa").orElse("").contains("MAPA PLACEHOLDER"));
		assertEquals(17, mesa.getArray("zonas").map(JsonArray::size).orElse(0));
		assertEquals(16, mesa.getArray("portos").map(JsonArray::size).orElse(0));
		assertEquals(17, mesa.getArray("trilhaMercadores").map(JsonArray::size).orElse(0));
		assertEquals(2, mesa.getArray("missoesReveladas").map(JsonArray::size).orElse(0));
		assertTrue(mesa.getObject("trilhaRecompensas")
				.flatMap(trilha -> trilha.getBoolean("placeholder")).orElse(false));
		assertEquals(10, mesa.getObject("trilhaGloria").flatMap(trilha -> trilha.getNumber("meta"))
				.map(valor -> valor.intValue()).orElse(0));
		assertEquals(20, mesa.getObject("reservas").flatMap(reservas -> reservas.getNumber("recompensas"))
				.map(valor -> valor.intValue()).orElse(0));

		JsonObject p01 = porto(mesa, "P01");
		JsonObject p02 = porto(mesa, "P02");
		assertTrue(p01.getObject("demanda").flatMap(d -> d.getBoolean("viradaParaBaixo")).orElse(false));
		assertFalse(p01.getObject("demanda").flatMap(d -> d.getString("id")).isPresent());
		assertFalse(p01.getObject("modificacao").flatMap(m -> m.getString("id")).isPresent());
		assertFalse(mesa.toString().contains(demandaP01.id()));
		assertFalse(mesa.toString().contains(demandaP02.id()));
		assertFalse(mesa.toString().contains(modificacaoP01.id()));
		assertFalse(mesa.toString().contains(modificacaoP02.id()));

		assertEquals(demandaP01, tabuleiro.revelarDemanda("P01"));
		JsonObject mesaComDemanda = tabuleiro.visaoPublicaJson();
		JsonObject p01Revelado = porto(mesaComDemanda, "P01");
		assertEquals(demandaP01.id(), p01Revelado.getObject("demanda")
				.flatMap(d -> d.getString("id")).orElse(""));
		assertFalse(p01Revelado.getObject("demanda")
				.flatMap(d -> d.getBoolean("viradaParaBaixo")).orElse(true));
		assertFalse(p01Revelado.getObject("modificacao").flatMap(m -> m.getString("id")).isPresent());
		assertFalse(mesaComDemanda.toString().contains(demandaP02.id()));

		assertEquals(modificacaoP01, tabuleiro.revelarModificacao("P01"));
		JsonObject mesaComModificacao = tabuleiro.visaoPublicaJson();
		assertEquals(modificacaoP01.id(), porto(mesaComModificacao, "P01").getObject("modificacao")
				.flatMap(m -> m.getString("id")).orElse(""));
		assertFalse(mesaComModificacao.toString().contains(modificacaoP02.id()));

		assertThrows(RegraJogoException.class, () -> tabuleiro.revelarDemanda("P99"));
	}
}
