package com.dsg.nexusmod.updates;

import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Agenda a verificação periódica do catálogo de plugins.
 */
public class PluginUpdateScheduler {

	private static final Logger log = LoggerFactory.getLogger(PluginUpdateScheduler.class);

	public static final long DEFAULT_INITIAL_DELAY_SECONDS = 2L;

	private final PluginUpdateSettings settings;
	private final ScheduledExecutorService scheduler;
	private final Runnable task;
	private final long initialDelaySeconds;
	private final Object lifecycleLock = new Object();
	private final AtomicBoolean closed = new AtomicBoolean();
	private boolean started;
	private ScheduledFuture<?> scheduledCheck;

	public PluginUpdateScheduler(PluginUpdateSettings settings, ScheduledExecutorService scheduler, Runnable task) {
		this(settings, scheduler, task, DEFAULT_INITIAL_DELAY_SECONDS);
	}

	public PluginUpdateScheduler(PluginUpdateSettings settings, ScheduledExecutorService scheduler, Runnable task,
			long initialDelaySeconds) {
		this.settings = settings;
		this.scheduler = scheduler;
		this.task = task;
		this.initialDelaySeconds = initialDelaySeconds;
	}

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

	public boolean isStarted() {
		synchronized (lifecycleLock) {
			return started;
		}
	}
}
