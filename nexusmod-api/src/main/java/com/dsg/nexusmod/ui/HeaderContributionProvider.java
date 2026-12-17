package com.dsg.nexusmod.ui;

import java.util.List;

import org.pf4j.ExtensionPoint;

/**
 * Ponto de extensão para plugins que contribuem componentes para o lado
 * direito do cabeçalho da aplicação.
 *
 * <p>O host chama {@link #headerContributions()} e, para cada
 * {@link HeaderContributionDefinition}, invoca a fábrica
 * ({@link HeaderContributionDefinition#factory()}) e adapta o objeto devolvido
 * para Swing — tipicamente um {@code JPanel} ou outro {@code Component},
 * exibido à direita do título do cabeçalho. Objetos que não sejam componentes
 * Swing são ignorados pelo host com registro em log. Ao desativar/remover o
 * plugin, o host remove as contribuições e invoca os disposers
 * correspondentes.</p>
 *
 * <p>Implementações devem devolver uma lista imutável ou uma cópia estável;
 * valores {@code null} devem ser evitados. A chamada pode ocorrer na thread de
 * interface, portanto não deve executar I/O pesado.</p>
 *
 * @see HeaderContributionDefinition
 * @see com.dsg.nexusmod.osgi.ExtensionPointRegistry
 */
public interface HeaderContributionProvider extends ExtensionPoint {

	/**
	 * Devolve as contribuições de cabeçalho oferecidas por este plugin.
	 *
	 * @return lista de definições de contribuições do cabeçalho; vazia se nenhuma
	 */
	List<HeaderContributionDefinition> headerContributions();
}
