---
name: nexusmod-publicacao-atualizacao
description: >
  Usar quando o plugin estiver pronto e precisar ser PUBLICADO no GitHub Pages e
  registrado no catálogo para ATUALIZAÇÃO ONLINE (tags SemVer, plugin.xml,
  SHA-256, plugins.xml central e fluxo de verificação/rollback do app).
---

# Publicar e atualizar plugins

O NexusMod consulta um catálogo XML estático (GitHub Pages) e, para cada plugin,
lê o `plugin.xml` publicado pelo próprio repositório. Publicar uma **nova
versão não exige alterar o catálogo central**.

> Referência: [tutorial-desenvolvedor.md](../../../docs/tutorial-desenvolvedor.md)
> seção 10; templates e scripts em
> [exemplos/github-plugins](../../../exemplos/github-plugins/README.md).

## 1. Templates disponíveis

- `plugin-repo/`: copiar para o repositório de cada plugin. Tem workflow de
  GitHub Actions disparado por tags `v*`, geração do site (`gerar-site.py`) e
  publicação no Pages.
- `indice-repo/`: copiar para o repositório central do catálogo. Tem
  `plugins.xml`, página estática, workflow de deploy e
  `scripts/atualizar-catalogo.py`.

## 2. Publicar um plugin novo

1. Crie um repositório Git para o plugin e copie
   `exemplos/github-plugins/plugin-repo/` para a raiz, mantendo o projeto Maven.
2. Em `src/main/resources/plugin.properties`, configure `plugin.id`,
   `plugin.version`, `plugin.name`, `plugin.description`, `plugin.provider`,
   `plugin.class`, `plugin.homepage`
   (`https://<usuario>.github.io/<repo-do-plugin>/`) e `plugin.minAppVersion`.
3. No GitHub: **Settings → Pages → Build and deployment → Source: GitHub Actions**.
4. Crie e envie a tag SemVer (igual a `plugin.version`):

   ```bash
   git tag v1.0.0
   git push origin v1.0.0
   ```

5. O workflow valida a versão contra a tag, compila com Java 25, gera o site
   (`index.html`, `plugin.xml`, `SHA256SUMS.txt`,
   `releases/<id>-<version>.jar`) e publica no Pages.
6. Registre o plugin no catálogo central:

   ```bash
   python3 scripts/atualizar-catalogo.py \
     --id meu-plugin \
     --name "Meu Plugin" \
     --description "Exemplo didático" \
     --url https://<usuario>.github.io/<repo-do-plugin>/
   ```

   Commit/push em `main` para republicar o catálogo.

### `plugins.xml` central (`schemaVersion="2"`)

```xml
<?xml version="1.0" encoding="UTF-8"?>
<plugins schemaVersion="2">
  <updatedAt>2026-12-15T12:00:00Z</updatedAt>
  <plugin id="meu-plugin">
    <name>Meu Plugin</name>
    <description>Exemplo didático</description>
    <url>https://<usuario>.github.io/<repo-do-plugin>/</url>
  </plugin>
</plugins>
```

### `plugin.xml` do release (gerado por `gerar-site.py`)

```xml
<?xml version="1.0" encoding="UTF-8"?>
<plugin id="meu-plugin" homepage="https://<usuario>.github.io/<repo-do-plugin>/">
  <name>Meu Plugin</name>
  <version>1.0.0</version>
  <description>Exemplo didático</description>
  <release version="1.0.0" publishedAt="2026-12-15T12:00:00Z">
    <downloadUrl>https://<usuario>.github.io/<repo-do-plugin>/releases/meu-plugin-1.0.0.jar</downloadUrl>
    <sha256>3f2a8c1d4e5b6a7980c1d2e3f4a5b6c7d8e9f0a1b2c3d4e5f6a7b8c9d0e1f2a3</sha256>
    <sizeBytes>48213</sizeBytes>
    <minAppVersion>0.0.1</minAppVersion>
    <notes>Primeira versão.</notes>
  </release>
</plugin>
```

## 3. Publicar uma nova versão

1. Atualize `plugin.version` em `plugin.properties` e faça merge.
2. Crie e envie a nova tag (ex.: `v1.2.1`).
3. O Pages passa a servir o novo JAR e o novo `plugin.xml`.
4. Nenhuma mudança é necessária no catálogo central.

Regras:

- Cada versão é **imutável** — não sobrescreva o JAR da mesma versão.
- SemVer (`MAJOR.MINOR.PATCH`); comparação SemVer (pré-release < final; build
  metadata ignorado).
- O `sha256` publicado deve ser exatamente o do JAR servido.
- HTTPS obrigatório; allowlist de hosts: `*.github.io`, `github.com`,
  `objects.githubusercontent.com`, `raw.githubusercontent.com` e o domínio do
  catálogo padrão.

## 4. Testar a geração do site localmente

```bash
mvn -B -DskipTests package
cd exemplos/github-plugins/plugin-repo   # após copiar o script para o plugin
python3 scripts/gerar-site.py --jar target/meu-plugin-1.0.0.jar --output site
```

Confira `site/plugin.xml`, `site/SHA256SUMS.txt` e `site/index.html`.

## 5. Como o app consome o catálogo

- **URL do catálogo** em **Configurações → Plugins**; precedência:
  `-Dplugins.catalog.url` > configuração persistida > padrão
  (`https://6271798ma.com.br/plugins.xml`).
- **Verificação**: automática ~2 s após o boot e a cada
  `plugins.update.intervalHours` (padrão 24 h, conforme `plugins.update.autoCheck`);
  ou manual (**Verificar atualizações**).
- **Instalados**: ativar/desativar, remover, ver origem, **Atualizar** (com
  progresso e confirmação), **Voltar para X** (rollback pelos backups locais) e
  badge `Nova versão X disponível`.
- **Disponíveis no catálogo**: instalar plugins ainda não instalados, incluindo
  dependências obrigatórias ausentes.
- **Backups**: últimas `plugins.backup.keep` versões por plugin (padrão 3,
  mínimo 1, máximo 20) em `plugin-backups/<id>/<versao>/`.

Validações antes de tocar no instalado: HTTPS + allowlist, parser XML sem
DOCTYPE/entidades externas, XML ≤ 256 KB, JAR ≤ 50 MB, SHA-256, tamanho,
`plugin.id`/`plugin.version` internos e existência de `plugin.class`. Falha →
restaura a versão anterior; queda de processo → `PluginUpdateRecovery` conclui
ou restaura no próximo boot.

## Verificação

1. Gere o site localmente e confira `plugin.xml`/`SHA256SUMS.txt`.
2. Publique a tag e confirme o workflow verde no GitHub Actions.
3. No app, configure a URL do catálogo e clique **Verificar atualizações**;
   confirme o badge e o fluxo de atualização/rollback.

## Armadilhas comuns

- Tag diferente de `plugin.version`: o workflow de validação falha.
- Sobrescrever o JAR de uma versão já publicada (versões são imutáveis).
- `sha256` divergente do JAR servido.
- `plugin.id` com caracteres fora de `[a-z0-9._-]`.
- A codificação dos bytes do XML deve corresponder à declaração (recomenda-se
  UTF-8); XML ISO-8859-1 com bytes não-ASCII UTF-8 válido é reinterpretado como
  UTF-8.
