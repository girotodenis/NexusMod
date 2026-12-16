package com.dsg.nexusmod.osgi;

/**
 * Exceção de domínio para falhas de persistência, sem expor SQLException aos
 * plugins.
 */
public class DataAccessException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	public DataAccessException(String message) {
		super(message);
	}

	public DataAccessException(String message, Throwable cause) {
		super(message, cause);
	}
}
