package com.dsg.nexusmod.updates;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import com.dsg.nexusmod.osgi.pf4j.FixturePlugin;

public final class PluginJarFixture {

    public static final String DEFAULT_PLUGIN_ID = "plugin-teste";
    public static final String DEFAULT_VERSION = "1.0.0";
    public static final String DEFAULT_CLASS = "com.example.PluginActivator";
    public static final String DEFAULT_HOMEPAGE = "https://girotodenis.github.io/plugin-teste/";
    public static final String INSTALLABLE_CLASS = "com.dsg.nexusmod.osgi.pf4j.FixturePlugin";

    private PluginJarFixture() {
    }

    public static Path writeInstallableJar(Path dir, String fileName, String pluginId, String version, String homepage)
            throws IOException {
        return writeInstallableJar(dir, fileName, pluginId, version, homepage, null);
    }

    public static Path writeInstallableJar(Path dir, String fileName, String pluginId, String version, String homepage,
            String dependencies) throws IOException {
        Files.createDirectories(dir);
        Path jar = dir.resolve(fileName);
        try (OutputStream out = Files.newOutputStream(jar);
                JarOutputStream jarOut = new JarOutputStream(out)) {
            StringBuilder props = new StringBuilder()
                    .append("plugin.id=").append(pluginId).append('\n')
                    .append("plugin.version=").append(version).append('\n')
                    .append("plugin.class=").append(INSTALLABLE_CLASS).append('\n')
                    .append("plugin.provider=Fixture Provider\n")
                    .append("plugin.description=Plugin instalável de teste\n");
            if (homepage != null) {
                props.append("plugin.homepage=").append(homepage).append('\n');
            }
            if (dependencies != null && !dependencies.isBlank()) {
                props.append("plugin.dependencies=").append(dependencies).append('\n');
            }
            jarOut.putNextEntry(new JarEntry("plugin.properties"));
            jarOut.write(props.toString().getBytes(StandardCharsets.UTF_8));
            jarOut.closeEntry();

            String entryName = INSTALLABLE_CLASS.replace('.', '/') + ".class";
            jarOut.putNextEntry(new JarEntry(entryName));
            try (java.io.InputStream in = FixturePlugin.class
                    .getResourceAsStream(FixturePlugin.class.getSimpleName() + ".class")) {
                jarOut.write(in.readAllBytes());
            }
            jarOut.closeEntry();
        }
        return jar;
    }

    public static Path writePluginJar(Path dir, String fileName, String pluginId, String version,
            Class<?> pluginClass, String dependencies, Class<?>... extensionClasses) throws IOException {
        Files.createDirectories(dir);
        Path jar = dir.resolve(fileName);
        try (OutputStream out = Files.newOutputStream(jar);
                JarOutputStream jarOut = new JarOutputStream(out)) {
            StringBuilder props = new StringBuilder()
                    .append("plugin.id=").append(pluginId).append('\n')
                    .append("plugin.version=").append(version).append('\n')
                    .append("plugin.class=").append(pluginClass.getName()).append('\n')
                    .append("plugin.provider=Fixture Provider\n")
                    .append("plugin.description=Plugin instalável de teste\n");
            if (dependencies != null && !dependencies.isBlank()) {
                props.append("plugin.dependencies=").append(dependencies).append('\n');
            }
            jarOut.putNextEntry(new JarEntry("plugin.properties"));
            jarOut.write(props.toString().getBytes(StandardCharsets.UTF_8));
            jarOut.closeEntry();

            writeClassEntry(jarOut, pluginClass);
            StringBuilder index = new StringBuilder();
            if (extensionClasses != null) {
                for (Class<?> extensionClass : extensionClasses) {
                    if (extensionClass == null) {
                        continue;
                    }
                    writeClassEntry(jarOut, extensionClass);
                    index.append(extensionClass.getName()).append('\n');
                }
            }
            if (index.length() > 0) {
                jarOut.putNextEntry(new JarEntry("META-INF/extensions.idx"));
                jarOut.write(index.toString().getBytes(StandardCharsets.UTF_8));
                jarOut.closeEntry();
            }
        }
        return jar;
    }

    private static void writeClassEntry(JarOutputStream jarOut, Class<?> type) throws IOException {
        String entryName = type.getName().replace('.', '/') + ".class";
        jarOut.putNextEntry(new JarEntry(entryName));
        try (java.io.InputStream in = type.getClassLoader()
                .getResourceAsStream(entryName)) {
            if (in == null) {
                throw new IOException("Classe não encontrada no classpath de teste: " + type.getName());
            }
            jarOut.write(in.readAllBytes());
        }
        jarOut.closeEntry();
    }

    public static Path writeJar(Path dir, String fileName) throws IOException {
        return writeJar(dir, fileName, DEFAULT_PLUGIN_ID, DEFAULT_VERSION, DEFAULT_CLASS,
                DEFAULT_HOMEPAGE, true, true);
    }

    public static Path writeJar(
            Path dir,
            String fileName,
            String pluginId,
            String version,
            String className,
            String homepage,
            boolean includeDescriptor,
            boolean includeClass) throws IOException {
        Files.createDirectories(dir);
        Path jar = dir.resolve(fileName);
        try (OutputStream out = Files.newOutputStream(jar);
                JarOutputStream jarOut = new JarOutputStream(out)) {
            if (includeDescriptor) {
                StringBuilder props = new StringBuilder()
                        .append("plugin.id=").append(pluginId).append('\n')
                        .append("plugin.version=").append(version).append('\n')
                        .append("plugin.class=").append(className).append('\n')
                        .append("plugin.provider=Fixture Provider\n");
                if (homepage != null) {
                    props.append("plugin.homepage=").append(homepage).append('\n');
                }
                jarOut.putNextEntry(new JarEntry("plugin.properties"));
                jarOut.write(props.toString().getBytes(StandardCharsets.UTF_8));
                jarOut.closeEntry();
            }
            if (includeClass && className != null && !className.isBlank()) {
                jarOut.putNextEntry(new JarEntry(className.replace('.', '/') + ".class"));
                jarOut.write(new byte[] { (byte) 0xCA, (byte) 0xFE, (byte) 0xBA, (byte) 0xBE, 0, 0, 0, 52 });
                jarOut.closeEntry();
            }
        }
        return jar;
    }

    static PluginRelease release(Path jar, String pluginId, String version, String downloadUrl) throws IOException {
        return new PluginRelease(
                pluginId,
                version,
                "0.0.1",
                "https://girotodenis.github.io/plugin-teste/",
                downloadUrl,
                PluginArtifactValidator.sha256(jar),
                Files.size(jar),
                "Notas da versão",
                Instant.parse("2026-12-15T12:00:00Z"));
    }

    static PluginRelease withSha(PluginRelease release, String sha256) {
        return new PluginRelease(
                release.pluginId(),
                release.version(),
                release.minAppVersion(),
                release.pageUrl(),
                release.downloadUrl(),
                sha256,
                release.sizeBytes(),
                release.notes(),
                release.publishedAt());
    }

    static PluginRelease withSize(PluginRelease release, long sizeBytes) {
        return new PluginRelease(
                release.pluginId(),
                release.version(),
                release.minAppVersion(),
                release.pageUrl(),
                release.downloadUrl(),
                release.sha256(),
                sizeBytes,
                release.notes(),
                release.publishedAt());
    }

    static String sha256Hex(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 não disponível", ex);
        }
    }
}
