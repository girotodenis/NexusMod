package com.dsg.nexusmod.osgi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.events.CarteiraAlteradaEvent;
import com.dsg.nexusmod.events.LoadMenuRequested;
import com.dsg.nexusmod.events.Observer;
import com.dsg.nexusmod.events.OpenSettingsRequested;
import com.dsg.ui.HostEventBus;

class ObserverRegistrarTest {

	@Test
	void observerDeUmPluginRecebeEventoPublicadoPorOutroPlugin() {
		HostEventBus bus = new HostEventBus();
		ObserverRegistrar registrar = new ObserverRegistrar(bus);
		CaptureObserver observer = new CaptureObserver();
		registrar.register("plugin-teste", observer);

		bus.publish(new CarteiraAlteradaEvent(7L, "Carteira")); // publicado por plugin-renda

		assertEquals(1, observer.carteiras.get());
		assertEquals("Carteira", observer.ultimoNome.get());
	}

	@Test
	void validaAssinaturaIgnorandoMetodosInvalidos() {
		HostEventBus bus = new HostEventBus();
		ObserverRegistrar registrar = new ObserverRegistrar(bus);
		InvalidObserver observer = new InvalidObserver();
		registrar.register("plugin-x", observer);

		bus.publish(new OpenSettingsRequested());

		assertEquals(0, InvalidObserver.staticCalls.get());
		assertEquals(0, observer.twoParamCalls.get());
		assertEquals(1, observer.validCalls.get());
	}

	@Test
	void entregaAsyncOcorreEmThreadVirtual() throws Exception {
		HostEventBus bus = new HostEventBus();
		ObserverRegistrar registrar = new ObserverRegistrar(bus);
		CountDownLatch latch = new CountDownLatch(1);
		AtomicReference<Thread> deliveryThread = new AtomicReference<>();
		Object observer = new Object() {
			@Observer(async = true)
			void onSettings(OpenSettingsRequested event) {
				deliveryThread.set(Thread.currentThread());
				latch.countDown();
			}
		};
		registrar.register("plugin-async", observer);

		bus.publish(new OpenSettingsRequested());

		assertTrue(latch.await(2, TimeUnit.SECONDS), "observer async não foi executado no prazo");
		assertTrue(deliveryThread.get().isVirtual(), "entrega async deveria ocorrer em thread virtual");
		assertNotEquals(Thread.currentThread(), deliveryThread.get());
	}

	@Test
	void excecaoDeUmObserverNaoInterrompeOsDemais() {
		HostEventBus bus = new HostEventBus();
		ObserverRegistrar registrar = new ObserverRegistrar(bus);
		AtomicInteger recebidos = new AtomicInteger();
		Object falho = new Object() {
			@Observer
			void onLoad(LoadMenuRequested event) {
				throw new IllegalStateException("falha esperada");
			}
		};
		Object saudavel = new Object() {
			@Observer
			void onLoad(LoadMenuRequested event) {
				recebidos.incrementAndGet();
			}
		};
		registrar.register("plugin-a", falho);
		registrar.register("plugin-b", saudavel);

		bus.publish(new LoadMenuRequested());

		assertEquals(1, recebidos.get());
	}

	@Test
	void unregisterRemoveTodasAsAssinaturasDoPlugin() {
		HostEventBus bus = new HostEventBus();
		ObserverRegistrar registrar = new ObserverRegistrar(bus);
		CaptureObserver observer = new CaptureObserver();
		registrar.register("plugin-teste", observer);

		registrar.unregister("plugin-teste");
		bus.publish(new CarteiraAlteradaEvent(1L, "Depois"));
		bus.publish(new LoadMenuRequested());

		assertEquals(0, observer.carteiras.get());
		assertEquals(0, observer.loadMenus.get());
		assertEquals(0, registrar.subscriptionCount("plugin-teste"));
	}

	static class CaptureObserver {
		final AtomicInteger carteiras = new AtomicInteger();
		final AtomicInteger loadMenus = new AtomicInteger();
		final AtomicReference<String> ultimoNome = new AtomicReference<>();

		@Observer
		void onCarteira(CarteiraAlteradaEvent event) {
			carteiras.incrementAndGet();
			ultimoNome.set(event.nome());
		}

		@Observer
		void onLoadMenu(LoadMenuRequested event) {
			loadMenus.incrementAndGet();
		}
	}

	static class InvalidObserver {
		static final AtomicInteger staticCalls = new AtomicInteger();
		final AtomicInteger twoParamCalls = new AtomicInteger();
		final AtomicInteger validCalls = new AtomicInteger();

		@Observer
		static void estatico(OpenSettingsRequested event) {
			staticCalls.incrementAndGet();
		}

		@Observer
		void doisParametros(OpenSettingsRequested event, Object extra) {
			twoParamCalls.incrementAndGet();
		}

		@Observer
		void valido(OpenSettingsRequested event) {
			validCalls.incrementAndGet();
		}
	}
}
