package com.dsg.nexusmod.bootstrap;

import java.nio.file.Path;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.ui.SettingsService;
import com.dsg.nexusmod.updates.PluginArtifactValidator;
import com.dsg.nexusmod.updates.PluginBackupStore;
import com.dsg.nexusmod.updates.PluginUpdateMaintenance;
import com.dsg.nexusmod.updates.PluginUpdatePaths;
import com.dsg.nexusmod.updates.PluginUpdateRecovery;
import com.dsg.nexusmod.updates.PluginUpdateSettings;

/**
 * Use-case de recuperação/manutenção dos plugins executado na inicialização.
 */
public final class StartupRecovery {

	private static final Logger log = LoggerFactory.getLogger(StartupRecovery.class);

	private StartupRecovery() {
	}

	public static void run(Path appHome, SettingsService settingsService) {
		try {
			PluginUpdatePaths paths = new PluginUpdatePaths(appHome);
			PluginBackupStore backupStore = new PluginBackupStore(paths);
			PluginArtifactValidator validator = new PluginArtifactValidator();
			PluginUpdateRecovery.recover(paths, backupStore, validator);
			int backupKeep = PluginUpdateSettings.DEFAULT_BACKUP_KEEP;
			if (settingsService != null) {
				try {
					backupKeep = new PluginUpdateSettings(settingsService).backupKeep();
				} catch (RuntimeException e) {
					log.warn("Não foi possível ler plugins.backup.keep; usando valor padrão", e);
				}
			}
			new PluginUpdateMaintenance(paths, backupStore, validator).run(backupKeep);
		} catch (Throwable e) {
			log.error("Falha na recuperação/manutenção de inicialização dos plugins", e);
		}
	}
}
