package com.dsg.nexusmod.events;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marca um método de extensão como observador de um tipo de evento. O método
 * deve ter exatamente um parâmetro (o evento) e não ser estático.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface Observer {

	/**
	 * Quando {@code true}, a entrega acontece em uma thread virtual.
	 */
	boolean async() default false;
}
