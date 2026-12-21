package com.dsg.nexusmod.mermar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.mermar.dominio.Catalogo;
import com.dsg.nexusmod.mermar.rede.ConfiguracaoRede;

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
}
