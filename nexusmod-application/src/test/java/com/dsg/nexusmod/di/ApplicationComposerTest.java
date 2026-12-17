package com.dsg.nexusmod.di;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.osgi.PluginServices;
import com.dsg.nexusmod.telemetry.TelemetryPort;
import com.dsg.nexusmod.ui.lifecycle.OnDispose;
import com.dsg.nexusmod.ui.lifecycle.OnInit;

/**
 * Testes de {@link ApplicationComposer}.
 *
 * <p>Valida a resolução de serviços por construtor e por campo ({@link Inject}), a
 * provisão de dependências via {@link Provides} e {@link Service}, além do
 * gerenciamento do ciclo de vida de extensões com {@link OnInit} e {@link OnDispose}.</p>
 */
class ApplicationComposerTest {

	/**
	 * Verifica que o compositor instancia classes anotadas com {@link Service},
	 * injeta dependências por construtor ({@link Inject}) e as obtém de provedores
	 * anotados com {@link Provides}.
	 *
	 * <p>Cenário: registra o {@link Provider} e os serviços {@link ConsumerService} e
	 * {@link Greeter}, depois solicita {@code Greeter}. Resultado esperado: a
	 * dependência é injetada e {@code greet()} retorna {@code "ok"}.</p>
	 */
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

	/**
	 * Verifica que {@code configureExtension} injeta {@link PluginServices} via campo
	 * anotado com {@link Inject} e chama o método {@link OnInit}, e que
	 * {@code disposeExtension} chama o método {@link OnDispose}.
	 *
	 * <p>Cenário: cria um proxy dinâmico de {@link PluginServices}, configura a
	 * extensão e depois a descarta. Resultado esperado: o campo recebe exatamente o
	 * proxy, {@code init} é executado uma vez e {@code dispose} é executado uma vez.</p>
	 */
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

	/**
	 * Verifica que {@code disposeExtension} é idempotente.
	 *
	 * <p>Cenário: configura a extensão e chama {@code disposeExtension} duas vezes.
	 * Resultado esperado: o método {@link OnDispose} é executado apenas uma vez.</p>
	 */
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

	/**
	 * Verifica que o compositor reconhece a porta de telemetria exposta por
	 * {@link PluginServices#telemetry()} ao injetar extensões.
	 */
	@Test
	void injetaTelemetriaAPartirDePluginServices() {
		ApplicationComposer composer = new ApplicationComposer();
		TelemetryPort port = TelemetryPort.noop();
		PluginServices services = (PluginServices) java.lang.reflect.Proxy.newProxyInstance(
				getClass().getClassLoader(), new Class<?>[] { PluginServices.class },
				(p, m, a) -> "telemetry".equals(m.getName()) ? port : null);
		TelemetryExtension extension = new TelemetryExtension();
		composer.configureExtension(extension, services);
		assertSame(port, extension.port);
	}

	/**
	 * Extensão auxiliar que recebe a porta de telemetria injetada.
	 */
	static class TelemetryExtension {
		@Inject
		TelemetryPort port;
	}

	/**
	 * Dependência auxiliar usada para comprovar a injeção de dependências.
	 */
	static class Dependency {
	}

	/**
	 * Provedor auxiliar que expõe uma instância de {@link Dependency} por meio de um
	 * método anotado com {@link Provides}.
	 */
	static class Provider {
		/**
		 * Cria uma nova dependência para ser fornecida ao compositor.
		 *
		 * @return nova instância de {@link Dependency}
		 */
		@Provides
		Dependency dependency() {
			return new Dependency();
		}
	}

	/**
	 * Serviço auxiliar anotado com {@link Service}, sem dependências, usado para
	 * validar o registro de serviços.
	 */
	@Service
	static class ConsumerService {
	}

	/**
	 * Serviço auxiliar que recebe {@link Dependency} pelo construtor anotado com
	 * {@link Inject} e confirma a injeção por meio de {@link #greet()}.
	 */
	@Service
	static class Greeter {
		/**
		 * Dependência injetada pelo compositor.
		 */
		final Dependency dependency;

		/**
		 * Cria o serviço com a dependência injetada.
		 *
		 * @param dependency dependência resolvida pelo compositor
		 */
		@Inject
		Greeter(Dependency dependency) {
			this.dependency = dependency;
		}

		/**
		 * Retorna {@code "ok"} quando a dependência foi injetada ou {@code "fail"} caso
		 * contrário.
		 *
		 * @return indicador textual do sucesso da injeção
		 */
		String greet() {
			return dependency == null ? "fail" : "ok";
		}
	}

	/**
	 * Extensão auxiliar que acumula as chamadas de ciclo de vida e recebe
	 * {@link PluginServices} por injeção de campo.
	 */
	static class Extension {
		/**
		 * Serviços de plugin injetados pelo compositor.
		 */
		@Inject
		PluginServices services;

		/**
		 * Quantidade de execuções do método de inicialização.
		 */
		int inits;

		/**
		 * Quantidade de execuções do método de descarte.
		 */
		int disposes;

		/**
		 * Incrementa o contador de inicializações quando invocado pelo compositor.
		 */
		@OnInit
		void init() {
			inits++;
		}

		/**
		 * Incrementa o contador de descartes quando invocado pelo compositor.
		 */
		@OnDispose
		void dispose() {
			disposes++;
		}
	}
}
