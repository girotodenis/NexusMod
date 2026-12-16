package com.dsg.nexusmod.test;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.AppenderBase;

/**
 * Coleta um trecho limitado dos logs emitidos durante a execução de um teste
 * de plugin.
 */
final class PluginLogCapture extends AppenderBase<ILoggingEvent> implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(PluginLogCapture.class);

    private final int maxChars;
    private final StringBuilder buffer = new StringBuilder();
    private final Object monitor = new Object();
    private ch.qos.logback.classic.Logger attachedRoot;
    private boolean truncated;

    PluginLogCapture(int maxChars) {
        this.maxChars = Math.max(256, maxChars);
    }

    void startCapture() {
        try {
            if (!(LoggerFactory.getILoggerFactory() instanceof LoggerContext context)) {
                return;
            }
            attachedRoot = context.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
            setContext(context);
            start();
            attachedRoot.addAppender(this);
        } catch (Throwable t) {
            attachedRoot = null;
            log.debug("Captura de logs indisponível: {}", t.getMessage());
        }
    }

    @Override
    protected void append(ILoggingEvent event) {
        if (event == null) {
            return;
        }
        StringBuilder line = new StringBuilder()
                .append('[').append(event.getLevel()).append("] ")
                .append(event.getLoggerName()).append(" - ")
                .append(event.getFormattedMessage());
        if (event.getThrowableProxy() != null && event.getThrowableProxy().getMessage() != null) {
            line.append(" (").append(event.getThrowableProxy().getMessage()).append(')');
        }
        String text = line.toString();
        synchronized (monitor) {
            if (buffer.length() >= maxChars) {
                truncated = true;
                return;
            }
            int remaining = maxChars - buffer.length();
            if (text.length() + 1 > remaining) {
                buffer.append(text, 0, Math.max(0, Math.min(text.length(), remaining)));
                truncated = true;
                return;
            }
            buffer.append(text).append('\n');
        }
    }

    String excerpt() {
        synchronized (monitor) {
            String content = buffer.toString().stripTrailing();
            if (content.isEmpty()) {
                return "";
            }
            return truncated ? content + "\n...[logs truncados]" : content;
        }
    }

    @Override
    public void close() {
        try {
            if (attachedRoot != null) {
                attachedRoot.detachAppender(this);
            }
            stop();
        } catch (Throwable t) {
            log.debug("Falha ao encerrar captura de logs: {}", t.getMessage());
        } finally {
            attachedRoot = null;
        }
    }
}
