package com.dsg.nexusmod.teste;

import javax.swing.JCheckBox;
import javax.swing.JPanel;
import javax.swing.UIManager;

import org.pf4j.Extension;
import org.pf4j.Plugin;
import org.pf4j.PluginWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.controller.ControllerRoot;
import com.dsg.nexusmod.controller.MenuItem;
import com.dsg.nexusmod.osgi.CoreResourses;
import com.dsg.nexusmod.osgi.OsgiPlugin;
import com.dsg.nexusmod.ui.ItemMenu;
import com.dsg.nexusmod.ui.SettingsContributor;
import com.dsg.nexusmod.ui.ThemeContributor;
import com.formdev.flatlaf.themes.FlatMacLightLaf;

public class TesteActivator extends Plugin {

	private static final Logger log = LoggerFactory.getLogger(TesteActivator.class);
	
	private static TesteActivator testePlugin;
	private static TesteController testeController;
	private static CoreResourses resourses;
	
    public TesteActivator(PluginWrapper wrapper) {
        super(wrapper);
    }
    
    public void start() {
    	if (testeController == null) {
    		testeController = new TesteController();
    	}
    	
    	testeController.start();
    }

    public void stop() {
    	if (testeController != null) {
			testeController.stop();
		}
    }
    
    public void delete() {
    	log.trace("delete");
    	if (testeController != null) {
    		testeController.stop();
    		testeController = null;
    	}
    }

    @Extension
    public static class OsgiPluginImpl implements OsgiPlugin {
		@Override
		public void load(CoreResourses resourses) {
			TesteActivator.resourses = resourses;
		}
    }

    @Extension
    public static class ItemMenuImpl implements ItemMenu {

		@Override
		public void addItemMenu(ControllerRoot root, com.dsg.nexusmod.osgi.Plugin plugin) {
			
			if(testeController == null) {
				testeController = new TesteController();
			}
			
			root.addMenuItem(MenuItem.builder()
										.text("Tela de Teste")
										.group("Teste")
										.order(1)
										.icon(UIManager.getIcon("FileChooser.detailsViewIcon"))
										.controller(()->testeController)
									.build()
			);
			
			
		}
    }

    @Extension
    public static class ThemeContributorImpl implements ThemeContributor {

		@Override
		public String id() {
			return "mac-light-contribuido";
		}

		@Override
		public String name() {
			return "Mac Light (contribuído)";
		}

		@Override
		public Class<? extends javax.swing.LookAndFeel> lookAndFeel() {
			return FlatMacLightLaf.class;
		}
    }

    @Extension
    public static class SettingsContributorImpl implements SettingsContributor {

		@Override
		public String id() {
			return "teste-plugin";
		}

		@Override
		public String title() {
			return "Plugin Teste";
		}

		@Override
		public JPanel createPanel() {
			JPanel panel = new JPanel();
			JCheckBox check = new JCheckBox("Exibir dica de boas-vindas");
			boolean current = "true".equals(
					resourses.getSettingsService() == null ? "false"
							: resourses.getSettingsService().get("teste-plugin", "show_tip", "false"));
			check.setSelected(current);
			check.addActionListener(e -> {
				if (resourses.getSettingsService() != null) {
					resourses.getSettingsService().set("teste-plugin", "show_tip", String.valueOf(check.isSelected()));
				}
			});
			panel.add(check);
			return panel;
		}
    }

}