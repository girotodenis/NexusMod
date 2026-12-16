package com.dsg.nexusmod.model;

/**
 * Observador de um modelo observável gerenciado por {@link ObservableModel}.
 *
 * <p>Implementações recebem o valor atual do modelo sempre que o dono chama
 * {@link ObservableModel#notifyObservers()}. O contrato é funcional (um único
 * método abstrato) e pode ser implementado por lambdas.</p>
 *
 * <p>O {@code ObservableModel} guarda referências fracas aos observadores,
 * portanto o chamador deve manter uma referência forte ao observador enquanto
 * desejar receber notificações (por exemplo, como campo da tela/controller).
 * As notificações ocorrem na thread que invocar
 * {@link ObservableModel#notifyObservers()}; com Swing, garanta que seja a
 * EDT ao atualizar componentes.</p>
 *
 * @param <T> tipo do modelo observado
 * @see ObservableModel
 */
public interface ModelObserver<T> {
	/**
	 * Recebe o valor atualizado do modelo.
	 *
	 * @param model instância atual do modelo (pode ser {@code null} se o
	 *              modelo tiver sido definido como nulo)
	 */
	void update(T model);
}
