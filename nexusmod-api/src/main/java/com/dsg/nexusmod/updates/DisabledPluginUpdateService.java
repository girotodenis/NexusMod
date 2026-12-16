package com.dsg.nexusmod.updates;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * Implementação neutra usada quando o host ainda não montou o serviço de
 * atualização, mantendo os getters de {@code PluginServices} não-nulos.
 *
 * <p>Simula ausência de atualizações: o catálogo é vazio, não há status nem
 * listeners, e as operações de atualização/instalação/rollback retornam
 * {@link java.util.concurrent.CompletableFuture} concluído com falha
 * ({@link PluginUpdateException} com
 * {@link PluginUpdateErrorCode#UPDATE_NOT_AVAILABLE}). É injetada por
 * {@link com.dsg.nexusmod.osgi.PluginServices#updates()} enquanto o serviço
 * real não é configurado (por exemplo, em testes ou inicialização tardia).</p>
 *
 * @see PluginUpdateService
 * @see PluginUpdateException
 */
public final class DisabledPluginUpdateService implements PluginUpdateService {

	/**
	 * Retorna a URL padrão do catálogo; serviço desabilitado devolve vazio.
	 *
	 * @return string vazia
	 */
	@Override
	public String defaultCatalogUrl() {
		return "";
	}

	/**
	 * Retorna a URL do catálogo configurada; sempre vazia neste serviço.
	 *
	 * @return string vazia
	 */
	@Override
	public String getCatalogUrl() {
		return "";
	}

	/**
	 * Ignora a configuração de URL do catálogo.
	 *
	 * @param url URL do catálogo (ignorada)
	 */
	@Override
	public void setCatalogUrl(String url) {
	}

	/**
	 * Não inicia nenhuma verificação periódica.
	 */
	@Override
	public void start() {
	}

	/**
	 * Não verifica atualizações e retorna um futuro concluído com sucesso.
	 *
	 * @param manual indicador de verificação manual (ignorado)
	 * @return futuro concluído sem resultado
	 */
	@Override
	public CompletableFuture<Void> checkForUpdates(boolean manual) {
		return CompletableFuture.completedFuture(null);
	}

	/**
	 * Não há status disponível; sempre devolve {@code null}.
	 *
	 * @param pluginId identificador do plugin
	 * @return {@code null}
	 */
	@Override
	public PluginUpdateStatus statusOf(String pluginId) {
		return null;
	}

	/**
	 * Não há status de plugins; devolve mapa vazio.
	 *
	 * @return mapa imutável vazio
	 */
	@Override
	public Map<String, PluginUpdateStatus> statuses() {
		return Map.of();
	}

	/**
	 * Ignora o registro de listener, pois não há eventos de status.
	 *
	 * @param listener listener ignorado
	 */
	@Override
	public void addListener(Consumer<PluginUpdateStatus> listener) {
	}

	/**
	 * Ignora a remoção de listener.
	 *
	 * @param listener listener ignorado
	 */
	@Override
	public void removeListener(Consumer<PluginUpdateStatus> listener) {
	}

	/**
	 * Falha a atualização com {@link PluginUpdateErrorCode#UPDATE_NOT_AVAILABLE}.
	 *
	 * @param pluginId identificador do plugin
	 * @param progress consumidor ignorado de progresso
	 * @return futuro concluído excepcionalmente com {@link PluginUpdateException}
	 */
	@Override
	public CompletableFuture<Void> update(String pluginId, Consumer<DownloadProgress> progress) {
		return failed();
	}

	/**
	 * Falha a instalação com {@link PluginUpdateErrorCode#UPDATE_NOT_AVAILABLE}.
	 *
	 * @param pluginId identificador do plugin
	 * @param progress consumidor ignorado de progresso
	 * @return futuro concluído excepcionalmente com {@link PluginUpdateException}
	 */
	@Override
	public CompletableFuture<Void> install(String pluginId, Consumer<DownloadProgress> progress) {
		return failed();
	}

	/**
	 * Falha o rollback com {@link PluginUpdateErrorCode#UPDATE_NOT_AVAILABLE}.
	 *
	 * @param pluginId      identificador do plugin
	 * @param targetVersion versão alvo do rollback
	 * @return futuro concluído excepcionalmente com {@link PluginUpdateException}
	 */
	@Override
	public CompletableFuture<Void> rollback(String pluginId, String targetVersion) {
		return failed();
	}

	/**
	 * Não há versões disponíveis para rollback.
	 *
	 * @param pluginId identificador do plugin
	 * @return lista imutável vazia
	 */
	@Override
	public List<String> rollbackVersions(String pluginId) {
		return List.of();
	}

	/**
	 * Não há recursos a liberar.
	 */
	@Override
	public void close() {
	}

	/**
	 * Cria um futuro concluído com falha indicando serviço indisponível.
	 *
	 * @return futuro excepcional com {@link PluginUpdateException}
	 */
	private static CompletableFuture<Void> failed() {
		return CompletableFuture.failedFuture(new PluginUpdateException(
				PluginUpdateErrorCode.UPDATE_NOT_AVAILABLE, "Serviço de atualização indisponível"));
	}
}
