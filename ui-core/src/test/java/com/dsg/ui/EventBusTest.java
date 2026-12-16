package com.dsg.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.controller.AbstractEventListener;
import com.dsg.nexusmod.events.OpenSettingsRequested;
import com.dsg.nexusmod.events.Subscription;

class EventBusTest {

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

	@Test
	void removeEventInterrompeEntregaLegada() {
		HostEventBus bus = new HostEventBus();
		AtomicInteger received = new AtomicInteger();
		bus.registerEvent("custom.event", (AbstractEventListener<Object>) event -> received.incrementAndGet());

		bus.fireEvent("custom.event", "payload");
		bus.removeEvent("custom.event");
		bus.fireEvent("custom.event", "payload");

		assertEquals(1, received.get());
	}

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
