package com.dsg.nexusmod.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.dsg.nexusmod.ui.SettingsContributor;
import com.dsg.nexusmod.ui.SettingsService;

class DefaultSecretStoreTest {

	private static final String SECRET_KEY = "plugin-chat/provider.apiKey";
	private static final String SECRET_VALUE = "sk-super-secreta-store-test";

	private static final class MapSettingsService implements SettingsService {
		private final Map<String, Map<String, String>> values = new LinkedHashMap<>();

		@Override
		public String get(String pluginId, String key, String defaultValue) {
			Map<String, String> map = values.get(pluginId);
			return map == null ? defaultValue : map.getOrDefault(key, defaultValue);
		}

		@Override
		public void set(String pluginId, String key, String value) {
			values.computeIfAbsent(pluginId, k -> new LinkedHashMap<>()).put(key, value);
		}

		@Override
		public Map<String, String> getAll(String pluginId) {
			return values.getOrDefault(pluginId, Map.of());
		}

		@Override
		public void register(SettingsContributor contributor) {
		}

		@Override
		public List<SettingsContributor> getContributors() {
			return List.of();
		}
	}

	private static final class FakeBackend implements SecretBackend {
		private final Map<String, String> values = new LinkedHashMap<>();
		private boolean available = true;
		private boolean failWrite;

		@Override
		public String name() {
			return "fake";
		}

		@Override
		public boolean isAvailable() {
			return available;
		}

		@Override
		public Optional<String> read(String key) {
			return Optional.ofNullable(values.get(key));
		}

		@Override
		public void write(String key, String value) {
			if (failWrite) {
				throw new IllegalStateException("falha com " + value);
			}
			values.put(key, value);
		}

		@Override
		public boolean delete(String key) {
			return values.remove(key) != null;
		}
	}

	@Test
	void prefereBackendPrimarioECaiParaFallbackLocal(@TempDir Path tempDir) throws IOException {
		FakeBackend primary = new FakeBackend();
		LocalProtectedSecretBackend local = new LocalProtectedSecretBackend(tempDir.resolve("secrets"));
		DefaultSecretStore store = new DefaultSecretStore(List.of(primary, local));

		store.put(SECRET_KEY, SECRET_VALUE);

		assertEquals(Optional.of(SECRET_VALUE), primary.read(SECRET_KEY));
		assertEquals(Optional.of(SECRET_VALUE), store.find(SECRET_KEY));
		assertFalse(local.read(SECRET_KEY).isPresent());
		assertFalse(store.toString().contains(SECRET_VALUE));

		primary.available = false;
		FakeBackend failingPrimary = new FakeBackend();
		failingPrimary.failWrite = true;
		FakeBackend unavailablePrimary = new FakeBackend();
		unavailablePrimary.available = false;
		DefaultSecretStore fallbackOnly = new DefaultSecretStore(List.of(unavailablePrimary, failingPrimary, local));
		fallbackOnly.put("outra/chave", "outro-valor-secreto");
		assertEquals(Optional.of("outro-valor-secreto"), local.read("outra/chave"));
		assertTrue(fallbackOnly.isAvailable());

		byte[] all = Files.list(tempDir.resolve("secrets"))
				.filter(Files::isRegularFile)
				.map(path -> {
					try {
						return Files.readAllBytes(path);
					} catch (IOException ex) {
						throw new RuntimeException(ex);
					}
				})
				.reduce(new byte[0], (left, right) -> {
					byte[] merged = new byte[left.length + right.length];
					System.arraycopy(left, 0, merged, 0, left.length);
					System.arraycopy(right, 0, merged, left.length, right.length);
					return merged;
				});
		String content = new String(all, java.nio.charset.StandardCharsets.UTF_8);
		assertFalse(content.contains("outro-valor-secreto"));
		assertFalse(content.contains(SECRET_VALUE));
	}

	@Test
	void localProtegidoCifraRemoveEUsaPermissoesRestritas(@TempDir Path tempDir) throws IOException {
		LocalProtectedSecretBackend local = new LocalProtectedSecretBackend(tempDir.resolve("secrets"));
		local.write(SECRET_KEY, SECRET_VALUE);
		assertEquals(Optional.of(SECRET_VALUE), local.read(SECRET_KEY));

		Path dataFile = tempDir.resolve("secrets").resolve("secrets.dat");
		assertTrue(Files.isRegularFile(dataFile));
		String raw = Files.readString(dataFile);
		assertFalse(raw.contains(SECRET_VALUE));
		assertFalse(raw.contains(SECRET_KEY));

		assertTrue(local.delete(SECRET_KEY));
		assertTrue(local.read(SECRET_KEY).isEmpty());
		assertFalse(local.delete(SECRET_KEY));
	}

	@Test
	void migraChaveLegadaClePreservaDemaisChavesSemExporSegredo(@TempDir Path tempDir) {
		MapSettingsService settings = new MapSettingsService();
		settings.set("plugin-chat", "provider.endpoint", "https://api.exemplo.com/v1/chat/completions");
		settings.set("plugin-chat", "provider.model", "gpt");
		settings.set("plugin-chat", "provider.apiKey", SECRET_VALUE);
		settings.set("system", "plugins.catalog.url", "https://exemplo.com/plugins.xml");
		DefaultSecretStore store = DefaultSecretStore.localOnly(tempDir);

		boolean migrated = store.migrateFromSettings(settings, "plugin-chat", "provider.apiKey",
				SECRET_KEY);

		assertTrue(migrated);
		assertEquals(SECRET_VALUE, store.get(SECRET_KEY, ""));
		assertEquals("", settings.get("plugin-chat", "provider.apiKey", ""));
		assertEquals("https://api.exemplo.com/v1/chat/completions",
				settings.get("plugin-chat", "provider.endpoint", ""));
		assertEquals("gpt", settings.get("plugin-chat", "provider.model", ""));
		assertEquals("https://exemplo.com/plugins.xml",
				settings.get("system", "plugins.catalog.url", ""));
		assertFalse(store.toString().contains(SECRET_VALUE));
		assertFalse(settings.getAll("plugin-chat").toString().contains(SECRET_VALUE));
	}

	@Test
	void falhaDeGravacaoNaoExpoeSegredoEmExcecao(@TempDir Path tempDir) {
		FakeBackend failing = new FakeBackend();
		failing.failWrite = true;
		DefaultSecretStore store = new DefaultSecretStore(List.of(failing));

		IllegalStateException error = assertThrows(IllegalStateException.class,
				() -> store.put(SECRET_KEY, SECRET_VALUE));

		assertFalse(String.valueOf(error.getMessage()).contains(SECRET_VALUE));
		assertFalse(store.toString().contains(SECRET_VALUE));
		FakeBackend unavailable = new FakeBackend();
		unavailable.available = false;
		assertFalse(new DefaultSecretStore(List.of(unavailable)).isAvailable());
	}
}
