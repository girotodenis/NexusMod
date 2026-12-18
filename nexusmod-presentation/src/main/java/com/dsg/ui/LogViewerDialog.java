package com.dsg.ui;


import javax.swing.*;
import javax.swing.text.*;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import javax.swing.text.StyleConstants;

import com.dsg.ui.icons.AppLogo;

/**
 * Diálogo não modal de visualização de logs da aplicação.
 *
 * <p>Combina duas fontes de dados, selecionáveis no combo "Origem":</p>
 * <ul>
 *   <li><strong>Buffer (ao vivo)</strong>: entradas recentes do
 *       {@link SwingLogAppender} vigente e novos eventos recebidos em tempo
 *       real como {@link SwingLogAppender.LogListener};</li>
 *   <li><strong>Arquivos diários</strong>: arquivos
 *       {@code sistema_AAAA_MM_DD.log} encontrados em
 *       {@code <app.home>/logs}, exibindo as últimas 500 linhas.</li>
 * </ul>
 *
 * <p>Recursos adicionais: filtro por nível mínimo (ALL, TRACE, DEBUG, INFO,
 * WARN, ERROR), coloração por nível via estilos de {@link StyledDocument},
 * rolagem automática, botão limpar, fechamento por Escape/botão e remoção
 * automática do listener ao fechar ({@link #dispose()}).</p>
 *
 * <p>O diálogo é criado e manipulado na EDT. Como o appender pode notificar em
 * outras threads, {@link #onNewLogEntry(SwingLogAppender.LogEntry)} agenda a
 * atualização do documento com
 * {@link SwingUtilities#invokeLater(Runnable)}.</p>
 *
 * @see SwingLogAppender
 * @see SwingLogAppender.LogListener
 */
public class LogViewerDialog extends JDialog implements SwingLogAppender.LogListener {
    private static final long serialVersionUID = -7111889344264519445L;
	/** Área de texto não editável onde os logs são exibidos. */
	private JTextPane logTextPane;
    /** Documento estilizado do painel de texto, usado para inserir linhas coloridas. */
    private StyledDocument doc;
    /** Estilos de texto indexados pelo nível de log. */
    private Map<String, Style> levelStyles = new HashMap<>();
    /** Combo que seleciona o filtro de nível mínimo. */
    private JComboBox<String> logLevelFilter;
    /** Combo que seleciona a origem: buffer ao vivo ou arquivo de log. */
    private JComboBox<String> sourceCombo;
    /** Indica se a barra de rolagem deve acompanhar as novas linhas. */
    private boolean autoScroll = true;
    /** Nome do arquivo histórico em exibição ou {@code null} para buffer ao vivo. */
    private String currentFile = null;

    /**
     * Cria e exibe um diálogo de visualização de logs
     * 
     * @param parent O componente pai (geralmente o JFrame principal)
     */
    public static void showLogViewer(Component parent) {
        Frame parentFrame = parent instanceof Frame ? 
                (Frame) parent : 
                (Frame) SwingUtilities.getWindowAncestor(parent);
        
        LogViewerDialog dialog = new LogViewerDialog(parentFrame);
        dialog.setVisible(true);
    }

    /**
     * Constrói o diálogo, monta os componentes, aplica estilos, carrega logs
     * recentes e se inscreve no {@link SwingLogAppender} vigente.
     *
     * <p>Também registra um {@link WindowAdapter} que remove este diálogo da
     * lista de listeners do appender ao fechar a janela. Deve ser invocado na
     * EDT.</p>
     *
     * @param parent janela pai (pode ser {@code null})
     */
    private LogViewerDialog(Frame parent) {
        super(parent, "Visualizador de Logs", false); // não-modal
        AppLogo.applyTo(this);
        setSize(900, 600);
        setLocationRelativeTo(parent);
        setLayout(new BorderLayout());
        
        initComponents();
        setupStyles();
        loadRecentLogs();
        
        // Registra como listener de logs
        SwingLogAppender appender = SwingLogAppender.find();
        if (appender != null) {
            appender.addListener(this);
        }
        
        // Remove o listener quando a janela for fechada
        addWindowListener(new WindowAdapter() {
            /**
             * Remove este diálogo como listener do appender ao fechar a janela.
             *
             * @param e evento de fechamento
             */
            @Override
            public void windowClosing(WindowEvent e) {
                SwingLogAppender appender = SwingLogAppender.find();
                if (appender != null) {
                    appender.removeListener(LogViewerDialog.this);
                }
            }
        });
        
        // Teste direto no documento
//        try {
//            doc.insertString(doc.getLength(), "=== Visualizador de Logs Iniciado ===\n", null);
//        } catch (BadLocationException ex) {
//            ex.printStackTrace();
//        }
    }

