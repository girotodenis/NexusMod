package com.dsg.ui;

import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.lang.reflect.InvocationTargetException;
import java.util.function.Consumer;

import javax.swing.Icon;
import javax.swing.JFrame;
import javax.swing.LookAndFeel;
import javax.swing.SwingUtilities;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.events.EventBus;
import com.dsg.ui.componente.CustomSideMenu;
import com.dsg.ui.componente.NotificacaoEvent;
import com.dsg.ui.componente.TaskNotificationManager;
import com.dsg.ui.icons.AppLogo;
import com.formdev.flatlaf.FlatDarculaLaf;

/**
 * Fachada utilitária responsável por montar e exibir a janela principal
 * ({@link JFrame}) da aplicação Swing, facilitando o uso em modo
 * programático e em testes manuais.
 *
 * <p>Normalmente é obtida por meio do método fluente {@link #builder()}, que
 * devolve um {@link CustomModalBuilder}. O builder acumula configurações
 * (título, tamanho, Look &amp; Feel, itens de menu e barramento de eventos) e,
 * ao chamar {@link CustomModalBuilder#build()}, instancia o
 * {@link AppController} e esta classe.</p>
 *
 * <p>Responsabilidades principais:</p>
 * <ul>
 *   <li>Criar a janela e associar a ela o painel raiz fornecido por
 *       {@link AppController#getPanel()};</li>
 *   <li>Configurar título, tamanho, logo/ícone da janela, operação de
 *       fechamento e centralização no monitor principal;</li>
 *   <li>Garantir que toda manipulação de componentes Swing aconteça na EDT
 *       (<i>Event Dispatch Thread</i>) por meio de
 *       {@link SwingUtilities#invokeLater(Runnable)};</li>
 *   <li>Expor os objetos criados via {@link #getMain()} e {@link #getFrame()}
 *       para inspeção ou integração.</li>
 * </ul>
 *
 * <p>Efeitos colaterais: ao ser construída, a janela é exibida
 * ({@link JFrame#setVisible(boolean)}) de forma assíncrona na EDT e o
 * aplicativo é encerrado ao fechar a janela
 * ({@link JFrame#EXIT_ON_CLOSE}).</p>
 *
 * @see CustomModalBuilder
 * @see AppController
 * @see JPanelApp
 */
public class AppUtilities {
	
	private static final Logger log = LoggerFactory.getLogger(AppUtilities.class);
	
	/** Controller principal que compõe cabeçalho, menu, conteúdo e rodapé. */
	private AppController main;
	/** Janela Swing que hospeda o painel do controller. */
	private JFrame frame;
	
	/**
	 * Construtor privado que configura a janela na EDT e, opcionalmente, a exibe.
	 *
	 * <p>Registra o painel do {@link AppController} como content pane e posiciona
	 * a janela no centro do monitor principal. A configuração é sempre executada de
	 * forma síncrona na EDT; quando {@code showOnBuild} é {@code true} a janela já é
	 * exibida ao retornar.</p>
	 *
	 * @param title título exibido na barra da janela
	 * @param width largura inicial em pixels
	 * @param height altura inicial em pixels
	 * @param mainPanel controller principal cujo painel será exibido
	 * @param frame janela previamente criada pelo builder
	 * @param showOnBuild se {@code true}, exibe a janela imediatamente
	 */
	private AppUtilities(String title, int width, int height, AppController mainPanel, JFrame frame,
			boolean showOnBuild) {
		this.main = mainPanel;
		this.frame = frame;

		runOnEdtSync(() -> {
			frame.setTitle(title);
			frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
			frame.setSize(width, height);
			AppLogo.applyTo(frame);
			frame.setContentPane(mainPanel.getPanel());
			center(frame);
			if (showOnBuild) {
				frame.setVisible(true);
			}
		});
	}

