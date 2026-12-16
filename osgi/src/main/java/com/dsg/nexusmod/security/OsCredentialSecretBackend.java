package com.dsg.nexusmod.security;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/**
 * Backend que usa o credential store do SO quando disponível:
 * {@code secret-tool} (Linux) ou {@code security} (macOS). Em sistemas sem
 * suporte, {@link #isAvailable()} retorna {@code false} e o
 * {@link DefaultSecretStore} usa o fallback local protegido.
 */
public final class OsCredentialSecretBackend implements SecretBackend {

	private static final String SERVICE = "nexusmod";
	private static final long COMMAND_TIMEOUT_MILLIS = 3_000L;
	private static final int MAX_OUTPUT_BYTES = 8192;

	private final String osName;
	private final Path secretTool;
	private final Path macSecurity;

	private OsCredentialSecretBackend(String osName, Path secretTool, Path macSecurity) {
		this.osName = osName;
		this.secretTool = secretTool;
		this.macSecurity = macSecurity;
	}

	public static OsCredentialSecretBackend detect() {
		String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
		Path secretTool = os.contains("linux") ? findOnPath("secret-tool") : null;
		Path macSecurity = os.contains("mac") ? findOnPath("security") : null;
		return new OsCredentialSecretBackend(os, secretTool, macSecurity);
	}

	@Override
	public String name() {
		return "os-credential-store";
	}

	@Override
	public boolean isAvailable() {
		return (secretTool != null && Files.isExecutable(secretTool))
				|| (macSecurity != null && Files.isExecutable(macSecurity));
	}

	@Override
	public Optional<String> read(String key) {
		if (!isAvailable() || !isSafeKey(key)) {
			return Optional.empty();
		}
		if (secretTool != null) {
			CommandResult result = run(new String[] {
					secretTool.toString(), "lookup", "service", SERVICE, "account", key }, null);
			if (result.exitCode == 0 && result.stdout != null) {
				String value = stripTrailingNewline(result.stdout);
				return value.isEmpty() ? Optional.empty() : Optional.of(value);
			}
			return Optional.empty();
		}
		if (macSecurity != null) {
			CommandResult result = run(new String[] {
					macSecurity.toString(), "find-generic-password", "-s", SERVICE, "-a", key, "-w" }, null);
			if (result.exitCode == 0 && result.stdout != null) {
				String value = stripTrailingNewline(result.stdout);
				return value.isEmpty() ? Optional.empty() : Optional.of(value);
			}
		}
		return Optional.empty();
	}

	@Override
	public void write(String key, String value) {
		if (value == null || !isAvailable() || !isSafeKey(key)) {
			throw new IllegalStateException("Credential store do SO indisponível");
		}
		CommandResult result;
		if (secretTool != null) {
			result = run(new String[] {
					secretTool.toString(), "store", "--label", "NexusMod-" + key,
					"service", SERVICE, "account", key }, value);
		} else {
			result = run(new String[] {
					macSecurity.toString(), "add-generic-password", "-U",
					"-s", SERVICE, "-a", key, "-w", value }, null);
		}
		if (result.exitCode != 0) {
			throw new IllegalStateException("Não foi possível gravar no credential store do SO");
		}
	}

	@Override
	public boolean delete(String key) {
		if (!isAvailable() || !isSafeKey(key)) {
			return false;
		}
		CommandResult result;
		if (secretTool != null) {
			result = run(new String[] {
					secretTool.toString(), "clear", "service", SERVICE, "account", key }, null);
		} else {
			result = run(new String[] {
					macSecurity.toString(), "delete-generic-password", "-s", SERVICE, "-a", key }, null);
		}
		return result.exitCode == 0;
	}

	private static boolean isSafeKey(String key) {
		if (key == null || key.isBlank()) {
			return false;
		}
		for (int i = 0; i < key.length(); i++) {
			char c = key.charAt(i);
			if (!(Character.isLetterOrDigit(c) || c == '.' || c == '_' || c == '-' || c == '/')) {
				return false;
			}
		}
		return true;
	}

	private static Path findOnPath(String executable) {
		String pathEnv = System.getenv("PATH");
		if (pathEnv == null || pathEnv.isBlank()) {
			return null;
		}
		for (String directory : pathEnv.split(java.io.File.pathSeparator)) {
			if (directory.isBlank()) {
				continue;
			}
			try {
				Path candidate = Path.of(directory, executable);
				if (Files.isExecutable(candidate) && Files.isRegularFile(candidate)) {
					return candidate;
				}
			} catch (RuntimeException ignored) {
				// caminho inválido no PATH
			}
		}
		return null;
	}

	private static CommandResult run(String[] command, String stdinValue) {
		Process process = null;
		try {
			ProcessBuilder builder = new ProcessBuilder(command);
			builder.redirectErrorStream(false);
			process = builder.start();
			if (stdinValue != null) {
				try (var out = process.getOutputStream()) {
					out.write(stdinValue.getBytes(StandardCharsets.UTF_8));
					out.flush();
				}
			} else {
				process.getOutputStream().close();
			}
			boolean finished = process.waitFor(COMMAND_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS);
			if (!finished) {
				process.destroyForcibly();
				return new CommandResult(-1, null);
			}
			InputStream stdoutStream = process.getInputStream();
			byte[] stdout = stdoutStream.readNBytes(MAX_OUTPUT_BYTES);
			String output = new String(stdout, StandardCharsets.UTF_8);
			return new CommandResult(process.exitValue(), output);
		} catch (IOException | RuntimeException ex) {
			if (process != null) {
				process.destroyForcibly();
			}
			return new CommandResult(-1, null);
		} catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
			if (process != null) {
				process.destroyForcibly();
			}
			return new CommandResult(-1, null);
		}
	}

	private static String stripTrailingNewline(String text) {
		int end = text.length();
		while (end > 0 && (text.charAt(end - 1) == '\n' || text.charAt(end - 1) == '\r')) {
			end--;
		}
		return text.substring(0, end);
	}

	private record CommandResult(int exitCode, String stdout) {
	}

	@Override
	public String toString() {
		return "OsCredentialSecretBackend[available=" + isAvailable() + "]";
	}
}
