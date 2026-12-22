package com.dsg.nexusmod.mermar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.json.JsonArray;
import com.dsg.nexusmod.json.JsonObject;
import com.dsg.nexusmod.mermar.dominio.Aleatoriedade;
import com.dsg.nexusmod.mermar.dominio.Catalogo;
import com.dsg.nexusmod.mermar.dominio.Partida;
import com.dsg.nexusmod.mermar.dominio.Preparacao;
import com.dsg.nexusmod.mermar.dominio.TipoNavio;

class TabuleiroPanelVisaoTest {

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

	private static Partida partidaRevelada() {
		Preparacao preparacao = new Preparacao(Catalogo.carregar(), List.of("J1", "J2"),
				new AleatoriedadeFixa());
		preparacao.escolherNavio("J1", TipoNavio.ESCUNA);
		preparacao.escolherNavio("J2", TipoNavio.CARAVELA);
		return new Partida("M-PANEL", List.of("J1", "J2"), preparacao);
	}

	@Test
	void mapaOficialNaoExibeMarcaPlaceholderNoPainel() {
		Partida partida = new Partida("M-PANEL-OFICIAL", List.of("J1", "J2"),
				FixtureMapaOficial.preparacaoRevelada());
		JsonObject publica = partida.visaoPublicaPara("J1").paraJson();

		TabuleiroPanel panel = new TabuleiroPanel();
		panel.setSize(900, 600);
		panel.atualizarVisaoPublica(publica, "J1");

		assertFalse(panel.isMapaPlaceholder());
		assertEquals("", panel.avisoMapa());
		assertEquals(17, panel.zonasRenderizadas().size());
		assertEquals(16, panel.portosRenderizados().size());
		assertEquals("Zona Teste 01", panel.zonasRenderizadas().get(0).nome());
		assertEquals("Porto Teste 01", panel.portosRenderizados().get(0).nome());
		BufferedImage imagem = new BufferedImage(900, 600, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = imagem.createGraphics();
		try {
			panel.paint(g);
		} finally {
			g.dispose();
		}
		assertNotEquals(0, imagem.getRGB(450, 300));
		panel.liberarRecursos();
	}

	@Test
	void renderizaZonasPortosENaviosPublicosComMapaConferido() {
		Partida partida = partidaRevelada();
		partida.registrarMovimento("J2", "Z02", "");
		JsonObject publica = partida.visaoPublicaPara("J1").paraJson();

		TabuleiroPanel panel = new TabuleiroPanel();
		panel.setSize(900, 600);
		panel.atualizarVisaoPublica(publica, "J1");

		assertFalse(panel.isMapaPlaceholder());
		assertEquals("", panel.avisoMapa());
		assertEquals(17, panel.zonasRenderizadas().size());
		assertEquals(16, panel.portosRenderizados().size());
		assertEquals(2, panel.naviosRenderizados().size());
		assertEquals("Nassau", panel.zonasRenderizadas().get(0).nome());
		assertEquals("Havana", panel.portosRenderizados().get(1).nome());

		TabuleiroPanel.NavioRender j1 = panel.naviosRenderizados().stream()
				.filter(navio -> navio.jogador().equals("J1")).findFirst().orElseThrow();
		TabuleiroPanel.NavioRender j2 = panel.naviosRenderizados().stream()
				.filter(navio -> navio.jogador().equals("J2")).findFirst().orElseThrow();
		assertEquals("PORTO", j1.local());
		assertTrue(j1.proprio());
		assertEquals("MAR", j2.local());
		assertEquals("Z02", j2.zona());
		assertFalse(j2.proprio());

		BufferedImage imagem = new BufferedImage(900, 600, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = imagem.createGraphics();
		try {
			panel.paint(g);
		} finally {
			g.dispose();
		}
		assertNotEquals(0, imagem.getRGB(0, 0));
		assertNotEquals(0, imagem.getRGB(450, 300));

		panel.limparVisao();
		assertTrue(panel.naviosRenderizados().isEmpty());
		assertEquals(17, panel.zonasRenderizadas().size());
		assertFalse(panel.isMapaPlaceholder());
		assertEquals("Nassau", panel.zonasRenderizadas().get(0).nome());
		panel.liberarRecursos();
	}

	@Test
	void leLayoutETransparenciaDaVisaoParaAsZonas() {
		JsonObject zona = JsonObject.builder()
				.put("id", "Z01")
				.put("nome", "Nassau")
				.put("x", java.math.BigDecimal.valueOf(100))
				.put("y", java.math.BigDecimal.valueOf(200))
				.put("portoX", java.math.BigDecimal.valueOf(90))
				.put("portoY", java.math.BigDecimal.valueOf(210))
				.put("transparencia", java.math.BigDecimal.valueOf(0.10))
				.put("possuiPorto", true)
				.put("placeholder", false)
				.putStrings("adjacentes", List.of())
				.build();
		JsonObject visao = JsonObject.builder()
				.put("mapaPlaceholder", false)
				.put("avisoMapa", "")
				.put("zonas", com.dsg.nexusmod.json.JsonArray.of(zona))
				.put("portos", com.dsg.nexusmod.json.JsonArray.of())
				.put("navios", com.dsg.nexusmod.json.JsonArray.of())
				.build();

		TabuleiroPanel panel = new TabuleiroPanel();
		panel.setSize(900, 600);
		panel.atualizarVisaoPublica(visao, "J1");

		TabuleiroPanel.ZonaRender render = panel.zonasRenderizadas().get(0);
		assertEquals(100.0, render.x(), 1e-9);
		assertEquals(200.0, render.y(), 1e-9);
		assertEquals(90.0, render.portoX(), 1e-9);
		assertEquals(210.0, render.portoY(), 1e-9);
		assertEquals(0.10, render.transparencia(), 1e-9);

		BufferedImage imagem = new BufferedImage(900, 600, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = imagem.createGraphics();
		try {
			panel.paint(g);
		} finally {
			g.dispose();
		}
		panel.liberarRecursos();
	}

	private static JsonObject navioPublico(String jogador, String zona, String porto, String local) {
		return JsonObject.builder()
				.put("jogador", jogador)
				.put("posicao", JsonObject.builder()
						.put("zona", zona)
						.put("porto", porto)
						.put("local", local)
						.build())
				.put("navio", JsonObject.builder().put("tipo", "Escuna").build())
				.build();
	}

	private static double fracaoSobreposicao(TabuleiroPanel.NavioTela a, TabuleiroPanel.NavioTela b) {
		double largura = 3.0 * a.s();
		double altura = 2.5 * a.s();
		double sobreposicao = Math.max(0, largura - Math.abs(a.px() - b.px()))
				* Math.max(0, altura - Math.abs(a.py() - b.py()));
		double uniao = 2 * largura * altura - sobreposicao;
		return uniao <= 0 ? 0 : sobreposicao / uniao;
	}

	@Test
	void naviosNaMesmaZonaNaoSobrepoemMaisQueVintePorCento() {
		JsonArray navios = JsonArray.of(
				navioPublico("J1", "Z01", "P01", "PORTO"),
				navioPublico("J2", "Z01", "P01", "PORTO"),
				navioPublico("J3", "Z01", "P01", "PORTO"),
				navioPublico("J4", "Z01", "P01", "PORTO"),
				navioPublico("J5", "Z01", "P01", "PORTO"),
				navioPublico("J6", "Z07", "", "MAR"),
				navioPublico("J7", "Z07", "", "MAR"),
				navioPublico("J8", "Z07", "", "MAR"),
				navioPublico("J9", "Z02", "P02", "PORTO"),
				navioPublico("J10", "Z02", "", "MAR"));
		JsonObject visao = JsonObject.builder()
				.put("mapaPlaceholder", false)
				.put("avisoMapa", "")
				.put("navios", navios)
				.build();

		TabuleiroPanel panel = new TabuleiroPanel();
		panel.setSize(900, 600);
		panel.atualizarVisaoPublica(visao, "J1");

		List<TabuleiroPanel.NavioTela> tela = panel.calcularNaviosTela(900, 600);
		assertEquals(10, tela.size());
		for (int i = 0; i < tela.size(); i++) {
			TabuleiroPanel.NavioTela a = tela.get(i);
			assertTrue(a.posicionado(), "navio posicionado no tabuleiro");
			for (int j = i + 1; j < tela.size(); j++) {
				TabuleiroPanel.NavioTela b = tela.get(j);
				if (!a.navio().zona().equals(b.navio().zona())) {
					continue;
				}
				assertTrue(Math.hypot(a.px() - b.px(), a.py() - b.py()) > 0,
						"barcos da mesma zona não podem coincidir");
				assertTrue(fracaoSobreposicao(a, b) <= 0.20,
						"sobreposição total entre barcos da mesma zona deve ser no máximo 20%");
			}
		}
		panel.liberarRecursos();
	}

	@Test
	void leAvisoDeMapaPlaceholderDaVisaoPublica() {
		JsonObject visao = JsonObject.builder()
				.put("mapaPlaceholder", true)
				.put("avisoMapa", "MAPA PLACEHOLDER — teste")
				.put("zonas", com.dsg.nexusmod.json.JsonArray.of())
				.put("portos", com.dsg.nexusmod.json.JsonArray.of())
				.put("navios", com.dsg.nexusmod.json.JsonArray.of())
				.build();

		TabuleiroPanel panel = new TabuleiroPanel();
		panel.setSize(900, 600);
		panel.atualizarVisaoPublica(visao, "J1");

		assertTrue(panel.isMapaPlaceholder());
		assertTrue(panel.avisoMapa().contains("MAPA PLACEHOLDER"));
		panel.liberarRecursos();
	}
}