	/**
	 * Torna a janela principal visível na EDT.
	 *
	 * <p>Usado pelo bootstrap para exibir a janela somente após o término da
	 * inicialização (splash screen e carregamento de plugins).</p>
	 */
	public void show() {
		if (frame == null) {
			return;
		}
		runOnEdtSync(() -> {
			frame.setVisible(true);
			frame.toFront();
			frame.requestFocus();
		});
	}

	private static void center(JFrame frame) {
		try {
			GraphicsEnvironment ge = GraphicsEnvironment.getLocalGraphicsEnvironment();
			GraphicsDevice gd = ge.getDefaultScreenDevice();
			Rectangle bounds = gd.getDefaultConfiguration().getBounds();
			int x = bounds.x + (bounds.width - frame.getWidth()) / 2;
			int y = bounds.y + (bounds.height - frame.getHeight()) / 2;
			frame.setLocation(x, y);
		} catch (RuntimeException e) {
			frame.setLocationRelativeTo(null);
		}
	}

	private static void runOnEdtSync(Runnable task) {
		if (SwingUtilities.isEventDispatchThread()) {
			task.run();
			return;
		}
		try {
			SwingUtilities.invokeAndWait(task);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException("Interrompido aguardando a EDT", e);
		} catch (InvocationTargetException e) {
			Throwable cause = e.getCause();
			if (cause instanceof RuntimeException runtime) {
				throw runtime;
			}
			if (cause instanceof Error error) {
				throw error;
			}
			throw new IllegalStateException(cause);
		}
	}

	/**
	 * Cria um novo builder fluente para montar a janela principal.
	 *
	 * @return instância de {@link CustomModalBuilder} para encadear as
	 *         configurações
	 * @see CustomModalBuilder
	 */
	public static CustomModalBuilder builder() {
		return new CustomModalBuilder();
	}
	
	/**
	 * Retorna o controller principal associado à janela.
	 *
	 * @return controller principal
	 */
	public AppController getMain() {
		return main;
	}

	/**
	 * Retorna a janela Swing criada para hospedar a aplicação.
	 *
	 * @return janela principal
	 */
	public JFrame getFrame() {
		return frame;
	}

	/**
	 * Builder fluente que concentra a criação do {@link AppController}, do
	 * painel raiz {@link JPanelApp} e da janela principal.
	 *
	 * <p>Cada método setter modifica o estado interno e devolve o próprio
	 * builder, permitindo encadeamento. As configurações que dependem de Swing
	 * devem ser chamadas na EDT; {@link #build()} constrói o controller e
	 * delega a exibição da janela a {@link AppUtilities}.</p>
	 *
	 * @see AppUtilities
	 */
	public static class CustomModalBuilder  {
		/** Título padrão da janela; substituído por {@link #title(String)}. */
		private String title = "-";
		/** Largura inicial padrão da janela em pixels. */
		private int frameWidth = 600; 
		/** Altura inicial padrão da janela em pixels. */
		private int frameHeight = 400;
		/** Look &amp; Feel aplicado ao painel principal. */
		private Class<? extends LookAndFeel> lookAndFeelClass = FlatDarculaLaf.class;
		/** Indica se a janela deve ser exibida já em {@link #build()}. */
		private boolean showOnBuild = true;
		/** Janela Swing, criada na EDT durante o build. */
		private JFrame frame;
		/** Painel raiz Swing, criado na EDT sob demanda. */
		private JPanelApp main;
		/** Barramento de eventos do host; padrão é {@link HostEventBus}. */
		private EventBus eventBus = new HostEventBus();
		/** Controller criado sob demanda em {@link #build()}. */
		private AppController controller;
		/** Instância construída em {@link #build()}. */
		private AppUtilities built;

