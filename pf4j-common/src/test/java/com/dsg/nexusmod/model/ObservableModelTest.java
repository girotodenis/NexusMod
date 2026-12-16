package com.dsg.nexusmod.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class ObservableModelTest {

	@Test
	void notificaObservadoresERespeitaRemocao() {
		ObservableModel<List<String>> observable = new ObservableModel<>(new ArrayList<>(List.of("a")));
		List<List<String>> received = new ArrayList<>();
		ModelObserver<List<String>> observer = received::add;

		observable.addObserver(observer);
		observable.notifyObservers();
		observable.removeObserver(observer);
		observable.notifyObservers();

		assertEquals(1, received.size());
		assertEquals(List.of("a"), received.get(0));
	}

	@Test
	void clearObserversInterrompeNotificacoes() {
		ObservableModel<String> observable = new ObservableModel<>("valor");
		List<String> received = new ArrayList<>();
		observable.addObserver(received::add);
		observable.clearObservers();

		observable.notifyObservers();

		assertEquals(0, received.size());
	}
}
