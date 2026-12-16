package com.dsg.nexusmod.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Fallback local protegido: arquivo cifrado com AES-GCM e permissões
 * restritas ao dono. Nunca registra valores ou chaves em logs/exceções.
 */
public final class LocalProtectedSecretBackend implements SecretBackend {

	private static final String DATA_FILE = "secrets.dat";
	private static final String KEY_FILE = "secrets.key";
	private static final String TRANSFORMATION = "AES/GCM/NoPadding";
	private static final int IV_BYTES = 12;
	private static final int TAG_BITS = 128;
	private static final int KEY_BYTES = 32;

	private final Path directory;
	private final Path dataFile;
	private final Path keyFile;
	private final SecureRandom random = new SecureRandom();

	public LocalProtectedSecretBackend(Path directory) {
		if (directory == null) {
			throw new IllegalArgumentException("Diretório de segredos não informado");
		}
		this.directory = directory.toAbsolutePath().normalize();
		this.dataFile = this.directory.resolve(DATA_FILE);
		this.keyFile = this.directory.resolve(KEY_FILE);
	}

	@Override
	public String name() {
		return "local-protected";
	}

	@Override
	public boolean isAvailable() {
		return true;
	}

	@Override
	public synchronized Optional<String> read(String key) {
		requireKey(key);
		if (!Files.isRegularFile(dataFile) || !Files.isRegularFile(keyFile)) {
			return Optional.empty();
		}
		try {
			byte[] masterKey = Files.readAllBytes(keyFile);
			if (masterKey.length != KEY_BYTES) {
				return Optional.empty();
			}
			Map<String, String> stored = loadData();
			String encrypted = stored.get(key);
			if (encrypted == null) {
				return Optional.empty();
			}
			return Optional.of(decrypt(encrypted, masterKey, key));
		} catch (IOException | GeneralSecurityException | IllegalArgumentException ex) {
			return Optional.empty();
		}
	}

	@Override
	public synchronized void write(String key, String value) {
		requireKey(key);
		if (value == null) {
			throw new IllegalArgumentException("Segredo não informado");
		}
		try {
			ensureDirectory();
			byte[] masterKey = loadOrCreateMasterKey();
			Map<String, String> stored = Files.isRegularFile(dataFile) ? loadData() : new LinkedHashMap<>();
			stored.put(key, encrypt(value, masterKey, key));
			saveData(stored);
		} catch (IOException | GeneralSecurityException ex) {
			throw new IllegalStateException("Não foi possível gravar o segredo com segurança");
		}
	}

	@Override
	public synchronized boolean delete(String key) {
		requireKey(key);
		if (!Files.isRegularFile(dataFile)) {
			return false;
		}
		try {
			Map<String, String> stored = loadData();
			boolean removed = stored.remove(key) != null;
			if (removed) {
				saveData(stored);
			}
			return removed;
		} catch (IOException | IllegalArgumentException ex) {
			return false;
		}
	}

	private void ensureDirectory() throws IOException {
		if (!Files.isDirectory(directory)) {
			Files.createDirectories(directory);
			restrictPermissions(directory, "rwx------");
		}
	}

	private byte[] loadOrCreateMasterKey() throws IOException {
		if (Files.isRegularFile(keyFile)) {
			byte[] existing = Files.readAllBytes(keyFile);
			if (existing.length == KEY_BYTES) {
				return existing;
			}
		}
		byte[] key = new byte[KEY_BYTES];
		random.nextBytes(key);
		writeAtomically(keyFile, key);
		restrictPermissions(keyFile, "rw-------");
		return key;
	}

	private Map<String, String> loadData() throws IOException {
		Map<String, String> result = new LinkedHashMap<>();
		for (String line : Files.readAllLines(dataFile, StandardCharsets.UTF_8)) {
			if (line.isBlank()) {
				continue;
			}
			int tab = line.indexOf('\t');
			if (tab <= 0 || tab == line.length() - 1) {
				continue;
			}
			try {
				String key = new String(Base64.getDecoder().decode(line.substring(0, tab)),
						StandardCharsets.UTF_8);
				result.put(key, line.substring(tab + 1));
			} catch (IllegalArgumentException ex) {
				// linha corrompida é ignorada sem expor conteúdo
			}
		}
		return result;
	}

