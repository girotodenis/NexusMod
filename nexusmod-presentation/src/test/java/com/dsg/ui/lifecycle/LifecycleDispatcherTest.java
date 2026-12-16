package com.dsg.ui.lifecycle;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.controller.UiHost;

/**
 * Testes de unidade do {@link LifecycleDispatcher}.
 * <p>
 * Valida a execução dos hooks anotados ({@code OnInit}, {@code OnChange},
 * {@code OnHide} e {@code OnDispose}) e as regras de idempotência de
 * {@code hide} e {@code dispose}.
 */
class LifecycleDispatcherTest {


	/**
	 * Verifica que o dispatcher invoca todos os hooks anotados.
	 * <p>
	 * Cenário: controller de teste com anotações de ciclo de vida. Ação: chama
	 * {@code init}, {@code change}, {@code hide} e {@code dispose}. Resultado
	 * esperado: cada hook é executado exatamente uma vez.
	 */
	@Test
	void annotacoesExecutamHooks() {
		LifecycleDispatcher dispatcher = new LifecycleDispatcher();
		AnnotatedController controller = new AnnotatedController();

		dispatcher.init(controller, null);
		dispatcher.change(controller, null);
		dispatcher.hide(controller, null);
		dispatcher.dispose(controller, null);

		assertEquals(1, controller.init);
		assertEquals(1, controller.change);
		assertEquals(1, controller.hide);
		assertEquals(1, controller.dispose);
	}

	/**
	 * Verifica a idempotência de {@code hide} e {@code dispose}.
	 * <p>
	 * Cenário: controller já inicializado e alterado. Ação: chama {@code hide}
	 * duas vezes seguidas (segunda chamada é ignorada), depois {@code change} e
	 * {@code hide} novamente (agora deve executar de novo), e por fim
	 * {@code dispose} duas vezes. Resultado esperado: o segundo {@code hide}
	 * consecutivo não repete o hook, o hide após nova mudança executa uma segunda
	 * vez e {@code dispose} executa apenas uma vez.
	 */
	@Test
	void hooksDeHideEDisposeSaoIdempotentes() {
		LifecycleDispatcher dispatcher = new LifecycleDispatcher();
		AnnotatedController controller = new AnnotatedController();

		dispatcher.init(controller, null);
		dispatcher.change(controller, null);
		dispatcher.hide(controller, null);
		dispatcher.hide(controller, null);
		assertEquals(1, controller.hide);

		dispatcher.change(controller, null);
		dispatcher.hide(controller, null);
		assertEquals(2, controller.hide);

		dispatcher.dispose(controller, null);
		dispatcher.dispose(controller, null);
		assertEquals(1, controller.dispose);
	}

	/**
	 * Controller de teste com métodos anotados que contam cada invocação de hook.
	 */
	static class AnnotatedController {
		/** Contador de chamadas a {@code OnInit}. */
		int init;
		/** Contador de chamadas a {@code OnChange}. */
		int change;
		/** Contador de chamadas a {@code OnHide}. */
		int hide;
		/** Contador de chamadas a {@code OnDispose}. */
		int dispose;

		/**
		 * Hook de inicialização do controller.
		 * @param host host da interface associado ao controller
		 */
		@com.dsg.nexusmod.ui.lifecycle.OnInit
		void onInit(UiHost host) {
			init++;
		}

		/**
		 * Hook chamado quando o controller fica visível/muda de estado.
		 */
		@com.dsg.nexusmod.ui.lifecycle.OnChange
		void onChange() {
			change++;
		}

		/**
		 * Hook chamado ao ocultar o controller.
		 */
		@com.dsg.nexusmod.ui.lifecycle.OnHide
		void onHide() {
			hide++;
		}

		/**
		 * Hook chamado ao descartar o controller.
		 */
		@com.dsg.nexusmod.ui.lifecycle.OnDispose
		void onDispose() {
			dispose++;
		}
	}
}
