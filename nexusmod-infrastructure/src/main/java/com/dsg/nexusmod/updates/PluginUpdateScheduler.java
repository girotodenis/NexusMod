package com.dsg.nexusmod.updates;

import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Agenda a verificação periódica do catálogo de plugins.
 *
 * <p>A verificação automática é opcional: controlada por
 * {@link PluginUpdateSettings#autoCheck()} e pelo intervalo em horas de
 * {@link PluginUpdateSettings#intervalHours()}. Quando ativada, o
 * {@link Runnable} recebido no construtor é executado com um atraso inicial
 * (padrão de 2 segundos para não atrasar o boot) e depois a cada intervalo
 * configurado, usando {@link ScheduledExecutorService#scheduleWithFixedDelay}
 * em segundos. O {@code Runnable} deve disparar o trabalho em thread virtual,
 * pois o executor agendado não deve realizar I/O pesado diretamente.</p>
 *
 * <p>O ciclo de vida é thread-safe: {@link #start()} é idempotente e não
 * reativa um agendador já fechado; {@link #close()} cancela a tarefa sem
 * interromper uma execução em andamento ({@code cancel(false)}). Um cadeado
 * interno ({@code lifecycleLock}) protege o estado {@code started} e o
 * {@link ScheduledFuture} corrente.</p>
 */
public class PluginUpdateScheduler {

	/** Logger de agendamento. */
	private static final Logger log = LoggerFactory.getLogger(PluginUpdateScheduler.class);

	/** Atraso padrão, em segundos, antes da primeira verificação automática. */
	public static final long DEFAULT_INITIAL_DELAY_SECONDS = 2L;

	/** Configurações que definem auto-check e intervalo. */
	private final PluginUpdateSettings settings;
	/** Executor que dispara as verificações periódicas. */
	private final ScheduledExecutorService scheduler;
	/** Tarefa executada a cada intervalo (deve apenas chamar o serviço em background). */
	private final Runnable task;
	/** Atraso inicial configurado, em segundos. */
	private final long initialDelaySeconds;
	/** Cadeado que serializa {@link #start()}, {@link #close()} e {@link #isStarted()}. */
	private final Object lifecycleLock = new Object();
	/** Marca que o agendador foi fechado definitivamente. */
	private final AtomicBoolean closed = new AtomicBoolean();
	/** Indica se há uma verificação periódica agendada. */
	private boolean started;
	/** Future da verificação agendada, para cancelamento no {@link #close()}. */
	private ScheduledFuture<?> scheduledCheck;

	/**
	 * Cria o agendador com o atraso inicial padrão
	 * ({@link #DEFAULT_INITIAL_DELAY_SECONDS}).
	 *
	 * @param settings  configurações de atualização
	 * @param scheduler executor agendado usado para disparar a tarefa
	 * @param task      tarefa de verificação do catálogo
	 */
	public PluginUpdateScheduler(PluginUpdateSettings settings, ScheduledExecutorService scheduler, Runnable task) {
		this(settings, scheduler, task, DEFAULT_INITIAL_DELAY_SECONDS);
	}

	/**
	 * Cria o agendador com atraso inicial explícito.
	 *
	 * @param settings            configurações de atualização
	 * @param scheduler           executor agendado usado para disparar a tarefa
	 * @param task                tarefa de verificação do catálogo
	 * @param initialDelaySeconds atraso inicial em segundos
	 */
	public PluginUpdateScheduler(PluginUpdateSettings settings, ScheduledExecutorService scheduler, Runnable task,
			long initialDelaySeconds) {
		this.settings = settings;
		this.scheduler = scheduler;
		this.task = task;
		this.initialDelaySeconds = initialDelaySeconds;
	}

	/**
	 * Inicia o agendamento periódico, se ainda não iniciado, não fechado e se
	 * a verificação automática estiver habilitada nas configurações.
	 *
	 * <p>O intervalo é convertido de horas para segundos; a tarefa usa atraso
	 * fixo entre execuções. Falhas do executor são registradas em log e o
	 * estado é revertido para não iniciado.</p>
	 */
	public void start() {
		synchronized (lifecycleLock) {
			if (closed.get() || started) {
				return;
			}
			if (!settings.autoCheck()) {
				log.info("Verificação automática de atualizações desativada nas configurações");
				return;
			}
			started = true;
			int hours = settings.intervalHours();
			try {
				scheduledCheck = scheduler.scheduleWithFixedDelay(
						task,
						initialDelaySeconds,
						TimeUnit.HOURS.toSeconds(hours),
						TimeUnit.SECONDS);
			} catch (RuntimeException ex) {
				started = false;
				scheduledCheck = null;
				log.warn("Não foi possível agendar a verificação automática de atualizações", ex);
			}
		}
	}

	/**
	 * Fecha o agendador e cancela a verificação periódica, sem interromper uma
	 * execução já em andamento. Chamadas repetidas não têm efeito.
	 */
	public void close() {
		if (!closed.compareAndSet(false, true)) {
			return;
		}
		ScheduledFuture<?> scheduled;
		synchronized (lifecycleLock) {
			started = false;
			scheduled = scheduledCheck;
			scheduledCheck = null;
		}
		if (scheduled != null) {
			scheduled.cancel(false);
		}
	}

	/**
	 * Informa se a verificação periódica está atualmente agendada.
	 *
	 * @return {@code true} se {@link #start()} agendou a tarefa e o agendador
	 *         não foi fechado
	 */
	public boolean isStarted() {
		synchronized (lifecycleLock) {
			return started;
		}
	}
}
