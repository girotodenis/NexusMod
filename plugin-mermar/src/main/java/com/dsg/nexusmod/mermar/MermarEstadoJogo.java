package com.dsg.nexusmod.mermar;

import java.util.Objects;

import com.dsg.nexusmod.mermar.dominio.Aleatoriedade;
import com.dsg.nexusmod.mermar.dominio.Catalogo;
import com.dsg.nexusmod.mermar.rede.BarramentoRede;
import com.dsg.nexusmod.mermar.rede.ConfiguracaoRede;
import com.dsg.nexusmod.mermar.rede.SessaoRede;
import com.dsg.nexusmod.osgi.PluginServices;
import com.dsg.nexusmod.osgi.PluginSession;

/**
 * Estado do jogo mantido enquanto o plugin está ativo. Carrega o catálogo e a
 * sessão de rede local; nenhum estado de rede é guardado em campo estático.
 */
final class MermarEstadoJogo {

	static final String CHAVE_SESSAO = "mermar.estado";

	private final long iniciadoEmEpochMs = System.currentTimeMillis();
	private final Catalogo catalogo;
	private final ConfiguracaoRede configuracaoRede;
	private final SessaoRede sessaoRede;
	private volatile boolean partidaAtiva;

	MermarEstadoJogo(Catalogo catalogo) {
		this(catalogo, ConfiguracaoRede.carregar());
	}

	MermarEstadoJogo(Catalogo catalogo, ConfiguracaoRede configuracaoRede) {
		this.catalogo = Objects.requireNonNull(catalogo, "catálogo é obrigatório");
		this.configuracaoRede = Objects.requireNonNull(configuracaoRede, "configuração de rede é obrigatória");
		this.sessaoRede = new SessaoRede(configuracaoRede, new BarramentoRede(), catalogo,
				Aleatoriedade.deProducao());
	}

	static MermarEstadoJogo obter(PluginServices services) {
		Objects.requireNonNull(services, "serviços do plugin são obrigatórios");
		PluginSession session = services.scope().session();
		synchronized (session) {
			return session.get(CHAVE_SESSAO, MermarEstadoJogo.class).orElseGet(() -> {
				MermarEstadoJogo novo = new MermarEstadoJogo(Catalogo.carregarProvisorio());
				session.put(CHAVE_SESSAO, novo);
				return novo;
			});
		}
	}

	long iniciadoEmEpochMs() {
		return iniciadoEmEpochMs;
	}

	Catalogo catalogo() {
		return catalogo;
	}

	ConfiguracaoRede configuracaoRede() {
		return configuracaoRede;
	}

	SessaoRede rede() {
		return sessaoRede;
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
		sessaoRede.close();
	}
}
