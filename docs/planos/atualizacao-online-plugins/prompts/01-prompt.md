# Prompt — Fase 01: Contratos de atualização e SemVer

Você está no workspace `/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod`.
Execute **somente a Fase 01** do plano de atualização online de plugins.

Antes de alterar qualquer arquivo:
1. Leia `.github/skills/executar-plano-atualizacao-online/SKILL.md`.
2. Leia `docs/planos/atualizacao-online-plugins/README.md` e `ESTADO.md`.
3. Leia o plano `docs/planos/atualizacao-online-plugins/01-contratos-updates-semver.md`.
4. Esta fase não depende de nenhuma outra; marque-a como `[~]` no `ESTADO.md`.
5. Preserve alterações existentes no `git status` que não pertencem a esta fase.

Escopo: implementar apenas a **Entrega** do plano 01 em `pf4j-common`
(`com.dsg.nexusmod.updates`: `PluginVersion`, `PluginUpdateErrorCode`,
`PluginUpdateException`, `PluginRelease`, `PluginUpdateStatus`,
`DownloadProgress`, `PluginUpdateService`; adicionar `homepage` opcional em
`Plugin` de forma aditiva; testes JUnit de SemVer). Não implemente HTTP, XML,
download, disco, PF4J, UI nem qualquer item das fases seguintes. Não altere
assinaturas/construtores existentes de forma quebrante.

Valide ao final:

```bash
mvn -B -pl pf4j-common,osgi,ui-core -am test
mvn -B -DskipTests package
```

Critérios: `PluginVersion` cobre SemVer (1.10.0 > 1.9.0, pré-release < final,
build metadata ignorado, inválidos rejeitados); `pf4j-common` sem dependências
de UI/HTTP/XML; suíte existente verde.

Encerramento: atualize `ESTADO.md` marcando a Fase 01 como `[x]`, registre
classes/contratos criados, comandos/testes executados, próxima fase sugerida
(02) e adicione linha no histórico. Não inicie a Fase 02. Não faça commit/push
sem pedido explícito. Responda com resumo curto dos arquivos alterados e
resultado dos testes.
