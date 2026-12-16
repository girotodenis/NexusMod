package com.dsg.nexusmod.model;

/**
 * Representa o progresso de uma operação longa, com valor numérico e mensagem
 * descritiva.
 *
 * <p>DTO simples (mutable) usado para transmitir progresso entre plugins,
 * controllers e a camada de apresentação. Não é thread-safe; quando
 * compartilhado entre threads, o acesso deve ser sincronizado externamente.
 * O significado do valor (0-100, itens processados etc.) é definido pelo
 * produtor do progresso; o valor inicial é {@code 0} e a mensagem inicial é
 * vazia.</p>
 */
public class Progress {

	/** Valor numérico atual do progresso. */
	private int value = 0;
	/** Mensagem descritiva atual do progresso. */
	private String message = "";

	/**
	 * Cria um progresso com valor e mensagem iniciais.
	 *
	 * @param value   valor inicial do progresso
	 * @param message mensagem descritiva inicial do progresso
	 */
	public Progress(int value, String message) {
		super();
		this.value = value;
		this.message = message;
	}

	/**
	 * Retorna o valor atual do progresso.
	 *
	 * @return valor do progresso
	 */
	public int getValue() {
		return value;
	}

	/**
	 * Atualiza o valor do progresso.
	 *
	 * @param value novo valor do progresso
	 */
	public void setValue(int value) {
		this.value = value;
	}

	/**
	 * Retorna a mensagem descritiva do progresso.
	 *
	 * @return mensagem do progresso; nunca {@code null} se construído por
	 *         {@link #Progress(int, String)} com texto não nulo
	 */
	public String getMessage() {
		return message;
	}

	/**
	 * Atualiza a mensagem descritiva do progresso.
	 *
	 * @param message nova mensagem descritiva
	 */
	public void setMessage(String message) {
		this.message = message;
	}



}