    /**
     * Monta a hierarquia de componentes Swing do diálogo: cabeçalho, painel de
     * controles (origem, filtro de nível, limpar, rolagem automática), área de
     * texto com barra de rolagem e rodapé com o botão Fechar.
     *
     * <p>Registra também a tecla Escape como atalho para {@link #dispose()} e
     * define o botão Fechar como botão padrão do root pane.</p>
     */
    private void initComponents() {
        // Header
        JPanel headerPanel = new JPanel(new FlowLayout(FlowLayout.CENTER));
        JLabel titleLabel = new JLabel("Visualizador de Logs");
        titleLabel.setFont(new Font("Arial", Font.BOLD, 18));
        headerPanel.add(titleLabel);
        add(headerPanel, BorderLayout.NORTH);
        
        // Conteúdo principal
        JPanel contentPanel = new JPanel(new BorderLayout());
        contentPanel.setBorder(BorderFactory.createEmptyBorder(10, 20, 10, 20));
        
        // Área de texto para logs
        logTextPane = new JTextPane();
        logTextPane.setEditable(false);
        doc = logTextPane.getStyledDocument();
        JScrollPane scrollPane = new JScrollPane(logTextPane);
        
        // Painel de controles
        JPanel controlPanel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        
        // Origem: buffer ao vivo ou arquivo diário
        sourceCombo = new JComboBox<>(buildSourceOptions());
        sourceCombo.addActionListener(e -> reloadLogs());
        
        // Filtro de nível
        logLevelFilter = new JComboBox<>(new String[]{"ALL", "TRACE", "DEBUG", "INFO", "WARN", "ERROR"});
        logLevelFilter.setSelectedItem("ALL");
        logLevelFilter.addActionListener(e -> reloadLogs());
        
        // Botão limpar
        JButton clearButton = new JButton("Limpar");
        clearButton.addActionListener(e -> clearLogs());
        
        // Checkbox rolagem automática
        JCheckBox autoScrollCheckBox = new JCheckBox("Rolagem Automática", true);
        autoScrollCheckBox.addActionListener(e -> autoScroll = autoScrollCheckBox.isSelected());
        
        // Adiciona componentes ao painel de controle
        controlPanel.add(new JLabel("Origem:"));
        controlPanel.add(sourceCombo);
        controlPanel.add(new JLabel("Filtro:"));
        controlPanel.add(logLevelFilter);
        controlPanel.add(clearButton);
        controlPanel.add(autoScrollCheckBox);
        
        // Adiciona componentes ao painel de conteúdo
        contentPanel.add(controlPanel, BorderLayout.NORTH);
        contentPanel.add(scrollPane, BorderLayout.CENTER);
        add(contentPanel, BorderLayout.CENTER);
        
        // Footer com botão fechar
        JPanel footerPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton closeButton = new JButton("Fechar");
        closeButton.addActionListener(e -> dispose());
        footerPanel.add(closeButton);
        add(footerPanel, BorderLayout.SOUTH);
        
        // Tecla Escape fecha o diálogo
        getRootPane().registerKeyboardAction(
                e -> dispose(),
                KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_ESCAPE, 0),
                JComponent.WHEN_IN_FOCUSED_WINDOW
        );
        
