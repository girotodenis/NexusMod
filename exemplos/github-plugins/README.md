# Exemplo: publicação de plugins do NexusMod no GitHub Pages

Este diretório contém os templates de publicação do modelo:

- **um repositório Git por plugin**, publicado via GitHub Pages, onde o JAR e a
  página do plugin ficam disponíveis;
- **um repositório central de catálogo**, também via GitHub Pages, que publica
  um arquivo `plugins.xml` com nome, versão e descrição de cada plugin;
- a URL desse XML é configurável nas configurações globais do NexusMod.

O projeto completo da funcionalidade está em
[`docs/atualizacao-online-plugins.md`](../../docs/atualizacao-online-plugins.md).

## Visão geral

```text
GitHub
├── girotodenis/plugin-renda                -> Pages: https://girotodenis.github.io/plugin-renda/
│   └── releases/renda-plugin-1.0.0.jar
├── girotodenis/nexusmod-plugin-teste       -> Pages: https://girotodenis.github.io/nexusmod-plugin-teste/
│   └── releases/teste-plugin-1.0.1.jar
└── girotodenis/nexusmod-plugins-index      -> Pages: https://girotodenis.github.io/nexusmod-plugins-index/
    └── plugins.xml                         (catálogo consumido pelo app)
```

Fluxo no aplicativo:

1. O app lê a URL do catálogo configurada em **Configurações → Plugins**
   (padrão `https://6271798ma.com.br/plugins.xml`; o repositório
   `girotodenis.github.io` publica o XML e o template `indice-repo` mostra
   como gerar um).
2. O XML informa `id`, `name`, `version`, `description`, a URL da Pages do
   plugin e os dados de download/validação.
3. O app compara a versão do catálogo com a versão instalada; se houver versão
   nova, marca o plugin na lista e habilita **Atualizar**.
4. O download vem diretamente da GitHub Pages do plugin.
5. Versões anteriores ficam no backup local do app para **rollback**.

## Templates

| Diretório | Uso |
| --- | --- |
| [`plugin-repo/`](plugin-repo/README.md) | Copiar para o repositório de cada plugin; contém workflow que compila o JAR, gera o site e publica no GitHub Pages. |
| [`indice-repo/`](indice-repo/README.md) | Copiar para o repositório central do catálogo; contém `plugins.xml`, página estática e workflow de deploy no GitHub Pages. |

## Passo a passo para publicar um plugin novo

1. Crie um repositório, por exemplo `girotodenis/plugin-renda`.
2. Copie o conteúdo de [`plugin-repo/`](plugin-repo/README.md) para a raiz do
   repositório (mantendo o projeto Maven do plugin).
3. Em `src/main/resources/plugin.properties`, defina `plugin.id`,
   `plugin.version`, `plugin.description`, `plugin.class` e
   `plugin.homepage` com a URL da Pages do repositório:
   `https://<usuario>.github.io/<repo-do-plugin>/`.
4. Em **Settings → Pages**, selecione **Source: GitHub Actions**.
5. Faça commit e crie a tag SemVer:

   ```bash
   git tag v1.0.0
   git push origin v1.0.0
   ```

6. O workflow vai:
   - validar `plugin.version` contra a tag;
   - compilar com Maven (Java 25);
   - gerar a pasta `site/` com `index.html`, `plugin.xml`,
     `SHA256SUMS.txt` e `releases/<id>-<version>.jar`;
   - publicar `site/` no GitHub Pages.

   Resultado:

   ```text
   https://girotodenis.github.io/plugin-renda/
   https://girotodenis.github.io/plugin-renda/releases/renda-plugin-1.0.0.jar
   ```

7. Registre ou atualize o plugin no repositório central de catálogo
   (`indice-repo/plugins.xml`), usando o script de exemplo:

   ```bash
   python3 scripts/atualizar-catalogo.py \
     --id renda-plugin \
     --name "Renda" \
     --version 1.0.0 \
     --description "Módulo de controle de investimentos" \
     --url https://girotodenis.github.io/plugin-renda/ \
     --sha256 <sha256-do-jar> \
     --size <tamanho-em-bytes> \
     --min-app-version 0.0.1 \
     --notes "Correções e novo painel de ativos."
   ```

   Faça commit/push em `main`; o workflow do catálogo republica o Pages.
   O XML ficará em:
   `https://girotodenis.github.io/nexusmod-plugins-index/plugins.xml`.

## Publicando uma nova versão

1. Atualize `plugin.version` no `plugin.properties` e faça merge.
2. Crie e envie a tag correspondente (`v1.2.1`, por exemplo).
3. O Pages do plugin é atualizado com o novo JAR.
4. Atualize a entrada do plugin no `plugins.xml` central com a nova versão,
   `sha256`, `sizeBytes` e `downloadUrl`.

Regras importantes:

- Cada versão deve ser imutável: nunca sobrescreva o JAR da mesma versão.
- Use SemVer (`MAJOR.MINOR.PATCH`), pois o app compara versões.
- O SHA-256 publicado no XML precisa ser o do JAR exato disponível na Pages.
- O catálogo deve apontar para HTTPS. Hosts aceitos pelo app:
  `*.github.io`, `github.com`, `objects.githubusercontent.com` e
  `raw.githubusercontent.com`.
- A URL do catálogo é configurável no app; usuários podem apontar para outro
  XML (fork, espelho ou ambiente de testes).
- O deploy do GitHub Pages pode levar alguns minutos para propagar; o app
  reconsulta o XML com `ETag`.

## Exemplo mínimo de XML

```xml
<?xml version="1.0" encoding="UTF-8"?>
<plugins schemaVersion="1">
  <updatedAt>2026-12-15T12:00:00Z</updatedAt>
  <plugin id="renda-plugin">
    <name>Renda</name>
    <version>1.0.0</version>
    <description>Módulo de controle de investimentos</description>
    <url>https://girotodenis.github.io/plugin-renda/</url>
    <downloadUrl>https://girotodenis.github.io/plugin-renda/releases/renda-plugin-1.0.0.jar</downloadUrl>
    <sha256>3f2a8c1d4e5b6a7980c1d2e3f4a5b6c7d8e9f0a1b2c3d4e5f6a7b8c9d0e1f2a3</sha256>
    <sizeBytes>48213</sizeBytes>
    <minAppVersion>0.0.1</minAppVersion>
    <releaseNotes>Correções e novo painel de ativos.</releaseNotes>
    <publishedAt>2026-12-15T12:00:00Z</publishedAt>
  </plugin>
</plugins>
```

Se `<downloadUrl>` for omitido, o app assume
`<url>releases/<id>-<version>.jar`.
