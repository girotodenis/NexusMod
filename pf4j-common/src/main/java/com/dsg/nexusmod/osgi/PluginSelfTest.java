package com.dsg.nexusmod.osgi;

import java.time.Duration;

import org.pf4j.ExtensionPoint;

/**
 * Extension point opcional para o plugin declarar verificações próprias,
 * executadas pelo {@link PluginTestService} com timeout e isolamento.
 */
public interface PluginSelfTest extends ExtensionPoint {

	/**
	 * Nome do self-test exibido no relatório.
	 */
	String name();

	/**
	 * Tempo limite padrão de execução do self-test.
	 */
	default Duration timeout() {
		return Duration.ofSeconds(10);
	}

	/**
	 * Executa o self-test. Exceções são convertidas em falha estruturada pelo
	 * harness.
	 */
	PluginSelfTestResult run(PluginSelfTestContext context);
}
