# Prompt — Fase 03: Backup local, download e validação de JAR

Você está no workspace `/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod`.
Execute **somente a Fase 03** do plano de atualização online de plugins.

Antes de alterar qualquer arquivo:
1. Leia `.github/skills/executar-plano-atualizacao-online/SKILL.md`.
2. Leia `docs/planos/atualizacao-online-plugins/README.md` e `ESTADO.md`.
3. Leia o plano `docs/planos/atualizacao-online-plugins/03-backup-download-validacao.md`.
4. Confirme no `ESTADO.md` que as **Fases 01 e 02** estão `[x]`. Caso
   contrário, pare e informe.
5. Marque a Fase 03 como `[~]` no `ESTADO.md` e preserve mudanças alheias no
   `git status`.

Escopo: implementar apenas a **Entrega** do plano 03 em `osgi`
(`com.dsg.nexusmod.updates`): `PluginUpdatePaths` (`plugin-cache` e
`plugin-backups` fora de `plugins/`), `PluginBackupStore` com
`metadata.properties`, retenção e validação, `PluginArtifactValidator` e
`PluginDownloader` (streaming para `.part`, SHA-256/tamanho, limite, progresso,
allowlist/redirects HTTPS, limpeza em erro, `cleanupCache`). Crie fixtures de
JAR PF4J em teste com `JarOutputStream` e use `HttpServer` local. Não altere
`plugins/`, `PluginLoader`, `Pf4jOSGiAdapter`, UI ou fases futuras; não use
bibliotecas externas.

Valide ao final:

```bash
mvn -B -pl pf4j-common,osgi,ui-core -am test
mvn -B -DskipTests package
```

Critérios: backup íntegro e listagem SemVer decrescente; corrompidos ignorados;
download só promove `.part` para arquivo final após validar tamanho/hash;
JAR inválido, id/versão divergentes, 404/timeout/hash errado/host proibido
falham sem deixar temporários; progresso chega a 100% no sucesso; cache e
backups nunca ficam dentro de `plugins/`.

Encerramento: atualize `ESTADO.md` com Fase 03 `[x]`, contratos criados,
testes executados, próxima fase sugerida (04) e histórico. Não inicie a Fase
04. Não faça commit/push sem pedido explícito.
