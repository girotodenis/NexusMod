package com.dsg.nexusmod.osgi;

/**
 * Exceção de domínio para falhas de persistência, sem expor
 * {@link java.sql.SQLException} aos plugins.
 *
 * <p>Lançada pelos repositórios e pela {@link UnitOfWork} quando ocorre erro
 * de acesso a dados. Mantém a SPI livre de {@code java.sql}: a implementação
 * de infraestrutura captura exceções JDBC e as encapsula nesta exceção não
 * verificada.</p>
 *
 * @see AppSettingsRepository
 * @see PluginSettingsRepository
 * @see UnitOfWork
 */
public class DataAccessException extends RuntimeException {

	/** Versão de serialização da classe. */
	private static final long serialVersionUID = 1L;

	/**
	 * Cria a exceção com a mensagem informada.
	 *
	 * @param message descrição do erro
	 */
	public DataAccessException(String message) {
		super(message);
	}

	/**
	 * Cria a exceção com mensagem e causa original.
	 *
	 * @param message descrição do erro
	 * @param cause   exceção de baixo nível que originou o erro (por exemplo,
	 *                {@code SQLException})
	 */
	public DataAccessException(String message, Throwable cause) {
		super(message, cause);
	}
}
