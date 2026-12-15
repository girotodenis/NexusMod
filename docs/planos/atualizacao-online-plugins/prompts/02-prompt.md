# Prompt — Fase 02: Configuração e cliente HTTP do catálogo XML

Você está no workspace `/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod`.
Execute **somente a Fase 02** do plano de atualização online de plugins.

Antes de alterar qualquer arquivo:
1. Leia `.github/skills/executar-plano-atualizacao-online/SKILL.md`.
2. Leia `docs/planos/atualizacao-online-plugins/README.md` e `ESTADO.md`.
3. Leia o plano `docs/planos/atualizacao-online-plugins/02-catalogo-xml-cliente.md`.
4. Confirme no `ESTADO.md` que a **Fase 01** está `[x]`. Se não estiver, pare
   e informe o bloqueio.
5. Marque a Fase 02 como `[~]` no `ESTADO.md` e preserve alterações de outras
   fases/sessões no `git status`.

Escopo: implementar apenas a **Entrega** do plano 02 em `osgi`
(`com.dsg.nexusmod.updates`): `PluginUpdateSettings` (precedência system
property > SettingsService > padrão, chaves `plugins.catalog.*`,
`plugins.update.*`, `plugins.backup.keep`), `PluginUpdateUrls` (allowlist
HTTPS/fallback), `PluginCatalog`, parser XML seguro sem DOCTYPE/XXE, validação
de schema v1 e `PluginCatalogClient` com `HttpClient` do JDK, `ETag`/304,
timeouts e limite de 256 KB. Testes offline com
`com.sun.net.httpserver.HttpServer`. Não baixe JAR, não grave backups, não
altere UI/`Main`/`PluginLoader`/`Pf4jOSGiAdapter` e não implemente fases
seguintes.

Valide ao final:

```bash
mvn -B -pl pf4j-common,osgi,ui-core -am test
mvn -B -DskipTests package
```

Critérios: XML válido gera `PluginCatalog` e fallback de `downloadUrl`
(`<url>releases/<id>-<version>.jar`); 304 mantém último catálogo e reinício sem
cache em memória refaz GET; URL inválida/não HTTPS não persiste; troca de URL
limpa cache/etag; DOCTYPE/XXE, malformado, duplicado, hash/versão inválidos e
corpo grande retornam `PluginUpdateException` tipada; nada de rede no
construtor ou na EDT.

Encerramento: atualize `ESTADO.md` com Fase 02 `[x]`, contratos/chaves criados,
testes executados, próxima fase sugerida (03) e histórico. Não inicie a Fase
03. Não faça commit/push sem pedido explícito.
