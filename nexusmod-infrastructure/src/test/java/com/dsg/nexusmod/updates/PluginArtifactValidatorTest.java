package com.dsg.nexusmod.updates;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Testa {@link PluginArtifactValidator}, cobrindo a validação de integridade e
 * conteúdo de JARs baixados pelo atualizador, a extração de dependências do
 * descritor e a validação de JARs de backup contra seus metadados.
 */
class PluginArtifactValidatorTest {

    private static final String PLUGIN_ID = PluginJarFixture.DEFAULT_PLUGIN_ID;
    private static final String VERSION = PluginJarFixture.DEFAULT_VERSION;
    private static final String DOWNLOAD_URL =
            "https://girotodenis.github.io/plugin-teste/releases/plugin-teste-1.0.0.jar";

    @TempDir
    Path tempDir;

    private final PluginArtifactValidator validator = new PluginArtifactValidator();

    /**
     * Cria um {@link PluginRelease} válido e coerente com o JAR informado.
     *
     * @param jar JAR usado como base para hash e tamanho
     * @return release válido com o identificador e a versão padrão da fixture
     * @throws IOException se ocorrer erro ao ler hash ou tamanho do arquivo
     */
    private PluginRelease validRelease(Path jar) throws IOException {
        return PluginJarFixture.release(jar, PLUGIN_ID, VERSION, DOWNLOAD_URL);
    }

    /**
     * Verifica que um JAR válido é aceito e que seus metadados são extraídos
     * corretamente do descritor.
     *
     * O cenário gera um JAR padrão e o valida contra um release compatível. O
     * resultado esperado é a extração de identificador, versão, classe principal e
     * homepage.
     */
    @Test
    void acceptsValidPluginJar() throws IOException {
        Path jar = PluginJarFixture.writeJar(tempDir, "plugin-teste-1.0.0.jar");

        PluginArtifactMetadata metadata = validator.validateDownloadedJar(jar, validRelease(jar));

        assertEquals(PLUGIN_ID, metadata.pluginId());
        assertEquals(VERSION, metadata.version());
        assertEquals(PluginJarFixture.DEFAULT_CLASS, metadata.className());
        assertEquals(PluginJarFixture.DEFAULT_HOMEPAGE, metadata.homepage());
    }

    /**
     * Verifica a extração e a interpretação das dependências declaradas em
     * {@code plugin.dependencies}.
     *
     * O cenário gera um JAR com dependência obrigatória com versão mínima,
     * dependência opcional e dependência sem versão. O resultado esperado são três
     * dependências normalizadas, com versão {@code *} quando omitida e a marcação
     * correta de opcionalidade.
     */
    @Test
    void extractsDeclaredDependenciesFromDescriptor() throws IOException {
        Path jar = PluginJarFixture.writeInstallableJar(tempDir, "plugin-teste-1.0.0.jar",
                PLUGIN_ID, VERSION, PluginJarFixture.DEFAULT_HOMEPAGE,
                "base-plugin@>=1.0.0, plugin-opcional?, simples");

        PluginArtifactMetadata metadata = validator.validateDownloadedJar(jar, validRelease(jar));

        assertEquals(3, metadata.dependencies().size());
        assertEquals(new PluginArtifactMetadata.Dependency("base-plugin", ">=1.0.0", false),
                metadata.dependencies().get(0));
        assertEquals(new PluginArtifactMetadata.Dependency("plugin-opcional", "*", true),
                metadata.dependencies().get(1));
        assertEquals(new PluginArtifactMetadata.Dependency("simples", "*", false),
                metadata.dependencies().get(2));
    }

    /**
     * Verifica que um JAR sem homepage no descritor é aceito e que o metadado de
     * homepage resulta {@code null}.
     */
    @Test
    void acceptsJarWithoutHomepage() throws IOException {
        Path jar = PluginJarFixture.writeJar(tempDir, "plugin-teste-1.0.0.jar",
                PLUGIN_ID, VERSION, PluginJarFixture.DEFAULT_CLASS, null, true, true);

        PluginArtifactMetadata metadata = validator.validateDownloadedJar(jar, validRelease(jar));

        assertNull(metadata.homepage());
    }

    /**
     * Verifica que um arquivo que não é um ZIP/JAR válido é rejeitado com
     * {@link PluginUpdateErrorCode#INVALID_ARTIFACT}.
     */
    @Test
    void rejectsInvalidZipFile() throws IOException {
        Path jar = tempDir.resolve("invalid.jar");
        Files.writeString(jar, "isto não é um zip");

        PluginUpdateException ex = assertThrows(PluginUpdateException.class,
                () -> validator.validateDownloadedJar(jar, validRelease(jar)));
        assertEquals(PluginUpdateErrorCode.INVALID_ARTIFACT, ex.getErrorCode());
    }

