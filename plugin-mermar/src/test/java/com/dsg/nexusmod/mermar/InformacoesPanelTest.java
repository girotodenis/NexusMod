package com.dsg.nexusmod.mermar;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

class InformacoesPanelTest {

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
		return new Partida("M-INFO", List.of("J1", "J2"), preparacao);
	}

	@Test
	void exibeIndicadoresRecursosPrivadosEHistoricoSemMisturarJogadores() {
		Partida partida = partidaRevelada();
		partida.definirEstadoPrivado("J1", JsonObject.builder()
				.put("ouro", java.math.BigDecimal.valueOf(47))
				.put("carga", JsonArray.ofStrings(List.of("CARGA_A")))
				.put("cartas", JsonArray.ofStrings(List.of("GLORIA_A")))
				.put("missao", "MISSAO_A")
				.put("rumor", "RUMOR_A")
				.put("segredo", "SEGREDO_J1")
				.build());
		partida.definirEstadoPrivado("J2", JsonObject.builder().put("segredo", "SEGREDO_J2").build());
		partida.registrarMensagemPrivada("J1", "MENSAGEM_PRIVADA_J1");
		partida.registrarMensagemPrivada("J2", "MENSAGEM_PRIVADA_J2");
		partida.anunciarEnterroOuro("J1", 20);
		partida.registrarEventoPublico("J1", "VENDA", "vendeu cargas na demanda");
		partida.definirDecisaoPendente("D1", "J1", "Escolher rota", List.of("Norte", "Sul"));

		InformacoesPanel painelJ1 = new InformacoesPanel();
		painelJ1.atualizar(partida.visaoPublicaPara("J1").paraJson(),
				partida.visaoPrivadaPara("J1").paraJson(), partida.visaoPara("J1"));
		String indicadores = painelJ1.textoIndicadores();
		assertTrue(indicadores.contains("Rodada: 1"));
		assertTrue(indicadores.contains("Jogador ativo: " + partida.preparacao().primeiroJogador()));
		assertTrue(indicadores.contains("Ações restantes: 3"));
		assertTrue(indicadores.contains("Decisão pendente: SUA"));
		assertTrue(indicadores.contains("Norte, Sul"));

		String recursos = painelJ1.textoRecursos();
		assertTrue(recursos.contains("Capitão:"));
		assertTrue(recursos.contains("Navio:"));
		assertTrue(recursos.contains("Danos/localizações:"));
		assertTrue(recursos.contains("Ouro: 47"));
		assertTrue(recursos.contains("Ouro enterrado (privado): 20"));
		assertTrue(recursos.contains("Carga: 1 (CARGA_A)"));
		assertTrue(recursos.contains("Cartas: 1 (GLORIA_A)"));
		assertTrue(recursos.contains("Missão: MISSAO_A"));
		assertTrue(recursos.contains("Rumor: RUMOR_A"));
		assertFalse(recursos.contains("SEGREDO_J2"));

		String mesa = painelJ1.textoMesa();
		assertFalse(mesa.contains("MAPA PLACEHOLDER"));
		assertTrue(mesa.contains("Zonas: 17"));
		assertTrue(mesa.contains("Portos: 16"));
		assertTrue(mesa.contains("Missões expostas:"));
		assertTrue(mesa.contains("Glória pública:"));
		assertTrue(mesa.contains("Recompensas:"));
		assertTrue(mesa.contains("Mercadores: 17"));
		assertTrue(mesa.contains("Navios públicos:"));

		String historico = painelJ1.textoHistorico();
		assertTrue(historico.contains("VENDA"));
		assertFalse(historico.contains("MENSAGEM_PRIVADA_J1"));
		String mensagens = painelJ1.textoMensagensPrivadas();
		assertTrue(mensagens.contains("MENSAGEM_PRIVADA_J1"));
		assertFalse(mensagens.contains("MENSAGEM_PRIVADA_J2"));
		assertFalse(historico.contains("SEGREDO_J1"));

		InformacoesPanel painelJ2 = new InformacoesPanel();
		painelJ2.atualizar(partida.visaoPublicaPara("J2").paraJson(),
				partida.visaoPrivadaPara("J2").paraJson(), partida.visaoPara("J2"));
		assertTrue(painelJ2.textoIndicadores().contains("Decisão pendente: aguardando J1"));
		assertFalse(painelJ2.textoRecursos().contains("SEGREDO_J1"));
		assertFalse(painelJ2.textoRecursos().contains("CARGA_A"));
		assertFalse(painelJ2.textoMensagensPrivadas().contains("MENSAGEM_PRIVADA_J1"));
		assertTrue(painelJ2.textoMensagensPrivadas().contains("MENSAGEM_PRIVADA_J2"));

		painelJ1.limpar();
		assertTrue(painelJ1.textoIndicadores().contains("Sem partida iniciada"));
	}

	@Test
	void naoExibeAvisoDeMapaPlaceholderComMapaConfirmado() {
		Partida partida = new Partida("M-INFO-OFICIAL", List.of("J1", "J2"),
				FixtureMapaOficial.preparacaoRevelada());
		InformacoesPanel painel = new InformacoesPanel();
		painel.atualizar(partida.visaoPublicaPara("J1").paraJson(),
				partida.visaoPrivadaPara("J1").paraJson(), partida.visaoPara("J1"));
		assertFalse(painel.textoMesa().contains("MAPA PLACEHOLDER"));
		assertTrue(painel.textoMesa().contains("Zonas: 17"));
	}

	@Test
	void exibeDeclaracaoECondicaoDeEncerramentoComDesempate() {
		Partida partida = partidaRevelada();
		partida.tabuleiro().adicionarGloria("J1", 8);
		partida.anunciarEnterroOuro("J1", 20);
		partida.tabuleiro().adicionarGloria("J2", 8);
		partida.anunciarEnterroOuro("J2", 29);
		partida.declararVitoria("J1");

		InformacoesPanel painel = new InformacoesPanel();
		painel.atualizar(partida.visaoPublicaPara("J2").paraJson(),
				partida.visaoPrivadaPara("J2").paraJson(), partida.visaoPara("J2"));
		assertTrue(painel.textoIndicadores().contains("Declaração de vitória: J1"));
		assertTrue(painel.textoIndicadores().contains("ouro enterrado revelado 20"));

		while (!partida.encerrada()) {
			String ativo = partida.jogadorAtivo();
			partida.aplicarComando(ativo, partida.ultimaSequencia(ativo) + 1,
					JsonObject.builder().put("acao", Partida.ACAO_PASSAR).build());
		}

		painel.atualizar(partida.visaoPublicaPara("J2").paraJson(),
				partida.visaoPrivadaPara("J2").paraJson(), partida.visaoPara("J2"));
		String indicadores = painel.textoIndicadores();
		assertTrue(indicadores.contains("Condição de encerramento: DECLARACAO_VITORIA"));
		assertTrue(indicadores.contains("Desempate utilizado: OURO_ENTERRADO"));
		assertTrue(indicadores.contains("Vencedores: J2"));
	}
}
