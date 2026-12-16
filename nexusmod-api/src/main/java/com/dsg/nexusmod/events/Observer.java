package com.dsg.nexusmod.events;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marca um método de extensão como observador de um tipo de evento. O método
 * deve ter exatamente um parâmetro (o evento) e não ser estático.
 *
 * <p>O tipo do parâmetro determina o evento assinado no {@link EventBus}; o
 * host assina o evento automaticamente ao carregar a extensão
 * ({@link ObserverExtension}) e cancela a assinatura no unload do plugin.
 * Métodos que violarem a regra de assinatura (quantidade de parâmetros,
 * método estático etc.) são ignorados ou rejeitados pelo registrador.</p>
 *
 * @see ObserverExtension
 * @see EventBus
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface Observer {

	/**
	 * Define se a entrega do evento ocorre de forma assíncrona.
	 *
	 * <p>Quando {@code true}, o host entrega o evento em uma thread virtual,
	 * evitando bloquear o emissor em operações de I/O ou processamento pesado;
	 * nesse caso, callbacks que tocam UI devem agendar o trabalho na EDT.
	 * Quando {@code false} (padrão), a entrega ocorre de forma síncrona na
	 * thread que publicar o evento.</p>
	 *
	 * @return {@code true} para entrega assíncrona em thread virtual;
	 *         {@code false} para entrega síncrona
	 */
	boolean async() default false;
}
