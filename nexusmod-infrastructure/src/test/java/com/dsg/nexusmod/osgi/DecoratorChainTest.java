package com.dsg.nexusmod.osgi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.updates.DownloadProgress;
import com.dsg.nexusmod.updates.LoggingPluginUpdateService;
import com.dsg.nexusmod.updates.PluginUpdateService;
import com.dsg.nexusmod.updates.PluginUpdateStatus;
import com.dsg.nexusmod.updates.RetryingPluginUpdateService;

class DecoratorChainTest {

	@Test
	void installServiceRepeteFalhasTransitorias() {
		AtomicInteger calls = new AtomicInteger();
		PluginInstallService real = new StubInstallService() {
			@Override
			public PluginInstallResult install(Path jarPath, PluginInstallOptions options) {
				if (calls.incrementAndGet() < 3) {
					throw new IllegalStateException("falha transitória");
				}
				return PluginInstallResult.success("demo", "1.0.0", "STARTED", Path.of("x.jar"));
			}
		};
		PluginInstallService service = DecoratorChain.wrap(real);
		assertInstanceOf(RetryingPluginInstallService.class, service);
		PluginInstallResult result = service.install(Path.of("x.jar"));
		assertEquals(true, result.success());
		assertEquals(3, calls.get());
	}

	@Test
	void installServicePropagaQuandoEsgotaTentativas() {
		AtomicInteger calls = new AtomicInteger();
		PluginInstallService real = new StubInstallService() {
			@Override
			public PluginUninstallResult uninstall(String pluginId) {
				calls.incrementAndGet();
				throw new IllegalStateException("sempre falha");
			}
		};
		RetryingPluginInstallService service = new RetryingPluginInstallService(real, 2, 0);
		assertThrows(IllegalStateException.class, () -> service.uninstall("demo"));
		assertEquals(2, calls.get());
	}

	@Test
	void loggingDecoratorDelegaSemAlterarResultado() {
		PluginInstallResult expected = PluginInstallResult.success("demo", "1.0.0", "STARTED", Path.of("x.jar"));
		LoggingPluginInstallService service = new LoggingPluginInstallService(new StubInstallService() {
			@Override
			public PluginInstallResult install(Path jarPath, PluginInstallOptions options) {
				return expected;
			}
		});
		assertSame(expected, service.install(Path.of("x.jar")));
	}

	@Test
	void updateServiceRepeteFalhaSincronaECadeiaTemOrdemEstavel() {
		AtomicInteger calls = new AtomicInteger();
		PluginUpdateService real = new StubUpdateService() {
			@Override
			public CompletableFuture<Void> checkForUpdates(boolean manual) {
				if (calls.incrementAndGet() < 2) {
					throw new IllegalStateException("transitória");
				}
				return CompletableFuture.completedFuture(null);
			}
		};
		PluginUpdateService service = DecoratorChain.wrap(real);
		assertInstanceOf(RetryingPluginUpdateService.class, service);
		service.checkForUpdates(true).join();
		assertEquals(2, calls.get());

		PluginUpdateService logging = new LoggingPluginUpdateService(real);
		assertInstanceOf(LoggingPluginUpdateService.class, logging);
	}

	private static class StubInstallService implements PluginInstallService {
		@Override
		public PluginInspection inspect(Path jarPath) {
			return null;
		}

		@Override
		public PluginInstallResult install(Path jarPath, PluginInstallOptions options) {
			return null;
		}

		@Override
		public PluginUninstallResult uninstall(String pluginId) {
			return null;
		}
	}

	private static class StubUpdateService implements PluginUpdateService {
		@Override
		public String defaultCatalogUrl() {
			return "";
		}

		@Override
		public String getCatalogUrl() {
			return "";
		}

		@Override
		public void setCatalogUrl(String url) {
		}

		@Override
		public void start() {
		}

		@Override
		public CompletableFuture<Void> checkForUpdates(boolean manual) {
			return CompletableFuture.completedFuture(null);
		}

		@Override
		public PluginUpdateStatus statusOf(String pluginId) {
			return null;
		}

		@Override
		public Map<String, PluginUpdateStatus> statuses() {
			return Map.of();
		}

		@Override
		public void addListener(Consumer<PluginUpdateStatus> listener) {
		}

		@Override
		public void removeListener(Consumer<PluginUpdateStatus> listener) {
		}

		@Override
		public CompletableFuture<Void> update(String pluginId, Consumer<DownloadProgress> progress) {
			return CompletableFuture.completedFuture(null);
		}

		@Override
		public CompletableFuture<Void> install(String pluginId, Consumer<DownloadProgress> progress) {
			return CompletableFuture.completedFuture(null);
		}

		@Override
		public CompletableFuture<Void> rollback(String pluginId, String targetVersion) {
			return CompletableFuture.completedFuture(null);
		}

		@Override
		public List<String> rollbackVersions(String pluginId) {
			return List.of();
		}

		@Override
		public void close() {
		}
	}
}
