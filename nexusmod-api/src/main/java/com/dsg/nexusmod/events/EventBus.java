package com.dsg.nexusmod.events;

import java.util.function.Consumer;

/**
 * Barramento de eventos tipado, sem dependências de UI ou persistência.
 *
 * <p>É o mecanismo de publicação/assinatura usado por plugins e pela
 * apresentação para comunicações desacopladas. Um mesmo evento pode ter
 * múltiplos assinantes, e o tipo do evento é usado como filtro
 * ({@code Class<T>}). A implementação concreta do host
 * ({@code com.dsg.uibase.HostEventBus} na apresentação) decide a política de
 * entrega: normalmente as assinaturas são invocadas na thread do emissor, ou
 * de forma assíncrona quando o listener/host assim definirem.</p>
 *
 * <p>Assinantes devem guardar o {@link Subscription} retornado e cancelá-lo
 * quando não precisarem mais receber eventos (por exemplo, em
 * {@code @OnDispose} ou no unload do plugin) para evitar vazamentos de memória
 * e entregas a componentes já descartados.</p>
 *
 * @see Subscription
 * @see Observer
 */
public interface EventBus {

	/**
	 * Assina eventos de um tipo específico.
	 *
	 * @param <T>       tipo do evento observado
	 * @param eventType classe do evento; eventos publicados devem ser
	 *                  atribuíveis a este tipo
	 * @param listener  callback executado a cada evento publicado do tipo
	 * @return assinatura ativa; cancele com {@link Subscription#unsubscribe()}
	 *         ou {@link Subscription#close()} quando não for mais necessária
	 */
	<T> Subscription subscribe(Class<T> eventType, Consumer<T> listener);

	/**
	 * Publica um evento para todos os assinantes compatíveis.
	 *
	 * <p>A publicação é síncrona na thread do chamador para implementações
	 * simples; implementações podem delegar a entrega de acordo com o contrato
	 * do host. Erros em um assinante não devem, idealmente, impedir os demais,
	 * mas isso depende da implementação.</p>
	 *
	 * @param <T>   tipo do evento
	 * @param event instância do evento a publicar
	 */
	<T> void publish(T event);
}
