# Exemplo: disponibilizando plugins do NexusMod no GitHub

Este diretório é um **template** de repositório central de distribuição de
plugins, por exemplo `girotodenis/NexusMod-Plugins`. Ele mostra como publicar
os JARs em GitHub Releases e manter o manifesto `plugins-index.json` que o
NexusMod consulta para verificar atualizações e oferecer rollback.

> O projeto completo da funcionalidade está em
> [`docs/atualizacao-online-plugins.md`](../../docs/atualizacao-online-plugins.md).

## Estrutura do repositório

```text
NexusMod-Plugins/
├── .github/
│   └── workflows/
│       └── publicar-plugin.yml   # build + GitHub Release + atualização do manifesto
├── plugins/
│   └── plugin-renda/
│       └── plugin.properties     # exemplo de descritor (opcional no repo de distribuição)
├── scripts/
│   └── atualizar-indice.py       # insere a release no plugins-index.json
├── plugins-index.json            # manifesto consumido pelo app
└── README.md
```

O manifesto é servido por URL estável:

- **Raw (recomendado para começar)**:
  `https://raw.githubusercontent.com/girotodenis/NexusMod-Plugins/main/plugins-index.json`
- **GitHub Pages (alternativa/CDN)**:
  habilite Pages na branch `main` (pasta raiz) e use
  `https://girotodenis.github.io/NexusMod-Plugins/plugins-index.json`.

Os JARs ficam como assets de GitHub Releases, com URL imutável:

```text
https://github.com/girotodenis/NexusMod-Plugins/releases/download/<plugin-id>-v<versao>/plugin-<plugin-id>-<versao>.jar
```

## Passo a passo

1. Crie o repositório público `girotodenis/NexusMod-Plugins`.
2. Copie o conteúdo deste diretório para a raiz do repositório.
3. Ajuste `plugins-index.json` (ou deixe o workflow criá-lo/atualizá-lo).
4. No NexusMod, aponte a configuração para o manifesto (ou use a URL padrão):
   `-Dplugins.registry.url=https://raw.githubusercontent.com/girotodenis/NexusMod-Plugins/main/plugins-index.json`.
5. Para cada nova versão de plugin:
   - atualize `plugin.version` em `plugin.properties` do plugin e faça merge;
   - execute o workflow **Publicar plugin** (`workflow_dispatch`) informando
     `plugin_id`, `module`, `version`, `min_app_version` e `notes`.

O workflow irá:

1. compilar o módulo Maven com Java 25;
2. localizar o JAR gerado e renomeá-lo para
   `plugin-<plugin-id>-<versao>.jar`;
3. criar a tag/release `<plugin-id>-v<versao>` e anexar o JAR;
4. calcular tamanho e SHA-256;
5. inserir a release no `plugins-index.json` (mantendo as 5 últimas versões
   para rollback/futuro rollback remoto) e commitar o manifesto na `main`.

## Formato do `plugins-index.json`

```json
{
  "schemaVersion": 1,
  "updatedAt": "2026-12-15T12:00:00Z",
  "plugins": [
    {
      "id": "renda-plugin",
      "name": "Renda",
      "description": "Módulo de controle de investimentos",
      "releases": [
        {
          "version": "1.2.0",
          "minAppVersion": "0.0.1",
          "publishedAt": "2026-12-15T12:00:00Z",
          "notes": "Correções e novo painel de ativos.",
          "sha256": "3f2a...",
          "sizeBytes": 48213,
          "downloadUrl": "https://github.com/girotodenis/NexusMod-Plugins/releases/download/renda-plugin-v1.2.0/plugin-renda-1.2.0.jar"
        }
      ]
    }
  ]
}
```

Campos importantes:

- `id`: deve ser igual ao `plugin.id` de `plugin.properties` dentro do JAR.
- `version`: SemVer; o app compara com a versão instalada.
- `minAppVersion`: versão mínima do NexusMod para aceitar a release.
- `sha256` e `sizeBytes`: usados para validar o download antes de instalar.
- `downloadUrl`: HTTPS apontando para o asset da GitHub Release.

## Rodando o script localmente

```bash
python3 scripts/atualizar-indice.py \
  --id renda-plugin \
  --version 1.2.0 \
  --sha256 "$(sha256sum plugin-renda-1.2.0.jar | awk '{print $1}')" \
  --size "$(stat -c%s plugin-renda-1.2.0.jar)" \
  --url "https://github.com/girotodenis/NexusMod-Plugins/releases/download/renda-plugin-v1.2.0/plugin-renda-1.2.0.jar" \
  --min-app-version 0.0.1 \
  --notes "Correções e novo painel de ativos." \
  --name "Renda" \
  --description "Módulo de controle de investimentos"
```
