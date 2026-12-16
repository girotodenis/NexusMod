package com.dsg.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.controller.AbstractEventListener;
import com.dsg.nexusmod.events.OpenSettingsRequested;

class EventBusTest {

	@Test
	void disparaEventoTipadoParaListenerRegistradoPorClasse() {
		EventBus bus = new EventBus();
		AtomicInteger received = new AtomicInteger();
		bus.registerEvent(OpenSettingsRequested.class, (AbstractEventListener<OpenSettingsRequested>) event -> received.incrementAndGet());

		bus.fireEvent(new OpenSettingsRequested());

		assertEquals(1, received.get());
	}

	@Test
	void removeEventInterrompeEntrega() {
		EventBus bus = new EventBus();
		AtomicInteger received = new AtomicInteger();
		bus.registerEvent("custom.event", event -> received.incrementAndGet());

		bus.fireEvent("custom.event", "payload");
		bus.removeEvent("custom.event");
		bus.fireEvent("custom.event", "payload");

		assertEquals(1, received.get());
	}
}
