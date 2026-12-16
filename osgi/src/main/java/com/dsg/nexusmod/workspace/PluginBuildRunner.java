package com.dsg.nexusmod.workspace;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

/**
 * Executor configurável de comandos de build.
 */
@FunctionalInterface
public interface PluginBuildRunner {

	PluginBuildExecution run(Path workspaceDir, List<String> command, Duration timeout);
}
