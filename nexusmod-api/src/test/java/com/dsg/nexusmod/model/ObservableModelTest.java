package com.dsg.nexusmod.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * Testes unitários de {@link ObservableModel}.
 *
 * <p>Valida o mecanismo de observação baseado em {@link ModelObserver}: a notificação
 * de todos os observadores registrados, o respeito à remoção de um observador e o
 * efeito de {@code clearObservers()}.</p>
 */
class ObservableModelTest {

	/**
	 * Verifica que {@code notifyObservers()} entrega o estado atual aos observadores
	 * ativos e deixa de notificar um observador removido.
	 *
	 * <p>Cenário: cria um modelo com a lista {@code ["a"]}, registra um observador que
	 * acumula os estados recebidos, notifica, remove o observador e notifica novamente.
	 * Resultado esperado: o observador recebe exatamente uma notificação com a lista
	 * {@code ["a"]}.</p>
	 */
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

	/**
	 * Verifica que {@code clearObservers()} remove todos os observadores registrados.
	 *
	 * <p>Cenário: cria um modelo com o valor {@code "valor"}, registra um observador,
	 * limpa os observadores e chama {@code notifyObservers()}. Resultado esperado: o
	 * observador não recebe nenhuma notificação.</p>
	 */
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
