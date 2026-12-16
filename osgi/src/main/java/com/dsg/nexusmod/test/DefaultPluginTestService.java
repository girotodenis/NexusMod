package com.dsg.nexusmod.test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.osgi.OSGiFramework;
import com.dsg.nexusmod.osgi.Plugin;
import com.dsg.nexusmod.osgi.PluginInstallErrorCode;
import com.dsg.nexusmod.osgi.PluginInstallOptions;
import com.dsg.nexusmod.osgi.PluginInstallResult;
import com.dsg.nexusmod.osgi.PluginInspection;
import com.dsg.nexusmod.osgi.PluginManagementService;
import com.dsg.nexusmod.osgi.PluginSelfTest;
import com.dsg.nexusmod.osgi.PluginSelfTestContext;
import com.dsg.nexusmod.osgi.PluginSelfTestResult;
import com.dsg.nexusmod.osgi.PluginTestReport;
import com.dsg.nexusmod.osgi.PluginTestService;
import com.dsg.nexusmod.osgi.PluginTestStep;
import com.dsg.nexusmod.osgi.PluginUninstallResult;
import com.dsg.nexusmod.updates.PluginOperationLock;

/**
 * Harness de teste de plugins: inspeciona, instala/inicia sob lock, executa
 * self-tests com timeout, coleta logs e desfaz o estado criado.
 */
public class DefaultPluginTestService implements PluginTestService {

    private static final Logger log = LoggerFactory.getLogger(DefaultPluginTestService.class);
    private static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(30);
    private static final int DEFAULT_MAX_LOG_CHARS = 16 * 1024;
    private static final String STARTED = "STARTED";

    private final OSGiFramework osgi;
    private final PluginManagementService management;
    private final PluginOperationLock operationLock;
    private final Duration defaultTimeout;
    private final int maxLogChars;

    public DefaultPluginTestService(OSGiFramework osgi, PluginManagementService management,
            PluginOperationLock operationLock) {
        this(osgi, management, operationLock, DEFAULT_TIMEOUT, DEFAULT_MAX_LOG_CHARS);
    }

    public DefaultPluginTestService(OSGiFramework osgi, PluginManagementService management,
            PluginOperationLock operationLock, Duration defaultTimeout) {
        this(osgi, management, operationLock, defaultTimeout, DEFAULT_MAX_LOG_CHARS);
    }

    public DefaultPluginTestService(OSGiFramework osgi, PluginManagementService management,
            PluginOperationLock operationLock, Duration defaultTimeout, int maxLogChars) {
        if (osgi == null) {
            throw new IllegalArgumentException("osgi não pode ser nulo");
        }
        if (management == null) {
            throw new IllegalArgumentException("management não pode ser nulo");
        }
        this.osgi = osgi;
        this.management = management;
        this.operationLock = operationLock != null ? operationLock : new PluginOperationLock();
        this.defaultTimeout = normalizeTimeout(defaultTimeout);
        this.maxLogChars = Math.max(256, maxLogChars);
    }

    @Override
    public PluginTestReport testJar(Path jarPath) {
        return testJar(jarPath, null);
    }

    @Override
    public PluginTestReport testJar(Path jarPath, Duration timeout) {
        return execute(jarPath, null, timeout);
    }

    @Override
    public PluginTestReport testInstalled(String pluginId) {
        return testInstalled(pluginId, null);
    }

    @Override
    public PluginTestReport testInstalled(String pluginId, Duration timeout) {
        return execute(null, pluginId, timeout);
    }

