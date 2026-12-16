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

/**
 * Utilitário de teste para construir artefatos simulados de plugins: arquivos
 * JAR com descritor {@code plugin.properties}, metadados {@link PluginRelease} e
 * cálculo de hash SHA-256.
 *
 * Os JARs gerados podem ser instaláveis (contendo a classe
 * {@link com.dsg.nexusmod.osgi.pf4j.FixturePlugin}) ou meramente estruturais,
 * com descritor e classe fictícia para testes de validação e armazenamento.
 */
final class PluginJarFixture {

    static final String DEFAULT_PLUGIN_ID = "plugin-teste";
    static final String DEFAULT_VERSION = "1.0.0";
    static final String DEFAULT_CLASS = "com.example.PluginActivator";
    static final String DEFAULT_HOMEPAGE = "https://girotodenis.github.io/plugin-teste/";
    static final String INSTALLABLE_CLASS = "com.dsg.nexusmod.osgi.pf4j.FixturePlugin";

    /**
     * Construtor privado para impedir instanciação do utilitário.
     */
    private PluginJarFixture() {
    }

    /**
     * Cria um JAR instalável sem dependências declaradas e retorna o caminho gerado.
     *
     * @param dir diretório onde o JAR será criado
     * @param fileName nome do arquivo JAR
     * @param pluginId identificador do plugin escrito no descritor
     * @param version versão do plugin
     * @param homepage URL da página do plugin, opcional
     * @return caminho do JAR criado
     * @throws IOException se ocorrer erro ao criar diretórios ou escrever o arquivo
     */
    static Path writeInstallableJar(Path dir, String fileName, String pluginId, String version, String homepage)
            throws IOException {
        return writeInstallableJar(dir, fileName, pluginId, version, homepage, null);
    }

    /**
     * Cria um JAR instalável contendo descritor {@code plugin.properties} e a
     * classe real {@code FixturePlugin}, copiada do classpath de testes.
     *
     * @param dir diretório onde o JAR será criado
     * @param fileName nome do arquivo JAR
     * @param pluginId identificador do plugin
     * @param version versão do plugin
     * @param homepage URL da página do plugin, opcional
     * @param dependencies expressão de dependências do PF4J, opcional
     * @return caminho do JAR criado
     * @throws IOException se ocorrer erro ao criar diretórios ou escrever o arquivo
     */
    static Path writeInstallableJar(Path dir, String fileName, String pluginId, String version, String homepage,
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

    /**
     * Cria um JAR estrutural padrão com descritor e classe fictícia, usando os
     * valores padrão de identificador, versão, classe e homepage definidos nesta
     * fixture.
     *
     * @param dir diretório onde o JAR será criado
     * @param fileName nome do arquivo JAR
     * @return caminho do JAR criado
     * @throws IOException se ocorrer erro de entrada/saída
     */
    static Path writeJar(Path dir, String fileName) throws IOException {
        return writeJar(dir, fileName, DEFAULT_PLUGIN_ID, DEFAULT_VERSION, DEFAULT_CLASS,
                DEFAULT_HOMEPAGE, true, true);
    }

    /**
     * Cria um JAR estrutural com controle total sobre o descritor e a classe
     * fictícia, permitindo omitir o descritor ou a entrada de classe nos cenários de
     * validação negativa.
     *
     * @param dir diretório onde o JAR será criado
     * @param fileName nome do arquivo JAR
     * @param pluginId identificador do plugin no descritor
     * @param version versão do plugin no descritor
     * @param className nome da classe principal do plugin
     * @param homepage URL da página do plugin, opcional
     * @param includeDescriptor indica se o arquivo {@code plugin.properties} deve ser incluído
     * @param includeClass indica se a entrada da classe principal deve ser incluída
     * @return caminho do JAR criado
     * @throws IOException se ocorrer erro de entrada/saída
     */
    static Path writeJar(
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

    /**
     * Monta um {@link PluginRelease} coerente com o JAR informado, calculando hash
     * SHA-256 e tamanho a partir do arquivo real.
     *
     * @param jar arquivo JAR usado para calcular hash e tamanho
     * @param pluginId identificador do plugin no release
     * @param version versão do plugin no release
     * @param downloadUrl URL de download do artefato
     * @return release com metadados fixos de versão mínima, página, notas e data
     * @throws IOException se ocorrer erro ao ler o hash ou o tamanho do JAR
     */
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

    /**
     * Cria uma cópia do release com o hash SHA-256 substituído, preservando os
     * demais campos.
     *
     * @param release release original
     * @param sha256 novo hash SHA-256
     * @return novo {@link PluginRelease} com o hash informado
     */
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

    /**
     * Cria uma cópia do release com o tamanho em bytes substituído, preservando os
     * demais campos.
     *
     * @param release release original
     * @param sizeBytes novo tamanho em bytes
     * @return novo {@link PluginRelease} com o tamanho informado
     */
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

    /**
     * Calcula o hash SHA-256 de um vetor de bytes em representação hexadecimal
     * minúscula.
     *
     * @param bytes conteúdo a ser resumido
     * @return hash SHA-256 em hexadecimal
     * @throws IllegalStateException se o algoritmo SHA-256 não estiver disponível na JVM
     */
    static String sha256Hex(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 não disponível", ex);
        }
    }
}
