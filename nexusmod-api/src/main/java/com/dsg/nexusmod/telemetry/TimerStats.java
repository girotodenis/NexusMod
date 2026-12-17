package com.dsg.nexusmod.telemetry;

/**
 * Estatísticas agregadas de um medidor de duração.
 *
 * @param count       quantidade de medições
 * @param totalMillis soma das durações em milissegundos
 * @param maxMillis   maior duração observada em milissegundos
 */
public record TimerStats(long count, double totalMillis, double maxMillis) {

	/**
	 * Normaliza valores inválidos para zero.
	 */
	public TimerStats {
		count = Math.max(0, count);
		totalMillis = sanitize(totalMillis);
		maxMillis = sanitize(maxMillis);
		if (count == 0) {
			totalMillis = 0;
			maxMillis = 0;
		}
	}

	/**
	 * Retorna a média das durações em milissegundos.
	 *
	 * @return média, ou zero quando não há medições
	 */
	public double meanMillis() {
		return count == 0 ? 0 : totalMillis / count;
	}

	private static double sanitize(double value) {
		return Double.isFinite(value) && value > 0 ? value : 0;
	}
}
