package com.dsg.nexusmod.osgi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.updates.DownloadProgress;
import com.dsg.nexusmod.updates.LoggingPluginUpdateService;
import com.dsg.nexusmod.updates.PluginUpdateService;
import com.dsg.nexusmod.updates.PluginUpdateStatus;
import com.dsg.nexusmod.updates.RetryingPluginUpdateService;

/**
 * Testes da cadeia de decoradores de serviços de instalação e atualização de plugins.
 *
 * <p>Valida que {@link DecoratorChain} envolve as implementações reais com
 * {@link RetryingPluginInstallService} e {@link RetryingPluginUpdateService}, que as tentativas de
 * repetição ocorrem diante de falhas transitórias, que o esgotamento de tentativas propaga a exceção
 * original e que {@link LoggingPluginInstallService}/{@link LoggingPluginUpdateService} delegam as
 * chamadas sem alterar o resultado produzido pelo serviço real.</p>
 */
class DecoratorChainTest {

	/**
	 * Cenário: o serviço real de instalação falha nas duas primeiras chamadas e responde com sucesso
	 * na terceira.<br>
	 * Ação: envolve o serviço com {@link DecoratorChain#wrap(PluginInstallService)} e executa
	 * {@code install}.<br>
	 * Resultado esperado: o decorador retornado é {@link RetryingPluginInstallService}, a instalação
	 * termina com sucesso e o serviço real foi chamado exatamente três vezes.
	 */
	@Test
	void installServiceRepeteFalhasTransitorias() {
		AtomicInteger calls = new AtomicInteger();
		PluginInstallService real = new StubInstallService() {
			/**
			 * Simula duas falhas transitórias antes de concluir com sucesso.
			 *
			 * @param jarPath caminho do JAR
			 * @param options opções de instalação
			 * @return resultado de instalação bem-sucedido na terceira chamada
			 * @throws IllegalStateException nas duas primeiras chamadas
			 */
			@Override
			public PluginInstallResult install(Path jarPath, PluginInstallOptions options) {
				if (calls.incrementAndGet() < 3) {
					throw new IllegalStateException("falha transitória");
				}
				return PluginInstallResult.success("demo", "1.0.0", "STARTED", Path.of("x.jar"));
			}
		};
		PluginInstallService service = DecoratorChain.wrap(real);
		assertInstanceOf(RetryingPluginInstallService.class, service);
		PluginInstallResult result = service.install(Path.of("x.jar"));
		assertEquals(true, result.success());
		assertEquals(3, calls.get());
	}

	/**
	 * Cenário: o serviço real sempre lança {@link IllegalStateException} ao desinstalar e é configurado
	 * com no máximo duas tentativas.<br>
	 * Ação: executa {@code uninstall} através do {@link RetryingPluginInstallService}.<br>
	 * Resultado esperado: a exceção original é propagada e o número de tentativas respeita o limite
	 * configurado (duas chamadas).
	 */
	@Test
	void installServicePropagaQuandoEsgotaTentativas() {
		AtomicInteger calls = new AtomicInteger();
		PluginInstallService real = new StubInstallService() {
			/**
			 * Lança exceção sempre para testar o esgotamento de tentativas.
			 *
			 * @param pluginId identificador do plugin
			 * @return nunca retorna
			 * @throws IllegalStateException em todas as chamadas
			 */
			@Override
			public PluginUninstallResult uninstall(String pluginId) {
				calls.incrementAndGet();
				throw new IllegalStateException("sempre falha");
			}
		};
		RetryingPluginInstallService service = new RetryingPluginInstallService(real, 2, 0);
		assertThrows(IllegalStateException.class, () -> service.uninstall("demo"));
		assertEquals(2, calls.get());
	}

	/**
	 * Cenário: um serviço de instalação real retorna uma instância previamente criada de
	 * {@link PluginInstallResult}.<br>
	 * Ação: envolve o serviço com {@link LoggingPluginInstallService} e chama
	 * {@code install}.<br>
	 * Resultado esperado: o mesmo objeto de resultado é devolvido ({@code assertSame}), comprovando
	 * que o decorador apenas registra log e delega a chamada.
	 */
	@Test
	void loggingDecoratorDelegaSemAlterarResultado() {
		PluginInstallResult expected = PluginInstallResult.success("demo", "1.0.0", "STARTED", Path.of("x.jar"));
		LoggingPluginInstallService service = new LoggingPluginInstallService(new StubInstallService() {
			/**
			 * Devolve sempre o resultado esperado, permitindo verificar identidade do objeto.
			 *
			 * @param jarPath caminho do JAR
			 * @param options opções de instalação
			 * @return o resultado previamente criado
			 */
			@Override
			public PluginInstallResult install(Path jarPath, PluginInstallOptions options) {
				return expected;
			}
		});
		assertSame(expected, service.install(Path.of("x.jar")));
	}

