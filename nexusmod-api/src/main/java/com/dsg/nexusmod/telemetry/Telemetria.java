package com.dsg.nexusmod.telemetry;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Instrumenta um método com métricas de tempo e contagem via
 * {@link TelemetriaAspecto}.
 *
 * <p>O método anotado deve pertencer a uma implementação exposta por uma
 * interface por meio de {@link TelemetryPort#envolver(Class, Object)}. A
 * operação gera o timer {@code <recurso>.operacao} e os contadores
 * {@code <recurso>.operacoes} (tags {@code operation} e
 * {@code result=success|failure}).</p>
 *
 * @see Auditoria
 * @see AuditoriaInput
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface Telemetria {

	/**
	 * Nome lógico do recurso instrumentado (ex.: {@code investimento}).
	 *
	 * @return recurso da métrica
	 */
	String value();

	/**
	 * Operação medida; quando vazio, usa o nome do método.
	 *
	 * @return operação da métrica
	 */
	String operacao() default "";
}
