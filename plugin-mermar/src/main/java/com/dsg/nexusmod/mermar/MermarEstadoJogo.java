package com.dsg.nexusmod.mermar;

/**
 * Estado do jogo mantido enquanto o plugin está ativo. Nesta fase contém
 * apenas marcadores de ciclo de vida; as regras e o modelo da partida entram
 * nas fases seguintes.
 */
final class MermarEstadoJogo {

	private final long iniciadoEmEpochMs = System.currentTimeMillis();
	private volatile boolean partidaAtiva;

	long iniciadoEmEpochMs() {
		return iniciadoEmEpochMs;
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
