package com.dsg.ui.controller;

/**
 * Contrato mínimo de uma ação executável no sistema.
 *
 * <p>Uma ação encapsula uma operação disparada normalmente por interação do
 * usuário em componentes de interface (botões, itens de menu). A implementação
 * base recomendada é {@link AbstractAction}, que adiciona hooks de
 * pré/pós-processamento e tratamento de falha via Template Method.</p>
 *
 * <p>O método {@link #executar()} é invocado pelo {@link ActionDispatcher}
 * durante o despacho de um {@link java.awt.event.ActionEvent}, ou seja, na
 * EDT do Swing. Operações demoradas devem ser delegadas a threads de fundo.</p>
 *
 * @see AbstractAction
 * @see ActionDispatcher
 */
public interface Action {

	/**
	 * Executa a ação.
	 */
	public void executar();
}
