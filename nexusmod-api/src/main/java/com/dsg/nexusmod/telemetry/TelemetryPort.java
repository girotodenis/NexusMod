package com.dsg.nexusmod.telemetry;

import java.util.Map;
import java.util.function.Supplier;

/**
 * Porta pública de produção de telemetria exposta a plugins em
 * {@link com.dsg.nexusmod.osgi.PluginServices#telemetry()}.
 *
 * <p>O host atribui automaticamente o {@code pluginId}, a sessão e a correlação
 * de registros de auditoria, além de aplicar namespace e quota. Nenhum método
 * lança exceção para o produtor: excesso de quota, tags inválidas ou payload
 * fora dos limites são descartados e contabilizados pelo hub.</p>
 */
public interface TelemetryPort {

	/**
	 * Publica um registro de auditoria.
	 *
	 * @param record registro produzido pelo plugin ou host; pode ser {@code null}
	 */
	void audit(AuditRecord record);

	/**
	 * Obtém ou cria um contador com o nome e tags informados.
	 *
	 * @param name nome lógico da métrica
	 * @param tags tags auxiliares; pode ser {@code null}
	 * @return alça de contador; nunca {@code null}
	 */
	Counter counter(String name, Map<String, String> tags);

	/**
	 * Registra um gauge com fornecedor de valor.
	 *
	 * @param name     nome lógico da métrica
	 * @param supplier fornecedor do valor; pode ser {@code null}
	 * @param tags     tags auxiliares; pode ser {@code null}
	 * @return alça que remove o gauge ao ser fechada; nunca {@code null}
	 */
	Gauge gauge(String name, Supplier<Number> supplier, Map<String, String> tags);

	/**
	 * Obtém ou cria um medidor de duração com o nome e tags informados.
	 *
	 * @param name nome lógico da métrica
	 * @param tags tags auxiliares; pode ser {@code null}
	 * @return medidor; nunca {@code null}
	 */
	Timer timer(String name, Map<String, String> tags);

	/**
	 * Atalho para {@link #counter(String, Map)} sem tags.
	 *
	 * @param name nome lógico da métrica
	 * @return alça de contador
	 */
	default Counter counter(String name) {
		return counter(name, Map.of());
	}

	/**
	 * Atalho para {@link #gauge(String, Supplier, Map)} sem tags.
	 *
	 * @param name     nome lógico da métrica
	 * @param supplier fornecedor do valor
	 * @return alça que remove o gauge ao ser fechada
	 */
	default Gauge gauge(String name, Supplier<Number> supplier) {
		return gauge(name, supplier, Map.of());
	}

	/**
	 * Atalho para {@link #timer(String, Map)} sem tags.
	 *
	 * @param name nome lógico da métrica
	 * @return medidor
	 */
	default Timer timer(String name) {
		return timer(name, Map.of());
	}

	/**
	 * Envolve uma implementação em um proxy que aplica as anotações
	 * {@link Telemetria}, {@link Auditoria} e {@link AuditoriaInput}.
	 *
	 * @param contrato interface pública do serviço instrumentado
	 * @param alvo     implementação com os métodos anotados
	 * @param <T>      tipo do contrato
	 * @return proxy instrumentado
	 * @see TelemetriaAspecto#envolver(Class, Object, TelemetryPort)
	 */
	default <T> T envolver(Class<T> contrato, T alvo) {
		return TelemetriaAspecto.envolver(contrato, alvo, this);
	}

	/**
	 * Envolve uma implementação em um proxy instrumentado com categoria padrão
	 * de auditoria.
	 *
	 * @param contrato        interface pública do serviço instrumentado
	 * @param alvo            implementação com os métodos anotados
	 * @param categoriaPadrao categoria usada quando {@link Auditoria#categoria()}
	 *                        está vazia
	 * @param <T>             tipo do contrato
	 * @return proxy instrumentado
	 * @see TelemetriaAspecto#envolver(Class, Object, TelemetryPort, String)
	 */
	default <T> T envolver(Class<T> contrato, T alvo, String categoriaPadrao) {
		return TelemetriaAspecto.envolver(contrato, alvo, this, categoriaPadrao);
	}

	/**
	 * Retorna uma implementação no-op da porta.
	 *
	 * @return porta no-op compartilhada
	 */
	static TelemetryPort noop() {
		return Noop.INSTANCE;
	}

	/**
	 * Implementação no-op de {@link TelemetryPort} usada quando não há hub
	 * configurado.
	 */
	final class Noop implements TelemetryPort {
		static final Noop INSTANCE = new Noop();

		private Noop() {
		}

		@Override
		public void audit(AuditRecord record) {
		}

		@Override
		public Counter counter(String name, Map<String, String> tags) {
			return Counter.noop();
		}

		@Override
		public Gauge gauge(String name, Supplier<Number> supplier, Map<String, String> tags) {
			return Gauge.noop();
		}

		@Override
		public Timer timer(String name, Map<String, String> tags) {
			return Timer.noop();
		}
	}
}
