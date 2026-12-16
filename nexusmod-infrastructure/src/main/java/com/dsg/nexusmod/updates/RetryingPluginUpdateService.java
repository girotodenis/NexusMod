package com.dsg.nexusmod.updates;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Decorator de {@link PluginUpdateService} com retry em falhas síncronas das
 * operações de atualização.
 *
 * <p>Envolve um {@link PluginUpdateService} real (tipicamente via
 * {@code DecoratorChain}) e repete operações que lançam exceção não verificada
 * de forma síncrona, até {@code maxAttempts} vezes. As operações retornam
 * {@link CompletableFuture}, portanto o retry cobre apenas a criação do
 * future; falhas assíncronas já são tratadas pelo serviço interno. Métodos de
 * leitura/observação ({@code statusOf}, {@code statuses}, {@code addListener},
 * {@code removeListener}, {@code rollbackVersions}) e ciclo de vida
 * ({@code start}, {@code close}) são repassados diretamente, sem retry.</p>
 */
public class RetryingPluginUpdateService implements PluginUpdateService {

	/** Logger de retry. */
	private static final Logger log = LoggerFactory.getLogger(RetryingPluginUpdateService.class);

	/** Serviço real que executa as operações. */
	private final PluginUpdateService delegate;
	/** Número máximo de tentativas (mínimo 1). */
	private final int maxAttempts;

	/**
	 * Cria o decorator com {@code maxAttempts} igual a 3.
	 *
	 * @param delegate serviço real a decorar
	 * @throws NullPointerException se {@code delegate} for nulo
	 */
	public RetryingPluginUpdateService(PluginUpdateService delegate) {
		this(delegate, 3);
	}

	/**
	 * Cria o decorator com número máximo de tentativas configurável.
	 *
	 * @param delegate    serviço real a decorar
	 * @param maxAttempts número máximo de tentativas (valores menores que 1
	 *                    são elevados a 1)
	 * @throws NullPointerException se {@code delegate} for nulo
	 */
	public RetryingPluginUpdateService(PluginUpdateService delegate, int maxAttempts) {
		this.delegate = Objects.requireNonNull(delegate, "delegate");
		this.maxAttempts = Math.max(1, maxAttempts);
	}

	/**
	 * Executa uma operação com retry em exceções não verificadas, registrando
	 * um aviso a cada falha intermediária e relançando a última exceção quando
	 * todas as tentativas se esgotam.
	 *
	 * @param operation nome da operação, usado em log e diagnósticos
	 * @param call      chamada a executar
	 * @param <T>       tipo do resultado
	 * @return resultado da chamada bem-sucedida
	 */
	private <T> T retry(String operation, java.util.function.Supplier<T> call) {
		RuntimeException last = null;
		for (int attempt = 1; attempt <= maxAttempts; attempt++) {
			try {
				return call.get();
			} catch (RuntimeException e) {
				last = e;
				if (attempt == maxAttempts) {
					break;
				}
				log.warn("Falha em {} (tentativa {}/{}): {}", operation, attempt, maxAttempts, e.getMessage());
			}
		}
		throw last;
	}

	/**
	 * Repassa a URL padrão do catálogo ao serviço real, sem retry.
	 *
	 * @return URL padrão do catálogo
	 */
	@Override
	public String defaultCatalogUrl() {
		return delegate.defaultCatalogUrl();
	}

	/**
	 * Repassa a URL efetiva do catálogo ao serviço real, sem retry.
	 *
	 * @return URL efetiva do catálogo
	 */
	@Override
	public String getCatalogUrl() {
		return delegate.getCatalogUrl();
	}

	/**
	 * Define a URL do catálogo com retry em falhas síncronas.
	 *
	 * @param url nova URL do catálogo
	 */
	@Override
	public void setCatalogUrl(String url) {
		retry("setCatalogUrl", () -> {
			delegate.setCatalogUrl(url);
			return null;
		});
	}

	/**
	 * Inicia o serviço real (agendamento e/ou verificação inicial), sem retry.
	 */
	@Override
	public void start() {
		delegate.start();
	}

	/**
	 * Dispara a verificação de atualizações com retry em falhas síncronas.
	 *
	 * @param manual indica se a verificação foi solicitada manualmente pelo
	 *               usuário
	 * @return future que representa a verificação
	 */
	@Override
	public CompletableFuture<Void> checkForUpdates(boolean manual) {
		return retry("checkForUpdates", () -> delegate.checkForUpdates(manual));
	}

	/**
	 * Consulta o status atual de um plugin no serviço real, sem retry.
	 *
	 * @param pluginId id do plugin
	 * @return status atual ou {@code null}
	 */
	@Override
	public PluginUpdateStatus statusOf(String pluginId) {
		return delegate.statusOf(pluginId);
	}

	/**
	 * Consulta todos os status publicados no serviço real, sem retry.
	 *
	 * @return mapa de status por id de plugin
	 */
	@Override
	public Map<String, PluginUpdateStatus> statuses() {
		return delegate.statuses();
	}

	/**
	 * Registra um listener de mudanças de status no serviço real, sem retry.
	 *
	 * @param listener consumidor de status
	 */
	@Override
	public void addListener(Consumer<PluginUpdateStatus> listener) {
		delegate.addListener(listener);
	}

	/**
	 * Remove um listener previamente registrado, sem retry.
	 *
	 * @param listener consumidor a remover
	 */
	@Override
	public void removeListener(Consumer<PluginUpdateStatus> listener) {
		delegate.removeListener(listener);
	}

	/**
	 * Inicia a atualização de um plugin com retry em falhas síncronas.
	 *
	 * @param pluginId id do plugin a atualizar
	 * @param progress consumidor de progresso de download
	 * @return future da operação de atualização
	 */
	@Override
	public CompletableFuture<Void> update(String pluginId, Consumer<DownloadProgress> progress) {
		return retry("update", () -> delegate.update(pluginId, progress));
	}

	/**
	 * Inicia a instalação de um plugin com retry em falhas síncronas.
	 *
	 * @param pluginId id do plugin a instalar
	 * @param progress consumidor de progresso de download
	 * @return future da operação de instalação
	 */
	@Override
	public CompletableFuture<Void> install(String pluginId, Consumer<DownloadProgress> progress) {
		return retry("install", () -> delegate.install(pluginId, progress));
	}

	/**
	 * Inicia o rollback de um plugin para uma versão de backup com retry em
	 * falhas síncronas.
	 *
	 * @param pluginId      id do plugin
	 * @param targetVersion versão de backup a restaurar
	 * @return future da operação de rollback
	 */
	@Override
	public CompletableFuture<Void> rollback(String pluginId, String targetVersion) {
		return retry("rollback", () -> delegate.rollback(pluginId, targetVersion));
	}

	/**
	 * Lista as versões de rollback disponíveis no serviço real, sem retry.
	 *
	 * @param pluginId id do plugin
	 * @return versões restauráveis
	 */
	@Override
	public List<String> rollbackVersions(String pluginId) {
		return delegate.rollbackVersions(pluginId);
	}

	/**
	 * Fecha o serviço real, liberando agendamento e recursos, sem retry.
	 */
	@Override
	public void close() {
		delegate.close();
	}
}
