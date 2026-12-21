package com.dsg.nexusmod.mermar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.json.JsonObject;
import com.dsg.nexusmod.mermar.dominio.Catalogo;
import com.dsg.nexusmod.mermar.rede.BarramentoRede;
import com.dsg.nexusmod.mermar.rede.ConfiguracaoRede;
import com.dsg.nexusmod.mermar.rede.Envelope;
import com.dsg.nexusmod.mermar.rede.TipoMensagem;

class MermarEstadoJogoTest {

	@Test
	void estadoCarregaCatalogoPlaceholderENaoAfirmaConteudoCompleto() {
		Catalogo catalogo = Catalogo.carregar();
		MermarEstadoJogo estado = new MermarEstadoJogo(catalogo);

		assertSame(catalogo, estado.catalogo());
		assertFalse(estado.conteudoCompleto());
		assertNotNull(estado.rede());
		assertFalse(estado.rede().ativa());
		estado.encerrar();
		assertFalse(estado.rede().ativa());
	}

	@Test
	void configuracaoDeRedeCarregaIntervaloProvisorioDoRecurso() {
		ConfiguracaoRede configuracao = ConfiguracaoRede.carregar();

		assertEquals(45213, configuracao.portaPadrao());
		assertTrue(configuracao.limiteMinimoJogadores() >= 1);
		assertTrue(configuracao.limiteMaximoJogadores() >= configuracao.limiteMinimoJogadores());
		assertFalse(configuracao.intervaloConfirmado());
		assertTrue(configuracao.intervaloHeartbeatMs() < configuracao.timeoutInatividadeMs());
	}

	@Test
	void cacheGuardaUltimoEstadoAutorizadoEConexaoELimpaEmEncerrar() {
		BarramentoRede barramento = new BarramentoRede(Runnable::run);
		MermarEstadoJogo estado = new MermarEstadoJogo(Catalogo.carregar(), ConfiguracaoRede.carregar(),
				barramento);
		JsonObject sala = JsonObject.builder().put("id", "SALA-1").build();
		JsonObject partida = JsonObject.builder().put("visaoPublica", JsonObject.empty()).build();

		barramento.publicar(new Envelope(TipoMensagem.ESTADO_SALA, "SALA-1", "J1", 1, sala));
		barramento.publicar(new Envelope(TipoMensagem.ESTADO_PARTIDA, "P1", "J1", 2, partida));
		barramento.publicarEstado(BarramentoRede.EstadoConexao.CONECTADO, "Conectado ao anfitrião");

		assertEquals("SALA-1", estado.ultimoEstadoSala().getString("id").orElse(""));
		assertNotNull(estado.ultimoEstadoPartida());
		assertEquals(BarramentoRede.EstadoConexao.CONECTADO, estado.ultimoEstadoConexao());
		assertEquals("Conectado ao anfitrião", estado.ultimoDetalheConexao());
		assertTrue(estado.partidaAtiva());

		estado.encerrar();
		assertNull(estado.ultimoEstadoSala());
		assertNull(estado.ultimoEstadoPartida());
		assertEquals(BarramentoRede.EstadoConexao.DESCONECTADO, estado.ultimoEstadoConexao());
		assertEquals("", estado.ultimoDetalheConexao());
		assertFalse(estado.partidaAtiva());

		barramento.publicar(new Envelope(TipoMensagem.ESTADO_SALA, "SALA-2", "J1", 3,
				JsonObject.builder().put("id", "SALA-2").build()));
		assertNull(estado.ultimoEstadoSala(), "ouvinte de cache deve ser removido em encerrar()");
	}

	@Test
	void limparCacheRemoveEstadoDePartidaSalaEConexao() {
		BarramentoRede barramento = new BarramentoRede(Runnable::run);
		MermarEstadoJogo estado = new MermarEstadoJogo(Catalogo.carregar(), ConfiguracaoRede.carregar(),
				barramento);
		barramento.publicar(new Envelope(TipoMensagem.ESTADO_SALA, "SALA-1", "J1", 1,
				JsonObject.builder().put("id", "SALA-1").build()));
		barramento.publicar(new Envelope(TipoMensagem.ESTADO_PARTIDA, "P1", "J1", 2,
				JsonObject.builder().put("visaoPublica", JsonObject.empty()).build()));

		estado.limparCache();

		assertNull(estado.ultimoEstadoSala());
		assertNull(estado.ultimoEstadoPartida());
		assertFalse(estado.partidaAtiva());
		estado.encerrar();
	}
}