    private PluginTestReport execute(Path jarPath, String installedPluginId, Duration timeout) {
        Duration effectiveTimeout = normalizeTimeout(timeout);
        long overallStart = System.nanoTime();
        List<PluginTestStep> steps = new ArrayList<>();
        String pluginId = installedPluginId;
        String version = null;
        Path reportJarPath = jarPath == null ? null : jarPath.toAbsolutePath().normalize();
        boolean installedByTest = false;
        boolean hadPrevious = false;
        boolean previousStarted = false;
        Path previousBackup = null;
        boolean success = true;

        PluginLogCapture logs = new PluginLogCapture(maxLogChars);
        logs.startCapture();
        try (PluginOperationLock.Lease ignored = operationLock.acquireWrite()) {
            try {
                long inspectStart = System.nanoTime();
                PluginInspection inspection;
                if (installedPluginId != null) {
                    if (installedPluginId.isBlank()) {
                        steps.add(PluginTestStep.failed(PluginTestStep.INSPECT, elapsed(inspectStart),
                                "Id do plugin não informado"));
                        return finalizeReport(false, installedPluginId, null, null, false, steps, logs,
                                overallStart, null);
                    }
                    Optional<Path> installedJar = management.findInstalledJar(installedPluginId);
                    if (installedJar.isEmpty()) {
                        steps.add(PluginTestStep.failed(PluginTestStep.INSPECT, elapsed(inspectStart),
                                "Plugin '" + installedPluginId + "' não está instalado"));
                        return finalizeReport(false, installedPluginId, null, null, false, steps, logs,
                                overallStart, null);
                    }
                    reportJarPath = installedJar.get();
                    inspection = management.inspect(reportJarPath);
                } else {
                    if (jarPath == null) {
                        steps.add(PluginTestStep.failed(PluginTestStep.INSPECT, elapsed(inspectStart),
                                "Caminho do JAR não informado"));
                        return finalizeReport(false, null, null, null, false, steps, logs, overallStart, null);
                    }
                    inspection = management.inspect(jarPath);
                }

                if (!inspection.isValid()) {
                    String message = inspection.issues().stream()
                            .map(issue -> issue.code() + ": " + issue.message())
                            .collect(Collectors.joining("; "));
                    String inspectedId = inspection.pluginId() != null ? inspection.pluginId() : installedPluginId;
                    steps.add(PluginTestStep.failed(PluginTestStep.INSPECT, elapsed(inspectStart), message));
                    return finalizeReport(false, inspectedId, inspection.version(), reportJarPath, false, steps,
                            logs, overallStart, null);
                }

                pluginId = installedPluginId != null ? installedPluginId : inspection.pluginId();
                if (installedPluginId != null && inspection.pluginId() != null
                        && !installedPluginId.equals(inspection.pluginId())) {
                    steps.add(PluginTestStep.failed(PluginTestStep.INSPECT, elapsed(inspectStart),
                            "Id informado '" + installedPluginId + "' difere do descritor '"
                                    + inspection.pluginId() + "'"));
                    return finalizeReport(false, installedPluginId, inspection.version(), reportJarPath, false,
                            steps, logs, overallStart, null);
                }
                pluginId = inspection.pluginId();
                version = inspection.version();
                if (inspection.jarPath() != null) {
                    reportJarPath = inspection.jarPath();
                }
                steps.add(PluginTestStep.passed(PluginTestStep.INSPECT, elapsed(inspectStart),
                        "Plugin " + pluginId + " " + version + " validado"));

                boolean readyForSelfTests = true;
                if (installedPluginId != null) {
                    long installStart = System.nanoTime();
                    steps.add(PluginTestStep.passed(PluginTestStep.INSTALL, elapsed(installStart),
                            "Instância já instalada em " + reportJarPath));

                    long startStart = System.nanoTime();
                    Plugin bundle = findBundle(pluginId);
                    if (bundle == null) {
                        steps.add(PluginTestStep.failed(PluginTestStep.START, elapsed(startStart),
                                "Plugin '" + pluginId + "' não está carregado no framework"));
                        readyForSelfTests = false;
                        success = false;
                    } else if (!STARTED.equals(bundle.getState())) {
                        steps.add(PluginTestStep.failed(PluginTestStep.START, elapsed(startStart),
                                "Plugin '" + pluginId + "' está em estado " + bundle.getState()
                                        + " (esperado STARTED)"));
                        readyForSelfTests = false;
                        success = false;
                    } else {
                        try {
                            int count = getSelfTests(pluginId).size();
                            steps.add(PluginTestStep.passed(PluginTestStep.START, elapsed(startStart),
                                    "Estado STARTED; " + count + " self-test(s) registrado(s)"));
                        } catch (RuntimeException ex) {
                            steps.add(PluginTestStep.failed(PluginTestStep.START, elapsed(startStart),
                                    "Falha ao obter contribuições do plugin: " + describe(ex)));
                            readyForSelfTests = false;
                            success = false;
                        }
                    }
                } else {
                    Optional<Path> existing = management.findInstalledJar(pluginId);
                    if (existing.isPresent()) {
                        hadPrevious = true;
                        try {
                            previousBackup = Files.createTempFile("nexusmod-plugin-prior-", ".jar");
                            Files.copy(existing.get(), previousBackup, StandardCopyOption.REPLACE_EXISTING);
                        } catch (IOException ex) {
                            steps.add(PluginTestStep.failed(PluginTestStep.INSPECT, elapsed(inspectStart),
                                    "Não foi possível preservar o plugin anterior: " + describe(ex)));
                            deleteQuietly(previousBackup);
                            return finalizeReport(false, pluginId, version, reportJarPath, false, steps, logs,
                                    overallStart, null);
                        }
                        Plugin previousBundle = findBundle(pluginId);
                        previousStarted = previousBundle != null && STARTED.equals(previousBundle.getState());
                    }

                    PluginInstallOptions options = PluginInstallOptions.defaults()
                            .withStart(true)
                            .withTimeout(effectiveTimeout)
                            .withReplaceExisting(true)
                            .withRollbackOnFailure(true);
                    long installStart = System.nanoTime();
                    PluginInstallResult result;
                    try {
                        result = management.install(reportJarPath, options);
                    } catch (RuntimeException ex) {
                        result = PluginInstallResult.failure(reportJarPath, pluginId, version, null,
                                PluginInstallErrorCode.UNKNOWN, describe(ex), ex);
                    }
                    Duration installDuration = elapsed(installStart);
                    if (result != null && result.success()) {
                        installedByTest = true;
                        steps.add(PluginTestStep.passed(PluginTestStep.INSTALL, installDuration,
                                "Plugin publicado em " + result.jarPath()));
                        long startStart = System.nanoTime();
                        if (!STARTED.equals(result.state())) {
                            steps.add(PluginTestStep.failed(PluginTestStep.START, elapsed(startStart),
                                    "Plugin '" + pluginId + "' não iniciou (estado " + result.state() + ")"));
                            readyForSelfTests = false;
                            success = false;
                        } else {
                            try {
                                int count = getSelfTests(pluginId).size();
                                steps.add(PluginTestStep.passed(PluginTestStep.START, elapsed(startStart),
                                        "Estado STARTED; " + count + " self-test(s) registrado(s)"));
                            } catch (RuntimeException ex) {
                                steps.add(PluginTestStep.failed(PluginTestStep.START, elapsed(startStart),
                                        "Falha ao obter contribuições do plugin: " + describe(ex)));
                                readyForSelfTests = false;
                                success = false;
                            }
                        }
                    } else {
                        PluginInstallErrorCode code = result == null
                                ? PluginInstallErrorCode.UNKNOWN
                                : result.errorCode();
                        String message = result == null
                                ? "Instalação não retornou resultado"
                                : "[" + code + "] " + result.message();
                        if (code == PluginInstallErrorCode.START_FAILED) {
                            steps.add(PluginTestStep.passed(PluginTestStep.INSTALL, installDuration,
                                    "JAR carregado; falha ao iniciar"));
                            steps.add(PluginTestStep.failed(PluginTestStep.START, Duration.ZERO, message));
                        } else if (code == PluginInstallErrorCode.TIMEOUT) {
                            steps.add(PluginTestStep.timedOut(PluginTestStep.INSTALL, installDuration, message));
                        } else {
                            steps.add(PluginTestStep.failed(PluginTestStep.INSTALL, installDuration, message));
                        }
                        readyForSelfTests = false;
                        success = false;
                    }
                }

                if (readyForSelfTests) {
                    List<PluginSelfTest> selfTests;
                    try {
                        selfTests = getSelfTests(pluginId);
                    } catch (RuntimeException ex) {
                        selfTests = List.of();
                        steps.add(PluginTestStep.failed(PluginTestStep.SELF_TEST, Duration.ZERO,
                                "Falha ao obter self-tests: " + describe(ex)));
                        success = false;
                    }
                    if (selfTests.isEmpty() && success) {
                        steps.add(PluginTestStep.skipped(PluginTestStep.SELF_TEST, Duration.ZERO,
                                "Nenhum self-test declarado pelo plugin"));
                    } else {
                        for (PluginSelfTest selfTest : selfTests) {
                            PluginTestStep step = runSelfTest(selfTest, pluginId, version, reportJarPath,
                                    effectiveTimeout);
                            steps.add(step);
                            if (step.failed()) {
                                success = false;
                            }
                        }
                    }
                } else {
                    steps.add(PluginTestStep.skipped(PluginTestStep.SELF_TEST, Duration.ZERO,
                            "Self-tests não executados porque o plugin não iniciou"));
                }

                long cleanupStart = System.nanoTime();
                boolean cleanupOk = true;
                String cleanupMessage;
                try {
                    if (installedPluginId == null) {
                        if (installedByTest) {
                            if (hadPrevious && previousBackup != null) {
                                PluginUninstallResult removal = management.uninstall(pluginId);
                                if (removal == null || !removal.success()) {
                                    cleanupOk = false;
                                    cleanupMessage = "Falha ao remover instância temporária: "
                                            + (removal == null ? "sem resultado" : removal.message());
                                } else {
                                    PluginInstallOptions restoreOptions = PluginInstallOptions.defaults()
                                            .withStart(previousStarted)
                                            .withTimeout(effectiveTimeout)
                                            .withReplaceExisting(true)
                                            .withRollbackOnFailure(true);
                                    PluginInstallResult restore = management.install(previousBackup, restoreOptions);
                                    if (restore == null || !restore.success()) {
                                        cleanupOk = false;
                                        cleanupMessage = "Falha ao restaurar plugin anterior: "
                                                + (restore == null ? "sem resultado" : restore.message());
                                    } else {
                                        cleanupMessage = "Plugin anterior restaurado (versão "
                                                + restore.version() + ")";
                                    }
                                }
                            } else {
                                PluginUninstallResult removal = management.uninstall(pluginId);
                                if (removal == null || !removal.success()) {
                                    cleanupOk = false;
                                    cleanupMessage = "Falha ao remover plugin temporário: "
                                            + (removal == null ? "sem resultado" : removal.message());
                                } else {
                                    cleanupMessage = "Plugin temporário removido";
                                }
                            }
                        } else if (hadPrevious) {
                            Plugin previous = findBundle(pluginId);
                            boolean restored = management.findInstalledJar(pluginId).isPresent()
                                    && (!previousStarted
                                            || (previous != null && STARTED.equals(previous.getState())));
                            if (!restored) {
                                cleanupOk = false;
                                cleanupMessage = "Plugin anterior não permaneceu intacto";
                            } else {
                                cleanupMessage = "Plugin anterior preservado";
                            }
                        } else {
                            cleanupMessage = "Nenhuma instância temporária permaneceu";
                        }
                    } else {
                        cleanupMessage = "Plugin já instalado preservado";
                    }
                } catch (Throwable t) {
                    cleanupOk = false;
                    cleanupMessage = "Falha no cleanup: " + describe(t);
                } finally {
                    deleteQuietly(previousBackup);
                }
                steps.add(cleanupOk
                        ? PluginTestStep.passed(PluginTestStep.CLEANUP, elapsed(cleanupStart), cleanupMessage)
                        : PluginTestStep.failed(PluginTestStep.CLEANUP, elapsed(cleanupStart), cleanupMessage));
                if (!cleanupOk) {
                    success = false;
                }
                return finalizeReport(success, pluginId, version, reportJarPath, installedByTest, steps, logs,
                        overallStart, null);
            } catch (Throwable t) {
                deleteQuietly(previousBackup);
                steps.add(PluginTestStep.failed(PluginTestStep.CLEANUP, Duration.ZERO,
                        "Erro inesperado no harness: " + describe(t)));
                log.warn("Erro inesperado ao executar o harness de teste do plugin", t);
                return finalizeReport(false, pluginId, version, reportJarPath, installedByTest, steps, logs,
                        overallStart, null);
            }
        } finally {
            logs.close();
        }
    }

