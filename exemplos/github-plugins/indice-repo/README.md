# Template do repositório central de catálogo XML

Copie o conteúdo deste diretório para a raiz do repositório central (por
exemplo `girotodenis/nexusmod-plugins-index`). Ele publica via GitHub Pages o
arquivo `plugins.xml` que o NexusMod consulta para descobrir novas versões.

## Estrutura do repositório

```text
nexusmod-plugins-index/
├── .github/
│   └── workflows/
│       └── publicar-pages.yml
├── index.html
├── plugins.xml
├── scripts/
│   └── atualizar-catalogo.py
└── README.md
```

## Habilitar o GitHub Pages

No repositório: **Settings → Pages → Build and deployment → Source:
GitHub Actions**.

A cada push em `main` (ou execução manual do workflow), o conteúdo do
repositório é publicado. O catálogo fica em:

```text
https://girotodenis.github.io/nexusmod-plugins-index/plugins.xml
```

## Formato do `plugins.xml`

```xml
<?xml version="1.0" encoding="UTF-8"?>
<plugins schemaVersion="1">
  <updatedAt>2026-12-15T12:00:00Z</updatedAt>

  <plugin id="renda-plugin">
    <name>Renda</name>
    <version>1.2.0</version>
    <description>Módulo de controle de investimentos</description>
    <url>https://girotodenis.github.io/nexusmod-plugin-renda/</url>
    <downloadUrl>https://girotodenis.github.io/nexusmod-plugin-renda/releases/renda-plugin-1.2.0.jar</downloadUrl>
    <sha256>3f2a8c1d4e5b6a7980c1d2e3f4a5b6c7d8e9f0a1b2c3d4e5f6a7b8c9d0e1f2a3</sha256>
    <sizeBytes>48213</sizeBytes>
    <minAppVersion>0.0.1</minAppVersion>
    <releaseNotes>Correções e novo painel de ativos.</releaseNotes>
    <publishedAt>2026-12-15T12:00:00Z</publishedAt>
  </plugin>
</plugins>
```

Campos:

| Campo | Obrigatório | Descrição |
| --- | --- | --- |
| `plugin@id` | sim | Igual ao `plugin.id` do `plugin.properties` dentro do JAR. |
| `name` | sim | Nome exibido na lista de plugins. |
| `version` | sim | Versão SemVer publicada na Pages do plugin. |
| `description` | sim | Descrição exibida na lista de plugins. |
| `url` | sim | URL HTTPS da GitHub Pages do plugin. |
| `downloadUrl` | não | URL HTTPS do JAR; se ausente, o app usa `<url>releases/<id>-<version>.jar`. |
| `sha256` | sim | SHA-256 do JAR (64 hex minúsculos); necessário para habilitar a atualização. |
| `sizeBytes` | sim | Tamanho do JAR em bytes. |
| `minAppVersion` | não | Versão mínima do NexusMod (padrão `0.0.0`). |
| `releaseNotes` | não | Notas da versão. |
| `publishedAt` | não | Data ISO-8601 UTC da publicação. |

## Atualizar o catálogo

Depois que o JAR estiver publicado na Pages do plugin, execute:

```bash
python3 scripts/atualizar-catalogo.py \
  --id renda-plugin \
  --name "Renda" \
  --version 1.2.0 \
  --description "Módulo de controle de investimentos" \
  --url https://girotodenis.github.io/nexusmod-plugin-renda/ \
  --sha256 <sha256-do-jar> \
  --size <tamanho-em-bytes> \
  --min-app-version 0.0.1 \
  --notes "Correções e novo painel de ativos."
```

Ou edite `plugins.xml` manualmente. Faça commit/push em `main` para o workflow
republicar o GitHub Pages.

## Uso no NexusMod

Em **Configurações → Plugins**, no campo **URL do catálogo XML**, informe:

```text
https://girotodenis.github.io/nexusmod-plugins-index/plugins.xml
```

A URL é persistida nas configurações e pode ser alterada a qualquer momento
(fork, espelho ou catálogo de testes).

## Sobre o cache do GitHub Pages

Alterações no Pages podem levar alguns minutos para propagar. O app envia
`If-None-Match` com o `ETag` anterior, então uma republicação só é baixada
quando o XML realmente muda.