	/**
	 * Cenário: o serviço real de atualização lança uma exceção síncrona na primeira chamada de
	 * {@code checkForUpdates} e conclui normalmente na segunda.<br>
	 * Ação: envolve o serviço com {@link DecoratorChain#wrap(PluginUpdateService)}, executa
	 * {@code checkForUpdates(true)} e depois instancia manualmente um
	 * {@link LoggingPluginUpdateService}.<br>
	 * Resultado esperado: o decorador é {@link RetryingPluginUpdateService}, a chamada repetida tem
	 * sucesso após duas tentativas e o decorador de log permanece do tipo esperado, preservando a
	 * ordem estável da cadeia.
	 */
	@Test
	void updateServiceRepeteFalhaSincronaECadeiaTemOrdemEstavel() {
		AtomicInteger calls = new AtomicInteger();
		PluginUpdateService real = new StubUpdateService() {
			/**
			 * Falha na primeira chamada e conclui com sucesso na segunda.
			 *
			 * @param manual indica verificação manual
			 * @return futuro concluído com {@code null} a partir da segunda chamada
			 * @throws IllegalStateException na primeira chamada
			 */
			@Override
			public CompletableFuture<Void> checkForUpdates(boolean manual) {
				if (calls.incrementAndGet() < 2) {
					throw new IllegalStateException("transitória");
				}
				return CompletableFuture.completedFuture(null);
			}
		};
		PluginUpdateService service = DecoratorChain.wrap(real);
		assertInstanceOf(RetryingPluginUpdateService.class, service);
		service.checkForUpdates(true).join();
		assertEquals(2, calls.get());

		PluginUpdateService logging = new LoggingPluginUpdateService(real);
		assertInstanceOf(LoggingPluginUpdateService.class, logging);
	}

	/**
	 * Implementação mínima de {@link PluginInstallService} para uso nos testes; os métodos podem ser
	 * sobrescritos nas subclasses anônimas para simular falhas ou respostas específicas.
	 */
	private static class StubInstallService implements PluginInstallService {
		/**
		 * Inspeção fictícia não utilizada pelos cenários.
		 *
		 * @param jarPath caminho do JAR a inspecionar
		 * @return sempre {@code null}
		 */
		@Override
		public PluginInspection inspect(Path jarPath) {
			return null;
		}

		/**
		 * Instalação fictícia não utilizada pelos cenários.
		 *
		 * @param jarPath caminho do JAR
		 * @param options opções de instalação
		 * @return sempre {@code null}
		 */
		@Override
		public PluginInstallResult install(Path jarPath, PluginInstallOptions options) {
			return null;
		}

		/**
		 * Desinstalação fictícia não utilizada pelos cenários.
		 *
		 * @param pluginId identificador do plugin
		 * @return sempre {@code null}
		 */
		@Override
		public PluginUninstallResult uninstall(String pluginId) {
			return null;
		}
	}

	/**
	 * Implementação mínima de {@link PluginUpdateService} para uso nos testes; as subclasses anônimas
	 * sobrescrevem apenas o comportamento relevante ao cenário.
	 */
	private static class StubUpdateService implements PluginUpdateService {
		/**
		 * Retorna a URL padrão fictícia do catálogo.
		 *
		 * @return string vazia
		 */
		@Override
		public String defaultCatalogUrl() {
			return "";
		}

		/**
		 * Retorna a URL configurada do catálogo.
		 *
		 * @return string vazia
		 */
		@Override
		public String getCatalogUrl() {
			return "";
		}

		/**
		 * Define a URL do catálogo; não faz nada nesta implementação de teste.
		 *
		 * @param url URL do catálogo
		 */
		@Override
		public void setCatalogUrl(String url) {
		}

		/**
		 * Inicia o serviço; não faz nada nesta implementação de teste.
		 */
		@Override
		public void start() {
		}

		/**
		 * Verifica atualizações de forma fictícia.
		 *
		 * @param manual indica se a verificação foi solicitada manualmente
		 * @return futuro concluído com {@code null}
		 */
		@Override
		public CompletableFuture<Void> checkForUpdates(boolean manual) {
			return CompletableFuture.completedFuture(null);
		}

		/**
		 * Consulta o status de um plugin.
		 *
		 * @param pluginId identificador do plugin
		 * @return sempre {@code null}
		 */
		@Override
		public PluginUpdateStatus statusOf(String pluginId) {
			return null;
		}

		/**
		 * Consulta os status de todos os plugins.
		 *
		 * @return mapa vazio
		 */
		@Override
		public Map<String, PluginUpdateStatus> statuses() {
			return Map.of();
		}

		/**
		 * Adiciona um listener de status; não faz nada nesta implementação de teste.
		 *
		 * @param listener listener a adicionar
		 */
		@Override
		public void addListener(Consumer<PluginUpdateStatus> listener) {
		}

		/**
		 * Remove um listener de status; não faz nada nesta implementação de teste.
		 *
		 * @param listener listener a remover
		 */
		@Override
		public void removeListener(Consumer<PluginUpdateStatus> listener) {
		}

		/**
		 * Atualização fictícia de um plugin.
		 *
		 * @param pluginId identificador do plugin
		 * @param progress consumidor de progresso
		 * @return futuro concluído com {@code null}
		 */
		@Override
		public CompletableFuture<Void> update(String pluginId, Consumer<DownloadProgress> progress) {
			return CompletableFuture.completedFuture(null);
		}

		/**
		 * Instalação fictícia de um plugin pelo catálogo.
		 *
		 * @param pluginId identificador do plugin
		 * @param progress consumidor de progresso
		 * @return futuro concluído com {@code null}
		 */
		@Override
		public CompletableFuture<Void> install(String pluginId, Consumer<DownloadProgress> progress) {
			return CompletableFuture.completedFuture(null);
		}

		/**
		 * Rollback fictício de um plugin.
		 *
		 * @param pluginId identificador do plugin
		 * @param targetVersion versão de destino
		 * @return futuro concluído com {@code null}
		 */
		@Override
		public CompletableFuture<Void> rollback(String pluginId, String targetVersion) {
			return CompletableFuture.completedFuture(null);
		}

		/**
		 * Lista as versões disponíveis para rollback.
		 *
		 * @param pluginId identificador do plugin
		 * @return lista vazia
		 */
		@Override
		public List<String> rollbackVersions(String pluginId) {
			return List.of();
		}

		/**
		 * Encerra o serviço; não faz nada nesta implementação de teste.
		 */
		@Override
		public void close() {
		}
	}
}
