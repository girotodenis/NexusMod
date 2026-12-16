package com.dsg.ui.lifecycle;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.controller.UiHost;

class LifecycleDispatcherTest {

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

	static class AnnotatedController {
		int init;
		int change;
		int hide;
		int dispose;

		@com.dsg.nexusmod.ui.lifecycle.OnInit
		void onInit(UiHost host) {
			init++;
		}

		@com.dsg.nexusmod.ui.lifecycle.OnChange
		void onChange() {
			change++;
		}

		@com.dsg.nexusmod.ui.lifecycle.OnHide
		void onHide() {
			hide++;
		}

		@com.dsg.nexusmod.ui.lifecycle.OnDispose
		void onDispose() {
			dispose++;
		}
	}
}
