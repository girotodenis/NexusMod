package com.dsg.nexusmod.mermar.dominio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class CatalogoTest {

	private static Catalogo catalogo;

	@BeforeAll
	static void carregarCatalogo() {
		catalogo = Catalogo.carregar();
	}

	@Test
	void carregaQuantidadesOficiaisComoPlaceholders() {
		assertEquals(16, catalogo.quantidadeOficialCapitaes());
		assertEquals(16, catalogo.capitaes().size());
		assertEquals(20, catalogo.quantidadeOficialNavios());
		assertEquals(20, catalogo.navios().size());
		assertEquals(246, catalogo.cartas().size());
		assertEquals(61, catalogo.fichas().size());
		assertEquals(343, catalogo.totalItens());
		assertEquals(343, catalogo.totalPlaceholders());
		assertTrue(catalogo.contemPlaceholders());
	}

	@Test
	void distribuiCartasEFichasPorTipoConformeManual() {
		assertEquals(34, catalogo.cartas(TipoCarta.EVENTO).size());
		assertEquals(70, catalogo.cartas(TipoCarta.GLORIA).size());
		assertEquals(25, catalogo.cartas(TipoCarta.MISSAO).size());
		assertEquals(25, catalogo.cartas(TipoCarta.RUMOR).size());
		assertEquals(64, catalogo.cartas(TipoCarta.CARGA).size());
		assertEquals(16, catalogo.cartas(TipoCarta.MODIFICACAO).size());
		assertEquals(12, catalogo.cartas(TipoCarta.ARMA_ESPECIAL).size());

		assertEquals(24, catalogo.fichas(TipoFicha.DEMANDA).size());
		assertEquals(17, catalogo.fichas(TipoFicha.MERCADOR).size());
		assertEquals(20, catalogo.fichas(TipoFicha.RECOMPENSA).size());

		assertEquals(34, catalogo.quantidadesOficiaisCartas().get(TipoCarta.EVENTO));
		assertEquals(70, catalogo.quantidadesOficiaisCartas().get(TipoCarta.GLORIA));
		assertEquals(64, catalogo.quantidadesOficiaisCartas().get(TipoCarta.CARGA));
		assertEquals(24, catalogo.quantidadesOficiaisFichas().get(TipoFicha.DEMANDA));
		assertEquals(17, catalogo.quantidadesOficiaisFichas().get(TipoFicha.MERCADOR));
		assertEquals(20, catalogo.quantidadesOficiaisFichas().get(TipoFicha.RECOMPENSA));
	}

	@Test
	void itensFaltantesSaoGeradosComoPlaceholdersIdentificados() {
		assertEquals("CAP-PLACEHOLDER-16", catalogo.capitaes().get(15).id());
		assertEquals("NAV-PLACEHOLDER-20", catalogo.navios().get(19).id());
		assertEquals("CARTA-EVENTO-PLACEHOLDER-34", catalogo.cartas(TipoCarta.EVENTO).get(33).id());
		assertEquals("FICHA-MERCADOR-PLACEHOLDER-17", catalogo.fichas(TipoFicha.MERCADOR).get(16).id());

		Set<String> ids = new HashSet<>();
		catalogo.capitaes().forEach(item -> assertTrue(ids.add(item.id())));
		catalogo.navios().forEach(item -> assertTrue(ids.add(item.id())));
		catalogo.cartas().forEach(item -> assertTrue(ids.add(item.id())));
		catalogo.fichas().forEach(item -> assertTrue(ids.add(item.id())));
		assertEquals(catalogo.totalItens(), ids.size());
		assertTrue(ids.stream().allMatch(id -> id.contains("PLACEHOLDER")));
	}

	@Test
	void placeholdersNaoInventamConteudoNemValoresConferidos() {
		assertTrue(catalogo.capitaes().stream().allMatch(Capitao::placeholder));
		assertTrue(catalogo.capitaes().stream().allMatch(c -> c.nacionalidade() == Nacao.DESCONHECIDA));
		assertTrue(catalogo.capitaes().stream().allMatch(c -> c.pericias().equals(Pericias.desconhecidas())));
		assertTrue(catalogo.capitaes().stream().allMatch(c -> c.portoOrigem().matches("P\\d{2}")),
				"capitães placeholder usam portos provisórios P01..P16 do mapa placeholder");

		assertTrue(catalogo.navios().stream().allMatch(Navio::placeholder));
		assertTrue(catalogo.navios().stream().allMatch(n -> n.tipo() == TipoNavio.DESCONHECIDO));
		assertTrue(catalogo.navios().stream().allMatch(n -> n.rigidez() == 0 && n.carga() == 0 && n.tripulacao() == 0
				&& n.canhoes() == 0 && n.manobrabilidade() == 0));

		assertTrue(catalogo.cartas().stream().allMatch(Carta::placeholder));
		assertTrue(catalogo.cartas().stream().allMatch(c -> !c.efeitoResolvido()));

		assertTrue(catalogo.fichas().stream().allMatch(Ficha::placeholder));
		assertFalse(catalogo.fichas().isEmpty());
	}

	@Test
	void perfilProvisorioMantemPlaceholdersEPericiasJogaveis() {
		Catalogo provisorio = Catalogo.carregarProvisorio();
		assertEquals(343, provisorio.totalPlaceholders());
		assertTrue(provisorio.capitaes().stream().allMatch(Capitao::placeholder));
		assertTrue(provisorio.capitaes().stream()
				.allMatch(capitao -> capitao.pericias().equals(new Pericias(2, 2, 2, 2))),
				"perfil provisório destrava testes de perícia sem afirmar valores oficiais");
		assertEquals(catalogo.cartas().size(), provisorio.cartas().size());
	}

	@Test
	void listasEMapasDoCatalogoSaoImutaveis() {
		assertThrows(UnsupportedOperationException.class, () -> catalogo.capitaes().clear());
		assertThrows(UnsupportedOperationException.class, () -> catalogo.navios().clear());
		assertThrows(UnsupportedOperationException.class, () -> catalogo.cartas().clear());
		assertThrows(UnsupportedOperationException.class, () -> catalogo.fichas().clear());
		assertThrows(UnsupportedOperationException.class,
				() -> catalogo.quantidadesOficiaisCartas().put(TipoCarta.EVENTO, 1));
		assertThrows(UnsupportedOperationException.class,
				() -> catalogo.quantidadesOficiaisFichas().put(TipoFicha.DEMANDA, 1));
	}
}
