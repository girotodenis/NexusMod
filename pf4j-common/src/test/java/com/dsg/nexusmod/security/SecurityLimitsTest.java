package com.dsg.nexusmod.security;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.ui.SettingsContributor;
import com.dsg.nexusmod.ui.SettingsService;

class SecurityLimitsTest {

	private static final class MapSettings implements SettingsService {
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

	@Test
	void usaPadroesQuandoNadaConfigurado() {
		SecurityLimits limits = SecurityLimits.defaults();
		assertEquals(SecurityLimits.DEFAULT_MAX_FILE_BYTES, limits.maxFileBytes());
		assertEquals(SecurityLimits.DEFAULT_MAX_READ_CHARS, limits.maxReadChars());
		assertEquals(SecurityLimits.DEFAULT_MAX_TOOL_ROUNDS, limits.maxToolRounds());
		assertEquals(SecurityLimits.DEFAULT_MAX_AUDIT_ENTRIES, limits.maxAuditEntries());
		assertEquals(Duration.ofMillis(SecurityLimits.DEFAULT_APPROVAL_TIMEOUT_MILLIS), limits.approvalTimeout());
		assertEquals(Duration.ofSeconds(SecurityLimits.DEFAULT_BUILD_TIMEOUT_SECONDS), limits.buildTimeout());
		assertEquals(50L * 1024 * 1024, limits.maxJarBytes());
	}

	@Test
	void carregaELimitaValoresConfigurados() {
		MapSettings settings = new MapSettings();
		settings.set(SecurityLimits.NAMESPACE, SecurityLimits.KEY_MAX_FILE_BYTES, "1234");
		settings.set(SecurityLimits.NAMESPACE, SecurityLimits.KEY_MAX_READ_CHARS, "10");
		settings.set(SecurityLimits.NAMESPACE, SecurityLimits.KEY_MAX_TOOL_ROUNDS, "999");
		settings.set(SecurityLimits.NAMESPACE, SecurityLimits.KEY_MAX_AUDIT_ENTRIES, "0");
		settings.set(SecurityLimits.NAMESPACE, SecurityLimits.KEY_APPROVAL_TIMEOUT_MILLIS, "250");
		settings.set(SecurityLimits.NAMESPACE, SecurityLimits.KEY_MAX_OUTPUT_CHARS, "abc");

		SecurityLimits limits = SecurityLimits.load(settings);

		assertEquals(1234L, limits.maxFileBytes());
		assertEquals(10, limits.maxReadChars());
		assertEquals(64, limits.maxToolRounds());
		assertEquals(1, limits.maxAuditEntries());
		assertEquals(Duration.ofMillis(250), limits.approvalTimeout());
		assertEquals(SecurityLimits.DEFAULT_MAX_OUTPUT_CHARS, limits.maxOutputChars());
	}

	@Test
	void builderPermiteAjustesEToBuilderPreservaValores() {
		SecurityLimits custom = SecurityLimits.defaults().toBuilder()
				.maxFileBytes(10)
				.maxReadChars(20)
				.buildTimeout(Duration.ofSeconds(5))
				.approvalTimeout(Duration.ofMillis(100))
				.maxToolOutputChars(500)
				.build();
		SecurityLimits copy = custom.toBuilder().maxToolRounds(3).build();
		assertEquals(10L, copy.maxFileBytes());
		assertEquals(20, copy.maxReadChars());
		assertEquals(Duration.ofSeconds(5), copy.buildTimeout());
		assertEquals(Duration.ofMillis(100), copy.approvalTimeout());
		assertEquals(500, copy.maxToolOutputChars());
		assertEquals(3, copy.maxToolRounds());
	}
}
