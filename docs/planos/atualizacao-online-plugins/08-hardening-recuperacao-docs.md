# Fase 08 — Recuperação pós-crash, limpeza, notificação e documentação

## Objetivo
Fechar a feature com resiliência a interrupções, limpeza de temporários,
notificação única por versão, documentação sincronizada e validação completa
(unitária, integração e manual) dos critérios de aceite.

## Depende de
- Fases 01 a 07 concluídas.

## Entrega
Em `osgi`:

- `PluginUpdateRecovery`:
  - `PluginInstaller` grava um marcador de transação
    `plugin-backups/<pluginId>/pending-update.properties`
    (`pluginId`, `previousVersion`, `targetVersion`, `stagedJar`, `step`)
    antes de remover a versão atual e remove-o ao final do sucesso ou da
    compensação;
  - na inicialização, **antes** de iniciar `PluginLoader.startMonitoring`,
    `PluginUpdateRecovery.recover(paths, backupStore, validator)` percorre
    marcadores pendentes:
    - se o JAR alvo estiver em `plugins/` e válido para `targetVersion`,
      apenas remove marcador/staging (transação já concluída);
    - caso contrário, restaura o JAR de backup da versão anterior para
      `plugins/` (se ainda não estiver lá), remove staging/part e apaga o
      marcador;
    - preserva o estado desativado (não altera `plugins.disabled`);
    - registra relatório no log (plugin, versão restaurada, ação).
  - chamada em `Main` antes do monitoramento de plugins; nunca lança exceção
    que impeça o boot (log + continua).
- `PluginUpdateMaintenance` (ou métodos equivalentes):
  - limpeza no startup de `plugin-cache/*.part` e arquivos temporários;
  - `prune` dos backups respeitando `plugins.backup.keep`;
  - verificação/remoção de backups corrompidos dentro de
    `plugin-backups/<id>/`.
- Notificação única por versão:
  - em `ui-core`, `PluginUpdateNotificationTracker` usando `SettingsService`
    (`system`, chave `plugins.update.lastNotified.<pluginId>`) com
    `shouldNotify(pluginId, version)` e `markNotified(pluginId, version)`;
  - `GlobalSettingsController` (listener de status) dispara
    `root.addNotification("Nova versão X do plugin Y disponível", INFO)` uma
    única vez por plugin/versão e persiste a marcação;
  - falha ao persistir não impede a UI.
- Documentação:
  - atualizar `docs/atualizacao-online-plugins.md` para refletir nomes finais
    de classes/configurações e o uso de `metadata.properties` nos backups (se
    divergente do desenho inicial);
  - atualizar `README.md` do NexusMod com a feature na lista de
    características e configuração da URL do catálogo XML;
  - manter exemplos em `exemplos/github-plugins/` e README do repositório
    `plugin-renda` coerentes com URLs e nomes de artefatos publicados.
- Auditoria final de segurança: HTTPS/allowlist em catálogo e download, XML
  sem DOCTYPE/XXE, limites de bytes, SHA-256 obrigatório, sanitização de ids e
  caminhos, logs sem dados sensíveis, nenhuma chamada de rede na EDT.

## Fora de escopo
- Novas funcionalidades além do desenho aprovado (loja de plugins,
  assinatura GPG, rollback remoto, auto-update do app).

## Áreas previstas
`osgi/src/main/java/com/dsg/nexusmod/updates/`,
`osgi/src/main/java/com/dsg/nexusmod/Main.java`,
`ui-core/src/main/java/com/dsg/ui/settings/`,
`docs/atualizacao-online-plugins.md`, `README.md`, testes em `osgi/src/test`
e `ui-core/src/test`.

## Plano de execução
1. Implementar marcador pendente + `PluginUpdateRecovery` e integrar no
   `Main` antes do `PluginLoader`.
2. Implementar limpeza de cache/backups no startup.
3. Implementar `PluginUpdateNotificationTracker` e integrar na UI.
4. Atualizar documentação e corrigir divergências de desenho.
5. Executar suíte completa, build empacotado e roteiro manual E2E.

## Critérios de aceite
- Crash simulado entre backup e instalação da nova versão: na próxima
  inicialização o plugin volta à versão anterior válida, sem marcador
  pendente e sem `.part`.
- Transação concluída com marcador remanescente: recovery apenas limpa o
  marcador e mantém a versão nova.
- Backups além de `keep` são removidos; backups corrompidos não são
  oferecidos.
- Notificação de nova versão aparece uma única vez por plugin/versão.
- Documentação e README refletem a implementação real.
- Suíte completa (`mvn test`) e build (`mvn -DskipTests package`) passam.

## Testes obrigatórios
- `PluginUpdateRecoveryTest`: marcador com alvo válido presente; marcador com
  alvo ausente/corrompido restaura backup; `.part`/staging removidos; estado
  desativado preservado.
- `PluginUpdateMaintenanceTest`: limpeza de cache, retenção e remoção de
  backups inválidos.
- `PluginUpdateNotificationTrackerTest`: notifica uma vez, não repete mesma
  versão, notifica nova versão futura, tolera erro do `SettingsService`.
- Regressão completa: todos os testes das fases 01–08, `Pf4jOSGiAdapterInstallTest`
  e compilação do `dist`.
- Roteiro manual E2E (registrar resultado no `ESTADO.md`):
  1. publicar/atualizar catálogo XML apontando para um JAR novo de fixture ou
     plugin real no Pages;
  2. configurar URL em Configurações → Plugins, verificar badge e notificação
     única;
  3. atualizar, confirmar versão/menus, reiniciar app e confirmar estado;
  4. executar rollback e confirmar versão anterior;
  5. simular queda/interrupção com marcador pendente e confirmar recuperação
     no próximo boot;
  6. testar app offline (verificação não derruba o app).
- Ao final:

```bash
mvn test
mvn -B -DskipTests package
```

## Guardrails
- Recovery não pode impedir o boot mesmo com arquivos inválidos.
- Não alterar comportamento de plugins fora do fluxo de atualização.
- Finalizar `ESTADO.md` com todas as fases `[x]`, comando final e critérios
  de aceite do README verificados.
