package com.dsg.nexusmod.workspace;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;

import com.dsg.nexusmod.security.DefaultToolPermissionPolicy;

/**
 * Executa o comando de build como processo externo com limite de tempo e
 * saída combinada.
 */
public final class ProcessPluginBuildRunner implements PluginBuildRunner {

	private static final int MAX_OUTPUT_CHARS = 1_000_000;
	private static final String TRUNCATED_MARKER = "\n[saída truncada]";

	@Override
	public PluginBuildExecution run(Path workspaceDir, List<String> command, Duration timeout) {
		if (command == null || command.isEmpty()) {
			return PluginBuildExecution.unavailable("", "Comando de build não configurado");
		}
		try {
			DefaultToolPermissionPolicy.validateAllowlistedCommand(command);
		} catch (IllegalArgumentException ex) {
			return PluginBuildExecution.unavailable("", ex.getMessage());
		}
		if (workspaceDir == null || !workspaceDir.toFile().isDirectory()) {
			return PluginBuildExecution.unavailable("", "Diretório de trabalho do build inválido");
		}
		ProcessBuilder builder = new ProcessBuilder(command);
		builder.directory(workspaceDir.toFile());
		builder.redirectErrorStream(true);

		Process process;
		try {
			process = builder.start();
		} catch (IOException ex) {
			return PluginBuildExecution.unavailable("",
					"Não foi possível iniciar o build (" + command.get(0) + "): " + ex.getMessage());
		}

		StringBuilder output = new StringBuilder();
		Thread reader = new Thread(() -> readOutput(process.getInputStream(), output), "plugin-build-output");
		reader.setDaemon(true);
		reader.start();

		boolean finished;
		try {
			finished = process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS);
		} catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
			terminate(process);
			joinQuietly(reader);
			return new PluginBuildExecution(-1, snapshot(output), false, false, "Build interrompido");
		}

		if (!finished) {
			terminate(process);
			joinQuietly(reader);
			return PluginBuildExecution.timedOut(snapshot(output),
					"Build excedeu o timeout de " + timeout.toMillis() + " ms");
		}

		int exitCode = process.exitValue();
		joinQuietly(reader);
		return PluginBuildExecution.completed(exitCode, snapshot(output));
	}

	private static void readOutput(InputStream stream, StringBuilder output) {
		try (InputStream in = stream;
				Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
			char[] buffer = new char[4096];
			boolean truncated = false;
			int read;
			while ((read = reader.read(buffer)) != -1) {
				synchronized (output) {
					int remaining = MAX_OUTPUT_CHARS - output.length();
					if (remaining > 0) {
						output.append(buffer, 0, Math.min(read, remaining));
					}
					if (read > remaining && !truncated) {
						output.append(TRUNCATED_MARKER);
						truncated = true;
					}
				}
			}
		} catch (IOException ex) {
			synchronized (output) {
				output.append("\n[falha ao ler saída do build: ").append(ex.getMessage()).append(']');
			}
		}
	}

	private static void terminate(Process process) {
		process.descendants().forEach(ProcessHandle::destroyForcibly);
		process.destroyForcibly();
		try {
			process.waitFor(2, TimeUnit.SECONDS);
		} catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
		}
	}

	private static void joinQuietly(Thread thread) {
		try {
			thread.join(1000);
		} catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
		}
	}

	private static String snapshot(StringBuilder output) {
		synchronized (output) {
			return output.toString();
		}
	}
}
