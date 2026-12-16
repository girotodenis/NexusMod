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
 * Validação estrutural e criptográfica de JARs de plugin antes de qualquer
 * alteração no plugin instalado.
 *
 * <p>É a barreira de segurança executada por
 * {@link DefaultPluginUpdateService} logo após o download e por
 * {@link PluginInstaller} ao revalidar os JARs de origem, destino e backup. As
 * verificações incluem:
 * <ul>
 *   <li>existência/leitura do arquivo e tamanho dentro do limite configurado;</li>
 *   <li>tamanho e SHA-256 iguais aos metadados publicados;</li>
 *   <li>JAR legível como ZIP, contendo {@code plugin.properties} com
 *       {@code plugin.id} e {@code plugin.version} iguais aos esperados
 *       (evita troca de artefatos);</li>
 *   <li>{@code plugin.class} presente como entrada {@code .class} no JAR;</li>
 *   <li>{@code plugin.homepage}, quando informado, usando HTTPS;</li>
 *   <li>análise de {@code plugin.dependencies} no formato PF4J.</li>
 * </ul>
 * <p>Falhas são reportadas como {@link PluginUpdateException} com códigos
 * específicos ({@link PluginUpdateErrorCode#SIZE_MISMATCH},
 * {@link PluginUpdateErrorCode#CHECKSUM_MISMATCH},
 * {@link PluginUpdateErrorCode#INVALID_ARTIFACT} ou
 * {@link PluginUpdateErrorCode#IO_ERROR}). A classe é stateless além do limite
 * de tamanho e pode ser compartilhada entre threads virtuais.</p>
 */
public class PluginArtifactValidator {

    private static final Pattern SHA256 = Pattern.compile("[0-9a-fA-F]{64}");
    private static final String DESCRIPTOR_ENTRY = "plugin.properties";

    private final long maxJarBytes;

    /**
     * Cria o validador com o limite padrão de tamanho de JAR definido em
     * {@link PluginUpdateSettings#MAX_JAR_BYTES}.
     */
    public PluginArtifactValidator() {
        this(PluginUpdateSettings.MAX_JAR_BYTES);
    }

    /**
     * Cria o validador com um limite explícito de tamanho de JAR.
     *
     * @param maxJarBytes limite máximo em bytes; deve ser positivo
     * @throws IllegalArgumentException se {@code maxJarBytes} não for positivo
     */
    public PluginArtifactValidator(long maxJarBytes) {
        if (maxJarBytes <= 0) {
            throw new IllegalArgumentException("maxJarBytes deve ser positivo");
        }
        this.maxJarBytes = maxJarBytes;
    }

    /**
     * Valida um JAR baixado contra o release do catálogo (tamanho, SHA-256,
     * estrutura JAR e descritor {@code plugin.properties}).
     *
     * <p>Nenhuma alteração em disco é feita; apenas leitura. A ordem das
     * checagens é tamanho &#x2192; hash &#x2192; descritor, para falhar cedo em
     * arquivos truncados ou sobrescritos.</p>
     *
     * @param jar caminho do JAR baixado para o cache
     * @param release release do catálogo com tamanho, hash, id e versão
     *        esperados
     * @return metadados do descritor interno (id, versão, classe, homepage e
     *         dependências)
     * @throws PluginUpdateException se o arquivo estiver ausente, exceder o
     *         limite, divergir em tamanho/SHA-256, não for um JAR válido ou tiver
     *         descritor inconsistente
     * @throws NullPointerException se {@code release} for nulo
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
     * Revalida um JAR de backup contra o metadata persistido em
     * {@link BackupInfo}.
     *
     * <p>É usado antes de um rollback e durante a compensação de uma troca
     * transacional, garantindo que o arquivo guardado em
     * {@code plugin-backups/<id>/<versão>/} não foi corrompido ou adulterado
     * desde a criação do backup.</p>
     *
     * @param jar caminho do JAR de backup
     * @param info informações persistidas (id, versão, tamanho e SHA-256)
     * @return metadados do descritor interno do backup
     * @throws PluginUpdateException se o backup estiver ausente, divergente ou
     *         inválido
     * @throws NullPointerException se {@code info} for nulo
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
     * Lê {@code plugin.properties} do JAR e confere identidade, versão, classe
     * principal, homepage e dependências.
     *
     * @param jar caminho do JAR a inspecionar
     * @param expectedId identificador esperado do plugin
     * @param expectedVersion versão esperada do plugin
     * @return metadados extraídos e validados
     * @throws PluginUpdateException se o descritor estiver ausente ou
     *         inconsistente com os valores esperados
     */
    private PluginArtifactMetadata readAndValidateDescriptor(Path jar, String expectedId, String expectedVersion) {
        Properties properties = loadDescriptor(jar);
        String pluginId = trim(properties.getProperty("plugin.id"));
        String version = trim(properties.getProperty("plugin.version"));
        String className = trim(properties.getProperty("plugin.class"));
        String homepage = trim(properties.getProperty("plugin.homepage"));

        if (pluginId == null || !pluginId.equals(expectedId)) {
            throw invalidArtifact("plugin.id divergente do esperado");
        }
        if (version == null || !version.equals(expectedVersion)) {
            throw invalidArtifact("plugin.version divergente do esperado");
        }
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

    /**
     * Analisa {@code plugin.dependencies} no formato PF4J (lista separada por
     * vírgulas, sufixo {@code ?} para dependências opcionais).
     *
     * @param properties descritor já carregado
     * @return dependências declaradas, ou lista vazia se o campo não existir
     * @throws PluginUpdateException se houver token sem identificador ou em
     *         formato inválido
     */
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

    /**
     * Carrega o descritor {@code plugin.properties} de dentro do JAR.
     *
     * @param jar caminho do JAR
     * @return propriedades do descritor
     * @throws PluginUpdateException se o arquivo não for um JAR válido, não
     *         contiver o descritor ou não puder ser lido
     */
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

    /**
     * Confirma que a classe principal declarada existe como entrada
     * {@code .class} no JAR.
     *
     * @param jar caminho do JAR
     * @param className nome totalmente qualificado da classe
     * @throws PluginUpdateException se a entrada não existir, o JAR for
     *         inválido ou ocorrer erro de leitura
     */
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

    /**
     * Verifica se o valor é uma URL HTTPS absoluta sem credenciais embutidas.
     *
     * @param value texto a validar
     * @return {@code true} quando a URL é HTTPS com host e sem userinfo
     */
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

    /**
     * Valida o formato do SHA-256 esperado e o devolve normalizado em
     * minúsculas.
     *
     * @param value hash informado nos metadados
     * @return hash em minúsculas com 64 caracteres hexadecimais
     * @throws PluginUpdateException se o hash for nulo ou estiver em formato
     *         inválido
     */
    private static String requireExpectedHash(String value) {
        if (value == null || !SHA256.matcher(value.trim()).matches()) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.CHECKSUM_MISMATCH,
                    "SHA-256 esperado inválido");
        }
        return value.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * Normaliza e confirma que o caminho informado aponta para um arquivo
     * regular legível.
     *
     * @param jar caminho candidato
     * @return caminho absoluto normalizado
     * @throws PluginUpdateException se o caminho for nulo, ausente ou ilegível
     */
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

    /**
     * Lê o tamanho do arquivo em bytes.
     *
     * @param path caminho do arquivo
     * @return tamanho em bytes
     * @throws PluginUpdateException em caso de falha de I/O
     */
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

    /**
     * Calcula o SHA-256 do arquivo convertendo {@link IOException} em
     * {@link PluginUpdateException}.
     *
     * @param path caminho do arquivo
     * @return hash hexadecimal minúsculo
     * @throws PluginUpdateException em caso de falha de leitura
     */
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

    /**
     * Calcula o SHA-256 de um arquivo em streaming.
     *
     * @param path caminho do arquivo
     * @return hash hexadecimal minúsculo de 64 caracteres
     * @throws IOException se o arquivo não puder ser lido
     */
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

    /**
     * Converte bytes em texto hexadecimal minúsculo.
     *
     * @param bytes resultado binário de um digest
     * @return representação hexadecimal
     */
    static String toHex(byte[] bytes) {
        return HexFormat.of().formatHex(bytes);
    }

    /**
     * Cria uma exceção de artefato inválido.
     *
     * @param message motivo da invalidação
     * @return exceção com código
     *         {@link PluginUpdateErrorCode#INVALID_ARTIFACT}
     */
    private static PluginUpdateException invalidArtifact(String message) {
        return new PluginUpdateException(PluginUpdateErrorCode.INVALID_ARTIFACT, "JAR inválido: " + message);
    }

    /**
     * Apara espaços e converte texto vazio em {@code null}.
     *
     * @param value texto de entrada, possivelmente {@code null}
     * @return texto aparado ou {@code null} se vazio
     */
    private static String trim(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
