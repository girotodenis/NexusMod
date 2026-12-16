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
 * Executa a recuperação e a manutenção dos plugins na inicialização da
 * aplicação.
 *
 * <p>Antes de o watcher de plugins começar a monitorar a pasta, esta rotina:
 * (1) chama {@link PluginUpdateRecovery#recover(PluginUpdatePaths, PluginBackupStore, PluginArtifactValidator)}
 * para concluir ou desfazer transações de atualização interrompidas por falhas
 * (marcador {@code pending-update.properties}); e (2) executa
 * {@link PluginUpdateMaintenance#run(int)} para limpar arquivos temporários,
 * remover backups corrompidos e aplicar a retenção de backups configurada por
 * {@code plugins.backup.keep}.</p>
 *
 * <p>A rotina é deliberadamente tolerante a falhas: qualquer erro é registrado
 * em log e engolido para não impedir o boot. Por isso deve ser chamada antes
 * do carregamento dos plugins, mas nunca é responsável por iniciar o
 * watcher.</p>
 *
 * <p>É uma classe utilitária sem estado, executada de forma síncrona na
 * thread de bootstrap.</p>
 */
public final class StartupRecovery {

	private static final Logger log = LoggerFactory.getLogger(StartupRecovery.class);

	/**
	 * Construtor privado para impedir instanciação da classe utilitária.
	 */
	private StartupRecovery() {
	}

	/**
	 * Executa a recuperação transacional e a manutenção dos artefatos de
	 * plugins para o diretório da aplicação informado.
	 *
	 * <p>Se {@code settingsService} for nulo ou não puder ler a configuração de
	 * retenção, usa {@link PluginUpdateSettings#DEFAULT_BACKUP_KEEP}. Qualquer
	 * falha (inclusive {@link Throwable}, garantindo que o boot continue) é
	 * registrada como erro no log e não é propagada.</p>
	 *
	 * @param appHome         diretório base da aplicação, de onde derivam as
	 *                        pastas de cache, backups e staging.
	 * @param settingsService serviço de configurações usado para ler
	 *                        {@code plugins.backup.keep}; pode ser {@code null}.
	 */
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
