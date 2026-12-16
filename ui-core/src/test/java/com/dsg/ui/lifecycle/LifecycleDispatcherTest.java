package com.dsg.ui.lifecycle;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.controller.ControllerRoot;
import com.dsg.nexusmod.ui.OnChange;
import com.dsg.nexusmod.ui.OnDispose;
import com.dsg.nexusmod.ui.OnHide;
import com.dsg.nexusmod.ui.OnInit;

class LifecycleDispatcherTest {

	@Test
	void anotacoesTemPrecedenciaSobreInterfaces() {
		AnnotatedAndLegacyController controller = new AnnotatedAndLegacyController();

		LifecycleDispatcher.init(controller, null);
		LifecycleDispatcher.change(controller, null);
		LifecycleDispatcher.hide(controller, null);
		LifecycleDispatcher.dispose(controller, null);

		assertEquals(1, controller.annotatedInit);
		assertEquals(1, controller.annotatedChange);
		assertEquals(1, controller.annotatedHide);
		assertEquals(1, controller.annotatedDispose);
		assertEquals(0, controller.legacyInit);
		assertEquals(0, controller.legacyChange);
		assertEquals(0, controller.legacyHide);
		assertEquals(0, controller.legacyDispose);
	}

	@Test
	void interfacesLegadasContinuamSendoChamadasComoFallback() {
		LegacyController controller = new LegacyController();

		LifecycleDispatcher.init(controller, null);
		LifecycleDispatcher.change(controller, null);
		LifecycleDispatcher.hide(controller, null);
		LifecycleDispatcher.dispose(controller, null);

		assertEquals(1, controller.legacyInit);
		assertEquals(1, controller.legacyChange);
		assertEquals(1, controller.legacyHide);
		assertEquals(1, controller.legacyDispose);
	}


	@Test
	void hooksDeHideEDisposeSaoIdempotentes() {
		LegacyController controller = new LegacyController();

		LifecycleDispatcher.init(controller, null);
		LifecycleDispatcher.change(controller, null);
		LifecycleDispatcher.hide(controller, null);
		LifecycleDispatcher.hide(controller, null);
		assertEquals(1, controller.legacyHide);

		LifecycleDispatcher.change(controller, null);
		LifecycleDispatcher.hide(controller, null);
		assertEquals(2, controller.legacyHide);

		LifecycleDispatcher.dispose(controller, null);
		LifecycleDispatcher.dispose(controller, null);
		assertEquals(1, controller.legacyDispose);
	}

	static class AnnotatedAndLegacyController implements OnInit, OnChange, OnHide, OnDispose {
		int annotatedInit;
		int annotatedChange;
		int annotatedHide;
		int annotatedDispose;
		int legacyInit;
		int legacyChange;
		int legacyHide;
		int legacyDispose;

		@com.dsg.nexusmod.ui.lifecycle.OnInit
		void annotatedInitMethod() {
			annotatedInit++;
		}

		@com.dsg.nexusmod.ui.lifecycle.OnChange
		void annotatedChangeMethod(ControllerRoot root) {
			annotatedChange++;
		}

		@com.dsg.nexusmod.ui.lifecycle.OnHide
		void annotatedHideMethod() {
			annotatedHide++;
		}

		@com.dsg.nexusmod.ui.lifecycle.OnDispose
		void annotatedDisposeMethod() {
			annotatedDispose++;
		}

		@Override
		public void onInit(ControllerRoot contextApp) {
			legacyInit++;
		}

		@Override
		public void onChage(ControllerRoot contextApp) {
			legacyChange++;
		}

		@Override
		public void onHide() {
			legacyHide++;
		}

		@Override
		public void onDispose() {
			legacyDispose++;
		}
	}

	static class LegacyController implements OnInit, OnChange, OnHide, OnDispose {
		int legacyInit;
		int legacyChange;
		int legacyHide;
		int legacyDispose;

		@Override
		public void onInit(ControllerRoot contextApp) {
			legacyInit++;
		}

		@Override
		public void onChage(ControllerRoot contextApp) {
			legacyChange++;
		}

		@Override
		public void onHide() {
			legacyHide++;
		}

		@Override
		public void onDispose() {
			legacyDispose++;
		}
	}
}
