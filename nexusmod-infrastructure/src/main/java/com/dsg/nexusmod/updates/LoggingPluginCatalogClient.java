package com.dsg.nexusmod.updates;

import java.net.http.HttpClient;
import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Camada de observabilidade para {@link PluginCatalogClient} que registra em
 * log o início, o sucesso e as falhas da busca do catálogo.
 *
 * <p>Faz parte da cadeia padrão de clientes
 * {@code RetryingPluginCatalogClient -> LoggingPluginCatalogClient -> PluginCatalogClient}.
 * Diferentemente de um decorator por composição, esta classe estende
 * diretamente {@link PluginCatalogClient} e delega o comportamento real aos
 * construtores e métodos da superclasse, apenas envolvendo {@link #fetch()}
 * com mensagens de log via SLF4J. O {@link RetryingPluginCatalogClient} usa
 * esse tipo para obter rastreabilidade sem alterar timeouts, validações de
 * segurança ou cache {@code ETag}.</p>
 */
public class LoggingPluginCatalogClient extends PluginCatalogClient {

	private static final Logger log = LoggerFactory.getLogger(LoggingPluginCatalogClient.class);

	/**
	 * Cria o cliente com as configurações padrão de timeout, limite de corpo e
	 * política HTTPS.
	 *
	 * @param settings configurações do serviço de atualização, incluindo URL do
	 *        catálogo e ETag persistido
	 * @see PluginCatalogClient#PluginCatalogClient(PluginUpdateSettings)
	 */
	public LoggingPluginCatalogClient(PluginUpdateSettings settings) {
		super(settings);
	}

	/**
	 * Cria o cliente reutilizando um {@link HttpClient} fornecido pelo chamador.
	 *
	 * @param settings configurações do serviço de atualização
	 * @param httpClient cliente HTTP a ser usado nas requisições
	 * @see PluginCatalogClient#PluginCatalogClient(PluginUpdateSettings, HttpClient)
	 */
	public LoggingPluginCatalogClient(PluginUpdateSettings settings, HttpClient httpClient) {
		super(settings, httpClient);
	}

	/**
	 * Cria o cliente com parâmetros explícitos de timeout, limite de corpo e
	 * permissão de HTTP local.
	 *
	 * @param settings configurações do serviço de atualização
	 * @param httpClient cliente HTTP a ser usado nas requisições
	 * @param requestTimeout timeout por requisição
	 * @param maxBodyBytes limite máximo de bytes aceito no corpo das respostas
	 * @param allowInsecureHttp {@code true} para permitir HTTP apenas em
	 *        loopback, usado em testes locais
	 */
	public LoggingPluginCatalogClient(PluginUpdateSettings settings, HttpClient httpClient,
			Duration requestTimeout, int maxBodyBytes, boolean allowInsecureHttp) {
		super(settings, httpClient, requestTimeout, maxBodyBytes, allowInsecureHttp);
	}

	/**
	 * Consulta o catálogo registrando início, quantidade de entradas obtidas e
	 * falhas.
	 *
	 * <p>Delega para {@link PluginCatalogClient#fetch()}, incluindo o cache
	 * {@code ETag} e a validação de schema; em qualquer
	 * {@link RuntimeException} registra um aviso e relança a mesma exceção sem
	 * alterar o contrato.</p>
	 *
	 * @return catálogo resolvido com os releases dos plugins
	 * @throws RuntimeException relançada de {@code super.fetch()} em caso de
	 *         falha de rede, validação ou limite de tamanho
	 */
	@Override
	public PluginCatalog fetch() {
		log.info("Consultando catálogo de plugins");
		try {
			PluginCatalog catalog = super.fetch();
			log.info("Catálogo consultado com {} entradas", catalog.releases().size());
			return catalog;
		} catch (RuntimeException e) {
			log.warn("Falha ao consultar catálogo de plugins: {}", e.getMessage());
			throw e;
		}
	}
}
