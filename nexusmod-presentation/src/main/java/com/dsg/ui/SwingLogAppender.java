package com.dsg.ui;

import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.AppenderBase;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.List;
import java.util.ArrayList;
import java.util.concurrent.CopyOnWriteArrayList;

public class SwingLogAppender extends AppenderBase<ILoggingEvent> {
    private static final int BUFFER_SIZE = 1000;
    private final BlockingQueue<LogEntry> logBuffer = new ArrayBlockingQueue<>(BUFFER_SIZE);
    private final List<LogListener> listeners = new CopyOnWriteArrayList<>();
    
    public SwingLogAppender() {
        //System.out.println("SwingLogAppender construtor chamado");
    }

    @Override
    public void start() {
        super.start();
        //System.out.println("SwingLogAppender iniciado");
    }

    public void addListener(LogListener listener) {
        if (listener != null) {
            listeners.add(listener);
        }
    }

    public void removeListener(LogListener listener) {
        listeners.remove(listener);
    }

    public List<LogEntry> getRecentLogs() {
        return new ArrayList<>(logBuffer);
    }

    /**
     * Localiza a instância configurada no Logback, sem estado estático.
     */
    public static SwingLogAppender find() {
        var loggerFactory = org.slf4j.LoggerFactory.getILoggerFactory();
        if (loggerFactory instanceof ch.qos.logback.classic.LoggerContext context) {
            var root = context.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
            var iterator = root.iteratorForAppenders();
            while (iterator.hasNext()) {
                var appender = iterator.next();
                if (appender instanceof SwingLogAppender swing) {
                    return swing;
                }
            }
        }
        return null;
    }

    @Override
    protected void append(ILoggingEvent event) {
        //System.out.println("SwingLogAppender.append: " + event.getFormattedMessage());
        
        LogEntry entry = new LogEntry(
            event.getTimeStamp(),
            event.getThreadName(),
            event.getLevel().toString(),
            event.getLoggerName(),
            event.getFormattedMessage()
        );

        // Sempre adiciona ao buffer
        if (!logBuffer.offer(entry)) {
            logBuffer.poll();
            logBuffer.offer(entry);
        }

        // Notifica listeners
        if (!listeners.isEmpty()) {
            for (LogListener listener : listeners) {
                try {
                    listener.onNewLogEntry(entry);
                } catch (Exception e) {
                    System.err.println("Erro ao notificar listener: " + e.getMessage());
                }
            }
        }
    }

    public static class LogEntry {
        private final long timestamp;
        private final String thread;
        private final String level;
        private final String logger;
        private final String message;

        public LogEntry(long timestamp, String thread, String level, String logger, String message) {
            this.timestamp = timestamp;
            this.thread = thread;
            this.level = level;
            this.logger = logger;
            this.message = message;
        }

        public String getFormattedMessage() {
            java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("HH:mm:ss.SSS");
            return sdf.format(new java.util.Date(timestamp)) + 
                   " [" + thread + "] " + 
                   level + " " + 
                   logger + " - " + 
                   message;
        }
        
        public String getLevel() {
            return level;
        }
    }

    public interface LogListener {
        void onNewLogEntry(LogEntry entry);
    }
}