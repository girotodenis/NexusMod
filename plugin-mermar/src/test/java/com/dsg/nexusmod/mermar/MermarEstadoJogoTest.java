package com.dsg.nexusmod.mermar;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.mermar.dominio.Catalogo;

class MermarEstadoJogoTest {

	@Test
	void estadoCarregaCatalogoPlaceholderENaoAfirmaConteudoCompleto() {
		Catalogo catalogo = Catalogo.carregar();
		MermarEstadoJogo estado = new MermarEstadoJogo(catalogo);

		assertSame(catalogo, estado.catalogo());
		assertFalse(estado.conteudoCompleto());
	}
}
