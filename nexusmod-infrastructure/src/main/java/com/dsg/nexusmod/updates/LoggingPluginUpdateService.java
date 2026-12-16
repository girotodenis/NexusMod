package com.dsg.nexusmod.updates;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Decorator de {@link PluginUpdateService} que registra em log o início, o
 * término e as falhas das operações de verificação, atualização, instalação e
 * rollback de plugins.
 *
 * <p>Na cadeia montada pela fábrica do serviço, a ordem é
 * {@code RetryingPluginUpdateService -> LoggingPluginUpdateService -> DefaultPluginUpdateService}.
 * Todas as chamadas são encaminhadas ao delegate sem alterar o contrato; os
 * {@link CompletableFuture}s retornados são observados com
 * {@code whenComplete} para logar a conclusão assíncrona sem bloquear o thread
 * chamador nem a EDT do Swing. Nenhuma operação de rede ou de arquivo acontece
 * nesta classe.</p>
 */
public class LoggingPluginUpdateService implements PluginUpdateService {

	private static final Logger log = LoggerFactory.getLogger(LoggingPluginUpdateService.class);

	/** Serviço real que executa as operações registradas por este decorator. */
	private final PluginUpdateService delegate;

	/**
	 * Cria o decorator sobre o serviço real.
	 *
	 * @param delegate serviço a ser envolvido; não pode ser nulo
	 * @throws IllegalArgumentException se {@code delegate} for nulo
	 */
	public LoggingPluginUpdateService(PluginUpdateService delegate) {
		if (delegate == null) {
			throw new IllegalArgumentException("delegate não pode ser nulo");
		}
		this.delegate = delegate;
	}

	/**
	 * Retorna a URL padrão do catálogo configurada no delegate.
	 *
	 * @return URL padrão do catálogo
	 */
	@Override
	public String defaultCatalogUrl() {
		return delegate.defaultCatalogUrl();
	}

	/**
	 * Retorna a URL efetiva do catálogo atualmente configurada.
	 *
	 * @return URL do catálogo
	 */
	@Override
	public String getCatalogUrl() {
		return delegate.getCatalogUrl();
	}

	/**
	 * Atualiza a URL do catálogo registrando o valor solicitado, o sucesso e
	 * eventuais falhas de validação ou persistência.
	 *
	 * @param url nova URL do catálogo
	 * @throws RuntimeException relançada do delegate em caso de URL inválida ou
	 *         falha ao persistir a configuração
	 */
	@Override
	public void setCatalogUrl(String url) {
		log.info("Atualizando URL do catálogo de plugins: {}", url);
		try {
			delegate.setCatalogUrl(url);
			log.info("URL do catálogo de plugins atualizada");
		} catch (RuntimeException e) {
			log.error("Falha ao atualizar URL do catálogo de plugins", e);
			throw e;
		}
	}

	/**
	 * Inicia o agendamento das verificações automáticas no delegate.
	 */
	@Override
	public void start() {
		log.info("Iniciando serviço de atualização de plugins");
		delegate.start();
	}

	/**
	 * Solicita uma verificação do catálogo e observa assincronamente sua
	 * conclusão para registrar sucesso ou erro.
	 *
	 * @param manual {@code true} quando a verificação foi disparada pelo
	 *        usuário; {@code false} para verificações automáticas
	 * @return o {@link CompletableFuture} compartilhado devolvido pelo
	 *         delegate, ou {@code null} se o delegate retornar {@code null}
	 */
	@Override
	public CompletableFuture<Void> checkForUpdates(boolean manual) {
		log.info("Verificação de atualizações iniciada (manual={})", manual);
		CompletableFuture<Void> future = delegate.checkForUpdates(manual);
		if (future != null) {
			future.whenComplete((ignored, error) -> {
				if (error != null) {
					log.warn("Verificação de atualizações falhou (manual={}): {}", manual, error.getMessage());
				} else {
					log.info("Verificação de atualizações concluída (manual={})", manual);
				}
			});
		}
		return future;
	}