    /**
     * Verifica que um JAR sem o descritor {@code plugin.properties} é rejeitado com
     * {@link PluginUpdateErrorCode#INVALID_ARTIFACT}.
     */
    @Test
    void rejectsJarWithoutPluginProperties() throws IOException {
        Path jar = PluginJarFixture.writeJar(tempDir, "sem-descriptor.jar",
                PLUGIN_ID, VERSION, PluginJarFixture.DEFAULT_CLASS, null, false, true);

        PluginUpdateException ex = assertThrows(PluginUpdateException.class,
                () -> validator.validateDownloadedJar(jar, validRelease(jar)));
        assertEquals(PluginUpdateErrorCode.INVALID_ARTIFACT, ex.getErrorCode());
    }

    /**
     * Verifica que um JAR cujo identificador diverge do release informado é rejeitado
     * com {@link PluginUpdateErrorCode#INVALID_ARTIFACT}.
     */
    @Test
    void rejectsPluginIdDivergentFromRelease() throws IOException {
        Path jar = PluginJarFixture.writeJar(tempDir, "id-divergente.jar",
                "outro-plugin", VERSION, PluginJarFixture.DEFAULT_CLASS, null, true, true);
        PluginRelease release = PluginJarFixture.release(jar, PLUGIN_ID, VERSION, DOWNLOAD_URL);

        PluginUpdateException ex = assertThrows(PluginUpdateException.class,
                () -> validator.validateDownloadedJar(jar, release));
        assertEquals(PluginUpdateErrorCode.INVALID_ARTIFACT, ex.getErrorCode());
    }

    /**
     * Verifica que um JAR cuja versão diverge do release informado é rejeitado com
     * {@link PluginUpdateErrorCode#INVALID_ARTIFACT}.
     */
    @Test
    void rejectsPluginVersionDivergentFromRelease() throws IOException {
        Path jar = PluginJarFixture.writeJar(tempDir, "versao-divergente.jar",
                PLUGIN_ID, "9.9.9", PluginJarFixture.DEFAULT_CLASS, null, true, true);
        PluginRelease release = PluginJarFixture.release(jar, PLUGIN_ID, VERSION, DOWNLOAD_URL);

        PluginUpdateException ex = assertThrows(PluginUpdateException.class,
                () -> validator.validateDownloadedJar(jar, release));
        assertEquals(PluginUpdateErrorCode.INVALID_ARTIFACT, ex.getErrorCode());
    }

    /**
     * Verifica que um JAR sem a entrada da classe principal declarada no descritor é
     * rejeitado com {@link PluginUpdateErrorCode#INVALID_ARTIFACT}.
     */
    @Test
    void rejectsJarWithMissingPluginClassEntry() throws IOException {
        Path jar = PluginJarFixture.writeJar(tempDir, "sem-classe.jar",
                PLUGIN_ID, VERSION, PluginJarFixture.DEFAULT_CLASS, null, true, false);

        PluginUpdateException ex = assertThrows(PluginUpdateException.class,
                () -> validator.validateDownloadedJar(jar, validRelease(jar)));
        assertEquals(PluginUpdateErrorCode.INVALID_ARTIFACT, ex.getErrorCode());
    }

    /**
     * Verifica que uma homepage com esquema HTTP no descritor é rejeitada com
     * {@link PluginUpdateErrorCode#INVALID_ARTIFACT}.
     */
    @Test
    void rejectsNonHttpsHomepage() throws IOException {
        Path jar = PluginJarFixture.writeJar(tempDir, "homepage-http.jar",
                PLUGIN_ID, VERSION, PluginJarFixture.DEFAULT_CLASS, "http://example.com/plugin", true, true);

        PluginUpdateException ex = assertThrows(PluginUpdateException.class,
                () -> validator.validateDownloadedJar(jar, validRelease(jar)));
        assertEquals(PluginUpdateErrorCode.INVALID_ARTIFACT, ex.getErrorCode());
    }

    /**
     * Verifica que uma divergência entre o SHA-256 esperado e o do JAR é rejeitada
     * com {@link PluginUpdateErrorCode#CHECKSUM_MISMATCH}.
     */
    @Test
    void rejectsDivergentChecksum() throws IOException {
        Path jar = PluginJarFixture.writeJar(tempDir, "plugin-teste-1.0.0.jar");
        PluginRelease release = PluginJarFixture.withSha(validRelease(jar), "0".repeat(64));

        PluginUpdateException ex = assertThrows(PluginUpdateException.class,
                () -> validator.validateDownloadedJar(jar, release));
        assertEquals(PluginUpdateErrorCode.CHECKSUM_MISMATCH, ex.getErrorCode());
    }

    /**
     * Verifica que um hash esperado com formato inválido é rejeitado como
     * {@link PluginUpdateErrorCode#CHECKSUM_MISMATCH}.
     */
    @Test
    void rejectsMalformedExpectedChecksum() throws IOException {
        Path jar = PluginJarFixture.writeJar(tempDir, "plugin-teste-1.0.0.jar");
        PluginRelease release = PluginJarFixture.withSha(validRelease(jar), "nao-e-sha");

        PluginUpdateException ex = assertThrows(PluginUpdateException.class,
                () -> validator.validateDownloadedJar(jar, release));
        assertEquals(PluginUpdateErrorCode.CHECKSUM_MISMATCH, ex.getErrorCode());
    }

