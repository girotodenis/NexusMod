package com.dsg.nexusmod.mermar;

import java.util.Objects;

import com.dsg.nexusmod.mermar.dominio.Catalogo;

/**
 * Estado do jogo mantido enquanto o plugin está ativo. Nesta fase carrega o
 * catálogo de conteúdo; as regras e o modelo da partida entram nas fases
 * seguintes.
 */
final class MermarEstadoJogo {

	private final long iniciadoEmEpochMs = System.currentTimeMillis();
	private final Catalogo catalogo;
	private volatile boolean partidaAtiva;

	MermarEstadoJogo(Catalogo catalogo) {
		this.catalogo = Objects.requireNonNull(catalogo, "catálogo é obrigatório");
	}

	long iniciadoEmEpochMs() {
		return iniciadoEmEpochMs;
	}

	Catalogo catalogo() {
		return catalogo;
	}

	boolean conteudoCompleto() {
		return !catalogo.contemPlaceholders();
	}

	boolean partidaAtiva() {
		return partidaAtiva;
	}

	void definirPartidaAtiva(boolean ativa) {
		this.partidaAtiva = ativa;
	}

	void encerrar() {
		partidaAtiva = false;
	}
}
