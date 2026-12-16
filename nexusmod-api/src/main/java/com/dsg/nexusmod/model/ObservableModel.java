package com.dsg.nexusmod.model;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Camada de composição para modelos observáveis.
 *
 * <p>Os observadores ({@link ModelObserver}) são mantidos por referência fraca
 * ({@link java.lang.ref.WeakReference}) para que telas descartadas possam ser
 * coletadas pelo GC mesmo que o modelo continue vivo. Observadores removidos ou
 * já coletados são descartados automaticamente na próxima notificação ou no
 * próximo {@link #addObserver(ModelObserver)}.</p>
 *
 * <p>Esta classe não é sincronizada e não deve ser acessada concorrentemente
 * por múltiplas threads sem sincronização externa. O método
 * {@link #notifyObservers()} percorre a lista de observadores; os callbacks
 * são executados na thread chamadora e não devem modificar a lista de
 * observadores durante a notificação (para evitar
 * {@link java.util.ConcurrentModificationException}). Exceções lançadas por um
 * observador interrompem a notificação dos demais.</p>
 *
 * @param <T> tipo do modelo observado
 * @see ModelObserver
 * @see #notifyObservers()
 */
public final class ObservableModel<T> {

	/** Valor atual do modelo observado. */
	private T model;
	/** Observadores registrados, mantidos por referência fraca. */
	private final List<WeakReference<ModelObserver<T>>> observers = new ArrayList<>();

	/**
	 * Cria um modelo observável com o valor inicial informado.
	 *
	 * @param model valor inicial do modelo; pode ser {@code null}
	 */
	public ObservableModel(T model) {
		this.model = model;
	}

	/**
	 * Retorna o valor atual do modelo.
	 *
	 * @return o valor atual do modelo, possivelmente {@code null}
	 */
	public T getModel() {
		return model;
	}

	/**
	 * Define o novo valor do modelo.
	 *
	 * <p>Esta operação não notifica os observadores automaticamente; o
	 * chamador deve invocar {@link #notifyObservers()} quando desejar
	 * propagar a alteração.</p>
	 *
	 * @param model novo valor do modelo; pode ser {@code null}
	 */
	public void setModel(T model) {
		this.model = model;
	}

	/**
	 * Registra um observador, ignorando {@code null}.
	 *
	 * <p>Antes de adicionar, remove referências fracas a observadores já
	 * coletados pelo GC. A mesma instância pode ser registrada mais de uma vez,
	 * o que resultará em chamadas duplicadas em {@link #notifyObservers()}.</p>
	 *
	 * @param observer observador a registrar; se {@code null}, nada acontece
	 */
	public void addObserver(ModelObserver<T> observer) {
		if (observer == null) {
			return;
		}
		observers.removeIf(ref -> ref.get() == null);
		observers.add(new WeakReference<>(observer));
	}

	/**
	 * Remove o observador informado e descarta entradas já coletadas.
	 *
	 * <p>Remove todas as ocorrências do observador na lista interna. Passar
	 * {@code null} remove apenas entradas cuja referência fraca já foi
	 * coletada.</p>
	 *
	 * @param observer observador a remover
	 */
	public void removeObserver(ModelObserver<T> observer) {
		observers.removeIf(ref -> {
			ModelObserver<T> current = ref.get();
			return current == null || current == observer;
		});
	}

	/**
	 * Remove todos os observadores registrados.
	 *
	 * <p>Útil no descarte de um modelo para evitar notificações futuras.</p>
	 */
	public void clearObservers() {
		observers.clear();
	}

	/**
	 * Notifica todos os observadores vivos com o valor atual do modelo.
	 *
	 * <p>Observadores cujas referências fracas foram coletadas são removidos
	 * durante a iteração. Cada observador recebe
	 * {@link ModelObserver#update(Object)} com o valor retornado por
	 * {@link #getModel()} no momento da chamada. Executa na thread corrente,
	 * sem tratamento de exceções.</p>
	 */
	public void notifyObservers() {
		Iterator<WeakReference<ModelObserver<T>>> iterator = observers.iterator();
		while (iterator.hasNext()) {
			ModelObserver<T> observer = iterator.next().get();
			if (observer == null) {
				iterator.remove();
			} else {
				observer.update(model);
			}
		}
	}
}