    private PluginTestStep runSelfTest(PluginSelfTest selfTest, String pluginId, String version, Path jarPath,
            Duration cap) {
        long start = System.nanoTime();
        String rawName = selfTest.name();
        String name = rawName == null || rawName.isBlank()
                ? selfTest.getClass().getSimpleName()
                : rawName.trim();
        String stepName = PluginTestStep.SELF_TEST_PREFIX + name;
        Duration timeout = selfTest.timeout();
        if (timeout == null || timeout.isZero() || timeout.isNegative()) {
            timeout = Duration.ofSeconds(10);
        }
        if (cap != null && cap.compareTo(timeout) < 0) {
            timeout = cap;
        }
        ExecutorService executor = Executors.newSingleThreadExecutor(
                Thread.ofVirtual().name("plugin-self-test-", 0).factory());
        Future<PluginSelfTestResult> future = executor.submit(() -> {
            ClassLoader original = Thread.currentThread().getContextClassLoader();
            try {
                Thread.currentThread().setContextClassLoader(selfTest.getClass().getClassLoader());
                return selfTest.run(new PluginSelfTestContext(pluginId, version, jarPath));
            } finally {
                Thread.currentThread().setContextClassLoader(original);
            }
        });
        try {
            PluginSelfTestResult result = future.get(timeout.toNanos(), TimeUnit.NANOSECONDS);
            Duration duration = elapsed(start);
            if (result == null) {
                return PluginTestStep.failed(stepName, duration, "Self-test retornou resultado nulo");
            }
            return result.success()
                    ? PluginTestStep.passed(stepName, duration, result.message())
                    : PluginTestStep.failed(stepName, duration, result.message());
        } catch (TimeoutException ex) {
            future.cancel(true);
            return PluginTestStep.timedOut(stepName, elapsed(start),
                    "Self-test '" + name + "' excedeu timeout de " + timeout.toMillis() + " ms");
        } catch (InterruptedException ex) {
            future.cancel(true);
            Thread.currentThread().interrupt();
            return PluginTestStep.failed(stepName, elapsed(start), "Self-test interrompido");
        } catch (ExecutionException ex) {
            Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
            return PluginTestStep.failed(stepName, elapsed(start), "Exceção: " + describe(cause));
        } finally {
            executor.shutdownNow();
        }
    }

