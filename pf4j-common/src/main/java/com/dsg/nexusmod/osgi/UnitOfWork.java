package com.dsg.nexusmod.osgi;

/**
 * Unidade de trabalho transacional sem exposição de {@code java.sql.*}.
 */
public interface UnitOfWork {

	void begin();

	void commit();

	void rollback();
}
