package com.dsg.nexusmod.security;

import java.time.Duration;
import java.util.Objects;

import com.dsg.nexusmod.ui.SettingsService;

/**
 * Limites configuráveis do fluxo de IA: tamanho de arquivo, resposta,
 * iterações, timeouts, truncamento e retenção de auditoria. Precedência:
 * system property &gt; {@link SettingsService} &gt; valor padrão.
 */
public final class SecurityLimits {

	public static final String NAMESPACE = "system";

	public static final String KEY_MAX_FILE_BYTES = "security.maxFileBytes";
	public static final String KEY_MAX_READ_CHARS = "security.maxReadChars";
	public static final String KEY_MAX_RESPONSE_BYTES = "security.maxResponseBytes";
	public static final String KEY_MAX_TOOL_ROUNDS = "security.maxToolRounds";
	public static final String KEY_BUILD_TIMEOUT_SECONDS = "security.buildTimeoutSeconds";
	public static final String KEY_TEST_TIMEOUT_SECONDS = "security.testTimeoutSeconds";
	public static final String KEY_REQUEST_TIMEOUT_MILLIS = "security.requestTimeoutMillis";
	public static final String KEY_APPROVAL_TIMEOUT_MILLIS = "security.approvalTimeoutMillis";
	public static final String KEY_MAX_OUTPUT_CHARS = "security.maxOutputChars";
	public static final String KEY_MAX_LOG_CHARS = "security.maxLogChars";
	public static final String KEY_MAX_TOOL_OUTPUT_CHARS = "security.maxToolOutputChars";
	public static final String KEY_MAX_AUDIT_ENTRIES = "security.maxAuditEntries";
	public static final String KEY_MAX_AUDIT_ENTRY_CHARS = "security.maxAuditEntryChars";
	public static final String KEY_MAX_AUDIT_ARGUMENT_CHARS = "security.maxAuditArgumentChars";
	public static final String KEY_MAX_AUDIT_RESULT_CHARS = "security.maxAuditResultChars";
	public static final String KEY_MAX_AUDIT_PROMPT_CHARS = "security.maxAuditPromptChars";
	public static final String KEY_MAX_JAR_BYTES = "security.maxJarBytes";

	public static final long DEFAULT_MAX_FILE_BYTES = 262_144L;
	public static final int DEFAULT_MAX_READ_CHARS = 12_000;
	public static final int DEFAULT_MAX_RESPONSE_BYTES = 5 * 1024 * 1024;
	public static final int DEFAULT_MAX_TOOL_ROUNDS = 8;
	public static final long DEFAULT_BUILD_TIMEOUT_SECONDS = 120L;
	public static final long DEFAULT_TEST_TIMEOUT_SECONDS = 120L;
	public static final long DEFAULT_REQUEST_TIMEOUT_MILLIS = 90_000L;
	public static final long DEFAULT_APPROVAL_TIMEOUT_MILLIS = 120_000L;
	public static final int DEFAULT_MAX_OUTPUT_CHARS = 5_000;
	public static final int DEFAULT_MAX_LOG_CHARS = 4_000;
	public static final int DEFAULT_MAX_TOOL_OUTPUT_CHARS = 16_000;
	public static final int DEFAULT_MAX_AUDIT_ENTRIES = 200;
	public static final int DEFAULT_MAX_AUDIT_ENTRY_CHARS = 16_000;
	public static final int DEFAULT_MAX_AUDIT_ARGUMENT_CHARS = 2_000;
	public static final int DEFAULT_MAX_AUDIT_RESULT_CHARS = 4_000;
	public static final int DEFAULT_MAX_AUDIT_PROMPT_CHARS = 500;
	public static final long DEFAULT_MAX_JAR_BYTES = 50L * 1024 * 1024;

	private final long maxFileBytes;
	private final int maxReadChars;
	private final int maxResponseBytes;
	private final int maxToolRounds;
	private final long buildTimeoutSeconds;
	private final long testTimeoutSeconds;
	private final long requestTimeoutMillis;
	private final long approvalTimeoutMillis;
	private final int maxOutputChars;
	private final int maxLogChars;
	private final int maxToolOutputChars;
	private final int maxAuditEntries;
	private final int maxAuditEntryChars;
	private final int maxAuditArgumentChars;
	private final int maxAuditResultChars;
	private final int maxAuditPromptChars;
	private final long maxJarBytes;