	/**
	 * Consulta o status de atualização de um plugin no delegate.
	 *
	 * @param pluginId identificador do plugin
	 * @return status atual ou {@code null} se desconhecido
	 */
	@Override
	public PluginUpdateStatus statusOf(String pluginId) {
		return delegate.statusOf(pluginId);
	}

	/**
	 * Retorna o mapa com todos os status conhecidos no delegate.
	 *
	 * @return status indexados pelo identificador do plugin
	 */
	@Override
	public Map<String, PluginUpdateStatus> statuses() {
		return delegate.statuses();
	}

	/**
	 * Registra um ouvinte de mudanças de status no delegate.
	 *
	 * @param listener consumidor notificado a cada status publicado
	 */
	@Override
	public void addListener(Consumer<PluginUpdateStatus> listener) {
		delegate.addListener(listener);
	}

	/**
	 * Remove um ouvinte previamente registrado no delegate.
	 *
	 * @param listener consumidor a remover
	 */
	@Override
	public void removeListener(Consumer<PluginUpdateStatus> listener) {
		delegate.removeListener(listener);
	}

	/**
	 * Inicia a atualização assíncrona de um plugin registrando o início e o
	 * resultado da operação.
	 *
	 * @param pluginId identificador do plugin a atualizar
	 * @param progress consumidor opcional de progresso de download
	 * @return future concluído quando a atualização termina ou falha
	 */
	@Override
	public CompletableFuture<Void> update(String pluginId, Consumer<DownloadProgress> progress) {
		log.info("Atualização do plugin {} iniciada", pluginId);
		return track(delegate.update(pluginId, progress), "atualização", pluginId);
	}

	/**
	 * Inicia a instalação assíncrona de um plugin ainda não instalado,
	 * registrando o início e o resultado da operação.
	 *
	 * @param pluginId identificador do plugin a instalar
	 * @param progress consumidor opcional de progresso de download
	 * @return future concluído quando a instalação termina ou falha
	 */
	@Override
	public CompletableFuture<Void> install(String pluginId, Consumer<DownloadProgress> progress) {
		log.info("Instalação do plugin {} iniciada", pluginId);
		return track(delegate.install(pluginId, progress), "instalação", pluginId);
	}

	/**
	 * Inicia o rollback assíncrono de um plugin para uma versão de backup,
	 * registrando o início e o resultado da operação.
	 *
	 * @param pluginId identificador do plugin
	 * @param targetVersion versão de destino disponível em backup
	 * @return future concluído quando o rollback termina ou falha
	 */
	@Override
	public CompletableFuture<Void> rollback(String pluginId, String targetVersion) {
		log.info("Rollback do plugin {} para {} iniciado", pluginId, targetVersion);
		return track(delegate.rollback(pluginId, targetVersion), "rollback", pluginId);
	}

	/**
	 * Lista as versões de backup disponíveis para rollback no delegate.
	 *
	 * @param pluginId identificador do plugin
	 * @return versões de backup em ordem decrescente de SemVer
	 */
	@Override
	public List<String> rollbackVersions(String pluginId) {
		return delegate.rollbackVersions(pluginId);
	}

	/**
	 * Encerra o serviço delegate, registrando o encerramento.
	 */
	@Override
	public void close() {
		log.info("Encerrando serviço de atualização de plugins");
		delegate.close();
	}

	/**
	 * Anexa um observador ao future para registrar sucesso ou falha da operação
	 * sem bloquear o chamador.
	 *
	 * @param future future retornado pelo delegate, possivelmente {@code null}
	 * @param operation nome da operação para compor a mensagem de log
	 * @param pluginId identificador do plugin afetado
	 * @return o mesmo future (ou {@code null} se a entrada for nula)
	 */
	private static CompletableFuture<Void> track(CompletableFuture<Void> future, String operation, String pluginId) {
		if (future == null) {
			return null;
		}
		return future.whenComplete((ignored, error) -> {
			if (error != null) {
				log.warn("Falha na {} do plugin {}: {}", operation, pluginId, error.getMessage());
			} else {
				log.info("{} do plugin {} concluída", operation, pluginId);
			}
		});
	}
}
