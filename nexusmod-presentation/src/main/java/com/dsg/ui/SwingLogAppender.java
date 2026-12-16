package com.dsg.ui;

import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.AppenderBase;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.List;
import java.util.ArrayList;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Appender do Logback que captura eventos de log da aplicação e os disponibiliza
 * para componentes Swing, como o {@link LogViewerDialog}.
 *
 * <p>Mantém dois canais internos:</p>
 * <ul>
 *   <li>Um <strong>buffer circular</strong> limitado a {@value #BUFFER_SIZE}
 *       entradas ({@link ArrayBlockingQueue}), preenchido sempre que um evento
 *       é registrado; ao atingir o limite, a entrada mais antiga é descartada
 *       ({@link #getRecentLogs()} devolve uma cópia em ordem cronológica);</li>
 *   <li>Uma lista de {@link LogListener}s notificados a cada novo registro,
 *       percorrida sobre {@link CopyOnWriteArrayList} para permitir
 *       inclusão/remoção segura de listeners por threads distintas.</li>
 * </ul>
 *
 * <p>O {@code append} é invocado na thread que gera o log (não
 * necessariamente a EDT). Os listeners são responsáveis por garantir que
 * atualizações de Swing ocorram na EDT, normalmente com
 * {@link javax.swing.SwingUtilities#invokeLater(Runnable)}. Exceções lançadas
 * por um listener são capturadas e impressas em {@code System.err}, sem
 * interromper o pipeline de log.</p>
 *
 * <p>A instância é configurada no {@code logback.xml}; não há estado estático:
 * {@link #find()} localiza o appender vigente no contexto do Logback.</p>
 *
 * @see LogViewerDialog
 * @see LogListener
 * @see LogEntry
 */
public class SwingLogAppender extends AppenderBase<ILoggingEvent> {
    /** Capacidade máxima do buffer circular de logs recentes. */
    private static final int BUFFER_SIZE = 1000;
    /** Buffer circular com os últimos eventos capturados. */
    private final BlockingQueue<LogEntry> logBuffer = new ArrayBlockingQueue<>(BUFFER_SIZE);
    /** Listeners ativos; lista concorrente permite alteração durante a iteração. */
    private final List<LogListener> listeners = new CopyOnWriteArrayList<>();
    
    /**
     * Cria o appender. A inicialização efetiva ocorre em {@link #start()},
     * invocado pelo Logback durante o carregamento da configuração.
     */
    public SwingLogAppender() {
        //System.out.println("SwingLogAppender construtor chamado");
    }

    /**
     * Marca o appender como iniciado no ciclo de vida do Logback.
     *
     * <p>Delega ao {@link AppenderBase#start()} e, a partir deste ponto, o
     * Logback passa a chamar {@link #append(ILoggingEvent)} para cada evento.
     * </p>
     */
    @Override
    public void start() {
        super.start();
        //System.out.println("SwingLogAppender iniciado");
    }

    /**
     * Registra um listener para receber novos eventos de log.
     *
     * @param listener listener a adicionar; ignorado se {@code null}
     */
    public void addListener(LogListener listener) {
        if (listener != null) {
            listeners.add(listener);
        }
    }

    /**
     * Remove um listener previamente registrado.
     *
     * @param listener listener a remover
     */
    public void removeListener(LogListener listener) {
        listeners.remove(listener);
    }

    /**
     * Retorna uma cópia dos logs recentes armazenados no buffer circular.
     *
     * <p>A cópia protege o estado interno contra modificações concorrentes
     * feitas pelo próprio buffer.</p>
     *
     * @return lista de entradas em ordem cronológica de inserção
     */
    public List<LogEntry> getRecentLogs() {
        return new ArrayList<>(logBuffer);
    }

    /**
     * Localiza a instância configurada no Logback, sem estado estático.
     *
     * <p>Obtém o {@code LoggerContext} via SLF4J, percorre os appenders do
     * logger raiz e devolve o primeiro que seja desta classe. Útil para
     * diálogos como {@link LogViewerDialog} que precisam assinar o appender
     * sem depender de variáveis globais.</p>
     *
     * @return o appender ativo ou {@code null} se não configurado/não
     *         encontrado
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

    /**
     * Converte o evento do Logback em {@link LogEntry}, armazena-o no buffer
     * circular e notifica todos os {@link LogListener}s.
     *
     * <p>Quando o buffer está cheio, descarta a entrada mais antiga
     * ({@link BlockingQueue#poll()}) para abrir espaço à nova. Cada listener
     * é chamado isoladamente; falhas são reportadas em {@code System.err} e
     * não impedem a entrega aos demais.</p>
     *
     * <p>Efeito colateral relevante: este método é chamado na thread que
     * produziu o log; listeners que atualizam Swing precisam reencaminhar a
     * atualização para a EDT.</p>
     *
     * @param event evento de log produzido pelo Logback
     */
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

    /**
     * Representa uma entrada de log imutável capturada pelo appender, usada
     * tanto pelo buffer ao vivo quanto pela visualização no
     * {@link LogViewerDialog}.
     */
    public static class LogEntry {
        /** Instante do log em milissegundos desde a época Unix. */
        private final long timestamp;
        /** Nome da thread que originou o log. */
        private final String thread;
        /** Nível do log (TRACE, DEBUG, INFO, WARN, ERROR). */
        private final String level;
        /** Nome do logger de origem. */
        private final String logger;
        /** Mensagem já formatada. */
        private final String message;

        /**
         * Cria uma entrada de log.
         *
         * @param timestamp instante em milissegundos desde a época Unix
         * @param thread nome da thread de origem
         * @param level nível do log
         * @param logger nome do logger
         * @param message mensagem formatada
         */
        public LogEntry(long timestamp, String thread, String level, String logger, String message) {
            this.timestamp = timestamp;
            this.thread = thread;
            this.level = level;
            this.logger = logger;
            this.message = message;
        }

        /**
         * Formata a entrada em texto de uma única linha contendo horário,
         * thread, nível, logger e mensagem.
         *
         * @return representação textual pronta para exibição na área de log
         */
        public String getFormattedMessage() {
            java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("HH:mm:ss.SSS");
            return sdf.format(new java.util.Date(timestamp)) + 
                   " [" + thread + "] " + 
                   level + " " + 
                   logger + " - " + 
                   message;
        }
        
        /**
         * Retorna o nível do log.
         *
         * @return nível textual (por exemplo, {@code "INFO"})
         */
        public String getLevel() {
            return level;
        }
    }

    /**
     * Callback de notificação de novos eventos de log.
     *
     * <p>Implementações são invocadas na thread que gerou o log; devem
     * transferir atualizações de Swing para a EDT.</p>
     */
    public interface LogListener {
        /**
         * Notifica a chegada de uma nova entrada de log.
         *
         * @param entry entrada recém-capturada
         */
        void onNewLogEntry(LogEntry entry);
    }
}