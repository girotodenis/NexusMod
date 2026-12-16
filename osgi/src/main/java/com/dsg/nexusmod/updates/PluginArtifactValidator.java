package com.dsg.nexusmod.updates;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Properties;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.regex.Pattern;
import java.util.zip.ZipException;

import org.pf4j.PluginDependency;

/**
 * Validação estrutural e criptográfica de JARs de plugin antes da instalação.
 */
public class PluginArtifactValidator {

    private static final Pattern SHA256 = Pattern.compile("[0-9a-fA-F]{64}");
    private static final String DESCRIPTOR_ENTRY = "plugin.properties";

    private final long maxJarBytes;

    public PluginArtifactValidator() {
        this(PluginUpdateSettings.MAX_JAR_BYTES);
    }

    public PluginArtifactValidator(long maxJarBytes) {
        if (maxJarBytes <= 0) {
            throw new IllegalArgumentException("maxJarBytes deve ser positivo");
        }
        this.maxJarBytes = maxJarBytes;
    }

    /**
     * Valida um JAR baixado contra o release do catálogo (tamanho, SHA-256,
     * estrutura JAR e descritor {@code plugin.properties}).
     */
    public PluginArtifactMetadata validateDownloadedJar(Path jar, PluginRelease release) {
        Objects.requireNonNull(release, "release");
        Path path = requireArtifactPath(jar);
        long actualSize = readSize(path);
        if (actualSize > maxJarBytes) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.SIZE_MISMATCH,
                    "Tamanho do JAR excede o limite permitido");
        }
        if (release.sizeBytes() <= 0 || actualSize != release.sizeBytes()) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.SIZE_MISMATCH,
                    "Tamanho do JAR divergente do catálogo");
        }
        String expectedHash = requireExpectedHash(release.sha256());
        String actualHash = sha256Unchecked(path);
        if (!actualHash.equalsIgnoreCase(expectedHash)) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.CHECKSUM_MISMATCH,
                    "SHA-256 do JAR divergente do catálogo");
        }
        return readAndValidateDescriptor(path, release.pluginId(), release.version());
    }

    /**
     * Revalida um JAR de backup contra o metadata persistido.
     */
    public PluginArtifactMetadata validateBackupJar(Path jar, BackupInfo info) {
        Objects.requireNonNull(info, "info");
        Path path = requireArtifactPath(jar);
        long actualSize = readSize(path);
        if (actualSize > maxJarBytes) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.SIZE_MISMATCH,
                    "Tamanho do backup excede o limite permitido");
        }
        if (info.sizeBytes() < 0 || actualSize != info.sizeBytes()) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.SIZE_MISMATCH,
                    "Tamanho do backup divergente do metadata");
        }
        String expectedHash = requireExpectedHash(info.sha256());
        String actualHash = sha256Unchecked(path);
        if (!actualHash.equalsIgnoreCase(expectedHash)) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.CHECKSUM_MISMATCH,
                    "SHA-256 do backup divergente do metadata");
        }
        return readAndValidateDescriptor(path, info.pluginId(), info.version());
    }

    /**
     * Valida estruturalmente um JAR local sem comparar com metadados de release
     * (tamanho máximo, descritor, SemVer, homepage HTTPS e classe principal no
     * JAR).
     */
    public PluginArtifactMetadata validatePluginJar(Path jar) {
        Path path = requireArtifactPath(jar);
        long actualSize = readSize(path);
        if (actualSize > maxJarBytes) {
            throw invalidArtifact("tamanho do JAR excede o limite permitido");
        }
        Properties properties = loadDescriptor(path);
        String pluginId = trim(properties.getProperty("plugin.id"));
        String version = trim(properties.getProperty("plugin.version"));
        if (pluginId == null || pluginId.isBlank()) {
            throw invalidArtifact("plugin.id ausente no descritor");
        }
        try {
            PluginUpdatePaths.sanitizePluginId(pluginId);
        } catch (RuntimeException ex) {
            throw invalidArtifact("plugin.id inválido no descritor");
        }
        if (version == null || version.isBlank()) {
            throw invalidArtifact("plugin.version ausente no descritor");
        }
        if (PluginVersion.tryParse(version).isEmpty()) {
            throw invalidArtifact("plugin.version deve usar SemVer");
        }
        return validateDescriptor(path, properties, pluginId, version);
    }

    private PluginArtifactMetadata readAndValidateDescriptor(Path jar, String expectedId, String expectedVersion) {
        Properties properties = loadDescriptor(jar);
        String pluginId = trim(properties.getProperty("plugin.id"));
        String version = trim(properties.getProperty("plugin.version"));

        if (pluginId == null || !pluginId.equals(expectedId)) {
            throw invalidArtifact("plugin.id divergente do esperado");
        }
        if (version == null || !version.equals(expectedVersion)) {
            throw invalidArtifact("plugin.version divergente do esperado");
        }
        return validateDescriptor(jar, properties, pluginId, version);
    }

    private PluginArtifactMetadata validateDescriptor(Path jar, Properties properties, String pluginId,
            String version) {
        String className = trim(properties.getProperty("plugin.class"));
        String homepage = trim(properties.getProperty("plugin.homepage"));
        if (className == null || className.isBlank()) {
            throw invalidArtifact("plugin.class ausente no descritor");
        }
        if (homepage != null && !isHttpsUrl(homepage)) {
            throw invalidArtifact("plugin.homepage deve usar HTTPS");
        }
        verifyClassEntry(jar, className);
        List<PluginArtifactMetadata.Dependency> dependencies = parseDependencies(properties);
        return new PluginArtifactMetadata(pluginId, version, className, homepage, dependencies);
    }

    private static List<PluginArtifactMetadata.Dependency> parseDependencies(Properties properties) {
        String rawDependencies = properties.getProperty("plugin.dependencies");
        if (rawDependencies == null || rawDependencies.isBlank()) {
            return List.of();
        }
        List<PluginArtifactMetadata.Dependency> dependencies = new ArrayList<>();
        for (String token : rawDependencies.split(",")) {
            String raw = token.trim();
            if (raw.isEmpty()) {
                continue;
            }
            PluginDependency parsed;
            try {
                parsed = new PluginDependency(raw);
            } catch (RuntimeException ex) {
                throw invalidArtifact("dependência inválida em plugin.dependencies: '" + raw + "'");
            }
            String dependencyId = trim(parsed.getPluginId());
            if (dependencyId == null) {
                throw invalidArtifact("dependência sem plugin.id em plugin.dependencies: '" + raw + "'");
            }
            dependencies.add(new PluginArtifactMetadata.Dependency(
                    dependencyId, trim(parsed.getPluginVersionSupport()), parsed.isOptional()));
        }
        return dependencies;
    }

    private static Properties loadDescriptor(Path jar) {
        try (JarFile jarFile = new JarFile(jar.toFile())) {
            JarEntry entry = jarFile.getJarEntry(DESCRIPTOR_ENTRY);
            if (entry == null || entry.isDirectory()) {
                throw invalidArtifact("plugin.properties ausente no JAR");
            }
            try (InputStream in = jarFile.getInputStream(entry)) {
                Properties properties = new Properties();
                properties.load(in);
                return properties;
            }
        } catch (ZipException ex) {
            throw invalidArtifact("arquivo não é um JAR válido");
        } catch (IOException | IllegalArgumentException ex) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.IO_ERROR,
                    "Não foi possível ler o JAR do plugin",
                    ex);
        }
    }

    private static void verifyClassEntry(Path jar, String className) {
        String entryName = className.replace('.', '/') + ".class";
        try (JarFile jarFile = new JarFile(jar.toFile())) {
            JarEntry classEntry = jarFile.getJarEntry(entryName);
            if (classEntry == null || classEntry.isDirectory()) {
                throw invalidArtifact("classe principal ausente no JAR");
            }
        } catch (ZipException ex) {
            throw invalidArtifact("arquivo não é um JAR válido");
        } catch (IOException ex) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.IO_ERROR,
                    "Não foi possível ler o JAR do plugin",
                    ex);
        }
    }

    private static boolean isHttpsUrl(String value) {
        try {
            URI uri = new URI(value);
            return "https".equalsIgnoreCase(uri.getScheme())
                    && uri.getHost() != null
                    && !uri.getHost().isBlank()
                    && uri.getRawUserInfo() == null;
        } catch (URISyntaxException ex) {
            return false;
        }
    }

    private static String requireExpectedHash(String value) {
        if (value == null || !SHA256.matcher(value.trim()).matches()) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.CHECKSUM_MISMATCH,
                    "SHA-256 esperado inválido");
        }
        return value.trim().toLowerCase(Locale.ROOT);
    }

    private static Path requireArtifactPath(Path jar) {
        if (jar == null) {
            throw invalidArtifact("caminho do JAR não informado");
        }
        Path path = jar.toAbsolutePath().normalize();
        if (!Files.isRegularFile(path) || !Files.isReadable(path)) {
            throw invalidArtifact("JAR não encontrado ou ilegível");
        }
        return path;
    }

    private static long readSize(Path path) {
        try {
            return Files.size(path);
        } catch (IOException ex) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.IO_ERROR,
                    "Não foi possível ler o JAR do plugin",
                    ex);
        }
    }

    private static String sha256Unchecked(Path path) {
        try {
            return sha256(path);
        } catch (IOException ex) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.IO_ERROR,
                    "Não foi possível calcular o SHA-256 do JAR",
                    ex);
        }
    }

    static String sha256(Path path) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream in = Files.newInputStream(path)) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) > 0) {
                    digest.update(buffer, 0, read);
                }
            }
            return toHex(digest.digest());
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 não disponível", ex);
        }
    }

    static String toHex(byte[] bytes) {
        return HexFormat.of().formatHex(bytes);
    }

    private static PluginUpdateException invalidArtifact(String message) {
        return new PluginUpdateException(PluginUpdateErrorCode.INVALID_ARTIFACT, "JAR inválido: " + message);
    }

    private static String trim(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
