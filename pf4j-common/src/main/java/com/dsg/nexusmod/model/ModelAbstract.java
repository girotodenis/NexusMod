package com.dsg.nexusmod.model;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Base para modelos observáveis. Os observadores são mantidos por referência
 * fraca para que telas descartadas (panels, controllers) possam ser coletadas
 * pelo GC mesmo que o modelo continue vivo. Observadores explicitamente
 * removidos ou já coletados são descartados automaticamente na próxima
 * notificação.
 */
@Deprecated
public abstract class ModelAbstract<T> {
	
	private T model;
	private final List<WeakReference<ModelObserver<T>>> observers = new ArrayList<>();
	
	public ModelAbstract(T model) {
		this.model = model;
	}

	// Obtém o modelo
	public T getModel() {
		return model;
	}
	
	// Adiciona um observador
    public void addObserver(ModelObserver<T> observer) {
        if (observer == null) {
            return;
        }
        observers.removeIf(ref -> ref.get() == null);
        observers.add(new WeakReference<>(observer));
    }

    // Remove um observador
    public void removeObserver(ModelObserver<T> observer) {
        observers.removeIf(ref -> {
            ModelObserver<T> current = ref.get();
            return current == null || current == observer;
        });
    }

    // Remove todos os observadores
    public void clearObservers() {
        observers.clear();
    }

    // Notifica os observadores sobre mudanças na lista de usuários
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
