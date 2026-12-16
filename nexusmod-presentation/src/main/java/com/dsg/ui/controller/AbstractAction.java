package com.dsg.ui.controller;

/**
 * Componente representa uma ação, normalmente vinculada a intervenção do usuário nos componentes de interface gráfica,
 * para solicitar uma operação ao sistema.
 * 
 * <p>
 *  A ação é representada por <code>AbstractAction</code>, um tipo de componente complementar 
 *  ao <code>MVC</code> (<strong>M</strong>odel <strong>V</strong>iew <strong>C</strong>ontroller),
 *  um modelo arquitetural utilizado para organizar os componentes do sistema.
 * </p>
 * 
 * <p>
 *  Utiliza o design pattern <code>Template Method</code> para definir um estrutura/template com código complementar (e opcional) a ação:
 * </p>
 * 
 * <ul>
 *   <li><code>preAction()</code>: Acionando antes da execução de <code>action()</code>.</li>
 *   <li><code>posAction()</code>: Acionando após a execução (com sucesso) de <code>action()</code>.</li>
 *   <li><code>actionFailure()</code>: Acionando caso a execução de <code>action()</code> falhe.</li>
 * </ul>
 *  
 * <p>O fluxo completo é orquestrado por {@link #executar()}, que é
 * {@code final} para garantir que a sequência e o tratamento de erros não
 * sejam alterados por subclasses. O despacho dessas ações a partir de eventos
 * Swing normalmente é feito por {@link ActionDispatcher}.</p>
 *
 * <p>Subclasses implementam apenas {@link #action()} e podem sobrescrever os
 * hooks de pré/pós-processamento e falha. Como ações disparadas por
 * componentes Swing executam na EDT, operações demoradas devem ser movidas
 * para threads de fundo (por exemplo, {@link javax.swing.SwingWorker}).</p>
 *
 * @author Denis Giroto
 * @see Action
 * @see ActionDispatcher
 */
public abstract class AbstractAction implements Action{
	
	/**
	 * Método principal, define o processamento da <code>AbstractAction</code>.
	 */
	protected abstract void action();
	
	/**
	 * Método acionado <strong>antes</strong> de <code>action()</code>.
	 * <p>Caso uma exceção (<code>RuntimeException</code>) seja lançada, a execução de toda a <code>AbstractAction</code> é interrompida.</p>
	 */
	protected void preAction() {}

	/**
	 * Método executado após a conclusão de <code>action()</code>.
	 */
	protected void posAction() {}
	
	/**
	 * Método é acionado quando alguma falha ocorre durante a execução de <code>action</code>, <code>preAction</code> ou <code>posAction</code>.
	 *
	 * <p>O retorno é intencionalmente vazio por padrão; subclasses podem
	 * registrar logs ou exibir avisos, mas a exceção original continua sendo
	 * propagada por {@link #executar()} em seguida.</p>
	 *
	 * @throws RuntimeException se a própria rotina de tratamento desejar
	 *                          sinalizar uma falha
	 */
	protected void actionFailure() throws RuntimeException{}
	
	/**
	 * Método responsável por organizar e executar a cadeia de métodos de <code>AbstractAction</code>.
	 *
	 * <p>Ordem de execução: {@link #preAction()}, {@link #action()} e
	 * {@link #posAction()}. Se qualquer etapa lançar uma
	 * {@link RuntimeException}, {@link #actionFailure()} é invocada e a
	 * exceção original é relançada. Exceções verificadas são envolvidas em uma
	 * {@link RuntimeException} preservando a causa; nesse caso também se chama
	 * {@link #actionFailure()}.</p>
	 *
	 * @throws RuntimeException caso algum erro ocorra em qualquer etapa da
	 *                          cadeia
	 */
	public final void executar() {
    	try {
    		preAction();
    		action();
    		posAction();
    	}catch (RuntimeException ex) {
    		actionFailure();
    		throw ex;
    	}catch (Exception ex) {
    		actionFailure();
    		throw new RuntimeException(ex.getMessage(), ex);
    	}
	}

}
