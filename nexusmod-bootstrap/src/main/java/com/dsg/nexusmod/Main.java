package com.dsg.nexusmod;

/**
 * Ponto de entrada executável da aplicação NexusMod.
 *
 * <p>Esta classe é intencionalmente mínima: apenas instancia o composition root
 * {@link HostBootstrap} e delega a inicialização para
 * {@link HostBootstrap#start(String[])}. Toda a montagem de serviços, UI,
 * banco, plugins e atualização fica concentrada no bootstrap, mantendo este
 * entrypoint trivial e fácil de empacotar no JAR executável do módulo
 * {@code dist}.</p>
 */
public class Main {

	/**
	 * Inicia a aplicação a partir da linha de comando.
	 *
	 * @param args argumentos de linha de comando repassados ao
	 *             {@link HostBootstrap}; atualmente não são interpretados pelo
	 *             bootstrap.
	 * @see HostBootstrap#start(String[])
	 */
	public static void main(String[] args) {
		new HostBootstrap().start(args);
	}
}
