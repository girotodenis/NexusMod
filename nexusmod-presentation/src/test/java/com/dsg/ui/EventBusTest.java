package com.dsg.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.events.OpenSettingsRequested;
import com.dsg.nexusmod.events.Subscription;

/**
 * Testes de unidade do {@link HostEventBus}.
 * <p>
 * Valida a entrega de eventos tipados para assinantes registrados por classe,
 * a interrupção da entrega após {@code close}/{@code unsubscribe} e a
 * resiliência do barramento quando um listener lança exceção.
 */
class EventBusTest {


	/**
	 * Verifica a entrega de evento tipado e o efeito de {@code close()}.
	 * <p>
	 * Cenário: assinatura registrada para {@link OpenSettingsRequested}. Ação:
	 * publica o evento, fecha a assinatura e publica novamente. Resultado
	 * esperado: o listener é chamado apenas uma vez, pois a assinatura fechada
	 * deixa de receber eventos.
	 */
	@Test
	void disparaEventoTipadoParaAssinaturaRegistradaPorClasse() {
		HostEventBus bus = new HostEventBus();
		AtomicInteger received = new AtomicInteger();
		Subscription subscription = bus.subscribe(OpenSettingsRequested.class, event -> received.incrementAndGet());

		bus.publish(new OpenSettingsRequested());
		subscription.close();
		bus.publish(new OpenSettingsRequested());

		assertEquals(1, received.get());
	}

	/**
	 * Verifica que {@code unsubscribe()} interrompe a entrega de eventos.
	 * <p>
	 * Cenário: assinatura ativa para {@link OpenSettingsRequested}. Ação: publica
	 * um evento, chama {@code unsubscribe()} e publica outro. Resultado esperado: o
	 * listener recebe apenas o primeiro evento.
	 */
	@Test
	void unsubscribeInterrompeEntrega() {
		HostEventBus bus = new HostEventBus();
		AtomicInteger received = new AtomicInteger();
		Subscription subscription = bus.subscribe(OpenSettingsRequested.class,
				event -> received.incrementAndGet());

		bus.publish(new OpenSettingsRequested());
		subscription.unsubscribe();
		bus.publish(new OpenSettingsRequested());

		assertEquals(1, received.get());
	}

	/**
	 * Verifica que uma exceção em um listener não impede os demais.
	 * <p>
	 * Cenário: dois assinantes para o mesmo evento; o primeiro lança
	 * {@link IllegalStateException} e o segundo incrementa um contador. Ação:
	 * publica o evento. Resultado esperado: o segundo listener ainda é executado
	 * uma vez, indicando que o barramento isola falhas.
	 */
	@Test
	void excecaoEmUmListenerNaoInterrompeOsDemais() {
		HostEventBus bus = new HostEventBus();
		AtomicInteger received = new AtomicInteger();
		bus.subscribe(OpenSettingsRequested.class, event -> {
			throw new IllegalStateException("falha esperada");
		});
		bus.subscribe(OpenSettingsRequested.class, event -> received.incrementAndGet());

		bus.publish(new OpenSettingsRequested());

		assertTrue(received.get() == 1);
	}
}
