package com.dsg.nexusmod.ui;

import java.util.List;

import org.pf4j.ExtensionPoint;

/**
 * Ponto de extensão para plugins que contribuem ações no rodapé.
 *
 * <p>O host chama {@link #footerActions()} uma vez (ou sempre que precisar
 * atualizar o rodapé) e registra cada {@link FooterActionDefinition} exibida na
 * barra inferior da janela. Ao desativar/remover o plugin, o host limpa as
 * ações contribuídas.</p>
 *
 * @see FooterActionDefinition
 * @see com.dsg.nexusmod.osgi.ExtensionPointRegistry
 */
public interface FooterActionProvider extends ExtensionPoint {

	/**
	 * Devolve as ações de rodapé contribuídas por este plugin.
	 *
	 * <p>Implementações devem devolver uma lista imutável ou uma cópia estável;
	 * valores {@code null} devem ser evitados. A chamada pode ocorrer na thread
	 * de interface, portanto não deve executar I/O pesado.</p>
	 *
	 * @return lista de definições de ações do rodapé; vazia se nenhuma
	 */
	List<FooterActionDefinition> footerActions();
}
