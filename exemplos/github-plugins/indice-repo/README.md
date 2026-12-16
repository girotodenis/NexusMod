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
<plugins schemaVersion="2">
  <updatedAt>2026-12-15T12:00:00Z</updatedAt>

  <plugin id="renda-plugin">
    <name>Renda</name>
    <description>Módulo de controle de investimentos</description>
    <url>https://girotodenis.github.io/plugin-renda/</url>
  </plugin>
</plugins>
```

Campos:

| Campo | Obrigatório | Descrição |
| --- | --- | --- |
| `plugin@id` | sim | Igual ao `plugin.id` do `plugin.properties` dentro do JAR. |
| `name` | sim | Nome exibido na lista de plugins. |
| `description` | sim | Descrição exibida na lista de plugins. |
| `url` | sim | URL HTTPS da GitHub Pages do plugin; o app lê `<url>plugin.xml` para obter os metadados da versão. |

Os campos de release (`version`, `downloadUrl`, `sha256`, `sizeBytes`,
`minAppVersion`, `notes` e `publishedAt`) não ficam no catálogo: eles são
gerados pelo `gerar-site.py` no `plugin.xml` do próprio repositório do plugin.
Assim, publicar uma nova versão exige apenas o deploy do plugin.

O schema legado `schemaVersion="1"` (metadados inline no catálogo) continua
sendo aceito pelo app, mas não é mais necessário.

## Atualizar o catálogo

O catálogo só precisa ser alterado ao adicionar um plugin novo ou ajustar
nome/descrição/URL:

```bash
python3 scripts/atualizar-catalogo.py \
  --id renda-plugin \
  --name "Renda" \
  --description "Módulo de controle de investimentos" \
  --url https://girotodenis.github.io/plugin-renda/
```

Ou edite `plugins.xml` manualmente. Faça commit/push em `main` para o workflow
republicar o GitHub Pages.

## Uso no NexusMod

Em **Configurações → Plugins**, no campo **URL do catálogo XML**, informe:

```text
https://girotodenis.github.io/nexusmod-plugins-index/plugins.xml
```

A URL é persistida nas configurações e pode ser alterada a qualquer momento
(fork, espelho ou catálogo de testes). A cada verificação o app baixa o
catálogo e, para cada plugin, o `<url>plugin.xml` correspondente.

## Sobre o cache do GitHub Pages

Alterações no Pages podem levar alguns minutos para propagar. O app envia
`If-None-Match` com o `ETag` anterior, então uma republicação só é baixada
quando o XML realmente muda.
