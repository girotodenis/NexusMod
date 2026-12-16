package com.dsg.nexusmod.di;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.osgi.PluginServices;
import com.dsg.nexusmod.ui.lifecycle.OnDispose;
import com.dsg.nexusmod.ui.lifecycle.OnInit;

class ApplicationComposerTest {

	@Test
	void resolveServicosPorConstructorECampoInjetado() {
		ApplicationComposer composer = new ApplicationComposer();
		composer.registerProviders(new Provider());
		composer.registerService(ConsumerService.class);
		composer.registerService(Greeter.class);

		Greeter greeter = composer.get(Greeter.class);
		assertNotNull(greeter.dependency);
		assertEquals("ok", greeter.greet());
	}

	@Test
	void injetaPluginServicesEExecutaLifecycleDeExtensao() {
		ApplicationComposer composer = new ApplicationComposer();
		Extension extension = new Extension();
		PluginServices services = (PluginServices) java.lang.reflect.Proxy.newProxyInstance(
				getClass().getClassLoader(), new Class<?>[] { PluginServices.class }, (p, m, a) -> null);
		composer.configureExtension(extension, services);
		assertSame(services, extension.services);
		assertEquals(1, extension.inits);
		composer.disposeExtension(extension);
		assertEquals(1, extension.disposes);
	}

	@Test
	void disposeExtensionEhIdempotente() {
		ApplicationComposer composer = new ApplicationComposer();
		Extension extension = new Extension();
		PluginServices services = (PluginServices) java.lang.reflect.Proxy.newProxyInstance(
				getClass().getClassLoader(), new Class<?>[] { PluginServices.class }, (p, m, a) -> null);
		composer.configureExtension(extension, services);
		composer.disposeExtension(extension);
		composer.disposeExtension(extension);
		assertEquals(1, extension.disposes);
	}

	static class Dependency {
	}

	static class Provider {
		@Provides
		Dependency dependency() {
			return new Dependency();
		}
	}

	@Service
	static class ConsumerService {
	}

	@Service
	static class Greeter {
		final Dependency dependency;

		@Inject
		Greeter(Dependency dependency) {
			this.dependency = dependency;
		}

		String greet() {
			return dependency == null ? "fail" : "ok";
		}
	}

	static class Extension {
		@Inject
		PluginServices services;
		int inits;
		int disposes;

		@OnInit
		void init() {
			inits++;
		}

		@OnDispose
		void dispose() {
			disposes++;
		}
	}
}
