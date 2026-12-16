package com.dsg.nexusmod.osgi;

import java.util.List;

/**
 * Unidade de trabalho transacional sem exposição de {@code java.sql.*}.
 */
public interface UnitOfWork {

	void begin();

	void commit();

	void rollback();

	/**
	 * Executa INSERT/UPDATE/DELETE.
	 */
	default int update(String sql, Object... params) {
		throw new UnsupportedOperationException("update não suportado");
	}

	/**
	 * Executa SELECT mapeando cada linha por um leitor puro.
	 */
	default <T> List<T> queryRows(String sql, RowMapper<T> mapper, Object... params) {
		throw new UnsupportedOperationException("query não suportado");
	}

	@FunctionalInterface
	interface RowMapper<T> {
		T map(RowReader row);
	}

	interface RowReader {
		String string(String column);

		Long longValue(String column);

		boolean isNull(String column);
	}
}
