package com.dsg.nexusmod.model;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Camada de composição para modelos observáveis. Os observadores são mantidos
 * por referência fraca para que telas descartadas possam ser coletadas pelo GC
 * mesmo que o modelo continue vivo. Observadores removidos ou já coletados são
 * descartados automaticamente na próxima notificação.
 */
public final class ObservableModel<T> {

	private T model;
	private final List<WeakReference<ModelObserver<T>>> observers = new ArrayList<>();

	public ObservableModel(T model) {
		this.model = model;
	}

	public T getModel() {
		return model;
	}

	public void setModel(T model) {
		this.model = model;
	}

	public void addObserver(ModelObserver<T> observer) {
		if (observer == null) {
			return;
		}
		observers.removeIf(ref -> ref.get() == null);
		observers.add(new WeakReference<>(observer));
	}

	public void removeObserver(ModelObserver<T> observer) {
		observers.removeIf(ref -> {
			ModelObserver<T> current = ref.get();
			return current == null || current == observer;
		});
	}

	public void clearObservers() {
		observers.clear();
	}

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
