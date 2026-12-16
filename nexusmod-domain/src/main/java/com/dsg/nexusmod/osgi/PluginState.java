package com.dsg.nexusmod.osgi;

import java.util.Locale;

/**
 * Representa o estado do ciclo de vida de um plugin no host NexusMod.
 *
 * <p>Este enum pertence à camada de domínio e traduz para um vocabulário
 * próprio os estados vindos do framework de plugins (PF4J). As entidades de
 * plugin do módulo de API (por exemplo, {@code com.dsg.nexusmod.osgi.Plugin})
 * são criadas a partir de um {@code PluginState}; por isso {@link #from(String)}
 * é tolerante a valores desconhecidos, retornando {@link #UNKNOWN} em vez de
 * lançar exceção.</p>
 *
 * <p>O ciclo de vida típico observado pela aplicação é: o plugin é descoberto
 * e carregado ({@link #CREATED} ou {@link #RESOLVED}), passando a
 * {@link #STARTED} quando iniciado com sucesso; pode ser
 * {@link #STOPPED}, {@link #DISABLED} (desativado pelo usuário e persistido
 * pelo {@code PluginStateStore}), {@link #FAILED} em caso de erro, ou
 * {@link #UNLOADING}/{@link #UNLOADED}/{@link #DELETED} durante e após a
 * remoção do plugin.</p>
 *
 * <p>O enum é imutável e seguro para uso concorrente. Ele é apenas uma
 * classificação; a orquestração das transições fica a cargo do runtime de
 * plugins (adaptadores PF4J na camada de infraestrutura).</p>
 */
public enum PluginState {

	/** Plugin criado/registrado, mas ainda não resolvido nem iniciado. */
	CREATED,

	/** Plugin marcado como desativado pelo usuário; não deve ser iniciado no boot. */
	DISABLED,

	/** Plugin carregado e com dependências resolvidas, porém ainda não iniciado. */
	RESOLVED,

	/** Plugin iniciado e em execução. Único estado considerado "ativo" por {@link #isStarted()}. */
	STARTED,

	/** Plugin previamente iniciado que foi parado de forma graciosa. */
	STOPPED,

	/** Plugin que falhou durante carregamento, inicialização ou execução. */
	FAILED,

	/** Plugin em processo de descarregamento (entre a parada e a liberação final). */
	UNLOADING,

	/** Plugin já descarregado do runtime, mas ainda presente no repositório lógico. */
	UNLOADED,

	/** Plugin não carregado pelo gerenciador (por exemplo, JAR ainda não processado). */
	NOT_LOADED,

	/** Plugin removido/desinstalado do host. */
	DELETED,

	/** Estado desconhecido ou não reconhecido, usado como fallback seguro. */
	UNKNOWN;

	/**
	 * Converte um texto de estado (como os nomes usados pelo PF4J ou por
	 * propriedades persistidas) em um {@link PluginState}.
	 *
	 * <p>A conversão ignora espaços nas extremidades e não diferencia
	 * maiúsculas de minúsculas, usando {@link java.util.Locale#ROOT} para evitar
	 * dependência do idioma corrente. É um método utilitário sem efeitos
	 * colaterais e seguro para chamadas concorrentes.</p>
	 *
	 * @param value texto contendo o nome do estado; pode ser {@code null}, vazio
	 *              ou conter apenas espaços.
	 * @return o estado correspondente ao nome informado, ou {@link #UNKNOWN}
	 *         quando o valor for nulo, em branco ou desconhecido.
	 */
	public static PluginState from(String value) {
		if (value == null || value.isBlank()) {
			return UNKNOWN;
		}
		String normalized = value.trim().toUpperCase(Locale.ROOT);
		for (PluginState state : values()) {
			if (state.name().equals(normalized)) {
				return state;
			}
		}
		return UNKNOWN;
	}

	/**
	 * Verifica se este estado representa um plugin em execução.
	 *
	 * @return {@code true} somente quando este estado é {@link #STARTED};
	 *         {@code false} para todos os demais.
	 */
	public boolean isStarted() {
		return this == STARTED;
	}
}