	private SecurityLimits(Builder builder) {
		this.maxFileBytes = clamp(builder.maxFileBytes, 1L, 100L * 1024 * 1024, DEFAULT_MAX_FILE_BYTES);
		this.maxReadChars = (int) clamp(builder.maxReadChars, 1L, 10_000_000L, DEFAULT_MAX_READ_CHARS);
		this.maxResponseBytes = (int) clamp(builder.maxResponseBytes, 1L, 100L * 1024 * 1024,
				DEFAULT_MAX_RESPONSE_BYTES);
		this.maxToolRounds = (int) clamp(builder.maxToolRounds, 1L, 64L, DEFAULT_MAX_TOOL_ROUNDS);
		this.buildTimeoutSeconds = clamp(builder.buildTimeoutSeconds, 1L, 3_600L,
				DEFAULT_BUILD_TIMEOUT_SECONDS);
		this.testTimeoutSeconds = clamp(builder.testTimeoutSeconds, 1L, 3_600L, DEFAULT_TEST_TIMEOUT_SECONDS);
		this.requestTimeoutMillis = clamp(builder.requestTimeoutMillis, 1L, 600_000L,
				DEFAULT_REQUEST_TIMEOUT_MILLIS);
		this.approvalTimeoutMillis = clamp(builder.approvalTimeoutMillis, 1L, 3_600_000L,
				DEFAULT_APPROVAL_TIMEOUT_MILLIS);
		this.maxOutputChars = (int) clamp(builder.maxOutputChars, 1L, 10_000_000L, DEFAULT_MAX_OUTPUT_CHARS);
		this.maxLogChars = (int) clamp(builder.maxLogChars, 1L, 10_000_000L, DEFAULT_MAX_LOG_CHARS);
		this.maxToolOutputChars = (int) clamp(builder.maxToolOutputChars, 1L, 10_000_000L,
				DEFAULT_MAX_TOOL_OUTPUT_CHARS);
		this.maxAuditEntries = (int) clamp(builder.maxAuditEntries, 1L, 100_000L, DEFAULT_MAX_AUDIT_ENTRIES);
		this.maxAuditEntryChars = (int) clamp(builder.maxAuditEntryChars, 64L, 1_000_000L,
				DEFAULT_MAX_AUDIT_ENTRY_CHARS);
		this.maxAuditArgumentChars = (int) clamp(builder.maxAuditArgumentChars, 0L, 1_000_000L,
				DEFAULT_MAX_AUDIT_ARGUMENT_CHARS);
		this.maxAuditResultChars = (int) clamp(builder.maxAuditResultChars, 0L, 1_000_000L,
				DEFAULT_MAX_AUDIT_RESULT_CHARS);
		this.maxAuditPromptChars = (int) clamp(builder.maxAuditPromptChars, 0L, 1_000_000L,
				DEFAULT_MAX_AUDIT_PROMPT_CHARS);
		this.maxJarBytes = clamp(builder.maxJarBytes, 1L, 1024L * 1024 * 1024, DEFAULT_MAX_JAR_BYTES);
	}

	public static Builder builder() {
		return new Builder();
	}

	public static SecurityLimits defaults() {
		return new Builder().build();
	}

	public static SecurityLimits load(SettingsService settingsService) {
		return load(settingsService, NAMESPACE);
	}