    private List<PluginSelfTest> getSelfTests(String pluginId) {
        List<PluginSelfTest> tests = osgi.getExtensions(PluginSelfTest.class, pluginId);
        if (tests == null || tests.isEmpty()) {
            return List.of();
        }
        List<PluginSelfTest> result = new ArrayList<>();
        for (PluginSelfTest test : tests) {
            if (test != null) {
                result.add(test);
            }
        }
        result.sort(Comparator.comparing(test -> {
            String name = test.name();
            return name == null ? "" : name;
        }));
        return result;
    }

    private Plugin findBundle(String pluginId) {
        List<Plugin> bundles = osgi.bundles();
        if (bundles == null) {
            return null;
        }
        for (Plugin plugin : bundles) {
            if (pluginId.equals(plugin.getPluginId())) {
                return plugin;
            }
        }
        return null;
    }

    private PluginTestReport finalizeReport(
            boolean success,
            String pluginId,
            String version,
            Path jarPath,
            boolean installedByTest,
            List<PluginTestStep> steps,
            PluginLogCapture logs,
            long overallStart,
            String summary) {
        String excerpt = logs.excerpt();
        if (steps.stream().noneMatch(step -> PluginTestStep.LOGS.equals(step.name()))) {
            long logsStart = System.nanoTime();
            String message = excerpt.isEmpty()
                    ? "Nenhum log capturado"
                    : excerpt.length() + " caracteres de log capturados";
            steps.add(PluginTestStep.passed(PluginTestStep.LOGS, elapsed(logsStart), message));
        }
        boolean finalSuccess = success && steps.stream().noneMatch(PluginTestStep::failed);
        String finalSummary = summary;
        if (finalSummary == null) {
            if (finalSuccess) {
                finalSummary = "Plugin " + pluginId + " " + version + " aprovado no harness de testes";
            } else {
                PluginTestStep failed = steps.stream().filter(PluginTestStep::failed).findFirst().orElse(null);
                finalSummary = failed == null
                        ? "Falha no teste do plugin"
                        : "Falha no passo " + failed.name() + ": " + failed.message();
            }
        }
        return new PluginTestReport(finalSuccess, pluginId, version, jarPath, installedByTest, steps, excerpt,
                elapsed(overallStart), finalSummary);
    }

    private static Duration normalizeTimeout(Duration timeout) {
        if (timeout == null || timeout.isZero() || timeout.isNegative()) {
            return DEFAULT_TIMEOUT;
        }
        return timeout;
    }

    private static Duration elapsed(long startNanos) {
        long nanos = System.nanoTime() - startNanos;
        return Duration.ofNanos(Math.max(0L, nanos));
    }

    private static void deleteQuietly(Path path) {
        if (path == null) {
            return;
        }
        try {
            Files.deleteIfExists(path);
        } catch (IOException ex) {
            log.debug("Não foi possível remover arquivo temporário {}", path, ex);
        }
    }

    private static String describe(Throwable t) {
        if (t == null) {
            return "erro desconhecido";
        }
        String message = t.getMessage();
        if ((message == null || message.isBlank()) && t.getCause() != null) {
            message = t.getCause().getMessage();
        }
        if (message == null || message.isBlank()) {
            message = t.getClass().getSimpleName();
        }
        return message;
    }
}