	private void saveData(Map<String, String> data) throws IOException {
		ensureDirectory();
		StringBuilder builder = new StringBuilder();
		for (Map.Entry<String, String> entry : data.entrySet()) {
			String encodedKey = Base64.getEncoder().encodeToString(
					entry.getKey().getBytes(StandardCharsets.UTF_8));
			builder.append(encodedKey).append('\t').append(entry.getValue()).append('\n');
		}
		writeAtomically(dataFile, builder.toString().getBytes(StandardCharsets.UTF_8));
		restrictPermissions(dataFile, "rw-------");
	}

	private void writeAtomically(Path target, byte[] content) throws IOException {
		Path temp = Files.createTempFile(directory, ".secret-", ".tmp");
		try {
			Files.write(temp, content, StandardOpenOption.TRUNCATE_EXISTING);
			restrictPermissions(temp, "rw-------");
			try {
				Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
			} catch (java.nio.file.AtomicMoveNotSupportedException ex) {
				Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
			}
		} finally {
			Files.deleteIfExists(temp);
		}
	}

	private static void restrictPermissions(Path path, String posix) {
		try {
			Files.setPosixFilePermissions(path, PosixFilePermissions.fromString(posix));
		} catch (UnsupportedOperationException | IOException ex) {
			try {
				path.toFile().setReadable(false, false);
				path.toFile().setWritable(false, false);
				path.toFile().setExecutable(false, false);
				path.toFile().setReadable(true, true);
				path.toFile().setWritable(true, true);
			} catch (RuntimeException ignored) {
				// melhor esforço em sistemas sem POSIX
			}
		}
	}

	private String encrypt(String value, byte[] masterKey, String key) throws GeneralSecurityException {
		byte[] iv = new byte[IV_BYTES];
		random.nextBytes(iv);
		Cipher cipher = Cipher.getInstance(TRANSFORMATION);
		cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(masterKey, "AES"),
				new GCMParameterSpec(TAG_BITS, iv));
		cipher.updateAAD(key.getBytes(StandardCharsets.UTF_8));
		byte[] ciphertext = cipher.doFinal(value.getBytes(StandardCharsets.UTF_8));
		byte[] payload = new byte[iv.length + ciphertext.length];
		System.arraycopy(iv, 0, payload, 0, iv.length);
		System.arraycopy(ciphertext, 0, payload, iv.length, ciphertext.length);
		return Base64.getEncoder().encodeToString(payload);
	}

	private String decrypt(String encoded, byte[] masterKey, String key)
			throws GeneralSecurityException, IOException {
		byte[] payload = Base64.getDecoder().decode(encoded);
		if (payload.length <= IV_BYTES) {
			throw new GeneralSecurityException("payload inválido");
		}
		byte[] iv = new byte[IV_BYTES];
		byte[] ciphertext = new byte[payload.length - IV_BYTES];
		System.arraycopy(payload, 0, iv, 0, IV_BYTES);
		System.arraycopy(payload, IV_BYTES, ciphertext, 0, ciphertext.length);
		Cipher cipher = Cipher.getInstance(TRANSFORMATION);
		cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(masterKey, "AES"),
				new GCMParameterSpec(TAG_BITS, iv));
		cipher.updateAAD(key.getBytes(StandardCharsets.UTF_8));
		return new String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8);
	}

	private static void requireKey(String key) {
		if (key == null || key.isBlank() || key.indexOf('\0') >= 0) {
			throw new IllegalArgumentException("Chave de segredo inválida");
		}
	}

	public Path directory() {
		return directory;
	}

	@Override
	public String toString() {
		return "LocalProtectedSecretBackend[directory=" + directory + "]";
	}
}