		/**
		 * Define um barramento de eventos personalizado para o controller.
		 *
		 * <p>Ao informar um barramento não nulo, o controller em cache é
		 * descartado para que seja recriado em {@link #build()} com o novo
		 * barramento.</p>
		 *
		 * @param eventBus barramento de eventos; {@code null} é ignorado
		 * @return este builder para encadeamento
		 */
		public CustomModalBuilder eventBus(EventBus eventBus) {
			if (eventBus != null) {
				this.eventBus = eventBus;
				this.controller = null;
				this.built = null;
			}
			return this;
		}
		
		
		/**
		 * Aplica um Look &amp; Feel ao painel principal.
		 *
		 * @param classLook classe do Look &amp; Feel a ser instalado
		 * @return este builder para encadeamento
		 */
		public CustomModalBuilder lookAndFeel(Class<? extends LookAndFeel> classLook) {
			log.trace("lookAndFeel");
			if (classLook != null) {
				this.lookAndFeelClass = classLook;
				if (main != null) {
					runOnEdtSync(() -> main.updateAll(classLook));
				}
			}
			return this;
		}

		/**
		 * Define se a janela deve ser exibida automaticamente ao final de
		 * {@link #build()}. O padrão é {@code true}; o bootstrap usa
		 * {@code false} para exibir a janela somente após a splash screen.
		 *
		 * @param showOnBuild {@code true} para exibir no build
		 * @return este builder para encadeamento
		 */
		public CustomModalBuilder showOnBuild(boolean showOnBuild) {
			this.showOnBuild = showOnBuild;
			return this;
		}
		
		/**
		 * Define o título exibido na barra da janela.
		 *
		 * @param title novo título
		 * @return este builder para encadeamento
		 */
		public CustomModalBuilder title(String title) {
			this.title = title;
			return this;
		}
		
		/**
		 * Define o tamanho inicial da janela.
		 *
		 * @param width largura em pixels
		 * @param height altura em pixels
		 * @return este builder para encadeamento
		 */
		public CustomModalBuilder size(int width, int height) {
			frameWidth = width;
			frameHeight = height;
			return this;
		}
		
		/**
		 * Adiciona um item de primeiro nível ao menu lateral, sem grupo.
		 *
		 * @param text rótulo exibido no menu
		 * @param icon ícone associado ao item
		 * @param action callback executado ao clicar no item
		 * @return este builder para encadeamento
		 * @see JPanelApp#addMenuItem(String, Icon, java.util.function.Consumer)
		 */
		public CustomModalBuilder addMenuItem(String text, Icon icon, Consumer<CustomSideMenu.MenuItem> action) {
			mainPanel().addMenuItem(text, icon, action);
			return this;
		}
		
		/**
		 * Adiciona um item de menu agrupado sob um grupo (categoria).
		 *
		 * @param group nome do grupo pai
		 * @param text rótulo exibido no item
		 * @param icon ícone associado ao item
		 * @param action callback executado ao clicar no item
		 * @return este builder para encadeamento
		 * @see JPanelApp#addMenuItem(String, String, Icon, java.util.function.Consumer)
		 */
		public CustomModalBuilder addMenuItem(String group, String text, Icon icon, Consumer<CustomSideMenu.MenuItem> action) {
			mainPanel().addMenuItem(group, text, icon, action);
			return this;
		}
		
		/**
		 * Finaliza a construção: cria o {@link AppController} (se ainda não
		 * existir) e instancia {@link AppUtilities}, que exibirá a janela na
		 * EDT.
		 *
		 * @return instância de {@link AppUtilities} com o controller e a
		 *         janela configurados
		 */
		public AppUtilities build() {
			runOnEdtSync(() -> {
				if (built != null) {
					return;
				}
				JPanelApp panel = mainPanel();
				if (frame == null) {
					frame = new JFrame(title);
				}
				if (controller == null) {
					controller = new AppController(panel, frame, eventBus);
				}
				built = new AppUtilities(title, frameWidth, frameHeight, controller, frame, showOnBuild);
			});
			return built;
		}

		private JPanelApp mainPanel() {
			if (main == null) {
				runOnEdtSync(() -> {
					if (main == null) {
						main = new JPanelApp(lookAndFeelClass);
					}
				});
			}
			return main;
		}
		
	}

}
