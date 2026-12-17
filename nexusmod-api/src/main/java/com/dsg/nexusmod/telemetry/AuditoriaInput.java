package com.dsg.nexusmod.telemetry;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marca um parâmetro de método cujo valor será incluído nos metadados de um
 * registro de {@link Auditoria}.
 *
 * <p>O valor é convertido para JSON pelo {@link TelemetriaAspecto} (tipos
 * simples, mapas, coleções e records são suportados). Quando {@link #value()}
 * é vazio, usa o nome do parâmetro ou {@code input} como chave.</p>
 *
 * @see Auditoria
 * @see TelemetriaAspecto
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.PARAMETER)
public @interface AuditoriaInput {

	/**
	 * Chave usada nos metadados; vazia deriva do nome do parâmetro.
	 *
	 * @return chave do metadado
	 */
	String value() default "";
}
