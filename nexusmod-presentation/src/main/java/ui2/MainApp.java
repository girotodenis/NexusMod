package ui2;

import java.awt.BorderLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.util.Enumeration;

import javax.swing.Icon;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.UIManager;

import com.dsg.ui.AppUtilities;
import com.formdev.flatlaf.FlatDarculaLaf;

/**
 * Aplicação de demonstração/exercício da camada de apresentação.
 *
 * <p>Cria uma instância da janela principal via {@link AppUtilities#builder()},
 * configurando título, tamanho e o Look &amp; Feel {@link FlatDarculaLaf}.
 * Os exemplos de itens de menu e de conteúdos aninhados permanecem no código
 * como comentários para estudo de uso da API de UI (navegação, badges,
 * diálogos e troca de temas).</p>
 *
 * @see AppUtilities
 * @see com.dsg.ui.AppController
 */
public class MainApp {
	
	
    /**
     * Ponto de entrada da demonstração: monta e exibe a janela principal.
     *
     * @param args argumentos de linha de comando (não utilizados)
     */
    public static void main(String[] args) {
    	
//           mainPanel.addMenuItem("Menu Modal ", UIManager.getIcon("FileView.directoryIcon"), (itemMenu) -> {
           	  
//           });
           // Adicionar um item com sub-itens
    	
    	AppUtilities.builder()
    		.title("teste")
    		.size(1024, 768)
    		.lookAndFeel(FlatDarculaLaf.class)
//    		.addMenuItem("Menu 1 Tela Icons", UIManager.getIcon("FileView.directoryIcon"), (itemMenu) -> mainPanel.showContent(createSubItemPanel("Menu 1")))
//	    	.addMenuItem("Menu 2 BadgeNumber ", UIManager.getIcon("FileView.directoryIcon"), (itemMenu) -> itemMenu.setBadgeNumber(2))
//	    	.addMenuItem("Menu Modal ", UIManager.getIcon("FileView.directoryIcon"), (itemMenu) -> {
//	    		JPanel content = new JPanel();
//                content.setLayout(new BorderLayout());
//                content.add(new JLabel("Este é o conteúdo da modal", SwingConstants.CENTER), BorderLayout.CENTER);
//                // Botões do rodapé
//                JButton button1 = new JButton("Salvar");
//                JButton button2 = new JButton("Cancelar");
//                JButton[] footerButtons = null;//{button1, button2};
//                // Abre a modal
//                mainPanel.toast("Erro", "Erro 123 123 123", UIManager.getIcon("OptionPane.errorIcon"), Color.RED);
//	    	})
//	    	.addMenuItem("Menu 3","SubItem 3.2 FlatMacDarkLaf", UIManager.getIcon("FileView.floppyDriveIcon"), (itemMenu) -> mainPanel.updateAll(FlatMacDarkLaf.class))
//	    	.addMenuItem("Menu 3","SubItem 3.2 FlatDarculaLaf", UIManager.getIcon("FileChooser.homeFolderIcon"), (itemMenu) -> mainPanel.updateAll(FlatDarculaLaf.class))
//	    	.addMenuItem("Menu 3","SubItem 3.3 FlatIntelliJLaf", UIManager.getIcon("HelpButton.icon"), (itemMenu) -> mainPanel.updateAll(FlatIntelliJLaf.class))
//	    	.addMenuItem("Menu 3","SubItem 3.4 FlatMacLightLaf", UIManager.getIcon("Tree.leafIcon"), (itemMenu) -> mainPanel.updateAll(FlatMacLightLaf.class))
    	.build();
    }
    
    
    
    /**
     * Cria um painel de exemplo exibindo um título e uma grade com todos os
     * ícones disponíveis nos padrões do {@link UIManager}.
     *
     * <p>Percorre as chaves dos defaults do {@link UIManager}, seleciona os
     * ícones e os exibe em um {@link GridLayout}. Utilizado apenas como
     * conteúdo de demonstração nos itens de menu comentados.</p>
     *
     * @param content texto exibido como título do painel
     * @return painel Swing montado
     */
    private static JPanel createSubItemPanel(String content) {
    	JPanel panel = new JPanel();
        panel.setLayout(new BorderLayout()); // Usar BorderLayout para adicionar título e tabela

        // Adicionar título
        JLabel titleLabel = new JLabel(content);
        titleLabel.setFont(new Font("Arial", Font.BOLD, 16));
        panel.add(titleLabel, BorderLayout.NORTH);

        // Criar um painel para os ícones
        JPanel iconPanel = new JPanel();
        iconPanel.setLayout(new GridLayout(0, 3)); // 0 linhas e 5 colunas

        // Adicionar ícones ao painel
        Enumeration<Object> keys = UIManager.getDefaults().keys();
        while (keys.hasMoreElements()) {
            Object valor = keys.nextElement();
            if (valor instanceof String) {
                String key = (String) valor;
                Icon icon = UIManager.getIcon(key);
                if (icon != null) {
                    JLabel iconLabel = new JLabel(key, icon, JLabel.CENTER);
//                    iconLabel.setForeground(Color.WHITE);
                    iconLabel.setHorizontalAlignment(JLabel.CENTER);
                    iconPanel.add(iconLabel);
                }
            }
        }

        // Adicionar o painel de ícones ao painel principal
        panel.add(iconPanel, BorderLayout.CENTER);
        
        return panel;
    }

    
}