	public static SecurityLimits load(SettingsService settingsService, String namespace) {
		Builder builder = new Builder();
		String ns = namespace == null || namespace.isBlank() ? NAMESPACE : namespace;
		builder.maxFileBytes = parseLong(KEY_MAX_FILE_BYTES, ns, settingsService, builder.maxFileBytes);
		builder.maxReadChars = parseInt(KEY_MAX_READ_CHARS, ns, settingsService, builder.maxReadChars);
		builder.maxResponseBytes = parseInt(KEY_MAX_RESPONSE_BYTES, ns, settingsService,
				builder.maxResponseBytes);
		builder.maxToolRounds = parseInt(KEY_MAX_TOOL_ROUNDS, ns, settingsService, builder.maxToolRounds);
		builder.buildTimeoutSeconds = parseLong(KEY_BUILD_TIMEOUT_SECONDS, ns, settingsService,
				builder.buildTimeoutSeconds);
		builder.testTimeoutSeconds = parseLong(KEY_TEST_TIMEOUT_SECONDS, ns, settingsService,
				builder.testTimeoutSeconds);
		builder.requestTimeoutMillis = parseLong(KEY_REQUEST_TIMEOUT_MILLIS, ns, settingsService,
				builder.requestTimeoutMillis);
		builder.approvalTimeoutMillis = parseLong(KEY_APPROVAL_TIMEOUT_MILLIS, ns, settingsService,
				builder.approvalTimeoutMillis);
		builder.maxOutputChars = parseInt(KEY_MAX_OUTPUT_CHARS, ns, settingsService, builder.maxOutputChars);
		builder.maxLogChars = parseInt(KEY_MAX_LOG_CHARS, ns, settingsService, builder.maxLogChars);
		builder.maxToolOutputChars = parseInt(KEY_MAX_TOOL_OUTPUT_CHARS, ns, settingsService,
				builder.maxToolOutputChars);
		builder.maxAuditEntries = parseInt(KEY_MAX_AUDIT_ENTRIES, ns, settingsService,
				builder.maxAuditEntries);
		builder.maxAuditEntryChars = parseInt(KEY_MAX_AUDIT_ENTRY_CHARS, ns, settingsService,
				builder.maxAuditEntryChars);
		builder.maxAuditArgumentChars = parseInt(KEY_MAX_AUDIT_ARGUMENT_CHARS, ns, settingsService,
				builder.maxAuditArgumentChars);
		builder.maxAuditResultChars = parseInt(KEY_MAX_AUDIT_RESULT_CHARS, ns, settingsService,
				builder.maxAuditResultChars);
		builder.maxAuditPromptChars = parseInt(KEY_MAX_AUDIT_PROMPT_CHARS, ns, settingsService,
				builder.maxAuditPromptChars);
		builder.maxJarBytes = parseLong(KEY_MAX_JAR_BYTES, ns, settingsService, builder.maxJarBytes);
		return builder.build();
	}

	private static String readRaw(String key, String namespace, SettingsService settingsService) {
		String systemProperty = System.getProperty(key);
		if (systemProperty != null && !systemProperty.isBlank()) {
			return systemProperty.trim();
		}
		if (settingsService == null) {
			return null;
		}
		String stored = settingsService.get(namespace, key, "");
		return stored == null || stored.isBlank() ? null : stored.trim();
	}

	private static long parseLong(String key, String namespace, SettingsService settingsService, long fallback) {
		String raw = readRaw(key, namespace, settingsService);
		if (raw == null) {
			return fallback;
		}
		try {
			return Long.parseLong(raw);
		} catch (NumberFormatException ex) {
			return fallback;
		}
	}

	private static int parseInt(String key, String namespace, SettingsService settingsService, int fallback) {
		String raw = readRaw(key, namespace, settingsService);
		if (raw == null) {
			return fallback;
		}
		try {
			return Integer.parseInt(raw);
		} catch (NumberFormatException ex) {
			return fallback;
		}
	}

	private static long clamp(long value, long min, long max, long fallback) {
		if (value < min) {
			return min;
		}
		if (value > max) {
			return max;
		}
		return value;
	}

	public Builder toBuilder() {
		Builder builder = new Builder();
		builder.maxFileBytes = maxFileBytes;
		builder.maxReadChars = maxReadChars;
		builder.maxResponseBytes = maxResponseBytes;
		builder.maxToolRounds = maxToolRounds;
		builder.buildTimeoutSeconds = buildTimeoutSeconds;
		builder.testTimeoutSeconds = testTimeoutSeconds;
		builder.requestTimeoutMillis = requestTimeoutMillis;
		builder.approvalTimeoutMillis = approvalTimeoutMillis;
		builder.maxOutputChars = maxOutputChars;
		builder.maxLogChars = maxLogChars;
		builder.maxToolOutputChars = maxToolOutputChars;
		builder.maxAuditEntries = maxAuditEntries;
		builder.maxAuditEntryChars = maxAuditEntryChars;
		builder.maxAuditArgumentChars = maxAuditArgumentChars;
		builder.maxAuditResultChars = maxAuditResultChars;
		builder.maxAuditPromptChars = maxAuditPromptChars;
		builder.maxJarBytes = maxJarBytes;
		return builder;
	}

