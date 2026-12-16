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

/**
 * Testes do {@link ObserverRegistrar}, responsável por registrar métodos anotados com
 * {@link Observer} de extensões de plugins no {@link HostEventBus} do host.
 *
 * <p>Valida a entrega de eventos entre plugins, o descarte de assinaturas inválidas, a execução
 * assíncrona em thread virtual, o isolamento de exceções entre observers e a remoção completa das
 * assinaturas no {@code unregister}.</p>
 */
class ObserverRegistrarTest {

	/**
	 * Cenário: um observer de extensão é registrado para o plugin {@code plugin-teste}.<br>
	 * Ação: publica um {@link CarteiraAlteradaEvent} no barramento do host, simulando um evento
	 * originado por outro plugin.<br>
	 * Resultado esperado: o observer recebe o evento uma vez com o nome {@code Carteira}, provando
	 * que a entrega independe do plugin de origem.
	 */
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

	/**
	 * Cenário: uma classe contém métodos anotados com {@link Observer}, sendo dois inválidos
	 * (estático e com dois parâmetros) e um válido (instância com um parâmetro).<br>
	 * Ação: registra o objeto e publica {@link OpenSettingsRequested}.<br>
	 * Resultado esperado: apenas o método válido é invocado; os métodos inválidos são ignorados.
	 */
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

	/**
	 * Cenário: um observer anotado com {@code @Observer(async = true)} é registrado.<br>
	 * Ação: publica {@link OpenSettingsRequested} e aguarda o {@link CountDownLatch} sinalizado
	 * pelo observer.<br>
	 * Resultado esperado: a entrega ocorre dentro do prazo, em uma thread virtual distinta da thread
	 * atual.
	 *
	 * @throws Exception se ocorrer falha ao aguardar o latch
	 */
	@Test
	void entregaAsyncOcorreEmThreadVirtual() throws Exception {
		HostEventBus bus = new HostEventBus();
		ObserverRegistrar registrar = new ObserverRegistrar(bus);
		CountDownLatch latch = new CountDownLatch(1);
		AtomicReference<Thread> deliveryThread = new AtomicReference<>();
		Object observer = new Object() {
			/**
			 * Captura a thread de entrega e libera o latch de sincronização.
			 *
			 * @param event evento recebido
			 */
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

	/**
	 * Cenário: dois observers são registrados para o mesmo evento; o primeiro lança exceção e o
	 * segundo apenas contabiliza a chamada.<br>
	 * Ação: publica {@link LoadMenuRequested}.<br>
	 * Resultado esperado: a exceção do primeiro não impede a execução do segundo, que recebe o evento
	 * exatamente uma vez.
	 */
	@Test
	void excecaoDeUmObserverNaoInterrompeOsDemais() {
		HostEventBus bus = new HostEventBus();
		ObserverRegistrar registrar = new ObserverRegistrar(bus);
		AtomicInteger recebidos = new AtomicInteger();
		Object falho = new Object() {
			/**
			 * Simula uma falha esperada na entrega.
			 *
			 * @param event evento recebido
			 * @throws IllegalStateException sempre
			 */
			@Observer
			void onLoad(LoadMenuRequested event) {
				throw new IllegalStateException("falha esperada");
			}
		};
		Object saudavel = new Object() {
			/**
			 * Contabiliza o recebimento do evento.
			 *
			 * @param event evento recebido
			 */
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

	/**
	 * Cenário: um observer com duas assinaturas é registrado para um plugin.<br>
	 * Ação: chama {@code unregister} do plugin e publica eventos de carteira e de menu.<br>
	 * Resultado esperado: nenhuma assinatura remanescente recebe eventos e o contador de assinaturas
	 * do plugin no registrar volta a zero.
	 */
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

	/**
	 * Observer de captura que conta eventos recebidos e guarda o último nome informado em um
	 * {@link CarteiraAlteradaEvent}.
	 */
	static class CaptureObserver {
		/** Contador de eventos de carteira recebidos. */
		final AtomicInteger carteiras = new AtomicInteger();
		/** Contador de eventos de carga de menu recebidos. */
		final AtomicInteger loadMenus = new AtomicInteger();
		/** Último nome recebido em um evento de carteira. */
		final AtomicReference<String> ultimoNome = new AtomicReference<>();

		/**
		 * Incrementa o contador de carteiras e registra o nome recebido.
		 *
		 * @param event evento de alteração de carteira
		 */
		@Observer
		void onCarteira(CarteiraAlteradaEvent event) {
			carteiras.incrementAndGet();
			ultimoNome.set(event.nome());
		}

		/**
		 * Incrementa o contador de cargas de menu.
		 *
		 * @param event evento de carga de menu
		 */
		@Observer
		void onLoadMenu(LoadMenuRequested event) {
			loadMenus.incrementAndGet();
		}
	}

	/**
	 * Observer com assinaturas propositalmente inválidas (método estático e método com dois
	 * parâmetros) além de uma válida, usado para verificar a filtragem feita pelo registrar.
	 */
	static class InvalidObserver {
		/** Contador de chamadas ao método estático inválido. */
		static final AtomicInteger staticCalls = new AtomicInteger();
		/** Contador de chamadas ao método com dois parâmetros. */
		final AtomicInteger twoParamCalls = new AtomicInteger();
		/** Contador de chamadas ao método válido. */
		final AtomicInteger validCalls = new AtomicInteger();

		/**
		 * Assinatura estática que não deveria ser registrada.
		 *
		 * @param event evento recebido
		 */
		@Observer
		static void estatico(OpenSettingsRequested event) {
			staticCalls.incrementAndGet();
		}

		/**
		 * Assinatura com quantidade incorreta de parâmetros que não deveria ser registrada.
		 *
		 * @param event evento recebido
		 * @param extra parâmetro extra inválido
		 */
		@Observer
		void doisParametros(OpenSettingsRequested event, Object extra) {
			twoParamCalls.incrementAndGet();
		}

		/**
		 * Assinatura válida que deve receber o evento.
		 *
		 * @param event evento recebido
		 */
		@Observer
		void valido(OpenSettingsRequested event) {
			validCalls.incrementAndGet();
		}
	}
}
