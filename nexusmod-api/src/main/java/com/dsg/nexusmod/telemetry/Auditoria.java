package com.dsg.nexusmod.telemetry;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Registra automaticamente um evento de auditoria para a execução de um método
 * instrumentado por {@link TelemetriaAspecto}.
 *
 * <p>Em caso de sucesso usa {@link #desfecho()} e {@link #gravidade()}; quando o
 * método lança exceção usa {@link #desfechoFalha()} e
 * {@link #gravidadeFalha()}. Parâmetros anotados com {@link AuditoriaInput} e o
 * valor de retorno do método entram nos metadados do registro.</p>
 *
 * @see Telemetria
 * @see AuditoriaInput
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface Auditoria {

	/**
	 * Ação auditada (ex.: {@code salvarInvestimento}).
	 *
	 * @return ação do registro
	 */
	String value();

	/**
	 * Categoria do registro; quando vazia usa a categoria padrão informada no
	 * aspecto (ou {@value TelemetriaAspecto#CATEGORIA_PADRAO}).
	 *
	 * @return categoria de auditoria
	 */
	String categoria() default "";

	/**
	 * Tipo do alvo; quando vazio usa o recurso de {@link Telemetria} presente no
	 * mesmo método.
	 *
	 * @return tipo do alvo
	 */
	String alvoTipo() default "";

	/**
	 * Mensagem descritiva; quando vazia é derivada da ação e do desfecho.
	 *
	 * @return mensagem do registro
	 */
	String mensagem() default "";

	/**
	 * Desfecho usado quando o método conclui normalmente.
	 *
	 * @return desfecho de sucesso
	 */
	Outcome desfecho() default Outcome.SUCCESS;

	/**
	 * Severidade usada quando o método conclui normalmente.
	 *
	 * @return severidade de sucesso
	 */
	Severity gravidade() default Severity.INFO;

	/**
	 * Desfecho usado quando o método lança exceção.
	 *
	 * @return desfecho de falha
	 */
	Outcome desfechoFalha() default Outcome.FAILURE;

	/**
	 * Severidade usada quando o método lança exceção.
	 *
	 * @return severidade de falha
	 */
	Severity gravidadeFalha() default Severity.ERROR;
}
