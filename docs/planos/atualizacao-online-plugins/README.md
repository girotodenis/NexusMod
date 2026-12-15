# Plano de execução — atualização online de plugins (GitHub Pages + catálogo XML)

## Objetivo final

Permitir que o NexusMod verifique um catálogo XML publicado no GitHub Pages,
identifique novas versões de plugins instalados, marque-os na lista de
plugins, baixe/valide/instale a nova versão sem reiniciar o app e ofereça
rollback para a versão anterior a partir de backup local.

O projeto de referência (arquitetura, formato do XML, segurança e UX) está em
[`docs/atualizacao-online-plugins.md`](../../atualizacao-online-plugins.md).
Os templates de publicação dos plugins estão em
[`exemplos/github-plugins/`](../../../exemplos/github-plugins/README.md) e o
plugin `plugin-renda` já foi migrado para o repositório próprio
(`plugin-renda`, GitHub Pages em `https://girotodenis.github.io/plugin-renda/`).

## Pré-requisitos já entregues

- Documentação da funcionalidade e exemplos de repositório de plugin e de
  catálogo XML.
- Plugin `plugin-renda` em repositório independente com workflow de publicação
  no GitHub Pages.
- Base atual com `Pf4jOSGiAdapter`, `PluginLoader`, `SettingsService`,
  `GlobalSettingsController`, JUnit 5 e Surefire configurados no POM raiz.

## Regras gerais para todas as fases

1. Cada fase deve terminar com a compilação do projeto e os testes passando:
   `mvn -B -pl pf4j-common,osgi,ui-core -am test` e
   `mvn -B -DskipTests package` (raiz).
2. Mudanças em módulos base devem ser **aditivas e compatíveis** com
   construtores/assinaturas e plugins existentes.
3. Nenhuma fase pode quebrar o carregamento de plugins atual (hot deploy por
   `PluginLoader`) nem o bootstrap do app.
4. Testes automatizados não podem depender de internet: usar
   `com.sun.net.httpserver.HttpServer` local e diretórios temporários.
5. Toda chamada de rede/download fora da EDT; UI sempre atualizada via
   `SwingUtilities.invokeLater`.
6. Cada fase deve ler seu arquivo de plano e o `ESTADO.md`, e ao final
   atualizar o `ESTADO.md` com status, contratos criados e handoff para a
   próxima sessão.
7. A skill
   [`.github/skills/executar-plano-atualizacao-online/SKILL.md`](../../../.github/skills/executar-plano-atualizacao-online/SKILL.md)
   descreve o ritual de execução de uma fase em sessão separada.
8. Os prompts prontos para colar em cada sessão, na ordem, estão em
   [`prompts/`](prompts/README.md).

## Ordem das fases

| Ordem | Fase | Entrega coesa | Depende de |
| --- | --- | --- | --- |
| 1 | [01-contratos-updates-semver](01-contratos-updates-semver.md) | Contratos de atualização e SemVer no `pf4j-common` | — |
| 2 | [02-catalogo-xml-cliente](02-catalogo-xml-cliente.md) | Configuração + cliente HTTP do catálogo XML | Fase 1 |
| 3 | [03-backup-download-validacao](03-backup-download-validacao.md) | Backup local, download e validação de JAR | Fases 1 e 2 |
| 4 | [04-instalacao-transacional-lock](04-instalacao-transacional-lock.md) | Troca transacional segura, rollback técnico e lock com watcher | Fase 3 |
| 5 | [05-servico-atualizacao](05-servico-atualizacao.md) | Serviço de verificação/atualização/rollback e agendamento | Fases 2 e 4 |
| 6 | [06-ui-catalogo-atualizacao](06-ui-catalogo-atualizacao.md) | UI: URL configurável, verificar, badge, atualizar e progresso | Fase 5 |
| 7 | [07-ui-rollback](07-ui-rollback.md) | UI de rollback e seleção de versões anteriores | Fase 6 |
| 8 | [08-hardening-recuperacao-docs](08-hardening-recuperacao-docs.md) | Recuperação pós-crash, limpeza, notificação, docs e regressão | Fases 1–7 |

## Fluxo final

`GlobalSettingsController (UI) → PluginUpdateService → PluginCatalogClient`
(GitHub Pages XML) `→ PluginDownloader → validação → PluginInstaller`
(lock, backup, stop/dispose/unload, troca atômica, instalação) `→`
recarga de menus/estado; falha em qualquer etapa restaura backup.

## Critério de conclusão do projeto

1. A URL do catálogo XML é configurável em **Configurações → Plugins**,
   validada e persistida.
2. Um plugin instalado com versão menor que a do catálogo exibe badge de nova
   versão e botão **Atualizar**.
3. **Atualizar** baixa o JAR da GitHub Pages do plugin, valida SHA-256 e
   descritor, substitui sem reiniciar o app e recarrega menus preservando o
   estado ativo/desativado.
4. Após atualizar, **Voltar para X** restaura a versão anterior validada sem
   corromper o plugin.
5. Falhas de rede/catálogo/arquivo não deixam o plugin ausente ou corrompido.
6. `mvn test` cobre os cenários automatizados e o roteiro manual é aprovado.