	public long maxFileBytes() {
		return maxFileBytes;
	}

	public int maxReadChars() {
		return maxReadChars;
	}

	public int maxResponseBytes() {
		return maxResponseBytes;
	}

	public int maxToolRounds() {
		return maxToolRounds;
	}

	public Duration buildTimeout() {
		return Duration.ofSeconds(buildTimeoutSeconds);
	}

	public Duration testTimeout() {
		return Duration.ofSeconds(testTimeoutSeconds);
	}

	public Duration requestTimeout() {
		return Duration.ofMillis(requestTimeoutMillis);
	}

	public Duration approvalTimeout() {
		return Duration.ofMillis(approvalTimeoutMillis);
	}

	public int maxOutputChars() {
		return maxOutputChars;
	}

	public int maxLogChars() {
		return maxLogChars;
	}

	public int maxToolOutputChars() {
		return maxToolOutputChars;
	}

	public int maxAuditEntries() {
		return maxAuditEntries;
	}

	public int maxAuditEntryChars() {
		return maxAuditEntryChars;
	}

	public int maxAuditArgumentChars() {
		return maxAuditArgumentChars;
	}

	public int maxAuditResultChars() {
		return maxAuditResultChars;
	}

	public int maxAuditPromptChars() {
		return maxAuditPromptChars;
	}

	public long maxJarBytes() {
		return maxJarBytes;
	}

	public static final class Builder {
		private long maxFileBytes = DEFAULT_MAX_FILE_BYTES;
		private int maxReadChars = DEFAULT_MAX_READ_CHARS;
		private int maxResponseBytes = DEFAULT_MAX_RESPONSE_BYTES;
		private int maxToolRounds = DEFAULT_MAX_TOOL_ROUNDS;
		private long buildTimeoutSeconds = DEFAULT_BUILD_TIMEOUT_SECONDS;
		private long testTimeoutSeconds = DEFAULT_TEST_TIMEOUT_SECONDS;
		private long requestTimeoutMillis = DEFAULT_REQUEST_TIMEOUT_MILLIS;
		private long approvalTimeoutMillis = DEFAULT_APPROVAL_TIMEOUT_MILLIS;
		private int maxOutputChars = DEFAULT_MAX_OUTPUT_CHARS;
		private int maxLogChars = DEFAULT_MAX_LOG_CHARS;
		private int maxToolOutputChars = DEFAULT_MAX_TOOL_OUTPUT_CHARS;
		private int maxAuditEntries = DEFAULT_MAX_AUDIT_ENTRIES;
		private int maxAuditEntryChars = DEFAULT_MAX_AUDIT_ENTRY_CHARS;
		private int maxAuditArgumentChars = DEFAULT_MAX_AUDIT_ARGUMENT_CHARS;
		private int maxAuditResultChars = DEFAULT_MAX_AUDIT_RESULT_CHARS;
		private int maxAuditPromptChars = DEFAULT_MAX_AUDIT_PROMPT_CHARS;
		private long maxJarBytes = DEFAULT_MAX_JAR_BYTES;

		public Builder maxFileBytes(long value) {
			this.maxFileBytes = value;
			return this;
		}

		public Builder maxReadChars(int value) {
			this.maxReadChars = value;
			return this;
		}

		public Builder maxResponseBytes(int value) {
			this.maxResponseBytes = value;
			return this;
		}

		public Builder maxToolRounds(int value) {
			this.maxToolRounds = value;
			return this;
		}

		public Builder buildTimeout(Duration value) {
			this.buildTimeoutSeconds = durationSeconds(value, DEFAULT_BUILD_TIMEOUT_SECONDS);
			return this;
		}

