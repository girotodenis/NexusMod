package com.dsg.nexusmod.telemetry;

import java.io.IOException;
import java.lang.management.ClassLoadingMXBean;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.MemoryUsage;
import java.lang.management.OperatingSystemMXBean;
import java.lang.management.RuntimeMXBean;
import java.lang.management.ThreadMXBean;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.application.PluginManagementUseCase;
import com.dsg.nexusmod.osgi.HostEnvironment;
import com.dsg.nexusmod.osgi.Plugin;

/**
 * Coletor de métricas de infraestrutura: JVM, processo/SO, runtime de plugins e
 * operações registradas no hub. Respeita as fontes habilitadas na configuração.
 */
public class HostTelemetryMetricsSource implements TelemetryMetricsSource {

	private static final Logger log = LoggerFactory.getLogger(HostTelemetryMetricsSource.class);

	private final TelemetryHub hub;
	private final PluginManagementUseCase pluginManagement;
	private final HostEnvironment hostEnvironment;
	private final Clock clock;

	/**
	 * Cria o coletor.
	 *
	 * @param hub             hub de telemetria (fonte de contadores/timers/gauges); não pode ser nulo
	 * @param pluginManagement caso de uso para listar plugins; pode ser nulo
	 * @param hostEnvironment ambiente do host para disco/app.db; pode ser nulo
	 * @param clock           relógio; {@code null} usa relógio do sistema
	 */
	public HostTelemetryMetricsSource(TelemetryHub hub, PluginManagementUseCase pluginManagement,
			HostEnvironment hostEnvironment, Clock clock) {
		if (hub == null) {
			throw new IllegalArgumentException("hub não pode ser nulo");
		}
		this.hub = hub;
		this.pluginManagement = pluginManagement;
		this.hostEnvironment = hostEnvironment;
		this.clock = clock == null ? Clock.systemUTC() : clock;
	}

	@Override
	public MetricsSnapshot collect(long sequence, TelemetryConfig config) {
		TelemetryConfig effective = config == null ? TelemetryConfig.defaults() : config;
		JvmMetrics jvm = effective.hasSource("jvm") ? collectJvm() : JvmMetrics.empty();
		ProcessMetrics process = effective.hasSource("process") ? collectProcess() : ProcessMetrics.empty();
		List<PluginMetrics> plugins = effective.hasSource("plugins") ? collectPlugins() : List.of();
		Map<String, Double> counters = Map.of();
		Map<String, TimerStats> timers = Map.of();
		Map<String, Double> gauges = Map.of();
		if (effective.hasSource("operations")) {
			counters = hub.snapshotCounters();
			timers = hub.snapshotTimers();
			gauges = hub.snapshotGauges();
		}
		return new MetricsSnapshot(clock.millis(), sequence, jvm, process, plugins, counters, timers, gauges);
	}

	private JvmMetrics collectJvm() {
		try {
			MemoryMXBean memory = ManagementFactory.getMemoryMXBean();
			MemoryUsage heap = memory.getHeapMemoryUsage();
			MemoryUsage nonHeap = memory.getNonHeapMemoryUsage();
			ThreadMXBean threads = ManagementFactory.getThreadMXBean();
			ClassLoadingMXBean classes = ManagementFactory.getClassLoadingMXBean();
			RuntimeMXBean runtime = ManagementFactory.getRuntimeMXBean();
			long gcCount = 0;
			long gcTime = 0;
			for (GarbageCollectorMXBean collector : ManagementFactory.getGarbageCollectorMXBeans()) {
				long count = collector.getCollectionCount();
				long time = collector.getCollectionTime();
				gcCount += Math.max(0, count);
				gcTime += Math.max(0, time);
			}
			return new JvmMetrics(heap.getUsed(), heap.getMax(), nonHeap.getUsed(), nonHeap.getMax(),
					threads.getThreadCount(), threads.getPeakThreadCount(), classes.getLoadedClassCount(),
					classes.getTotalLoadedClassCount(), runtime.getUptime(), gcCount, gcTime);
		} catch (Throwable t) {
			log.debug("Falha ao coletar métricas da JVM", t);
			return JvmMetrics.empty();
		}
	}

	private ProcessMetrics collectProcess() {
		try {
			OperatingSystemMXBean os = ManagementFactory.getOperatingSystemMXBean();
			double systemLoad = os.getSystemLoadAverage();
			double processCpu = 0;
			if (os instanceof com.sun.management.OperatingSystemMXBean sunOs) {
				processCpu = sunOs.getProcessCpuLoad();
			}
			Runtime runtime = Runtime.getRuntime();
			long dbSize = 0;
			long diskFree = 0;
			long diskTotal = 0;
			if (hostEnvironment != null) {
				Path appHome = hostEnvironment.getAppHome();
				Path db = appHome.resolve("db").resolve("app.db");
				if (Files.isRegularFile(db)) {
					try {
						dbSize = Files.size(db);
					} catch (IOException e) {
						log.debug("Falha ao ler tamanho de {}", db, e);
					}
				}
				if (Files.exists(appHome)) {
					try {
						var store = Files.getFileStore(appHome);
						diskFree = store.getUsableSpace();
						diskTotal = store.getTotalSpace();
					} catch (IOException e) {
						log.debug("Falha ao ler espaço em disco de {}", appHome, e);
					}
				}
			}
			ProcessHandle current = ProcessHandle.current();
			long startEpoch = current.info().startInstant().map(Instant::toEpochMilli).orElse(0L);
			return new ProcessMetrics(systemLoad, processCpu, runtime.freeMemory(), runtime.totalMemory(),
					runtime.maxMemory(), runtime.availableProcessors(), dbSize, diskFree, diskTotal,
					current.pid(), startEpoch);
		} catch (Throwable t) {
			log.debug("Falha ao coletar métricas do processo", t);
			return ProcessMetrics.empty();
		}
	}

	private List<PluginMetrics> collectPlugins() {
		if (pluginManagement == null) {
			return List.of();
		}
		try {
			List<Plugin> bundles = pluginManagement.bundles();
			if (bundles == null || bundles.isEmpty()) {
				return List.of();
			}
			List<PluginMetrics> result = new ArrayList<>(bundles.size());
			for (Plugin plugin : bundles) {
				if (plugin == null || plugin.getPluginId() == null || plugin.getPluginId().isBlank()) {
					continue;
				}
				String id = plugin.getPluginId();
				boolean disabled = false;
				try {
					disabled = pluginManagement.isPluginDisabled(id);
				} catch (RuntimeException ignored) {
					// mantém disabled=false
				}
				result.add(new PluginMetrics(id, plugin.version(),
						plugin.state() == null ? "" : plugin.state().name(), disabled, 0));
			}
			return result;
		} catch (Throwable t) {
			log.debug("Falha ao coletar métricas de plugins", t);
			return List.of();
		}
	}
}
