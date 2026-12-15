# Fase 07 — UI de rollback

## Objetivo
Oferecer na lista de plugins a opção de voltar para uma versão anterior
disponível em backup local, com confirmação, feedback e atualização coerente
do status de atualização.

## Depende de
- Fase 06 (estrutura de UI, listener e diálogo de operação).

## Entrega
Em `ui-core`:

- `PluginUpdateUiModel` (extensão):
  - quando `canRollback` for verdadeiro, expor rótulo `Voltar para <versão>`
    (candidato único) e lista ordenada decrescente para seleção quando houver
    mais de um;
  - desabilitar rollback durante verificação/atualização/rollback de qualquer
    plugin (ou do próprio plugin);
  - após rollback, refletir `updateAvailable` voltando a ser verdadeiro quando
    a versão restaurada for menor que a do catálogo.
- `GlobalSettingsController` (`PluginRow`):
  - exibir botão **Voltar para X** quando houver um único backup, ou
    `JComboBox<String>` + botão **Voltar** quando houver vários;
  - ao acionar, pedir confirmação (`JOptionPane`) informando a versão de
    origem/destino e que o plugin será recarregado;
  - desabilitar ações da linha, exibir progresso indeterminado (rollback é
    local) e chamar `service.rollback(pluginId, versão)` em background;
  - em sucesso (`whenComplete` + `SwingUtilities.invokeLater`): fechar
    progresso, notificar "Plugin restaurado para X", atualizar lista/status;
  - em falha: fechar progresso, mostrar diálogo de erro + notificação,
    recarregar a lista mantendo a versão atual íntegra;
  - refletir a lista de versões do `PluginUpdateStatus` (não consultar disco
    na EDT durante a construção da linha).
- Após update bem-sucedido, a linha deve passar a exibir a opção de voltar à
  versão anterior; após rollback, deve exibir novamente a atualização
  disponível (se houver) e permitir rollback reversível para a versão que
  acabou de sair.

## Fora de escopo
- Rollback remoto (baixar versão antiga do GitHub Pages).
- Recuperação pós-crash e mudança de política de retenção (já na Fase 03/08).

## Áreas previstas
`ui-core/src/main/java/com/dsg/ui/settings/PluginUpdateUiModel.java`,
`ui-core/src/main/java/com/dsg/ui/settings/GlobalSettingsController.java`,
testes em `ui-core/src/test/java/com/dsg/ui/settings/`.

## Plano de execução
1. Estender `PluginUpdateUiModel` com decisões de rollback e testes.
2. Adicionar controles de rollback na `PluginRow` (botão único/seletor).
3. Integrar confirmação, progresso, error handling e refresh pós-operação.
4. Validar manualmente com duas versões publicadas/backup local.

## Critérios de aceite
- Plugin sem backup não exibe controles de rollback.
- Plugin com um backup exibe "Voltar para X"; com vários, permite escolher a
  versão e o rótulo reflete a seleção.
- Confirmar rollback restaura a versão escolhida, recarrega menus (hooks da
  Fase 05) e mantém o estado ativo/desativado.
- Rollback de plugin desativado permanece desativado.
- Após rollback, a lista exibe atualização disponível de volta e o botão de
  rollback reversível quando aplicável.
- Falha de rollback mostra erro e mantém a versão atual funcional.

## Testes obrigatórios
- `PluginUpdateUiModelTest` (extensão): sem rollback, candidato único, múltiplos
  candidatos, estados de operação, pós-rollback com update disponível.
- Roteiro manual (registrar no `ESTADO.md`):
  1. instalar versão 1.0.0 e atualizar para 1.0.1 com catálogo/arquivos
     locais ou Pages;
  2. confirmar botão "Voltar para 1.0.0" e executar rollback;
  3. confirmar plugin 1.0.0 ativo, menu presente e badge de atualização de
     volta;
  4. repetir com plugin desativado e confirmar que continua desativado.
- Ao final:

```bash
mvn -B -pl pf4j-common,osgi,ui-core -am test
mvn -B -DskipTests package
```

## Guardrails
- Não duplicar chamadas de backend na UI: usar apenas `PluginUpdateService`.
- Toda atualização de componente Swing na EDT; diálogos de progresso sempre
  fechados em sucesso e erro (try/finally lógico).
- Não alterar contratos do core nesta fase; atualizar `ESTADO.md` e parar.
