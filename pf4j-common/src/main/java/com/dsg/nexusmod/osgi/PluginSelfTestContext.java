package com.dsg.nexusmod.osgi;

import java.nio.file.Path;

/**
 * Contexto entregue aos self-tests declarados por um plugin.
 */
public record PluginSelfTestContext(String pluginId, String version, Path jarPath) {
}