    /**
     * Verifica que uma divergência entre o tamanho esperado e o do JAR é rejeitada
     * com {@link PluginUpdateErrorCode#SIZE_MISMATCH}.
     */
    @Test
    void rejectsDivergentSize() throws IOException {
        Path jar = PluginJarFixture.writeJar(tempDir, "plugin-teste-1.0.0.jar");
        PluginRelease release = PluginJarFixture.withSize(validRelease(jar), Files.size(jar) + 1);

        PluginUpdateException ex = assertThrows(PluginUpdateException.class,
                () -> validator.validateDownloadedJar(jar, release));
        assertEquals(PluginUpdateErrorCode.SIZE_MISMATCH, ex.getErrorCode());
    }

    /**
     * Verifica que um JAR maior que o limite configurado no validador é rejeitado
     * com {@link PluginUpdateErrorCode#SIZE_MISMATCH}.
     */
    @Test
    void rejectsJarAboveConfiguredLimit() throws IOException {
        Path jar = PluginJarFixture.writeJar(tempDir, "plugin-teste-1.0.0.jar");
        PluginRelease release = validRelease(jar);
        PluginArtifactValidator limited = new PluginArtifactValidator(Files.size(jar) - 1);

        PluginUpdateException ex = assertThrows(PluginUpdateException.class,
                () -> limited.validateDownloadedJar(jar, release));
        assertEquals(PluginUpdateErrorCode.SIZE_MISMATCH, ex.getErrorCode());
    }

    /**
     * Verifica que um JAR de backup cujos metadados conferem com o arquivo é aceito
     * e tem identificador e versão extraídos corretamente.
     */
    @Test
    void validatesMatchingBackupJar() throws IOException {
        Path jar = PluginJarFixture.writeJar(tempDir, "plugin-teste-1.0.0.jar");
        BackupInfo info = backupInfo(jar);

        PluginArtifactMetadata metadata = validator.validateBackupJar(jar, info);

        assertEquals(PLUGIN_ID, metadata.pluginId());
        assertEquals(VERSION, metadata.version());
    }

    /**
     * Verifica a rejeição de backups com hash ou tamanho divergentes: hash
     * diferente resulta em {@link PluginUpdateErrorCode#CHECKSUM_MISMATCH} e tamanho
     * diferente em {@link PluginUpdateErrorCode#SIZE_MISMATCH}.
     */
    @Test
    void rejectsBackupWithDivergentHashOrSize() throws IOException {
        Path jar = PluginJarFixture.writeJar(tempDir, "plugin-teste-1.0.0.jar");
        String hash = PluginArtifactValidator.sha256(jar);
        long size = Files.size(jar);

        BackupInfo badHash = new BackupInfo(PLUGIN_ID, VERSION, jar.getFileName().toString(), jar,
                "0".repeat(64), size, Instant.now(), jar.getFileName().toString());
        PluginUpdateException hashEx = assertThrows(PluginUpdateException.class,
                () -> validator.validateBackupJar(jar, badHash));
        assertEquals(PluginUpdateErrorCode.CHECKSUM_MISMATCH, hashEx.getErrorCode());

        BackupInfo badSize = new BackupInfo(PLUGIN_ID, VERSION, jar.getFileName().toString(), jar,
                hash, size + 1, Instant.now(), jar.getFileName().toString());
        PluginUpdateException sizeEx = assertThrows(PluginUpdateException.class,
                () -> validator.validateBackupJar(jar, badSize));
        assertEquals(PluginUpdateErrorCode.SIZE_MISMATCH, sizeEx.getErrorCode());
    }

    /**
     * Verifica que um JAR de backup cujo identificador no descritor diverge do
     * informado nos metadados é rejeitado com
     * {@link PluginUpdateErrorCode#INVALID_ARTIFACT}.
     */
    @Test
    void rejectsBackupJarWithDivergentDescriptorId() throws IOException {
        Path jar = PluginJarFixture.writeJar(tempDir, "plugin-teste-1.0.0.jar",
                "outro-plugin", VERSION, PluginJarFixture.DEFAULT_CLASS, null, true, true);
        BackupInfo info = backupInfo(jar);

        PluginUpdateException ex = assertThrows(PluginUpdateException.class,
                () -> validator.validateBackupJar(jar, info));
        assertEquals(PluginUpdateErrorCode.INVALID_ARTIFACT, ex.getErrorCode());
    }

    /**
     * Monta metadados {@link BackupInfo} válidos para o JAR informado, calculando
     * hash SHA-256 e tamanho reais.
     *
     * @param jar arquivo de backup a ser descrito
     * @return metadados compatíveis com o JAR
     * @throws IOException se ocorrer erro ao ler hash ou tamanho do arquivo
     */
    private BackupInfo backupInfo(Path jar) throws IOException {
        return new BackupInfo(
                PLUGIN_ID,
                VERSION,
                jar.getFileName().toString(),
                jar,
                PluginArtifactValidator.sha256(jar),
                Files.size(jar),
                Instant.parse("2026-12-15T12:00:00Z"),
                jar.getFileName().toString());
    }
}