        // Botão fechar como default
        getRootPane().setDefaultButton(closeButton);
    }

    /**
     * Registra os estilos de exibição por nível de log (INFO preto, DEBUG azul,
     * WARN laranja, ERROR vermelho em negrito e TRACE cinza).
     */
    private void setupStyles() {
        Style defaultStyle = StyleContext.getDefaultStyleContext().getStyle(StyleContext.DEFAULT_STYLE);
        
        Style infoStyle = logTextPane.addStyle("INFO", defaultStyle);
        StyleConstants.setForeground(infoStyle, Color.BLACK);
        
        Style debugStyle = logTextPane.addStyle("DEBUG", defaultStyle);
        StyleConstants.setForeground(debugStyle, Color.BLUE);
        
        Style warnStyle = logTextPane.addStyle("WARN", defaultStyle);
        StyleConstants.setForeground(warnStyle, Color.ORANGE);
        
        Style errorStyle = logTextPane.addStyle("ERROR", defaultStyle);
        StyleConstants.setForeground(errorStyle, Color.RED);
        StyleConstants.setBold(errorStyle, true);
        
        Style traceStyle = logTextPane.addStyle("TRACE", defaultStyle);
        StyleConstants.setForeground(traceStyle, Color.GRAY);
        
        levelStyles.put("INFO", infoStyle);
        levelStyles.put("DEBUG", debugStyle);
        levelStyles.put("WARN", warnStyle);
        levelStyles.put("ERROR", errorStyle);
        levelStyles.put("TRACE", traceStyle);
    }

    /**
     * Carrega no documento as entradas recentes do buffer ao vivo do appender,
     * respeitando o filtro de nível selecionado.
     *
     * <p>Se não houver appender configurado, nada é exibido.</p>
     */
    private void loadRecentLogs() {
        SwingLogAppender appender = SwingLogAppender.find();
        for (SwingLogAppender.LogEntry entry : appender == null ? java.util.List.<SwingLogAppender.LogEntry>of() : appender.getRecentLogs()) {
            if (shouldDisplayLog(entry)) {
                appendLog(entry);
            }
        }
    }

    /**
     * Recarrega a visualização conforme a origem selecionada no combo:
     * limpa o documento e exibe o buffer ao vivo ou as linhas do arquivo
     * histórico escolhido.
     *
     * <p>Também atualiza {@link #currentFile}, que passa a suprimir a exibição
     * de novos logs ao vivo enquanto um arquivo estiver aberto.</p>
     */
    private void reloadLogs() {
        clearLogs();
        Object selected = sourceCombo.getSelectedItem();
        if (selected == null || "Buffer (ao vivo)".equals(selected.toString())) {
            currentFile = null;
            loadRecentLogs();
        } else {
            currentFile = selected.toString();
            loadFile(currentFile);
        }
    }

    /**
     * Monta as opções do combo de origem: "Buffer (ao vivo)" seguido dos nomes
     * dos arquivos {@code sistema_AAAA_MM_DD.log} em
     * {@code <app.home>/logs}, ordenados do mais recente para o mais antigo.
     *
     * <p>Depende da propriedade de sistema {@code app.home}; se ausente,
     * apenas a opção de buffer ao vivo é retornada.</p>
     *
     * @return vetor de opções para o combo de origem
     */
    private String[] buildSourceOptions() {
        List<String> options = new ArrayList<>();
        options.add("Buffer (ao vivo)");

        String appHome = System.getProperty("app.home");
        if (appHome != null) {
            File logsDir = new File(appHome, "logs");
            File[] files = logsDir.listFiles((dir, name) -> name.matches("sistema_\\d{4}_\\d{2}_\\d{2}\\.log"));
            if (files != null) {
                java.util.Arrays.stream(files)
                        .map(File::getName)
                        .sorted(Comparator.reverseOrder())
                        .forEach(options::add);
            }
        }
        return options.toArray(new String[0]);
    }

    /**
     * Carrega as últimas 500 linhas de um arquivo de log diário no documento.
     *
     * <p>Usa a propriedade {@code app.home} para localizar o diretório
     * {@code logs}. Silenciosamente retorna se a propriedade não existir ou o
     * arquivo não for encontrado; erros de E/S são impressos no stderr.</p>
     *
     * @param fileName nome do arquivo de log dentro do diretório {@code logs}
     */
    private void loadFile(String fileName) {
        String appHome = System.getProperty("app.home");
        if (appHome == null) {
            return;
        }
        Path file = Path.of(appHome, "logs", fileName);
        if (!Files.exists(file)) {
            return;
        }
        try (Stream<String> lines = Files.lines(file)) {
            List<String> tail = lines.skip(Math.max(0, 0)).toList();
            int from = Math.max(0, tail.size() - 500);
            for (String line : tail.subList(from, tail.size())) {
                appendRaw(line);
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    /**
     * Insere uma linha crua de arquivo no documento, aplicando o estilo
     * correspondente ao nível inferido da linha.
     *
     * @param line linha de log lida do arquivo
     */
    private void appendRaw(String line) {
        String level = extractLevel(line);
        Style style = levelStyles.getOrDefault(level,
                StyleContext.getDefaultStyleContext().getStyle(StyleContext.DEFAULT_STYLE));
        try {
            doc.insertString(doc.getLength(), line + "\n", style);
            if (autoScroll) {
                logTextPane.setCaretPosition(doc.getLength());
            }
        } catch (BadLocationException e) {
            e.printStackTrace();
        }
    }

    /**
     * Infere o nível de log de uma linha textual procurando tokens como
     * {@code " INFO "}, {@code " ERROR "} etc.
     *
     * @param line linha de log
     * @return nível identificado ou {@code "INFO"} como valor padrão
     */
    private String extractLevel(String line) {
        for (String level : new String[]{"TRACE", "DEBUG", "INFO", "WARN", "ERROR"}) {
            if (line.contains(" " + level + " ")) {
                return level;
            }
        }
        return "INFO";
    }

    /**
     * Remove todo o conteúdo do documento de texto.
     */
    private void clearLogs() {
        try {
            doc.remove(0, doc.getLength());
        } catch (BadLocationException ex) {
            ex.printStackTrace();
        }
    }

    /**
     * Gera log de exemplo nos cinco níveis via SLF4J e insere uma linha de
     * teste diretamente no documento.
     *
     * <p>Método auxiliar de diagnóstico; não é chamado pelo fluxo normal do
     * diálogo.</p>
     */
    private void generateTestLogs() {
        org.slf4j.Logger logger = org.slf4j.LoggerFactory.getLogger("TestLogger");
        logger.trace("Log de teste TRACE");
        logger.debug("Log de teste DEBUG");
        logger.info("Log de teste INFO");
        logger.warn("Log de teste WARN");
        logger.error("Log de teste ERROR");
        
        // Teste direto no documento
        try {
            doc.insertString(doc.getLength(), "=== Log inserido diretamente ===\n", null);
        } catch (BadLocationException ex) {
            ex.printStackTrace();
        }
    }

    /**
     * Callback do {@link SwingLogAppender} executado quando surge novo log.
     *
     * <p>Ignora eventos enquanto um arquivo histórico estiver aberto
     * ({@code currentFile != null}) e, se o nível passar no filtro, agenda a
     * inserção na EDT com {@link SwingUtilities#invokeLater(Runnable)}.</p>
     *
     * @param entry novo registro de log
     */
    @Override
    public void onNewLogEntry(SwingLogAppender.LogEntry entry) {
        if (currentFile != null) {
            return; // exibindo um arquivo histórico, não o buffer ao vivo
        }
        if (shouldDisplayLog(entry)) {
            SwingUtilities.invokeLater(() -> appendLog(entry));
        }
    }

    /**
     * Verifica se a entrada deve ser exibida segundo o filtro de nível do
     * combo. Cada nível funciona como piso mínimo (por exemplo, WARN exibe
     * WARN e ERROR).
     *
     * @param entry entrada a ser testada
     * @return {@code true} se a entrada deve ser exibida
     */
    private boolean shouldDisplayLog(SwingLogAppender.LogEntry entry) {
        String selectedLevel = (String) logLevelFilter.getSelectedItem();
        if ("ALL".equals(selectedLevel)) {
            return true;
        }
        
        String entryLevel = entry.getLevel();
        switch (selectedLevel) {
            case "TRACE": return true;
            case "DEBUG": return !entryLevel.equals("TRACE");
            case "INFO": return !entryLevel.equals("TRACE") && !entryLevel.equals("DEBUG");
            case "WARN": return entryLevel.equals("WARN") || entryLevel.equals("ERROR");
            case "ERROR": return entryLevel.equals("ERROR");
            default: return true;
        }
    }

    /**
     * Adiciona uma entrada formatada ao documento com o estilo do seu nível e,
     * se a rolagem automática estiver ativa, move o cursor para o final.
     *
     * @param entry entrada de log a inserir
     */
    private void appendLog(SwingLogAppender.LogEntry entry) {
        try {
            Style style = levelStyles.getOrDefault(entry.getLevel(), 
                StyleContext.getDefaultStyleContext().getStyle(StyleContext.DEFAULT_STYLE));
            
            doc.insertString(doc.getLength(), entry.getFormattedMessage() + "\n", style);
            
            if (autoScroll) {
                logTextPane.setCaretPosition(doc.getLength());
            }
        } catch (BadLocationException e) {
            e.printStackTrace();
        }
    }

    /**
     * Descarta o diálogo e garante a remoção deste listener do
     * {@link SwingLogAppender} vigente antes de fechar a janela.
     *
     * <p>Sobrescreve {@link JDialog#dispose()} para evitar vazamento de
     * referências ao diálogo no appender.</p>
     */
    @Override
    public void dispose() {
        SwingLogAppender appender = SwingLogAppender.find();
        if (appender != null) {
            appender.removeListener(this);
        }
        super.dispose();
    }
}