		public Builder testTimeout(Duration value) {
			this.testTimeoutSeconds = durationSeconds(value, DEFAULT_TEST_TIMEOUT_SECONDS);
			return this;
		}

		public Builder requestTimeout(Duration value) {
			this.requestTimeoutMillis = durationMillis(value, DEFAULT_REQUEST_TIMEOUT_MILLIS);
			return this;
		}

		public Builder approvalTimeout(Duration value) {
			this.approvalTimeoutMillis = durationMillis(value, DEFAULT_APPROVAL_TIMEOUT_MILLIS);
			return this;
		}

		public Builder maxOutputChars(int value) {
			this.maxOutputChars = value;
			return this;
		}

		public Builder maxLogChars(int value) {
			this.maxLogChars = value;
			return this;
		}

		public Builder maxToolOutputChars(int value) {
			this.maxToolOutputChars = value;
			return this;
		}

		public Builder maxAuditEntries(int value) {
			this.maxAuditEntries = value;
			return this;
		}

		public Builder maxAuditEntryChars(int value) {
			this.maxAuditEntryChars = value;
			return this;
		}

		public Builder maxAuditArgumentChars(int value) {
			this.maxAuditArgumentChars = value;
			return this;
		}

		public Builder maxAuditResultChars(int value) {
			this.maxAuditResultChars = value;
			return this;
		}

		public Builder maxAuditPromptChars(int value) {
			this.maxAuditPromptChars = value;
			return this;
		}

		public Builder maxJarBytes(long value) {
			this.maxJarBytes = value;
			return this;
		}

		public SecurityLimits build() {
			return new SecurityLimits(this);
		}

		private static long durationSeconds(Duration duration, long fallback) {
			if (duration == null) {
				return fallback;
			}
			long seconds = duration.getSeconds();
			if (seconds <= 0 && duration.toMillis() > 0) {
				seconds = 1;
			}
			return seconds;
		}

		private static long durationMillis(Duration duration, long fallback) {
			if (duration == null) {
				return fallback;
			}
			return Math.max(1L, duration.toMillis());
		}
	}

	@Override
	public String toString() {
		return "SecurityLimits[maxFileBytes=" + maxFileBytes
				+ ", maxReadChars=" + maxReadChars
				+ ", maxToolRounds=" + maxToolRounds
				+ ", buildTimeoutSeconds=" + buildTimeoutSeconds
				+ ", approvalTimeoutMillis=" + approvalTimeoutMillis
				+ ", maxAuditEntries=" + maxAuditEntries + "]";
	}

	@Override
	public int hashCode() {
		return Objects.hash(maxFileBytes, maxReadChars, maxResponseBytes, maxToolRounds,
				buildTimeoutSeconds, testTimeoutSeconds, requestTimeoutMillis, approvalTimeoutMillis,
				maxOutputChars, maxLogChars, maxToolOutputChars, maxAuditEntries, maxAuditEntryChars,
				maxAuditArgumentChars, maxAuditResultChars, maxAuditPromptChars, maxJarBytes);
	}

	@Override
	public boolean equals(Object obj) {
		if (this == obj) {
			return true;
		}
		if (!(obj instanceof SecurityLimits other)) {
			return false;
		}
		return maxFileBytes == other.maxFileBytes
				&& maxReadChars == other.maxReadChars
				&& maxResponseBytes == other.maxResponseBytes
				&& maxToolRounds == other.maxToolRounds
				&& buildTimeoutSeconds == other.buildTimeoutSeconds
				&& testTimeoutSeconds == other.testTimeoutSeconds
				&& requestTimeoutMillis == other.requestTimeoutMillis
				&& approvalTimeoutMillis == other.approvalTimeoutMillis
				&& maxOutputChars == other.maxOutputChars
				&& maxLogChars == other.maxLogChars
				&& maxToolOutputChars == other.maxToolOutputChars
				&& maxAuditEntries == other.maxAuditEntries
				&& maxAuditEntryChars == other.maxAuditEntryChars
				&& maxAuditArgumentChars == other.maxAuditArgumentChars
				&& maxAuditResultChars == other.maxAuditResultChars
				&& maxAuditPromptChars == other.maxAuditPromptChars
				&& maxJarBytes == other.maxJarBytes;
	}
}
